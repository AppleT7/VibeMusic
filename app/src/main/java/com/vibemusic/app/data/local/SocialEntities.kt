package com.vibemusic.app.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "friends")
data class FriendEntity(
    @PrimaryKey
    val id: String,
    val username: String,
    val displayName: String,
    val bio: String = "",
    val avatarUrl: String? = null,
    val status: String = "ACCEPTED", // SELF_NOTES, ACCEPTED, PENDING_IN, PENDING_OUT
    val nowPlayingTitle: String = "",
    val nowPlayingArtist: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val publicId: String = ""
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val remoteId: String = "",
    val peerId: String,
    val senderId: String,
    val isMine: Boolean,
    val body: String,
    val msgType: String = "TEXT", // TEXT, TRACK, THEME
    val payloadJson: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface SocialDao {
    @Query(
        "SELECT * FROM friends ORDER BY " +
            "CASE status WHEN 'PENDING_IN' THEN 0 WHEN 'SELF_NOTES' THEN 1 WHEN 'ACCEPTED' THEN 2 ELSE 3 END, " +
            "updatedAt DESC"
    )
    fun observeFriends(): Flow<List<FriendEntity>>

    @Query("SELECT * FROM friends")
    suspend fun getFriendsOnce(): List<FriendEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFriend(friend: FriendEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFriends(friends: List<FriendEntity>)

    @Query("DELETE FROM friends WHERE id = :id")
    suspend fun deleteFriend(id: String)

    @Query("SELECT * FROM chat_messages WHERE peerId = :peerId ORDER BY createdAt ASC, id ASC")
    fun observeMessagesForPeer(peerId: String): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(msg: ChatMessageEntity): Long

    @Query("SELECT * FROM chat_messages WHERE remoteId = :remoteId LIMIT 1")
    suspend fun getMessageByRemoteId(remoteId: String): ChatMessageEntity?

    @Query("DELETE FROM chat_messages WHERE peerId = :peerId")
    suspend fun deleteConversation(peerId: String)

    @Query("DELETE FROM friends")
    suspend fun clearAllFriends()

    @Query("DELETE FROM chat_messages")
    suspend fun clearAllMessages()
}
