/* VibeMusic PWA — app state, routing, rendering, actions, forms and boot. */
(() => {
  'use strict';
  const VM = window.VM;
  VM.DONATE_URL = VM.DONATE_URL || 'https://boosty.to/vibemusic';
  const esc = VM.esc;
  const icon = VM.icon;
  VM.collection = VM.createCollectionStore({
    load: () => VM.lsGet('vm.collection', null),
    save: (value) => VM.lsSet('vm.collection', value),
    loadLegacyFavorites: () => VM.lsGet('vm.favorites', []),
  });
  VM.collectionSync = VM.createCollectionSync({
    api: VM.api,
    getUserId: () => VM.isLoggedIn() ? VM.session.userId : '',
    collection: VM.collection,
    load: (userId) => VM.lsGet('vm.librarySync.' + userId, null),
    save: (userId, value) => VM.lsSet('vm.librarySync.' + userId, value),
    onStatus: (value) => {
      if (VM.state) VM.state.collectionSyncStatus = value;
    },
  });
  VM.collection.subscribeMutations((mutation) => VM.collectionSync.enqueue(mutation));
  VM.migrateLegacyFavorites(VM.collection,
    (data) => VM.lsSet('vm.collection', data),
    () => VM.lsDel('vm.favorites')
  );

  // ---------- State ----------
  function normalizeTheme(saved) {
    const base = VM.themeFromPreset(saved && saved.preset ? saved.preset : 'VIBEMUSIC');
    const savedTheme = saved && typeof saved === 'object' && !Array.isArray(saved) ? saved : {};
    const t = Object.assign(base, savedTheme);
    t.hudLayouts = (savedTheme.hudLayouts && typeof savedTheme.hudLayouts === 'object' && !Array.isArray(savedTheme.hudLayouts)) ? savedTheme.hudLayouts : {};
    t.dockActions = Array.isArray(savedTheme.dockActions) ? savedTheme.dockActions.slice() : base.dockActions.slice();
    t.fontScale = VM.clamp(Number(t.fontScale) || 1, 0.8, 1.35);
    t.buttonScale = VM.clamp(Number(t.buttonScale) || 1, 0.75, 1.35);
    t.radius = VM.clamp(Number(t.radius) || 0, 0, 28);
    t.cardRadius = VM.clamp(Number(t.cardRadius) || 0, 0, 28);
    t.fontFamily = VM.THEME_FONTS[t.fontFamily] ? t.fontFamily : base.fontFamily;
    t.accentContrast = /^#[0-9a-f]{6}$/i.test(String(t.accentContrast || '')) ? t.accentContrast : base.accentContrast;
    if (!['CLASSIC', 'FULLSCREEN', 'VINYL', 'MINIMAL', 'CUSTOM_HUD'].includes(t.playerLayout)) t.playerLayout = base.playerLayout;
    if (t.visualizer === 'WAVE') t.visualizer = 'SOUNDCLOUD_WAVE'; // Legacy SoundCloud preset value.
    if (!['OFF', 'BARS', 'MIRRORED_BARS', 'SOUNDCLOUD_WAVE', 'SMOOTH_WAVE', 'RING', 'GLOW_PULSE', 'DOTS'].includes(t.visualizer)) t.visualizer = base.visualizer;
    if (!['ACCENT', 'COVER', 'GRADIENT', 'WHITE', 'CUSTOM', 'RAINBOW'].includes(t.visualizerColorMode)) t.visualizerColorMode = base.visualizerColorMode || 'ACCENT';
    if (!['BELOW_COVER', 'BEHIND_COVER', 'FULL_BACKGROUND', 'AROUND_COVER'].includes(t.visualizerPlacement)) t.visualizerPlacement = 'BELOW_COVER';
    const visualizerFinite = (value, fallback, min, max) => VM.clamp(Number.isFinite(Number(value)) ? Number(value) : fallback, min, max);
    t.visualizerHeightDp = Math.round(visualizerFinite(t.visualizerHeightDp, 84, 36, 220));
    t.visualizerGlowIntensity = visualizerFinite(t.visualizerGlowIntensity, 0.65, 0, 1);
    t.visualizerBarGapDp = visualizerFinite(t.visualizerBarGapDp, 2.4, 0, 8);
    t.visualizerBarCount = Math.round(visualizerFinite(t.visualizerBarCount, 40, 12, 64));
    t.visualizerSensitivity = visualizerFinite(t.visualizerSensitivity, 1.35, 0.4, 2.5);
    t.visualizerSmoothing = visualizerFinite(t.visualizerSmoothing, 0.55, 0, 0.92);
    t.visualizerThicknessDp = visualizerFinite(t.visualizerThicknessDp, 3.2, 1.5, 8);
    t.visualizerCornerRadiusDp = visualizerFinite(t.visualizerCornerRadiusDp, 3, 0, 10);
    t.visualizerOpacity = visualizerFinite(t.visualizerOpacity, 0.94, 0.18, 1);
    t.visualizerBassBoost = visualizerFinite(t.visualizerBassBoost, 1, 0, 2);
    t.visualizerMirrorReflection = typeof t.visualizerMirrorReflection === 'boolean' ? t.visualizerMirrorReflection : true;
    t.visualizerSymmetric = typeof t.visualizerSymmetric === 'boolean' ? t.visualizerSymmetric : false;
    t.visualizerPeakCaps = typeof t.visualizerPeakCaps === 'boolean' ? t.visualizerPeakCaps : true;
    t.visualizerAutoGain = typeof t.visualizerAutoGain === 'boolean' ? t.visualizerAutoGain : true;
    if (typeof t.visualizerCustomColor !== 'string' || !/^#[0-9a-f]{6}$/i.test(t.visualizerCustomColor)) t.visualizerCustomColor = base.visualizerCustomColor || '#1ed760';
    if (typeof t.visualizerSecondaryColor !== 'string' || !/^#[0-9a-f]{6}$/i.test(t.visualizerSecondaryColor)) t.visualizerSecondaryColor = '#38bdf8';
    if (!Array.isArray(t.visualizerPalette)) t.visualizerPalette = base.visualizerPalette || [];
    if (!['WAVEFORM', 'SLIDER', 'NEON'].includes(t.seekbar)) t.seekbar = base.seekbar;
    return t;
  }

  function loadTheme() {
    return normalizeTheme(VM.lsGet('vm.theme', null));
  }


  function freshSocial() {
    return {
      items: [], loaded: false, loading: false, error: '',
      query: '', results: [], searching: false, searched: false, searchError: '',
      activePeer: null, messages: [], chatLoading: false, chatError: '',
    };
  }

  const state = (VM.state = {
    route: 'home',
    currentViewRoute: null,
    playerReturn: 'home',
    scroll: {},
    theme: loadTheme(),
    charts: { region: 'Мир', platform: 'all', items: [], loading: false, error: '' },
    search: { query: '', provider: 'all', items: [], providers: [], loading: false, error: '', searched: false },
    community: { items: [], loading: false, loaded: false, error: '' },
    social: freshSocial(),
    modal: null,
    renamingThemePreset: '',
    installPrompt: null,
    online: navigator.onLine !== false,
    chatTimer: null,
    chatSig: '',
    chatDraft: '',
    sleepMinutes: 0,
    sleepTimeout: null,
    collectionTab: 'favorites',
    collectionSyncBusy: false,
    collectionSyncStatus: null,
    localAudioFiles: [],
    localAudioLoading: true,
    localAudioError: '',
  });

  // New personal music tools use only local collection data; playback remains in music.js.
  VM.waveEngine = VM.createWaveEngine({
    load: () => VM.lsGet('vm.wave.state', null),
    save: (value) => VM.lsSet('vm.wave.state', value),
    getLibrary: () => {
      const favorites = VM.collection.getFavorites().map((track) => Object.assign({}, track, { isFavorite: true }));
      const playlists = VM.collection.getPlaylists().flatMap((playlist) => playlist.tracks || []);
      return favorites.concat(playlists, state.localAudioFiles || []);
    },
    getHistory: () => VM.collection.getHistory(),
    search: async (query) => {
      const result = await VM.searchOnline(query, 'all');
      return result && Array.isArray(result.results) ? result.results : [];
    },
    getPlayer: () => VM.player,
    playQueue: (tracks, index) => VM.playQueue(tracks, index),
    next: () => VM.next(),
    isFavorite: (track) => VM.collection.isFavorite(track.id),
    onQueueChange: () => { if (typeof VM.onPlayerChange === 'function') VM.onPlayerChange(); },
  });
  VM.listeningStats = VM.createListeningStats({
    load: () => VM.lsGet('vm.listening.stats', null),
    save: (value) => VM.lsSet('vm.listening.stats', value),
  });
  VM.ambientMixer = VM.createAmbientMixer({
    load: () => VM.lsGet('vm.ambient.mix', null),
    save: (value) => VM.lsSet('vm.ambient.mix', value),
  });

  const ROUTES = ['home', 'charts', 'search', 'community', 'social', 'chat', 'themes', 'more', 'collection', 'player'];

  function saveTheme() { VM.lsSet('vm.theme', state.theme); }
  function applyAndSaveTheme() { VM.applyTheme(state.theme); saveTheme(); }

  // ---------- Render ----------
  function render() {
    VM.applyTheme(state.theme);
    const topbar = document.getElementById('topbar');
    if (topbar) topbar.innerHTML = VM.views.topbar();

    const view = document.getElementById('view');
    if (view) {
      if (state.currentViewRoute) state.scroll[state.currentViewRoute] = window.scrollY;
      const active = document.activeElement;
      let activeId = '', selStart = null, selEnd = null, draftValue = null;
      if (active && view.contains(active) && (active.tagName === 'INPUT' || active.tagName === 'TEXTAREA')) {
        activeId = active.id || '';
        if (activeId) {
          draftValue = active.value;
          try { selStart = active.selectionStart; selEnd = active.selectionEnd; } catch (_) {}
        }
      }
      const isPlayer = state.route === 'player';
      document.body.classList.toggle('player-open', isPlayer);
      view.innerHTML = VM.views.routeView();
      state.currentViewRoute = state.route;
      // Restore in-progress typing inside the view (e.g. while audio events re-render).
      if (activeId) {
        const el = document.getElementById(activeId);
        if (el && (el.tagName === 'INPUT' || el.tagName === 'TEXTAREA')) {
          if (draftValue != null && el.value !== draftValue) el.value = draftValue;
          try {
            el.focus({ preventScroll: true });
            if (selStart != null && el.setSelectionRange) el.setSelectionRange(selStart, selEnd);
          } catch (_) {}
        }
      }
      const y = (isPlayer || state.route === 'chat') ? 0 : (state.scroll[state.route] || 0);
      requestAnimationFrame(() => {
        if (state.route === 'player' || state.route === 'chat') return;
        try { window.scrollTo(0, y); } catch (_) {}
      });
    }

    const mini = document.getElementById('mini-player');
    if (mini) {
      const miniHtml = VM.views.miniPlayer();
      mini.classList.toggle('hidden', !miniHtml || state.route === 'player');
      mini.innerHTML = miniHtml;
    }
    const nav = document.getElementById('bottom-nav');
    if (nav) {
      nav.innerHTML = VM.views.bottomNav();
      nav.style.display = state.route === 'player' ? 'none' : '';
    }
    VM.updateProgressDom();
    if (state.route === 'chat') scrollChat();
  }

  function scrollChat() {
    const box = document.getElementById('chat-box');
    if (box) box.scrollTop = box.scrollHeight;
  }

  // ---------- Data loading ----------
  let chartReq = 0;
  async function loadCharts(region, platform) {
    region = region || state.charts.region || 'Мир';
    platform = platform || state.charts.platform || 'all';
    const req = ++chartReq;
    state.charts.region = region;
    state.charts.platform = platform;
    state.charts.loading = true;
    state.charts.error = '';
    render();
    try {
      const items = await VM.fetchChart(region, platform);
      if (req !== chartReq) return;
      state.charts.items = items;
      state.charts.loading = false;
      state.charts.error = '';
      render();
    } catch (e) {
      if (req !== chartReq) return;
      state.charts.loading = false;
      state.charts.items = [];
      state.charts.error = e.message || 'Не удалось загрузить чарт';
      render();
    }
  }

  let commReq = 0;
  async function loadCommunity() {
    const req = ++commReq;
    state.community.loading = true;
    state.community.error = '';
    render();
    try {
      const items = await VM.fetchCommunity();
      if (req !== commReq) return;
      state.community.items = items;
      state.community.loading = false;
      state.community.loaded = true;
      render();
    } catch (e) {
      if (req !== commReq) return;
      state.community.loading = false;
      state.community.loaded = true;
      state.community.error = e.message || 'Не удалось загрузить общий чарт';
      render();
    }
  }

  let socialReq = 0;
  async function loadSocial() {
    if (!VM.isLoggedIn()) {
      state.social.items = [];
      state.social.loaded = false;
      render();
      return;
    }
    const req = ++socialReq;
    state.social.loading = state.social.items.length === 0;
    state.social.error = '';
    render();
    try {
      const items = await VM.fetchFriends();
      if (req !== socialReq) return;
      state.social.items = items;
      state.social.loaded = true;
      state.social.loading = false;
      state.social.error = '';
      render();
    } catch (e) {
      if (req !== socialReq) return;
      state.social.loading = false;
      state.social.loaded = true;
      state.social.error = e.message || 'Не удалось загрузить друзей';
      render();
    }
  }

  let msgReq = 0;
  async function loadMessages(opts = {}) {
    const peer = state.social.activePeer;
    if (!peer || !VM.isLoggedIn()) return;
    const req = ++msgReq;
    if (!state.social.messages.length) {
      state.social.chatLoading = true;
      updateChatIfRoute();
    }
    try {
      const msgs = await VM.fetchMessages(peer.id);
      if (req !== msgReq) return;
      const last = msgs.length ? msgs[msgs.length - 1] : null;
      const sig = msgs.length + '|' + (last ? last.id + '|' + last.body.length + '|' + last.payloadJson.length : '');
      state.social.chatLoading = false;
      state.social.chatError = '';
      if (opts.silent && sig === state.chatSig) return;
      state.chatSig = sig;
      state.social.messages = msgs;
      updateChatIfRoute(true);
    } catch (e) {
      if (req !== msgReq) return;
      state.social.chatLoading = false;
      state.social.chatError = e.message || 'Ошибка загрузки сообщений';
      updateChatIfRoute();
    }
  }

  function updateChatIfRoute(scroll = false) {
    if (state.route !== 'chat') return;
    const box = document.getElementById('chat-box');
    if (!box) { render(); return; }
    box.innerHTML = VM.views.chatMessages();
    if (scroll) box.scrollTop = box.scrollHeight;
  }

  function startChatPolling() {
    stopChatPolling();
    state.chatTimer = setInterval(() => {
      if (state.route === 'chat' && state.social.activePeer && VM.isLoggedIn() && document.visibilityState !== 'hidden') {
        loadMessages({ silent: true });
      }
    }, 4000);
  }
  function stopChatPolling() {
    if (state.chatTimer) { clearInterval(state.chatTimer); state.chatTimer = null; }
  }

  // ---------- Search ----------
  let searchTimer = null;
  let searchSeq = 0;
  function updateSearchResultsDom() {
    const box = document.getElementById('search-results');
    if (box) box.innerHTML = VM.views.searchResults();
  }
  function updateRecentSearchDom() {
    const box = document.getElementById('recent-search-chips');
    if (box && VM.views && typeof VM.views.recentSearchChips === 'function') {
      box.innerHTML = VM.views.recentSearchChips();
    }
  }
  const RECENT_SEARCH_KEY = 'vm_recent_searches_v1';
  function loadRecentSearches() {
    try {
      const parsed = JSON.parse(localStorage.getItem(RECENT_SEARCH_KEY) || '[]');
      return Array.isArray(parsed) ? parsed.filter((s) => typeof s === 'string' && s.trim().length >= 2).slice(0, 8) : [];
    } catch (_) { return []; }
  }
  function saveRecentSearch(q) {
    const clean = String(q || '').trim().replace(/\s+/g, ' ').slice(0, 80);
    if (clean.length < 2) return;
    const prev = Array.isArray(state.recentSearches) ? state.recentSearches : [];
    state.recentSearches = [clean].concat(prev.filter((item) => item.toLowerCase() !== clean.toLowerCase())).slice(0, 8);
    try { localStorage.setItem(RECENT_SEARCH_KEY, JSON.stringify(state.recentSearches)); } catch (_) {}
    updateRecentSearchDom();
  }
  state.recentSearches = loadRecentSearches();

  async function runSearch() {
    const q = String(state.search.query || '').trim();
    if (!q) {
      searchSeq++;
      state.search.items = []; state.search.providers = []; state.search.loading = false; state.search.error = ''; state.search.searched = false;
      updateSearchResultsDom();
      return;
    }
    saveRecentSearch(q);
    const seq = ++searchSeq;
    state.search.loading = true;
    state.search.searched = true;
    state.search.error = '';
    updateSearchResultsDom();
    try {
      const response = await VM.searchOnline(q, state.search.provider || 'all');
      if (seq !== searchSeq) return;
      state.search.items = response.results || [];
      state.search.providers = response.providers || [];
      state.search.loading = false;
    } catch (e) {
      if (seq !== searchSeq) return;
      state.search.items = [];
      state.search.providers = [];
      state.search.loading = false;
      state.search.error = e.message || 'Сервис мульти-поиска временно недоступен. Повторите поиск позже.';
    }
    updateSearchResultsDom();
  }

  // ---------- Navigation ----------
  function parseHash() {
    const raw = location.hash.replace(/^#\/?/, '').split('?')[0];
    return ROUTES.includes(raw) ? raw : 'home';
  }

  function navigate(route) {
    if (!ROUTES.includes(route)) route = 'home';
    if (route === 'player' && state.route !== 'player') state.playerReturn = state.route;
    if (route === 'chat' && !state.social.activePeer) route = 'social';
    if (location.hash === '#/' + route) handleRoute();
    else location.hash = '#/' + route;
  }

  function onRouteEnter(route) {
    if (route === 'home') {
      if (!state.charts.items.length && !state.charts.loading) loadCharts(state.charts.region);
      if (!state.community.loaded && !state.community.loading) loadCommunity();
    } else if (route === 'charts') {
      if (!state.charts.items.length && !state.charts.loading) loadCharts(state.charts.region);
    } else if (route === 'community') {
      loadCommunity();
    } else if (route === 'social') {
      if (VM.isLoggedIn()) loadSocial();
    } else if (route === 'chat') {
      if (state.social.activePeer) {
        if (!state.social.messages.length) state.social.chatLoading = true;
        loadMessages();
        startChatPolling();
      }
    }
  }

  function handleRoute() {
    let route = parseHash();
    if (route === 'chat' && !state.social.activePeer) {
      route = 'social';
      try { history.replaceState(null, '', '#/social'); } catch (_) {}
    }
    const prev = state.route;
    if (prev === 'chat' && route !== 'chat') stopChatPolling();
    state.route = route;
    render();
    onRouteEnter(route);
  }

  // ---------- Helpers ----------
  function statusMessage(msg, err) { VM.toast(msg, !!err); }

  function applyPreset(name) {
    if (!VM.PRESETS[name]) return;
    state.theme = normalizeTheme(VM.themeFromPreset(name));
    applyAndSaveTheme();
    render();
    VM.toast('Оформление: ' + VM.PRESETS[name].label);
  }

  function applyHudPreset(key) {
    const preset = VM.HUD_PRESETS[key];
    if (!preset) return;
    const clone = {};
    for (const [k, v] of Object.entries(preset.layouts)) clone[k] = Object.assign({}, v);
    state.theme.hudLayouts = clone;
    state.theme.playerLayout = key === 'classic' ? 'CLASSIC' : 'CUSTOM_HUD';
    applyAndSaveTheme();
    render();
    VM.toast('Схема плеера: ' + preset.name);
  }

  function syncThemeOutputs() {
    const out = document.getElementById('vm2-out');
    if (out) out.value = VM.exportVm2(state.theme);
  }

  function rangeOutText(key, v) {
    if (key === 'fontScale' || key === 'buttonScale') return Math.round(v * 100) + '%';
    if (key === 'visualizerHeightDp') return Math.round(v) + ' dp';
    if (key === 'visualizerGlowIntensity') return Math.round(v * 100) + '%';
    if (key === 'visualizerBarGapDp') return Number(v).toFixed(1) + ' dp';
    return v + 'px';
  }

  function applyThemeFromString(code, silent) {
    const t = VM.importVm2(code);
    state.theme = t;
    applyAndSaveTheme();
    if (!silent) VM.toast('Оформление применено');
  }

  function resetSocial() {
    stopChatPolling();
    state.social = freshSocial();
    state.chatSig = '';
    state.chatDraft = '';
  }

  function afterLogin() {
    state.social = freshSocial();
    render();
    if (state.route === 'social') loadSocial();
  }

  function findPeer(id) {
    const s = state.social;
    if (s.activePeer && s.activePeer.id === id) return s.activePeer;
    const fromItems = (s.items || []).find((x) => x.peer.id === id);
    if (fromItems) return fromItems.peer;
    const fromResults = (s.results || []).find((x) => x.id === id);
    return fromResults || null;
  }

  function findCommunity(id) {
    return (state.community.items || []).find((x) => x.id === id) || null;
  }

  function findMessage(id) {
    return (state.social.messages || []).find((m) => m.id === id) || null;
  }

  function playFromList(list, index) {
    if (!list || !list.length) { VM.toast('Список треков пуст', true); return; }
    const idx = VM.clamp(index, 0, list.length - 1);
    const track = list[idx];
    if (VM.player.current && VM.player.current.id === track.id && VM.player.current === track) { VM.togglePlay(); return; }
    if (VM.player.current && VM.player.current.id === track.id) { VM.togglePlay(); return; }
    VM.playQueue(list, idx);
  }

  function buildSharePayload(track) { return VM.modals.sharePayload(track); }

  function openShareCommunity(trackId) {
    const item = findCommunity(trackId);
    if (!item) { VM.toast('Трек не найден', true); return; }
    VM.modals.openShareTrack(VM.normalizeCommunityTrack(item));
  }

  function activeProfileForVmu() {
    if (VM.isLoggedIn() && VM.profile) {
      const p = VM.profile;
      const obj = {
        v: 2, id: VM.session.userId, publicId: p.publicId || '', username: p.username || 'user',
        displayName: p.displayName || p.username || 'VibeMusic User', bio: p.bio || '',
      };
      if (p.avatarUrl) obj.avatarUrl = p.avatarUrl;
      return obj;
    }
    return { v: 2, id: 'local_guest', username: 'vibemusic_guest', displayName: 'Гость VibeMusic', bio: '' };
  }

  async function copyVmu() {
    const code = 'VMU:' + VM.b64encodeUtf8(JSON.stringify(activeProfileForVmu()));
    const ok = await VM.copyText(code);
    VM.toast(ok ? 'Визитка VMU скопирована — отправьте её другу' : 'Не удалось скопировать', !ok);
  }

  function toggleFavorite() {
    const cur = VM.player.current;
    if (!cur) return;
    const added = VM.collection.toggleFavorite(cur);
    VM.toast(added ? 'Добавлено в избранное' : 'Удалено из избранного');
    render();
  }

  const activeOfflineSaves = new Set();
  async function saveTrackToOffline(track, alsoDownloadFile = false) {
    if (!track) { VM.toast('Трек не выбран', true); return; }
    const key = track.id || (track.title + '|' + track.artist);
    if (activeOfflineSaves.has(key)) {
      VM.toast('Трек уже сохраняется…');
      return;
    }
    activeOfflineSaves.add(key);
    VM.toast(alsoDownloadFile ? 'Подготавливаем файл…' : 'Сохраняем полный трек офлайн…');
    try {
      const res = await VM.downloadTrackBlob(track);
      await VM.localMedia.saveBlobTrack(track, res.blob, res.ext);
      state.localAudioFiles = await VM.localMedia.loadAll();
      if (alsoDownloadFile && typeof VM.triggerBrowserDownload === 'function') {
        VM.triggerBrowserDownload(res.blob, res.filename);
        VM.toast('Скачано и сохранено офлайн: ' + (track.title || 'трек'));
      } else {
        VM.toast('Сохранено офлайн: ' + (track.title || 'трек'));
      }
      render();
    } catch (err) {
      VM.toast('Не удалось сохранить: ' + (err && err.message ? err.message : 'ошибка загрузки'), true);
    } finally {
      activeOfflineSaves.delete(key);
    }
  }

  function clearSleepTimerHandles() {
    if (state.sleepTimeout) { clearTimeout(state.sleepTimeout); state.sleepTimeout = null; }
    if (state.sleepFadeInterval) { clearInterval(state.sleepFadeInterval); state.sleepFadeInterval = null; }
    if (typeof VM.setSleepFadeFactor === 'function') VM.setSleepFadeFactor(1);
  }

  function cycleSleepTimer() {
    // Tap cycle: off → 15 → 30 → 60 → stop at end of current track → off.
    const seq = [0, 15, 30, 60, -1];
    const idx = seq.indexOf(state.sleepMinutes);
    const next = seq[(idx + 1) % seq.length];
    clearSleepTimerHandles();
    state.sleepMinutes = next;
    if (next === -1) {
      VM.toast('Воспроизведение остановится в конце текущего трека');
    } else if (next > 0) {
      const fadeMs = 8000;
      const totalMs = next * 60000;
      state.sleepTimeout = setTimeout(() => {
        state.sleepTimeout = null;
        if (state.sleepMinutes !== next) {
          clearSleepTimerHandles();
          return;
        }
        const a = VM.getAudio();
        const steps = 16;
        let step = 0;
        state.sleepFadeInterval = setInterval(() => {
          step += 1;
          if (state.sleepMinutes !== next) {
            clearSleepTimerHandles();
            return;
          }
          const factor = VM.clamp((steps - step) / steps, 0, 1);
          if (typeof VM.setSleepFadeFactor === 'function') VM.setSleepFadeFactor(factor);
          if (step >= steps) {
            clearSleepTimerHandles();
            try { a.pause(); } catch (_) {}
            state.sleepMinutes = 0;
            VM.toast('Таймер сна: воспроизведение плавно остановлено');
            render();
          }
        }, fadeMs / steps);
      }, Math.max(0, totalMs - fadeMs));
      VM.toast('Таймер сна: ' + next + ' мин (плавное затухание)');
    } else {
      VM.toast('Таймер сна выключен');
    }
    render();
  }

  async function handleInstall() {
    const prompt = state.installPrompt;
    if (prompt) {
      try {
        prompt.prompt();
        await prompt.userChoice;
      } catch (_) {}
      state.installPrompt = null;
      render();
    } else {
      VM.modals.open({ type: 'install-help' });
    }
  }

  async function afterSendChat() {
    await loadMessages();
    const box = document.getElementById('chat-box');
    if (box) box.scrollTop = box.scrollHeight;
  }

  // ---------- Actions ----------
  async function handleAction(action, el) {
    switch (action) {
      case 'nav': navigate(el.dataset.route || 'home'); break;
      case 'viz-color': state.theme.visualizerCustomColor = el.dataset.vizColor || '#1ed760'; state.theme.visualizerColorMode = 'CUSTOM'; applyAndSaveTheme(); render(); break;
      case 'top-account': if (VM.isLoggedIn()) navigate('more'); else VM.modals.openAuth('login'); break;
      case 'open-auth': VM.modals.openAuth(el.dataset.mode === 'register' ? 'register' : 'login'); break;
      case 'modal-close': VM.modals.close(); break;
      case 'open-player':
        if (!VM.player.current) { VM.toast('Сейчас ничего не играет'); break; }
        if (state.route !== 'player') state.playerReturn = state.route;
        navigate('player');
        break;
      case 'close-player': navigate(state.playerReturn && state.playerReturn !== 'player' ? state.playerReturn : 'home'); break;
      case 'open-telegram': VM.openLink(VM.SUPPORT_TELEGRAM_URL); break;
      case 'open-donate': VM.openLink(VM.DONATE_URL); break;
      case 'open-link': {
        const url = String(el.dataset.url || '');
        if (/^https?:\/\//i.test(url)) VM.openLink(url); else VM.toast('Некорректная ссылка', true);
        break;
      }
      case 'install': await handleInstall(); break;
      case 'open-install-help': VM.modals.open({ type: 'install-help' }); break;
      case 'install-from-modal': VM.modals.close(); await handleInstall(); break;
      case 'open-about': VM.modals.open({ type: 'about' }); break;
      case 'wave-start': {
        const result = await VM.waveEngine.start();
        VM.toast(result.ok ? 'Волна запущена' : 'Не удалось найти подходящие треки. Измените настройки и попробуйте снова.', !result.ok);
        if (result.ok) render();
        break;
      }
      case 'wave-mood-quick': {
        const mood = String(el.dataset.mood || 'any');
        if (VM.waveEngine) {
          VM.waveEngine.setFilters({ mood });
          const result = await VM.waveEngine.start();
          VM.toast(result.ok ? 'Волна запущена' : 'Не удалось найти подходящие треки. Попробуйте другое настроение.', !result.ok);
        }
        render();
        break;
      }
      case 'wave-play-mix': {
        const mix = VM.waveEngine.getDailyMixes().find((item) => item.id === el.dataset.mixId);
        if (mix && mix.tracks.length) VM.playQueue(mix.tracks, 0);
        else VM.toast('В этой подборке пока нет треков', true);
        break;
      }
      case 'wave-dislike-current':
        if (VM.waveEngine.dislikeCurrent()) { VM.toast('Этот трек больше не появится в вашей волне'); render(); }
        break;
      case 'open-artist': {
        const artistName = String(el.dataset.artist || '').trim();
        if (!artistName) break;
        const parts = VM.splitArtists ? VM.splitArtists(artistName) : [artistName];
        const target = parts.length === 1 ? parts[0] : artistName;
        if (typeof VM.openArtistModal === 'function') {
          await VM.openArtistModal(target);
        } else {
          VM.state.search = VM.state.search || {};
          VM.state.search.query = target;
          VM.state.route = 'search';
          render();
        }
        break;
      }
      case 'open-wrapped': VM.modals.open({ type: 'wrapped', days: 30 }); break;
      case 'wrapped-period': VM.modals.open({ type: 'wrapped', days: Number(el.dataset.days) || 30 }); break;
      case 'open-ambient': VM.modals.open({ type: 'ambient' }); break;
      case 'ambient-toggle': {
        const soundState = VM.ambientMixer.getState();
        const ok = soundState.active ? (await VM.ambientMixer.stop(), true) : await VM.ambientMixer.start();
        if (!ok) VM.toast('Браузер не поддерживает фоновые звуки', true);
        VM.modals.open({ type: 'ambient' });
        break;
      }
      case 'ambient-stop':
        ['rain', 'vinyl', 'fire', 'wind'].forEach((name) => VM.ambientMixer.setLevel(name, 0));
        await VM.ambientMixer.stop();
        VM.modals.open({ type: 'ambient' });
        break;
      case 'check-app-update': {
        if (typeof VM.checkForAppUpdate !== 'function') {
          VM.toast('Проверка обновлений недоступна', true);
          break;
        }
        el.disabled = true;
        const result = await VM.checkForAppUpdate();
        el.disabled = false;
        if (result.status === 'available') {
          VM.toast('Доступна версия ' + result.latestVersion);
        } else if (result.status === 'up-to-date') {
          VM.toast('Установлена последняя версия ' + result.version);
        } else {
          VM.toast('Не удалось проверить обновления', true);
        }
        break;
      }
      case 'copy-modal-text': {
        const ok = await VM.copyText(el.dataset.text || '');
        VM.toast(ok ? 'Скопировано в буфер' : 'Не удалось скопировать', !ok);
        break;
      }
      case 'copy-text': {
        const text = el.dataset.text || '';
        if (!text) break;
        const ok = await VM.copyText(text);
        VM.toast(ok ? 'Скопировано: ' + text : 'Не удалось скопировать', !ok);
        break;
      }
      case 'copy-vmu': await copyVmu(); break;

      // Charts & search
      case 'search-provider': {
        const rawProvider = el.dataset.provider || 'all';
        const provider = typeof VM.normalizeSearchProvider === 'function'
          ? VM.normalizeSearchProvider(rawProvider) : rawProvider;
        if (provider !== state.search.provider) {
          state.search.provider = provider;
          render();
          if (state.search.searched && state.search.query.trim()) await runSearch();
        }
        break;
      }
      case 'chart-region': loadCharts(el.dataset.region || 'Мир', state.charts.platform); break;
      case 'chart-platform': loadCharts(state.charts.region, el.dataset.platform || 'all'); break;
      case 'refresh-charts': loadCharts(state.charts.region, state.charts.platform); break;
      case 'play-chart': {
        const list = state.route === 'home' ? state.charts.items.slice(0, 5) : state.charts.items;
        playFromList(list, parseInt(el.dataset.index || '0', 10));
        break;
      }
      case 'queue-chart': {
        const item = state.charts.items[parseInt(el.dataset.index || '0', 10)];
        if (item && VM.addToQueue(item)) VM.toast('Добавлено в очередь: ' + item.title);
        break;
      }
      case 'queue-search': {
        const item = state.search.items[parseInt(el.dataset.index || '0', 10)];
        if (item && VM.addToQueue(item)) VM.toast('Добавлено в очередь: ' + item.title);
        break;
      }
      case 'play-chart-all': {
        const preferred = state.charts.items.filter((item) => item.streamUrl);
        const playable = preferred.length ? preferred : state.charts.items;
        if (!playable.length) {
          VM.toast('Список чарта пуст', true);
          break;
        }
        VM.playQueue(playable, 0);
        break;
      }
      case 'play-search': {
        const index = parseInt(el.dataset.index || '0', 10);
        playFromList(state.search.items, index);
        break;
      }
      case 'play-search-all': {
        const preferred = state.search.items.filter((item) => item.streamUrl || item.provider === 'soundcloud');
        const playable = preferred.length ? preferred : state.search.items;
        if (!playable.length) {
          VM.toast('Нет доступных для воспроизведения результатов', true);
          break;
        }
        VM.playQueue(playable, 0);
        break;
      }
      case 'open-search-source': {
        const item = state.search.items[parseInt(el.dataset.index || '0', 10)];
        if (item && item.webpageUrl) VM.openLink(item.webpageUrl);
        else VM.toast('Ссылка источника недоступна', true);
        break;
      }
      case 'download-search': {
        const item = state.search.items[parseInt(el.dataset.index || '0', 10)];
        if (!item || item.canDownload !== true || !item.downloadUrl) {
          VM.toast('Источник не разрешил скачивание этого трека', true);
          break;
        }
        VM.openLink(item.downloadUrl);
        break;
      }
      case 'save-offline-search': {
        const item = state.search.items[parseInt(el.dataset.index || '0', 10)];
        await saveTrackToOffline(item, false);
        break;
      }
      case 'save-offline-chart': {
        const item = state.charts.items[parseInt(el.dataset.index || '0', 10)];
        await saveTrackToOffline(item, false);
        break;
      }
      case 'save-offline-community': {
        const found = findCommunity(el.dataset.id);
        if (found) await saveTrackToOffline(VM.normalizeCommunityTrack(found), false);
        break;
      }
      case 'player-save-offline':
        await saveTrackToOffline(VM.player.current, false);
        break;
      case 'player-download-file':
        await saveTrackToOffline(VM.player.current, true);
        break;
      case 'export-local-file': {
        const fileId = el.dataset.localFileId || '';
        const item = fileId && VM.localMedia && VM.localMedia.getBlobById
          ? await VM.localMedia.getBlobById(fileId) : null;
        if (!item) { VM.toast('Файл не найден', true); break; }
        VM.triggerBrowserDownload(item.blob, item.name);
        VM.toast('Файл скачан: ' + item.name);
        break;
      }
      case 'open-chart-source': {
        const item = state.charts.items[parseInt(el.dataset.index || '0', 10)];
        if (item && item.webpageUrl) VM.openLink(item.webpageUrl);
        else VM.toast('Для этого элемента нет внешней ссылки', true);
        break;
      }
      case 'share-chart': {
        const t = state.charts.items[parseInt(el.dataset.index || '0', 10)];
        if (t) await VM.modals.openShareTrack(t);
        break;
      }
      case 'share-search': {
        const t = state.search.items[parseInt(el.dataset.index || '0', 10)];
        if (t) await VM.modals.openShareTrack(t);
        break;
      }

      // Community
      case 'open-publish':
        if (!VM.isLoggedIn()) { VM.modals.openAuth('login'); VM.toast('Войдите в аккаунт, чтобы выложить трек', true); }
        else VM.modals.open({ type: 'publish' });
        break;
      case 'refresh-community': loadCommunity(); break;
      case 'play-community': {
        const id = el.dataset.id;
        const items = state.community.items || [];
        let idx = items.findIndex((x) => x.id === id);
        if (idx < 0) {
          const one = findCommunity(id);
          if (one) VM.playQueue([VM.normalizeCommunityTrack(one)], 0);
          break;
        }
        const queue = items.map(VM.normalizeCommunityTrack);
        playFromList(queue, idx);
        break;
      }
      case 'share-community': await VM.modals.openShareTrack(VM.normalizeCommunityTrack(findCommunity(el.dataset.id) || { id: '', title: 'Трек', artist: '' })); break;
      case 'report-community':
        if (!VM.isLoggedIn()) { VM.modals.openAuth('login'); VM.toast('Войдите, чтобы отправить жалобу', true); break; }
        VM.modals.open({ type: 'report', trackId: el.dataset.id });
        break;

      // Social
      case 'refresh-social': loadSocial(); break;
      case 'add-friend': {
        const id = el.dataset.id;
        await VM.sendFriendRequest(id);
        state.social.results = state.social.results.map((p) => p);
        VM.toast('Заявка в друзья отправлена');
        await loadSocial();
        const pr = document.getElementById('people-results');
        if (pr) pr.innerHTML = VM.views.peopleResults();
        break;
      }
      case 'accept-friend': {
        await VM.acceptFriendRequest(el.dataset.id);
        VM.toast('Теперь вы друзья!');
        await loadSocial();
        const pr = document.getElementById('people-results');
        if (pr) pr.innerHTML = VM.views.peopleResults();
        break;
      }
      case 'remove-friend': {
        await VM.removeFriend(el.dataset.id);
        VM.toast('Удалено из друзей');
        await loadSocial();
        const pr = document.getElementById('people-results');
        if (pr) pr.innerHTML = VM.views.peopleResults();
        break;
      }
      case 'open-chat': {
        const peer = findPeer(el.dataset.id);
        if (!peer) { VM.toast('Пользователь не найден', true); break; }
        state.social.activePeer = peer;
        state.social.messages = [];
        state.social.chatLoading = true;
        state.social.chatError = '';
        state.chatSig = '';
        state.chatDraft = '';
        navigate('chat');
        break;
      }
      case 'leave-chat': navigate('social'); break;
      case 'chat-share-track': {
        const peer = state.social.activePeer;
        if (!peer) break;
        const payload = VM.shareTrackPayload();
        if (!payload) { VM.toast('Сейчас ничего не играет — включите трек, чтобы поделиться', true); break; }
        await VM.sendMessage(peer.id, payload.artist + ' — ' + payload.title, 'TRACK', JSON.stringify(payload));
        VM.toast('Трек отправлен в чат');
        await afterSendChat();
        break;
      }
      case 'chat-share-theme': {
        const peer = state.social.activePeer;
        if (!peer) break;
        await VM.sendMessage(peer.id, 'Оформление VibeMusic', 'THEME', VM.exportVm2(state.theme));
        VM.toast('Оформление отправлено в чат');
        await afterSendChat();
        break;
      }
      case 'chat-apply-theme': {
        const msg = findMessage(el.dataset.id);
        if (!msg) break;
        try {
          applyThemeFromString(msg.payloadJson || msg.body);
          render();
        } catch (e) { VM.toast(e.message || 'Не удалось применить тему', true); }
        break;
      }
      case 'chat-play-track': {
        const msg = findMessage(el.dataset.id);
        if (!msg) break;
        const track = VM.buildSharedTrack(msg);
        VM.playQueue([track], 0);
        break;
      }
      case 'chat-copy': {
        const msg = findMessage(el.dataset.id);
        if (!msg) break;
        const ok = await VM.copyText(msg.payloadJson || msg.body);
        VM.toast(ok ? 'Скопировано' : 'Не удалось скопировать', !ok);
        break;
      }

      // Themes
      case 'preset-apply': applyPreset(el.dataset.preset); break;
      case 'home-open-collection':
        state.collectionTab = ['favorites', 'playlists', 'history', 'local'].includes(el.dataset.tab) ? el.dataset.tab : 'favorites';
        navigate('collection');
        break;
      case 'home-wave-search':
        navigate('search');
        break;
      case 'home-mood':
        state.search.query = String(el.dataset.query || '');
        state.search.searched = false;
        navigate('search');
        break;
      case 'home-layout-move':
        if (VM.homeLayout) {
          VM.homeLayout.move(state.theme.preset, el.dataset.section, el.dataset.direction === 'up' ? -1 : 1);
          render();
        }
        break;
      case 'home-layout-toggle':
        if (VM.homeLayout) {
          VM.homeLayout.setVisible(state.theme.preset, el.dataset.section, el.dataset.visible !== 'true');
          render();
        }
        break;
      case 'home-layout-reset':
        if (VM.homeLayout) VM.homeLayout.reset(state.theme.preset);
        render();
        VM.toast('Главный экран восстановлен');
        break;
      case 'theme-preset-apply': {
        const saved = VM.themeStudio.get(el.dataset.id);
        if (!saved) { VM.toast('Это оформление уже недоступно', true); break; }
        state.theme = normalizeTheme(saved.theme);
        if (VM.homeLayout && saved.theme && saved.theme.homeLayout) {
          VM.homeLayout.update(state.theme.preset, saved.theme.homeLayout);
        }
        applyAndSaveTheme();
        render();
        VM.toast('Оформление применено: ' + saved.name);
        break;
      }
      case 'theme-preset-rename':
        state.renamingThemePreset = el.dataset.id || '';
        render();
        break;
      case 'theme-preset-rename-cancel':
        state.renamingThemePreset = '';
        render();
        break;
      case 'theme-preset-duplicate': {
        const result = VM.themeStudio.duplicate(el.dataset.id);
        if (!result.ok) {
          const message = result.reason === 'limit' ? 'Достигнут лимит сохранённых оформлений' : 'Не удалось создать копию';
          VM.toast(message, true);
        } else VM.toast('Создана копия: ' + result.preset.name);
        render();
        break;
      }
      case 'theme-preset-delete': {
        const saved = VM.themeStudio.get(el.dataset.id);
        if (!saved) { VM.toast('Оформление уже удалено', true); break; }
        if (!window.confirm('Удалить оформление «' + saved.name + '»?')) break;
        if (VM.themeStudio.remove(saved.id)) {
          if (state.renamingThemePreset === saved.id) state.renamingThemePreset = '';
          render();
          VM.toast('Оформление удалено');
        } else VM.toast('Не удалось удалить оформление', true);
        break;
      }
      case 'theme-reset':
        state.theme = VM.themeFromPreset('VIBEMUSIC');
        if (VM.homeLayout) VM.homeLayout.applyPreset('VIBEMUSIC');
        applyAndSaveTheme();
        render();
        VM.toast('Оформление сброшено к VibeMusic');
        break;
      case 'theme-export-copy': {
        const ok = await VM.copyText(VM.exportVm2(state.theme));
        VM.toast(ok ? 'Код оформления скопирован в буфер' : 'Не удалось скопировать', !ok);
        break;
      }
      case 'theme-share-modal': await VM.modals.openShareTheme(); break;

      // Account
      case 'logout':
        await VM.logout();
        resetSocial();
        VM.toast('Вы вышли из аккаунта');
        if (state.route === 'chat' || state.route === 'social') navigate('home');
        else render();
        break;
      case 'open-edit-profile':
        if (!VM.isLoggedIn()) { VM.modals.openAuth('login'); break; }
        VM.modals.open({ type: 'profile-edit' });
        break;
      case 'delete-account':
        if (!VM.isLoggedIn()) break;
        VM.modals.open({ type: 'delete-account' });
        break;

      // Auth modal
      case 'google-sign-in':
        VM.startGoogleOAuth().catch((e) => {
          VM.toast(e.message || 'Не удалось открыть вход через Google', true);
        });
        break;
      case 'auth-tab': {
        const m = state.modal;
        if (!m || m.type !== 'auth') break;
        m.step = el.dataset.tab === 'register' ? 'register' : 'login';
        VM.modals.render();
        break;
      }
      case 'resend-otp': await VM.modals.resendOtp(el); break;
      case 'auth-change-email': {
        const m = state.modal;
        if (!m || m.type !== 'auth') break;
        state.modal = { type: 'auth', step: m.mode === 'login' ? 'login' : 'register', mode: 'login', email: '', meta: null };
        VM.modals.render();
        break;
      }
      case 'send-track-to': {
        const m = state.modal;
        if (!m || m.type !== 'share-track' || !m.track) break;
        const peerId = el.dataset.peerId;
        const payload = buildSharePayload(m.track);
        await VM.sendMessage(peerId, payload.artist + ' — ' + payload.title, 'TRACK', JSON.stringify(payload));
        VM.modals.close();
        VM.toast('Трек отправлен в чат');
        if (state.route === 'chat' && state.social.activePeer && state.social.activePeer.id === peerId) await loadMessages();
        break;
      }
      case 'send-theme-to': {
        const m = state.modal;
        if (!m || m.type !== 'share-theme') break;
        const peerId = el.dataset.peerId;
        await VM.sendMessage(peerId, 'Оформление VibeMusic', 'THEME', m.code || VM.exportVm2(state.theme));
        VM.modals.close();
        VM.toast('Оформление отправлено в чат');
        if (state.route === 'chat' && state.social.activePeer && state.social.activePeer.id === peerId) await loadMessages();
        break;
      }

      // Player controls
      case 'player-toggle': await VM.togglePlay(); break;
      case 'player-next': VM.next(); break;
      case 'player-prev': VM.prev(); break;
      case 'player-shuffle':
        VM.toggleShuffle();
        VM.toast(VM.player.shuffle ? 'Перемешивание включено' : 'Перемешивание выключено');
        break;
      case 'player-repeat': {
        VM.cycleRepeat();
        const labels = { all: 'Повтор всех треков', one: 'Повтор одного трека', off: 'Повтор выключен' };
        VM.toast(labels[VM.player.repeat] || '');
        break;
      }
      case 'player-share':
        if (!VM.player.current) { VM.toast('Сейчас ничего не играет', true); break; }
        await VM.modals.openShareTrack(VM.player.current);
        break;
      case 'player-lyrics': await VM.toggleLyrics(); break;
      case 'player-queue': VM.toggleQueue(); break;
      case 'player-queue-play': VM.playQueueIndex(Number(t.dataset.index)); break;
      case 'player-queue-move': VM.moveQueueIndex(Number(t.dataset.index), Number(t.dataset.dir)); break;
      case 'player-queue-remove': VM.removeQueueIndex(Number(t.dataset.index)); break;
      case 'player-queue-clear':
        VM.clearQueue();
        VM.toast('Очередь очищена (текущий трек сохранён)');
        break;
      case 'player-queue-save': {
        const list = (VM.player.queue || []).filter(Boolean);
        if (!list.length) { VM.toast('Очередь пуста', true); break; }
        const name = (window.prompt('Название нового плейлиста:', 'Из очереди') || '').trim();
        if (!name) break;
        const pl = VM.collection.createPlaylist(name);
        if (!pl) { VM.toast('Не удалось создать плейлист', true); break; }
        let added = 0;
        list.forEach((tr) => { if (VM.collection.addTrackToPlaylist(pl.id, tr)) added++; });
        VM.toast('Создан плейлист «' + pl.name + '» (' + added + ' тр.)');
        break;
      }
      case 'player-eq': VM.toggleEqualizer(); break;
      case 'player-eq-preset': {
        const title = VM.applyEqPreset(t.dataset.preset || '');
        if (title) VM.toast('Пресет: ' + title);
        break;
      }
      case 'player-eq-reset': VM.resetEq(); VM.toast('Эквалайзер сброшен'); break;
      case 'player-audio-fx': {
        const mode = VM.applyAudioFxMode(t.dataset.fx || 'normal');
        VM.toast('Режим звука: ' + mode.label);
        break;
      }
      case 'player-track-radio': {
        const cur = VM.player.current;
        if (!cur || !VM.waveEngine) { VM.toast('Сначала включите трек', true); break; }
        VM.waveEngine.setSeedTracks([cur]);
        VM.toast('Запускаем радио по треку «' + (cur.title || '') + '»…');
        const res = await VM.waveEngine.start();
        if (res && !res.ok && res.message) VM.toast(res.message, true);
        render();
        break;
      }
      case 'search-history-pick': {
        const q = String(el.dataset.query || '').trim();
        if (!q) break;
        state.search.query = q;
        const inp = document.getElementById('search-input');
        if (inp) inp.value = q;
        await runSearch();
        break;
      }
      case 'search-history-clear': {
        state.recentSearches = [];
        try { localStorage.removeItem(RECENT_SEARCH_KEY); } catch (_) {}
        updateRecentSearchDom();
        render();
        break;
      }
      case 'player-quote-card': {
        const ok = VM.exportLyricsQuoteCard(VM.player.current, VM.player.lyricsText, el.dataset.theme || 'vibe_dark');
        VM.toast(ok ? 'Открытка с цитатой сохранена (PNG)' : 'Сначала загрузите текст песни', !ok);
        break;
      }
      case 'player-lyrics-translate':
        await VM.toggleLyricsTranslation();
        break;
      case 'player-speed': VM.cycleSpeed(); break;
      case 'player-crossfade': VM.cycleCrossfade(); break;
      case 'player-timer': cycleSleepTimer(); break;
      case 'player-favorite': toggleFavorite(); break;
      case 'collection-sync': {
        if (!VM.isLoggedIn()) { VM.modals.openAuth('login'); break; }
        if (!VM.isConfigured()) { VM.toast('Синхронизация пока не настроена', true); break; }
        if (state.collectionSyncBusy) break;
        state.collectionSyncBusy = true;
        render();
        try {
          const result = await VM.collectionSync.syncOnce();
          const skipped = result.skippedLocalOnly ? '; локальных треков без стабильного ID: ' + result.skippedLocalOnly : '';
          VM.toast('Синхронизация завершена: отправлено ' + result.pushed + ', получено ' + result.applied + skipped);
        } catch (error) {
          VM.toast(error.message || 'Не удалось синхронизировать библиотеку', true);
        } finally {
          state.collectionSyncBusy = false;
          render();
        }
        break;
      }
      case 'collection-tab':
        state.collectionTab = ['favorites', 'playlists', 'history', 'local'].includes(el.dataset.tab) ? el.dataset.tab : 'favorites';
        render();
        break;
      case 'local-audio-import': {
        const input = document.getElementById('local-audio-picker');
        if (input) input.click();
        break;
      }
      case 'local-audio-play': {
        const index = Math.max(0, parseInt(el.dataset.index || '0', 10) || 0);
        if (state.localAudioFiles.length) {
          VM.playQueue(state.localAudioFiles.slice(), Math.min(index, state.localAudioFiles.length - 1));
        } else {
          VM.toast('Локальные файлы не найдены', true);
        }
        break;
      }
      case 'local-audio-remove': {
        const id = String(el.dataset.localFileId || '');
        const track = state.localAudioFiles.find((item) => item.localFileId === id);
        if (!track) break;
        VM.removeLocalTrackFromPlayer(track.id);
        VM.collection.removeLocalTrackReferences(track.id, id);
        await VM.localMedia.removeFile(id);
        state.localAudioFiles = state.localAudioFiles.filter((item) => item.localFileId !== id);
        render();
        VM.toast('Локальный файл удалён');
        break;
      }
      case 'local-audio-remove-all': {
        if (!state.localAudioFiles.length) break;
        if (typeof window.confirm === 'function' && !window.confirm(`Удалить все офлайн-файлы (${state.localAudioFiles.length}) с этого устройства?`)) break;
        state.localAudioFiles.forEach((track) => {
          VM.removeLocalTrackFromPlayer(track.id);
          VM.collection.removeLocalTrackReferences(track.id, track.localFileId);
        });
        await VM.localMedia.removeAll();
        state.localAudioFiles = [];
        render();
        VM.toast('Все офлайн-файлы удалены');
        break;
      }
      case 'collection-backup-export': {
        if (!VM.collectionTools || typeof VM.collectionTools.exportLibraryBackup !== 'function') break;
        const payload = VM.collectionTools.exportLibraryBackup(VM.collection.getData());
        const blob = new Blob([payload], { type: 'application/json;charset=utf-8' });
        if (typeof VM.triggerBrowserDownload === 'function') {
          VM.triggerBrowserDownload(blob, 'vibemusic-backup.json');
          VM.toast('Резервная копия библиотеки сохранена');
        }
        break;
      }
      case 'collection-backup-import': {
        const input = document.getElementById('collection-backup-picker');
        if (input) input.click();
        break;
      }
      case 'collection-dedup-favorites': {
        const res = VM.collection.deduplicateFavorites();
        if (!res.removedCount) {
          VM.toast('Дубликаты не найдены');
        } else {
          VM.toast('Удалено дубликатов из избранного: ' + res.removedCount);
          render();
        }
        break;
      }
      case 'collection-import-playlist': {
        const input = document.getElementById('playlist-import-picker');
        if (input) input.click();
        break;
      }
      case 'collection-export-m3u8': {
        const pl = VM.collection.getPlaylists().find((item) => item.id === el.dataset.playlistId);
        if (!pl || !VM.collectionTools) break;
        const content = VM.collectionTools.exportM3u8Playlist(pl);
        const blob = new Blob([content], { type: 'audio/x-mpegurl;charset=utf-8' });
        const safeName = (pl.name || 'playlist').replace(/[^\p{L}\p{N}_-]+/gu, '_').slice(0, 40) || 'playlist';
        if (typeof VM.triggerBrowserDownload === 'function') {
          VM.triggerBrowserDownload(blob, safeName + '.m3u8');
          VM.toast('Плейлист экспортирован в M3U8');
        }
        break;
      }
      case 'collection-play': {
        let list = [];
        if (el.dataset.source === 'favorites') list = VM.collection.getFavorites();
        else if (el.dataset.source === 'history') list = VM.collection.getHistory();
        else if (el.dataset.source === 'playlist') {
          const playlist = VM.collection.getPlaylists().find((item) => item.id === el.dataset.playlistId);
          list = playlist ? playlist.tracks : [];
        }
        // Restore durable IndexedDB audio URLs for favorite/playlist/history snapshots.
        list = list.map((item) => {
          if (!item || !item.localFileId) return item;
          const localTrack = state.localAudioFiles.find((local) => local.localFileId === item.localFileId);
          return localTrack ? Object.assign({}, item, localTrack) : null;
        }).filter(Boolean);
        const index = Math.max(0, parseInt(el.dataset.index || '0', 10) || 0);
        if (list.length) VM.playQueue(list, Math.min(index, list.length - 1));
        else VM.toast('В этом списке пока нет треков', true);
        break;
      }
      case 'collection-remove-favorite': {
        const track = VM.collection.getFavorites().find((item) => item.id === el.dataset.trackId);
        if (track) VM.collection.toggleFavorite(track);
        render();
        break;
      }
      case 'collection-select-all': {
        const favs = VM.collection.getFavorites();
        const current = new Set(Array.isArray(state.selectedCollectionIds) ? state.selectedCollectionIds : []);
        const allSelected = favs.length > 0 && favs.every((t) => current.has(t.id));
        state.selectedCollectionIds = allSelected ? [] : favs.map((t) => t.id);
        render();
        break;
      }
      case 'collection-batch-add-playlist': {
        const selectEl = document.getElementById('collection-batch-playlist-target');
        const playlistId = selectEl ? selectEl.value : '';
        if (!playlistId) { VM.toast('Выберите плейлист', true); break; }
        const chosen = new Set(Array.isArray(state.selectedCollectionIds) ? state.selectedCollectionIds : []);
        const tracks = VM.collection.getFavorites().filter((t) => chosen.has(t.id));
        let added = 0;
        tracks.forEach((t) => { if (VM.collection.addToPlaylist(playlistId, t)) added++; });
        state.selectedCollectionIds = [];
        VM.toast(added ? `Добавлено в плейлист: ${added}` : 'Все выбранные треки уже есть в плейлисте', !added);
        render();
        break;
      }
      case 'collection-add-current': {
        const current = VM.player.current;
        if (!current) { VM.toast('Сначала включите трек', true); break; }
        const added = VM.collection.addToPlaylist(el.dataset.playlistId, current);
        VM.toast(added ? 'Трек добавлен в плейлист' : 'Трек уже есть в плейлисте или список недоступен', !added);
        render();
        break;
      }
      case 'collection-remove-playlist-track':
        VM.collection.removeFromPlaylist(el.dataset.playlistId, el.dataset.trackId);
        render();
        break;
      case 'collection-delete-playlist':
        VM.collection.deletePlaylist(el.dataset.playlistId);
        render();
        break;
      case 'collection-clear-history':
        VM.collection.clearHistory();
        render();
        VM.toast('История очищена');
        break;
      case 'player-toast': VM.toast(el.dataset.msg || ''); break;
      default: break;
    }
  }

  // ---------- Events ----------
  function bindEvents() {
    document.addEventListener('click', async (e) => {
      if (e.target && e.target.classList && e.target.classList.contains('sheet-backdrop')) {
        VM.modals.close();
        return;
      }
      const el = e.target.closest ? e.target.closest('[data-action]') : null;
      if (!el) return;
      if (el.disabled) return;
      e.preventDefault();
      try {
        await handleAction(el.dataset.action, el);
      } catch (err) {
        VM.toast((err && err.message) || 'Произошла ошибка', true);
      }
    });

    document.addEventListener('change', (e) => {
      const target = e.target;
      if (!target) return;
      if (target.matches('[data-wave-filter]')) {
        const change = {};
        change[target.dataset.waveFilter] = target.value;
        VM.waveEngine.setFilters(change);
        render();
        return;
      }
      if (target.matches('[data-wave-seed]')) {
        const selected = Array.from(document.querySelectorAll('[data-wave-seed]:checked'))
          .map((item) => item.dataset.waveSeed);
        VM.waveEngine.setSeedTracks(selected);
        render();
        return;
      }
      if (target.matches('[data-collection-select]')) {
        const id = target.dataset.collectionSelect;
        const next = new Set(Array.isArray(state.selectedCollectionIds) ? state.selectedCollectionIds : []);
        if (target.checked) next.add(id); else next.delete(id);
        state.selectedCollectionIds = Array.from(next);
        render();
      }
    });
    document.addEventListener('input', (e) => {
      const target = e.target;
      if (!target || !target.matches('[data-ambient-level]')) return;
      const name = target.dataset.ambientLevel;
      const value = Math.max(0, Math.min(1, Number(target.value) || 0));
      const output = document.querySelector('[data-ambient-value="' + name + '"]');
      if (output) output.textContent = Math.round(value * 100) + '%';
      Promise.resolve(VM.ambientMixer.setLevel(name, value)).then((ok) => {
        if (ok === false) VM.toast('Браузер не поддерживает фоновые звуки', true);
      });
    });

    document.addEventListener('submit', async (e) => {
      const form = e.target.closest ? e.target.closest('form[data-form]') : null;
      if (!form) return;
      e.preventDefault();
      const kind = form.dataset.form;
      try {
        if (kind === 'search-form') {
          const input = form.querySelector('[name=q]');
          state.search.query = input ? input.value : '';
          clearTimeout(searchTimer);
          await runSearch();
          return;
        }
        if (kind === 'people-search') {
          if (!VM.isLoggedIn()) { VM.modals.openAuth('login'); return; }
          const fd = new FormData(form);
          const q = String(fd.get('q') || '').trim();
          state.social.query = q;
          state.social.searched = true;
          state.social.searching = true;
          state.social.searchError = '';
          state.social.error = '';
          state.social.results = [];
          const box = document.getElementById('people-results');
          if (box) box.innerHTML = VM.views.peopleResults();
          try {
            const results = await VM.searchPeople(q);
            state.social.results = results;
            state.social.searching = false;
          } catch (err) {
            state.social.searching = false;
            state.social.results = [];
            state.social.error = err.message || 'Ошибка поиска';
          }
          if (box) box.innerHTML = VM.views.peopleResults();
          return;
        }
        if (kind === 'chat-send') {
          const peer = state.social.activePeer;
          if (!peer) return;
          const input = form.querySelector('[name=message]');
          const text = String(input ? input.value : '').trim();
          if (!text) return;
          if (!VM.isLoggedIn()) { VM.modals.openAuth('login'); return; }
          const btn = form.querySelector('button[type=submit]');
          if (btn) btn.disabled = true;
          try {
            await VM.sendMessage(peer.id, text, 'TEXT', '');
            if (input) input.value = '';
            state.chatDraft = '';
            await afterSendChat();
          } finally { if (btn) btn.disabled = false; }
          return;
        }
        if (kind === 'collection-create') {
          const fd = new FormData(form);
          const playlist = VM.collection.createPlaylist(String(fd.get('name') || ''));
          if (!playlist) { VM.toast('Введите название (до 60 символов) или освободите место', true); return; }
          state.collectionTab = 'playlists';
          render();
          VM.toast('Плейлист создан');
          return;
        }
        if (kind === 'theme-save-preset') {
          const fd = new FormData(form);
          const themeToSave = Object.assign({}, state.theme);
          if (VM.homeLayout) {
            themeToSave.homeLayout = VM.homeLayout.getConfig(state.theme.preset);
          }
          const result = VM.themeStudio.save(String(fd.get('name') || ''), themeToSave);
          if (!result.ok) {
            const messages = {
              name: 'Введите название оформления',
              duplicate: 'Оформление с таким названием уже есть',
              limit: 'Можно сохранить не больше 50 оформлений',
              storage: 'Не удалось сохранить оформление на этом устройстве',
            };
            VM.toast(messages[result.reason] || 'Не удалось сохранить оформление', true);
            return;
          }
          form.reset();
          render();
          VM.toast('Оформление сохранено: ' + result.preset.name);
          return;
        }
        if (kind === 'theme-rename-preset') {
          const fd = new FormData(form);
          const result = VM.themeStudio.rename(form.dataset.id, String(fd.get('name') || ''));
          if (!result.ok) {
            const messages = {
              name: 'Введите название оформления',
              duplicate: 'Оформление с таким названием уже есть',
              missing: 'Оформление больше не найдено',
              storage: 'Не удалось сохранить изменения',
            };
            VM.toast(messages[result.reason] || 'Не удалось переименовать оформление', true);
            return;
          }
          state.renamingThemePreset = '';
          render();
          VM.toast('Название изменено');
          return;
        }
        if (kind === 'theme-import') {
          const fd = new FormData(form);
          try {
            applyThemeFromString(String(fd.get('code') || ''));
            render();
          } catch (err) { VM.toast(err.message || 'Не удалось импортировать тему', true); }
          return;
        }
        const handled = await VM.modals.onSubmit(kind, form);
        if (!handled) return;
      } catch (err) {
        VM.toast((err && err.message) || 'Произошла ошибка', true);
      }
    });

    document.addEventListener('input', (e) => {
      const t = e.target;
      if (!t) return;
      if (t.id === 'search-input') {
        state.search.query = t.value;
        clearTimeout(searchTimer);
        const q = t.value.trim();
        if (!q) { state.search.query = ''; runSearch(); return; }
        searchTimer = setTimeout(() => { runSearch(); }, 550);
        return;
      }
      if (t.id === 'chat-input') { state.chatDraft = t.value; return; }
      if (t.dataset && t.dataset.playerSeek !== undefined) {
        VM.seekToFraction((Number(t.value) || 0) / 100);
        return;
      }
      if (t.dataset && t.dataset.playerVolume !== undefined) {
        VM.setVolume(Number(t.value));
        return;
      }
      if (t.dataset && t.dataset.eqBand !== undefined) {
        const index = Number(t.dataset.eqBand);
        VM.setEqBand(index, t.value);
        const output = document.querySelector('[data-eq-value="' + index + '"]');
        if (output) output.textContent = Number(t.value) + ' dB';
        return;
      }
      if (t.dataset && t.dataset.themeColor) {
        const key = t.dataset.themeColor;
        const argb = VM.cssToArgb(t.value);
        if (argb == null || !(key in state.theme)) return;
        state.theme[key] = argb;
        applyAndSaveTheme();
        const line = t.closest ? t.closest('.color-line') : null;
        if (line) {
          const spans = line.querySelectorAll('span');
          if (spans.length) spans[spans.length - 1].textContent = t.value.toUpperCase();
        }
        syncThemeOutputs();
        return;
      }
      if (t.dataset && t.dataset.themeRange) {
        const key = t.dataset.themeRange;
        let v = Number(t.value);
        if (!isFinite(v)) return;
        if (key === 'radius' || key === 'cardRadius') v = Math.round(v);
        state.theme[key] = v;
        applyAndSaveTheme();
        const out = document.querySelector('[data-range-out="' + key + '"]');
        if (out) out.textContent = rangeOutText(key, v);
        syncThemeOutputs();
        return;
      }
    });

    document.addEventListener('change', (e) => {
      const t = e.target;
      if (!t) return;
      if (t.dataset && t.dataset.eqEnabled !== undefined) {
        VM.setEqEnabled(!!t.checked);
        return;
      }
      if (t.dataset && t.dataset.themeToggle) {
        const key = t.dataset.themeToggle;
        if (!(key in state.theme)) return;
        state.theme[key] = !!t.checked;
        applyAndSaveTheme();
        syncThemeOutputs();
        return;
      }
      if (t.dataset && t.dataset.visualizerPreset !== undefined) {
        const preset = VM.visualizerStudio && VM.visualizerStudio.presets.find((item) => item.id === t.value);
        if (!preset) return;
        const config = VM.visualizerStudio.normalizeConfig(preset.config);
        Object.assign(state.theme, {
          visualizer: config.mode,
          visualizerColorMode: config.colorMode,
          visualizerPlacement: config.placement,
          visualizerHeightDp: config.heightDp,
          visualizerGlowIntensity: config.glowIntensity,
          visualizerBarGapDp: config.barGapDp,
          visualizerMirrorReflection: config.mirrorReflection,
          visualizerSymmetric: config.symmetric,
          visualizerPeakCaps: config.peakCaps,
          visualizerAutoGain: config.autoGain,
          visualizerBarCount: config.barCount,
          visualizerSensitivity: config.sensitivity,
          visualizerSmoothing: config.smoothing,
          visualizerThicknessDp: config.thicknessDp,
          visualizerCornerRadiusDp: config.cornerRadiusDp,
          visualizerOpacity: config.opacity,
          visualizerBassBoost: config.bassBoost,
          visualizerCustomColor: typeof config.primaryHex === 'string' ? config.primaryHex : state.theme.visualizerCustomColor,
          visualizerSecondaryColor: typeof config.secondaryHex === 'string' ? config.secondaryHex : state.theme.visualizerSecondaryColor,
        });
        applyAndSaveTheme();
        render();
        return;
      }
      if (t.id === 'collection-backup-picker') {
        const file = t.files && t.files[0];
        t.value = '';
        if (!file) return;
        file.text().then((raw) => {
          const res = VM.collection.importBackup(raw);
          if (!res.ok) {
            VM.toast(res.error || 'Не удалось восстановить резервную копию', true);
            return;
          }
          VM.toast(`Восстановлено: избранное +${res.addedFavorites}, плейлисты +${res.addedPlaylists}, история +${res.addedHistory}`);
          render();
        }).catch(() => VM.toast('Не удалось прочитать файл резервной копии', true));
        return;
      }
      if (t.id === 'playlist-import-picker') {
        const file = t.files && t.files[0];
        t.value = '';
        if (!file || !VM.collectionTools) return;
        const baseName = String(file.name || 'Плейлист').replace(/\.[^.]+$/, '').trim() || 'Плейлист';
        file.text().then((raw) => {
          const parsed = VM.collectionTools.parseTextOrCsvPlaylist(raw, baseName);
          if (!parsed.tracks.length) {
            VM.toast('В файле не найдено треков для импорта', true);
            return;
          }
          const created = VM.collection.createPlaylist(parsed.name);
          if (!created) {
            VM.toast('Достигнут лимит плейлистов', true);
            return;
          }
          let added = 0;
          parsed.tracks.forEach((tr) => { if (VM.collection.addToPlaylist(created.id, tr)) added += 1; });
          VM.toast(`Импортирован плейлист «${created.name}» (${added} треков)`);
          render();
        }).catch(() => VM.toast('Не удалось прочитать файл плейлиста', true));
        return;
      }
      if (t.id === 'local-audio-picker') {
        const files = Array.from(t.files || []);
        t.value = '';
        if (!files.length) return;
        state.localAudioLoading = true;
        state.localAudioError = '';
        render();
        VM.localMedia.importFiles(files).then((result) => {
          state.localAudioFiles = result.tracks.concat(state.localAudioFiles);
          state.localAudioLoading = false;
          state.localAudioError = result.rejected
            ? 'Не удалось импортировать файлов: ' + result.rejected + '. Поддерживаются аудиофайлы до 100 МБ.'
            : '';
          VM.toast(
            result.tracks.length
              ? 'Импортировано файлов: ' + result.tracks.length + (result.rejected ? '; ошибок: ' + result.rejected : '')
              : 'Не удалось импортировать выбранные файлы',
            result.tracks.length === 0
          );
          render();
        }).catch((error) => {
          state.localAudioLoading = false;
          state.localAudioError = error.message || 'Не удалось открыть локальное хранилище аудио.';
          VM.toast(state.localAudioError, true);
          render();
        });
        return;
      }
      if (t.dataset && t.dataset.vizColor) {
        state.theme.visualizerCustomColor = t.dataset.vizColor;
        state.theme.visualizerColorMode = 'CUSTOM'; applyAndSaveTheme(); render(); return;
      }
      if (t.dataset && t.dataset.vizCustomColor !== undefined) {
        state.theme.visualizerCustomColor = t.value; state.theme.visualizerColorMode = 'CUSTOM'; applyAndSaveTheme();
        const label = t.closest('.color-line'); if (label) { const spans = label.querySelectorAll('span'); if (spans.length) spans[spans.length - 1].textContent = t.value.toUpperCase(); }
        return;
      }
      if (t.dataset && t.dataset.homeLayoutVariant) {
        if (!VM.homeLayout) return;
        VM.homeLayout.setStyle(state.theme.preset, t.dataset.homeLayoutVariant, t.value);
        render();
        return;
      }
      if (t.dataset && t.dataset.themeSelect) {
        const key = t.dataset.themeSelect;
        if (!(key in state.theme)) return;
        state.theme[key] = t.value;
        applyAndSaveTheme();
        render();
        return;
      }
      if (t.matches && t.matches('[data-hud-preset]')) {
        if (t.value !== 'custom') applyHudPreset(t.value);
        return;
      }
      if (t.dataset && (t.dataset.themeColor || t.dataset.themeRange)) {
        syncThemeOutputs();
        return;
      }
    });

    window.addEventListener('hashchange', handleRoute);

    window.addEventListener('beforeinstallprompt', (e) => {
      e.preventDefault();
      state.installPrompt = e;
      render();
    });
    window.addEventListener('appinstalled', () => {
      state.installPrompt = null;
      VM.toast('VibeMusic установлен на устройство!');
      render();
    });
    window.addEventListener('online', () => { state.online = true; render(); VM.toast('Соединение восстановлено'); });
    window.addEventListener('offline', () => { state.online = false; render(); VM.toast('Нет сети — доступен офлайн-интерфейс', true); });

    document.addEventListener('visibilitychange', () => {
      if (document.visibilityState === 'visible' && state.route === 'chat' && VM.isLoggedIn() && state.social.activePeer) {
        loadMessages({ silent: true });
      }
    });
  }

  function registerServiceWorker() {
    if (!('serviceWorker' in navigator)) return;
    const doRegister = () => {
      navigator.serviceWorker.register('./sw.js').then((registration) => {
        if (typeof VM.attachUpdateNotice === 'function') VM.attachUpdateNotice(registration);
      }).catch(() => {});
    };
    if (document.readyState === 'complete') doRegister();
    else window.addEventListener('load', doRegister);
    if (navigator.serviceWorker.addEventListener) {
      navigator.serviceWorker.addEventListener('controllerchange', () => { if (state.currentViewRoute) render(); });
    }
  }

  // ---------- Boot ----------
  function init() {
    if (window.__VM_DESKTOP_OAUTH_BRIDGE__ === true) return;
    VM.applyTheme(state.theme);
    VM.initPlayer();
    let lastRecordedPlayAttempt = -1;
    VM.onTrackPlay = (track) => {
      const attempt = Number(VM.player && VM.player.playAttempt) || 0;
      if (!track || attempt <= 0 || attempt === lastRecordedPlayAttempt) return;

      // Playback history and community analytics use the same per-selection gate.
      // Resume/playing events from the same paused track must not create duplicates.
      lastRecordedPlayAttempt = attempt;
      VM.collection.recordPlay(track);

      if (track.provider !== 'community') return;
      const trackId = String(track.providerTrackId || '').toLowerCase();
      if (!/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/.test(trackId)) return;

      VM.api('/rest/v1/rpc/increment_community_track_play', {
        method: 'POST',
        auth: false,
        body: { p_track_id: trackId },
      }).then(() => {
        const communityTrack = state.community.items.find((item) => String(item.id).toLowerCase() === trackId);
        if (communityTrack) communityTrack.plays = Math.max(0, Number(communityTrack.plays) || 0) + 1;
      }).catch(() => {
        // Public play analytics must never interrupt audio playback.
      });
    };
    VM.onPlayerChange = () => {
      if (VM.waveEngine) VM.waveEngine.onPlayerChange();
      if (typeof VM.saveQueueSnapshot === 'function') VM.saveQueueSnapshot();
      if (VM.listeningStats) VM.listeningStats.onPlaybackChange(VM.player.current, VM.player.playing);
      render();
    };
    VM.onTimeUpdate = () => {
      const audio = VM.getAudio();
      if (VM.listeningStats) VM.listeningStats.recordProgress(
        VM.player.current, audio && audio.currentTime, !!(VM.player.playing && audio && !audio.paused)
      );
    };
    bindEvents();
    registerServiceWorker();

    VM.localMedia.loadAll().then((tracks) => {
      state.localAudioFiles = tracks;
      state.localAudioLoading = false;
      if (state.route === 'collection' || state.route === 'home') render();
    }).catch((error) => {
      state.localAudioLoading = false;
      state.localAudioError = error.message || 'Не удалось загрузить локальную медиатеку.';
      if (state.route === 'collection' || state.route === 'home') render();
    });

    // Direct link #/player with empty queue falls back to home.
    if (parseHash() === 'player' && !VM.player.current) {
      try { history.replaceState(null, '', '#/home'); } catch (_) {}
    }
    handleRoute();

    if (typeof VM.consumeGoogleOAuthCallback === 'function') {
      VM.consumeGoogleOAuthCallback().then((signedIn) => {
        if (signedIn && VM.app && VM.app.afterLogin) VM.app.afterLogin();
      }).catch((error) => {
        VM.toast(error.message || 'Ошибка входа через Google', true);
      });
    }

    if (VM.isLoggedIn() && VM.isConfigured()) {
      VM.restoreAuth().then((profile) => {
        if (profile) {
          if (state.route === 'social') loadSocial();
          else render();
        } else {
          render();
        }
      }).catch(() => {});
    }
  }

  VM.app = {
    render, navigate, loadCharts, loadCommunity, loadSocial, loadMessages,
    resetSocial, afterLogin,
  };

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', init);
  else init();
})();
