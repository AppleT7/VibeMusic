import SwiftUI

struct VMAudioEqualizerSheet: View {
    @EnvironmentObject private var store: AppStore
    @Environment(\.dismiss) private var dismiss

    private let frequencies: [Double] = [31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000]

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    VStack(alignment: .leading, spacing: 8) {
                        Toggle(
                            "Включить эквалайзер",
                            isOn: Binding(
                                get: { store.player.equalizerEnabled },
                                set: { store.player.setEqualizerEnabled($0) }
                            )
                        )
                        .font(.system(size: 15, weight: .semibold))
                        .tint(store.theme.accentColor)

                        Text("10-полосная коррекция звука для текущего аудиопотока. Настройки сохраняются на этом устройстве.")
                            .font(.system(size: 12))
                            .foregroundColor(store.theme.mutedColor)
                    }
                    .padding(14)
                    .background(store.theme.cardColor)
                    .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))

                    VStack(alignment: .leading, spacing: 10) {
                        Text("Пресеты")
                            .font(.system(size: 14, weight: .bold))
                            .foregroundColor(store.theme.textColor)

                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                ForEach(VMEQPreset.allCases) { preset in
                                    Button(preset.title) {
                                        store.player.applyEqualizerPreset(preset)
                                    }
                                    .buttonStyle(.bordered)
                                    .tint(store.theme.accentColor)
                                }
                            }
                        }
                    }

                    VStack(alignment: .leading, spacing: 12) {
                        HStack {
                            Text("Частотные полосы")
                                .font(.system(size: 14, weight: .bold))
                                .foregroundColor(store.theme.textColor)
                            Spacer()
                            Button("Сбросить") {
                                store.player.resetEqualizer()
                            }
                            .font(.system(size: 12, weight: .semibold))
                            .foregroundColor(store.theme.accentColor)
                        }

                        ForEach(frequencies.indices, id: \.self) { index in
                            HStack(spacing: 10) {
                                Text(frequencyLabel(frequencies[index]))
                                    .font(.system(size: 11, weight: .semibold, design: .rounded))
                                    .foregroundColor(store.theme.mutedColor)
                                    .frame(width: 48, alignment: .leading)

                                Slider(
                                    value: Binding(
                                        get: { Double(store.player.equalizerBands[index]) },
                                        set: { store.player.setEqualizerBand(Float($0), at: index) }
                                    ),
                                    in: -12...12,
                                    step: 1
                                )
                                .tint(store.theme.accentColor)

                                Text(String(format: "%+.0f", store.player.equalizerBands[index]))
                                    .font(.system(size: 11, weight: .bold, design: .rounded))
                                    .foregroundColor(store.theme.textColor)
                                    .monospacedDigit()
                                    .frame(width: 38, alignment: .trailing)
                            }
                        }
                    }
                    .padding(14)
                    .background(store.theme.cardColor)
                    .clipShape(RoundedRectangle(cornerRadius: 16, style: .continuous))

                    if let message = store.player.equalizerMessage, !message.isEmpty {
                        Text(message)
                            .font(.system(size: 12, weight: .medium))
                            .foregroundColor(store.theme.mutedColor)
                            .padding(12)
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .background(store.theme.cardColor)
                            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
                    }

                    Text("Для обычных файлов эквалайзер работает через AVPlayer audio tap. На iOS до 27 HLS-потоки не поддерживают этот способ обработки.")
                        .font(.system(size: 11))
                        .foregroundColor(store.theme.mutedColor)
                        .fixedSize(horizontal: false, vertical: true)
                        .padding(.horizontal, 2)
                }
                .padding(16)
            }
            .background(store.theme.bgColor.ignoresSafeArea())
            .navigationTitle("Эквалайзер")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button("Готово") { dismiss() }
                        .foregroundColor(store.theme.accentColor)
                }
            }
        }
        .preferredColorScheme(.dark)
        .presentationDetents([.medium, .large])
    }

    private func frequencyLabel(_ frequency: Double) -> String {
        frequency >= 1000 ? String(format: "%.0fk", frequency / 1000) : String(format: "%.0f", frequency)
    }
}
