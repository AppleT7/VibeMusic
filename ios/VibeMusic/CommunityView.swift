import AVFoundation
import PhotosUI
import SwiftUI
import UIKit
import UniformTypeIdentifiers

struct CommunityView: View {
    @EnvironmentObject var store: AppStore
    @State private var showPublish = false
    @State private var reportTarget: CommunityTrack? = nil

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                VStack(alignment: .leading, spacing: 8) {
                    Text("Общий чарт VibeMusic")
                        .font(.system(size: 22, weight: .heavy))
                        .foregroundColor(store.theme.textColor)
                    Text("Треки, выложенные независимыми авторами. После модерации они появляются здесь и в «Главной». Полные треки играют в фоне. Поделитесь своим треком — загрузите аудио и обложку.")
                        .font(.system(size: 12))
                        .foregroundColor(store.theme.mutedColor)
                        .fixedSize(horizontal: false, vertical: true)
                    HStack(spacing: 8) {
                        Button {
                            if store.isLoggedIn {
                                showPublish = true
                            } else {
                                store.showAuth(.login)
                            }
                        } label: {
                            Label("Выложить трек", systemImage: "plus.circle.fill")
                                .font(.system(size: 13, weight: .bold))
                                .foregroundColor(Color.black)
                                .padding(.horizontal, 13).padding(.vertical, 8)
                                .background(store.theme.accentColor)
                                .clipShape(Capsule())
                        }
                        .buttonStyle(.plain)

                        Button {
                            Task { await store.loadCommunity() }
                        } label: {
                            Label("Обновить", systemImage: "arrow.clockwise")
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundColor(store.theme.textColor)
                                .padding(.horizontal, 13).padding(.vertical, 8)
                                .background(store.theme.surfaceColor)
                                .clipShape(Capsule())
                                .overlay(Capsule().stroke(store.theme.lineColor, lineWidth: 1))
                        }
                        .buttonStyle(.plain)
                    }
                }
                .vmCard()

