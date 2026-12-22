package com.vibemusic.app.data.repository

import android.content.Context
import android.net.Uri
import android.util.Log
import com.vibemusic.app.data.local.AppDatabase
import com.vibemusic.app.data.local.ChatMessageEntity
import com.vibemusic.app.data.local.CommunityTrackEntity
import com.vibemusic.app.data.local.FriendEntity
import com.vibemusic.app.data.local.TrackEntity
import com.vibemusic.app.data.prefs.SocialAccountState
import com.vibemusic.app.data.prefs.SocialPreferences
import com.vibemusic.app.data.remote.ArtistVerificationGuard
import com.vibemusic.app.data.remote.CloudAuthSession
import com.vibemusic.app.data.remote.CloudSignUpResult
import com.vibemusic.app.data.remote.EmailDomainValidator
import com.vibemusic.app.data.remote.createGoogleOAuthPkcePair
import com.vibemusic.app.data.remote.formatOAuthProviderProbeError
import com.vibemusic.app.data.remote.SupabaseSocialClient
import com.vibemusic.app.data.remote.SupabaseLibrarySyncClient
import com.vibemusic.app.data.remote.TrackVerificationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

data class LibrarySyncSummary(
    val pushed: Int,
    val staged: Int,
    val applied: Int,
    val pushQueueRemaining: Boolean,
    val blockedOperations: Int,
    val pullLimitReached: Boolean
)

class SocialRepository(private val appContext: Context) {
    private val db = AppDatabase.getInstance(appContext)
    private val socialDao = db.socialDao()
    private val communityDao = db.communityTrackDao()
    private val prefs = SocialPreferences(appContext)
    private val cloud = SupabaseSocialClient()
    private val librarySyncClient = SupabaseLibrarySyncClient()
    private val libraryInboxApplier = LibrarySyncInboxApplier(db)
    private val libraryIdentityBackfill = LibrarySyncIdentityBackfill(appContext, db)
    private val libraryOutboxProducer = LibrarySyncOutboxProducer(db) {
        val account = accountState.value
        account.userId.takeIf { account.isCloudAccount && account.isCloudConfigured && it.isNotBlank() }
    }
    private val verificationGuard = ArtistVerificationGuard()

    val accountState: StateFlow<SocialAccountState> = prefs.state
    val friends: Flow<List<FriendEntity>> = socialDao.observeFriends()

    private var lastPublishedNowPlayingUri: String = ""
    private val tokenRefreshMutex = Mutex()
    private val preparedInActiveSync = AtomicBoolean(false)
    private val forceRetryMissesNextSync = AtomicBoolean(false)
    @Volatile
    private var syncProgressListener: ((String?) -> Unit)? = null
    @Volatile
    private var syncPushedBase: Int = 0
    @Volatile
    private var syncPushTotal: Int = 0

    fun setSyncProgressListener(listener: ((String?) -> Unit)?) {
        syncProgressListener = listener
    }

    fun requestFreshCatalogRetry() {
        forceRetryMissesNextSync.set(true)
    }

    companion object {
        const val SELF_NOTES_ID = "self_notes"
    }

    fun observeMessages(peerId: String): Flow<List<ChatMessageEntity>> =
        socialDao.observeMessagesForPeer(peerId)

    /**
     * Applies changes already staged in Room to the account-scoped metadata catalog.
     * This is manual only; it does not create playable tracks or download audio files.
     */
    suspend fun applyStagedLibraryChanges(
        limit: Int = 100,
        expectedUserId: String? = null
    ): Result<Int> {
        val account = accountState.value
        if (!account.isCloudAccount || !account.isCloudConfigured || account.userId.isBlank() ||
            (expectedUserId != null && account.userId != expectedUserId)
        ) {
            return Result.failure(IllegalStateException("Sign in to a configured cloud account first"))
        }
        return libraryInboxApplier.applyPending(account.userId, limit)
    }

    fun exportProfileCode(): String = prefs.exportProfileCode()

