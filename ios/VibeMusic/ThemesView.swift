import SwiftUI

struct ThemesView: View {
    @EnvironmentObject var store: AppStore
    @State private var importText = ""
    @State private var importError = ""
    @State private var showShare = false

    private let layouts: [(key: String, label: String, icon: String)] = [
        ("CLASSIC", "Классика", "music.note"),
        ("FULLSCREEN", "Во весь экран", "rectangle.fill"),
        ("VINYL", "Винил", "opticaldisc.fill"),
        ("MINIMAL", "Минимал", "minus.circle"),
        ("CUSTOM_HUD", "Custom HUD", "square.grid.3x3.fill"),
    ]
    private let visualizers: [(key: String, label: String)] = [
        ("OFF", "Выкл"), ("BARS", "Полосы"), ("WAVE", "Волна"), ("RING", "Кольцо"),
    ]
    private let seekbars: [(key: String, label: String)] = [
        ("WAVEFORM", "Волна"), ("SLIDER", "Слайдер"), ("NEON", "Неон"),
    ]

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                previewCard
                presetsSection
                hudSection
                playerSection
                slidersSection
                exportSection
                importSection
                resetButton
            }
            .padding(.horizontal, 14)
            .padding(.top, 8)
            .padding(.bottom, 26)
        }
        .background(VMBackground())
        .navigationTitle("Темы VM2")
        .navigationBarTitleDisplayMode(.inline)
        .sheet(isPresented: $showShare) {
            ShareThemeSheet().environmentObject(store)
        }
    }

    private func updateTheme(_ mutate: (inout VMTheme) -> Void) {
        var next = store.theme
        mutate(&next)
        store.applyTheme(next, notify: false)
    }

    private var previewCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text("Предпросмотр")
                        .font(.system(size: 11, weight: .semibold))
                        .foregroundColor(store.theme.mutedColor)
                    Text("Тема: \(store.theme.preset) • \(store.theme.playerLayout)")
                        .font(.system(size: 15, weight: .bold))
                        .foregroundColor(store.theme.textColor)
                }
                Spacer()
                HStack(spacing: 5) {
                    Circle().fill(store.theme.accentColor).frame(width: 18, height: 18)
                    Circle().fill(store.theme.bgColor).frame(width: 18, height: 18)
                    Circle().fill(store.theme.surfaceColor).frame(width: 18, height: 18)
                    Circle().fill(store.theme.cardColor).frame(width: 18, height: 18)
                }
                .overlay(
                    Capsule().stroke(store.theme.lineColor, lineWidth: 1).padding(-2)
                )
            }
            HStack(spacing: 10) {
                RoundedRectangle(cornerRadius: max(4, store.theme.radius), style: .continuous)
                    .fill(store.theme.accentSoft)
                    .frame(width: 54, height: 54)
                    .overlay(
                        Image(systemName: "music.note")
                            .font(.system(size: 22, weight: .bold))
                            .foregroundColor(store.theme.accentColor)
                    )
                VStack(alignment: .leading, spacing: 5) {
                    Text("Название трека")
                        .font(.system(size: 14 * store.theme.fontScale, weight: .bold))
                        .foregroundColor(store.theme.textColor)
                    Text("Исполнитель • VibeMusic")
                        .font(.system(size: 12 * store.theme.fontScale))
                        .foregroundColor(store.theme.mutedColor)
                    Capsule()
                        .fill(store.theme.accentColor)
                        .frame(width: 110, height: 6)
                }
                Spacer()
                ZStack {
                    Circle().fill(store.theme.accentColor)
                    Image(systemName: "play.fill")
                        .font(.system(size: 15 * store.theme.buttonScale, weight: .bold))
                        .foregroundColor(Color.black)
                }
                .frame(width: 42 * store.theme.buttonScale, height: 42 * store.theme.buttonScale)
            }
            .padding(12)
            .background(store.theme.cardColor)
            .clipShape(RoundedRectangle(cornerRadius: store.theme.cardRadius, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: store.theme.cardRadius, style: .continuous)
                    .stroke(store.theme.lineColor, lineWidth: 1)
            )
        }
        .vmCard()
    }

    private var presetsSection: some View {
        VStack(alignment: .leading, spacing: 9) {
            SectionTitle(title: "Пресеты оболочек", systemImage: "paintpalette.fill")
            Text("Цвета, радиусы и настроение популярных плееров. Пресет можно донастроить слайдерами и экспортировать в VM2.")
                .font(.system(size: 12))
                .foregroundColor(store.theme.mutedColor)
            LazyVGrid(columns: [GridItem(.flexible(), spacing: 9), GridItem(.flexible(), spacing: 9)], spacing: 9) {
                ForEach(VMTheme.presets.indices, id: \.self) { i in
                    let preset = VMTheme.presets[i]
                    let active = store.theme.preset == preset.key
                    Button {
                        store.applyPreset(preset.key)
                    } label: {
                        VStack(alignment: .leading, spacing: 7) {
                            HStack(spacing: 5) {
                                Circle().fill(Color(argb: preset.info.accent)).frame(width: 16, height: 16)
                                Circle().fill(Color(argb: preset.info.bg)).frame(width: 16, height: 16)
                                Circle().fill(Color(argb: preset.info.card)).frame(width: 16, height: 16)
                                Spacer()
                                if active {
                                    Image(systemName: "checkmark.circle.fill")
                                        .foregroundColor(store.theme.accentColor)
                                }
                            }
                            Text(preset.info.label)
                                .font(.system(size: 14, weight: .bold))
                                .foregroundColor(store.theme.textColor)
                            Text(preset.info.sub)
                                .font(.system(size: 11))
                                .foregroundColor(store.theme.mutedColor)
                                .lineLimit(2)
                                .multilineTextAlignment(.leading)
                        }
                        .padding(11)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(store.theme.cardColor)
                        .clipShape(RoundedRectangle(cornerRadius: 13, style: .continuous))
                        .overlay(
                            RoundedRectangle(cornerRadius: 13, style: .continuous)
                                .stroke(active ? store.theme.accentColor : store.theme.lineColor, lineWidth: active ? 1.6 : 1)
                        )
                    }
                    .buttonStyle(.plain)
                }
            }
        }
    }

    private var hudSection: some View {
        VStack(alignment: .leading, spacing: 9) {
            SectionTitle(title: "HUD-раскладки плеера", systemImage: "square.grid.3x3.fill")
            Text("Готовые раскладки CUSTOM_HUD: 16 элементов (обложка, кнопки, сикбар, кольцо визуализатора). Полный редактор расположения — в Android-версии; коды VM2 переносят раскладку между платформами.")
                .font(.system(size: 12))
                .foregroundColor(store.theme.mutedColor)
                .fixedSize(horizontal: false, vertical: true)
            LazyVGrid(columns: [GridItem(.flexible(), spacing: 8), GridItem(.flexible(), spacing: 8)], spacing: 8) {
                ForEach(VMTheme.hudPresets.indices, id: \.self) { i in
                    let preset = VMTheme.hudPresets[i]
                    Button {
                        store.applyHudPreset(preset.key)
                    } label: {
                        HStack(spacing: 7) {
                            Image(systemName: preset.key == "classic" ? "rectangle.grid.1x2" : (preset.key == "bottom" ? "hand.tap" : (preset.key == "minimal" ? "minus.square" : "bolt.circle")))
                                .foregroundColor(store.theme.accentColor)
                            Text(preset.name)
                                .font(.system(size: 12, weight: .semibold))
                                .foregroundColor(store.theme.textColor)
                                .lineLimit(1)
                            Spacer(minLength: 0)
                        }
                        .padding(10)
                        .frame(maxWidth: .infinity)
                        .background(store.theme.cardColor)
                        .clipShape(RoundedRectangle(cornerRadius: 11, style: .continuous))
                        .overlay(RoundedRectangle(cornerRadius: 11, style: .continuous).stroke(store.theme.lineColor, lineWidth: 1))
                    }
                    .buttonStyle(.plain)
                }
            }
        }
    }

    private var playerSection: some View {
        VStack(alignment: .leading, spacing: 11) {
            SectionTitle(title: "Плеер и анимации", systemImage: "play.rectangle.fill")
            chipRow(title: "Раскладка плеера", items: layouts.map { ($0.key, $0.label) }, selected: store.theme.playerLayout) { key in
                updateTheme { $0.playerLayout = key }
                store.showToast("Раскладка: \((layouts.first(where: { $0.key == key })?.label) ?? key)")
            }
            chipRow(title: "Визуализатор", items: visualizers, selected: store.theme.visualizer) { key in
                updateTheme { $0.visualizer = key }
            }
            chipRow(title: "Стиль сикбара", items: seekbars, selected: store.theme.seekbar) { key in
                updateTheme { $0.seekbar = key }
            }
        }
    }

    private func chipRow(title: String, items: [(String, String)], selected: String, onPick: @escaping (String) -> Void) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(title)
                .font(.system(size: 12, weight: .semibold))
                .foregroundColor(store.theme.mutedColor)
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 7) {
                    ForEach(items.indices, id: \.self) { i in
                        let item = items[i]
                        let active = selected == item.0
                        Button {
                            onPick(item.0)
                        } label: {
                            Text(item.1)
                                .font(.system(size: 12, weight: .semibold))
                                .foregroundColor(active ? Color.black : store.theme.textColor)
                                .padding(.horizontal, 11).padding(.vertical, 7)
                                .background(active ? store.theme.accentColor : store.theme.cardColor)
                                .clipShape(Capsule())
                                .overlay(Capsule().stroke(active ? Color.clear : store.theme.lineColor, lineWidth: 1))
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
    }

    private var slidersSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            SectionTitle(title: "Геометрия и масштаб", systemImage: "slider.horizontal.3")
            sliderRow("Радиус элементов", value: store.theme.radius, range: 0...28, format: "%.0f") { v in
                updateTheme { $0.radius = v }
            }
            sliderRow("Радиус карточек", value: store.theme.cardRadius, range: 0...28, format: "%.0f") { v in
                updateTheme { $0.cardRadius = v }
            }
            sliderRow("Масштаб текста", value: store.theme.fontScale, range: 0.8...1.35, format: "%.2f×") { v in
                updateTheme { $0.fontScale = v }
            }
            sliderRow("Масштаб кнопок", value: store.theme.buttonScale, range: 0.75...1.35, format: "%.2f×") { v in
                updateTheme { $0.buttonScale = v }
            }
        }
    }

    private func sliderRow(_ title: String, value: Double, range: ClosedRange<Double>, format: String, onChange: @escaping (Double) -> Void) -> some View {
        VStack(alignment: .leading, spacing: 3) {
            HStack {
                Text(title)
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundColor(store.theme.textColor)
                Spacer()
                Text(String(format: format, value))
                    .font(.system(size: 12, weight: .bold))
                    .foregroundColor(store.theme.accentColor)
            }
            Slider(
                value: Binding(
                    get: { value },
                    set: { onChange(min(range.upperBound, max(range.lowerBound, $0))) }
                ),
                in: range
            )
            .tint(store.theme.accentColor)
        }
    }

    private var exportSection: some View {
        let code = store.theme.exportVm2()
        return VStack(alignment: .leading, spacing: 9) {
            SectionTitle(title: "Экспорт темы VM2", systemImage: "square.and.arrow.up.fill")
            Text("Код переносит цвета, радиусы, раскладку плеера и HUD-раскладку между Android, desktop, PWA и iOS. Работает и импорт старых тем VM1.")
                .font(.system(size: 12))
                .foregroundColor(store.theme.mutedColor)
            Text(code)
                .font(.system(size: 10, design: .monospaced))
                .foregroundColor(store.theme.textColor.opacity(0.85))
                .lineLimit(4)
                .truncationMode(.middle)
                .padding(10)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(store.theme.surfaceColor)
                .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 10, style: .continuous).stroke(store.theme.lineColor, lineWidth: 1))
            HStack(spacing: 8) {
                Button {
                    store.copyToPasteboard(code, label: "Код VM2 скопирован")
                } label: {
                    Label("Скопировать VM2", systemImage: "doc.on.doc.fill")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundColor(Color.black)
                        .padding(.horizontal, 12).padding(.vertical, 8)
                        .background(store.theme.accentColor)
                        .clipShape(Capsule())
                }
                .buttonStyle(.plain)
                Button {
                    if store.isLoggedIn {
                        showShare = true
                    } else {
                        store.showAuth(.login)
                    }
                } label: {
                    Label("Отправить другу", systemImage: "paperplane.fill")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundColor(store.theme.textColor)
                        .padding(.horizontal, 12).padding(.vertical, 8)
                        .background(store.theme.surfaceColor)
                        .clipShape(Capsule())
                        .overlay(Capsule().stroke(store.theme.lineColor, lineWidth: 1))
                }
                .buttonStyle(.plain)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .vmCard()
    }

    private var importSection: some View {
        VStack(alignment: .leading, spacing: 9) {
            SectionTitle(title: "Импорт темы", systemImage: "square.and.arrow.down.fill")
            Text("Вставьте код VM2:…, VM1:… или JSON темы.")
                .font(.system(size: 12))
                .foregroundColor(store.theme.mutedColor)
            TextEditor(text: $importText)
                .font(.system(size: 11, design: .monospaced))
                .foregroundColor(store.theme.textColor)
                .scrollContentBackground(.hidden)
                .frame(minHeight: 86)
                .padding(8)
                .background(store.theme.surfaceColor)
                .clipShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 10, style: .continuous).stroke(store.theme.lineColor, lineWidth: 1))
            if !importError.isEmpty { ErrorBanner(text: importError) }
            Button {
                do {
                    _ = try store.applyVm2(importText)
                    importError = ""
                    importText = ""
                } catch {
                    importError = error.localizedDescription
                }
            } label: {
                PrimaryButtonLabel(title: "Применить тему", systemImage: "wand.and.stars")
            }
            .buttonStyle(.borderedProminent)
            .tint(store.theme.accentColor)
            .disabled(importText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
        }
        .vmCard()
    }

    private var resetButton: some View {
        Button {
            store.resetTheme()
        } label: {
            Label("Сбросить оформление к VibeMusic", systemImage: "arrow.counterclockwise")
                .font(.system(size: 13, weight: .semibold))
                .foregroundColor(store.theme.mutedColor)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 10)
                .background(store.theme.cardColor)
                .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).stroke(store.theme.lineColor, lineWidth: 1))
        }
        .buttonStyle(.plain)
    }
}