                if store.communityLoading && store.communityItems.isEmpty {
                    LoadingRow()
                } else if !store.communityError.isEmpty && store.communityItems.isEmpty {
                    ErrorBanner(text: store.communityError)
                    Button("Повторить") {
                        Task { await store.loadCommunity() }
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(store.theme.accentColor)
                } else if store.communityItems.isEmpty {
                    EmptyStateView(
                        icon: "music.note.house",
                        title: "Пока нет одобренных треков",
                        subtitle: "Станьте первым автором общего чарта"
                    )
                    .vmCard()
                } else {
                    ForEach(store.communityItems.indices, id: \.self) { idx in
                        communityCard(store.communityItems[idx], index: idx)
                    }
                }
            }
            .padding(.horizontal, 14)
            .padding(.top, 8)
            .padding(.bottom, 24)
        }
        .background(VMBackground())
        .navigationTitle("Общий чарт")
        .navigationBarTitleDisplayMode(.inline)
        .task {
            if !store.communityLoaded { await store.loadCommunity() }
        }
        .refreshable {
            await store.loadCommunity()
        }
        .sheet(isPresented: $showPublish) {
            PublishTrackSheet().environmentObject(store)
        }
        .sheet(item: $reportTarget) { track in
            ReportTrackSheet(track: track).environmentObject(store)
        }
    }

    private func communityCard(_ item: CommunityTrack, index: Int) -> some View {
        let track = item.asTrack()
        let current = store.player.current?.id == track.id
        return VStack(alignment: .leading, spacing: 9) {
            HStack(spacing: 10) {
                Button {
                    store.playCommunity(at: index)
                } label: {
                    ZStack {
                        ArtworkView(urlString: item.coverUrl, size: 64, radius: 12, fontSize: 24)
                        if current {
                            RoundedRectangle(cornerRadius: 12, style: .continuous)
                                .fill(Color.black.opacity(0.45))
                                .frame(width: 64, height: 64)
                            Image(systemName: store.player.isPlaying ? "pause.fill" : "play.fill")
                                .font(.system(size: 20, weight: .bold))
                                .foregroundColor(store.theme.accentColor)
                        }
                    }
                }
                .buttonStyle(.plain)

                VStack(alignment: .leading, spacing: 3) {
                    HStack(spacing: 5) {
                        Text(item.title)
                            .font(.system(size: 15, weight: .bold))
                            .foregroundColor(store.theme.textColor)
                            .lineLimit(1)
                        if item.artistVerified {
                            Image(systemName: "checkmark.seal.fill")
                                .font(.system(size: 12))
                                .foregroundColor(store.theme.accentColor)
                        }
                    }
                    Text(item.artist)
                        .font(.system(size: 12, weight: .medium))
                        .foregroundColor(store.theme.mutedColor)
                        .lineLimit(1)
                    HStack(spacing: 5) {
                        Text(item.genre.isEmpty ? "Независимый" : item.genre)
                            .font(.system(size: 10, weight: .semibold))
                            .foregroundColor(store.theme.accentColor)
                            .padding(.horizontal, 7).padding(.vertical, 3)
                            .background(store.theme.accentSoft)
                            .clipShape(Capsule())
                        if !item.uploaderPublicId.isEmpty {
                            Text(item.uploaderPublicId)
                                .font(.system(size: 10, weight: .semibold))
                                .foregroundColor(store.theme.mutedColor)
                        }
                    }
                }
                Spacer(minLength: 4)
                Button {
                    store.playCommunity(at: index)
                } label: {
                    ZStack {
                        Circle().fill(current ? store.theme.accentColor : store.theme.surfaceColor)
                        Image(systemName: current && store.player.isPlaying ? "pause.fill" : "play.fill")
                            .font(.system(size: 13, weight: .bold))
                            .foregroundColor(current ? Color.black : store.theme.accentColor)
                    }
                    .frame(width: 36, height: 36)
                }
                .buttonStyle(.plain)
            }

            if !item.description.isEmpty {
                Text(item.description)
                    .font(.system(size: 12))
                    .foregroundColor(store.theme.textColor.opacity(0.82))
                    .fixedSize(horizontal: false, vertical: true)
            }

            HStack(spacing: 10) {
                if !item.socialLink.isEmpty, let url = URL(string: item.socialLink), item.socialLink.hasPrefix("http") {
                    Link(destination: url) {
                        Label("Автор", systemImage: "link")
                            .font(.system(size: 11, weight: .semibold))
                            .foregroundColor(store.theme.accentColor)
                    }
                }
                Spacer()
                if store.player.current?.id == track.id {
                    Button {
                        if let payload = store.player.sharePayload() {
                            store.copyToPasteboard("\(payload.body)\n\(payload.json)", label: "Трек скопирован")
                        }
                    } label: {
                        Label("Поделиться", systemImage: "square.and.arrow.up")
                            .font(.system(size: 11, weight: .semibold))
                            .foregroundColor(store.theme.mutedColor)
                    }
                    .buttonStyle(.plain)
                }
                Button {
                    reportTarget = item
                } label: {
                    Label("Жалоба", systemImage: "exclamationmark.triangle")
                        .font(.system(size: 11, weight: .semibold))
                        .foregroundColor(store.theme.mutedColor)
                }
                .buttonStyle(.plain)
            }
        }
        .padding(12)
        .background(store.theme.cardColor)
        .clipShape(RoundedRectangle(cornerRadius: store.theme.cardRadius, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: store.theme.cardRadius, style: .continuous)
                .stroke(current ? store.theme.accentColor.opacity(0.55) : store.theme.lineColor, lineWidth: 1)
        )
    }
}

struct ReportTrackSheet: View {
    @EnvironmentObject var store: AppStore
    @Environment(\.dismiss) private var dismiss
    let track: CommunityTrack
    @State private var reason = ""
    @State private var busy = false
    @State private var errorText = ""

