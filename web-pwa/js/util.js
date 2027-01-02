/* VibeMusic PWA — shared helpers, icons, themes and codecs. */
(() => {
  'use strict';
  const VM = (window.VM = window.VM || {});

  VM.APP_VERSION = '1.4.2';
  VM.SUPPORT_TELEGRAM_URL = 'https://t.me/VAYRO012';
  VM.AUTH_CALLBACK = 'vibemusic://auth/callback';

  // ---------- tiny helpers ----------
  VM.$ = (sel, root = document) => root.querySelector(sel);
  VM.$$ = (sel, root = document) => Array.from(root.querySelectorAll(sel));
  VM.esc = (v) => String(v == null ? '' : v)
    .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;').replace(/'/g, '&#39;');
  VM.clamp = (v, a, b) => Math.min(b, Math.max(a, v));
  VM.sleep = (ms) => new Promise((r) => setTimeout(r, ms));

  VM.uid6 = () => {
    const chars = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
    let s = '';
    const arr = new Uint32Array(6);
    if (window.crypto && crypto.getRandomValues) crypto.getRandomValues(arr);
    else for (let i = 0; i < 6; i++) arr[i] = Math.floor(Math.random() * 1e9);
    for (let i = 0; i < 6; i++) s += chars[arr[i] % chars.length];
    return s;
  };
  VM.uuid = () => (window.crypto && crypto.randomUUID
    ? crypto.randomUUID()
    : 'id-' + Date.now() + '-' + Math.random().toString(16).slice(2));

  VM.lsGet = (key, fallback) => {
    try {
      const raw = localStorage.getItem(key);
      return raw == null ? fallback : JSON.parse(raw);
    } catch (_) { return fallback; }
  };
  VM.lsSet = (key, value) => {
    try { localStorage.setItem(key, JSON.stringify(value)); return true; }
    catch (_) { return false; }
  };
  VM.lsDel = (key) => { try { localStorage.removeItem(key); } catch (_) {} };

  VM.b64encodeUtf8 = (str) => {
    const bytes = new TextEncoder().encode(str);
    let bin = '';
    bytes.forEach((b) => { bin += String.fromCharCode(b); });
    return btoa(bin);
  };
  VM.b64decodeUtf8 = (b64) => {
    const norm = String(b64 || '').replace(/-/g, '+').replace(/_/g, '/');
    const bin = atob(norm);
    const bytes = Uint8Array.from(bin, (c) => c.charCodeAt(0));
    return new TextDecoder().decode(bytes);
  };
  VM.argbToCss = (n) => '#' + (Number(n) >>> 0).toString(16).padStart(8, '0').slice(2);
  VM.cssToArgb = (hex) => {
    let h = String(hex || '').replace('#', '').trim();
    if (h.length === 3) h = h.split('').map((c) => c + c).join('');
    if (h.length === 6) h = 'ff' + h;
    const v = parseInt(h, 16);
    return isNaN(v) ? null : (v >>> 0);
  };
  VM.fmtTime = (sec) => {
    if (!isFinite(sec) || sec < 0) sec = 0;
    const m = Math.floor(sec / 60);
    const s = Math.floor(sec % 60);
    return m + ':' + String(s).padStart(2, '0');
  };
  VM.fmtDuration = (ms) => {
    if (!ms || ms <= 0) return '';
    const total = Math.round(ms / 1000);
    const m = Math.floor(total / 60);
    const s = total % 60;
    return m + ':' + String(s).padStart(2, '0');
  };
  VM.copyText = async (text) => {
    const value = String(text == null ? '' : text);
    try {
      if (navigator.clipboard && window.isSecureContext) {
        await navigator.clipboard.writeText(value);
        return true;
      }
    } catch (_) {}
    try {
      const ta = document.createElement('textarea');
      ta.value = value;
      ta.style.position = 'fixed';
      ta.style.opacity = '0';
      document.body.appendChild(ta);
      ta.select();
      const ok = document.execCommand('copy');
      document.body.removeChild(ta);
      return ok;
    } catch (_) { return false; }
  };

  // ---------- SVG icons ----------
  const ICONS = {
    home: '<path d="M3 10.5 12 3l9 7.5V21h-6v-6H9v6H3z"/>',
    charts: '<path d="M5 20V10M12 20V4M19 20v-7"/>',
    search: '<circle cx="11" cy="11" r="7"/><path d="m20 20-3.6-3.6"/>',
    friends: '<circle cx="9" cy="8" r="3.2"/><path d="M2.5 20a6.5 6.5 0 0 1 13 0"/><circle cx="17" cy="9" r="2.5"/><path d="M16.5 14.2A5.5 5.5 0 0 1 21.5 20"/>',
    more: '<rect x="4" y="4" width="6.5" height="6.5" rx="1.6"/><rect x="13.5" y="4" width="6.5" height="6.5" rx="1.6"/><rect x="4" y="13.5" width="6.5" height="6.5" rx="1.6"/><rect x="13.5" y="13.5" width="6.5" height="6.5" rx="1.6"/>',
    play: '<path d="M8 5v14l11-7z" fill="currentColor" stroke="none"/>',
    pause: '<rect x="6" y="5" width="4" height="14" rx="1" fill="currentColor" stroke="none"/><rect x="14" y="5" width="4" height="14" rx="1" fill="currentColor" stroke="none"/>',
    next: '<path d="M6 5l9 7-9 7z" fill="currentColor" stroke="none"/><rect x="16.5" y="5" width="2.4" height="14" rx="1" fill="currentColor" stroke="none"/>',
    prev: '<path d="M18 5l-9 7 9 7z" fill="currentColor" stroke="none"/><rect x="5" y="5" width="2.4" height="14" rx="1" fill="currentColor" stroke="none"/>',
    shuffle: '<path d="M16 3h5v5M4 20 21 3M21 16v5h-5M15 15l6 6M4 4l5 5"/>',
    repeat: '<path d="M17 1l4 4-4 4M3 11V9a4 4 0 0 1 4-4h14M7 23l-4-4 4-4M21 13v2a4 4 0 0 1-4 4H3"/>',
    heart: '<path d="M20.8 4.6a5.5 5.5 0 0 0-7.8 0L12 5.7l-1-1.1a5.5 5.5 0 0 0-7.8 7.8l1 1.1L12 21.2l7.8-7.7 1-1.1a5.5 5.5 0 0 0 0-7.8z"/>',
    share: '<circle cx="18" cy="5" r="3"/><circle cx="6" cy="12" r="3"/><circle cx="18" cy="19" r="3"/><path d="m8.6 13.5 6.8 4M15.4 6.5l-6.8 4"/>',
    volume: '<path d="M4 9v6h4l5 4V5L8 9zM16.5 8.5a5 5 0 0 1 0 7M19 6a8.5 8.5 0 0 1 0 12"/>',
    close: '<path d="M6 6l12 12M18 6 6 18"/>',
    plus: '<path d="M12 5v14M5 12h14"/>',
    send: '<path d="M22 2 11 13M22 2l-7 20-4-9-9-4z"/>',
    install: '<path d="M12 3v12m0 0 4-4m-4 4-4-4M4 17v3h16v-3"/>',
    palette: '<path d="M12 3a9 9 0 1 0 0 18h1.5a2.5 2.5 0 0 0 0-5H12a2 2 0 0 1 0-4h2.5A6.5 6.5 0 0 0 21 5.5 9 9 0 0 0 12 3z"/><circle cx="7.5" cy="11" r="1" fill="currentColor"/><circle cx="10.5" cy="7.5" r="1" fill="currentColor"/><circle cx="15" cy="8" r="1" fill="currentColor"/>',
    logout: '<path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4M16 17l5-5-5-5M21 12H9"/>',
    trash: '<path d="M3 6h18M8 6V4h8v2M6 6l1 14h10l1-14M10 11v6M14 11v6"/>',
    upload: '<path d="M12 16V4m0 0 4 4m-4-4-4 4M4 17v3h16v-3"/>',
    telegram: '<path d="M21.5 3.5 2.8 10.8l5.4 1.9 2 6.3 3-3.6 4.8 3.6z"/><path d="m8.2 12.7 9.5-6.4-7.6 8.6"/>',
    music: '<path d="M9 18V6l11-2v12"/><circle cx="6.5" cy="18" r="2.5"/><circle cx="17.5" cy="16" r="2.5"/>',
    refresh: '<path d="M21 12a9 9 0 1 1-2.6-6.4M21 3v6h-6"/>',
    user: '<circle cx="12" cy="8" r="4"/><path d="M4 21a8 8 0 0 1 16 0"/>',
    check: '<path d="m5 12 4.5 4.5L19 7"/>',
    edit: '<path d="M4 20h4L19 9l-4-4L4 16zM14 6l4 4"/>',
    link: '<path d="M10 13a5 5 0 0 0 7.5.5l3-3a5 5 0 0 0-7-7l-1.5 1.5M14 11a5 5 0 0 0-7.5-.5l-3 3a5 5 0 0 0 7 7l1.5-1.5"/>',
    copy: '<rect x="9" y="9" width="11" height="11" rx="2"/><path d="M5 15V6a2 2 0 0 1 2-2h9"/>',
    info: '<circle cx="12" cy="12" r="9"/><path d="M12 11v6M12 7.5v.5"/>',
    settings: '<circle cx="12" cy="12" r="3"/><path d="M19 12a7 7 0 0 0-.1-1.2l2-1.5-2-3.4-2.3.9A7 7 0 0 0 14.5 5L14 2.5h-4L9.5 5a7 7 0 0 0-2.1 1.8l-2.3-.9-2 3.4 2 1.5A7 7 0 0 0 5 12c0 .4 0 .8.1 1.2l-2 1.5 2 3.4 2.3-.9A7 7 0 0 0 9.5 19l.5 2.5h4l.5-2.5a7 7 0 0 0 2.1-1.8l2.3.9 2-3.4-2-1.5c.1-.4.1-.8.1-1.2z"/>',
    arrowleft: '<path d="M15 5 8 12l7 7"/>',
    sliders: '<path d="M4 6h10M18 6h2M4 12h4M12 12h8M4 18h12M20 18h0"/><circle cx="16" cy="6" r="2"/><circle cx="10" cy="12" r="2"/><circle cx="18" cy="18" r="2"/>',
    timer: '<circle cx="12" cy="13" r="8"/><path d="M12 9v4l2.5 2M9 2h6"/>',
  };
  VM.icon = (name, cls = '') => {
    const body = ICONS[name] || ICONS.music;
    return `<svg class="${cls}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${body}</svg>`;
  };

  // ---------- Full-app appearance presets ----------
  VM.THEME_FONTS = Object.freeze({
    VIBEMUSIC: 'Inter, -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif',
    SPOTIFY: '"Helvetica Neue", Arial, sans-serif',
    APPLE: '-apple-system, BlinkMacSystemFont, "SF Pro Display", sans-serif',
    YANDEX: '"YS Text", "Helvetica Neue", Arial, sans-serif',
    DEEZER: 'Roboto, "Helvetica Neue", Arial, sans-serif',
    SOUNDCLOUD: 'Inter, "Helvetica Neue", Arial, sans-serif',
  });

  VM.PRESETS = {
    VIBEMUSIC: {
      label: 'VibeMusic', sub: 'Стекло и неон', accent: 0xFF1ED760,
      bg: 0xFF101214, surface: 0xFF171B1F, card: 0xFF20272D, text: 0xFFFFFFFF,
      accentContrast: '#06130B', fontFamily: 'VIBEMUSIC', radius: 14, cardRadius: 20,
      playerLayout: 'CLASSIC', visualizer: 'BARS', visualizerColorMode: 'ACCENT', visualizerCustomColor: '#1ed760', seekbar: 'NEON',
    },
    SPOTIFY: {
      label: 'Spotify', sub: 'Плотный минимализм', accent: 0xFF1DB954,
      bg: 0xFF121212, surface: 0xFF181818, card: 0xFF242424, text: 0xFFFFFFFF,
      accentContrast: '#06130B', fontFamily: 'SPOTIFY', radius: 8, cardRadius: 12,
      playerLayout: 'MINIMAL', visualizer: 'MIRRORED_BARS', visualizerColorMode: 'ACCENT', visualizerCustomColor: '#1db954', seekbar: 'SLIDER',
    },
    APPLE: {
      label: 'Apple Music', sub: 'Чистый iOS и крупные формы', accent: 0xFFFA243C,
      bg: 0xFF000000, surface: 0xFF111114, card: 0xFF1C1C22, text: 0xFFFFFFFF,
      accentContrast: '#FFFFFF', fontFamily: 'APPLE', radius: 16, cardRadius: 24,
      playerLayout: 'FULLSCREEN', visualizer: 'RING', visualizerColorMode: 'GRADIENT', visualizerCustomColor: '#fa243c', seekbar: 'SLIDER',
    },
    YANDEX: {
      label: 'Яндекс Музыка', sub: 'Тёплый графит и янтарь', accent: 0xFFFFCC00,
      bg: 0xFF0E0D0C, surface: 0xFF191613, card: 0xFF25211C, text: 0xFFFFFFFF,
      accentContrast: '#17120A', fontFamily: 'YANDEX', radius: 18, cardRadius: 22,
      playerLayout: 'CLASSIC', visualizer: 'SMOOTH_WAVE', visualizerColorMode: 'CUSTOM', visualizerCustomColor: '#ffcc00', seekbar: 'NEON',
    },
    DEEZER: {
      label: 'Deezer', sub: 'Flow и ультрафиолет', accent: 0xFFA238FF,
      bg: 0xFF0B0712, surface: 0xFF160F22, card: 0xFF241833, text: 0xFFFFFFFF,
      accentContrast: '#FFFFFF', fontFamily: 'DEEZER', radius: 14, cardRadius: 18,
      playerLayout: 'FULLSCREEN', visualizer: 'GLOW_PULSE', visualizerColorMode: 'GRADIENT', visualizerCustomColor: '#a238ff', seekbar: 'NEON',
    },
    SOUNDCLOUD: {
      label: 'SoundCloud', sub: 'Тёмная сцена и waveform', accent: 0xFFFF5500,
      bg: 0xFF0B0B0D, surface: 0xFF151515, card: 0xFF222222, text: 0xFFFFFFFF,
      accentContrast: '#FFFFFF', fontFamily: 'SOUNDCLOUD', radius: 18, cardRadius: 24,
      playerLayout: 'CLASSIC', visualizer: 'WAVE', visualizerColorMode: 'CUSTOM', visualizerCustomColor: '#ff5500', seekbar: 'WAVEFORM',
    },
  };

  VM.themeFromPreset = (name) => {
    const p = VM.PRESETS[name] || VM.PRESETS.VIBEMUSIC;
    const preset = VM.PRESETS[name] ? name : 'VIBEMUSIC';
    return {
      preset,
      accent: p.accent, bg: p.bg, surface: p.surface, card: p.card, text: p.text,
      accentContrast: p.accentContrast, fontFamily: p.fontFamily,
      radius: p.radius, cardRadius: p.cardRadius,
      fontScale: 1, buttonScale: 1,
      playerLayout: p.playerLayout, visualizer: p.visualizer, seekbar: p.seekbar,
      visualizerColorMode: p.visualizerColorMode || 'ACCENT', visualizerCustomColor: p.visualizerCustomColor || '#1ed760',
      visualizerPalette: ['#1ed760', '#ff5500', '#1db954', '#fa243c', '#ffcc00', '#a238ff', '#ffffff', '#00d1ff', '#ff4fa3', '#7cff6b', '#8b8bff', '#ff9f43'],
      dockActions: ['LYRICS', 'SPEED', 'EQUALIZER', 'OUTPUT', 'SLEEP', 'MORE'],
      hudLayouts: {},
    };
  };

  // HUD element ids shared with Android CUSTOM_HUD editor.
  VM.HUD_ELEMENT_IDS = [
    'ARTWORK', 'TITLE_ARTIST', 'FAVORITE_BTN', 'SEEKBAR', 'PLAY_PAUSE', 'PREV_BTN', 'NEXT_BTN',
    'SHUFFLE_BTN', 'REPEAT_BTN', 'LYRICS_PILL', 'OUTPUT_BTN', 'SPEED_BTN', 'EQ_BTN', 'TIMER_BTN',
    'SHARE_BTN', 'VISUALIZER_RING',
  ];

  const hl = (x, y, scale = 1, alpha = 1, visible = true) => ({ x, y, scale, alpha, visible });
  VM.HUD_PRESETS = {
    classic: { name: 'Классика', layouts: {} },
    bottom: {
      name: 'Одной рукой снизу',
      layouts: {
        ARTWORK: hl(0.5, 0.30), TITLE_ARTIST: hl(0.5, 0.66), SEEKBAR: hl(0.5, 0.75),
        SHUFFLE_BTN: hl(0.12, 0.86, 0.8, 0.9), PREV_BTN: hl(0.24, 0.86), PLAY_PAUSE: hl(0.5, 0.86, 1.12),
        NEXT_BTN: hl(0.76, 0.86), REPEAT_BTN: hl(0.88, 0.86, 0.8, 0.9), FAVORITE_BTN: hl(0.84, 0.58, 0.9),
        OUTPUT_BTN: hl(0.16, 0.58, 0.8, 0.85, false),
      },
    },
    minimal: {
      name: 'Минимал-клип',
      layouts: {
        ARTWORK: hl(0.16, 0.14, 0.4), TITLE_ARTIST: hl(0.56, 0.13, 0.85), SEEKBAR: hl(0.5, 0.78, 1, 0.85),
        PREV_BTN: hl(0.28, 0.88, 0.85), PLAY_PAUSE: hl(0.5, 0.88, 1.05), NEXT_BTN: hl(0.72, 0.88, 0.85),
        FAVORITE_BTN: hl(0.87, 0.88, 0.9, 0.9), SHUFFLE_BTN: hl(0.5, 0.5, 0.8, 0.7, false),
        REPEAT_BTN: hl(0.5, 0.5, 0.8, 0.7, false), VISUALIZER_RING: hl(0.5, 0.5, 0.6, 0.5, false),
      },
    },
    cyber: {
      name: 'Кибер-HUD',
      layouts: {
        VISUALIZER_RING: hl(0.5, 0.30, 1.15, 0.9), ARTWORK: hl(0.5, 0.30, 0.72), TITLE_ARTIST: hl(0.5, 0.52),
        SEEKBAR: hl(0.5, 0.58, 1, 0.95), SHUFFLE_BTN: hl(0.14, 0.68, 0.85, 0.9), PREV_BTN: hl(0.32, 0.68, 0.9, 0.9),
        PLAY_PAUSE: hl(0.5, 0.68, 1.15), NEXT_BTN: hl(0.68, 0.68, 0.9, 0.9), REPEAT_BTN: hl(0.86, 0.68, 0.85, 0.9),
        FAVORITE_BTN: hl(0.82, 0.44, 0.95), OUTPUT_BTN: hl(0.18, 0.44, 0.95), LYRICS_PILL: hl(0.2, 0.82, 0.9),
        EQ_BTN: hl(0.38, 0.82, 0.9), SPEED_BTN: hl(0.56, 0.82, 0.9), TIMER_BTN: hl(0.74, 0.82, 0.9),
        SHARE_BTN: hl(0.9, 0.82, 0.9),
      },
    },
  };

  // Default positions for PWA CUSTOM_HUD preview (fractions of the player canvas).
  VM.HUD_DEFAULTS = {
    VISUALIZER_RING: hl(0.5, 0.12, 1, 0.85, false),
    ARTWORK: hl(0.5, 0.28, 1), TITLE_ARTIST: hl(0.5, 0.47, 1),
    FAVORITE_BTN: hl(0.82, 0.47, 0.9), OUTPUT_BTN: hl(0.18, 0.47, 0.9),
    SEEKBAR: hl(0.5, 0.54, 1), SHUFFLE_BTN: hl(0.14, 0.63, 0.9), PREV_BTN: hl(0.34, 0.63),
    PLAY_PAUSE: hl(0.5, 0.63, 1.15), NEXT_BTN: hl(0.66, 0.63), REPEAT_BTN: hl(0.86, 0.63, 0.9),
    LYRICS_PILL: hl(0.2, 0.73, 0.9, 1, false), EQ_BTN: hl(0.38, 0.73, 0.9, 1, false),
    SPEED_BTN: hl(0.56, 0.73, 0.9, 1, false), TIMER_BTN: hl(0.74, 0.73, 0.9, 1, false),
    SHARE_BTN: hl(0.9, 0.73, 0.9, 1, true),
  };

  VM.exportVm2 = (theme) => {
    const t = theme || {};
    const visMode = t.visualizer === 'WAVE' ? 'SOUNDCLOUD_WAVE' : (t.visualizer || 'BARS');
    const obj = {
      version: 2,
      stylePreset: t.preset || 'VIBEMUSIC',
      accent: t.accent, bg: t.bg, surface: t.surface, card: t.card, text: t.text,
      preset: t.preset || 'VIBEMUSIC',
      fontScale: t.fontScale, radius: t.radius, cardRadius: t.cardRadius,
      fontFamily: t.fontFamily, accentContrast: t.accentContrast,
      layout: t.playerLayout || 'CLASSIC', vis: visMode, seekbar: t.seekbar || 'SLIDER',
      btnScale: t.buttonScale, dockActions: (t.dockActions || []).join(','),
      visualizerColorMode: t.visualizerColorMode,
      visualizerCustomColor: t.visualizerCustomColor,
      visualizerSecondaryColor: t.visualizerSecondaryColor,
      visualizerPlacement: t.visualizerPlacement,
      visualizerHeightDp: t.visualizerHeightDp,
      visualizerGlowIntensity: t.visualizerGlowIntensity,
      visualizerBarGapDp: t.visualizerBarGapDp,
      visualizerMirrorReflection: t.visualizerMirrorReflection,
      visualizerSymmetric: t.visualizerSymmetric,
      visualizerPeakCaps: t.visualizerPeakCaps,
      visualizerAutoGain: t.visualizerAutoGain,
      visualizerBarCount: t.visualizerBarCount,
      visualizerSensitivity: t.visualizerSensitivity,
      visualizerSmoothing: t.visualizerSmoothing,
      visualizerThicknessDp: t.visualizerThicknessDp,
      visualizerCornerRadiusDp: t.visualizerCornerRadiusDp,
      visualizerOpacity: t.visualizerOpacity,
      visualizerBassBoost: t.visualizerBassBoost,
    };
    if (t.hudLayouts && Object.keys(t.hudLayouts).length > 0) obj.hudLayouts = t.hudLayouts;
    return 'VM2:' + VM.b64encodeUtf8(JSON.stringify(obj));
  };

  VM.importVm2 = (raw) => {
    const trimmed = String(raw || '').trim();
    if (!trimmed) throw new Error('Вставьте код VM2:/VM1: или JSON темы');
    let jsonStr;
    const codeMatch = trimmed.match(/VM[12]:[A-Za-z0-9+/=_-]+/);
    if (codeMatch) {
      jsonStr = VM.b64decodeUtf8(codeMatch[0].slice(codeMatch[0].indexOf(':') + 1));
    } else if (trimmed.startsWith('{')) {
      jsonStr = trimmed;
    } else {
      const m = trimmed.match(/\{[\s\S]*\}/);
      if (!m) throw new Error('Формат темы не распознан: нужен код VM2:/VM1: или JSON');
      jsonStr = m[0];
    }
    let o;
    try { o = JSON.parse(jsonStr); } catch (_) { throw new Error('Повреждённый код темы'); }
    const presetName = String(o.stylePreset || o.preset || 'VIBEMUSIC');
    const base = VM.PRESETS[presetName] || VM.PRESETS.VIBEMUSIC;
    const preset = VM.PRESETS[presetName] ? presetName : 'VIBEMUSIC';
    const num = (v, f) => (typeof v === 'number' && isFinite(v) ? v : (typeof v === 'string' && v.trim() !== '' && isFinite(Number(v)) ? Number(v) : f));
    const layoutsRaw = (o.hudLayouts && typeof o.hudLayouts === 'object' && !Array.isArray(o.hudLayouts)) ? o.hudLayouts : {};
    const hudLayouts = {};
    for (const [k, v] of Object.entries(layoutsRaw)) {
      if (!k || !v || typeof v !== 'object') continue;
      hudLayouts[String(k)] = {
        x: VM.clamp(num(v.x, num(v.xFraction, 0.5)), 0, 1),
        y: VM.clamp(num(v.y, num(v.yFraction, 0.5)), 0, 1),
        scale: VM.clamp(num(v.scale, 1), 0.4, 2.5),
        alpha: VM.clamp(num(v.alpha, 1), 0.1, 1),
        visible: v.visible !== false,
      };
    }
    const layouts = ['CLASSIC', 'FULLSCREEN', 'VINYL', 'MINIMAL', 'CUSTOM_HUD'];
    const studioModes = (VM.visualizerStudio && Array.isArray(VM.visualizerStudio.modes))
      ? VM.visualizerStudio.modes
      : ['OFF', 'BARS', 'MIRRORED_BARS', 'SOUNDCLOUD_WAVE', 'SMOOTH_WAVE', 'RING', 'GLOW_PULSE', 'DOTS'];
    const rawVis = String(o.vis || '').trim().toUpperCase();
    const mappedVis = rawVis === 'WAVE' ? 'SOUNDCLOUD_WAVE' : rawVis;
    const vis = studioModes.includes(mappedVis) ? mappedVis : base.visualizer;
    const colorModes = ['ACCENT', 'COVER', 'GRADIENT', 'WHITE', 'CUSTOM', 'RAINBOW'];
    const placements = ['BELOW_COVER', 'BEHIND_COVER', 'FULL_BACKGROUND', 'AROUND_COVER'];
    const seekbars = ['WAVEFORM', 'SLIDER', 'NEON'];
    const dock = typeof o.dockActions === 'string' && o.dockActions.trim()
      ? o.dockActions.split(',').map((s) => s.trim()).filter(Boolean)
      : ['LYRICS', 'SPEED', 'EQUALIZER', 'OUTPUT', 'SLEEP', 'MORE'];
    const imported = {
      preset,
      accent: num(o.accent, base.accent) >>> 0,
      bg: num(o.bg, base.bg) >>> 0,
      surface: num(o.surface, base.surface) >>> 0,
      card: num(o.card, base.card) >>> 0,
      text: num(o.text, base.text) >>> 0,
      accentContrast: /^#[0-9a-f]{6}$/i.test(String(o.accentContrast || '')) ? String(o.accentContrast) : base.accentContrast,
      fontFamily: VM.THEME_FONTS[o.fontFamily] ? o.fontFamily : base.fontFamily,
      radius: VM.clamp(Math.round(num(o.radius, base.radius)), 0, 28),
      cardRadius: VM.clamp(Math.round(num(o.cardRadius, base.cardRadius)), 0, 28),
      fontScale: VM.clamp(num(o.fontScale, 1), 0.8, 1.35),
      buttonScale: VM.clamp(num(o.btnScale, 1), 0.75, 1.35),
      playerLayout: layouts.includes(o.layout) ? o.layout : base.playerLayout,
      visualizer: vis,
      seekbar: seekbars.includes(o.seekbar) ? o.seekbar : base.seekbar,
      dockActions: dock,
      hudLayouts,
    };
    if (colorModes.includes(String(o.visualizerColorMode || '').toUpperCase())) {
      imported.visualizerColorMode = String(o.visualizerColorMode).toUpperCase();
    }
    if (/^#[0-9a-f]{6}$/i.test(String(o.visualizerCustomColor || ''))) {
      imported.visualizerCustomColor = String(o.visualizerCustomColor);
    }
    if (/^#[0-9a-f]{6}$/i.test(String(o.visualizerSecondaryColor || ''))) {
      imported.visualizerSecondaryColor = String(o.visualizerSecondaryColor);
    }
    if (placements.includes(String(o.visualizerPlacement || '').toUpperCase())) {
      imported.visualizerPlacement = String(o.visualizerPlacement).toUpperCase();
    }
    if (o.visualizerHeightDp != null) imported.visualizerHeightDp = Math.round(VM.clamp(num(o.visualizerHeightDp, 84), 36, 220));
    if (o.visualizerGlowIntensity != null) imported.visualizerGlowIntensity = VM.clamp(num(o.visualizerGlowIntensity, 0.65), 0, 1);
    if (o.visualizerBarGapDp != null) imported.visualizerBarGapDp = VM.clamp(num(o.visualizerBarGapDp, 2.4), 0, 8);
    if (typeof o.visualizerMirrorReflection === 'boolean') imported.visualizerMirrorReflection = o.visualizerMirrorReflection;
    if (typeof o.visualizerSymmetric === 'boolean') imported.visualizerSymmetric = o.visualizerSymmetric;
    if (typeof o.visualizerPeakCaps === 'boolean') imported.visualizerPeakCaps = o.visualizerPeakCaps;
    if (typeof o.visualizerAutoGain === 'boolean') imported.visualizerAutoGain = o.visualizerAutoGain;
    if (o.visualizerBarCount != null) imported.visualizerBarCount = Math.round(VM.clamp(num(o.visualizerBarCount, 40), 12, 64));
    if (o.visualizerSensitivity != null) imported.visualizerSensitivity = VM.clamp(num(o.visualizerSensitivity, 1.35), 0.4, 2.5);
    if (o.visualizerSmoothing != null) imported.visualizerSmoothing = VM.clamp(num(o.visualizerSmoothing, 0.55), 0, 0.92);
    if (o.visualizerThicknessDp != null) imported.visualizerThicknessDp = VM.clamp(num(o.visualizerThicknessDp, 3.2), 1.5, 8);
    if (o.visualizerCornerRadiusDp != null) imported.visualizerCornerRadiusDp = VM.clamp(num(o.visualizerCornerRadiusDp, 3), 0, 10);
    if (o.visualizerOpacity != null) imported.visualizerOpacity = VM.clamp(num(o.visualizerOpacity, 0.94), 0.18, 1);
    if (o.visualizerBassBoost != null) imported.visualizerBassBoost = VM.clamp(num(o.visualizerBassBoost, 1), 0, 2);
    return imported;
  };

  VM.applyTheme = (theme) => {
    const t = theme || VM.themeFromPreset('VIBEMUSIC');
    const r = document.documentElement.style;
    r.setProperty('--accent', VM.argbToCss(t.accent));
    r.setProperty('--bg', VM.argbToCss(t.bg));
    r.setProperty('--surface', VM.argbToCss(t.surface));
    r.setProperty('--card', VM.argbToCss(t.card));
    r.setProperty('--text', VM.argbToCss(t.text));
    r.setProperty('--radius', (Number(t.radius) || 0) + 'px');
    r.setProperty('--card-radius', (Number(t.cardRadius) || 0) + 'px');
    r.setProperty('--font-scale', String(t.fontScale || 1));
    r.setProperty('--btn-scale', String(t.buttonScale || 1));
    const preset = VM.PRESETS[t.preset] ? t.preset : 'VIBEMUSIC';
    r.setProperty('--font-family', VM.THEME_FONTS[t.fontFamily] || VM.THEME_FONTS[preset]);
    r.setProperty('--accent-contrast', /^#[0-9a-f]{6}$/i.test(String(t.accentContrast || ''))
      ? String(t.accentContrast) : VM.PRESETS[preset].accentContrast);
    document.documentElement.dataset.themePreset = preset;
    const meta = document.querySelector('meta[name="theme-color"]');
    if (meta) meta.setAttribute('content', VM.argbToCss(t.bg));
  };

  // ---------- Toasts ----------
  let toastSeq = 0;
  VM.toast = (message, isError = false, ms = 3600) => {
    const root = document.getElementById('toast-root');
    if (!root) return;
    const el = document.createElement('div');
    el.className = 'toast' + (isError ? ' error' : '');
    el.textContent = String(message || '');
    el.dataset.toastId = String(++toastSeq);
    root.appendChild(el);
    while (root.children.length > 3) root.removeChild(root.firstChild);
    setTimeout(() => { if (el.parentNode === root) root.removeChild(el); }, ms);
  };

  VM.openLink = (url) => {
    if (!url) return;
    try {
      const w = window.open(url, '_blank', 'noopener,noreferrer');
      if (!w) window.location.href = url;
    } catch (_) { window.location.href = url; }
  };
})();
