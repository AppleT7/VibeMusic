/* VibeMusic PWA — iTunes charts/search, audio queue player, Media Session API. */
(() => {
  'use strict';
  const VM = window.VM;

  VM.REGIONS = [
    { label: 'Мир', code: 'us' },
    { label: 'Мир + РФ', code: 'us' },
    { label: 'РФ', code: 'ru' },
    { label: 'США', code: 'us' },
    { label: 'Великобритания', code: 'gb' },
    { label: 'Германия', code: 'de' },
    { label: 'Казахстан', code: 'kz' },
  ];

  async function fetchJson(url, timeoutMs = 12000) {
    const ctrl = new AbortController();
    const timer = setTimeout(() => ctrl.abort(), timeoutMs);
    try {
      const resp = await fetch(url, { signal: ctrl.signal, cache: 'no-store' });
      if (!resp.ok) throw new Error('HTTP ' + resp.status);
      return await resp.json();
    } finally { clearTimeout(timer); }
  }

  function upsampleArt(url) {
    return String(url || '').replace(/\/\d+x\d+bb\.(png|jpg|jpeg|webp)/i, '/400x400bb.$1');
  }

  VM.CHART_PLATFORMS = [
    { id: 'all', label: 'Все площадки' },
    { id: 'yandex', label: 'Яндекс Музыка' },
    { id: 'apple', label: 'Apple Music' },
    { id: 'spotify', label: 'Spotify' },
    { id: 'deezer', label: 'Deezer' },
  ];
  VM.SEARCH_PROVIDERS = [
    { id: 'all', label: 'Все источники' },
    { id: 'youtube', label: 'YouTube' },
    { id: 'soundcloud', label: 'SoundCloud' },
    { id: 'itunes', label: 'iTunes' },
  ];

  function normalizeSearchProvider(providerId) {
    const raw = String(providerId || 'all').trim().toLowerCase();
    if (!raw || raw === 'all') return 'all';
    if (raw === 'youtube_music' || raw === 'youtube') return 'youtube';
    return raw;
  }
  function searchProviderMatches(itemProvider, selectedProvider) {
    const selected = normalizeSearchProvider(selectedProvider);
    if (selected === 'all') return true;
    const raw = String(itemProvider || '').trim().toLowerCase();
    if (selected === 'youtube') return raw === 'youtube' || raw === 'youtube_music';
    return raw === selected;
  }
  function unifyProviderStatuses(list) {
    const out = [];
    let youtubeStatus = null;
    for (const raw of Array.isArray(list) ? list : []) {
      if (!raw) continue;
      const id = normalizeSearchProvider(raw.id);
      const count = Number(raw.count || 0);
      const error = String(raw.error || '');
      if (id === 'youtube') {
        if (youtubeStatus) {
          youtubeStatus.count += count;
          if (!youtubeStatus.error && error) youtubeStatus.error = error;
        } else {
          youtubeStatus = { id, count, error };
          out.push(youtubeStatus);
        }
        continue;
      }
      out.push({ id, count, error });
    }
    return out;
  }
  VM.normalizeSearchProvider = normalizeSearchProvider;
  VM.searchProviderMatches = searchProviderMatches;

  async function discoveryRequest(payload) {
    if (!VM.isConfigured()) throw new Error('Сервис поиска временно не настроен.');
    return VM.api('/functions/v1/music-discovery', {
      method: 'POST',
      auth: false,
      body: payload,
    });
  }

  VM.fetchChart = async (regionLabel, platformId) => {
    const region = VM.REGIONS.find((r) => r.label === regionLabel) || VM.REGIONS[0];
    const platform = String(platformId || 'all');
    try {
      const data = await discoveryRequest({ action: 'charts', region: region.label, platform });
      const items = Array.isArray(data && data.items) ? data.items : [];
      if (!items.length) throw new Error('Выбранный чарт пока пуст.');
      return items.map((item, index) => {
        const provider = String(item.provider || '');
        const providerTrackId = String(item.providerTrackId || '').trim();
        return {
          id: 'chart:' + region.label + ':' + platform + ':' + String(item.rank || index + 1) + ':' +
            String(item.title || '') + ':' + String(item.artist || ''),
          rank: Number(item.rank || index + 1),
          title: item.title || '',
          artist: item.artist || '',
          album: '',
          artworkUrl: upsampleArt(item.artworkUrl || ''),
          streamUrl: item.streamUrl || '',
          durationMs: Number(item.durationMs || 0),
          source: item.sourceSummary || item.source || 'Чарт',
          sourceCount: Number(item.sourceCount || 1),
          isPreview: item.isPreview === true,
          webpageUrl: item.webpageUrl || '',
          provider,
          providerTrackId,
        };
      }).filter((item) => item.title && item.artist);
    } catch (error) {
      // Keep Apple charts usable if the discovery endpoint is temporarily unavailable.
      if (platform !== 'apple' && platform !== 'all') throw error;
      const code = region.code;
      let lastError = error;
      try {
        const data = await fetchJson('https://itunes.apple.com/' + code + '/rss/topsongs/limit=50/json');
        const entries = Array.isArray(data && data.feed && data.feed.entry) ? data.feed.entry : [];
        const fallback = entries.map((entry, index) => {
          const title = entry['im:name'] && entry['im:name'].label || '';
          const artist = entry['im:artist'] && entry['im:artist'].label || '';
          const imgs = entry['im:image'] || [];
          const art = Array.isArray(imgs) && imgs.length ? imgs[imgs.length - 1].label : '';
          const links = Array.isArray(entry.link) ? entry.link : (entry.link ? [entry.link] : []);
          let preview = '', page = '';
          for (const link of links) {
            const attrs = link && link.attributes || {};
            const href = attrs.href || '';
            if (!preview && (String(attrs.type || '').startsWith('audio/') || /\.(m4a|mp3|aac)(\?|$)/i.test(href))) preview = href;
            if (!page && /music\.apple\.com/i.test(href)) page = href;
          }
          const id = String(entry.id && entry.id.attributes && entry.id.attributes['im:id'] || index);
          return {
            id: 'chart-fallback:' + id, rank: index + 1, title, artist, artworkUrl: upsampleArt(art),
            streamUrl: preview, durationMs: 30000, source: 'iTunes Charts · резерв',
            webpageUrl: page, isPreview: true, provider: 'itunes', providerTrackId: id,
          };
        }).filter((item) => item.title && item.artist);
        if (fallback.length) return fallback;
      } catch (fallbackError) { lastError = fallbackError; }
      throw new Error(lastError.message || 'Не удалось загрузить чарты.');
    }
  };

  VM.searchOnline = async (term, providerId) => {
    const query = String(term || '').trim();
    if (!query) return { results: [], providers: [] };
    const provider = normalizeSearchProvider(providerId);
    // The shared edge function accepts one exact provider id. Requesting "all"
    // keeps the music-first YouTube Music source in the mix; the unified
    // YouTube result list is then filtered and labelled on the client.
    const requestProvider = provider === 'youtube' ? 'all' : provider;
    const data = await discoveryRequest({ action: 'search', query, provider: requestProvider });
    return {
      results: (Array.isArray(data && data.results) ? data.results : [])
        .filter((item) => item && searchProviderMatches(item.provider, provider))
        .map((item) => {
          const rawProvider = String(item.provider || '').trim().toLowerCase();
          const isYoutube = searchProviderMatches(rawProvider, 'youtube');
          return {
            id: item.id,
            title: item.title,
            artist: item.artist,
            album: item.album || '',
            durationMs: Number(item.durationMs || 0),
            artworkUrl: upsampleArt(item.artworkUrl || ''),
            streamUrl: item.streamUrl || '',
            webpageUrl: item.webpageUrl || '',
            source: isYoutube ? 'YouTube' : (item.source || item.provider || 'Источник'),
            provider: item.provider || '',
            providerTrackId: item.providerTrackId || '',
            isPreview: item.isPreview === true,
            canDownload: item.canDownload === true && !!item.downloadUrl,
            downloadUrl: item.canDownload === true ? item.downloadUrl : '',
          };
        }),
      providers: unifyProviderStatuses(data && data.providers)
        .filter((p) => provider === 'all' || searchProviderMatches(p.id, provider)),
    };
  };

  VM.searchItunes = async (term) => {
    const q = String(term || '').trim();
    if (!q) return [];
    const data = await fetchJson('https://itunes.apple.com/search?term=' + encodeURIComponent(q) + '&media=music&entity=song&limit=25');
    const results = (data && data.results) || [];
    return results.map((r) => {
      const rawTrackId = String(r.trackId || '').trim();
      const stableTrackId = /^[1-9][0-9]*$/.test(rawTrackId) ? rawTrackId : '';
      return {
      id: 'itunes:' + (rawTrackId || r.previewUrl || Math.random()),
      title: r.trackName || '',
      artist: r.artistName || '',
      album: r.collectionName || '',
      artworkUrl: upsampleArt(r.artworkUrl100 || ''),
      streamUrl: r.previewUrl || '',
      durationMs: Number(r.trackTimeMillis || 30000),
      source: 'iTunes (превью 30с)',
      webpageUrl: r.trackViewUrl || '',
      isPreview: true,
      provider: stableTrackId ? 'itunes' : '',
      providerTrackId: stableTrackId,
      };
    }).filter((x) => x.title && x.artist && x.streamUrl);
  };

  // ---------- Player state & queue ----------
  const EQ_FREQUENCIES = [31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000];
  const EQ_PRESETS = {
    flat: { title: 'Ровный', gains: [0, 0, 0, 0, 0, 0, 0, 0, 0, 0] },
    bass: { title: 'Бас', gains: [5, 4, 3, 1, 0, 0, 0, 0, 1, 1] },
    bassCut: { title: 'Меньше баса', gains: [-5, -4, -3, -1, 0, 0, 0, 0, 0, 0] },
    vocal: { title: 'Вокал', gains: [-2, -1, 0, 2, 4, 4, 2, 0, -1, -2] },
    rock: { title: 'Рок', gains: [4, 3, -1, -3, -1, 2, 4, 4, 2, 2] },
    treble: { title: 'Высокие', gains: [-1, -1, -1, 0, 0, 1, 2, 3, 4, 5] },
  };
  const EQ_STORAGE_KEY = 'vibemusic.pwa.eq.v1';
  const player = (VM.player = {
    queue: [], index: -1, current: null, playing: false, shuffle: false, repeat: 'all',
    playAttempt: 0, selectionAttempt: 0, activeTrackId: null,
    loading: false, volume: 0.95, muted: false, speed: 1,
    lyricsOpen: false, lyricsLoading: false, lyricsText: '', lyricsError: '', lyricsTrackId: '',
    eqOpen: false, eqEnabled: false, eqBands: Array(10).fill(0),
  });
  try {
    const savedEq = JSON.parse(localStorage.getItem(EQ_STORAGE_KEY) || 'null');
    if (savedEq && Array.isArray(savedEq.bands) && savedEq.bands.length === 10) {
      player.eqBands = savedEq.bands.map((v) => VM.clamp(Number(v) || 0, -12, 12));
      player.eqEnabled = savedEq.enabled === true;
    }
  } catch (_) {}
  const resolveCache = new Map();
  let audioEl = null;
  let localAudioEl = null;
  let activeAudioEl = null;
  let activeAudioTrack = null;
  let eqContext = null;
  let eqSource = null;
  let eqFilters = [];
  let eqFailed = false;
  let lastPosUpdate = 0;
  let initDone = false;

  VM.getAudio = () => activeAudioEl || (audioEl || (audioEl = document.getElementById('audio')));

  function isLocalAudioUrl(url) { return String(url || '').startsWith('blob:'); }
  function selectAudioElement(url) {
    const next = isLocalAudioUrl(url)
      ? (localAudioEl || (localAudioEl = document.getElementById('audio-local')))
      : (audioEl || (audioEl = document.getElementById('audio')));
    const previous = VM.getAudio();
    if (previous !== next) { try { previous.pause(); } catch (_) {} activeAudioEl = next; }
    return next;
  }
  function persistEq() {
    try { localStorage.setItem(EQ_STORAGE_KEY, JSON.stringify({ enabled: player.eqEnabled, bands: player.eqBands })); } catch (_) {}
  }
  function applyEqFilters() {
    eqFilters.forEach((filter, index) => { filter.gain.value = player.eqEnabled ? player.eqBands[index] : 0; });
  }
  function ensureLocalEqGraph() {
    if (eqSource) return true;
    if (eqFailed) return false;
    const AudioContextClass = window.AudioContext || window.webkitAudioContext;
    if (!AudioContextClass) return false;
    try {
      localAudioEl = localAudioEl || document.getElementById('audio-local');
      eqContext = new AudioContextClass();
      eqSource = eqContext.createMediaElementSource(localAudioEl);
      let previous = eqSource;
      eqFilters = EQ_FREQUENCIES.map((frequency) => {
        const filter = eqContext.createBiquadFilter();
        filter.type = 'peaking'; filter.frequency.value = frequency; filter.Q.value = 1; filter.gain.value = 0;
        previous.connect(filter); previous = filter; return filter;
      });
      previous.connect(eqContext.destination); applyEqFilters(); return true;
    } catch (_) {
      // If graph construction fails after creating the source node, reconnect it
      // directly so the local file remains audible without EQ.
      try { if (eqSource && eqContext) { eqSource.disconnect(); eqSource.connect(eqContext.destination); } } catch (_) {}
      eqFailed = true; eqFilters = []; return false;
    }
  }
  VM.toggleEqualizer = () => { player.eqOpen = !player.eqOpen; emit(); };
  VM.setEqEnabled = async (enabled) => {
    if (enabled && !isLocalAudioUrl(player.current && player.current.streamUrl)) {
      player.eqEnabled = false; persistEq(); emit();
      VM.toast('В PWA эквалайзер работает с импортированными локальными файлами. Потоковые источники ограничены CORS браузера.', true); return;
    }
    if (enabled && !ensureLocalEqGraph()) {
      player.eqEnabled = false; persistEq(); emit(); VM.toast('Браузер не поддерживает Web Audio эквалайзер.', true); return;
    }
    player.eqEnabled = !!enabled;
    if (eqContext && eqContext.state === 'suspended') { try { await eqContext.resume(); } catch (_) {} }
    applyEqFilters(); persistEq(); emit();
  };
  VM.setEqBand = (index, value) => {
    const i = Number(index); if (!Number.isInteger(i) || i < 0 || i >= 10) return;
    player.eqBands[i] = VM.clamp(Number(value) || 0, -12, 12);
    if (eqFilters[i]) eqFilters[i].gain.value = player.eqEnabled ? player.eqBands[i] : 0;
    persistEq();
  };
  VM.applyEqPreset = (name) => {
    const preset = EQ_PRESETS[name];
    if (!preset) return null;
    player.eqBands = preset.gains.slice();
    applyEqFilters();
    persistEq();
    emit();
    return preset.title;
  };
  VM.resetEq = () => { VM.applyEqPreset('flat'); };
  VM.eqFrequencies = EQ_FREQUENCIES.slice();
  VM.eqPresets = Object.entries(EQ_PRESETS).map(([key, preset]) => ({
    key, title: preset.title, gains: preset.gains.slice(),
  }));

  function emit() { if (typeof VM.onPlayerChange === 'function') VM.onPlayerChange(); }
  function emitProgress() { if (typeof VM.onTimeUpdate === 'function') VM.onTimeUpdate(); }

  function audioDirectUrl(url) {
    return /^https?:\/\//i.test(String(url || '')) && /\.(m4a|mp3|aac|wav|ogg|flac|opus|mp4)(\?|$)/i.test(url);
  }
  VM.isDirectAudioUrl = audioDirectUrl;

  VM.resolveStream = async (track) => {
    if (track.streamUrl) return track.streamUrl;
    const key = track.id || (track.title + '|' + track.artist);
    if (resolveCache.has(key)) { track.streamUrl = resolveCache.get(key); return track.streamUrl; }
    if (track.provider === 'soundcloud' && track.providerTrackId) {
      const data = await discoveryRequest({
        action: 'resolve', provider: 'soundcloud', trackId: String(track.providerTrackId),
      });
      if (!data || !String(data.streamUrl || '').startsWith('https://')) {
        throw new Error('SoundCloud не предоставил поток для этого трека');
      }
      track.streamUrl = data.streamUrl;
      track.title = data.title || track.title;
      track.artist = data.artist || track.artist;
      track.durationMs = Number(data.durationMs || track.durationMs || 0);
      track.webpageUrl = data.webpageUrl || track.webpageUrl;
      track.artworkUrl = data.artworkUrl || track.artworkUrl;
      track.canDownload = data.canDownload === true;
      track.downloadUrl = data.canDownload === true ? (data.downloadUrl || '') : '';
      resolveCache.set(key, track.streamUrl);
      return track.streamUrl;
    }
    if (track.provider === 'youtube' || track.provider === 'youtube_music') {
      throw new Error('YouTube нужно воспроизводить через официальный плеер. Откройте источник.');
    }
    throw new Error(track.isPreview
      ? 'Источник предоставляет только короткое превью.'
      : 'Источник не предоставил прямой аудиопоток для этого трека.');
  };

  VM.normalizeCommunityTrack = (t) => {
    const communityId = String(t.id || '').trim();
    const stableCommunityId = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(communityId)
      ? communityId.toLowerCase() : '';
    return {
    id: 'community:' + t.id,
    title: t.title || 'Без названия',
    artist: t.artist || 'Неизвестный автор',
    album: t.genre || 'Общий чарт',
    artworkUrl: t.coverUrl || '',
    streamUrl: t.audioUrl || '',
    durationMs: Number(t.durationMs || 0),
    source: 'Общий чарт VibeMusic',
    webpageUrl: t.socialLink || '',
    isPreview: false,
    communityId: t.id,
    provider: stableCommunityId ? 'community' : '',
    providerTrackId: stableCommunityId,
    };
  };

  function updateMediaSession() {
    if (!('mediaSession' in navigator)) return;
    try {
      const cur = player.current;
      if (!cur) {
        navigator.mediaSession.metadata = null;
        navigator.mediaSession.playbackState = 'none';
        return;
      }
      const artwork = [];
      if (cur.artworkUrl) {
        artwork.push({ src: cur.artworkUrl, sizes: '400x400', type: 'image/jpeg' });
      }
      navigator.mediaSession.metadata = new MediaMetadata({
        title: cur.title || 'VibeMusic',
        artist: cur.artist || 'VibeMusic',
        album: cur.album || (cur.source || 'VibeMusic'),
        artwork,
      });
      navigator.mediaSession.playbackState = player.playing ? 'playing' : 'paused';
    } catch (_) {}
  }

  function setMediaPosition() {
    if (!('mediaSession' in navigator) || !navigator.mediaSession.setPositionState) return;
    const a = VM.getAudio();
    try {
      const dur = a.duration;
      if (isFinite(dur) && dur > 0) {
        navigator.mediaSession.setPositionState({
          duration: dur,
          playbackRate: a.playbackRate || 1,
          position: Math.min(Math.max(a.currentTime || 0, 0), dur),
        });
      }
    } catch (_) {}
  }

  function updateProgressDom() {
    const a = VM.getAudio();
    const cur = a.currentTime || 0;
    const dur = isFinite(a.duration) && a.duration > 0 ? a.duration : 0;
    const pct = dur > 0 ? Math.min(100, (cur / dur) * 100) : 0;
    if (VM.$$) {
      document.querySelectorAll('.js-mini-progress').forEach((el) => { el.style.width = pct.toFixed(2) + '%'; });
      document.querySelectorAll('.js-seek').forEach((el) => {
        if (document.activeElement !== el) el.value = String(Math.round(pct * 10) / 10);
      });
      document.querySelectorAll('.js-time-cur').forEach((el) => { el.textContent = VM.fmtTime(cur); });
      document.querySelectorAll('.js-time-dur').forEach((el) => {
        el.textContent = VM.fmtTime(dur || ((player.current && player.current.durationMs || 30000) / 1000));
      });
    }
    emitProgress();
  }
  VM.updateProgressDom = updateProgressDom;

  function pickNextIndex(step = 1) {
    const len = player.queue.length;
    if (!len) return -1;
    if (player.shuffle && len > 1) {
      let n = player.index;
      for (let tries = 0; tries < 8 && n === player.index; tries++) n = Math.floor(Math.random() * len);
      if (n === player.index) n = (player.index + 1) % len;
      return n;
    }
    return (player.index + step + len) % len;
  }

  async function playIndex(index, updateMedia = true) {
    if (index < 0 || index >= player.queue.length) return;
    const selectionAttempt = ++player.selectionAttempt;
    const previousAudio = VM.getAudio();
    player.index = index;
    const track = player.queue[index];
    if (player.current !== track) {
      player.lyricsOpen = false;
      player.lyricsLoading = false;
      player.lyricsText = '';
      player.lyricsError = '';
      player.lyricsTrackId = '';
    }
    player.current = track;
    player.loading = true;
    emit();
    let url;
    try {
      url = await VM.resolveStream(track);
    } catch (e) {
      if (player.selectionAttempt !== selectionAttempt) return;
      player.loading = false;
      player.playing = false;
      player.activeTrackId = null;
      activeAudioTrack = null;
      try { previousAudio.pause(); } catch (_) {}
      VM.toast(e.message || 'Не удалось найти аудио', true);
      updateMediaSession();
      emit();
      return;
    }
    if (player.current !== track || player.selectionAttempt !== selectionAttempt) return; // superseded by another selection
    player.loading = false;
    const a = selectAudioElement(url);
    const playAttempt = ++player.playAttempt;
    player.activeTrackId = track.id;
    try {
      if (a === localAudioEl) {
        if (player.eqEnabled && !ensureLocalEqGraph()) player.eqEnabled = false;
        // Once a MediaElementSource is created, the element remains routed
        // through its AudioContext even with flat EQ gains. Resume that graph
        // on every local playback to avoid silence after background suspension.
        if (eqContext && eqContext.state === 'suspended') { try { await eqContext.resume(); } catch (_) {} }
        // A newer selection may have started while resume() was pending.
        if (player.current !== track || player.selectionAttempt !== selectionAttempt || VM.getAudio() !== a) return;
        if (eqSource) applyEqFilters();
      }
      a.volume = player.volume; a.muted = player.muted; a.playbackRate = player.speed;
      activeAudioTrack = track;
      a.src = url;
      a.load();
      player.playing = true;
      updateMediaSession();
      VM.syncNowPlaying(track.title, track.artist);
      emit();
      await a.play();
    } catch (e) {
      if (player.playAttempt !== playAttempt) return;
      player.playing = false;
      updateMediaSession();
      VM.toast('Не удалось воспроизвести: ' + (e && e.message ? e.message : 'ошибка аудио'), true);
      emit();
    }
  }

  VM.toggleLyrics = async () => {
    const track = player.current;
    if (!track) { VM.toast('Сначала выберите трек', true); return; }
    if (player.lyricsOpen) {
      player.lyricsOpen = false;
      emit();
      return;
    }
    player.lyricsOpen = true;
    emit();
    if (player.lyricsTrackId === track.id && (player.lyricsText || player.lyricsError)) return;

    player.lyricsTrackId = track.id;
    player.lyricsText = '';
    player.lyricsError = '';
    player.lyricsLoading = true;
    emit();
    try {
      const query = encodeURIComponent((track.artist || '') + ' ' + (track.title || ''));
      const results = await fetchJson('https://lrclib.net/api/search?q=' + query, 15000);
      if (player.current !== track) return;
      const normalize = (value) => String(value || '').toLowerCase()
        .replace(/\(.*?\)|\[.*?\]/g, '').replace(/[^a-zа-я0-9 ]/gi, '').trim();
      const wantedTitle = normalize(track.title);
      const wantedArtist = normalize(track.artist);
      const ranked = (Array.isArray(results) ? results : [])
        .filter((row) => row && (row.syncedLyrics || row.plainLyrics))
        .sort((a, b) => {
          const score = (row) => (normalize(row.trackName) === wantedTitle ? 2 : 0)
            + (normalize(row.artistName) === wantedArtist ? 2 : 0)
            + (row.syncedLyrics ? 1 : 0);
          return score(b) - score(a);
        });
      const result = ranked[0];
      const raw = result && (result.syncedLyrics || result.plainLyrics);
      if (!raw) throw new Error('Текст песни не найден');
      player.lyricsText = String(raw).split(/\r?\n/).map((line) => line
        .replace(/^\[(?:\d{1,2}:)?\d{1,2}:\d{2}(?:[.:]\d{1,3})?\]/, '')
        .trim()).filter(Boolean).join('\n');
    } catch (error) {
      player.lyricsError = error && error.message === 'Текст песни не найден'
        ? error.message : 'Не удалось загрузить текст. Проверьте подключение к интернету.';
    } finally {
      if (player.current === track) {
        player.lyricsLoading = false;
        emit();
      }
    }
  };

  VM.removeLocalTrackFromPlayer = (trackId) => {
    const queueIndex = player.queue.findIndex((track) => track && track.id === trackId);
    if (queueIndex < 0) return;
    const wasCurrent = !!(player.current && player.current.id === trackId);
    if (wasCurrent) {
      const audio = VM.getAudio();
      try { audio.pause(); audio.removeAttribute('src'); audio.load(); } catch (_) {}
      if (audio === localAudioEl) activeAudioEl = audioEl || (audioEl = document.getElementById('audio'));
      player.current = null;
      activeAudioTrack = null;
      player.playing = false;
      player.loading = false;
      player.currentTime = 0;
      player.duration = 0;
    }
    player.queue = player.queue.filter((track) => !track || track.id !== trackId);
    if (wasCurrent) {
      player.index = player.queue.length ? Math.min(queueIndex, player.queue.length - 1) : -1;
    } else if (queueIndex < player.index) {
      player.index -= 1;
    }
    updateMediaSession();
    emit();
  };

  VM.playQueue = (tracks, index = 0) => {
    const list = (tracks || []).filter(Boolean);
    if (!list.length) { VM.toast('Список треков пуст', true); return; }
    player.queue = list;
    player.index = -1;
    playIndex(VM.clamp(index, 0, list.length - 1));
  };

  VM.playSingle = (track) => VM.playQueue([track], 0);

  async function playActiveAudio() {
    const a = VM.getAudio();
    const track = player.current;
    // The selected track can change before its URL is ready. Never restart an
    // older source just because the audio element is shared by the new track.
    if (!a || !track || activeAudioTrack !== track) return;
    if (a === localAudioEl && eqContext && eqContext.state === 'suspended') {
      try { await eqContext.resume(); } catch (_) {}
    }
    // Re-check both source ownership and selection after the asynchronous resume.
    if (VM.getAudio() !== a || player.current !== track || activeAudioTrack !== track) return;
    try { await a.play(); } catch (_) { VM.toast('Ошибка воспроизведения', true); }
  }

  VM.togglePlay = async () => {
    const a = VM.getAudio();
    if (!player.current) {
      if (player.queue.length) playIndex(Math.max(0, player.index));
      return;
    }
    if (!a.src) { playIndex(Math.max(0, player.index)); return; }
    if (a.paused) { await playActiveAudio(); } else { a.pause(); }
  };

  VM.next = () => {
    if (!player.queue.length) return;
    if (!player.shuffle && player.repeat === 'off' && player.index >= player.queue.length - 1) {
      const a = VM.getAudio();
      try { a.pause(); } catch (_) {}
      return;
    }
    playIndex(pickNextIndex(1));
  };

  VM.prev = () => {
    if (!player.queue.length) return;
    const a = VM.getAudio();
    if (a.currentTime > 3) {
      try { a.currentTime = 0; } catch (_) {}
      updateProgressDom();
      return;
    }
    playIndex(pickNextIndex(-1));
  };

  VM.toggleShuffle = () => { player.shuffle = !player.shuffle; emit(); };
  VM.cycleRepeat = () => {
    player.repeat = player.repeat === 'all' ? 'one' : (player.repeat === 'one' ? 'off' : 'all');
    emit();
  };
  VM.cycleSpeed = () => {
    const a = VM.getAudio();
    const steps = [1, 1.25, 1.5, 0.75];
    const idx = steps.indexOf(player.speed);
    player.speed = steps[(idx + 1) % steps.length];
    try { a.playbackRate = player.speed; } catch (_) {}
    VM.toast('Скорость: ' + player.speed + '×');
    emit();
  };
  VM.seekToFraction = (f) => {
    const a = VM.getAudio();
    if (isFinite(a.duration) && a.duration > 0) {
      try { a.currentTime = VM.clamp(f, 0, 1) * a.duration; } catch (_) {}
    }
  };
  VM.seekBy = (delta) => {
    const a = VM.getAudio();
    if (isFinite(a.duration) && a.duration > 0) {
      try { a.currentTime = VM.clamp((a.currentTime || 0) + delta, 0, a.duration); } catch (_) {}
    }
  };
  VM.setVolume = (v) => {
    player.volume = VM.clamp(Number(v) || 0, 0, 1);
    player.muted = player.volume === 0;
    const a = VM.getAudio();
    a.volume = player.volume; a.muted = player.muted;
    const other = a === localAudioEl ? audioEl : localAudioEl;
    if (other) { other.volume = player.volume; other.muted = player.muted; }
  };

  VM.shareTrackPayload = () => {
    const cur = player.current;
    if (!cur) return null;
    return {
      title: cur.title || '', artist: cur.artist || '',
      url: cur.streamUrl || cur.webpageUrl || '',
      stream: cur.streamUrl || '',
      artwork: cur.artworkUrl || '',
      source: cur.source || 'VibeMusic',
      page: cur.webpageUrl || '',
    };
  };

  VM.buildSharedTrack = (msg) => {
    let p = {};
    try { p = JSON.parse(msg.payloadJson || '{}') || {}; } catch (_) {}
    const title = p.title || msg.body || 'Трек из чата';
    const artist = p.artist || '';
    const stream = (typeof p.stream === 'string' && /^https?:\/\//i.test(p.stream)) ? p.stream : '';
    const url = (typeof p.url === 'string' && /^https?:\/\//i.test(p.url)) ? p.url : '';
    const direct = stream || (audioDirectUrl(url) ? url : '');
    return {
      id: 'chat:' + msg.id, title, artist,
      album: 'Поделились в чате',
      artworkUrl: (typeof p.artwork === 'string' && /^https?:/i.test(p.artwork)) ? p.artwork : '',
      streamUrl: direct,
      durationMs: 30000,
      source: p.source || 'Из чата VibeMusic',
      webpageUrl: (typeof p.page === 'string' ? p.page : '') || (direct ? '' : url),
      isPreview: !stream,
    };
  };

  VM.initPlayer = () => {
    if (initDone) return;
    initDone = true;
    audioEl = document.getElementById('audio');
    localAudioEl = document.getElementById('audio-local');
    activeAudioEl = audioEl;
    [audioEl, localAudioEl].filter(Boolean).forEach((a) => {
      a.volume = player.volume;
      a.addEventListener('timeupdate', () => {
        if (a !== VM.getAudio()) return;
        updateProgressDom();
        const now = Date.now();
        if (now - lastPosUpdate > 900) { lastPosUpdate = now; setMediaPosition(); }
      });
      a.addEventListener('loadedmetadata', () => { if (a === VM.getAudio()) { updateProgressDom(); setMediaPosition(); } });
      a.addEventListener('durationchange', () => { if (a === VM.getAudio()) updateProgressDom(); });
      a.addEventListener('play', () => {
        if (a !== VM.getAudio()) return;
        player.playing = true; updateMediaSession(); emit();
      });
      a.addEventListener('playing', () => {
        if (a !== VM.getAudio()) return;
        if (typeof VM.onTrackPlay === 'function' && player.current &&
            player.activeTrackId === player.current.id && activeAudioTrack === player.current) {
          VM.onTrackPlay(player.current);
        }
      });
      a.addEventListener('pause', () => {
        if (a !== VM.getAudio()) return;
        player.playing = false; updateMediaSession(); setMediaPosition(); emit();
      });
      a.addEventListener('ended', () => {
        if (a !== VM.getAudio()) return;
        // Natural end only; manual Next remains a separate action.
        if (VM.state.sleepMinutes === -1) {
          VM.state.sleepMinutes = 0; VM.state.sleepTimeout = null; player.playing = false;
          updateMediaSession(); VM.toast('Таймер сна: остановлено в конце трека'); emit(); return;
        }
        if (player.repeat === 'one') {
          try { a.currentTime = 0; } catch (_) {}
          // Reuse the resume-safe path so a suspended local EQ context cannot
          // silence repeat-one playback after the app returns from background.
          playActiveAudio();
          return;
        }
        if (!player.queue.length) return;
        if (player.repeat === 'off' && !player.shuffle && player.index >= player.queue.length - 1) {
          player.playing = false; updateMediaSession(); emit(); return;
        }
        playIndex(pickNextIndex(1));
      });
      a.addEventListener('error', () => {
        if (a !== VM.getAudio() || !a.src) return;
        player.playing = false; updateMediaSession();
        VM.toast('Не удалось воспроизвести аудио (источник недоступен)', true); emit();
      });
    });

    if ('mediaSession' in navigator) {
      const ms = navigator.mediaSession;
      const handlers = {
        play: () => { playActiveAudio(); },
        pause: () => { VM.getAudio().pause(); },
        stop: () => { const current = VM.getAudio(); current.pause(); try { current.currentTime = 0; } catch (_) {} },
        previoustrack: () => VM.prev(),
        nexttrack: () => VM.next(),
        seekbackward: (d) => VM.seekBy(-((d && d.seekOffset) || 10)),
        seekforward: (d) => VM.seekBy((d && d.seekOffset) || 10),
        seekto: (d) => { if (d && typeof d.seekTime === 'number') { try { VM.getAudio().currentTime = d.seekTime; } catch (_) {} } },
      };
      for (const [name, fn] of Object.entries(handlers)) {
        try { ms.setActionHandler(name, fn); } catch (_) {}
      }
    }
  };
})();