    var body: some View {
        ZStack {
            VMBackground()
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    HStack {
                        Text("Жалоба на трек")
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
                    Text("\(track.title) — \(track.artist)")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundColor(store.theme.textColor)
                    Text("Опишите проблему: нарушение авторских прав, спам, оскорбления или другое. Модератор проверит трек.")
                        .font(.system(size: 12))
                        .foregroundColor(store.theme.mutedColor)
                    TextField("Причина жалобы", text: $reason, axis: .vertical)
                        .lineLimit(3...6)
                        .padding(11)
                        .background(store.theme.surfaceColor)
                        .clipShape(RoundedRectangle(cornerRadius: 11, style: .continuous))
                        .overlay(RoundedRectangle(cornerRadius: 11, style: .continuous).stroke(store.theme.lineColor, lineWidth: 1))
                        .foregroundColor(store.theme.textColor)
                    if !errorText.isEmpty { ErrorBanner(text: errorText) }
                    Button {
                        busy = true
                        errorText = ""
                        Task {
                            do {
                                try await store.reportCommunity(trackId: track.id, reason: reason)
                                busy = false
                                dismiss()
                            } catch {
                                busy = false
                                errorText = error.localizedDescription
                            }
                        }
                    } label: {
                        PrimaryButtonLabel(title: "Отправить жалобу", systemImage: "exclamationmark.triangle.fill")
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(store.theme.accentColor)
                    .disabled(busy)
                    if busy { LoadingRow() }
                }
                .padding(16)
            }
        }
        .presentationDetents([.medium, .large])
        .preferredColorScheme(.dark)
    }
}

struct PublishTrackSheet: View {
    @EnvironmentObject var store: AppStore
    @Environment(\.dismiss) private var dismiss

    @State private var title = ""
    @State private var artist = ""
    @State private var genre = ""
    @State private var description = ""
    @State private var socialLink = ""
    @State private var audioData: Data? = nil
    @State private var audioName = ""
    @State private var audioExt = "mp3"
    @State private var audioMime = "audio/mpeg"
    @State private var audioDurationMs = 0.0
    @State private var showAudioPicker = false
    @State private var coverItem: PhotosPickerItem? = nil
    @State private var coverData: Data? = nil
    @State private var coverExt = "jpg"
    @State private var coverMime = "image/jpeg"
    @State private var busy = false
    @State private var errorText = ""

    private let genres = ["Независимый", "Хип-хоп", "Поп", "Рок", "Электроника", "R&B", "Джаз", "Классика"]

