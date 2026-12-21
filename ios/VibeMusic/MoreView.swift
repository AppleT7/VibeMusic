import PhotosUI
import SwiftUI
import UIKit

struct MoreView: View {
    @EnvironmentObject var store: AppStore
    @State private var showEditProfile = false
    @State private var confirmDelete = false

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                profileCard
                NavigationLink {
                    LibraryCollectionView()
                } label: {
                    menuRow(icon: "heart.fill", title: "Моя музыка", subtitle: "Избранное, плейлисты и история")
                }
                .buttonStyle(.plain)
                if store.isLoggedIn {
                    NavigationLink {
                        ThemesView()
                    } label: {
                        menuRow(icon: "paintpalette.fill", title: "Темы и оформление", subtitle: "Пресеты, раскладки плеера, импорт и экспорт")
                    }
                    .buttonStyle(.plain)
                    NavigationLink {
                        CommunityView()
                    } label: {
                        menuRow(icon: "music.note.house.fill", title: "Общий чарт", subtitle: "Треки авторов и загрузка своего трека")
                    }
                    .buttonStyle(.plain)
                } else {
                    NavigationLink {
                        ThemesView()
                    } label: {
                        menuRow(icon: "paintpalette.fill", title: "Темы и оформление", subtitle: "Пресеты, раскладки плеера, импорт и экспорт")
                    }
                    .buttonStyle(.plain)
                }
                supportRow
                appUpdateCard
                aboutCard
                if store.isLoggedIn {
                    Button {
                        Task { await store.logout() }
                    } label: {
                        HStack {
                            Image(systemName: "rectangle.portrait.and.arrow.right")
                            Text("Выйти из аккаунта")
                                .font(.system(size: 14, weight: .bold))
                            Spacer()
                        }
                        .foregroundColor(store.theme.textColor)
                        .padding(13)
                        .background(store.theme.cardColor)
                        .clipShape(RoundedRectangle(cornerRadius: 13, style: .continuous))
                        .overlay(RoundedRectangle(cornerRadius: 13, style: .continuous).stroke(store.theme.lineColor, lineWidth: 1))
                    }
                    .buttonStyle(.plain)

                    Button {
                        confirmDelete = true
                    } label: {
                        HStack {
                            Image(systemName: "trash")
                            Text("Удалить аккаунт")
                                .font(.system(size: 14, weight: .bold))
                            Spacer()
                        }
                        .foregroundColor(Color(red: 1, green: 0.45, blue: 0.45))
                        .padding(13)
                        .background(Color.red.opacity(0.12))
                        .clipShape(RoundedRectangle(cornerRadius: 13, style: .continuous))
                        .overlay(RoundedRectangle(cornerRadius: 13, style: .continuous).stroke(Color.red.opacity(0.3), lineWidth: 1))
                    }
                    .buttonStyle(.plain)
                }
                Text("VibeMusic \(AppConfig.appVersion) • iOS")
                    .font(.system(size: 11))
                    .foregroundColor(store.theme.mutedColor)
                    .frame(maxWidth: .infinity, alignment: .center)
                    .padding(.top, 4)
            }
            .padding(.horizontal, 14)
            .padding(.top, 8)
            .padding(.bottom, 26)
        }
        .background(VMBackground())
        .navigationTitle("Ещё")
        .navigationBarTitleDisplayMode(.inline)
        .sheet(isPresented: $showEditProfile) {
            EditProfileSheet().environmentObject(store)
        }
        .confirmationDialog(
            "Удалить аккаунт VibeMusic?",
            isPresented: $confirmDelete,
            titleVisibility: .visible
        ) {
            Button("Удалить навсегда", role: .destructive) {
                Task { await store.deleteAccount() }
            }
            Button("Отмена", role: .cancel) {}
        } message: {
            Text("Профиль, дружба и сообщения будут удалены без возможности восстановления.")
        }
    }

    private var profileCard: some View {
        VStack(alignment: .leading, spacing: 11) {
            if let p = store.profile, store.isLoggedIn {
                HStack(spacing: 12) {
                    AvatarView(avatarUrl: p.avatarUrl, name: p.displayName, size: 58)
                    VStack(alignment: .leading, spacing: 3) {
                        HStack(spacing: 5) {
                            Text(p.displayName)
                                .font(.system(size: 18, weight: .bold))
                                .foregroundColor(store.theme.textColor)
                                .lineLimit(1)
                            if !p.verifiedArtistName.isEmpty {
                                Image(systemName: "checkmark.seal.fill")
                                    .foregroundColor(store.theme.accentColor)
                            }
                        }
                        Text("@\(p.username) • \(p.email)")
                            .font(.system(size: 12))
                            .foregroundColor(store.theme.mutedColor)
                            .lineLimit(1)
                        Button {
                            store.copyToPasteboard(p.publicId, label: "ID скопирован")
                        } label: {
                            HStack(spacing: 5) {
                                Text(p.publicId)
                                    .font(.system(size: 12, weight: .bold, design: .monospaced))
                                    .foregroundColor(store.theme.accentColor)
                                Image(systemName: "doc.on.doc")
                                    .font(.system(size: 10))
                                    .foregroundColor(store.theme.accentColor)
                            }
                        }
                        .buttonStyle(.plain)
                    }
                    Spacer(minLength: 0)
                    Button {
                        showEditProfile = true
                    } label: {
                        Image(systemName: "pencil")
                            .font(.system(size: 14, weight: .bold))
                            .foregroundColor(Color.black)
                            .frame(width: 36, height: 36)
                            .background(store.theme.accentColor)
                            .clipShape(Circle())
                    }
                    .buttonStyle(.plain)
                }
                if !p.bio.isEmpty {
                    Text(p.bio)
                        .font(.system(size: 12))
                        .foregroundColor(store.theme.textColor.opacity(0.82))
                        .fixedSize(horizontal: false, vertical: true)
                }
                if !p.verifiedArtistName.isEmpty {
                    Label("Подтверждённый артист: \(p.verifiedArtistName)", systemImage: "checkmark.seal.fill")
                        .font(.system(size: 11, weight: .semibold))
                        .foregroundColor(store.theme.accentColor)
                }
                HStack(spacing: 6) {
                    Image(systemName: p.shareListening ? "dot.radiowaves.left.and.right" : "eye.slash")
                        .font(.system(size: 11))
                    Text(p.shareListening ? "Друзья видят, что вы слушаете" : "Сейчас играющее скрыто")
                        .font(.system(size: 11))
                }
                .foregroundColor(store.theme.mutedColor)
                Button {
                    showEditProfile = true
                } label: {
                    Label("Редактировать профиль", systemImage: "person.crop.circle.badge.pencil")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundColor(store.theme.accentColor)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 9)
                        .background(store.theme.accentSoft)
                        .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                }
                .buttonStyle(.plain)
            } else {
                Text("Гостевой режим")
                    .font(.system(size: 17, weight: .bold))
                    .foregroundColor(store.theme.textColor)
                Text("Слушайте чарты и ищите музыку без аккаунта. Войдите, чтобы получить профиль VM-XXXXXX, друзей и чат.")
                    .font(.system(size: 12))
                    .foregroundColor(store.theme.mutedColor)
                    .fixedSize(horizontal: false, vertical: true)
                HStack(spacing: 8) {
                    Button {
                        store.showAuth(.login)
                    } label: {
                        Text("Войти")
                            .font(.system(size: 13, weight: .bold))
                            .foregroundColor(Color.black)
                            .padding(.horizontal, 16).padding(.vertical, 9)
                            .background(store.theme.accentColor)
                            .clipShape(Capsule())
                    }
                    .buttonStyle(.plain)
                    Button {
                        store.showAuth(.register)
                    } label: {
                        Text("Создать аккаунт")
                            .font(.system(size: 13, weight: .bold))
                            .foregroundColor(store.theme.textColor)
                            .padding(.horizontal, 16).padding(.vertical, 9)
                            .background(store.theme.surfaceColor)
                            .clipShape(Capsule())
                            .overlay(Capsule().stroke(store.theme.lineColor, lineWidth: 1))
                    }
                    .buttonStyle(.plain)
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .vmCard()
    }

    private func menuRow(icon: String, title: String, subtitle: String) -> some View {
        HStack(spacing: 11) {
            ZStack {
                RoundedRectangle(cornerRadius: 10, style: .continuous)
                    .fill(store.theme.accentSoft)
                Image(systemName: icon)
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundColor(store.theme.accentColor)
            }
            .frame(width: 38, height: 38)
            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundColor(store.theme.textColor)
                Text(subtitle)
                    .font(.system(size: 11))
                    .foregroundColor(store.theme.mutedColor)
                    .lineLimit(2)
                    .multilineTextAlignment(.leading)
            }
            Spacer(minLength: 4)
            Image(systemName: "chevron.right")
                .font(.system(size: 12, weight: .bold))
                .foregroundColor(store.theme.mutedColor)
        }
        .padding(11)
        .background(store.theme.cardColor)
        .clipShape(RoundedRectangle(cornerRadius: 13, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 13, style: .continuous).stroke(store.theme.lineColor, lineWidth: 1))
    }


    private var supportRow: some View {
        VStack(alignment: .leading, spacing: 9) {
            HStack(spacing: 11) {
                ZStack {
                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                        .fill(store.theme.accentSoft)
                    Image(systemName: "paperplane.fill")
                        .font(.system(size: 16, weight: .semibold))
                        .foregroundColor(store.theme.accentColor)
                }
                .frame(width: 38, height: 38)
                VStack(alignment: .leading, spacing: 2) {
                    Text("Поддержка в Telegram")
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundColor(store.theme.textColor)
                    Text("Вопросы, идеи, баги и восстановление доступа")
                        .font(.system(size: 11))
                        .foregroundColor(store.theme.mutedColor)
                }
                Spacer()
            }
            HStack(spacing: 8) {
                Link(destination: AppConfig.supportTelegramURL) {
                    Label("@VAYRO012", systemImage: "link")
                        .font(.system(size: 13, weight: .bold))
                        .foregroundColor(Color.black)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 9)
                        .background(store.theme.accentColor)
                        .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                }
                Link(destination: AppConfig.donateURL) {
                    Label("Поддержать", systemImage: "heart.fill")
                        .font(.system(size: 13, weight: .bold))
                        .foregroundColor(Color.black)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 9)
                        .background(Color(red: 0.96, green: 0.45, blue: 0.71))
                        .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                }
            }
            Text("Добровольная поддержка разработки VibeMusic")
                .font(.system(size: 10))
                .foregroundColor(store.theme.mutedColor)
        }
        .padding(11)
        .background(store.theme.cardColor)
        .clipShape(RoundedRectangle(cornerRadius: 13, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 13, style: .continuous).stroke(store.theme.lineColor, lineWidth: 1))
    }

    private var appUpdateCard: some View {
        VStack(alignment: .leading, spacing: 9) {
            HStack(spacing: 8) {
                Image(systemName: store.availableAppUpdate == nil ? "arrow.clockwise.circle" : "arrow.down.circle.fill")
                    .font(.system(size: 17, weight: .semibold))
                    .foregroundColor(store.theme.accentColor)
                Text(store.availableAppUpdate == nil ? "Обновление приложения" : "Доступна новая версия")
                    .font(.system(size: 14, weight: .bold))
                    .foregroundColor(store.theme.textColor)
                Spacer()
                if store.isCheckingAppUpdate {
                    ProgressView().tint(store.theme.accentColor)
                }
            }

            if let update = store.availableAppUpdate {
                Text("VibeMusic \(update.version)")
                    .font(.system(size: 13, weight: .bold))
                    .foregroundColor(store.theme.accentColor)
                if !update.releaseNotes.isEmpty {
                    Text(update.releaseNotes)
                        .font(.system(size: 11))
                        .foregroundColor(store.theme.mutedColor)
                        .lineLimit(6)
                        .fixedSize(horizontal: false, vertical: true)
                }
                Link(destination: update.releaseURL) {
                    Label("Открыть страницу обновления", systemImage: "arrow.up.right.square")
                        .font(.system(size: 13, weight: .bold))
                        .foregroundColor(Color.black)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                        .background(store.theme.accentColor)
                        .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                }
                Text("IPA для iOS сейчас без подписи. Обновление нужно установить через SideStore, AltStore или Sideloadly.")
                    .font(.system(size: 10))
                    .foregroundColor(store.theme.mutedColor)
                    .fixedSize(horizontal: false, vertical: true)
            } else {
                HStack(spacing: 8) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("Установлена версия \(AppConfig.appVersion)")
                            .font(.system(size: 12, weight: .semibold))
                            .foregroundColor(store.theme.textColor)
                        if let message = store.appUpdateCheckMessage {
                            Text(message)
                                .font(.system(size: 10))
                                .foregroundColor(store.theme.mutedColor)
                        }
                    }
                    Spacer(minLength: 4)
                    Button {
                        Task { await store.checkForAppUpdate(showResult: true) }
                    } label: {
                        Label("Проверить", systemImage: "arrow.clockwise")
                            .font(.system(size: 12, weight: .bold))
                            .foregroundColor(Color.black)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 9)
                            .background(store.theme.accentColor)
                            .clipShape(Capsule())
                    }
                    .buttonStyle(.plain)
                    .disabled(store.isCheckingAppUpdate)
                }
            }
        }
        .padding(12)
        .background(store.theme.cardColor)
        .clipShape(RoundedRectangle(cornerRadius: 13, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 13, style: .continuous).stroke(store.theme.lineColor, lineWidth: 1))
    }

    private var aboutCard: some View {
        VStack(alignment: .leading, spacing: 7) {
            Text("О приложении")
                .font(.system(size: 14, weight: .bold))
                .foregroundColor(store.theme.textColor)
            Text("VibeMusic для iOS — бесплатный музыкальный плеер: чарты iTunes/Apple Music, поиск, общий чарт независимых авторов, друзья и чат, темы VM2 с переносом между платформами. Вход по Email + пароль с обязательным кодом 2FA на почту. Воспроизведение продолжается в фоне и на экране блокировки.")
                .font(.system(size: 12))
                .foregroundColor(store.theme.mutedColor)
                .fixedSize(horizontal: false, vertical: true)
            HStack(spacing: 6) {
                Image(systemName: "lock.shield.fill")
                    .foregroundColor(store.theme.accentColor)
                Text("Установка без App Store — см. SIDELOAD_IOS.md (SideStore / AltStore / Sideloadly).")
                    .font(.system(size: 11))
                    .foregroundColor(store.theme.mutedColor)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .vmCard()
    }
}

struct EditProfileSheet: View {
    @EnvironmentObject var store: AppStore
    @Environment(\.dismiss) private var dismiss

    @State private var username = ""
    @State private var displayName = ""
    @State private var bio = ""
    @State private var shareListening = true
    @State private var avatarItem: PhotosPickerItem? = nil
    @State private var avatarData: Data? = nil
    @State private var avatarExt = "jpg"
    @State private var loaded = false
    @State private var busy = false
    @State private var errorText = ""

    var body: some View {
        ZStack {
            VMBackground()
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    HStack {
                        Text("Профиль")
                            .font(.system(size: 20, weight: .heavy))
                            .foregroundColor(store.theme.textColor)
                        Spacer()
                        Button {
                            dismiss()
                        } label: {
                            Image(systemName: "xmark.circle.fill")
                                .font(.system(size: 24))
                                .foregroundColor(store.theme.mutedColor)
                        }
                        .buttonStyle(.plain)
                    }

                    VStack(spacing: 8) {
                        Group {
                            if let data = avatarData, let img = UIImage(data: data) {
                                Image(uiImage: img)
                                    .resizable()
                                    .scaledToFill()
                            } else if let p = store.profile, !p.avatarUrl.isEmpty, let url = URL(string: p.avatarUrl) {
                                AsyncImage(url: url) { phase in
                                    if let image = phase.image {
                                        image.resizable().scaledToFill()
                                    } else {
                                        initialsCircle
                                    }
                                }
                            } else {
                                initialsCircle
                            }
                        }
                        .frame(width: 84, height: 84)
                        .clipShape(Circle())
                        .overlay(Circle().stroke(store.theme.accentColor.opacity(0.55), lineWidth: 2))

                        PhotosPicker(selection: $avatarItem, matching: .images) {
                            Label("Сменить аватар", systemImage: "photo.on.rectangle")
                                .font(.system(size: 12, weight: .bold))
                                .foregroundColor(store.theme.accentColor)
                                .padding(.horizontal, 12).padding(.vertical, 7)
                                .background(store.theme.accentSoft)
                                .clipShape(Capsule())
                        }
                        Text("JPG/PNG до 5 МБ")
                            .font(.system(size: 10))
                            .foregroundColor(store.theme.mutedColor)
                    }
                    .frame(maxWidth: .infinity)

                    profileField("Логин (@username)", $username)
                    profileField("Отображаемое имя", $displayName)
                    VStack(alignment: .leading, spacing: 5) {
                        Text("О себе")
                            .font(.system(size: 12, weight: .semibold))
                            .foregroundColor(store.theme.mutedColor)
                        TextField("Пара слов о вас", text: $bio, axis: .vertical)
                            .lineLimit(2...4)
                            .padding(11)
                            .background(store.theme.surfaceColor)
                            .clipShape(RoundedRectangle(cornerRadius: 11, style: .continuous))
                            .overlay(RoundedRectangle(cornerRadius: 11, style: .continuous).stroke(store.theme.lineColor, lineWidth: 1))
                            .foregroundColor(store.theme.textColor)
                    }

                    Toggle(isOn: $shareListening) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Показывать друзьям, что я слушаю")
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundColor(store.theme.textColor)
                            Text("Текущий трек появится в списке друзей")
                                .font(.system(size: 11))
                                .foregroundColor(store.theme.mutedColor)
                        }
                    }
                    .tint(store.theme.accentColor)
                    .padding(11)
                    .background(store.theme.cardColor)
                    .clipShape(RoundedRectangle(cornerRadius: 11, style: .continuous))

                    if let p = store.profile, !p.publicId.isEmpty {
                        HStack(spacing: 6) {
                            Text("Ваш публичный ID:")
                                .font(.system(size: 12))
                                .foregroundColor(store.theme.mutedColor)
                            Text(p.publicId)
                                .font(.system(size: 12, weight: .bold, design: .monospaced))
                                .foregroundColor(store.theme.accentColor)
                            Spacer()
                            Button {
                                store.copyToPasteboard(p.publicId, label: "ID скопирован")
                            } label: {
                                Image(systemName: "doc.on.doc")
                                    .foregroundColor(store.theme.accentColor)
                            }
                            .buttonStyle(.plain)
                        }
                    }

                    if !errorText.isEmpty { ErrorBanner(text: errorText) }

                    Button {
                        save()
                    } label: {
                        PrimaryButtonLabel(title: busy ? "Сохранение…" : "Сохранить профиль", systemImage: "checkmark.circle.fill")
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(store.theme.accentColor)
                    .disabled(busy)
                    if busy { LoadingRow() }
                }
                .padding(16)
            }
        }
        .presentationDetents([.large])
        .preferredColorScheme(.dark)
        .onAppear {
            if !loaded {
                loaded = true
                if let p = store.profile {
                    username = p.username
                    displayName = p.displayName
                    bio = p.bio
                    shareListening = p.shareListening
                }
            }
        }
        .onChange(of: avatarItem) { item in
            guard let item = item else { return }
            Task { @MainActor in
                if let data = try? await item.loadTransferable(type: Data.self) {
                    let isPng = data.count >= 4 && data[data.startIndex] == 0x89 && data[data.startIndex + 1] == 0x50
                    avatarData = data
                    avatarExt = isPng ? "png" : "jpg"
                }
            }
        }
    }

    private var initialsCircle: some View {
        ZStack {
            store.theme.cardColor
            Text(String((store.profile?.displayName ?? "V").prefix(1)).uppercased())
                .font(.system(size: 32, weight: .bold))
                .foregroundColor(store.theme.accentColor)
        }
    }

    private func profileField(_ label: String, _ text: Binding<String>) -> some View {
        VStack(alignment: .leading, spacing: 5) {
            Text(label)
                .font(.system(size: 12, weight: .semibold))
                .foregroundColor(store.theme.mutedColor)
            TextField("", text: text)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled(true)
                .padding(11)
                .background(store.theme.surfaceColor)
                .clipShape(RoundedRectangle(cornerRadius: 11, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 11, style: .continuous).stroke(store.theme.lineColor, lineWidth: 1))
                .foregroundColor(store.theme.textColor)
        }
    }

    private func save() {
        let u = username.trimmingCharacters(in: .whitespacesAndNewlines)
        let d = displayName.trimmingCharacters(in: .whitespacesAndNewlines)
        guard u.range(of: "^[a-zA-Z0-9_.]{3,24}$", options: .regularExpression) != nil else {
            errorText = "Логин: 3–24 символа (латиница, цифры, _ и .)"
            return
        }
        guard !d.isEmpty else {
            errorText = "Введите отображаемое имя"
            return
        }
        busy = true
        errorText = ""
        let avatar = avatarData
        let ext = avatarExt
        Task {
            do {
                try await store.updateProfile(
                    username: u, displayName: d, bio: bio,
                    shareListening: shareListening, avatarData: avatar, avatarExt: ext
                )
                busy = false
                dismiss()
            } catch {
                busy = false
                errorText = error.localizedDescription
            }
        }
    }
}