struct ShareThemeSheet: View {
    @EnvironmentObject var store: AppStore
    @Environment(\.dismiss) private var dismiss

    private var friends: [FriendEdge] {
        store.friends.filter { $0.status == .accepted }
    }

    var body: some View {
        ZStack {
            VMBackground()
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    HStack {
                        Text("Отправить тему другу")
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
                    Text("Друг получит тему в чате и сможет применить её одним нажатием. Код: VM2, включая HUD-раскладку.")
                        .font(.system(size: 12))
                        .foregroundColor(store.theme.mutedColor)
                    if friends.isEmpty {
                        EmptyStateView(
                            icon: "person.2",
                            title: "Нет друзей для отправки",
                            subtitle: "Добавьте друга во вкладке «Друзья» или скопируйте VM2-код"
                        )
                        .vmCard()
                    } else {
                        ForEach(friends) { edge in
                            Button {
                                Task {
                                    await store.sendThemeToFriend(peerId: edge.peer.id)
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
                    Button {
                        store.copyToPasteboard(store.theme.exportVm2(), label: "Код VM2 скопирован")
                    } label: {
                        Label("Скопировать VM2-код", systemImage: "doc.on.doc.fill")
                            .font(.system(size: 12, weight: .bold))
                            .foregroundColor(store.theme.accentColor)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 10)
                            .background(store.theme.accentSoft)
                            .clipShape(RoundedRectangle(cornerRadius: 11, style: .continuous))
                    }
                    .buttonStyle(.plain)
                }
                .padding(16)
            }
        }
        .presentationDetents([.medium, .large])
        .preferredColorScheme(.dark)
    }
}