    var body: some View {
        ZStack {
            VMBackground()
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    HStack {
                        Text("Выложить трек")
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
                    Text("Трек появится в общем чарте после модерации. Аудио — до 60 МБ, обложка — до 8 МБ. Имена популярных артистов защищены от подделок: используйте свой псевдоним.")
                        .font(.system(size: 12))
                        .foregroundColor(store.theme.mutedColor)
                        .fixedSize(horizontal: false, vertical: true)

                    field("Название трека", $title)
                    field("Исполнитель / псевдоним", $artist)

                    VStack(alignment: .leading, spacing: 6) {
                        Text("Жанр")
                            .font(.system(size: 12, weight: .semibold))
                            .foregroundColor(store.theme.mutedColor)
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 7) {
                                ForEach(genres, id: \.self) { g in
                                    let active = genre == g
                                    Button {
                                        genre = g
                                    } label: {
                                        Text(g)
                                            .font(.system(size: 12, weight: .semibold))
                                            .foregroundColor(active ? Color.black : store.theme.textColor)
                                            .padding(.horizontal, 11).padding(.vertical, 7)
                                            .background(active ? store.theme.accentColor : store.theme.surfaceColor)
                                            .clipShape(Capsule())
                                            .overlay(Capsule().stroke(active ? Color.clear : store.theme.lineColor, lineWidth: 1))
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                        }
                    }

                    field("Описание (необязательно)", $description)
                    field("Ссылка на соцсети / релиз (необязательно)", $socialLink, keyboard: .URL)

                    audioPickerCard
                    coverPickerCard

                    if !errorText.isEmpty { ErrorBanner(text: errorText) }

                    Button {
                        submit()
                    } label: {
                        PrimaryButtonLabel(title: busy ? "Загрузка…" : "Отправить на модерацию", systemImage: "arrow.up.circle.fill")
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(store.theme.accentColor)
                    .disabled(busy || audioData == nil)
                    if busy { LoadingRow() }
                }
                .padding(16)
                .padding(.bottom, 18)
            }
        }
        .presentationDetents([.large])
        .preferredColorScheme(.dark)
        .fileImporter(isPresented: $showAudioPicker, allowedContentTypes: [.audio]) { result in
            handleAudioPick(result)
        }
        .onChange(of: coverItem) { item in
            guard let item = item else { return }
            Task {
                if let data = try? await item.loadTransferable(type: Data.self) {
                    await MainActor.run {
                        coverData = data
                        let kind = detectImageKind(data)
                        coverExt = kind.ext
                        coverMime = kind.mime
                        store.showToast("Обложка выбрана")
                    }
                }
            }
        }
    }

    private func field(_ label: String, _ text: Binding<String>, keyboard: UIKeyboardType = .default) -> some View {
        VStack(alignment: .leading, spacing: 5) {
            Text(label)
                .font(.system(size: 12, weight: .semibold))
                .foregroundColor(store.theme.mutedColor)
            TextField("", text: text)
                .keyboardType(keyboard)
                .textInputAutocapitalization(keyboard == .URL ? .never : .sentences)
                .autocorrectionDisabled(keyboard == .URL)
                .padding(11)
                .background(store.theme.surfaceColor)
                .clipShape(RoundedRectangle(cornerRadius: 11, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 11, style: .continuous).stroke(store.theme.lineColor, lineWidth: 1))
                .foregroundColor(store.theme.textColor)
        }
    }

    private var audioPickerCard: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text("Аудиофайл")
                .font(.system(size: 12, weight: .semibold))
                .foregroundColor(store.theme.mutedColor)
            Button {
                showAudioPicker = true
            } label: {
                HStack(spacing: 8) {
                    Image(systemName: audioData == nil ? "waveform.badge.plus" : "checkmark.circle.fill")
                        .foregroundColor(store.theme.accentColor)
                    Text(audioData == nil ? "Выбрать аудио (mp3, m4a, wav…)" : "\(audioName) • \(byteText(audioData?.count ?? 0))")
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundColor(store.theme.textColor)
                        .lineLimit(1)
                    Spacer()
                }
                .padding(11)
                .background(store.theme.surfaceColor)
                .clipShape(RoundedRectangle(cornerRadius: 11, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 11, style: .continuous).stroke(store.theme.lineColor, lineWidth: 1))
            }
            .buttonStyle(.plain)
        }
    }

    private var coverPickerCard: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text("Обложка (необязательно)")
                .font(.system(size: 12, weight: .semibold))
                .foregroundColor(store.theme.mutedColor)
            HStack(spacing: 10) {
                Group {
                    if let data = coverData, let img = UIImage(data: data) {
                        Image(uiImage: img)
                            .resizable()
                            .scaledToFill()
                    } else {
                        ZStack {
                            store.theme.surfaceColor
                            Image(systemName: "photo")
                                .foregroundColor(store.theme.mutedColor)
                        }
                    }
                }
                .frame(width: 54, height: 54)
                .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))

                PhotosPicker(selection: $coverItem, matching: .images) {
                    Label(coverData == nil ? "Выбрать из галереи" : "Заменить обложку", systemImage: "photo.on.rectangle")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundColor(store.theme.accentColor)
                        .padding(.horizontal, 11).padding(.vertical, 8)
                        .background(store.theme.accentSoft)
                        .clipShape(Capsule())
                }
                if coverData != nil {
                    Button {
                        coverData = nil
                        coverItem = nil
                    } label: {
                        Image(systemName: "trash")
                            .font(.system(size: 12, weight: .semibold))
                            .foregroundColor(store.theme.mutedColor)
                            .frame(width: 34, height: 34)
                            .background(store.theme.surfaceColor)
                            .clipShape(Circle())
                    }
                    .buttonStyle(.plain)
                }
                Spacer()
            }
        }
    }

    private func byteText(_ bytes: Int) -> String {
        if bytes >= 1024 * 1024 { return String(format: "%.1f МБ", Double(bytes) / 1048576.0) }
        return "\(max(1, bytes / 1024)) КБ"
    }

    private func handleAudioPick(_ result: Result<URL, Error>) {
        switch result {
        case .failure(let error):
            errorText = "Не удалось выбрать файл: \(error.localizedDescription)"
        case .success(let url):
            let scoped = url.startAccessingSecurityScopedResource()
            defer { if scoped { url.stopAccessingSecurityScopedResource() } }
            do {
                let data = try Data(contentsOf: url)
                guard !data.isEmpty else {
                    errorText = "Файл пустой"
                    return
                }
                guard data.count <= 60 * 1024 * 1024 else {
                    errorText = "Аудиофайл больше 60 МБ"
                    return
                }
                let ext = url.pathExtension.lowercased()
                audioData = data
                audioName = url.lastPathComponent
                audioExt = ext.isEmpty ? "mp3" : ext
                audioMime = mimeForAudio(audioExt)
                errorText = ""
                Task { await loadDuration(url: url) }
            } catch {
                errorText = "Не удалось прочитать файл: \(error.localizedDescription)"
            }
        }
    }

    private func mimeForAudio(_ ext: String) -> String {
        switch ext {
        case "mp3": return "audio/mpeg"
        case "m4a", "mp4", "aac": return "audio/mp4"
        case "wav": return "audio/wav"
        case "ogg", "opus": return "audio/ogg"
        case "flac": return "audio/flac"
        default: return "application/octet-stream"
        }
    }

    private func loadDuration(url: URL) async {
        let asset = AVURLAsset(url: url)
        if let dur = try? await asset.load(.duration) {
            let seconds = CMTimeGetSeconds(dur)
            if seconds.isFinite && seconds > 0 {
                await MainActor.run {
                    audioDurationMs = seconds * 1000.0
                }
            }
        }
    }

    private func detectImageKind(_ data: Data) -> (ext: String, mime: String) {
        if data.count >= 4 {
            let b = [UInt8](data.prefix(4))
            if b[0] == 0x89 && b[1] == 0x50 && b[2] == 0x4E && b[3] == 0x47 {
                return ("png", "image/png")
            }
            if b[0] == 0xFF && b[1] == 0xD8 {
                return ("jpg", "image/jpeg")
            }
        }
        return ("jpg", "image/jpeg")
    }

    private func submit() {
        let t = title.trimmingCharacters(in: .whitespacesAndNewlines)
        let a = artist.trimmingCharacters(in: .whitespacesAndNewlines)
        guard t.count >= 2 else {
            errorText = "Введите название трека (минимум 2 символа)"
            return
        }
        guard !a.isEmpty else {
            errorText = "Введите имя исполнителя или псевдоним"
            return
        }
        guard let audio = audioData, !audio.isEmpty else {
            errorText = "Выберите аудиофайл"
            return
        }
        busy = true
        errorText = ""
        Task {
            do {
                try await store.publishCommunity(
                    title: t,
                    artist: a,
                    genre: genre.isEmpty ? "Независимый" : genre,
                    description: description,
                    socialLink: socialLink,
                    audioData: audio,
                    audioExt: audioExt,
                    audioMime: audioMime,
                    coverData: coverData,
                    coverExt: coverExt,
                    coverMime: coverMime,
                    durationMs: audioDurationMs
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
