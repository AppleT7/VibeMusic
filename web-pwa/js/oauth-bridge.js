// Branded PKCE bridge for native VibeMusic apps (Desktop and iOS).
// It accepts only the native app callback destinations, never arbitrary URLs.
(() => {
  const params = new URLSearchParams(window.location.search);
  const targetKey = "vm.native.oauth.callback";
  const challengeKey = "vm.native.oauth.challenge";
  const kindKey = "vm.native.oauth.kind";
  const desktopTarget = params.get("vm_desktop_callback") || "";
  const iosTarget = params.get("vm_ios_callback") || "";
  const rawTarget = desktopTarget || iosTarget;
  const rawChallenge = params.get("vm_desktop_challenge") || params.get("vm_ios_challenge") || "";
  const kind = desktopTarget ? "desktop" : (iosTarget ? "ios" : "");

  const isTrustedTarget = (value, targetKind) => {
    try {
      const target = new URL(value);
      if (target.username || target.password || target.hash) return false;
      if (targetKind === "desktop") {
        return target.protocol === "http:" &&
          target.hostname === "127.0.0.1" &&
          target.port === "43821" &&
          /^\/auth\/callback\/[A-Za-z0-9_-]{28,40}$/.test(target.pathname);
      }
      if (targetKind === "ios") {
        return target.protocol === "vibemusic:" &&
          target.hostname === "auth" &&
          target.port === "" &&
          target.pathname === "/callback";
      }
      return false;
    } catch (_) {
      return false;
    }
  };

  const showBrandedReturn = (title, message, redirect) => {
    document.documentElement.lang = "ru";
    document.title = "VibeMusic — вход";
    const main = document.createElement("main");
    main.style.cssText = "min-height:100vh;display:grid;place-items:center;background:#101114;color:#f5f5f5;font:16px system-ui;padding:24px;box-sizing:border-box";
    const card = document.createElement("section");
    card.style.cssText = "width:min(440px,100%);text-align:center;background:#1b1d22;border:1px solid #343740;border-radius:22px;padding:34px 26px;box-sizing:border-box";
    const brand = document.createElement("div");
    brand.textContent = "VibeMusic";
    brand.style.cssText = "font-size:30px;font-weight:800;letter-spacing:-1px";
    const accent = document.createElement("div");
    accent.style.cssText = "width:48px;height:4px;border-radius:4px;background:#1ed760;margin:18px auto";
    const heading = document.createElement("h1");
    heading.textContent = title;
    heading.style.cssText = "font-size:21px;margin:0 0 10px";
    const text = document.createElement("p");
    text.textContent = message;
    text.style.cssText = "color:#a7aab2;line-height:1.55;margin:0";
    card.append(brand, accent, heading, text);
    main.append(card);
    document.body.replaceChildren(main);
    if (redirect) window.setTimeout(() => window.location.replace(redirect), 450);
  };

  if (kind) {
    window.__VM_DESKTOP_OAUTH_BRIDGE__ = true;
    if (!isTrustedTarget(rawTarget, kind) || !/^[A-Za-z0-9_-]{43}$/.test(rawChallenge)) {
      showBrandedReturn(
        "Не удалось начать вход",
        "Ссылка возврата недействительна. Вернитесь в VibeMusic и повторите вход.",
        ""
      );
      return;
    }
    const cfg = window.VIBEMUSIC_CONFIG || {};
    const supabaseUrl = String(cfg.supabaseUrl || "").trim().replace(/\/+$/, "");
    if (!/^https:\/\//i.test(supabaseUrl)) {
      showBrandedReturn(
        "Вход временно недоступен",
        "Не удалось подключиться к сервису авторизации VibeMusic. Повторите попытку позже.",
        ""
      );
      return;
    }
    sessionStorage.setItem(targetKey, rawTarget);
    sessionStorage.setItem(challengeKey, rawChallenge);
    sessionStorage.setItem(kindKey, kind);
    try { window.history.replaceState(null, document.title, window.location.pathname); } catch (_) {}
    const authorize = new URL("/auth/v1/authorize", supabaseUrl);
    authorize.searchParams.set("provider", "google");
    authorize.searchParams.set("redirect_to", window.location.origin + window.location.pathname);
    authorize.searchParams.set("code_challenge", rawChallenge);
    authorize.searchParams.set("code_challenge_method", "s256");
    authorize.searchParams.set("prompt", "select_account");
    window.location.replace(authorize.toString());
    return;
  }

  const callbackTarget = sessionStorage.getItem(targetKey) || "";
  const callbackChallenge = sessionStorage.getItem(challengeKey) || "";
  const callbackKind = sessionStorage.getItem(kindKey) || "";
  const code = params.get("code") || "";
  const error = params.get("error_description") || params.get("error") || "";
  if (!callbackTarget || !isTrustedTarget(callbackTarget, callbackKind) ||
      !callbackChallenge || (!code && !error)) return;

  window.__VM_DESKTOP_OAUTH_BRIDGE__ = true;
  sessionStorage.removeItem(targetKey);
  sessionStorage.removeItem(challengeKey);
  sessionStorage.removeItem(kindKey);
  const target = new URL(callbackTarget);
  if (code) target.searchParams.set("code", code);
  if (error) target.searchParams.set("error_description", error.replace(/\+/g, " "));
  showBrandedReturn(
    code ? "Возвращаемся в VibeMusic" : "Не удалось завершить вход",
    callbackKind === "ios"
      ? "Вход через Google подтверждён. Открываем VibeMusic на устройстве."
      : "Вход через Google подтверждён. Переключаемся обратно в приложение.",
    target.toString()
  );
})();