    /**
     * Flushes pending Android collection mutations to the prepared Supabase schema.
     * This method is invoked only by the explicit Library screen sync action; it is
     * never scheduled on login, app launch or network reconnect.
     */
    suspend fun flushLibraryOutbox(
        limit: Int = 50,
        expectedUserId: String? = null
    ): Result<Int> {
        val account = accountState.value
        if (!account.isCloudAccount || !account.isCloudConfigured ||
            account.userId.isBlank() || account.accessToken.isBlank() ||
            (expectedUserId != null && account.userId != expectedUserId)
        ) {
            return Result.failure(IllegalStateException("Sign in to a configured cloud account first"))
        }
        try {
            // Queue the pre-existing local collection once before draining ordinary
            // mutations. The snapshot marker and all operations share a Room transaction.
            libraryOutboxProducer.bootstrapExistingLibrary(account.userId)
            if (preparedInActiveSync.compareAndSet(false, true)) {
                val forceRetry = forceRetryMissesNextSync.getAndSet(false)
                libraryIdentityBackfill.prepareAndReconcile(
                    userId = account.userId,
                    forceRetryMisses = forceRetry,
                    onProgress = { msg -> syncProgressListener?.invoke(msg) }
                )
                syncPushTotal = db.librarySyncDao().getPendingCount(account.userId)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            return Result.failure(failure)
        }
        return withFreshToken { token ->
            val current = accountState.value
            if (!current.isCloudAccount || current.userId != account.userId) {
                Result.failure(IllegalStateException("Account changed while preparing library sync; retry from the active account"))
            } else {
                val base = syncPushTotal
                val offset = syncPushedBase
                librarySyncClient.pushPending(
                    baseUrl = account.supabaseUrl,
                    anonKey = account.supabaseAnonKey,
                    accessToken = token,
                    userId = account.userId,
                    dao = db.librarySyncDao(),
                    limit = limit,
                    onProgress = { done, batchTotal ->
                        val effectiveTotal = maxOf(base, offset + batchTotal)
                        syncPushTotal = effectiveTotal
                        syncProgressListener?.invoke("Отправка ${offset + done} / $effectiveTotal…")
                    }
                )
            }
        }
    }

    /**
     * Runs one explicit, bounded library sync cycle for the currently signed-in account.
     * This is intentionally called only from the user's manual sync action.
     */
    suspend fun syncLibraryOnce(
        pushBatchSize: Int = 100,
        pullPageSize: Int = 100,
        maxPushBatches: Int = 200,
        maxPullPages: Int = 100
    ): Result<LibrarySyncSummary> {
        val startingAccount = accountState.value
        val userId = startingAccount.userId
        if (!startingAccount.isCloudAccount || !startingAccount.isCloudConfigured ||
            userId.isBlank() || startingAccount.accessToken.isBlank()
        ) {
            return Result.failure(IllegalStateException("Войдите в облачный аккаунт и настройте Supabase"))
        }

        fun verifyAccount() {
            val current = accountState.value
            check(current.isCloudAccount && current.isCloudConfigured && current.userId == userId) {
                "Аккаунт изменился во время синхронизации. Повторите операцию."
            }
        }

        return try {
            preparedInActiveSync.set(false)
            syncPushedBase = 0
            syncPushTotal = 0
            syncProgressListener?.invoke("Подготовка синхронизации…")
            var pushed = 0
            var pushBatches = 0
            val safePushSize = pushBatchSize.coerceIn(1, 200)
            while (pushBatches < maxPushBatches.coerceIn(1, 200)) {
                verifyAccount()
                val count = flushLibraryOutbox(safePushSize, userId).getOrThrow()
                pushed += count
                syncPushedBase = pushed
                pushBatches++
                if (count < safePushSize) break
            }
            verifyAccount()
            val syncDao = db.librarySyncDao()
            val pushQueueRemaining = syncDao.getPending(userId, 1).isNotEmpty()
            val blockedOperations = syncDao.getBlockedCount(userId)

            syncProgressListener?.invoke("Получение изменений…")
            var staged = 0
            var applied = 0
            var pullPages = 0
            var lastPulledCount = 0
            val safePageSize = pullPageSize.coerceIn(1, 500)
            val pageLimit = maxPullPages.coerceIn(1, 200)

            suspend fun drainStagedInbox(): Int {
                var total = 0
                while (true) {
                    verifyAccount()
                    val count = applyStagedLibraryChanges(safePageSize, userId).getOrThrow()
                    total += count
                    if (count < safePageSize) return total
                }
            }

            // Recover any page staged by an earlier run before asking the server for newer rows.
            applied += drainStagedInbox()
            while (pullPages < pageLimit) {
                verifyAccount()
                val count = stageLibraryChangePage(safePageSize, userId).getOrThrow()
                if (count == 0) break
                lastPulledCount = count
                staged += count
                applied += drainStagedInbox()
                pullPages++
                if (count < safePageSize) break
            }
            val pullLimitReached = pullPages == pageLimit && lastPulledCount == safePageSize
            verifyAccount()
            Log.i(
                "LibrarySync",
                "syncLibraryOnce done: pushed=$pushed staged=$staged applied=$applied remaining=$pushQueueRemaining blocked=$blockedOperations"
            )
            Result.success(
                LibrarySyncSummary(
                    pushed = pushed,
                    staged = staged,
                    applied = applied,
                    pushQueueRemaining = pushQueueRemaining,
                    blockedOperations = blockedOperations,
                    pullLimitReached = pullLimitReached
                )
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            Log.w("LibrarySync", "syncLibraryOnce failed: ${failure.message}")
            Result.failure(failure)
        } finally {
            preparedInActiveSync.set(false)
            syncPushedBase = 0
            syncPushTotal = 0
            syncProgressListener?.invoke(null)
        }
    }

    /**
     * Stages one ordered server change page in Room. Visible collection rows are not
     * mutated here; the durable inbox is consumed by the follow-up Room applier.
     */
    suspend fun stageLibraryChangePage(
        limit: Int = 100,
        expectedUserId: String? = null
    ): Result<Int> {
        val account = accountState.value
        if (!account.isCloudAccount || !account.isCloudConfigured ||
            account.userId.isBlank() || account.accessToken.isBlank() ||
            (expectedUserId != null && account.userId != expectedUserId)
        ) {
            return Result.failure(IllegalStateException("Sign in to a configured cloud account first"))
        }
        return withFreshToken { token ->
            val current = accountState.value
            if (!current.isCloudAccount || current.userId != account.userId) {
                Result.failure(IllegalStateException("Аккаунт изменился во время синхронизации. Повторите операцию."))
            } else {
                librarySyncClient.pullAndStageChanges(
                    baseUrl = account.supabaseUrl,
                    anonKey = account.supabaseAnonKey,
                    accessToken = token,
                    userId = account.userId,
                    db = db,
                    limit = limit
                )
            }
        }
    }

    suspend fun ensureSelfNotesEntry() {
        val acc = accountState.value
        val noteFriend = FriendEntity(
            id = SELF_NOTES_ID,
            username = acc.username.ifBlank { "saved" },
            displayName = "Избранные заметки",
            bio = "Личный чат для треков, битов и стилей оформления",
            avatarUrl = acc.avatarUri,
            status = "SELF_NOTES"
        )
        socialDao.upsertFriend(noteFriend)
    }

    suspend fun configureSupabase(url: String, anonKey: String): Result<String> {
        val testRes = cloud.testConnection(url, anonKey)
        if (testRes.isSuccess) {
            prefs.saveSupabaseConfig(url, anonKey)
        }
        return testRes
    }

    suspend fun updateProfile(displayName: String, bio: String): Result<Unit> {
        val acc = accountState.value
        prefs.updateProfileFields(displayName, bio)
        ensureSelfNotesEntry()
        if (!acc.isCloudAccount || !acc.isCloudConfigured) return Result.success(Unit)
        return withFreshToken { token ->
            cloud.upsertProfile(
                url = acc.supabaseUrl,
                anonKey = acc.supabaseAnonKey,
                accessToken = token,
                userId = acc.userId,
                username = acc.username,
                displayName = displayName.trim().ifBlank { acc.username },
                bio = bio.trim(),
                avatarUrl = acc.avatarUri,
                shareListening = acc.shareListeningStatus
            )
        }
    }

    suspend fun updateAvatarFromUri(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val acc = accountState.value
            val dir = File(appContext.filesDir, "avatars").apply { mkdirs() }
            val bytes = appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Не удалось прочитать изображение")
            val file = File(dir, "avatar_${System.currentTimeMillis()}.jpg")
            file.writeBytes(bytes)
            var finalUrl = file.toURI().toString()

            if (acc.isCloudAccount && acc.isCloudConfigured && acc.userId.isNotBlank()) {
                val upRes = withFreshToken { token ->
                    cloud.uploadStorageFile(
                        url = acc.supabaseUrl,
                        anonKey = acc.supabaseAnonKey,
                        accessToken = token,
                        bucket = "avatars",
                        objectPath = "${acc.userId}/avatar_${System.currentTimeMillis()}.jpg",
                        bytes = bytes,
                        mimeType = "image/jpeg"
                    )
                }
                upRes.onSuccess { publicUrl ->
                    finalUrl = publicUrl
                    withFreshToken { token ->
                        cloud.upsertProfile(
                            url = acc.supabaseUrl,
                            anonKey = acc.supabaseAnonKey,
                            accessToken = token,
                            userId = acc.userId,
                            username = acc.username,
                            displayName = acc.displayName,
                            bio = acc.bio,
                            avatarUrl = publicUrl,
                            shareListening = acc.shareListeningStatus
                        )
                    }
                }
            }
            prefs.updateProfileFields(acc.displayName, acc.bio, finalUrl)
            ensureSelfNotesEntry()
            finalUrl
        }
    }

    suspend fun setShareListeningStatus(enabled: Boolean) {
        prefs.setShareListeningStatus(enabled)
        val acc = accountState.value
        if (acc.isCloudAccount && acc.isCloudConfigured) {
            withFreshToken { token ->
                cloud.upsertProfile(
                    url = acc.supabaseUrl,
                    anonKey = acc.supabaseAnonKey,
                    accessToken = token,
                    userId = acc.userId,
                    username = acc.username,
                    displayName = acc.displayName,
                    bio = acc.bio,
                    avatarUrl = acc.avatarUri,
                    shareListening = enabled
                )
            }
        }
    }

    suspend fun signUpCloud(email: String, password: String, username: String, displayName: String): Result<String?> {
        val acc = accountState.value
        if (!acc.isCloudConfigured) return Result.failure(IllegalStateException("Сервер входа пока не настроен"))
        val emailCheck = EmailDomainValidator.validate(email)
        if (!emailCheck.isValid) return Result.failure(IllegalArgumentException(emailCheck.errorMessage))

        val cleanUser = SocialPreferences.normalizeUsername(username).ifBlank { email.substringBefore("@") }
        val res = cloud.signUp(
            url = acc.supabaseUrl,
            anonKey = acc.supabaseAnonKey,
            email = email,
            password = password,
            username = cleanUser,
            displayName = displayName.trim().ifBlank { cleanUser }
        )
        return res.map { result ->
            when (result) {
                is CloudSignUpResult.ConfirmationRequired -> result.email
                is CloudSignUpResult.SignedIn -> {
                    saveAndSyncSession(result.session)
                    null
                }
            }
        }
    }

    suspend fun verifyEmailOtp(email: String, code: String, isLogin: Boolean = false): Result<Unit> {
        val acc = accountState.value
        if (!acc.isCloudConfigured) return Result.failure(IllegalStateException("Сервер не настроен"))
        val res = cloud.verifyEmailOtp(acc.supabaseUrl, acc.supabaseAnonKey, email, code, isLogin)
        return res.map { session -> saveAndSyncSession(session) }
    }

    suspend fun signInWithGoogleIdToken(idToken: String, nonce: String = ""): Result<Unit> {
        val acc = accountState.value
        if (!acc.isCloudConfigured) return Result.failure(IllegalStateException("Сервер не настроен"))
        val res = cloud.signInWithGoogleIdToken(acc.supabaseUrl, acc.supabaseAnonKey, idToken, nonce)
        return res.map { session -> saveAndSyncSession(session) }
    }

    private suspend fun saveAndSyncSession(session: CloudAuthSession) {
        prefs.saveCloudSession(
            userId = session.userId,
            publicId = session.publicId,
            email = session.email,
            username = session.username,
            displayName = session.displayName,
            bio = session.bio,
            avatarUrl = session.avatarUrl,
            role = session.role,
            verifiedArtistName = session.verifiedArtistName,
            accessToken = session.accessToken,
            refreshToken = session.refreshToken,
            shareListening = session.shareListening
        )
        ensureSelfNotesEntry()
        refreshFriends()
        syncCloudCommunityTracks()
    }

    suspend fun resendConfirmationEmail(email: String, isLogin: Boolean = false): Result<Unit> {
        val acc = accountState.value
        if (!acc.isCloudConfigured) return Result.failure(IllegalStateException("Сервер не настроен"))
        return if (isLogin) {
            cloud.sendLoginOtp(acc.supabaseUrl, acc.supabaseAnonKey, email)
        } else {
            cloud.resendConfirmationEmail(acc.supabaseUrl, acc.supabaseAnonKey, email)
        }
    }

    suspend fun signInCloud(email: String, password: String): Result<String> {
        val acc = accountState.value
        if (!acc.isCloudConfigured) return Result.failure(IllegalStateException("Сервер входа пока не настроен"))
        return cloud.verifyPasswordAndSendLoginOtp(acc.supabaseUrl, acc.supabaseAnonKey, email, password)
    }

    suspend fun resolveGoogleOAuthUrl(): Result<String> {
        val acc = accountState.value
        if (!acc.isCloudConfigured) {
            return Result.failure(IllegalStateException("Вход через Google временно недоступен. Попробуйте почту с кодом подтверждения."))
        }
        val enabled = cloud.checkOAuthProvider(acc.supabaseUrl, acc.supabaseAnonKey, "google")
            .getOrElse { error ->
                return Result.failure(
                    IllegalStateException(formatOAuthProviderProbeError("Google", error), error)
                )
            }
        if (!enabled) {
            return Result.failure(
                IllegalStateException("Google OAuth отключён в настройках Supabase. Используйте вход по почте.")
            )
        }
        return runCatching {
            val pkce = createGoogleOAuthPkcePair()
            prefs.saveGoogleOAuthVerifier(pkce.verifier)
            cloud.buildGoogleOAuthUrl(acc.supabaseUrl, pkce.challenge)
        }
    }

    suspend fun resolveAppleOAuthUrl(): Result<String> {
        val acc = accountState.value
        if (!acc.isCloudConfigured) {
            return Result.failure(IllegalStateException("Вход через Apple временно недоступен."))
        }
        val enabled = cloud.checkOAuthProvider(acc.supabaseUrl, acc.supabaseAnonKey, "apple")
            .getOrElse { error ->
                return Result.failure(
                    IllegalStateException(formatOAuthProviderProbeError("Apple", error), error)
                )
            }
        if (!enabled) {
            return Result.failure(
                IllegalStateException("Apple OAuth отключён в настройках Supabase. Используйте вход по почте или Google.")
            )
        }
        return Result.success(cloud.buildAppleOAuthUrl(acc.supabaseUrl))
    }

    suspend fun completeGoogleOAuth(authCode: String): Result<Unit> {
        val acc = accountState.value
        if (!acc.isCloudConfigured) return Result.failure(IllegalStateException("Облако не настроено"))
        val verifier = prefs.consumeGoogleOAuthVerifier()
            ?: return Result.failure(IllegalStateException("Проверочный код Google OAuth истёк. Запустите вход ещё раз."))
        val res = cloud.completeOAuthWithCode(
            acc.supabaseUrl,
            acc.supabaseAnonKey,
            authCode,
            verifier
        )
        return res.map { session ->
            prefs.saveCloudSession(
                userId = session.userId,
                publicId = session.publicId,
                email = session.email,
                username = session.username,
                displayName = session.displayName,
                bio = session.bio,
                avatarUrl = session.avatarUrl,
                role = session.role,
                verifiedArtistName = session.verifiedArtistName,
                accessToken = session.accessToken,
                refreshToken = session.refreshToken,
                shareListening = session.shareListening
            )
            ensureSelfNotesEntry()
            refreshFriends()
            syncCloudCommunityTracks()
        }
    }

    fun cancelGoogleOAuthAttempt() {
        prefs.clearGoogleOAuthVerifier()
    }

    suspend fun signOut() {
        prefs.signOut()
    }

    suspend fun deleteAccount(): Result<Unit> {
        val acc = accountState.value
        if (acc.isCloudAccount && acc.isCloudConfigured) {
            val res = withFreshToken { token ->
                cloud.deleteAccount(acc.supabaseUrl, acc.supabaseAnonKey, token)
            }
            if (res.isFailure) return res
        }
        if (acc.userId.isNotBlank()) {
            communityDao.deleteByUploaderId(acc.userId)
        }
        socialDao.clearAllFriends()
        socialDao.clearAllMessages()
        prefs.signOut()
        return Result.success(Unit)
    }

    suspend fun updateNowPlayingIfEnabled(track: TrackEntity) {
        val acc = accountState.value
        if (!acc.isCloudAccount || !acc.isCloudConfigured || !acc.shareListeningStatus) return
        if (lastPublishedNowPlayingUri == track.uri) return
        lastPublishedNowPlayingUri = track.uri
        withFreshToken { token ->
            runCatching {
                cloud.updateNowPlaying(
                    url = acc.supabaseUrl,
                    anonKey = acc.supabaseAnonKey,
                    accessToken = token,
                    userId = acc.userId,
                    title = track.title,
                    artist = track.artist
                )
            }
        }
    }

    suspend fun searchCloudUsers(query: String): Result<List<FriendEntity>> {
        val acc = accountState.value
        if (!acc.isCloudAccount || !acc.isCloudConfigured) {
            return Result.failure(IllegalStateException("Поиск людей доступен после входа в аккаунт."))
        }
        return withFreshToken { token ->
            cloud.searchProfiles(acc.supabaseUrl, acc.supabaseAnonKey, token, query, acc.userId)
        }
    }

    suspend fun refreshFriends(): Result<Unit> {
        ensureSelfNotesEntry()
        val acc = accountState.value
        if (!acc.isCloudAccount || !acc.isCloudConfigured) return Result.success(Unit)
        val res = withFreshToken { token ->
            cloud.fetchFriends(acc.supabaseUrl, acc.supabaseAnonKey, token, acc.userId)
        }
        res.onSuccess { remoteFriends ->
            val remoteIds = remoteFriends.map { it.id }.toSet()
            val localFriends = socialDao.getFriendsOnce()
            localFriends
                .filter { it.id != SELF_NOTES_ID && it.id !in remoteIds && !it.id.startsWith("local_") }
                .forEach { socialDao.deleteFriend(it.id) }
            socialDao.upsertFriends(remoteFriends)
        }
        return res.map { Unit }
    }

    suspend fun verifyTrackPublish(artist: String, title: String): TrackVerificationResult {
        val existing = communityDao.getAllOnce()
        return verificationGuard.verifyPublish(
            artistRaw = artist,
            titleRaw = title,
            account = accountState.value,
            existingCommunityTracks = existing
        )
    }

    suspend fun addFriendByCode(rawCode: String): Result<FriendEntity> {
        val trimmed = rawCode.trim()
        if (trimmed.contains("VMU:")) {
            val parsed = prefs.parseProfileCode(trimmed).getOrElse { return Result.failure(it) }
            val acc = accountState.value
            if (acc.isCloudAccount && acc.isCloudConfigured && !parsed.id.startsWith("local_")) {
                sendCloudFriendRequest(parsed)
            } else {
                socialDao.upsertFriend(parsed)
            }
            return Result.success(parsed)
        }
        val matches = searchCloudUsers(trimmed).getOrElse { return Result.failure(it) }
        val target = matches.firstOrNull()
            ?: return Result.failure(IllegalStateException("Пользователь с ID/ником «$trimmed» не найден в облаке"))
        sendCloudFriendRequest(target).getOrElse { return Result.failure(it) }
        return Result.success(target)
    }

    suspend fun sendCloudFriendRequest(target: FriendEntity): Result<Unit> {
        val acc = accountState.value
        if (!acc.isCloudAccount || !acc.isCloudConfigured) {
            socialDao.upsertFriend(target.copy(status = "ACCEPTED"))
            return Result.success(Unit)
        }
        val res = withFreshToken { token ->
            cloud.sendFriendRequest(acc.supabaseUrl, acc.supabaseAnonKey, token, acc.userId, target.id)
        }
        res.onSuccess {
            socialDao.upsertFriend(target.copy(status = "PENDING_OUT"))
        }
        return res
    }

    suspend fun acceptFriend(friend: FriendEntity): Result<Unit> {
        val acc = accountState.value
        if (!acc.isCloudAccount || !acc.isCloudConfigured || friend.id.startsWith("local_")) {
            socialDao.upsertFriend(friend.copy(status = "ACCEPTED"))
            return Result.success(Unit)
        }
        val res = withFreshToken { token ->
            cloud.acceptFriendRequest(acc.supabaseUrl, acc.supabaseAnonKey, token, acc.userId, friend.id)
        }
        res.onSuccess {
            socialDao.upsertFriend(friend.copy(status = "ACCEPTED"))
        }
        return res
    }

    suspend fun removeFriend(friend: FriendEntity): Result<Unit> {
        if (friend.id == SELF_NOTES_ID) return Result.success(Unit)
        val acc = accountState.value
        if (acc.isCloudAccount && acc.isCloudConfigured && !friend.id.startsWith("local_")) {
            withFreshToken { token ->
                cloud.removeFriend(acc.supabaseUrl, acc.supabaseAnonKey, token, acc.userId, friend.id)
            }
        }
        socialDao.deleteFriend(friend.id)
        socialDao.deleteConversation(friend.id)
        return Result.success(Unit)
    }

    suspend fun syncMessages(peerId: String): Result<Unit> {
        if (peerId == SELF_NOTES_ID || peerId.startsWith("local_")) return Result.success(Unit)
        val acc = accountState.value
        if (!acc.isCloudAccount || !acc.isCloudConfigured) return Result.success(Unit)
        val res = withFreshToken { token ->
            cloud.fetchMessages(acc.supabaseUrl, acc.supabaseAnonKey, token, acc.userId, peerId)
        }
        res.onSuccess { remoteMsgs ->
            for (m in remoteMsgs) {
                if (m.remoteId.isNotBlank() && socialDao.getMessageByRemoteId(m.remoteId) == null) {
                    socialDao.insertMessage(m)
                }
            }
        }
        return res.map { Unit }
    }

    suspend fun sendTextMessage(peerId: String, text: String): Result<Unit> {
        val clean = text.trim()
        if (clean.isBlank()) return Result.success(Unit)
        return sendStructuredMessage(peerId, clean, "TEXT", "")
    }

    suspend fun sendTrackMessage(peerId: String, track: TrackEntity, note: String = ""): Result<Unit> {
        val payload = JSONObject().apply {
            put("title", track.title)
            put("artist", track.artist)
            put("durationMs", track.durationMs)
            put("artworkUri", track.artworkUri ?: "")
            put("remoteId", track.remoteId ?: "")
            put("uri", track.uri)
        }.toString()
        val label = note.trim().ifBlank { "${track.artist} — ${track.title}" }
        return sendStructuredMessage(peerId, label, "TRACK", payload)
    }

    suspend fun sendThemeMessage(peerId: String, themeName: String, vm2Code: String): Result<Unit> {
        val payload = JSONObject().apply {
            put("name", themeName.ifBlank { "Стиль VibeMusic" })
            put("code", vm2Code)
        }.toString()
        val label = themeName.ifBlank { "Мой стиль оформления" }
        return sendStructuredMessage(peerId, label, "THEME", payload)
    }

    private suspend fun sendStructuredMessage(
        peerId: String,
        body: String,
        msgType: String,
        payloadJson: String
    ): Result<Unit> {
        val acc = accountState.value
        val myId = acc.userId.ifBlank { "local_me" }
        var remoteId = "loc_${UUID.randomUUID().toString().take(10)}"

        if (peerId != SELF_NOTES_ID && !peerId.startsWith("local_") && acc.isCloudAccount && acc.isCloudConfigured) {
            val res = withFreshToken { token ->
                cloud.sendMessage(
                    url = acc.supabaseUrl,
                    anonKey = acc.supabaseAnonKey,
                    accessToken = token,
                    senderId = acc.userId,
                    receiverId = peerId,
                    body = body,
                    msgType = msgType,
                    payloadJson = payloadJson
                )
            }
            if (res.isFailure) return Result.failure(res.exceptionOrNull() ?: Exception("Не удалось отправить"))
            res.getOrNull()?.takeIf { it.isNotBlank() }?.let { remoteId = it }
        }

        socialDao.insertMessage(
            ChatMessageEntity(
                remoteId = remoteId,
                peerId = peerId,
                senderId = myId,
                isMine = true,
                body = body,
                msgType = msgType,
                payloadJson = payloadJson,
                createdAt = System.currentTimeMillis()
            )
        )
        return Result.success(Unit)
    }

    suspend fun syncCloudCommunityTracks(): Result<Int> {
        val acc = accountState.value
        if (!acc.isCloudConfigured) return Result.success(0)
        val token = acc.accessToken.takeIf { it.isNotBlank() }
        val res = cloud.fetchCloudCommunityTracks(acc.supabaseUrl, acc.supabaseAnonKey, token)
        return res.map { list ->
            var insertedOrUpdated = 0
            for (remote in list) {
                val existing = communityDao.getByRemoteId(remote.remoteId)
                if (existing == null) {
                    communityDao.insert(remote)
                    insertedOrUpdated++
                } else {
                    communityDao.insert(
                        existing.copy(
                            playsCount = maxOf(existing.playsCount, remote.playsCount),
                            likesCount = remote.likesCount,
                            isLikedByMe = if (acc.isCloudAccount) remote.isLikedByMe else existing.isLikedByMe,
                            moderationStatus = remote.moderationStatus,
                            isArtistVerified = remote.isArtistVerified,
                            uploaderPublicId = remote.uploaderPublicId.ifBlank { existing.uploaderPublicId },
                            reportsCount = maxOf(existing.reportsCount, remote.reportsCount)
                        )
                    )
                }
            }
            insertedOrUpdated
        }
    }

    suspend fun uploadLocalCommunityTrackToCloud(localEntity: CommunityTrackEntity): Result<CommunityTrackEntity> =
        withContext(Dispatchers.IO) {
            val acc = accountState.value
            if (!acc.isCloudAccount || !acc.isCloudConfigured) return@withContext Result.success(localEntity)
            val audioFile = File(localEntity.filePath)
            if (!audioFile.exists()) return@withContext Result.failure(IllegalStateException("Файл не найден"))

            val ext = audioFile.extension.lowercase().ifBlank { "mp3" }
            val mime = when (ext) {
                "m4a", "mp4" -> "audio/mp4"
                "wav" -> "audio/wav"
                "flac" -> "audio/flac"
                else -> "audio/mpeg"
            }
            val stamp = System.currentTimeMillis()
            val audioUrl = withFreshToken { token ->
                cloud.uploadStorageFile(
                    url = acc.supabaseUrl,
                    anonKey = acc.supabaseAnonKey,
                    accessToken = token,
                    bucket = "community-audio",
                    objectPath = "${acc.userId}/track_$stamp.$ext",
                    bytes = audioFile.readBytes(),
                    mimeType = mime
                )
            }.getOrElse { return@withContext Result.failure(it) }

            var coverUrl: String? = null
            val art = localEntity.artworkUri
            if (!art.isNullOrBlank() && art.startsWith("file:")) {
                val cFile = runCatching { File(java.net.URI(art)) }.getOrNull()
                if (cFile != null && cFile.exists()) {
                    withFreshToken { token ->
                        cloud.uploadStorageFile(
                            url = acc.supabaseUrl,
                            anonKey = acc.supabaseAnonKey,
                            accessToken = token,
                            bucket = "community-covers",
                            objectPath = "${acc.userId}/cover_$stamp.jpg",
                            bytes = cFile.readBytes(),
                            mimeType = "image/jpeg"
                        )
                    }.onSuccess { coverUrl = it }
                }
            }

            val meta = withFreshToken { token ->
                cloud.publishCloudCommunityTrack(
                    url = acc.supabaseUrl,
                    anonKey = acc.supabaseAnonKey,
                    accessToken = token,
                    title = localEntity.title,
                    artist = localEntity.artist,
                    genre = localEntity.genre,
                    description = localEntity.description,
                    socialLink = localEntity.socialLink,
                    durationMs = localEntity.durationMs,
                    audioUrl = audioUrl,
                    coverUrl = coverUrl
                )
            }.getOrElse { return@withContext Result.failure(it) }

            val updated = localEntity.copy(
                remoteId = meta.remoteId,
                artworkUri = coverUrl ?: localEntity.artworkUri,
                uploaderId = acc.userId,
                uploaderPublicId = meta.uploaderPublicId.ifBlank { acc.publicId },
                moderationStatus = meta.moderationStatus,
                isArtistVerified = meta.isArtistVerified
            )
            communityDao.insert(updated)
            Result.success(updated)
        }

    suspend fun reportCommunityTrack(track: CommunityTrackEntity, reason: String): Result<Unit> {
        val acc = accountState.value
        if (track.remoteId.isNotBlank() && acc.isCloudAccount && acc.isCloudConfigured) {
            return withFreshToken { token ->
                cloud.reportCloudCommunityTrack(
                    url = acc.supabaseUrl,
                    anonKey = acc.supabaseAnonKey,
                    accessToken = token,
                    trackRemoteId = track.remoteId,
                    reporterId = acc.userId,
                    reason = reason
                )
            }
        }
        return Result.success(Unit)
    }

    suspend fun fetchPendingModerationTracks(): Result<List<CommunityTrackEntity>> {
        val acc = accountState.value
        if (!acc.isCloudAccount || !acc.isCloudConfigured || !acc.isModeratorOrAdmin) {
            return Result.success(emptyList())
        }
        return withFreshToken { token ->
            cloud.fetchCloudCommunityTracks(acc.supabaseUrl, acc.supabaseAnonKey, token, moderationFilter = "pending")
        }
    }

    suspend fun moderateCloudTrack(remoteId: String, approve: Boolean, reason: String): Result<Unit> {
        val acc = accountState.value
        if (!acc.isCloudAccount || !acc.isCloudConfigured || !acc.isModeratorOrAdmin) {
            return Result.failure(IllegalStateException("Доступно только модераторам"))
        }
        return withFreshToken { token ->
            cloud.moderateCloudCommunityTrack(acc.supabaseUrl, acc.supabaseAnonKey, token, remoteId, approve, reason)
        }
    }

    suspend fun syncCommunityPlays(track: CommunityTrackEntity) {
        val acc = accountState.value
        if (track.remoteId.isNotBlank() && acc.isCloudConfigured) {
            // Play counts are public aggregate metrics; the RPC performs an atomic increment.
            cloud.incrementCloudCommunityPlay(
                url = acc.supabaseUrl,
                anonKey = acc.supabaseAnonKey,
                accessToken = null,
                remoteId = track.remoteId
            )
        }
    }

    suspend fun syncCommunityLike(track: CommunityTrackEntity, isLiked: Boolean) {
        val acc = accountState.value
        if (track.remoteId.isNotBlank() && acc.isCloudAccount && acc.isCloudConfigured) {
            withFreshToken { token ->
                cloud.setCloudCommunityLike(
                    url = acc.supabaseUrl,
                    anonKey = acc.supabaseAnonKey,
                    accessToken = token,
                    remoteId = track.remoteId,
                    isLiked = isLiked
                )
            }
        }
    }

    private suspend fun <T> withFreshToken(block: suspend (token: String) -> Result<T>): Result<T> {
        val acc = accountState.value
        val first = block(acc.accessToken)
        val msg = first.exceptionOrNull()?.message.orEmpty()
        if (first.isFailure && acc.refreshToken.isNotBlank() && (msg.contains("401") || msg.contains("JWT") || msg.contains("expired", true))) {
            val freshToken = tokenRefreshMutex.withLock {
                val current = accountState.value
                if (current.accessToken.isNotBlank() && current.accessToken != acc.accessToken) {
                    current.accessToken
                } else {
                    val ref = cloud.refreshSession(current.supabaseUrl, current.supabaseAnonKey, current.refreshToken)
                    if (ref.isSuccess) {
                        val (newAccess, newRefresh) = ref.getOrThrow()
                        if (newAccess.isNotBlank()) {
                            prefs.updateTokens(newAccess, newRefresh.ifBlank { current.refreshToken })
                            newAccess
                        } else null
                    } else null
                }
            }
            if (!freshToken.isNullOrBlank()) {
                return block(freshToken)
            }
        }
        return first
    }
}
