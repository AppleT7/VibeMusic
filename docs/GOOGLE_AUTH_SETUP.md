# Google sign-in setup for all VibeMusic clients

VibeMusic uses the same Supabase Auth project for accounts on Android, iOS, Desktop and the web/PWA. The code paths are implemented in the clients, but Google OAuth must also be enabled in the Supabase project. Client-side code cannot replace the Google OAuth client credentials.

## 1. Configure Google as a Supabase provider

1. Open the production Supabase project: https://supabase.com/dashboard/project/vzipjvkubxqrnwjslaux
2. Go to **Authentication → Sign In / Providers → Google**.
3. Enable Google and enter the Google OAuth **Web client ID** and **client secret** from the VibeMusic Google Cloud OAuth client. Never put the client secret in the repository or a client app.
4. In Google Cloud Console, add this Supabase callback to the OAuth client’s **Authorized redirect URIs**:

   `https://vzipjvkubxqrnwjslaux.supabase.co/auth/v1/callback`

5. Save the provider settings.

## 2. Add the app callbacks to Supabase Auth URL Configuration

Open **Authentication → URL Configuration → Redirect URLs** and allow these exact client destinations:

- Web/PWA (GitHub Pages): `https://applet7.github.io/VibeMusic/`
- Android and iOS deep link: `vibemusic://auth/callback`
- Windows/Linux/macOS Desktop loopback callbacks: `http://127.0.0.1:43821/auth/callback/**`

The PWA generates its actual same-origin redirect at runtime, beneath `https://applet7.github.io/VibeMusic/`. The Desktop app binds only to loopback and generates a fresh, unguessable callback path for each login attempt; the `**` wildcard is required for those one-time paths. The iOS app receives a one-time authorization code through its registered `vibemusic://auth/callback` URL scheme.

## 3. Client authentication flows

- Android prefers the native Google Credential Manager ID-token flow with a nonce. If native sign-in is unavailable, the browser fallback uses PKCE and exchanges a one-time authorization code through the same `vibemusic://auth/callback` route; the callback does not carry access or refresh tokens.
- Android browser fallback, iOS, Desktop and PWA use the Supabase PKCE authorization-code flow. They exchange the one-time code with the verifier generated and stored locally for that login attempt; the access and refresh tokens are not placed in the callback URL.
- Email/password plus the existing email confirmation/2FA flow remains available.

## 4. Verify after configuration

Test each client independently:

1. Sign in with an existing VibeMusic account on one device.
2. Sign in on a second platform using the same Google account.
3. Confirm that the same VibeMusic profile ID and existing profile are loaded (no duplicate profile).
4. Sign out and repeat, including a cancelled Google consent screen.
5. On Desktop, verify the browser returns to the running app. If port 43821 is occupied, close the other process and retry.
6. On PWA, verify login works in the installed app and normal browser tab. A PKCE callback must complete in the same browser session where it was started.

A successful CI build only verifies compilation and automated checks; it does not prove that the external Google provider credentials and redirect allowlist are configured. Do not mark Google sign-in production-ready until the cross-device live test passes.
