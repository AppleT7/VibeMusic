import Combine
import SwiftUI
import UIKit

func vmRepeatIcon(_ mode: RepeatMode) -> String {
    switch mode {
    case .off: return "repeat"
    case .all: return "repeat"
    case .one: return "repeat.1"
    }
}

func vmSpeedText(_ speed: Double) -> String {
    String(format: "%g×", speed)
}

struct PlayerView: View {
    @EnvironmentObject var store: AppStore
    @Environment(\.dismiss) private var dismiss
    @State private var shareTrack: VMTrack? = nil
    @State private var showQueue = false
    

    private var playing: Bool { store.player.isPlaying && !store.player.isLoading }

    var body: some View {
        ZStack {
            background
            VStack(spacing: 0) {
                header
                if let cur = store.player.current {
                    content(cur)
                } else {
                    Spacer()
                    EmptyStateView(
                        icon: "music.note",
                        title: "Ничего не играет",
                        subtitle: "Выберите трек в чартах, поиске или общем чарте"
                    )
                    Spacer()
                }
            }
        }
        .preferredColorScheme(.dark)
        .sheet(item: $shareTrack) { track in
            ShareTrackSheet(track: track).environmentObject(store)
        }
        .sheet(isPresented: $store.showEqualizer) {
            VMAudioEqualizerSheet().environmentObject(store)
        }
        .sheet(isPresented: $store.showLyrics) {
            NavigationStack {
                Group {
                    if store.lyricsLoading {
                        ProgressView("Загружаем текст…")
                            .tint(store.theme.accentColor)
                    } else if let error = store.lyricsError {
                        VStack(spacing: 10) {
                            Image(systemName: "quote.bubble")
                                .font(.system(size: 34, weight: .light))
                                .foregroundColor(store.theme.accentColor)
                            Text("Текст недоступен")
                                .font(.system(size: 18, weight: .bold))
                                .foregroundColor(store.theme.textColor)
                            Text(error)
                                .font(.system(size: 13))
                                .foregroundColor(store.theme.mutedColor)
                                .multilineTextAlignment(.center)
                        }
                        .padding(24)
                    } else {
                        ScrollView {
                            Text(store.lyricsText)
                                .font(.system(size: 15, weight: .medium))
                                .foregroundColor(store.theme.textColor)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .textSelection(.enabled)
                                .padding(18)
                        }
                    }
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .background(store.theme.bgColor)
                .navigationTitle(store.lyricsTrackTitle)
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .navigationBarTrailing) {
                        Button("Готово") { store.showLyrics = false }
                            .foregroundColor(store.theme.accentColor)
                    }
                }
            }
            .preferredColorScheme(.dark)
            .presentationDetents([.medium, .large])
        }
    }

    private var background: some View {
        ZStack {
            store.theme.bgColor
            if store.theme.playerLayout == "FULLSCREEN", let cur = store.player.current,
               cur.artworkUrl.hasPrefix("http"), let url = URL(string: cur.artworkUrl) {
                AsyncImage(url: url) { phase in
                    if let img = phase.image {
                        img.resizable().scaledToFill().blur(radius: 45).opacity(0.5)
                    }
                }
                .ignoresSafeArea()
            }
            RadialGradient(
                colors: [store.theme.accentColor.opacity(0.26), Color.clear],
                center: .top, startRadius: 10, endRadius: 440
            )
            .ignoresSafeArea()
        }
        .ignoresSafeArea()
    }

    private var header: some View {
        HStack {
            Button {
                dismiss()
            } label: {
                Image(systemName: "chevron.down")
                    .font(.system(size: 17, weight: .bold))
                    .foregroundColor(store.theme.textColor)
                    .frame(width: 40, height: 40)
                    .background(store.theme.cardColor.opacity(0.8))
                    .clipShape(Circle())
            }
            .buttonStyle(.plain)

            Spacer()

            VStack(spacing: 2) {
                Text("Сейчас играет")
                    .font(.system(size: 12, weight: .bold))
                    .foregroundColor(store.theme.mutedColor)
                if let cur = store.player.current {
                    Text(cur.source.isEmpty ? "VibeMusic" : cur.source)
                        .font(.system(size: 10, weight: .semibold))
                        .foregroundColor(store.theme.accentColor)
                        .lineLimit(1)
                }
            }
            .frame(maxWidth: 190)

            Spacer()

            Button {
                store.showEqualizer = true
            } label: {
                Image(systemName: "slider.horizontal.3")
                    .font(.system(size: 15, weight: .bold))
                    .foregroundColor(store.theme.textColor)
                    .frame(width: 40, height: 40)
                    .background(store.theme.cardColor.opacity(0.8))
                    .clipShape(Circle())
            }
            .buttonStyle(.plain)
            .disabled(store.player.current == nil)

            Button {
                if let cur = store.player.current { shareTrack = cur }
            } label: {
                Image(systemName: "square.and.arrow.up")
                    .font(.system(size: 15, weight: .bold))
                    .foregroundColor(store.theme.textColor)
                    .frame(width: 40, height: 40)
                    .background(store.theme.cardColor.opacity(0.8))
                    .clipShape(Circle())
            }
            .buttonStyle(.plain)
            .disabled(store.player.current == nil)
        }
        .padding(.horizontal, 14)
        .padding(.top, 6)
        .padding(.bottom, 4)
    }

    @ViewBuilder
    private func content(_ cur: VMTrack) -> some View {
        switch store.theme.playerLayout {
        case "FULLSCREEN":
            standardLayout(cur, artworkSize: 310)
        case "VINYL":
            vinylLayout(cur)
        case "MINIMAL":
            minimalLayout(cur)
        case "CUSTOM_HUD":
            hudLayout(cur)
        default:
            standardLayout(cur, artworkSize: 270)
        }
    }

    // MARK: Standard / Fullscreen

    private func standardLayout(_ cur: VMTrack, artworkSize: CGFloat) -> some View {
        ScrollView {
            VStack(spacing: 15) {
                artworkBlock(cur, size: artworkSize)
                TrackInfoBar(track: cur, large: true)
                VMSeekbar(style: store.theme.seekbar)
                PlaybackControls(compact: false)
                DockActionsRow(onShare: { shareTrack = cur })
                queueSection
            }
            .padding(.horizontal, 20)
            .padding(.top, 6)
            .padding(.bottom, 30)
        }
    }

    private func artworkBlock(_ cur: VMTrack, size: CGFloat) -> some View {
        VStack(spacing: 10) {
            ZStack {
                if store.theme.visualizer == "RING" {
                    VisualizerRing(active: playing, color: store.theme.accentColor)
                        .frame(width: size + 28, height: size + 28)
                }
                ArtworkView(
                    urlString: cur.artworkUrl,
                    size: size,
                    radius: max(8, store.theme.radius + 8),
                    fontSize: size * 0.3
                )
                .shadow(color: store.theme.accentColor.opacity(0.35), radius: 24, y: 8)
            }
            .frame(height: size + 30)
            if store.theme.visualizer == "BARS" {
                VisualizerBars(active: playing, color: store.theme.accentColor)
            } else if store.theme.visualizer == "WAVE" {
                VisualizerWave(active: playing, color: store.theme.accentColor)
                    .frame(height: 32)
            }
        }
    }

    // MARK: Vinyl

    private func vinylLayout(_ cur: VMTrack) -> some View {
        ScrollView {
            VStack(spacing: 15) {
                ZStack {
                    if store.theme.visualizer == "RING" {
                        VisualizerRing(active: playing, color: store.theme.accentColor)
                            .frame(width: 322, height: 322)
                    }
                    VinylDisc(artworkUrl: cur.artworkUrl)
                }
                .frame(width: 330, height: 330)
                if store.theme.visualizer == "BARS" {
                    VisualizerBars(active: playing, color: store.theme.accentColor)
                } else if store.theme.visualizer == "WAVE" {
                    VisualizerWave(active: playing, color: store.theme.accentColor)
                        .frame(height: 32)
                }
                TrackInfoBar(track: cur, large: true)
                VMSeekbar(style: store.theme.seekbar)
                PlaybackControls(compact: false)
                DockActionsRow(onShare: { shareTrack = cur })
                queueSection
            }
            .padding(.horizontal, 20)
            .padding(.top, 6)
            .padding(.bottom, 30)
        }
    }

    // MARK: Minimal

    private func minimalLayout(_ cur: VMTrack) -> some View {
        ScrollView {
            VStack(spacing: 16) {
                HStack(spacing: 10) {
                    ArtworkView(urlString: cur.artworkUrl, size: 58, radius: 11, fontSize: 22)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(cur.title)
                            .font(.system(size: 15, weight: .bold))
                            .foregroundColor(store.theme.textColor)
                            .lineLimit(1)
                        Text(cur.artist)
                            .font(.system(size: 12))
                            .foregroundColor(store.theme.mutedColor)
                            .lineLimit(1)
                    }
                    Spacer(minLength: 4)
                    Button {
                        store.toggleFavorite()
                    } label: {
                        Image(systemName: store.favorites.contains(cur.id) ? "heart.fill" : "heart")
                            .font(.system(size: 17, weight: .semibold))
                            .foregroundColor(store.favorites.contains(cur.id) ? store.theme.accentColor : store.theme.mutedColor)
                    }
                    .buttonStyle(.plain)
                }
                VMSeekbar(style: store.theme.seekbar)
                PlaybackControls(compact: true)
                if store.theme.visualizer == "WAVE" {
                    VisualizerWave(active: playing, color: store.theme.accentColor)
                        .frame(height: 28)
                } else if store.theme.visualizer != "OFF" {
                    VisualizerBars(active: playing, color: store.theme.accentColor, barCount: 16, maxHeight: 26)
                }
            }
            .padding(16)
            .background(store.theme.cardColor.opacity(0.75))
            .clipShape(RoundedRectangle(cornerRadius: store.theme.cardRadius, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: store.theme.cardRadius, style: .continuous)
                    .stroke(store.theme.lineColor, lineWidth: 1)
            )
            .padding(.horizontal, 18)
            .padding(.top, 50)
        }
    }

    // MARK: Custom HUD

    private func hudLayout(_ cur: VMTrack) -> some View {
        HudCanvasView(track: cur, playing: playing) {
            shareTrack = cur
        }
        .padding(.bottom, 6)
    }

    // MARK: Queue

    private var queueSection: some View {
        VStack(alignment: .leading, spacing: 8) {
            Button {
                withAnimation(.easeInOut(duration: 0.2)) { showQueue.toggle() }
            } label: {
                HStack {
                    Label("Очередь • \(store.player.queue.count)", systemImage: "list.bullet")
                        .font(.system(size: 13, weight: .bold))
                        .foregroundColor(store.theme.textColor)
                    Spacer()
                    Image(systemName: showQueue ? "chevron.up" : "chevron.down")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundColor(store.theme.mutedColor)
                }
                .padding(11)
                .background(store.theme.cardColor)
                .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).stroke(store.theme.lineColor, lineWidth: 1))
            }
            .buttonStyle(.plain)

            if showQueue {
                VStack(spacing: 6) {
                    ForEach(store.player.queue.indices, id: \.self) { idx in
                        let t = store.player.queue[idx]
                        Button {
                            Task { await store.player.playIndex(idx) }
                        } label: {
                            HStack(spacing: 8) {
                                Text("\(idx + 1)")
                                    .font(.system(size: 11, weight: .bold))
                                    .foregroundColor(store.theme.mutedColor)
                                    .frame(width: 20, alignment: .trailing)
                                VStack(alignment: .leading, spacing: 1) {
                                    Text(t.title)
                                        .font(.system(size: 12, weight: .semibold))
                                        .foregroundColor(store.theme.textColor)
                                        .lineLimit(1)
                                    Text(t.artist)
                                        .font(.system(size: 10))
                                        .foregroundColor(store.theme.mutedColor)
                                        .lineLimit(1)
                                }
                                Spacer(minLength: 4)
                                if store.player.current?.id == t.id {
                                    Image(systemName: store.player.isPlaying ? "waveform" : "pause.fill")
                                        .font(.system(size: 12, weight: .bold))
                                        .foregroundColor(store.theme.accentColor)
                                }
                            }
                            .padding(.horizontal, 10)
                            .padding(.vertical, 7)
                            .background(store.player.current?.id == t.id ? store.theme.accentSoft : store.theme.cardColor.opacity(0.7))
                            .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

// MARK: - Seekbar

struct VMSeekbar: View {
    @EnvironmentObject var store: AppStore
    let style: String
    var width: CGFloat? = nil
    var showLabels: Bool = true

    private var fraction: CGFloat {
        let d = store.player.duration
        guard d > 0 else { return 0 }
        return CGFloat(min(1, max(0, store.player.currentTime / d)))
    }

    var body: some View {
        VStack(spacing: 4) {
            GeometryReader { geo in
                ZStack(alignment: .leading) {
                    if style == "WAVEFORM" {
                        waveform(geo: geo, activeColor: false)
                        waveform(geo: geo, activeColor: true)
                            .frame(width: geo.size.width * fraction, alignment: .leading)
                            .clipped()
                    } else {
                        Capsule()
                            .fill(style == "NEON" ? store.theme.surfaceColor : store.theme.textColor.opacity(0.16))
                            .frame(height: style == "NEON" ? 6 : 5)
                        Capsule()
                            .fill(store.theme.accentColor)
                            .frame(width: max(style == "NEON" ? 6 : 4, geo.size.width * fraction), height: style == "NEON" ? 6 : 5)
                            .shadow(color: style == "NEON" ? store.theme.accentColor.opacity(0.85) : Color.clear, radius: 7)
                        if style == "NEON" || style == "SLIDER" {
                            Circle()
                                .fill(store.theme.accentColor)
                                .frame(width: style == "NEON" ? 12 : 10, height: style == "NEON" ? 12 : 10)
                                .shadow(color: store.theme.accentColor.opacity(0.8), radius: 5)
                                .offset(x: max(0, geo.size.width * fraction - (style == "NEON" ? 6 : 5)))
                        }
                    }
                }
                .frame(height: geo.size.height)
                .contentShape(Rectangle())
                .gesture(
                    DragGesture(minimumDistance: 0)
                        .onChanged { value in
                            let f = max(0, min(1, value.location.x / max(1, geo.size.width)))
                            store.player.seek(toFraction: Double(f))
                        }
                )
            }
            .frame(width: width, height: style == "WAVEFORM" ? 26 : 22)

            if showLabels {
                HStack {
                    Text(vmFmtTime(store.player.currentTime))
                    Spacer()
                    Text(vmFmtTime(store.player.duration))
                }
                .font(.system(size: 10, weight: .semibold))
                .foregroundColor(store.theme.mutedColor)
            }
        }
    }

    private func waveform(geo: GeometryProxy, activeColor: Bool) -> some View {
        let bars = 46
        let spacing: CGFloat = 2
        let barWidth = max(1.5, (geo.size.width - spacing * CGFloat(bars - 1)) / CGFloat(bars))
        return HStack(alignment: .center, spacing: spacing) {
            ForEach(0..<bars, id: \.self) { i in
                let h = 5.0 + abs(sin(Double(i) * 1.63)) * 16.0
                Capsule()
                    .fill(activeColor ? store.theme.accentColor : store.theme.textColor.opacity(0.2))
                    .frame(width: barWidth, height: CGFloat(h))
            }
        }
        .frame(width: geo.size.width, height: geo.size.height, alignment: .leading)
    }
}

// MARK: - Visualizers

struct VisualizerBars: View {
    var active: Bool
    var color: Color
    var barCount: Int = 24
    var maxHeight: CGFloat = 34

    var body: some View {
        TimelineView(.animation(minimumInterval: 1.0 / 16.0)) { timeline in
            let t = timeline.date.timeIntervalSinceReferenceDate
            HStack(alignment: .bottom, spacing: 3) {
                ForEach(0..<barCount, id: \.self) { i in
                    let phase = Double(i) * 0.55
                    let wave = active ? (0.28 + 0.72 * abs(sin(t * 5.0 + phase))) : 0.16
                    RoundedRectangle(cornerRadius: 2, style: .continuous)
                        .fill(color.opacity(active ? 0.95 : 0.4))
                        .frame(width: 4, height: max(3, maxHeight * CGFloat(wave)))
                }
            }
            .frame(height: maxHeight, alignment: .bottom)
        }
    }
}

struct VisualizerRing: View {
    var active: Bool
    var color: Color

    var body: some View {
        TimelineView(.animation(minimumInterval: 1.0 / 24.0)) { timeline in
            let t = timeline.date.timeIntervalSinceReferenceDate
            let angle = active ? t.truncatingRemainder(dividingBy: 8.0) * 45.0 : 0
            let pulse = active ? (1.0 + 0.06 * sin(t * 4.0)) : 1.0
            ZStack {
                Circle()
                    .stroke(color.opacity(0.16), lineWidth: 3)
                Circle()
                    .trim(from: 0, to: 0.32)
                    .stroke(color, style: StrokeStyle(lineWidth: 4, lineCap: .round))
                    .rotationEffect(.degrees(angle))
                Circle()
                    .trim(from: 0.4, to: 0.56)
                    .stroke(color.opacity(0.65), style: StrokeStyle(lineWidth: 3, lineCap: .round))
                    .rotationEffect(.degrees(-angle * 1.4))
                Circle()
                    .trim(from: 0.66, to: 0.72)
                    .stroke(color.opacity(0.45), style: StrokeStyle(lineWidth: 2, lineCap: .round))
                    .rotationEffect(.degrees(angle * 0.8 + 90))
            }
            .scaleEffect(pulse)
            .padding(4)
        }
    }
}

struct VisualizerWave: View {
    var active: Bool
    var color: Color

    var body: some View {
        TimelineView(.animation(minimumInterval: 1.0 / 20.0)) { timeline in
            let t = timeline.date.timeIntervalSinceReferenceDate
            Canvas { context, size in
                var path = Path()
                let mid = Double(size.height) / 2.0
                let amp = Double(size.height) * (active ? 0.36 : 0.08)
                let width = max(1.0, Double(size.width))
                var x = 0.0
                var first = true
                while x <= width {
                    let progress = x / width
                    let envelope = sin(progress * Double.pi)
                    let y = mid + sin(progress * Double.pi * 4.0 + t * 3.2) * amp * envelope
                    let point = CGPoint(x: CGFloat(x), y: CGFloat(y))
                    if first {
                        path.move(to: point)
                        first = false
                    } else {
                        path.addLine(to: point)
                    }
                    x += 3.0
                }
                context.stroke(path, with: .color(color), style: StrokeStyle(lineWidth: 2.4, lineCap: .round))
            }
        }
    }
}

// MARK: - Vinyl disc

struct VinylDisc: View {
    @EnvironmentObject var store: AppStore
    let artworkUrl: String
    @State private var angle: Double = 0
    private let timer = Timer.publish(every: 1.0 / 30.0, on: .main, in: .common).autoconnect()

    var body: some View {
        ZStack {
            Circle()
                .fill(store.theme.cardColor)
                .frame(width: 300, height: 300)
                .overlay(Circle().stroke(store.theme.accentColor.opacity(0.35), lineWidth: 2))
                .shadow(color: store.theme.accentColor.opacity(0.3), radius: 26)
            Circle()
                .stroke(store.theme.lineColor, lineWidth: 1)
                .frame(width: 252, height: 252)
            ArtworkView(urlString: artworkUrl, size: 210, radius: 105, fontSize: 46)
                .rotationEffect(.degrees(angle))
            Circle()
                .fill(store.theme.bgColor)
                .frame(width: 34, height: 34)
                .overlay(Circle().stroke(store.theme.accentColor, lineWidth: 3))
        }
        .frame(width: 300, height: 300)
        .onReceive(timer) { _ in
            if store.player.isPlaying && !store.player.isLoading {
                angle += 1.1
                if angle >= 360 { angle -= 360 }
            }
        }
    }
}

// MARK: - Track info / controls / dock

struct TrackInfoBar: View {
    @EnvironmentObject var store: AppStore
    let track: VMTrack
    var large: Bool = false

    private var isFavorite: Bool { store.favorites.contains(track.id) }

    var body: some View {
        HStack(alignment: .center, spacing: 10) {
            VStack(alignment: .leading, spacing: 4) {
                Text(track.title)
                    .font(.system(size: (large ? 20 : 16) * store.theme.fontScale, weight: .heavy))
                    .foregroundColor(store.theme.textColor)
                    .lineLimit(2)
                    .multilineTextAlignment(.leading)
                Text(track.artist + (track.album.isEmpty ? "" : " • " + track.album))
                    .font(.system(size: (large ? 13 : 12) * store.theme.fontScale, weight: .medium))
                    .foregroundColor(store.theme.mutedColor)
                    .lineLimit(1)
            }
            Spacer(minLength: 4)
            Button {
                store.toggleFavorite()
            } label: {
                Image(systemName: isFavorite ? "heart.fill" : "heart")
                    .font(.system(size: 19, weight: .semibold))
                    .foregroundColor(isFavorite ? store.theme.accentColor : store.theme.mutedColor)
                    .frame(width: 40, height: 40)
                    .background(store.theme.cardColor.opacity(0.8))
                    .clipShape(Circle())
            }
            .buttonStyle(.plain)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

struct PlaybackControls: View {
    @EnvironmentObject var store: AppStore
    var compact: Bool = false

    var body: some View {
        HStack(spacing: compact ? 18 : 24) {
            Button {
                store.player.toggleShuffle()
            } label: {
                Image(systemName: "shuffle")
                    .font(.system(size: 16, weight: .bold))
                    .foregroundColor(store.player.shuffle ? store.theme.accentColor : store.theme.mutedColor)
                    .frame(width: 34, height: 34)
            }
            .buttonStyle(.plain)

            Button {
                store.player.previous()
            } label: {
                Image(systemName: "backward.fill")
                    .font(.system(size: compact ? 20 : 25, weight: .bold))
                    .foregroundColor(store.theme.textColor)
                    .frame(width: 42, height: 44)
            }
            .buttonStyle(.plain)

            Button {
                store.player.togglePlay()
            } label: {
                ZStack {
                    Circle()
                        .fill(store.theme.accentColor)
                        .frame(width: compact ? 54 : 68, height: compact ? 54 : 68)
                        .shadow(color: store.theme.accentColor.opacity(0.4), radius: 12)
                    if store.player.isLoading {
                        ProgressView()
                            .tint(Color.black)
                    } else {
                        Image(systemName: store.player.isPlaying ? "pause.fill" : "play.fill")
                            .font(.system(size: compact ? 20 : 26, weight: .bold))
                            .foregroundColor(Color.black)
                    }
                }
            }
            .buttonStyle(.plain)

            Button {
                store.player.next()
            } label: {
                Image(systemName: "forward.fill")
                    .font(.system(size: compact ? 20 : 25, weight: .bold))
                    .foregroundColor(store.theme.textColor)
                    .frame(width: 42, height: 44)
            }
            .buttonStyle(.plain)

            Button {
                store.player.cycleRepeat()
            } label: {
                Image(systemName: vmRepeatIcon(store.player.repeatMode))
                    .font(.system(size: 16, weight: .bold))
                    .foregroundColor(store.player.repeatMode == .off ? store.theme.mutedColor : store.theme.accentColor)
                    .frame(width: 34, height: 34)
            }
            .buttonStyle(.plain)
        }
        .frame(maxWidth: .infinity)
        .scaleEffect(store.theme.buttonScale)
    }
}

struct DockActionsRow: View {
    @EnvironmentObject var store: AppStore
    var onShare: () -> Void

    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(store.theme.dockActions.indices, id: \.self) { i in
                    dockButton(store.theme.dockActions[i])
                }
            }
            .padding(.horizontal, 2)
        }
    }

    private func dockButton(_ key: String) -> some View {
        let meta = dockMeta(key)
        return Button {
            store.dockAction(key, onShare: onShare)
        } label: {
            VStack(spacing: 4) {
                Image(systemName: meta.icon)
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundColor(key == "SPEED" || key == "LYRICS" || (key == "EQUALIZER" && store.player.equalizerEnabled) ? store.theme.accentColor : store.theme.textColor)
                Text(store.sleepTimerStopAtEndOfTrack
                     ? "До конца"
                     : (key == "SLEEP" && store.sleepTimerMinutes > 0
                        ? "Сон \(store.sleepTimerMinutes)м"
                        : meta.label))
                    .font(.system(size: 10, weight: .semibold))
                    .foregroundColor(store.theme.mutedColor)
                    .lineLimit(1)
            }
            .frame(width: 74)
            .padding(.vertical, 9)
            .background(store.theme.cardColor)
            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).stroke(store.theme.lineColor, lineWidth: 1))
        }
        .buttonStyle(.plain)
    }

    private func dockMeta(_ key: String) -> (icon: String, label: String) {
        switch key {
        case "LYRICS": return ("quote.bubble.fill", "Текст")
        case "SPEED": return ("speedometer", vmSpeedText(store.player.speed))
        case "EQUALIZER": return ("slider.vertical.3", "Эквалайзер")
        case "OUTPUT": return ("airplayaudio", "Вывод")
        case "SLEEP": return ("timer", "Таймер")
        case "MORE": return ("ellipsis.circle.fill", "Ещё")
        default: return ("circle.fill", key)
        }
    }
}

// MARK: - Custom HUD canvas (16 elements from VM2 hudLayouts)

struct HudCanvasView: View {
    @EnvironmentObject var store: AppStore
    let track: VMTrack
    var playing: Bool
    var onShare: () -> Void

    private var isFavorite: Bool { store.favorites.contains(track.id) }

    var body: some View {
        GeometryReader { geo in
            ZStack {
                hudElement("VISUALIZER_RING", in: geo.size) {
                    VisualizerRing(active: playing, color: store.theme.accentColor)
                        .frame(width: 186, height: 186)
                }
                hudElement("ARTWORK", in: geo.size) {
                    ArtworkView(
                        urlString: track.artworkUrl,
                        size: 124,
                        radius: max(10, store.theme.radius + 6),
                        fontSize: 40
                    )
                    .shadow(color: store.theme.accentColor.opacity(0.35), radius: 16, y: 5)
                }
                hudElement("TITLE_ARTIST", in: geo.size) {
                    VStack(spacing: 2) {
                        Text(track.title)
                            .font(.system(size: 16 * store.theme.fontScale, weight: .bold))
                            .foregroundColor(store.theme.textColor)
                            .lineLimit(1)
                        Text(track.artist)
                            .font(.system(size: 12 * store.theme.fontScale))
                            .foregroundColor(store.theme.mutedColor)
                            .lineLimit(1)
                    }
                    .multilineTextAlignment(.center)
                    .frame(width: min(max(190, geo.size.width - 80), 280))
                }
                hudElement("SEEKBAR", in: geo.size) {
                    VMSeekbar(
                        style: store.theme.seekbar,
                        width: min(max(180, geo.size.width - 56), 310),
                        showLabels: true
                    )
                }
                hudElement("FAVORITE_BTN", in: geo.size) {
                    hudCircle(icon: isFavorite ? "heart.fill" : "heart", active: isFavorite) {
                        store.toggleFavorite()
                    }
                }
                hudElement("OUTPUT_BTN", in: geo.size) {
                    hudCircle(icon: "airplayaudio", active: false) {
                        store.dockAction("OUTPUT", onShare: onShare)
                    }
                }
                hudElement("SHUFFLE_BTN", in: geo.size) {
                    hudCircle(icon: "shuffle", active: store.player.shuffle) {
                        store.player.toggleShuffle()
                    }
                }
                hudElement("PREV_BTN", in: geo.size) {
                    hudCircle(icon: "backward.fill", active: false) {
                        store.player.previous()
                    }
                }
                hudElement("PLAY_PAUSE", in: geo.size) {
                    Button {
                        store.player.togglePlay()
                    } label: {
                        ZStack {
                            Circle().fill(store.theme.accentColor)
                            Circle().stroke(Color.clear, lineWidth: 0)
                            if store.player.isLoading {
                                ProgressView().tint(Color.black)
                            } else {
                                Image(systemName: store.player.isPlaying ? "pause.fill" : "play.fill")
                                    .font(.system(size: 22, weight: .bold))
                                    .foregroundColor(Color.black)
                            }
                        }
                        .frame(width: 58, height: 58)
                        .shadow(color: store.theme.accentColor.opacity(0.45), radius: 10)
                    }
                    .buttonStyle(.plain)
                }
                hudElement("NEXT_BTN", in: geo.size) {
                    hudCircle(icon: "forward.fill", active: false) {
                        store.player.next()
                    }
                }
                hudElement("REPEAT_BTN", in: geo.size) {
                    hudCircle(icon: vmRepeatIcon(store.player.repeatMode), active: store.player.repeatMode != .off) {
                        store.player.cycleRepeat()
                    }
                }
                hudElement("LYRICS_PILL", in: geo.size) {
                    hudPill(icon: "quote.bubble.fill", label: "Текст") {
                        store.dockAction("LYRICS", onShare: onShare)
                    }
                }
                hudElement("EQ_BTN", in: geo.size) {
                    hudCircle(icon: "slider.vertical.3", active: store.player.equalizerEnabled) {
                        store.dockAction("EQUALIZER", onShare: onShare)
                    }
                }
                hudElement("SPEED_BTN", in: geo.size) {
                    hudPill(icon: "speedometer", label: vmSpeedText(store.player.speed)) {
                        store.dockAction("SPEED", onShare: onShare)
                    }
                }
                hudElement("TIMER_BTN", in: geo.size) {
                    hudCircle(icon: "timer", active: store.sleepTimerMinutes > 0 || store.sleepTimerStopAtEndOfTrack) {
                        store.dockAction("SLEEP", onShare: onShare)
                    }
                }
                hudElement("SHARE_BTN", in: geo.size) {
                    hudCircle(icon: "square.and.arrow.up", active: false) {
                        onShare()
                    }
                }
            }
            .frame(width: geo.size.width, height: geo.size.height)
        }
    }

    @ViewBuilder
    private func hudElement<Content: View>(_ id: String, in size: CGSize, @ViewBuilder content: () -> Content) -> some View {
        let layout = store.theme.hudLayout(id)
        if layout.visible {
            content()
                .scaleEffect(layout.scale)
                .opacity(layout.alpha)
                .position(x: size.width * layout.x, y: size.height * layout.y)
        }
    }

    private func hudCircle(icon: String, active: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            ZStack {
                Circle().fill(active ? store.theme.accentColor : store.theme.cardColor)
                Circle().stroke(active ? Color.clear : store.theme.lineColor, lineWidth: 1)
                Image(systemName: icon)
                    .font(.system(size: 15, weight: .bold))
                    .foregroundColor(active ? Color.black : store.theme.textColor)
            }
            .frame(width: 42, height: 42)
        }
        .buttonStyle(.plain)
    }

    private func hudPill(icon: String, label: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 5) {
                Image(systemName: icon)
                    .font(.system(size: 11, weight: .bold))
                Text(label)
                    .font(.system(size: 11, weight: .bold))
                    .lineLimit(1)
            }
            .foregroundColor(store.theme.textColor)
            .padding(.horizontal, 10)
            .padding(.vertical, 7)
            .background(store.theme.cardColor)
            .clipShape(Capsule())
            .overlay(Capsule().stroke(store.theme.lineColor, lineWidth: 1))
        }
        .buttonStyle(.plain)
    }
}
