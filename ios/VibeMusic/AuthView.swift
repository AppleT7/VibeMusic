import SwiftUI
import UIKit

struct AuthView: View {
    @EnvironmentObject var store: AppStore
    @State private var email = ""
    @State private var password = ""
    @State private var username = ""
    @State private var displayName = ""
    @State private var code = ""

    var body: some View {
        ZStack {
            VMBackground()
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    HStack {
                        Spacer()
                        Button {
                            store.closeAuth()
                        } label: {
                            Image(systemName: "xmark.circle.fill")
                                .font(.system(size: 26))
                                .foregroundColor(store.theme.mutedColor)
                        }
                        .buttonStyle(.plain)
                    }
                    if let step = store.authStep {
                        switch step {
                        case .login:
                            loginForm
                        case .register:
                            registerForm
                        case .otp(let otpEmail, let mode):
                            otpForm(email: otpEmail, mode: mode)
                        }
                    }
                }
                .padding(.horizontal, 18)
                .padding(.bottom, 28)
            }
        }
        .presentationDetents([.large])
        .preferredColorScheme(.dark)
    }

    private func titleBlock(_ title: String, _ subtitle: String) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(title)
                .font(.system(size: 24, weight: .heavy))
                .foregroundColor(store.theme.textColor)
            Text(subtitle)
                .font(.system(size: 13))
                .foregroundColor(store.theme.mutedColor)
        }
    }

    private func fieldLabel(_ title: String, _ text: Binding<String>, secure: Bool = false, keyboard: UIKeyboardType = .default) -> some View {
        VStack(alignment: .leading, spacing: 5) {
            Text(title)
                .font(.system(size: 12, weight: .semibold))
                .foregroundColor(store.theme.mutedColor)
            Group {
                if secure {
                    SecureField("", text: text)
                } else {
                    TextField("", text: text)
                }
            }
            .keyboardType(keyboard)
            .textInputAutocapitalization(.never)
            .autocorrectionDisabled(true)
            .padding(12)
            .background(store.theme.surfaceColor)
            .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 12, style: .continuous)
                    .stroke(store.theme.lineColor, lineWidth: 1)
            )
            .foregroundColor(store.theme.textColor)
        }
    }

    private var loginForm: some View {
        VStack(alignment: .leading, spacing: 13) {
            titleBlock("Вход в VibeMusic", "Email и пароль, затем обязательный код 2FA на почту.")
            fieldLabel("Email", $email, keyboard: .emailAddress)
            fieldLabel("Пароль", $password, secure: true)
            if !store.authError.isEmpty { ErrorBanner(text: store.authError) }
            Button {
                Task {
                    await store.login(email: email, password: password)
                }
            } label: {
                PrimaryButtonLabel(title: "Войти и получить код 2FA", systemImage: "lock.shield.fill")
            }
            .buttonStyle(.borderedProminent)
            .tint(store.theme.accentColor)
            .disabled(store.authBusy)

            if store.authBusy { LoadingRow() }

            Button {
                guard let url = store.googleOAuthURL() else { return }
                UIApplication.shared.open(url)
            } label: {
                PrimaryButtonLabel(title: "Продолжить с Google", systemImage: "person.crop.circle.badge.checkmark")
            }
            .buttonStyle(.bordered)
            .tint(store.theme.accentColor)
            .disabled(store.authBusy)

            Button {
                store.showAuth(.register)
            } label: {
                Text("Нет аккаунта? Зарегистрироваться")
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundColor(store.theme.accentColor)
            }
            .buttonStyle(.plain)

            Text("Забыли пароль? Восстановление — через поддержку в Telegram @VAYRO012.")
                .font(.system(size: 11))
                .foregroundColor(store.theme.mutedColor)
        }
    }

    private var registerForm: some View {
        VStack(alignment: .leading, spacing: 13) {
            titleBlock("Регистрация в VibeMusic", "После регистрации на почту придёт код подтверждения. Пароль — не короче 6 символов.")
            fieldLabel("Email", $email, keyboard: .emailAddress)
            fieldLabel("Логин (@username)", $username)
            fieldLabel("Отображаемое имя", $displayName)
            fieldLabel("Пароль", $password, secure: true)
            if !store.authError.isEmpty { ErrorBanner(text: store.authError) }
            Button {
                Task {
                    await store.register(email: email, password: password, username: username, displayName: displayName)
                }
            } label: {
                PrimaryButtonLabel(title: "Создать аккаунт", systemImage: "person.badge.plus")
            }
            .buttonStyle(.borderedProminent)
            .tint(store.theme.accentColor)
            .disabled(store.authBusy)

            if store.authBusy { LoadingRow() }

            Button {
                guard let url = store.googleOAuthURL() else { return }
                UIApplication.shared.open(url)
            } label: {
                PrimaryButtonLabel(title: "Продолжить с Google", systemImage: "person.crop.circle.badge.checkmark")
            }
            .buttonStyle(.bordered)
            .tint(store.theme.accentColor)
            .disabled(store.authBusy)

            Button {
                store.showAuth(.login)
            } label: {
                Text("Уже есть аккаунт? Войти")
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundColor(store.theme.accentColor)
            }
            .buttonStyle(.plain)

            Text("Ваш публичный ID вида VM-XXXXXX создаётся автоматически. Имена популярных артистов защищены от подделок.")
                .font(.system(size: 11))
                .foregroundColor(store.theme.mutedColor)
        }
    }

    private func otpForm(email otpEmail: String, mode: String) -> some View {
        VStack(alignment: .leading, spacing: 13) {
            titleBlock(
                "Подтверждение почты",
                mode == "login"
                    ? "Пароль верный. Для входа обязателен код 2FA — он отправлен на \(otpEmail)."
                    : "Аккаунт создан. Введите код подтверждения, отправленный на \(otpEmail)."
            )
            fieldLabel("Код из письма", $code, keyboard: .numberPad)
            if !store.authError.isEmpty { ErrorBanner(text: store.authError) }
            Button {
                Task {
                    await store.verifyOtp(email: otpEmail, code: code, mode: mode)
                }
            } label: {
                PrimaryButtonLabel(title: "Подтвердить", systemImage: "checkmark.circle.fill")
            }
            .buttonStyle(.borderedProminent)
            .tint(store.theme.accentColor)
            .disabled(store.authBusy)

            if store.authBusy { LoadingRow() }

            Button {
                guard let url = store.googleOAuthURL() else { return }
                UIApplication.shared.open(url)
            } label: {
                PrimaryButtonLabel(title: "Продолжить с Google", systemImage: "person.crop.circle.badge.checkmark")
            }
            .buttonStyle(.bordered)
            .tint(store.theme.accentColor)
            .disabled(store.authBusy)

            HStack {
                Button {
                    Task { await store.resendOtp(email: otpEmail, isSignup: mode == "signup") }
                } label: {
                    Text("Отправить код ещё раз")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundColor(store.theme.accentColor)
                }
                .buttonStyle(.plain)
                Spacer()
                Button {
                    store.showAuth(mode == "login" ? .login : .register)
                } label: {
                    Text("Изменить email")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundColor(store.theme.mutedColor)
                }
                .buttonStyle(.plain)
            }

            Text("Не пришло письмо? Проверьте папку «Спам». Повторная отправка доступна раз в 60 секунд.")
                .font(.system(size: 11))
                .foregroundColor(store.theme.mutedColor)
        }
    }
}
