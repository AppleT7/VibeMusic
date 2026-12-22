import SwiftUI

extension VMTheme {
    var mutedColor: Color { textColor.opacity(0.62) }
    var lineColor: Color { textColor.opacity(0.1) }
    var accentSoft: Color { accentColor.opacity(0.16) }
}

struct CardBackground: ViewModifier {
    @EnvironmentObject var store: AppStore
    var padding: CGFloat = 14
    func body(content: Content) -> some View {
        content
            .padding(padding)
            .background(store.theme.cardColor)
            .clipShape(RoundedRectangle(cornerRadius: store.theme.cardRadius, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: store.theme.cardRadius, style: .continuous)
                    .stroke(store.theme.lineColor, lineWidth: 1)
            )
    }
}

extension View {
    func vmCard(padding: CGFloat = 14) -> some View {
        modifier(CardBackground(padding: padding))
    }

    func vmScreenBackground() -> some View {
        background(VMBackground())
    }
}

struct VMBackground: View {
    @EnvironmentObject var store: AppStore
    var body: some View {
        ZStack {
            store.theme.bgColor
            RadialGradient(
                colors: [store.theme.accentColor.opacity(0.22), Color.clear],
                center: .top, startRadius: 10, endRadius: 420
            )
        }
        .ignoresSafeArea()
    }
}

struct ArtworkView: View {
    @EnvironmentObject var store: AppStore
    let urlString: String
    var size: CGFloat = 54
    var radius: CGFloat = 12
    var fontSize: CGFloat = 22

    var body: some View {
        Group {
            if let url = URL(string: urlString), urlString.hasPrefix("http") {
                AsyncImage(url: url) { phase in
                    if let image = phase.image {
                        image.resizable().scaledToFill()
                    } else {
                        placeholder
                    }
                }
            } else {
                placeholder
            }
        }
        .frame(width: size, height: size)
        .clipShape(RoundedRectangle(cornerRadius: radius, style: .continuous))
        .background(store.theme.surfaceColor)
    }

    private var placeholder: some View {
        ZStack {
            store.theme.surfaceColor
            Image(systemName: "music.note")
                .font(.system(size: fontSize, weight: .semibold))
                .foregroundColor(store.theme.accentColor)
        }
    }
}

struct AvatarView: View {
    @EnvironmentObject var store: AppStore
    let avatarUrl: String
    let name: String
    var size: CGFloat = 42

    var body: some View {
        Group {
            if let url = URL(string: avatarUrl), avatarUrl.hasPrefix("http") {
                AsyncImage(url: url) { phase in
                    if let image = phase.image {
                        image.resizable().scaledToFill()
                    } else {
                        initials
                    }
                }
            } else {
                initials
            }
        }
        .frame(width: size, height: size)
        .clipShape(Circle())
        .background(store.theme.surfaceColor)
    }

    private var initials: some View {
        ZStack {
            store.theme.surfaceColor
            Text(String((name.isEmpty ? "V" : name).prefix(1)).uppercased())
                .font(.system(size: size * 0.4, weight: .bold))
                .foregroundColor(store.theme.accentColor)
        }
    }
}

struct TrackRowView: View {
    @EnvironmentObject var store: AppStore
    let track: VMTrack
    var rank: Int? = nil
    var subtitle: String? = nil
    var onPlay: () -> Void
    var onShare: (() -> Void)? = nil
    var onOpenSource: (() -> Void)? = nil
    var onDownload: (() -> Void)? = nil

    private var isCurrent: Bool { store.player.current?.id == track.id }
    private var isPlaying: Bool { isCurrent && store.player.isPlaying }

    var body: some View {
        HStack(spacing: 10) {
            if let rank = rank {
                Text("\(rank)")
                    .font(.system(size: 13, weight: .bold))
                    .foregroundColor(store.theme.mutedColor)
                    .frame(width: 22, alignment: .trailing)
            }
            ArtworkView(urlString: track.artworkUrl, size: 52)
            VStack(alignment: .leading, spacing: 3) {
                Text(track.title)
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundColor(store.theme.textColor)
                    .lineLimit(1)
                ArtistLinksRow(rawArtist: track.artist, suffix: track.album.isEmpty ? "" : " • " + track.album, color: store.theme.mutedColor, fontSize: 12)
                if let sub = subtitle ?? (track.source.isEmpty ? nil : track.source) {
                    Text(sub)
                        .font(.system(size: 11))
                        .foregroundColor(store.theme.mutedColor.opacity(0.85))
                        .lineLimit(1)
                }
            }
            Spacer(minLength: 4)
            if let onShare = onShare {
                Button(action: onShare) {
                    Image(systemName: "square.and.arrow.up")
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundColor(store.theme.mutedColor)
                        .frame(width: 32, height: 32)
                }
                .buttonStyle(.plain)
            }
            if let onOpenSource = onOpenSource {
                Button(action: onOpenSource) {
                    Image(systemName: "arrow.up.right.square")
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundColor(store.theme.mutedColor)
                        .frame(width: 30, height: 32)
                }
                .buttonStyle(.plain)
            }
            if let onDownload = onDownload, track.canDownload == true {
                Button(action: onDownload) {
                    Image(systemName: "arrow.down.to.line")
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundColor(store.theme.accentColor)
                        .frame(width: 30, height: 32)
                }
                .buttonStyle(.plain)
            }
            Button(action: onPlay) {
                ZStack {
                    Circle().fill(isCurrent ? store.theme.accentColor : store.theme.surfaceColor)
                    Image(systemName: isPlaying ? "pause.fill" : "play.fill")
                        .font(.system(size: 13, weight: .bold))
                        .foregroundColor(isCurrent ? Color.black : store.theme.accentColor)
                }
                .frame(width: 36, height: 36)
            }
            .buttonStyle(.plain)
        }
        .padding(10)
        .background(
            RoundedRectangle(cornerRadius: max(10, store.theme.cardRadius - 4), style: .continuous)
                .fill(isCurrent ? store.theme.accentSoft : store.theme.cardColor)
        )
        .overlay(
            RoundedRectangle(cornerRadius: max(10, store.theme.cardRadius - 4), style: .continuous)
                .stroke(isCurrent ? store.theme.accentColor.opacity(0.5) : store.theme.lineColor, lineWidth: 1)
        )
    }
}

