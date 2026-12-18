import SwiftUI

struct SocialView: View {
    @EnvironmentObject var store: AppStore

    private var incoming: [FriendEdge] { store.friends.filter { $0.status == .incoming } }
    private var accepted: [FriendEdge] { store.friends.filter { $0.status == .accepted } }
    private var outgoing: [FriendEdge] { store.friends.filter { $0.status == .outgoing } }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                Text("Друзья и чат")
                    .font(.system(size: 26, weight: .heavy))
                    .foregroundColor(store.theme.textColor)

                if !store.isLoggedIn {
                    guestCard
                } else {
                    vmuCard
                    searchCard
                    if !store.peopleSearched && store.peopleResults.isEmpty {
                        // hide empty block
                    } else {
                        peopleResultsCard
                    }
                    friendsSection
                }
            }
            .padding(.horizontal, 14)
            .padding(.top, 8)
            .padding(.bottom, 24)
        }
        .background(VMBackground())
        .navigationTitle("Друзья")
        .navigationBarTitleDisplayMode(.inline)
        .refreshable {
            if store.isLoggedIn { await store.loadFriends() }
        }
        .task {
            if store.isLoggedIn && !store.friendsLoaded { await store.loadFriends() }
        }
    }

    private var guestCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("Войдите, чтобы искать людей, добавлять друзей и обмениваться треками и темами VM2 в чате.")
                .font(.system(size: 13))
                .foregroundColor(store.theme.mutedColor)
            HStack(spacing: 8) {
                Button {
                    store.showAuth(.login)
                } label: {
                    Text("Войти")
                        .font(.system(size: 13, weight: .bold))
                        .foregroundColor(Color.black)
                        .padding(.horizontal, 14).padding(.vertical, 8)
                        .background(store.theme.accentColor)
                        .clipShape(Capsule())
                }
                .buttonStyle(.plain)
                Button {
                    store.showAuth(.register)
                } label: {
                    Text("Регистрация")
                        .font(.system(size: 13, weight: .bold))
                        .foregroundColor(store.theme.textColor)
                        .padding(.horizontal, 14).padding(.vertical, 8)
                        .background(store.theme.surfaceColor)
                        .clipShape(Capsule())
                        .overlay(Capsule().stroke(store.theme.lineColor, lineWidth: 1))
                }
                .buttonStyle(.plain)
            }
            Text("Ваш локальный ID: \(store.offlineId)")
                .font(.system(size: 11))
                .foregroundColor(store.theme.mutedColor)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .vmCard()
    }

    private var vmuCard: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 8) {
                Image(systemName: "person.text.rectangle.fill")
                    .foregroundColor(store.theme.accentColor)
                Text("Ваша визитка VMU")
                    .font(.system(size: 14, weight: .bold))
                    .foregroundColor(store.theme.textColor)
                Spacer()
                if let p = store.profile {
                    Text(p.publicId)
                        .font(.system(size: 11, weight: .bold))
                        .foregroundColor(store.theme.accentColor)
                }
            }
            if let p = store.profile {
                Text("@\(p.username) • \(p.displayName)")
                    .font(.system(size: 12))
                    .foregroundColor(store.theme.mutedColor)
                Text("Поделитесь визиткой — друг вставит её в поиск, чтобы добавить вас. В чате можно отправлять треки и темы VM2.")
                    .font(.system(size: 11))
                    .foregroundColor(store.theme.mutedColor)
            }
            Button {
                store.copyToPasteboard(store.vmuCard(), label: "Визитка VMU скопирована")
            } label: {
                Label("Скопировать VMU-визитку", systemImage: "doc.on.doc.fill")
                    .font(.system(size: 12, weight: .bold))
                    .foregroundColor(store.theme.accentColor)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 9)
                    .background(store.theme.accentSoft)
                    .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
            }
            .buttonStyle(.plain)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .vmCard()
    }

    private var searchCard: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("Найти друга")
                .font(.system(size: 14, weight: .bold))
                .foregroundColor(store.theme.textColor)
            HStack(spacing: 8) {
                TextField("Логин, имя или визитка VMU:…", text: $store.peopleQuery)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled(true)
                    .submitLabel(.search)
                    .onSubmit { Task { await store.searchPeople() } }
                    .padding(11)
                    .background(store.theme.surfaceColor)
                    .clipShape(RoundedRectangle(cornerRadius: 11, style: .continuous))
                    .overlay(RoundedRectangle(cornerRadius: 11, style: .continuous).stroke(store.theme.lineColor, lineWidth: 1))
                    .foregroundColor(store.theme.textColor)
                Button {
                    Task { await store.searchPeople() }
                } label: {
                    Image(systemName: "magnifyingglass")
                        .font(.system(size: 14, weight: .bold))
                        .foregroundColor(Color.black)
                        .frame(width: 42, height: 42)
                        .background(store.theme.accentColor)
                        .clipShape(RoundedRectangle(cornerRadius: 11, style: .continuous))
                }
                .buttonStyle(.plain)
                .disabled(store.peopleSearching)
            }
            Text("Поиск идёт по публичному ID (VM-XXXXXX), логину и имени. Вставьте визитку VMU:… целиком.")
                .font(.system(size: 11))
                .foregroundColor(store.theme.mutedColor)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .vmCard()
    }

    private var peopleResultsCard: some View {
        VStack(alignment: .leading, spacing: 8) {
            if store.peopleSearching {
                LoadingRow()
            } else if !store.peopleError.isEmpty {
                ErrorBanner(text: store.peopleError)
            } else if store.peopleResults.isEmpty {
                Text("Никого не нашли. Проверьте раскладку или попросите у друга визитку VMU.")
                    .font(.system(size: 12))
                    .foregroundColor(store.theme.mutedColor)
                    .vmCard()
            } else {
                ForEach(store.peopleResults) { person in
                    personRow(person)
                }
            }
        }
    }

    private func personRow(_ person: VMProfile) -> some View {
        HStack(spacing: 10) {
            AvatarView(avatarUrl: person.avatarUrl, name: person.displayName, size: 40)
            VStack(alignment: .leading, spacing: 2) {
                Text(person.displayName)
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundColor(store.theme.textColor)
                    .lineLimit(1)
                Text("@\(person.username) • \(person.publicId)")
                    .font(.system(size: 11))
                    .foregroundColor(store.theme.mutedColor)
                    .lineLimit(1)
            }
            Spacer(minLength: 4)
            if let status = store.status(for: person.id) {
                switch status {
                case .accepted:
                    Image(systemName: "checkmark.circle.fill")
                        .foregroundColor(store.theme.accentColor)
                case .incoming:
                    Button("Принять") {
                        Task { await store.acceptFriend(person.id) }
                    }
                    .font(.system(size: 11, weight: .bold))
                    .buttonStyle(.borderedProminent)
                    .tint(store.theme.accentColor)
                    .controlSize(.mini)
                case .outgoing:
                    Text("Заявка отправлена")
                        .font(.system(size: 10, weight: .semibold))
                        .foregroundColor(store.theme.mutedColor)
                }
            } else {
                Button {
                    Task { await store.addFriend(person.id) }
                } label: {
                    Label("Добавить", systemImage: "person.badge.plus")
                        .font(.system(size: 11, weight: .bold))
                }
                .buttonStyle(.borderedProminent)
                .tint(store.theme.accentColor)
                .controlSize(.mini)
            }
        }
        .padding(10)
        .background(store.theme.cardColor)
        .clipShape(RoundedRectangle(cornerRadius: max(10, store.theme.cardRadius - 4), style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: max(10, store.theme.cardRadius - 4), style: .continuous).stroke(store.theme.lineColor, lineWidth: 1))
    }

    private var friendsSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                SectionTitle(title: "Мои друзья", systemImage: "person.2.fill", trailing: store.friends.isEmpty ? nil : "\(store.friends.count)")
                Button {
                    Task { await store.loadFriends() }
                } label: {
                    Image(systemName: "arrow.clockwise")
                        .font(.system(size: 13, weight: .bold))
                        .foregroundColor(store.theme.accentColor)
                }
                .buttonStyle(.plain)
            }
            if store.friendsLoading {
                LoadingRow()
            } else if !store.friendsError.isEmpty {
                ErrorBanner(text: store.friendsError)
            } else if store.friends.isEmpty {
                EmptyStateView(
                    icon: "person.2",
                    title: "Пока нет друзей",
                    subtitle: "Найдите друга по логину/ID или обменяйтесь визитками VMU"
                )
                .vmCard()
            } else {
                if !incoming.isEmpty {
                    Text("Входящие заявки")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundColor(store.theme.accentColor)
                    ForEach(incoming) { edge in
                        incomingRow(edge)
                    }
                }
                if !accepted.isEmpty {
                    Text("Друзья")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundColor(store.theme.mutedColor)
                    ForEach(accepted) { edge in
                        NavigationLink {
                            ChatView(peer: edge.peer)
                        } label: {
                            friendRow(edge.peer, badge: "В чат")
                        }
                        .buttonStyle(.plain)
                    }
                }
                if !outgoing.isEmpty {
                    Text("Исходящие заявки")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundColor(store.theme.mutedColor)
                    ForEach(outgoing) { edge in
                        outgoingRow(edge)
                    }
                }
            }
        }
        .padding(.top, 4)
    }

    private func incomingRow(_ edge: FriendEdge) -> some View {
        HStack(spacing: 10) {
            AvatarView(avatarUrl: edge.peer.avatarUrl, name: edge.peer.displayName, size: 40)
            VStack(alignment: .leading, spacing: 2) {
                Text(edge.peer.displayName)
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundColor(store.theme.textColor)
                    .lineLimit(1)
                Text("@\(edge.peer.username) • \(edge.peer.publicId)")
                    .font(.system(size: 11))
                    .foregroundColor(store.theme.mutedColor)
                    .lineLimit(1)
            }
            Spacer(minLength: 4)
            Button {
                Task { await store.acceptFriend(edge.peer.id) }
            } label: {
                Image(systemName: "checkmark")
                    .font(.system(size: 12, weight: .bold))
                    .foregroundColor(Color.black)
                    .frame(width: 32, height: 32)
                    .background(store.theme.accentColor)
                    .clipShape(Circle())
            }
            .buttonStyle(.plain)
            Button {
                Task { await store.removeFriend(edge.peer.id) }
            } label: {
                Image(systemName: "xmark")
                    .font(.system(size: 12, weight: .bold))
                    .foregroundColor(store.theme.mutedColor)
                    .frame(width: 32, height: 32)
                    .background(store.theme.surfaceColor)
                    .clipShape(Circle())
            }
            .buttonStyle(.plain)
        }
        .padding(10)
        .background(store.theme.cardColor)
        .clipShape(RoundedRectangle(cornerRadius: max(10, store.theme.cardRadius - 4), style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: max(10, store.theme.cardRadius - 4), style: .continuous).stroke(store.theme.accentColor.opacity(0.4), lineWidth: 1))
    }

    private func outgoingRow(_ edge: FriendEdge) -> some View {
        HStack(spacing: 10) {
            AvatarView(avatarUrl: edge.peer.avatarUrl, name: edge.peer.displayName, size: 40)
            VStack(alignment: .leading, spacing: 2) {
                Text(edge.peer.displayName)
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundColor(store.theme.textColor)
                    .lineLimit(1)
                Text("@\(edge.peer.username) • \(edge.peer.publicId)")
                    .font(.system(size: 11))
                    .foregroundColor(store.theme.mutedColor)
                    .lineLimit(1)
            }
            Spacer(minLength: 4)
            Text("Ожидает")
                .font(.system(size: 10, weight: .semibold))
                .foregroundColor(store.theme.mutedColor)
            Button {
                Task { await store.removeFriend(edge.peer.id) }
            } label: {
                Image(systemName: "xmark")
                    .font(.system(size: 11, weight: .bold))
                    .foregroundColor(store.theme.mutedColor)
                    .frame(width: 30, height: 30)
                    .background(store.theme.surfaceColor)
                    .clipShape(Circle())
            }
            .buttonStyle(.plain)
        }
        .padding(10)
        .background(store.theme.cardColor)
        .clipShape(RoundedRectangle(cornerRadius: max(10, store.theme.cardRadius - 4), style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: max(10, store.theme.cardRadius - 4), style: .continuous).stroke(store.theme.lineColor, lineWidth: 1))
    }

    private func friendRow(_ person: VMProfile, badge: String) -> some View {
        HStack(spacing: 10) {
            AvatarView(avatarUrl: person.avatarUrl, name: person.displayName, size: 42)
            VStack(alignment: .leading, spacing: 2) {
                Text(person.displayName)
                    .font(.system(size: 14, weight: .semibold))
                    .foregroundColor(store.theme.textColor)
                    .lineLimit(1)
                if !person.nowPlayingTitle.isEmpty {
                    Text("Слушает: \(person.nowPlayingTitle)" + (person.nowPlayingArtist.isEmpty ? "" : " — \(person.nowPlayingArtist)"))
                        .font(.system(size: 11))
                        .foregroundColor(store.theme.accentColor)
                        .lineLimit(1)
                } else {
                    Text("@\(person.username) • \(person.publicId)")
                        .font(.system(size: 11))
                        .foregroundColor(store.theme.mutedColor)
                        .lineLimit(1)
                }
            }
            Spacer(minLength: 4)
            Text(badge)
                .font(.system(size: 11, weight: .bold))
                .foregroundColor(store.theme.accentColor)
                .padding(.horizontal, 9).padding(.vertical, 5)
                .background(store.theme.accentSoft)
                .clipShape(Capsule())
        }
        .padding(10)
        .background(store.theme.cardColor)
        .clipShape(RoundedRectangle(cornerRadius: max(10, store.theme.cardRadius - 4), style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: max(10, store.theme.cardRadius - 4), style: .continuous).stroke(store.theme.lineColor, lineWidth: 1))
    }
}

