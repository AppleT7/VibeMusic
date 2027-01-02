import SwiftUI

struct HomeView: View {
    @EnvironmentObject var store: AppStore
    @Binding var showPlayer: Bool
    @State private var shareTrack: VMTrack? = nil

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    heroCard
                    if !store.isLoggedIn { authCard }
                    chartSection
                    communitySection
                    supportCard
                }
                .padding(.horizontal, 14)
                .padding(.top, 8)
                .padding(.bottom, 22)
            }
            .background(VMBackground())
            .navigationTitle("VibeMusic")
            .navigationBarTitleDisplayMode(.inline)
            .task {
                if store.chartItems.isEmpty { await store.loadCharts() }
                if !store.communityLoaded { await store.loadCommunity() }
            }
            .refreshable {
                await store.loadCharts()
                await store.loadCommunity()
            }
            .sheet(item: $shareTrack) { track in
                ShareTrackSheet(track: track).environmentObject(store)
            }
        }
    }

    private var heroCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("Музыка на своей волне")
                .font(.system(size: 25, weight: .black))
                .foregroundColor(store.theme.textColor)
            Text("VibeMusic — бесплатный плеер: чарты мира и РФ, общий чарт независимых авторов, друзья и чат, 2FA-аккаунт с ID VM-XXXXXX и HUD-темы VM2:. Фоновая музыка и управление с экрана блокировки.")
                .font(.system(size: 13))
                .foregroundColor(store.theme.textColor.opacity(0.82))
                .fixedSize(horizontal: false, vertical: true)
            HStack(spacing: 8) {
                NavigationLink(destination: CommunityView()) {
                    Label("Общий чарт", systemImage: "music.note.list")
                        .font(.system(size: 13, weight: .bold))
                        .foregroundColor(Color.black)
                        .padding(.horizontal, 12).padding(.vertical, 8)
                        .background(store.theme.accentColor)
                        .clipShape(Capsule())
                }
                NavigationLink(destination: ThemesView()) {
                    Label("Темы VM2", systemImage: "paintpalette.fill")
                        .font(.system(size: 13, weight: .bold))
                        .foregroundColor(store.theme.textColor)
                        .padding(.horizontal, 12).padding(.vertical, 8)
                        .background(store.theme.surfaceColor)
                        .clipShape(Capsule())
                        .overlay(Capsule().stroke(store.theme.lineColor, lineWidth: 1))
                }
            }
            .padding(.top, 2)
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(
            ZStack {
                store.theme.cardColor
                RadialGradient(colors: [store.theme.accentColor.opacity(0.35), Color.clear], center: .topLeading, startRadius: 4, endRadius: 260)
            }
        )
        .clipShape(RoundedRectangle(cornerRadius: store.theme.cardRadius + 4, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: store.theme.cardRadius + 4, style: .continuous)
                .stroke(store.theme.accentColor.opacity(0.3), lineWidth: 1)
        )
    }

    private var authCard: some View {
        VStack(alignment: .leading, spacing: 9) {
            Text("Аккаунт VibeMusic")
                .font(.system(size: 16, weight: .bold))
                .foregroundColor(store.theme.textColor)
            Text("Вход по почте и паролю с кодом подтверждения на почту.")
                .font(.system(size: 12))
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
        }
        .vmCard()
    }

    private var chartSection: some View {
        VStack(alignment: .leading, spacing: 9) {
            HStack {
                SectionTitle(title: "В тренде • \(store.chartRegion)", systemImage: "chart.bar.fill")
                Spacer()
                if !store.chartItems.isEmpty {
                    Button {
                        store.playTracks(Array(store.chartItems.prefix(5)), at: 0)
                    } label: {
                        Label("Слушать", systemImage: "play.fill")
                            .font(.system(size: 12, weight: .bold))
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(store.theme.accentColor)
                    .controlSize(.small)
                }
            }
            if store.chartsLoading && store.chartItems.isEmpty {
                LoadingRow()
            } else if !store.chartsError.isEmpty && store.chartItems.isEmpty {
                ErrorBanner(text: store.chartsError)
                Button("Повторить") {
                    Task { await store.loadCharts() }
                }
                .buttonStyle(.bordered)
                .tint(store.theme.accentColor)
            } else if store.chartItems.isEmpty {
                EmptyStateView(icon: "waveform", title: "Чарты загружаются при подключении к сети")
            } else {
                VStack(spacing: 8) {
                    ForEach(store.chartItems.prefix(5).indices, id: \.self) { idx in
                        let track = store.chartItems[idx]
                        TrackRowView(
                            track: track,
                            rank: idx + 1,
                            subtitle: track.source + (track.isPreview ? " • превью 30 сек" : ""),
                            onPlay: { store.playTracks(Array(store.chartItems.prefix(5)), at: idx) },
                            onShare: { shareTrack = track }
                        )
                    }
                }
                NavigationLink(destination: ChartsView()) {
                    Text("Все 50 треков чарта")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundColor(store.theme.accentColor)
                }
            }
        }
    }

    private var communitySection: some View {
        VStack(alignment: .leading, spacing: 9) {
            HStack {
                SectionTitle(title: "Выложенные здесь", systemImage: "music.note.house.fill")
                Spacer()
                NavigationLink(destination: CommunityView()) {
                    Text("Открыть")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundColor(store.theme.accentColor)
                }
            }
            if store.communityLoading && store.communityItems.isEmpty {
                LoadingRow()
            } else if store.communityItems.isEmpty {
                Text("Пока нет одобренных треков — станьте первым автором общего чарта.")
                    .font(.system(size: 12))
                    .foregroundColor(store.theme.mutedColor)
                    .vmCard()
            } else {
                VStack(spacing: 8) {
                    ForEach(store.communityItems.prefix(3).indices, id: \.self) { idx in
                        let item = store.communityItems[idx]
                        TrackRowView(
                            track: item.asTrack(),
                            subtitle: (item.genre.isEmpty ? "Общий чарт" : item.genre) + (item.artistVerified ? " • ✔ подтверждён" : ""),
                            onPlay: { store.playCommunity(at: idx) }
                        )
                    }
                }
            }
        }
    }

    private var supportCard: some View {
        VStack(alignment: .leading, spacing: 8) {
            Text("Поддержка")
                .font(.system(size: 16, weight: .bold))
                .foregroundColor(store.theme.textColor)
            Text("Вопросы, баги, идеи и обновления — в Telegram.")
                .font(.system(size: 12))
                .foregroundColor(store.theme.mutedColor)
            Link(destination: AppConfig.supportTelegramURL) {
                Label("@VAYRO012", systemImage: "paperplane.fill")
                    .font(.system(size: 13, weight: .bold))
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .vmCard()
    }
}

struct ChartsView: View {
    @EnvironmentObject var store: AppStore
    @State private var shareTrack: VMTrack? = nil

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                Text("Чарты")
                    .font(.system(size: 26, weight: .heavy))
                    .foregroundColor(store.theme.textColor)
                Text("Объединённые рейтинги и чарты отдельных музыкальных площадок.")
                    .font(.system(size: 12))
                    .foregroundColor(store.theme.mutedColor)

                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(MusicDiscoveryAPI.chartPlatforms, id: \.id) { platform in
                            let active = store.chartPlatform == platform.id
                            Button {
                                Task { await store.loadCharts(platform: platform.id) }
                            } label: {
                                Text(platform.label)
                                    .font(.system(size: 12, weight: .semibold))
                                    .foregroundColor(active ? Color.black : store.theme.textColor)
                                    .padding(.horizontal, 12)
                                    .padding(.vertical, 8)
                                    .background(active ? store.theme.accentColor : store.theme.cardColor)
                                    .clipShape(Capsule())
                                    .overlay(Capsule().stroke(active ? Color.clear : store.theme.lineColor, lineWidth: 1))
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }

                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(ITunesAPI.regions.indices, id: \.self) { ri in
                            let region = ITunesAPI.regions[ri]
                            let active = store.chartRegion == region.label
                            Button {
                                Task { await store.loadCharts(region: region.label, platform: store.chartPlatform) }
                            } label: {
                                Text(region.label)
                                    .font(.system(size: 13, weight: .semibold))
                                    .foregroundColor(active ? Color.black : store.theme.textColor)
                                    .padding(.horizontal, 13)
                                    .padding(.vertical, 8)
                                    .background(active ? store.theme.accentColor : store.theme.cardColor)
                                    .clipShape(Capsule())
                                    .overlay(Capsule().stroke(active ? Color.clear : store.theme.lineColor, lineWidth: 1))
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }

                HStack(spacing: 8) {
                    Button {
                        let playable = store.chartItems.filter { !$0.streamUrl.isEmpty }
                        if !playable.isEmpty {
                            store.playTracks(playable, at: 0)
                        } else if let first = store.chartItems.first {
                            store.openSource(first)
                        }
                    } label: {
                        Label("Слушать доступные", systemImage: "play.fill")
                            .font(.system(size: 13, weight: .bold))
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(store.theme.accentColor)
                    .disabled(store.chartItems.isEmpty)

                    Button {
                        Task { await store.loadCharts() }
                    } label: {
                        Label("Обновить", systemImage: "arrow.clockwise")
                            .font(.system(size: 13, weight: .semibold))
                    }
                    .buttonStyle(.bordered)
                    .tint(store.theme.accentColor)
                    Spacer()
                }

                if store.chartsLoading && store.chartItems.isEmpty { LoadingRow() }
                if !store.chartsError.isEmpty { ErrorBanner(text: store.chartsError) }
                if !store.chartsLoading && store.chartItems.isEmpty {
                    EmptyStateView(icon: "chart.bar", title: "Чарт пуст")
                }
                VStack(spacing: 8) {
                    ForEach(store.chartItems.indices, id: \.self) { idx in
                        let track = store.chartItems[idx]
                        TrackRowView(
                            track: track,
                            rank: idx + 1,
                            subtitle: track.source + (track.isPreview ? " • превью 30 сек" : ""),
                            onPlay: { store.playTracks(store.chartItems, at: idx) },
                            onShare: { shareTrack = track },
                            onOpenSource: { store.openSource(track) }
                        )
                    }
                }
            }
            .padding(.horizontal, 14)
            .padding(.top, 8)
            .padding(.bottom, 22)
        }
        .background(VMBackground())
        .navigationTitle("Чарты")
        .navigationBarTitleDisplayMode(.inline)
        .task {
            if store.chartItems.isEmpty { await store.loadCharts() }
        }
        .refreshable { await store.loadCharts() }
        .sheet(item: $shareTrack) { track in
            ShareTrackSheet(track: track).environmentObject(store)
        }
    }
}

struct SearchView: View {
    @EnvironmentObject var store: AppStore
    @State private var shareTrack: VMTrack? = nil

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                Text("Поиск")
                    .font(.system(size: 26, weight: .heavy))
                    .foregroundColor(store.theme.textColor)
                HStack(spacing: 8) {
                    TextField("Трек, артист, альбом…", text: $store.searchQuery)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled(true)
                        .submitLabel(.search)
                        .onSubmit { Task { await store.runSearch() } }
                        .padding(12)
                        .background(store.theme.surfaceColor)
                        .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                        .overlay(
                            RoundedRectangle(cornerRadius: 12, style: .continuous)
                                .stroke(store.theme.lineColor, lineWidth: 1)
                        )
                        .foregroundColor(store.theme.textColor)
                    Button {
                        Task { await store.runSearch() }
                    } label: {
                        Image(systemName: "magnifyingglass")
                            .font(.system(size: 15, weight: .bold))
                            .foregroundColor(Color.black)
                            .frame(width: 44, height: 44)
                            .background(store.theme.accentColor)
                            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                    }
                    .buttonStyle(.plain)
                    .disabled(store.searchLoading)
                }

                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(MusicDiscoveryAPI.searchProviders, id: \.id) { provider in
                            let active = store.searchProvider == provider.id
                            Button {
                                store.searchProvider = provider.id
                                if store.searchPerformed {
                                    Task { await store.runSearch() }
                                }
                            } label: {
                                Text(provider.label)
                                    .font(.system(size: 12, weight: .semibold))
                                    .foregroundColor(active ? Color.black : store.theme.textColor)
                                    .padding(.horizontal, 12)
                                    .padding(.vertical, 8)
                                    .background(active ? store.theme.accentColor : store.theme.cardColor)
                                    .clipShape(Capsule())
                                    .overlay(Capsule().stroke(active ? Color.clear : store.theme.lineColor, lineWidth: 1))
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }
                if !store.recentSearches.isEmpty {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 6) {
                            Text("Недавние:")
                                .font(.system(size: 11, weight: .semibold))
                                .foregroundColor(store.theme.mutedColor)
                            ForEach(store.recentSearches, id: \.self) { recent in
                                Button {
                                    store.searchQuery = recent
                                    Task { await store.runSearch() }
                                } label: {
                                    Text(recent)
                                        .font(.system(size: 12, weight: .medium))
                                        .foregroundColor(store.theme.textColor)
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 6)
                                        .background(store.theme.surfaceColor)
                                        .clipShape(Capsule())
                                        .overlay(Capsule().stroke(store.theme.lineColor, lineWidth: 1))
                                }
                                .buttonStyle(.plain)
                            }
                            Button("Очистить") {
                                store.clearRecentSearches()
                            }
                            .font(.system(size: 11, weight: .semibold))
                            .foregroundColor(store.theme.mutedColor)
                            .buttonStyle(.plain)
                        }
                    }
                }

                Text("YouTube Music, YouTube, SoundCloud и iTunes. Полные треки могут открываться на исходной площадке; скачивание доступно только по разрешению источника.")
                    .font(.system(size: 12))
                    .foregroundColor(store.theme.mutedColor)

                if !store.searchSourceNotice.isEmpty {
                    Text(store.searchSourceNotice)
                        .font(.system(size: 12, weight: .medium))
                        .foregroundColor(store.theme.mutedColor)
                }

                if store.searchLoading {
                    LoadingRow()
                } else if !store.searchError.isEmpty {
                    ErrorBanner(text: store.searchError)
                } else if !store.searchPerformed {
                    EmptyStateView(icon: "magnifyingglass", title: "Введите название трека или имя артиста", subtitle: "Поиск по нескольким музыкальным площадкам")
                } else if store.searchItems.isEmpty {
                    EmptyStateView(icon: "music.note", title: "Ничего не найдено", subtitle: "Попробуйте другой запрос или источник")
                } else {
                    HStack {
                        Text("Найдено: \(store.searchItems.count)")
                            .font(.system(size: 15, weight: .bold))
                            .foregroundColor(store.theme.textColor)
                        Spacer()
                        Button {
                            let playable = store.searchItems.filter { !$0.streamUrl.isEmpty }
                            if !playable.isEmpty {
                                store.playTracks(playable, at: 0)
                            } else if let first = store.searchItems.first {
                                store.openSource(first)
                            }
                        } label: {
                            Label("Слушать доступные", systemImage: "play.fill")
                                .font(.system(size: 12, weight: .bold))
                        }
                        .buttonStyle(.borderedProminent)
                        .tint(store.theme.accentColor)
                        .controlSize(.small)
                    }
                    VStack(spacing: 8) {
                        ForEach(store.searchItems.indices, id: \.self) { idx in
                            let track = store.searchItems[idx]
                            TrackRowView(
                                track: track,
                                subtitle: track.source + (track.album.isEmpty ? "" : " • " + track.album),
                                onPlay: { store.playTracks(store.searchItems, at: idx) },
                                onShare: { shareTrack = track },
                                onOpenSource: { store.openSource(track) },
                                onDownload: track.canDownload == true ? { store.downloadTrack(track) } : nil
                            )
                        }
                    }
                }
            }
            .padding(.horizontal, 14)
            .padding(.top, 8)
            .padding(.bottom, 22)
        }
        .background(VMBackground())
        .navigationTitle("Поиск")
        .navigationBarTitleDisplayMode(.inline)
        .sheet(item: $shareTrack) { track in
            ShareTrackSheet(track: track).environmentObject(store)
        }
    }
}
