import SwiftUI

/// Share the currently playing / selected track: send it to a friend in chat
/// (TRACK message) or copy its title and link.
struct ShareTrackSheet: View {
    @EnvironmentObject var store: AppStore
    @Environment(\.dismiss) private var dismiss
    let track: VMTrack
    @State private var copied = false

    private var friends: [FriendEdge] {
        store.friends.filter { $0.status == .accepted }
    }

    private var shareLink: String {
        if !track.webpageUrl.isEmpty { return track.webpageUrl }
        if !track.streamUrl.isEmpty { return track.streamUrl }
        return ""
    }

    var body: some View {
        ZStack {
            VMBackground()
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    HStack {
                        Text("Поделиться треком")
                            .font(.system(size: 19, weight: .heavy))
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

                    HStack(spacing: 10) {
                        ArtworkView(urlString: track.artworkUrl, size: 54, radius: 11, fontSize: 21)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(track.title)
                                .font(.system(size: 15, weight: .bold))
                                .foregroundColor(store.theme.textColor)
                                .lineLimit(2)
                            Text(track.artist)
                                .font(.system(size: 12))
                                .foregroundColor(store.theme.mutedColor)
                                .lineLimit(1)
                            if !track.source.isEmpty {
                                Text(track.source + (track.isPreview ? " • превью 30 сек" : ""))
                                    .font(.system(size: 10))
                                    .foregroundColor(store.theme.accentColor)
                            }
                        }
                        Spacer(minLength: 0)
                    }
                    .vmCard()

                    Button {
                        let text = track.artist + " — " + track.title + (shareLink.isEmpty ? "" : "\n" + shareLink)
                        store.copyToPasteboard(text, label: "Трек скопирован")
                        copied = true
                    } label: {
                        HStack(spacing: 8) {
                            Image(systemName: copied ? "checkmark.circle.fill" : "doc.on.doc.fill")
                                .foregroundColor(store.theme.accentColor)
                            Text(copied ? "Скопировано" : "Скопировать название и ссылку")
                                .font(.system(size: 13, weight: .bold))
                                .foregroundColor(store.theme.textColor)
                            Spacer()
                        }
                        .padding(12)
                        .background(store.theme.cardColor)
                        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                        .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).stroke(store.theme.lineColor, lineWidth: 1))
                    }
                    .buttonStyle(.plain)

                    if !store.isLoggedIn {
                        VStack(alignment: .leading, spacing: 8) {
                            Text("Войдите, чтобы отправить трек другу в чат VibeMusic.")
                                .font(.system(size: 12))
                                .foregroundColor(store.theme.mutedColor)
                            Button {
                                dismiss()
                                store.showAuth(.login)
                            } label: {
                                PrimaryButtonLabel(title: "Войти", systemImage: "person.crop.circle")
                            }
                            .buttonStyle(.borderedProminent)
                            .tint(store.theme.accentColor)
                        }
                        .vmCard()
                    } else {
                        Text("Отправить другу в чат")
                            .font(.system(size: 13, weight: .bold))
                            .foregroundColor(store.theme.textColor)
                        if friends.isEmpty {
                            EmptyStateView(
                                icon: "person.2",
                                title: "Пока нет друзей",
                                subtitle: "Добавьте друга во вкладке «Друзья», чтобы отправлять треки и темы"
                            )
                            .vmCard()
                        } else {
                            ForEach(friends) { edge in
                                Button {
                                    Task {
                                        await store.sendTrackToFriend(peerId: edge.peer.id, track: track)
                                        dismiss()
                                    }
                                } label: {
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
                                        Spacer()
                                        Image(systemName: "paperplane.fill")
                                            .foregroundColor(store.theme.accentColor)
                                    }
                                    .padding(10)
                                    .background(store.theme.cardColor)
                                    .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                                    .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).stroke(store.theme.lineColor, lineWidth: 1))
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }
                }
                .padding(16)
            }
        }
        .presentationDetents([.medium, .large])
        .preferredColorScheme(.dark)
    }
}