struct SectionTitle: View {
    @EnvironmentObject var store: AppStore
    let title: String
    var systemImage: String? = nil
    var trailing: String? = nil

    var body: some View {
        HStack(spacing: 6) {
            if let icon = systemImage {
                Image(systemName: icon).foregroundColor(store.theme.accentColor)
            }
            Text(title)
                .font(.system(size: 18, weight: .heavy))
                .foregroundColor(store.theme.textColor)
            Spacer()
            if let trailing = trailing {
                Text(trailing)
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundColor(store.theme.mutedColor)
            }
        }
    }
}

struct ToastView: View {
    @EnvironmentObject var store: AppStore
    let toast: VMToast

    var body: some View {
        Text(toast.message)
            .font(.system(size: 13, weight: .semibold))
            .foregroundColor(toast.isError ? Color(red: 1, green: 0.8, blue: 0.8) : store.theme.textColor)
            .multilineTextAlignment(.center)
            .padding(.horizontal, 16)
            .padding(.vertical, 10)
            .background(toast.isError ? Color(red: 0.27, green: 0.1, blue: 0.1) : store.theme.cardColor)
            .clipShape(Capsule())
            .overlay(Capsule().stroke(store.theme.lineColor, lineWidth: 1))
            .shadow(color: Color.black.opacity(0.4), radius: 14, y: 6)
            .padding(.horizontal, 20)
    }
}

struct ErrorBanner: View {
    let text: String
    var body: some View {
        Text(text)
            .font(.system(size: 12, weight: .medium))
            .foregroundColor(Color(red: 1, green: 0.78, blue: 0.78))
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(10)
            .background(Color.red.opacity(0.16))
            .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
    }
}

struct InfoBanner: View {
    @EnvironmentObject var store: AppStore
    let text: String
    var body: some View {
        Text(text)
            .font(.system(size: 12))
            .foregroundColor(store.theme.mutedColor)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(10)
            .background(store.theme.accentSoft)
            .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
    }
}

struct PrimaryButtonLabel: View {
    let title: String
    var systemImage: String? = nil
    var body: some View {
        HStack(spacing: 6) {
            if let icon = systemImage { Image(systemName: icon) }
            Text(title).font(.system(size: 14, weight: .bold))
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 11)
        .padding(.horizontal, 12)
    }
}

struct EmptyStateView: View {
    @EnvironmentObject var store: AppStore
    let icon: String
    let title: String
    var subtitle: String = ""

    var body: some View {
        VStack(spacing: 8) {
            Image(systemName: icon)
                .font(.system(size: 34, weight: .medium))
                .foregroundColor(store.theme.accentColor.opacity(0.85))
            Text(title)
                .font(.system(size: 15, weight: .semibold))
                .foregroundColor(store.theme.textColor)
                .multilineTextAlignment(.center)
            if !subtitle.isEmpty {
                Text(subtitle)
                    .font(.system(size: 12))
                    .foregroundColor(store.theme.mutedColor)
                    .multilineTextAlignment(.center)
            }
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 26)
        .padding(.horizontal, 12)
    }
}

struct LoadingRow: View {
    @EnvironmentObject var store: AppStore
    var body: some View {
        HStack {
            Spacer()
            ProgressView().tint(store.theme.accentColor)
            Spacer()
        }
        .padding(.vertical, 18)
    }
}

struct ArtistLinksRow: View {
    @EnvironmentObject var store: AppStore
    let rawArtist: String
    var suffix: String = ""
    let color: Color
    let fontSize: CGFloat

    var body: some View {
        let parts = VMArtistSplitter.split(rawArtist)
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 0) {
                ForEach(Array(parts.enumerated()), id: \.offset) { idx, name in
                    Button {
                        store.searchQuery = name
                        store.selectedTab = .search
                        Task { await store.runSearch() }
                    } label: {
                        Text(name)
                            .font(.system(size: fontSize))
                            .foregroundColor(color)
                            .lineLimit(1)
                    }
                    .buttonStyle(.plain)
                    if idx < parts.count - 1 {
                        Text(", ")
                            .font(.system(size: fontSize))
                            .foregroundColor(color.opacity(0.75))
                    }
                }
                if !suffix.isEmpty {
                    Text(suffix)
                        .font(.system(size: fontSize))
                        .foregroundColor(color.opacity(0.75))
                        .lineLimit(1)
                }
            }
        }
    }
}
