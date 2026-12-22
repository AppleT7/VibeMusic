import SwiftUI

@main
struct VibeMusicApp: App {
    @StateObject private var store = AppStore()

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(store)
                .preferredColorScheme(.dark)
                .tint(store.theme.accentColor)
        }
    }
}

struct MiniInset<Content: View>: View {
    @EnvironmentObject var store: AppStore
    @Binding var showPlayer: Bool
    let content: Content

    init(showPlayer: Binding<Bool>, @ViewBuilder content: () -> Content) {
        self._showPlayer = showPlayer
        self.content = content()
    }

    var body: some View {
        content.safeAreaInset(edge: .bottom, spacing: 0) {
            if store.player.current != nil {
                MiniPlayerView(showPlayer: $showPlayer)
                    .padding(.horizontal, 10)
                    .padding(.bottom, 6)
            }
        }
    }
}

struct RootView: View {
    @EnvironmentObject var store: AppStore
    @Environment(\.openURL) private var openURL
    @State private var showPlayer = false
    @State private var dismissedUpdateBannerVersion = ""

    var body: some View {
        ZStack(alignment: .top) {
            TabView(selection: $store.selectedTab) {
                MiniInset(showPlayer: $showPlayer) {
                    HomeView(showPlayer: $showPlayer)
                }
                .tabItem { Label("Главная", systemImage: "house.fill") }
                .tag(0)

                NavigationStack {
                    MiniInset(showPlayer: $showPlayer) {
                        ChartsView()
                    }
                }
                .tabItem { Label("Чарты", systemImage: "chart.bar.fill") }
                .tag(1)

                NavigationStack {
                    MiniInset(showPlayer: $showPlayer) {
                        SearchView()
                    }
                }
                .tabItem { Label("Поиск", systemImage: "magnifyingglass") }
                .tag(2)

                NavigationStack {
                    MiniInset(showPlayer: $showPlayer) {
                        SocialView()
                    }
                }
                .tabItem { Label("Друзья", systemImage: "person.2.fill") }
                .tag(3)

                NavigationStack {
                    MiniInset(showPlayer: $showPlayer) {
                        MoreView()
                    }
                }
                .tabItem { Label("Ещё", systemImage: "square.grid.2x2.fill") }
                .tag(4)
            }
            .tint(store.theme.accentColor)

            VStack(spacing: 8) {
                if let update = store.availableAppUpdate,
                   dismissedUpdateBannerVersion != update.version {
                    HStack(spacing: 10) {
                        Image(systemName: "arrow.down.circle.fill")
                            .font(.system(size: 19, weight: .semibold))
                            .foregroundColor(store.theme.accentColor)
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Вышло обновление VibeMusic")
                                .font(.system(size: 13, weight: .bold))
                                .foregroundColor(store.theme.textColor)
                            Text("Доступна версия \(update.version)")
                                .font(.system(size: 11))
                                .foregroundColor(store.theme.mutedColor)
                        }
                        Spacer(minLength: 4)
                        Button {
                            openURL(update.releaseURL)
                        } label: {
                            Text("Открыть")
                                .font(.system(size: 12, weight: .bold))
                                .foregroundColor(Color.black)
                                .padding(.horizontal, 11)
                                .padding(.vertical, 8)
                                .background(store.theme.accentColor)
                                .clipShape(Capsule())
                        }
                        .buttonStyle(.plain)
                        Button {
                            dismissedUpdateBannerVersion = update.version
                        } label: {
                            Image(systemName: "xmark")
                                .font(.system(size: 11, weight: .bold))
                                .foregroundColor(store.theme.mutedColor)
                                .frame(width: 26, height: 30)
                        }
                        .buttonStyle(.plain)
                    }
                    .padding(11)
                    .background(store.theme.cardColor)
                    .clipShape(RoundedRectangle(cornerRadius: 13, style: .continuous))
                    .overlay(RoundedRectangle(cornerRadius: 13, style: .continuous).stroke(store.theme.lineColor, lineWidth: 1))
                    .shadow(color: Color.black.opacity(0.2), radius: 10, y: 4)
                    .transition(.move(edge: .top).combined(with: .opacity))
                }
                if let toast = store.toast {
                    ToastView(toast: toast)
                        .transition(.move(edge: .top).combined(with: .opacity))
                }
            }
            .padding(.horizontal, 10)
            .padding(.top, 6)
            .frame(maxWidth: .infinity)
            .zIndex(10)
        }
        .animation(.easeInOut(duration: 0.2), value: store.toast)
        .onOpenURL { url in
            guard url.scheme == "vibemusic", url.host == "auth", url.path == "/callback" else { return }
            let callbackParams = URLComponents(url: url, resolvingAgainstBaseURL: false)?.queryItems ?? []
            let values = Dictionary(callbackParams.map { ($0.name, $0.value ?? "") }, uniquingKeysWith: { first, _ in first })
            if let error = values["error_description"] ?? values["error"] {
                store.failGoogleOAuth(error)
                return
            }
            guard let code = values["code"], !code.isEmpty else {
                store.failGoogleOAuth("Google не вернул код авторизации. Попробуйте ещё раз.")
                return
            }
            Task {
                await store.completeGoogleOAuth(code: code)
            }
        }
        .sheet(isPresented: Binding(
            get: { store.authStep != nil },
            set: { presented in if !presented { store.closeAuth() } }
        )) {
            AuthView().environmentObject(store)
        }
        .fullScreenCover(isPresented: $showPlayer) {
            PlayerView().environmentObject(store)
        }
    }
}