struct ChatView: View {
    @EnvironmentObject var store: AppStore
    let peer: VMProfile
    @State private var draft = ""
    @State private var sending = false

    private var myId: String { store.api.session?.userId ?? "" }

    var body: some View {
        VStack(spacing: 0) {
            ScrollViewReader { proxy in
                ScrollView {
                    VStack(spacing: 8) {
                        peerHeader
                        if store.messagesLoading && store.messages.isEmpty {
                            LoadingRow()
                        } else if !store.messagesError.isEmpty && store.messages.isEmpty {
                            ErrorBanner(text: store.messagesError)
                        } else if store.messages.isEmpty {
                            EmptyStateView(
                                icon: "bubble.left.and.bubble.right",
                                title: "Сообщений пока нет",
                                subtitle: "Напишите первым или поделитесь текущим треком / темой VM2"
                            )
                        } else {
                            ForEach(store.messages) { message in
                                messageView(message)
                                    .id(message.id)
                            }
                        }
                        Color.clear.frame(height: 1).id("chat-bottom")
                    }
                    .padding(.horizontal, 12)
                    .padding(.top, 8)
                    .padding(.bottom, 10)
                }
                .onChange(of: store.messages.count) { _ in
                    withAnimation(.easeOut(duration: 0.2)) {
                        proxy.scrollTo("chat-bottom", anchor: .bottom)
                    }
                }
            }

            shareBar
            inputBar
        }
        .background(VMBackground())
        .navigationTitle(peer.displayName)
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItem(placement: .navigationBarTrailing) {
                Button {
                    Task { await store.loadMessages(silent: false) }
                } label: {
                    Image(systemName: "arrow.clockwise")
                        .foregroundColor(store.theme.accentColor)
                }
            }
        }
        .onAppear {
            if store.activePeer?.id != peer.id {
                store.openChat(with: peer)
            }
        }
        .onDisappear {
            store.leaveChat()
        }
    }

    private var peerHeader: some View {
        HStack(spacing: 10) {
            AvatarView(avatarUrl: peer.avatarUrl, name: peer.displayName, size: 38)
            VStack(alignment: .leading, spacing: 1) {
                Text(peer.displayName)
                    .font(.system(size: 13, weight: .bold))
                    .foregroundColor(store.theme.textColor)
                Text("@\(peer.username) • \(peer.publicId)")
                    .font(.system(size: 11))
                    .foregroundColor(store.theme.mutedColor)
            }
            Spacer()
        }
        .padding(10)
        .background(store.theme.cardColor)
        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
    }

    @ViewBuilder
    private func messageView(_ message: ChatMessage) -> some View {
        let mine = message.isMine(myId)
        HStack {
            if mine { Spacer(minLength: 40) }
            VStack(alignment: .leading, spacing: 6) {
                if message.msgType == "TRACK" {
                    trackCard(message)
                } else if message.msgType == "THEME" {
                    themeCard(message)
                } else {
                    Text(message.body.isEmpty ? "…" : message.body)
                        .font(.system(size: 14))
                        .foregroundColor(mine ? Color.black : store.theme.textColor)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
            .padding(message.msgType == "TEXT" ? 10 : 8)
            .background(mine ? store.theme.accentColor : store.theme.cardColor)
            .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .stroke(mine ? Color.clear : store.theme.lineColor, lineWidth: 1)
            )
            if !mine { Spacer(minLength: 40) }
        }
    }

    private func trackCard(_ message: ChatMessage) -> some View {
        let track = vmBuildSharedTrack(message: message)
        return VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 8) {
                ArtworkView(urlString: track.artworkUrl, size: 42, radius: 9, fontSize: 17)
                VStack(alignment: .leading, spacing: 2) {
                    Text(track.title)
                        .font(.system(size: 13, weight: .bold))
                        .foregroundColor(store.theme.textColor)
                        .lineLimit(1)
                    Text(track.artist.isEmpty ? "Трек из чата" : track.artist)
                        .font(.system(size: 11))
                        .foregroundColor(store.theme.mutedColor)
                        .lineLimit(1)
                }
            }
            Button {
                store.playTracks([track], at: 0)
                store.showToast("Играет: \(track.title)")
            } label: {
                Label("Слушать", systemImage: "play.fill")
                    .font(.system(size: 11, weight: .bold))
                    .foregroundColor(Color.black)
                    .padding(.horizontal, 10).padding(.vertical, 6)
                    .background(store.theme.accentColor)
                    .clipShape(Capsule())
            }
            .buttonStyle(.plain)
        }
        .padding(4)
        .background(store.theme.surfaceColor.opacity(0.6))
        .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
    }

    private func themeCard(_ message: ChatMessage) -> some View {
        let isVm2 = message.payloadJson.contains("VM2:") || message.payloadJson.hasPrefix("{")
        return VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 6) {
                Image(systemName: "paintpalette.fill")
                    .foregroundColor(store.theme.accentColor)
                Text("Тема VibeMusic")
                    .font(.system(size: 13, weight: .bold))
                    .foregroundColor(store.theme.textColor)
            }
            Text(isVm2 ? "Код VM2 — цвета, радиусы, раскладка плеера, HUD" : "Тема в формате VM1")
                .font(.system(size: 10))
                .foregroundColor(store.theme.mutedColor)
            Button {
                do {
                    _ = try store.applyVm2(message.payloadJson)
                } catch {
                    store.showToast(error.localizedDescription, isError: true)
                }
            } label: {
                Label("Применить тему", systemImage: "wand.and.stars")
                    .font(.system(size: 11, weight: .bold))
                    .foregroundColor(Color.black)
                    .padding(.horizontal, 10).padding(.vertical, 6)
                    .background(store.theme.accentColor)
                    .clipShape(Capsule())
            }
            .buttonStyle(.plain)
        }
        .padding(4)
        .background(store.theme.surfaceColor.opacity(0.6))
        .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
    }

    private var shareBar: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                Button {
                    Task { await store.shareCurrentTrackToChat() }
                } label: {
                    Label("Поделиться треком", systemImage: "music.note")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundColor(store.theme.textColor)
                        .padding(.horizontal, 11).padding(.vertical, 7)
                        .background(store.theme.cardColor)
                        .clipShape(Capsule())
                        .overlay(Capsule().stroke(store.theme.lineColor, lineWidth: 1))
                }
                .buttonStyle(.plain)
                .disabled(store.player.current == nil)

                Button {
                    Task { await store.shareThemeToChat() }
                } label: {
                    Label("Отправить тему VM2", systemImage: "paintpalette")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundColor(store.theme.textColor)
                        .padding(.horizontal, 11).padding(.vertical, 7)
                        .background(store.theme.cardColor)
                        .clipShape(Capsule())
                        .overlay(Capsule().stroke(store.theme.lineColor, lineWidth: 1))
                }
                .buttonStyle(.plain)
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 6)
        }
        .background(store.theme.surfaceColor.opacity(0.75))
    }

    private var inputBar: some View {
        HStack(spacing: 8) {
            TextField("Сообщение…", text: $draft, axis: .vertical)
                .lineLimit(1...4)
                .textInputAutocapitalization(.sentences)
                .padding(.horizontal, 12)
                .padding(.vertical, 9)
                .background(store.theme.cardColor)
                .clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 18, style: .continuous).stroke(store.theme.lineColor, lineWidth: 1))
                .foregroundColor(store.theme.textColor)
            Button {
                let text = draft
                draft = ""
                sending = true
                Task {
                    await store.sendChatText(text)
                    sending = false
                }
            } label: {
                Image(systemName: "paperplane.fill")
                    .font(.system(size: 15, weight: .bold))
                    .foregroundColor(Color.black)
                    .frame(width: 40, height: 40)
                    .background(draft.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? store.theme.mutedColor : store.theme.accentColor)
                    .clipShape(Circle())
            }
            .buttonStyle(.plain)
            .disabled(draft.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || sending)
        }
        .padding(.horizontal, 10)
        .padding(.vertical, 8)
        .background(store.theme.surfaceColor)
        .overlay(alignment: .top) {
            Rectangle().fill(store.theme.lineColor).frame(height: 1)
        }
    }
}
