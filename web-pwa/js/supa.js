/* VibeMusic PWA — Supabase REST/Auth/Storage/2FA/social/community client. */
(() => {
  'use strict';
  const VM = window.VM;

  // ---------- Config & session ----------
  VM.loadConfig = () => {
    // Server connection is baked into config.js at build/deploy time; no user-facing setup.
    const base = window.VIBEMUSIC_CONFIG || {};
    return {
      supabaseUrl: String(base.supabaseUrl || '').trim().replace(/\/+$/, ''),
      supabaseAnonKey: String(base.supabaseAnonKey || '').trim(),
    };
  };
  VM.isConfigured = (cfg) => {
    const c = cfg || VM.config;
    return !!(c && /^https?:\/\//i.test(c.supabaseUrl || '') && (c.supabaseAnonKey || '').length >= 20 &&
      !/YOUR_|YOUR_PROJECT/i.test(c.supabaseUrl + c.supabaseAnonKey));
  };

  VM.config = VM.loadConfig();
  VM.profile = VM.lsGet('vm.profile', null);
  let refreshPromise = null;

  function loadSession() {
    const s = VM.lsGet('vm.session', null);
    if (!s || !s.accessToken) return null;
    return s;
  }
  VM.loadSession = loadSession;
  VM.session = VM.loadSession();

  VM.saveSession = () => { if (VM.session) VM.lsSet('vm.session', VM.session); };
  VM.cacheProfile = () => { if (VM.profile) VM.lsSet('vm.profile', VM.profile); };
  VM.clearSession = () => {
    VM.session = null;
    VM.profile = null;
    VM.lsDel('vm.session');
    VM.lsDel('vm.profile');
  };
  VM.isLoggedIn = () => !!(VM.session && VM.session.accessToken && VM.session.userId);

  const enc = (v) => encodeURIComponent(String(v == null ? '' : v));
  const encStar = (v) => encodeURIComponent(String(v == null ? '' : v)).replace(/%2A/g, '*');

  function friendlyError(raw, code) {
    let text = '';
    try {
      const o = JSON.parse(raw);
      for (const k of ['msg', 'error_description', 'message', 'error', 'hint', 'error_code']) {
        if (o && typeof o[k] === 'string' && o[k].trim()) { text = o[k]; break; }
      }
    } catch (_) {}
    if (!text) text = String(raw || '').slice(0, 220) || ('HTTP ' + code);
    const marker = 'ARTIST_IMPERSONATION:';
    const idx = text.indexOf(marker);
    if (idx >= 0) text = text.slice(idx + marker.length).trim();
    const low = text.toLowerCase();
    if (low.includes('invalid login credentials')) return 'Неверный email или пароль';
    if (low.includes('email not confirmed')) return 'Почта не подтверждена — введите код из письма';
    if (low.includes('signups not allowed for otp')) return 'Аккаунт с этим email не найден';
    if (low.includes('token has expired') || low.includes('otp_expired') || low.includes('is invalid') || low.includes('invalid otp')) return 'Код устарел или неверен. Запросите новый.';
    if (low.includes('only request this after')) return 'Подождите 60 секунд перед повторной отправкой кода.';
    if (low.includes('rate limit') || code === 429) return 'Слишком много попыток. Проверьте «Спам» или повторите позже.';
    if (low.includes('already registered') || low.includes('already been registered')) return 'Этот email уже зарегистрирован';
    if (low.includes('duplicate key') || low.includes('profiles_username_key')) return 'Такое имя пользователя уже занято';
    if (low.includes('failed to fetch') || low.includes('networkerror')) return 'Нет соединения. Проверьте интернет и повторите.';
    return text;
  }
  VM.friendlyError = friendlyError;

  // Core REST fetch. Security contract: publishable key only in `apikey`;
  // Authorization: Bearer carries ONLY a real user access token (or legacy non-publishable key).
  async function api(path, opts = {}) {
    if (!VM.isConfigured()) {
      throw new Error('Сервис временно недоступен. Проверьте интернет и повторите.');
    }
    const cfg = VM.config;
    const url = /^https?:\/\//i.test(path) ? path : cfg.supabaseUrl + path;
    const headers = Object.assign({}, opts.headers || {});
    const key = cfg.supabaseAnonKey;
    if (key) headers['apikey'] = key;

    let token = opts.token;
    if (token === undefined && opts.auth !== false) token = VM.session ? VM.session.accessToken : null;
    if (token) {
      headers['Authorization'] = 'Bearer ' + token;
    } else if (!key.startsWith('sb_publishable_')) {
      // Legacy anon JWT keys are accepted as Bearer; publishable keys NEVER are.
      headers['Authorization'] = 'Bearer ' + key;
    }

    let body = opts.body;
    if (body !== undefined && body !== null && !(body instanceof Blob) && !(body instanceof FormData) &&
        !(body instanceof ArrayBuffer) && typeof body !== 'string') {
      headers['Content-Type'] = headers['Content-Type'] || 'application/json';
      body = JSON.stringify(body);
    }
    const method = opts.method || (body !== undefined && body !== null ? 'POST' : 'GET');
    if (opts.prefer) headers['Prefer'] = opts.prefer;

    let resp;
    try {
      resp = await fetch(url, { method, headers, body, cache: 'no-store' });
    } catch (_) {
      throw new Error('Нет соединения с сервером. Проверьте интернет и повторите.');
    }

    if (resp.status === 401 && opts.auth !== false && !opts._retried && VM.session && VM.session.refreshToken &&
        token && token === VM.session.accessToken) {
      const refreshed = await refreshSession();
      if (refreshed) return api(path, Object.assign({}, opts, { _retried: true }));
    }

    const text = await resp.text();
    if (!resp.ok) {
      const error = new Error(friendlyError(text, resp.status));
      error.status = resp.status;
      throw error;
    }
    if (!text) return null;
    if (opts.rawText) return text;
    try { return JSON.parse(text); } catch (_) { return text; }
  }
  VM.api = api;

  VM.testConnection = async () => {
    await api('/rest/v1/community_tracks?select=id&limit=1', { auth: false });
    return true;
  };

  // ---------- Email domain guard (mirrors Android EmailDomainValidator) ----------
  const DISPOSABLE_ROOTS = [
    'tempmail', 'temp-mail', '10minutemail', 'guerrillamail', 'mailinator', 'yopmail', 'sharklasers',
    'trashmail', 'dispostable', 'fakeinbox', 'getnada', 'maildrop', 'mohmal', 'emailondeck',
    'throwawaymail', 'mintemail', 'dropmail', 'tempr', 'spambox', 'mailnesia',
  ];
  function detectProviderTypo(domain, firstLabel, tld, parts) {
    if (parts.length !== 2) return null;
    switch (firstLabel) {
      case 'gmail': return domain !== 'gmail.com' ? 'gmail.com' : null;
      case 'gamil': case 'gmial': case 'gmai': case 'gnail': case 'gmaill':
      case 'gimail': case 'gmsil': case 'gmal': case 'gmaiil': return 'gmail.com';
      case 'googlemail': return domain !== 'googlemail.com' ? 'googlemail.com' : null;
      case 'yandex': return !['yandex.ru', 'yandex.com', 'yandex.by', 'yandex.kz', 'yandex.ua'].includes(domain) ? 'yandex.ru' : null;
      case 'yande': case 'yadnex': case 'yndex': case 'yamdex': return 'yandex.ru';
      case 'ya': return domain !== 'ya.ru' ? 'ya.ru' : null;
      case 'mail': return domain !== 'mail.ru' ? 'mail.ru' : null;
      case 'maill': case 'mial': case 'mal': return tld === 'ru' ? 'mail.ru' : null;
      case 'bk': return domain !== 'bk.ru' ? 'bk.ru' : null;
      case 'list': return domain !== 'list.ru' ? 'list.ru' : null;
      case 'inbox': return domain !== 'inbox.ru' ? 'inbox.ru' : null;
      case 'rambler': return domain !== 'rambler.ru' ? 'rambler.ru' : null;
      case 'icloud': return domain !== 'icloud.com' ? 'icloud.com' : null;
      case 'outlook': return domain !== 'outlook.com' ? 'outlook.com' : null;
      case 'hotmail': return domain !== 'hotmail.com' ? 'hotmail.com' : null;
      case 'proton': return domain !== 'proton.me' ? 'proton.me' : null;
      case 'protonmail': return domain !== 'protonmail.com' ? 'protonmail.com' : null;
      case 'vk': return domain !== 'vk.com' ? 'vk.com' : null;
      default: return null;
    }
  }
  async function fetchDoh(url, jsonHeader) {
    const ctrl = new AbortController();
    const timer = setTimeout(() => ctrl.abort(), 4000);
    try {
      const headers = jsonHeader ? { Accept: 'application/dns-json' } : {};
      const r = await fetch(url, { headers, signal: ctrl.signal, cache: 'no-store' });
      if (!r.ok) return 'UNAVAILABLE';
      const d = await r.json();
      const status = d && typeof d.Status === 'number' ? d.Status : -1;
      if (status === 3 || status !== 0) return 'INVALID';
      const answers = Array.isArray(d.Answer) ? d.Answer : [];
      const hasMx = answers.some((a) => a && a.type === 15 && String(a.data || '').trim() && String(a.data || '').trim() !== '0 .');
      return hasMx ? 'VALID' : 'INVALID';
    } catch (_) {
      return 'UNAVAILABLE';
    } finally { clearTimeout(timer); }
  }
  VM.validateEmail = async (email) => {
    const raw = String(email || '').trim();
    const m = /^[A-Za-z0-9][A-Za-z0-9._%+-]{0,62}[A-Za-z0-9_%+-]?@[A-Za-z0-9][A-Za-z0-9.-]{0,250}\.[A-Za-z]{2,24}$/.exec(raw);
    if (!m || raw.includes('..')) throw new Error('Введите корректный адрес почты (например, name@gmail.com).');
    const domain = m[0].slice(m[0].lastIndexOf('@') + 1).toLowerCase();
    const parts = domain.split('.');
    if (parts.length < 2 || parts.some((p) => !p)) throw new Error('Некорректный домен почты «' + domain + '».');
    const firstLabel = parts[0];
    const tld = parts[parts.length - 1];
    const suggestion = detectProviderTypo(domain, firstLabel, tld, parts);
    if (suggestion) {
      throw new Error('Неверный домен «' + domain + '» — похоже на опечатку (возможно, вы имели в виду ' + suggestion + '?).');
    }
    if (DISPOSABLE_ROOTS.some((root) => firstLabel === root || domain === root || domain.includes('.' + root + '.') || domain.startsWith(root + '.'))) {
      throw new Error('Временные почтовые сервисы («' + domain + '») запрещены. Используйте постоянную почту.');
    }
    let status = await fetchDoh('https://dns.google/resolve?name=' + enc(domain) + '&type=MX', false);
    if (status === 'UNAVAILABLE') {
      status = await fetchDoh('https://cloudflare-dns.com/dns-query?name=' + enc(domain) + '&type=MX', true);
    }
    if (status === 'INVALID') {
      throw new Error('Домен «' + domain + '» не существует или не принимает письма (нет MX-записи). Проверьте адрес.');
    }
    // UNAVAILABLE: offline / DoH blocked — do not block registration.
  };

  // ---------- Artist anti-impersonation guard (client mirror; DB trigger is source of truth) ----------
  const RESERVED_ARTISTS = new Set([
    'madkid', 'madk1d', 'villian', 'face', 'macan', 'egorkreed', 'morgenshtern', 'toxis', 'miyagi',
    'scriptonite', 'oxxxymiron', 'kizaru', 'bigbabytape', 'friendlythug52ngg', 'icegergert', 'tfest',
    'pharaoh', 'basta', 'zivert', 'instasamka', 'dora', 'thrillpill', 'drake', 'theweeknd', 'travisscott',
    'kanyewest', 'billieeilish', 'taylorswift', 'eminem', 'playboicarti', 'kendricklamar', 'postmalone', 'badbunny',
  ]);
  function normalizeArtist(raw) {
    let s = String(raw || '').toLowerCase().replace(/ё/g, 'е');
    s = s.replace(/[\s\-_]/g, '').replace(/[^a-zа-я0-9]/g, '');
    const map = { 'а': 'a', 'е': 'e', 'о': 'o', 'р': 'p', 'с': 'c', 'у': 'y', 'х': 'x', 'к': 'k', 'м': 'm', 'т': 't', 'в': 'b', 'н': 'h', '0': 'o', '1': 'i', '3': 'e', '4': 'a', '5': 's', '7': 't' };
    return s.split('').map((c) => map[c] || c).join('');
  }
  VM.normalizeArtist = normalizeArtist;
  VM.checkArtistGuard = (title, artist, extraSlugs) => {
    if (String(title || '').trim().length < 2) throw new Error('Название трека слишком короткое');
    const reserved = new Set(RESERVED_ARTISTS);
    if (extraSlugs) for (const s of extraSlugs) if (s) reserved.add(String(s).toLowerCase());
    const parts = String(artist || '').split(/\s*(?:,|&|feat\.?|ft\.?|\sx\s|\sи\s)\s*/i);
    for (const part of parts) {
      const slug = normalizeArtist(part);
      if (slug.length >= 2 && reserved.has(slug)) {
        throw new Error('Имя артиста «' + part.trim() + '» защищено. Подтвердите авторство в профиле или используйте свой псевдоним.');
      }
    }
  };

  // ---------- Auth: Email+Password with MANDATORY 2FA OTP ----------
  function decodeJwtSub(token) {
    try {
      const payload = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
      const o = JSON.parse(VM.b64decodeUtf8(payload));
      return o.sub || '';
    } catch (_) { return ''; }
  }

  function applyAuthPayload(data, email) {
    if (!data || !data.access_token) throw new Error('Сервер не вернул сессию');
    const uid = (data.user && data.user.id) || decodeJwtSub(data.access_token);
    if (!uid) throw new Error('Не удалось определить ID пользователя');
    const expiresIn = Number(data.expires_in || 3600);
    VM.session = {
      accessToken: data.access_token,
      refreshToken: data.refresh_token || '',
      userId: uid,
      email: (data.user && data.user.email) || String(email || '').trim(),
      expiresAt: Date.now() + expiresIn * 1000,
    };
    VM.saveSession();
    return VM.session;
  }

  async function refreshSession() {
    if (!VM.session || !VM.session.refreshToken) return false;
    if (refreshPromise) return refreshPromise;
    refreshPromise = (async () => {
      try {
        const data = await api('/auth/v1/token?grant_type=refresh_token', {
          method: 'POST', auth: false,
          body: { refresh_token: VM.session.refreshToken },
        });
        if (!data || !data.access_token) throw new Error('empty refresh');
        applyAuthPayload(data, VM.session.email);
        return true;
      } catch (_) {
        return false;
      } finally {
        refreshPromise = null;
      }
    })();
    return refreshPromise;
  }
  VM.refreshSession = refreshSession;

  async function fetchProfileRow() {
    const uid = VM.session.userId;
    const rows = await api('/rest/v1/profiles?id=eq.' + enc(uid) + '&select=*&limit=1');
    return Array.isArray(rows) && rows.length ? rows[0] : null;
  }

  function mapProfile(row, fallbackEmail) {
    if (!row) return null;
    return {
      id: row.id,
      publicId: row.public_id || '',
      username: row.username || '',
      displayName: row.display_name || row.username || '',
      bio: row.bio || '',
      avatarUrl: /^https?:/i.test(row.avatar_url || '') ? row.avatar_url : '',
      role: row.role || 'user',
      verifiedArtistName: row.verified_artist_name || '',
      shareListening: row.share_listening !== false,
      nowPlayingTitle: row.now_playing_title || '',
      nowPlayingArtist: row.now_playing_artist || '',
      email: (VM.session && VM.session.email) || fallbackEmail || '',
    };
  }
  VM.mapProfile = mapProfile;

  async function ensureProfile(meta = {}) {
    let row = await fetchProfileRow();
    if (row) return row;
    const email = (VM.session && VM.session.email) || '';
    const baseUser = String(meta.username || (email.split('@')[0] || 'user')).replace(/[^a-zA-Z0-9_.]/g, '_').slice(0, 20) || ('user_' + VM.uid6().toLowerCase());
    const displayName = String(meta.displayName || meta.display_name || baseUser).trim().slice(0, 40) || baseUser;
    for (let attempt = 0; attempt < 4; attempt++) {
      const username = attempt === 0 ? baseUser : (baseUser.slice(0, 16) + '_' + Math.floor(1000 + Math.random() * 9000));
      try {
        await api('/rest/v1/profiles', {
          method: 'POST', prefer: 'resolution=merge-duplicates,return=representation',
          body: { id: VM.session.userId, username, display_name: displayName, bio: '', share_listening: true },
        });
        row = await fetchProfileRow();
        if (row) return row;
      } catch (e) {
        if (attempt === 3) throw e;
      }
    }
    return fetchProfileRow();
  }
  VM.ensureProfile = ensureProfile;

  VM.refreshProfile = async () => {
    if (!VM.isLoggedIn() || !VM.isConfigured()) return null;
    try {
      const row = await ensureProfile();
      VM.profile = mapProfile(row);
      VM.cacheProfile();
      return VM.profile;
    } catch (e) {
      if (VM.profile) return VM.profile; // offline fallback from cache
      return null;
    }
  };

  VM.signUp = async ({ email, password, username, displayName }) => {
    if (!VM.isConfigured()) throw new Error('Сервис временно недоступен. Проверьте интернет и повторите.');
    const cleanEmail = String(email || '').trim();
    await VM.validateEmail(cleanEmail);
    if (String(password || '').length < 6) throw new Error('Пароль должен быть не короче 6 символов');
    const cleanUser = String(username || '').trim();
    if (!/^[a-zA-Z0-9_.]{3,24}$/.test(cleanUser)) throw new Error('Логин: 3–24 символа (латиница, цифры, _ и .)');
    const cleanName = String(displayName || cleanUser).trim().slice(0, 40);
    const data = await api('/auth/v1/signup?redirect_to=' + enc(VM.AUTH_CALLBACK), {
      method: 'POST', auth: false,
      body: { email: cleanEmail, password, data: { username: cleanUser, display_name: cleanName } },
    });
    if (data && data.access_token) {
      applyAuthPayload(data, cleanEmail);
      const row = await ensureProfile({ username: cleanUser, displayName: cleanName });
      VM.profile = mapProfile(row);
      VM.cacheProfile();
      return { step: 'done' };
    }
    VM.pendingMeta = { username: cleanUser, displayName: cleanName };
    return { step: 'otp', mode: 'signup', email: cleanEmail };
  };

  VM.login = async ({ email, password }) => {
    if (!VM.isConfigured()) throw new Error('Supabase не настроен. Укажите URL и ключ в «Ещё → Подключение Supabase».');
    const cleanEmail = String(email || '').trim();
    await VM.validateEmail(cleanEmail);
    if (!password) throw new Error('Введите пароль');
    // Step 1: verify password without keeping the pre-2FA session.
    const pre = await api('/auth/v1/token?grant_type=password', {
      method: 'POST', auth: false, body: { email: cleanEmail, password },
    });
    const preToken = pre && pre.access_token;
    if (preToken) {
      try {
        await fetch(VM.config.supabaseUrl + '/auth/v1/logout', {
          method: 'POST',
          headers: {
            'apikey': VM.config.supabaseAnonKey,
            'Authorization': 'Bearer ' + preToken,
            'Content-Type': 'application/json',
          },
          body: '{}',
        });
      } catch (_) {}
    }
    // Step 2: mandatory email OTP for login (create_user=false).
    await api('/auth/v1/otp', { method: 'POST', auth: false, body: { email: cleanEmail, create_user: false } });
    return { step: 'otp', mode: 'login', email: cleanEmail };
  };

  // Google OAuth uses the same Supabase Auth project and returns to this PWA origin.
  const GOOGLE_PKCE_VERIFIER_KEY = 'vm.googleOAuth.codeVerifier';

  function base64Url(bytes) {
    let binary = '';
    for (const byte of bytes) binary += String.fromCharCode(byte);
    return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/g, '');
  }

  VM.startGoogleOAuth = async () => {
    if (!VM.isConfigured()) throw new Error('Вход через Google временно недоступен: сервис не настроен.');
    if (!window.crypto || !window.crypto.subtle) throw new Error('Для защищённого входа через Google нужен HTTPS и современный браузер.');
    const random = new Uint8Array(32);
    window.crypto.getRandomValues(random);
    const verifier = base64Url(random);
    const digest = await window.crypto.subtle.digest('SHA-256', new TextEncoder().encode(verifier));
    const challenge = base64Url(new Uint8Array(digest));
    sessionStorage.setItem(GOOGLE_PKCE_VERIFIER_KEY, verifier);

    const redirectTo = window.location.origin + window.location.pathname + window.location.search;
    const authorize = new URL('/auth/v1/authorize', VM.config.supabaseUrl);
    authorize.searchParams.set('provider', 'google');
    authorize.searchParams.set('redirect_to', redirectTo);
    authorize.searchParams.set('code_challenge', challenge);
    authorize.searchParams.set('code_challenge_method', 's256');
    authorize.searchParams.set('prompt', 'select_account');
    window.location.assign(authorize.toString());
  };

  // PKCE returns a short-lived one-time code, not reusable access tokens in the URL.
  VM.consumeGoogleOAuthCallback = async () => {
    const params = new URLSearchParams(window.location.search || '');
    const code = params.get('code') || '';
    const errorDescription = params.get('error_description') || params.get('error') || '';
    if (!code && !errorDescription) return false;

    const verifier = sessionStorage.getItem(GOOGLE_PKCE_VERIFIER_KEY) || '';
    sessionStorage.removeItem(GOOGLE_PKCE_VERIFIER_KEY);
    const cleanUrl = window.location.pathname + window.location.search.replace(/\?[^#]*/, '') + '#/home';
    const clearCallbackUrl = () => window.history.replaceState(null, document.title, cleanUrl);

    if (errorDescription) {
      clearCallbackUrl();
      throw new Error(errorDescription.replace(/\+/g, ' '));
    }
    if (!verifier) {
      clearCallbackUrl();
      throw new Error('Не найден проверочный код OAuth. Запустите вход через Google ещё раз.');
    }

    try {
      const tokens = await api('/auth/v1/token?grant_type=pkce', {
        method: 'POST',
        auth: false,
        body: { auth_code: code, code_verifier: verifier },
      });
      if (!tokens || !tokens.access_token || !tokens.refresh_token) {
        throw new Error('Supabase не вернул сессию Google.');
      }
      let user = tokens.user;
      if (!user || !user.id) {
        user = await api('/auth/v1/user', { auth: false, token: tokens.access_token });
      }
      if (!user || !user.id) throw new Error('Не удалось подтвердить Google-аккаунт.');
      applyAuthPayload(Object.assign({}, tokens, { user }), user.email || '');

      const userMeta = user.user_metadata || {};
      const emailName = String(user.email || '').split('@')[0];
      const username = userMeta.username || emailName || ('user_' + VM.uid6().toLowerCase());
      const displayName = userMeta.display_name || userMeta.full_name || userMeta.name || username;
      const row = await ensureProfile({ username, displayName });
      VM.profile = mapProfile(row);
      VM.cacheProfile();
      clearCallbackUrl();
      VM.toast('Вход через Google выполнен');
      return true;
    } catch (error) {
      VM.clearSession();
      clearCallbackUrl();
      throw error;
    }
  };

  VM.verifyOtp = async ({ email, code, mode, meta }) => {
    if (!VM.isConfigured()) throw new Error('Сервис временно недоступен. Проверьте интернет и повторите.');
    const cleanEmail = String(email || '').trim();
    const digits = String(code || '').replace(/\D/g, '');
    if (digits.length < 6 || digits.length > 8) throw new Error('Введите 6–8-значный код из письма');
    const types = mode === 'login' ? ['email', 'magiclink', 'signup'] : ['signup', 'email'];
    let lastErr = null;
    let verified = null;
    for (const type of types) {
      try {
        verified = await api('/auth/v1/verify', {
          method: 'POST', auth: false, body: { email: cleanEmail, token: digits, type },
        });
        if (verified && verified.access_token) break;
      } catch (e) { lastErr = e; }
    }
    if (!verified || !verified.access_token) throw (lastErr || new Error('Не удалось подтвердить код'));
    applyAuthPayload(verified, cleanEmail);
    const userMeta = (verified.user && verified.user.user_metadata) || {};
    const pending = meta || VM.pendingMeta || {};
    const username = pending.username || userMeta.username || cleanEmail.split('@')[0] || ('user_' + VM.uid6().toLowerCase());
    const displayName = pending.displayName || userMeta.display_name || userMeta.full_name || username;
    const row = await ensureProfile({ username, displayName });
    VM.pendingMeta = null;
    VM.profile = mapProfile(row);
    VM.cacheProfile();
    return VM.profile;
  };

  VM.restoreAuth = async () => {
    if (!VM.isLoggedIn() || !VM.isConfigured()) return null;
    const p = await VM.refreshProfile();
    if (p) return p;
    if (!VM.session) return null;
    return VM.profile;
  };

  VM.logout = async () => {
    if (VM.session && VM.session.accessToken && VM.isConfigured()) {
      try {
        await fetch(VM.config.supabaseUrl + '/auth/v1/logout', {
          method: 'POST',
          headers: {
            'apikey': VM.config.supabaseAnonKey,
            'Authorization': 'Bearer ' + VM.session.accessToken,
            'Content-Type': 'application/json',
          },
          body: '{}',
        });
      } catch (_) {}
    }
    VM.clearSession();
    VM.pendingMeta = null;
  };

  VM.deleteAccount = async () => {
    if (!VM.isLoggedIn()) throw new Error('Вы не вошли в аккаунт');
    await api('/rest/v1/rpc/delete_my_account', { method: 'POST', body: {} });
    VM.clearSession();
  };

  VM.updateProfile = async (fields) => {
    if (!VM.isLoggedIn()) throw new Error('Войдите в аккаунт');
    const clean = {};
    if (fields.username !== undefined) {
      const u = String(fields.username).trim();
      if (!/^[a-zA-Z0-9_.]{3,24}$/.test(u)) throw new Error('Логин: 3–24 символа (латиница, цифры, _ и .)');
      clean.username = u;
    }
    if (fields.displayName !== undefined) {
      const d = String(fields.displayName).trim();
      if (d.length < 1) throw new Error('Введите отображаемое имя');
      clean.display_name = d.slice(0, 40);
    }
    if (fields.bio !== undefined) clean.bio = String(fields.bio).slice(0, 200);
    if (fields.shareListening !== undefined) clean.share_listening = !!fields.shareListening;
    if (fields.avatarUrl !== undefined && fields.avatarUrl) clean.avatar_url = fields.avatarUrl;
    if (!Object.keys(clean).length) return VM.profile;
    await api('/rest/v1/profiles?id=eq.' + enc(VM.session.userId), { method: 'PATCH', body: clean });
    const row = await fetchProfileRow();
    if (row) { VM.profile = mapProfile(row); VM.cacheProfile(); }
    return VM.profile;
  };

  let npTimer = null;
  VM.syncNowPlaying = (title, artist) => {
    if (!VM.isLoggedIn() || !VM.isConfigured()) return;
    if (VM.profile && VM.profile.shareListening === false) return;
    clearTimeout(npTimer);
    npTimer = setTimeout(async () => {
      try {
        await api('/rest/v1/profiles?id=eq.' + enc(VM.session.userId), {
          method: 'PATCH',
          body: { now_playing_title: String(title || '').slice(0, 100), now_playing_artist: String(artist || '').slice(0, 100) },
        });
      } catch (_) {}
    }, 700);
  };

  VM.uploadObject = async (bucket, objectPath, blob, contentType) => {
    if (!VM.isLoggedIn()) throw new Error('Войдите в аккаунт');
    const cfg = VM.config;
    const url = cfg.supabaseUrl + '/storage/v1/object/' + bucket + '/' + objectPath.split('/').map(enc).join('/');
    let resp;
    try {
      resp = await fetch(url, {
        method: 'POST',
        headers: {
          'apikey': cfg.supabaseAnonKey,
          'Authorization': 'Bearer ' + VM.session.accessToken,
          'Content-Type': contentType || 'application/octet-stream',
          'x-upsert': 'true',
        },
        body: blob,
      });
    } catch (_) { throw new Error('Нет соединения при загрузке файла'); }
    const text = await resp.text();
    if (!resp.ok) throw new Error(friendlyError(text, resp.status) || 'Ошибка загрузки файла');
    return cfg.supabaseUrl + '/storage/v1/object/public/' + bucket + '/' + objectPath;
  };

  VM.uploadAvatar = async (file) => {
    if (!file) throw new Error('Выберите изображение');
    if (!/^image\//.test(file.type || '')) throw new Error('Нужен файл изображения');
    if (file.size > 5 * 1024 * 1024) throw new Error('Аватар максимум 5 МБ');
    const ext = (file.name.split('.').pop() || 'jpg').toLowerCase().replace(/[^a-z0-9]/g, '') || 'jpg';
    const objectPath = VM.session.userId + '/avatar-' + Date.now() + '.' + ext;
    const url = await VM.uploadObject('avatars', objectPath, file, file.type || 'image/jpeg');
    await VM.updateProfile({ avatarUrl: url });
    return url;
  };

  // ---------- Friends & chat ----------
  function mapPeer(row) {
    const share = row.share_listening !== false;
    return {
      id: row.id,
      publicId: row.public_id || '',
      username: row.username || '',
      displayName: row.display_name || row.username || 'Пользователь',
      bio: row.bio || '',
      avatarUrl: /^https?:/i.test(row.avatar_url || '') ? row.avatar_url : '',
      role: row.role || 'user',
      verifiedArtistName: row.verified_artist_name || '',
      shareListening: share,
      nowPlayingTitle: share ? (row.now_playing_title || '') : '',
      nowPlayingArtist: share ? (row.now_playing_artist || '') : '',
    };
  }
  VM.mapPeer = mapPeer;

  VM.parseVmuCard = (raw) => {
    const m = String(raw || '').match(/VMU:([A-Za-z0-9+/=_-]+)/);
    if (!m) return null;
    try {
      const o = JSON.parse(VM.b64decodeUtf8(m[1]));
      if (o && (o.publicId || o.username || o.id)) return o;
    } catch (_) {}
    return null;
  };

  VM.searchPeople = async (query) => {
    if (!VM.isLoggedIn()) throw new Error('Войдите в аккаунт');
    let q = String(query || '').trim();
    const card = VM.parseVmuCard(q);
    if (card) {
      q = card.publicId || card.username || '';
      if (!q) throw new Error('В визитке VMU нет ID или логина');
      if (card.id && card.id === VM.session.userId) throw new Error('Это ваша собственная визитка');
    } else {
      q = q.replace(/^@/, '');
    }
    if (q.length < 2) throw new Error('Введите минимум 2 символа (или вставьте VMU: визитку)');
    const pattern = encStar(q);
    const filter = 'or=(public_id.ilike.*' + pattern + '*,username.ilike.*' + pattern + '*,display_name.ilike.*' + pattern + '*)' +
      '&id=neq.' + enc(VM.session.userId) + '&select=*&limit=20';
    const rows = await api('/rest/v1/profiles?' + filter);
    return (Array.isArray(rows) ? rows : []).map(mapPeer);
  };

  VM.fetchFriends = async () => {
    if (!VM.isLoggedIn()) return [];
    const myId = VM.session.userId;
    const edges = await api('/rest/v1/friendships?or=(requester_id.eq.' + enc(myId) + ',addressee_id.eq.' + enc(myId) + ')&select=*');
    const list = Array.isArray(edges) ? edges : [];
    if (!list.length) return [];
    const peers = {};
    const ids = [];
    for (const e of list) {
      const peerId = e.requester_id === myId ? e.addressee_id : e.requester_id;
      if (peerId && !peers[peerId]) { peers[peerId] = true; ids.push(peerId); }
    }
    if (!ids.length) return [];
    const rows = await api('/rest/v1/profiles?id=in.(' + ids.map(enc).join(',') + ')&select=*');
    const byId = {};
    for (const r of (Array.isArray(rows) ? rows : [])) byId[r.id] = r;
    const result = [];
    for (const e of list) {
      const requester = e.requester_id, addressee = e.addressee_id;
      const peerId = requester === myId ? addressee : requester;
      const row = byId[peerId];
      if (!row) continue;
      const edgeStatus = e.status || 'PENDING';
      const status = edgeStatus === 'ACCEPTED' ? 'ACCEPTED' : (addressee === myId ? 'INCOMING' : 'OUTGOING');
      result.push({ peer: mapPeer(row), status, edgeId: e.id || '' });
    }
    const order = { INCOMING: 0, ACCEPTED: 1, OUTGOING: 2 };
    result.sort((a, b) => (order[a.status] - order[b.status]) || a.peer.displayName.localeCompare(b.peer.displayName));
    return result;
  };

  VM.sendFriendRequest = async (peerId) => {
    if (!VM.isLoggedIn()) throw new Error('Войдите в аккаунт');
    if (peerId === VM.session.userId) throw new Error('Нельзя добавить самого себя');
    await api('/rest/v1/friendships', {
      method: 'POST', prefer: 'resolution=merge-duplicates',
      body: { requester_id: VM.session.userId, addressee_id: peerId, status: 'PENDING' },
    });
  };

  VM.acceptFriendRequest = async (peerId) => {
    await api('/rest/v1/friendships?requester_id=eq.' + enc(peerId) + '&addressee_id=eq.' + enc(VM.session.userId), {
      method: 'PATCH', body: { status: 'ACCEPTED' },
    });
  };

  VM.removeFriend = async (peerId) => {
    const me = VM.session.userId;
    const filter = 'or=(and(requester_id.eq.' + enc(me) + ',addressee_id.eq.' + enc(peerId) + '),and(requester_id.eq.' + enc(peerId) + ',addressee_id.eq.' + enc(me) + '))';
    await api('/rest/v1/friendships?' + filter, { method: 'DELETE' });
  };

  function mapMessage(row, myId) {
    const sender = row.sender_id || '';
    return {
      id: row.id,
      senderId: sender,
      receiverId: row.receiver_id || '',
      isMine: sender === myId,
      body: row.body || '',
      type: row.msg_type || 'TEXT',
      payloadJson: row.payload_json || '',
      createdAt: row.created_at || '',
    };
  }

  VM.fetchMessages = async (peerId) => {
    if (!VM.isLoggedIn()) return [];
    const me = VM.session.userId;
    const filter = 'or=(and(sender_id.eq.' + enc(me) + ',receiver_id.eq.' + enc(peerId) + '),and(sender_id.eq.' + enc(peerId) + ',receiver_id.eq.' + enc(me) + '))' +
      '&order=created_at.asc&limit=200';
    const rows = await api('/rest/v1/messages?' + filter);
    return (Array.isArray(rows) ? rows : []).map((r) => mapMessage(r, me));
  };

  VM.sendMessage = async (peerId, body, type = 'TEXT', payloadJson = '') => {
    if (!VM.isLoggedIn()) throw new Error('Войдите в аккаунт');
    await api('/rest/v1/messages', {
      method: 'POST',
      body: {
        sender_id: VM.session.userId,
        receiver_id: peerId,
        body: String(body || ''),
        msg_type: type || 'TEXT',
        payload_json: String(payloadJson || ''),
      },
    });
  };

  // ---------- Community shared chart ----------
  function mapCommunity(row) {
    return {
      id: row.id,
      uploaderId: row.uploader_id || '',
      uploaderPublicId: row.uploader_public_id || '',
      title: row.title || '',
      artist: row.artist || '',
      genre: row.genre || '',
      description: row.description || '',
      socialLink: row.social_link || '',
      audioUrl: row.audio_url || '',
      coverUrl: /^https?:/i.test(row.cover_url || '') ? row.cover_url : '',
      plays: Number(row.plays_count || 0),
      likes: Number(row.likes_count || 0),
      artistVerified: !!row.artist_verified,
      moderationStatus: row.moderation_status || 'approved',
      reportsCount: Number(row.reports_count || 0),
      createdAt: row.created_at || '',
      durationMs: Number(row.duration_ms || 0),
    };
  }

  VM.fetchCommunity = async () => {
    if (!VM.isConfigured()) return [];
    const rows = await api('/rest/v1/community_tracks?moderation_status=eq.approved&order=created_at.desc&limit=100&select=*', { auth: false });
    return (Array.isArray(rows) ? rows : []).map(mapCommunity);
  };

  VM.publishTrack = async (data) => {
    if (!VM.isLoggedIn()) throw new Error('Войдите в аккаунт, чтобы выложить трек');
    const title = String(data.title || '').trim();
    const artist = String(data.artist || '').trim();
    const genre = String(data.genre || '').trim() || 'Независимый';
    const description = String(data.description || '').trim();
    const socialLink = String(data.socialLink || '').trim();
    if (!data.audioBlob) throw new Error('Выберите аудиофайл трека');
    if (!data.audioBlob.size) throw new Error('Аудиофайл пустой');
    if (data.audioBlob.size > 60 * 1024 * 1024) throw new Error('Аудиофайл больше 60 МБ');
    let extraSlugs = [];
    try {
      const reserved = await api('/rest/v1/reserved_artists?select=slug,display_name&limit=200', { auth: false });
      if (Array.isArray(reserved)) {
        extraSlugs = reserved.map((r) => normalizeArtist(r.slug || r.display_name || '')).filter(Boolean);
      }
    } catch (_) {}
    VM.checkArtistGuard(title, artist, extraSlugs);
    const extFrom = (name, fallback) => {
      const ext = String(name || '').split('.').pop().toLowerCase().replace(/[^a-z0-9]/g, '');
      return (ext && ext.length <= 5) ? ext : fallback;
    };
    const audioExt = extFrom(data.audioName, 'mp3');
    const audioPath = VM.session.userId + '/' + VM.uuid() + '.' + audioExt;
    const audioUrl = await VM.uploadObject('community-audio', audioPath, data.audioBlob, data.audioType || 'audio/mpeg');
    let coverUrl = '';
    if (data.coverBlob) {
      if (data.coverBlob.size > 8 * 1024 * 1024) throw new Error('Обложка больше 8 МБ');
      const coverExt = extFrom(data.coverName, 'jpg');
      const coverPath = VM.session.userId + '/' + VM.uuid() + '.' + coverExt;
      coverUrl = await VM.uploadObject('community-covers', coverPath, data.coverBlob, data.coverType || 'image/jpeg');
    }
    await api('/rest/v1/community_tracks', {
      method: 'POST', prefer: 'return=minimal',
      body: {
        title, artist, genre, description, social_link: socialLink,
        duration_ms: Math.max(0, Math.round(Number(data.durationMs || 0))),
        audio_url: audioUrl, cover_url: coverUrl || null,
      },
    });
  };

  VM.reportTrack = async (trackId, reason) => {
    if (!VM.isLoggedIn()) throw new Error('Войдите в аккаунт, чтобы отправить жалобу');
    await api('/rest/v1/track_reports', {
      method: 'POST',
      body: { track_id: trackId, reporter_id: VM.session.userId, reason: String(reason || '').trim() || 'Жалоба на трек' },
    });
  };
})();