struct MiniPlayerView: View {
    @EnvironmentObject var store: AppStore
    @Binding var showPlayer: Bool

    var body: some View {
        if let cur = store.player.current {
            VStack(spacing: 0) {
                GeometryReader { geo in
                    let fraction = store.player.duration > 0 ? min(1, max(0, store.player.currentTime / store.player.duration)) : 0
                    ZStack(alignment: .leading) {
                        Rectangle().fill(store.theme.lineColor)
                        Rectangle().fill(store.theme.accentColor)
                            .frame(width: geo.size.width * CGFloat(fraction))
                    }
                }
                .frame(height: 2.5)

                HStack(spacing: 10) {
                    Button {
                        showPlayer = true
                    } label: {
                        HStack(spacing: 10) {
                            ArtworkView(urlString: cur.artworkUrl, size: 42, radius: 9, fontSize: 18)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(cur.title)
                                    .font(.system(size: 13, weight: .bold))
                                    .foregroundColor(store.theme.textColor)
                                    .lineLimit(1)
                                Text(store.player.isLoading ? "загрузка…" : cur.artist)
                                    .font(.system(size: 11))
                                    .foregroundColor(store.theme.mutedColor)
                                    .lineLimit(1)
                            }
                        }
                    }
                    .buttonStyle(.plain)

                    Spacer(minLength: 4)

                    Button {
                        store.player.previous()
                    } label: {
                        Image(systemName: "backward.fill")
                            .foregroundColor(store.theme.textColor)
                            .frame(width: 30, height: 34)
                    }
                    .buttonStyle(.plain)

                    Button {
                        store.player.togglePlay()
                    } label: {
                        ZStack {
                            Circle().fill(store.theme.accentColor)
                            if store.player.isLoading {
                                ProgressView().tint(Color.black).scaleEffect(0.7)
                            } else {
                                Image(systemName: store.player.isPlaying ? "pause.fill" : "play.fill")
                                    .font(.system(size: 14, weight: .bold))
                                    .foregroundColor(Color.black)
                            }
                        }
                        .frame(width: 36, height: 36)
                    }
                    .buttonStyle(.plain)

                    Button {
                        store.player.next()
                    } label: {
                        Image(systemName: "forward.fill")
                            .foregroundColor(store.theme.textColor)
                            .frame(width: 30, height: 34)
                    }
                    .buttonStyle(.plain)

                    Button {
                        showPlayer = true
                    } label: {
                        Image(systemName: "chevron.up")
                            .font(.system(size: 14, weight: .bold))
                            .foregroundColor(store.theme.mutedColor)
                            .frame(width: 26, height: 34)
                    }
                    .buttonStyle(.plain)
                }
                .padding(.horizontal, 10)
                .padding(.vertical, 8)
            }
            .background(store.theme.surfaceColor)
            .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .stroke(store.theme.lineColor, lineWidth: 1)
            )
            .shadow(color: Color.black.opacity(0.35), radius: 14, y: 6)
        }
    }
}
