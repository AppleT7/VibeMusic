import SwiftUI
import UniformTypeIdentifiers

struct LibraryCollectionView: View {
    @EnvironmentObject private var store: AppStore
    @State private var selectedTab = 0
    @State private var newPlaylistName = ""
    @State private var showCreatePlaylist = false
    @State private var showDeletePlaylist = false
    @State private var pendingDeletePlaylistID: String?
    @State private var showImportLocalAudio = false
    @State private var selectedFavoriteIDs: Set<String> = []

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                HStack(spacing: 10) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(store.isLoggedIn ? "Синхронизация вручную" : "Войдите для синхронизации")
                            .font(.system(size: 12, weight: .semibold))
                            .foregroundColor(store.theme.textColor)
                        if store.librarySyncPending > 0 {
                            Text("В очереди: \(store.librarySyncPending)")
                                .font(.system(size: 10))
                                .foregroundColor(store.theme.mutedColor)
                        }
                    }
                    Spacer()
                    Button {
                        store.syncLibrary()
                    } label: {
                        HStack(spacing: 6) {
                            if store.librarySyncBusy {
                                ProgressView().tint(store.theme.accentColor)
                            } else {
                                Image(systemName: "arrow.triangle.2.circlepath")
                            }
                            Text(store.librarySyncBusy ? "Синхронизация…" : "Синхронизировать")
                        }
                        .font(.system(size: 11, weight: .bold))
                    }
                    .buttonStyle(.bordered)
                    .tint(store.theme.accentColor)
                    .disabled(store.librarySyncBusy)
                }
                Picker("Раздел", selection: $selectedTab) {
                    Text("Избранное").tag(0)
                    Text("Плейлисты").tag(1)
                    Text("История").tag(2)
                    Text("Файлы").tag(3)
                }
                .pickerStyle(.segmented)
                Group {
                    if selectedTab == 0 { favoritesContent }
                    else if selectedTab == 1 { playlistsContent }
                    else if selectedTab == 2 { historyContent }
                    else { localAudioContent }
                }
                Text("Локальная коллекция продолжает работать офлайн. Синхронизация вручную передаёт только треки с проверенным ID провайдера; аудиофайлы и временные ссылки не загружаются.")
                    .font(.system(size: 11)).foregroundColor(store.theme.mutedColor)
                    .fixedSize(horizontal: false, vertical: true).padding(.top, 2)
            }
            .padding(.horizontal, 14).padding(.top, 12).padding(.bottom, 28)
        }
        .background(VMBackground())
        .navigationTitle("Моя музыка")
        .navigationBarTitleDisplayMode(.inline)
        .alert("Новый плейлист", isPresented: $showCreatePlaylist) {
            TextField("Название", text: $newPlaylistName)
            Button("Создать") {
                let created = store.createPlaylist(name: newPlaylistName)
                newPlaylistName = ""
                store.showToast(created ? "Плейлист создан" : "Введите название или освободите место", isError: !created)
            }
            Button("Отмена", role: .cancel) { newPlaylistName = "" }
        } message: { Text("Название до 60 символов. Плейлисты сохраняются на устройстве.") }
        .confirmationDialog("Удалить плейлист?", isPresented: $showDeletePlaylist, titleVisibility: .visible) {
            Button("Удалить", role: .destructive) {
                if let id = pendingDeletePlaylistID { store.deletePlaylist(id: id) }
                pendingDeletePlaylistID = nil
            }
            Button("Отмена", role: .cancel) { pendingDeletePlaylistID = nil }
        }
        .fileImporter(
            isPresented: $showImportLocalAudio,
            allowedContentTypes: [.audio],
            allowsMultipleSelection: true
        ) { result in
            switch result {
            case .success(let urls):
                Task { await store.importLocalAudioFiles(urls) }
            case .failure(let error):
                store.showToast(vmFriendlyError(error, fallback: "Не удалось открыть выбранные аудиофайлы."), isError: true)
            }
        }
    }

    private var localAudioContent: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Файлы на устройстве")
                        .font(.system(size: 16, weight: .bold))
                        .foregroundColor(store.theme.textColor)
                    Text("\(store.localAudioTracks.count) файлов")
                        .font(.system(size: 11))
                        .foregroundColor(store.theme.mutedColor)
                }
                Spacer()
                Button {
                    showImportLocalAudio = true
                } label: {
                    Label("Импортировать", systemImage: "plus")
                        .font(.system(size: 12, weight: .bold))
                }
                .buttonStyle(.bordered)
                .tint(store.theme.accentColor)
            }

            if store.localAudioTracks.isEmpty {
                emptyState(
                    icon: "folder.badge.plus",
                    message: "Добавьте MP3, M4A, AAC, WAV, AIFF или CAF. Файлы будут скопированы в хранилище VibeMusic и останутся доступными офлайн."
                )
                Button {
                    showImportLocalAudio = true
                } label: {
                    Label("Выбрать аудиофайлы", systemImage: "folder")
                        .font(.system(size: 13, weight: .bold))
                        .foregroundColor(.black)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 11)
                        .background(store.theme.accentColor)
                        .clipShape(RoundedRectangle(cornerRadius: 11, style: .continuous))
                }
                .buttonStyle(.plain)
            } else {
                if store.localAudioTracks.count > 1 {
                    Button {
                        store.playTracks(store.localAudioTracks)
                    } label: {
                        Label("Слушать все файлы", systemImage: "play.fill")
                            .font(.system(size: 12, weight: .bold))
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.bordered)
                    .tint(store.theme.accentColor)
                }
                ForEach(store.localAudioTracks, id: \.id) { track in
                    trackRow(
                        track,
                        detail: "Только на этом устройстве",
                        onPlay: {
                            if let index = store.localAudioTracks.firstIndex(where: { $0.id == track.id }) {
                                store.playTracks(store.localAudioTracks, at: index)
                            }
                        },
                        onRemove: { store.removeLocalAudioFile(id: track.id) }
                    )
                }
            }

            Text("Локальные файлы не отправляются в аккаунт или облачную синхронизацию. Они хранятся отдельно от избранного и плейлистов.")
                .font(.system(size: 11))
                .foregroundColor(store.theme.mutedColor)
                .fixedSize(horizontal: false, vertical: true)
        }
    }

    private var favoritesContent: some View {
        let allIDs = Set(store.favoriteTracks.map(\.id))
        let allSelected = !allIDs.isEmpty && allIDs.isSubset(of: selectedFavoriteIDs)
        return VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text("Избранное").font(.system(size: 16, weight: .bold)).foregroundColor(store.theme.textColor)
                Spacer()
                if !store.favoriteTracks.isEmpty {
                    Button(allSelected ? "Снять все" : "Выбрать все") {
                        selectedFavoriteIDs = allSelected ? [] : allIDs
                    }
                    .font(.system(size: 12, weight: .semibold)).foregroundColor(store.theme.accentColor).buttonStyle(.plain)
                }
                Text("\(store.favoriteTracks.count)").font(.system(size: 12, weight: .semibold)).foregroundColor(store.theme.mutedColor)
            }
            if !selectedFavoriteIDs.isEmpty && !store.playlists.isEmpty {
                let chosen = store.favoriteTracks.filter { selectedFavoriteIDs.contains($0.id) }
                Menu {
                    ForEach(store.playlists) { playlist in
                        Button(playlist.name) {
                            let added = store.addTracks(chosen, to: playlist.id)
                            selectedFavoriteIDs = []
                            store.showToast(added > 0 ? "Добавлено в «\(playlist.name)»: \(added)" : "Треки уже в плейлисте", isError: added == 0)
                        }
                    }
                } label: {
                    Label("В плейлист (\(chosen.count))", systemImage: "text.badge.plus")
                        .font(.system(size: 12, weight: .bold))
                }
                .buttonStyle(.borderedProminent).tint(store.theme.accentColor)
            }
            if store.favoriteTracks.isEmpty {
                emptyState(icon: "heart", message: "Все лайкнутые треки автоматически попадают в «♥ Любимые».")
            } else {
                ForEach(store.favoriteTracks, id: \.id) { track in
                    HStack(spacing: 8) {
                        Button {
                            if selectedFavoriteIDs.contains(track.id) { selectedFavoriteIDs.remove(track.id) }
                            else { selectedFavoriteIDs.insert(track.id) }
                        } label: {
                            Image(systemName: selectedFavoriteIDs.contains(track.id) ? "checkmark.circle.fill" : "circle")
                                .foregroundColor(selectedFavoriteIDs.contains(track.id) ? store.theme.accentColor : store.theme.mutedColor)
                        }.buttonStyle(.plain)
                        trackRow(track, detail: track.source, onPlay: {
                            let tracks = store.favoriteTracks
                            if let index = tracks.firstIndex(where: { $0.id == track.id }) { store.playTracks(tracks, at: index) }
                        }, onRemove: { store.removeFavorite(trackID: track.id) })
                    }
                }
            }
            if store.legacyFavoriteCount > 0 {
                Text("Ещё сохранено старых отметок: \(store.legacyFavoriteCount). В прежней версии хранились только ID треков, поэтому названия и обложки этих записей восстановить нельзя.")
                    .font(.system(size: 11)).foregroundColor(store.theme.mutedColor)
                    .fixedSize(horizontal: false, vertical: true).padding(.top, 4)
            }
        }
    }

    private var playlistsContent: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text("Плейлисты").font(.system(size: 16, weight: .bold)).foregroundColor(store.theme.textColor)
                Spacer()
                Button { showCreatePlaylist = true } label: {
                    Label("Создать", systemImage: "plus").font(.system(size: 12, weight: .bold)).foregroundColor(store.theme.accentColor)
                }.buttonStyle(.plain)
            }
            VStack(alignment: .leading, spacing: 8) {
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text("♥ Любимые").font(.system(size: 14, weight: .bold)).foregroundColor(store.theme.accentColor)
                        Text("\(store.favoriteTracks.count) треков • автосинхронизация").font(.system(size: 11)).foregroundColor(store.theme.mutedColor)
                    }
                    Spacer()
                }
                HStack(spacing: 8) {
                    Button { store.playTracks(store.favoriteTracks) } label: {
                        Label("Слушать", systemImage: "play.fill").font(.system(size: 11, weight: .bold))
                    }.disabled(store.favoriteTracks.isEmpty).buttonStyle(.bordered).tint(store.theme.accentColor)
                    Button { selectedTab = 0 } label: {
                        Label("Открыть", systemImage: "heart.fill").font(.system(size: 11, weight: .bold))
                    }.buttonStyle(.bordered).tint(store.theme.accentColor)
                }
            }
            .padding(12).background(store.theme.cardColor)
            .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).stroke(store.theme.accentColor.opacity(0.45), lineWidth: 1))
            if store.playlists.isEmpty {
                emptyState(icon: "music.note.list", message: "Создайте плейлист, затем добавляйте в него текущий трек из плеера.")
            }
            ForEach(store.playlists) { playlist in
                VStack(alignment: .leading, spacing: 10) {
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(playlist.name).font(.system(size: 14, weight: .bold)).foregroundColor(store.theme.textColor)
                            Text("\(playlist.tracks.count) треков").font(.system(size: 11)).foregroundColor(store.theme.mutedColor)
                        }
                        Spacer()
                        Button {
                            pendingDeletePlaylistID = playlist.id
                            showDeletePlaylist = true
                        } label: { Image(systemName: "trash").foregroundColor(.red) }.buttonStyle(.plain)
                    }
                    HStack(spacing: 8) {
                        Button {
                            let added = store.addCurrentTrack(to: playlist.id)
                            store.showToast(added ? "Трек добавлен" : "Включите трек или проверьте, нет ли его уже в плейлисте", isError: !added)
                        } label: { Label("Добавить текущий", systemImage: "plus").font(.system(size: 11, weight: .bold)) }
                            .disabled(store.player.current == nil).buttonStyle(.bordered).tint(store.theme.accentColor)
                        Button { store.playTracks(playlist.tracks) } label: {
                            Label("Слушать", systemImage: "play.fill").font(.system(size: 11, weight: .bold))
                        }.disabled(playlist.tracks.isEmpty).buttonStyle(.bordered).tint(store.theme.accentColor)
                    }
                    if playlist.tracks.isEmpty {
                        Text("В плейлисте пока нет треков.").font(.system(size: 11)).foregroundColor(store.theme.mutedColor)
                    } else {
                        ForEach(playlist.tracks, id: \.id) { track in
                            trackRow(track, detail: track.source, onPlay: {
                                store.playTracks(playlist.tracks, at: playlist.tracks.firstIndex(where: { $0.id == track.id }) ?? 0)
                            }, onRemove: { store.removeTrack(trackID: track.id, from: playlist.id) })
                        }
                    }
                }
                .padding(12).background(store.theme.cardColor)
                .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).stroke(store.theme.lineColor, lineWidth: 1))
            }
        }
    }

    private var historyContent: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Text("История прослушивания").font(.system(size: 16, weight: .bold)).foregroundColor(store.theme.textColor)
                Spacer()
                if !store.playHistory.isEmpty {
                    Button("Очистить") { store.clearPlayHistory() }
                        .font(.system(size: 12, weight: .semibold)).foregroundColor(.red).buttonStyle(.plain)
                }
            }
            if store.playHistory.isEmpty {
                emptyState(icon: "clock", message: "Здесь появятся треки, которые вы запускали.")
            } else {
                ForEach(store.playHistory) { entry in
                    trackRow(entry.track, detail: entry.playedAt.formatted(date: .abbreviated, time: .shortened), onPlay: {
                        let tracks = store.playHistory.map { $0.track }
                        if let index = tracks.firstIndex(where: { $0.id == entry.track.id }) { store.playTracks(tracks, at: index) }
                    })
                }
            }
        }
    }

    private func trackRow(_ track: VMTrack, detail: String, onPlay: @escaping () -> Void, onRemove: (() -> Void)? = nil) -> some View {
        HStack(spacing: 9) {
            ArtworkView(urlString: track.artworkUrl, size: 44, radius: 9, fontSize: 18)
            VStack(alignment: .leading, spacing: 2) {
                Text(track.title).font(.system(size: 12, weight: .bold)).foregroundColor(store.theme.textColor).lineLimit(1)
                Text(track.artist).font(.system(size: 11)).foregroundColor(store.theme.mutedColor).lineLimit(1)
                if !detail.isEmpty {
                    Text(detail).font(.system(size: 9)).foregroundColor(store.theme.mutedColor.opacity(0.85)).lineLimit(1)
                }
            }
            Spacer(minLength: 2)
            Button(action: onPlay) {
                Image(systemName: "play.fill").font(.system(size: 12, weight: .bold)).foregroundColor(store.theme.accentColor).frame(width: 34, height: 36)
            }.buttonStyle(.plain)
            if let onRemove {
                Button(action: onRemove) {
                    Image(systemName: "trash").font(.system(size: 12, weight: .semibold)).foregroundColor(store.theme.mutedColor).frame(width: 28, height: 36)
                }.buttonStyle(.plain)
            }
        }
        .padding(8).background(store.theme.surfaceColor.opacity(0.8))
        .clipShape(RoundedRectangle(cornerRadius: 11, style: .continuous))
    }

    private func emptyState(icon: String, message: String) -> some View {
        VStack(spacing: 8) {
            Image(systemName: icon).font(.system(size: 25, weight: .medium)).foregroundColor(store.theme.accentColor)
            Text(message).font(.system(size: 12)).foregroundColor(store.theme.mutedColor)
                .multilineTextAlignment(.center).fixedSize(horizontal: false, vertical: true)
        }
        .frame(maxWidth: .infinity).padding(24).background(store.theme.cardColor)
        .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).stroke(store.theme.lineColor, lineWidth: 1))
    }
}
