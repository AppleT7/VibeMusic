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
      // Keep Apple, All, and Yandex charts usable if the discovery endpoint is unavailable or geo-blocked.
      if (platform !== 'apple' && platform !== 'all' && platform !== 'yandex') throw error;
      const code = platform === 'yandex' ? 'ru' : region.code;
      const fallbackSource = platform === 'yandex' ? 'Чарт РФ · резерв' : 'iTunes Charts · резерв';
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
          const rawImId = String(entry.id && entry.id.attributes && entry.id.attributes['im:id'] || '').trim();
          const hasStableId = /^[1-9][0-9]*$/.test(rawImId);
          const fallbackKey = hasStableId ? rawImId : ('row-' + index);
          return {
            id: 'chart-fallback:' + fallbackKey, rank: index + 1, title, artist, artworkUrl: upsampleArt(art),
            streamUrl: preview, durationMs: 30000, source: fallbackSource,
            webpageUrl: page, isPreview: true,
            provider: hasStableId ? 'itunes' : '',
            providerTrackId: hasStableId ? rawImId : '',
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
    sleepFadeFactor: 1,
    lyricsOpen: false, lyricsLoading: false, lyricsText: '', lyricsError: '', lyricsTrackId: '',
    lyricsTranslatedText: '', lyricsTranslationOpen: false, lyricsTranslating: false, lyricsTranslationError: '',
    queueOpen: false,
    audioFxMode: 'normal',
    crossfadeSec: (() => {
      try {
        const v = Number(localStorage.getItem('vm_crossfade_sec') || '0');
        return [0, 2, 4, 6].includes(v) ? v : 0;
      } catch (_) { return 0; }
    })(),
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
  const RESOLVE_CACHE_MAX = 64;
  function setResolveCache(key, value) {
    if (!key || !value) return;
    if (resolveCache.has(key)) resolveCache.delete(key);
    resolveCache.set(key, value);
    while (resolveCache.size > RESOLVE_CACHE_MAX) {
      const oldestKey = resolveCache.keys().next().value;
      resolveCache.delete(oldestKey);
    }
  }
  function inferAudioExtension(contentType, url) {
    const ct = String(contentType || '').toLowerCase();
    const u = String(url || '').toLowerCase();
    if (/audio\/flac|x-flac/.test(ct) || /\.flac(\?|$)/.test(u)) return 'flac';
    if (/audio\/wav|x-wav|wave/.test(ct) || /\.wav(\?|$)/.test(u)) return 'wav';
    if (/audio\/opus/.test(ct) || /\.opus(\?|$)/.test(u)) return 'opus';
    if (/audio\/ogg|vorbis/.test(ct) || /\.ogg(\?|$)/.test(u)) return 'ogg';
    if (/audio\/webm/.test(ct) || /\.webm(\?|$)/.test(u)) return 'webm';
    if (/audio\/aac/.test(ct) || /\.aac(\?|$)/.test(u)) return 'aac';
    if (/audio\/mpeg|mp3/.test(ct) || /\.mp3(\?|$)/.test(u)) return 'mp3';
    if (/audio\/mp4|audio\/x-m4a|m4a/.test(ct) || /\.m4a(\?|$)/.test(u)) return 'm4a';
    return 'm4a';
  }
  let hlsAbortController = null;
  let activeObjectUrl = '';
  let audioEl = null;
  let localAudioEl = null;
  let activeAudioEl = null;
  let activeAudioTrack = null;
  let eqContext = null;
  let eqSource = null;
  let eqFilters = [];
  let eqAnalyser = null;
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
      eqAnalyser = eqContext.createAnalyser();
      eqAnalyser.fftSize = 256;
      eqAnalyser.smoothingTimeConstant = 0.82;
      previous.connect(eqAnalyser);
      eqAnalyser.connect(eqContext.destination);
      applyEqFilters(); return true;
    } catch (_) {
      // If graph construction fails after creating the source node, reconnect it
      // directly so the local file remains audible without EQ.
      try { if (eqSource && eqContext) { eqSource.disconnect(); eqSource.connect(eqContext.destination); } } catch (_) {}
      eqFailed = true; eqFilters = []; eqAnalyser = null; return false;
    }
  }
  VM.getVisualizerSpectrum = () => {
    if (!eqAnalyser || VM.getAudio() !== localAudioEl || !player.playing) return null;
    const values = new Uint8Array(eqAnalyser.frequencyBinCount);
    eqAnalyser.getByteFrequencyData(values);
    return values;
  };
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

  function isEncryptedHlsUrl(url) {
    return /\/(cbcs|cenc|fairplay|widevine|playready)\//i.test(String(url || ''));
  }
  VM.isEncryptedHlsUrl = isEncryptedHlsUrl;

  function isPreviewStreamUrl(url) {
    return /audio-ssl\.itunes\.apple\.com|\/preview\//i.test(String(url || ''));
  }
  VM.isPreviewStreamUrl = isPreviewStreamUrl;

  function isHlsUrl(url) {
    return /^https?:\/\//i.test(String(url || '')) && /\.m3u8(\?|$)/i.test(String(url || ''));
  }
  VM.isHlsUrl = isHlsUrl;

  function resolvePlaylistUrl(ref, baseUrl) {
    const trimmed = String(ref || '').trim();
    if (!trimmed) return '';
    try { return new URL(trimmed, baseUrl).href; } catch (_) { return trimmed; }
  }

  function parseHlsPlaylist(text, baseUrl) {
    const lines = String(text || '').split(/\r?\n/);
    let initUrl = '';
    let encrypted = false;
    const segments = [];
    for (const rawLine of lines) {
      const line = rawLine.trim();
      if (!line) continue;
      if (line.startsWith('#EXT-X-KEY:')) {
        if (!/METHOD=NONE/i.test(line)) encrypted = true;
        continue;
      }
      if (line.startsWith('#EXT-X-MAP:')) {
        const uriMatch = line.match(/URI="([^"]+)"/i);
        if (uriMatch && uriMatch[1]) initUrl = resolvePlaylistUrl(uriMatch[1], baseUrl);
        continue;
      }
      if (line.startsWith('#')) continue;
      segments.push(resolvePlaylistUrl(line, baseUrl));
    }
    return { initUrl, encrypted, segments };
  }
  VM.parseHlsPlaylist = parseHlsPlaylist;

  function clearActiveHls() {
    if (hlsAbortController) {
      try { hlsAbortController.abort(); } catch (_) {}
      hlsAbortController = null;
    }
    if (activeObjectUrl) {
      try { URL.revokeObjectURL(activeObjectUrl); } catch (_) {}
      activeObjectUrl = '';
    }
  }

  async function fetchArrayBuffer(url, signal) {
    const resp = await fetch(url, { signal });
    if (!resp.ok) throw new Error('HTTP ' + resp.status);
    return resp.arrayBuffer();
  }

  function waitUpdateEnd(sourceBuffer) {
    return new Promise((resolve, reject) => {
      if (!sourceBuffer.updating) { resolve(); return; }
      const onEnd = () => { cleanup(); resolve(); };
      const onErr = (e) => { cleanup(); reject(e); };
      const cleanup = () => {
        sourceBuffer.removeEventListener('updateend', onEnd);
        sourceBuffer.removeEventListener('error', onErr);
      };
      sourceBuffer.addEventListener('updateend', onEnd);
      sourceBuffer.addEventListener('error', onErr);
    });
  }

  async function fetchHlsAudioBlob(hlsUrl, signal, onProgress) {
    const resp = await fetch(hlsUrl, { signal });
    if (!resp.ok) throw new Error('HTTP ' + resp.status);
    const playlistText = await resp.text();
    const parsed = parseHlsPlaylist(playlistText, hlsUrl);
    if (parsed.encrypted) throw new Error('Защищённый поток недоступен в браузере');
    if (!parsed.segments.length) throw new Error('Пустой аудиопоток');
    const isFmp4 = !!parsed.initUrl || /\.m4s(\?|$)|\.mp4(\?|$)/i.test(parsed.segments[0]);
    const mime = isFmp4 ? 'audio/mp4' : 'audio/mpeg';
    const ext = isFmp4 ? 'm4a' : 'mp3';
    const total = (parsed.initUrl ? 1 : 0) + parsed.segments.length;
    let done = 0;
    const buffers = [];
    if (parsed.initUrl) {
      buffers.push(await fetchArrayBuffer(parsed.initUrl, signal));
      done += 1;
      if (typeof onProgress === 'function') onProgress(done, total);
    }
    const segBuffers = new Array(parsed.segments.length);
    const batchSize = 4;
    for (let i = 0; i < parsed.segments.length; i += batchSize) {
      if (signal && signal.aborted) throw Object.assign(new Error('Aborted'), { name: 'AbortError' });
      const end = Math.min(parsed.segments.length, i + batchSize);
      const batch = [];
      for (let j = i; j < end; j += 1) {
        const idx = j;
        batch.push(fetchArrayBuffer(parsed.segments[idx], signal).then((buf) => {
          segBuffers[idx] = buf;
          done += 1;
          if (typeof onProgress === 'function') onProgress(done, total);
        }));
      }
      await Promise.all(batch);
    }
    for (const buf of segBuffers) buffers.push(buf);
    const blob = new Blob(buffers, { type: mime });
    return { blob, mime, ext };
  }
  VM.fetchHlsAudioBlob = fetchHlsAudioBlob;

  async function attachHlsBlob(el, hlsUrl, signal) {
    const assembled = await fetchHlsAudioBlob(hlsUrl, signal);
    if (signal && signal.aborted) throw Object.assign(new Error('Aborted'), { name: 'AbortError' });
    const blobUrl = URL.createObjectURL(assembled.blob);
    activeObjectUrl = blobUrl;
    el.src = blobUrl;
    el.load();
  }

  async function attachHlsAudio(el, hlsUrl, signal) {
    // Only use native HLS on platforms without MediaSource (e.g. iOS Safari).
    // Android Chrome / Samsung Internet report canPlayType('application/vnd.apple.mpegurl') === 'maybe'
    // which can silently fail or truncate streams.
    if (typeof window.MediaSource === 'undefined' &&
        typeof el.canPlayType === 'function' &&
        el.canPlayType('application/vnd.apple.mpegurl')) {
      el.src = hlsUrl;
      el.load();
      return;
    }
    const resp = await fetch(hlsUrl, { signal });
    if (!resp.ok) throw new Error('HTTP ' + resp.status);
    const playlistText = await resp.text();
    const parsed = parseHlsPlaylist(playlistText, hlsUrl);
    if (parsed.encrypted) throw new Error('Защищённый поток недоступен в браузере');
    if (!parsed.segments.length) throw new Error('Пустой аудиопоток');
    const isFmp4 = !!parsed.initUrl || /\.m4s(\?|$)|\.mp4(\?|$)/i.test(parsed.segments[0]);
    const mime = isFmp4 ? 'audio/mp4; codecs="mp4a.40.2"' : 'audio/mpeg';

    if (typeof window.MediaSource !== 'undefined' && window.MediaSource.isTypeSupported(mime)) {
      try {
        const ms = new window.MediaSource();
        const objUrl = URL.createObjectURL(ms);
        activeObjectUrl = objUrl;
        el.src = objUrl;
        await new Promise((resolve, reject) => {
          const onAbort = () => reject(Object.assign(new Error('Aborted'), { name: 'AbortError' }));
          if (signal && signal.aborted) { onAbort(); return; }
          if (signal) signal.addEventListener('abort', onAbort, { once: true });
          ms.addEventListener('sourceopen', async () => {
            try {
              if (signal && signal.aborted) { onAbort(); return; }
              const sb = ms.addSourceBuffer(mime);
              if (parsed.initUrl) {
                const initBuf = await fetchArrayBuffer(parsed.initUrl, signal);
                if (signal && signal.aborted) { onAbort(); return; }
                await waitUpdateEnd(sb);
                sb.appendBuffer(initBuf);
                await waitUpdateEnd(sb);
              }
              const firstBuf = await fetchArrayBuffer(parsed.segments[0], signal);
              if (signal && signal.aborted) { onAbort(); return; }
              await waitUpdateEnd(sb);
              sb.appendBuffer(firstBuf);
              await waitUpdateEnd(sb);
              if (signal) signal.removeEventListener('abort', onAbort);
              resolve();
              // Stream remaining segments in background
              for (let i = 1; i < parsed.segments.length; i += 1) {
                if (signal && signal.aborted) return;
                const segBuf = await fetchArrayBuffer(parsed.segments[i], signal);
                if (signal && signal.aborted) return;
                try {
                  await waitUpdateEnd(sb);
                  sb.appendBuffer(segBuf);
                  await waitUpdateEnd(sb);
                } catch (appendErr) {
                  if (appendErr && appendErr.name === 'QuotaExceededError') break;
                  return;
                }
              }
              if (ms.readyState === 'open') {
                try { ms.endOfStream(); } catch (_) {}
              }
            } catch (err) {
              if (signal) signal.removeEventListener('abort', onAbort);
              if (ms.readyState === 'open') {
                try { ms.endOfStream(); } catch (_) {}
              }
              reject(err);
            }
          }, { once: true });
        });
        return;
      } catch (mseErr) {
        if (mseErr && mseErr.name === 'AbortError') throw mseErr;
        if (activeObjectUrl) {
          try { URL.revokeObjectURL(activeObjectUrl); } catch (_) {}
          activeObjectUrl = '';
        }
      }
    }

    // Fallback when MSE is unavailable or fails: concatenate segments into one full-track Blob URL.
    await attachHlsBlob(el, hlsUrl, signal);
  }

  function streamNormTokens(raw) {
    return String(raw || '')
      .toLowerCase()
      .replace(/\([^)]*\)|\[[^\]]*\]/g, ' ')
      .replace(/[^\p{L}\p{N}]+/gu, ' ')
      .split(/\s+/)
      .filter((t) => t.length >= 2);
  }

  function scoreStreamMatch(target, candidate) {
    const tTitle = new Set(streamNormTokens(target.title));
    const cTitle = streamNormTokens(candidate.title);
    const tArtist = new Set(streamNormTokens(target.artist));
    const cArtist = streamNormTokens(candidate.artist);
    let titleHits = 0;
    let artistInTitleHits = 0;
    for (const tok of cTitle) {
      if (tTitle.has(tok)) titleHits += 1;
      else if (tArtist.has(tok)) artistInTitleHits += 1;
    }
    let artistHits = 0;
    for (const tok of cArtist) if (tArtist.has(tok)) artistHits += 1;
    if (titleHits === 0) return -1;
    return titleHits * 10 + artistHits * 7 + artistInTitleHits * 6 - Math.min(4, Math.abs(cTitle.length - tTitle.size));
  }

  async function findMatchingItunesPreview(track) {
    const q = [track.artist, track.title].filter(Boolean).join(' ').trim();
    if (!q || typeof VM.searchItunes !== 'function') return '';
    try {
      const list = await VM.searchItunes(q);
      const ranked = (Array.isArray(list) ? list : [])
        .map((item) => ({ item, score: scoreStreamMatch(track, item) }))
        .filter((entry) => entry.score >= 17 && entry.item.streamUrl)
        .sort((a, b) => b.score - a.score);
      if (ranked[0]) {
        track.isPreview = true;
        if (!track.artworkUrl && ranked[0].item.artworkUrl) track.artworkUrl = ranked[0].item.artworkUrl;
        return ranked[0].item.streamUrl;
      }
    } catch (_) {}
    return '';
  }

  function cleanLookupPart(raw) {
    return String(raw || '')
      .replace(/\([^)]*\)|\[[^\]]*\]/g, ' ')
      .replace(/\s+\b(?:feat\.?|ft\.?|featuring)\b.*$/i, ' ')
      .replace(/\s+/g, ' ')
      .trim();
  }

  async function searchSoundCloudCandidates(query) {
    const data = await discoveryRequest({
      action: 'search',
      query,
      provider: 'soundcloud',
    });
    return Array.isArray(data && data.results) ? data.results : [];
  }

  async function pickSoundCloudStreamFromList(track, list) {
    const ranked = list
      .filter((item) => {
        if (!item || item.provider !== 'soundcloud' || !item.providerTrackId) return false;
        const dur = Number(item.durationMs || 0);
        if (dur > 0 && dur <= 35000) return false;
        return true;
      })
      .map((item) => ({ item, score: scoreStreamMatch(track, item) }))
      .filter((entry) => entry.score >= 10)
      .sort((a, b) => b.score - a.score);
    const progressiveMatch = ranked.find((e) => {
      const u = String(e.item.streamUrl || '');
      return u.startsWith('https://') && !isEncryptedHlsUrl(u) && !isHlsUrl(u) && !isPreviewStreamUrl(u);
    });
    if (progressiveMatch) {
      track.isPreview = false;
      if (progressiveMatch.item.durationMs) track.durationMs = Number(progressiveMatch.item.durationMs);
      if (!track.artworkUrl && progressiveMatch.item.artworkUrl) track.artworkUrl = progressiveMatch.item.artworkUrl;
      return progressiveMatch.item.streamUrl;
    }
    for (const entry of ranked.slice(0, 6)) {
      const candidateUrl = String(entry.item.streamUrl || '');
      if (candidateUrl.startsWith('https://') && !isEncryptedHlsUrl(candidateUrl) && !isPreviewStreamUrl(candidateUrl)) {
        track.isPreview = false;
        if (entry.item.durationMs) track.durationMs = Number(entry.item.durationMs);
        if (!track.artworkUrl && entry.item.artworkUrl) track.artworkUrl = entry.item.artworkUrl;
        return candidateUrl;
      }
      if (candidateUrl && isEncryptedHlsUrl(candidateUrl)) continue;
      try {
        const resolved = await discoveryRequest({
          action: 'resolve',
          provider: 'soundcloud',
          trackId: String(entry.item.providerTrackId),
        });
        const rUrl = String(resolved && resolved.streamUrl || '');
        if (rUrl.startsWith('https://') && !isEncryptedHlsUrl(rUrl) && !isPreviewStreamUrl(rUrl)) {
          track.isPreview = false;
          if (resolved.durationMs) track.durationMs = Number(resolved.durationMs);
          if (!track.artworkUrl && resolved.artworkUrl) track.artworkUrl = resolved.artworkUrl;
          return rUrl;
        }
      } catch (_) {}
    }
    return '';
  }

  async function findMatchingSoundCloudStream(track) {
    const primaryQuery = [track.artist, track.title].filter(Boolean).join(' ').trim();
    if (!primaryQuery) return '';
    try {
      const primaryList = await searchSoundCloudCandidates(primaryQuery);
      const match = await pickSoundCloudStreamFromList(track, primaryList);
      if (match) return match;
    } catch (_) {}
    const cleanArtist = cleanLookupPart(track.artist).split(/\s*(?:,|&|\s+[xXхХ×]\s+)\s*/)[0] || '';
    const cleanTitle = cleanLookupPart(track.title);
    const secondaryQuery = [cleanArtist, cleanTitle].filter(Boolean).join(' ').trim();
    if (secondaryQuery && secondaryQuery.toLowerCase() !== primaryQuery.toLowerCase()) {
      try {
        const secondaryList = await searchSoundCloudCandidates(secondaryQuery);
        const match = await pickSoundCloudStreamFromList(track, secondaryList);
        if (match) return match;
      } catch (_) {}
    }
    return '';
  }

  VM.resolveStream = async (track) => {
    const existingPreview = (track.streamUrl && (track.isPreview || isPreviewStreamUrl(track.streamUrl)))
      ? track.streamUrl : '';
    if (track.streamUrl && !track.isPreview && !isPreviewStreamUrl(track.streamUrl) && !isEncryptedHlsUrl(track.streamUrl)) {
      return track.streamUrl;
    }
    const key = track.id || (track.title + '|' + track.artist);
    const cached = resolveCache.get(key);
    if (cached && !isEncryptedHlsUrl(cached) && !isPreviewStreamUrl(cached)) {
      track.streamUrl = cached;
      track.isPreview = false;
      return cached;
    }
    if (track.provider === 'soundcloud' && track.providerTrackId) {
      try {
        const data = await discoveryRequest({
          action: 'resolve', provider: 'soundcloud', trackId: String(track.providerTrackId),
        });
        const rUrl = String(data && data.streamUrl || '');
        if (rUrl.startsWith('https://') && !isEncryptedHlsUrl(rUrl) && !isPreviewStreamUrl(rUrl)) {
          track.streamUrl = rUrl;
          track.isPreview = false;
          track.title = data.title || track.title;
          track.artist = data.artist || track.artist;
          track.durationMs = Number(data.durationMs || track.durationMs || 0);
          track.webpageUrl = data.webpageUrl || track.webpageUrl;
          track.artworkUrl = data.artworkUrl || track.artworkUrl;
          track.canDownload = data.canDownload === true;
          track.downloadUrl = data.canDownload === true ? (data.downloadUrl || '') : '';
          setResolveCache(key, track.streamUrl);
          return track.streamUrl;
        }
      } catch (_) {
        // Older deployed edge functions return HTTP 400 "Неизвестное действие" for action:"resolve".
        // Fall through to search-based SoundCloud stream lookup below.
      }
    }
    // Always try to upgrade non-direct tracks, previews (iTunes), YouTube, chart entries,
    // and encrypted /cbcs/ streams to a full unencrypted SoundCloud stream.
    const matchedStream = await findMatchingSoundCloudStream(track);
    if (matchedStream) {
      track.streamUrl = matchedStream;
      track.isPreview = false;
      setResolveCache(key, matchedStream);
      return matchedStream;
    }
    if (existingPreview) {
      track.isPreview = true;
      return existingPreview;
    }
    const previewUrl = await findMatchingItunesPreview(track);
    if (previewUrl) {
      track.streamUrl = previewUrl;
      track.isPreview = true;
      setResolveCache(key, previewUrl);
      return previewUrl;
    }
    throw new Error('Для этого трека не найден прямой аудиопоток. Попробуйте другой вариант в поиске.');
  };

  function sanitizeFilename(name) {
    return String(name || 'track')
      .replace(/[\\/:*?"<>|\u0000-\u001f]+/g, '_')
      .replace(/\s+/g, ' ')
      .trim()
      .slice(0, 90) || 'track';
  }

  VM.downloadTrackBlob = async (track, onProgress) => {
    if (!track) throw new Error('Трек не выбран');
    const baseName = sanitizeFilename([track.artist, track.title].filter(Boolean).join(' - '));
    const currentUrl = String(track.streamUrl || '');
    if (currentUrl.startsWith('blob:')) {
      const resp = await fetch(currentUrl);
      if (!resp.ok) throw new Error('Не удалось прочитать локальный файл');
      const blob = await resp.blob();
      const ext = inferAudioExtension(blob.type, track.name || track.title || '');
      return { blob, ext, filename: baseName + '.' + ext, durationMs: Number(track.durationMs || 0) };
    }
    const resolvedUrl = await VM.resolveStream(track);
    if (isHlsUrl(resolvedUrl)) {
      const assembled = await fetchHlsAudioBlob(resolvedUrl, undefined, onProgress);
      return {
        blob: assembled.blob,
        ext: assembled.ext,
        filename: baseName + '.' + assembled.ext,
        durationMs: Number(track.durationMs || 0),
      };
    }
    const resp = await fetch(resolvedUrl);
    if (!resp.ok) throw new Error('HTTP ' + resp.status);
    const blob = await resp.blob();
    const ct = String(blob.type || (resp.headers && resp.headers.get && resp.headers.get('content-type')) || '');
    const ext = inferAudioExtension(ct, resolvedUrl);
    return {
      blob,
      ext,
      filename: baseName + '.' + ext,
      durationMs: Number(track.durationMs || 0),
    };
  };

  VM.triggerBrowserDownload = (blob, filename) => {
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = filename || 'track.m4a';
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    setTimeout(() => { try { URL.revokeObjectURL(url); } catch (_) {} }, 1500);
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
        const visualizerEnabled = !!(VM.state && VM.state.theme && VM.state.theme.visualizer !== 'OFF');
        if ((player.eqEnabled || visualizerEnabled) && !ensureLocalEqGraph() && player.eqEnabled) player.eqEnabled = false;
        // Once a MediaElementSource is created, the element remains routed
        // through its AudioContext even with flat EQ gains. Resume that graph
        // on every local playback to avoid silence after background suspension.
        if (eqContext && eqContext.state === 'suspended') { try { await eqContext.resume(); } catch (_) {} }
        // A newer selection may have started while resume() was pending.
        if (player.current !== track || player.selectionAttempt !== selectionAttempt || VM.getAudio() !== a) return;
        if (eqSource) applyEqFilters();
      }
      clearActiveHls();
      a.volume = player.volume; a.muted = player.muted; a.playbackRate = player.speed;
      activeAudioTrack = track;
      if (isHlsUrl(url)) {
        hlsAbortController = typeof AbortController !== 'undefined' ? new AbortController() : null;
        await attachHlsAudio(a, url, hlsAbortController ? hlsAbortController.signal : undefined);
      } else {
        a.src = url;
        a.load();
      }
      if (player.playAttempt !== playAttempt) return;
      player.playing = true;
      updateMediaSession();
      VM.syncNowPlaying(track.title, track.artist);
      emit();
      await a.play();
    } catch (e) {
      if (player.playAttempt !== playAttempt || (e && e.name === 'AbortError')) return;
      // First retry HLS by assembling full-track Blob URL before falling back to 30s iTunes preview.
      if (isHlsUrl(url) && !(e && e.name === 'NotAllowedError')) {
        try {
          clearActiveHls();
          hlsAbortController = typeof AbortController !== 'undefined' ? new AbortController() : null;
          await attachHlsBlob(a, url, hlsAbortController ? hlsAbortController.signal : undefined);
          if (player.playAttempt === playAttempt) {
            player.playing = true;
            updateMediaSession();
            emit();
            await a.play();
            return;
          }
        } catch (_) {}
        const previewUrl = await findMatchingItunesPreview(track);
        if (previewUrl && player.playAttempt === playAttempt) {
          try {
            clearActiveHls();
            track.streamUrl = previewUrl;
            a.src = previewUrl;
            a.load();
            player.playing = true;
            updateMediaSession();
            emit();
            await a.play();
            return;
          } catch (_) {}
        }
      }
      player.playing = false;
      updateMediaSession();
      VM.toast('Не удалось воспроизвести: ' + (e && e.message ? e.message : 'ошибка аудио'), true);
      emit();
    }
  }

  // ---------- Multi-source lyrics (mirrors Android LyricsClient) ----------
  const LYRICS_NOT_FOUND = 'Текст песни не найден';
  const LYRICS_CACHE_MAX = 128;
  const LYRICS_STRONG_MATCH_SCORE = 150;
  const LYRICS_PLAUSIBLE_MATCH_SCORE = 60;

  const LYRICS_GENERIC_ARTISTS = new Set([
    'неизвестный исполнитель',
    'неизвестен',
    'unknown artist',
    'unknown',
    '<unknown>',
    'various artists',
    'v.a.',
    'va',
    'сборник',
    'разные исполнители',
  ]);

  const LYRICS_BRACKETED_REGEX = /[\(\[\{][^\)\]\}]*[\)\]\}]/g;
  const LYRICS_TOPIC_SUFFIX_REGEX = /\s*[-–—]\s*topic\s*$/i;
  const LYRICS_VEVO_SUFFIX_REGEX = /\s*vevo\s*$/i;
  const LYRICS_FEAT_CLAUSE_REGEX = /\s*\b(?:feat\.?|ft\.?|featuring|при\s+уч\.?)\b.*$/i;
  const LYRICS_PROD_CLAUSE_REGEX = /\s*\b(?:prod\.?(?:\s*by)?|produced\s+by)\b.*$/i;
  const LYRICS_TRAILING_NOISE_REGEX =
    /\s*[-–—]\s*(?:official\s*(?:music\s*)?(?:video|audio)|official|lyrics?|visualizer|audio|hd|hq)\s*$/i;
  const LYRICS_MULTI_SPACE_REGEX = /\s+/g;
  const LYRICS_DASH_SPLIT_REGEX = /\s+[-–—]\s+/;
  const LYRICS_ARTIST_SPLIT_REGEX = /\s*(?:,|&|\s+[xXхХ×]\s+)\s*/;
  const LYRICS_FEAT_SPLIT_REGEX = /\s+(?:feat\.?|ft\.?|featuring)\b.*$/i;
  const LYRICS_MATCH_STRIP_REGEX = /[^\p{L}\p{N}]+/gu;

  const CYRILLIC_TO_LATIN = {
    'а': 'a', 'б': 'b', 'в': 'v', 'г': 'g', 'д': 'd',
    'е': 'e', 'ё': 'yo', 'ж': 'zh', 'з': 'z', 'и': 'i',
    'й': 'y', 'к': 'k', 'л': 'l', 'м': 'm', 'н': 'n',
    'о': 'o', 'п': 'p', 'р': 'r', 'с': 's', 'т': 't',
    'у': 'u', 'ф': 'f', 'х': 'kh', 'ц': 'ts', 'ч': 'ch',
    'ш': 'sh', 'щ': 'shch', 'ъ': '', 'ы': 'y', 'ь': '',
    'э': 'e', 'ю': 'yu', 'я': 'ya',
    'і': 'i', 'ї': 'yi', 'є': 'ye', 'ґ': 'g',
  };

  function lyricsCleanString(value) {
    if (value === null || value === undefined) return '';
    const text = String(value).trim();
    return text.toLowerCase() === 'null' ? '' : text;
  }

  function lyricsTrimEdges(value) {
    return String(value || '').replace(/^[-–—|,;\s]+|[-–—|,;\s]+$/g, '');
  }

  function normalizeLyricsTitle(raw) {
    const trimmed = String(raw === null || raw === undefined ? '' : raw).trim();
    if (!trimmed) return '';
    let value = trimmed.replace(LYRICS_BRACKETED_REGEX, ' ');
    value = value.replace(LYRICS_FEAT_CLAUSE_REGEX, ' ');
    value = value.replace(LYRICS_PROD_CLAUSE_REGEX, ' ');
    value = value.replace(LYRICS_TOPIC_SUFFIX_REGEX, ' ');
    value = value.replace(LYRICS_TRAILING_NOISE_REGEX, ' ');
    value = value.replace(LYRICS_MULTI_SPACE_REGEX, ' ').trim();
    value = lyricsTrimEdges(value);
    return value || trimmed;
  }

  function normalizeLyricsArtist(raw) {
    const trimmed = String(raw === null || raw === undefined ? '' : raw).trim();
    if (!trimmed) return '';
    let value = trimmed.replace(LYRICS_BRACKETED_REGEX, ' ');
    value = value.replace(LYRICS_TOPIC_SUFFIX_REGEX, ' ');
    value = value.replace(LYRICS_VEVO_SUFFIX_REGEX, ' ');
    value = value.replace(LYRICS_FEAT_CLAUSE_REGEX, ' ');
    value = value.replace(LYRICS_PROD_CLAUSE_REGEX, ' ');
    value = value.replace(LYRICS_TRAILING_NOISE_REGEX, ' ');
    value = value.replace(LYRICS_MULTI_SPACE_REGEX, ' ').trim();
    return lyricsTrimEdges(value);
  }

  function isGenericLyricsArtist(raw) {
    const normalized = normalizeLyricsArtist(raw).toLowerCase();
    if (!normalized) return true;
    const rawLower = String(raw === null || raw === undefined ? '' : raw).trim().toLowerCase();
    return LYRICS_GENERIC_ARTISTS.has(normalized) || LYRICS_GENERIC_ARTISTS.has(rawLower);
  }

  function primaryLyricsArtist(rawArtist) {
    const cleaned = normalizeLyricsArtist(rawArtist);
    if (!cleaned) return '';
    const withoutFeat = cleaned.replace(LYRICS_FEAT_SPLIT_REGEX, '').trim();
    const source = withoutFeat || cleaned;
    const first = source.split(LYRICS_ARTIST_SPLIT_REGEX, 2)
      .map((part) => part.trim().replace(/^[-–—\s,;]+|[-–—\s,;]+$/g, ''))
      .find((part) => part);
    return first || cleaned;
  }

  function splitLyricsArtistTitle(title, artist) {
    const trimmedTitle = String(title === null || title === undefined ? '' : title).trim();
    const trimmedArtist = String(artist === null || artist === undefined ? '' : artist).trim();
    if (trimmedArtist && !isGenericLyricsArtist(trimmedArtist)) {
      return [trimmedTitle, trimmedArtist];
    }
    const match = trimmedTitle.match(LYRICS_DASH_SPLIT_REGEX);
    if (match && match.index !== undefined) {
      const left = trimmedTitle.slice(0, match.index).trim();
      const right = trimmedTitle.slice(match.index + match[0].length).trim();
      if (left && right && !isGenericLyricsArtist(left) && normalizeLyricsTitle(right)) {
        return [right, left];
      }
    }
    return [trimmedTitle, trimmedArtist];
  }

  function containsCyrillic(text) {
    return /[\u0400-\u04FF]/.test(String(text || ''));
  }

  function transliterateCyrillic(input) {
    if (!input) return input;
    let out = '';
    for (const ch of String(input)) {
      const lower = ch.toLowerCase();
      const mapped = CYRILLIC_TO_LATIN[lower];
      if (mapped === undefined) {
        out += ch;
      } else if (ch !== lower && mapped.length) {
        out += mapped.charAt(0).toUpperCase() + mapped.slice(1);
      } else {
        out += mapped;
      }
    }
    return out;
  }

  function resolveLyricsTrack(title, artist) {
    const [rawTitle, rawArtist] = splitLyricsArtistTitle(title, artist);
    const cleanTitle = normalizeLyricsTitle(rawTitle) ||
      String(title === null || title === undefined ? '' : title).trim();
    let cleanArtist = normalizeLyricsArtist(rawArtist);
    if (isGenericLyricsArtist(cleanArtist)) cleanArtist = '';
    const primary = cleanArtist ? primaryLyricsArtist(cleanArtist) : '';
    return {
      title: cleanTitle,
      artist: cleanArtist,
      primaryArtist: primary,
      titleTransliterated: containsCyrillic(cleanTitle) ? transliterateCyrillic(cleanTitle) : '',
      artistTransliterated: containsCyrillic(cleanArtist) ? transliterateCyrillic(cleanArtist) : '',
    };
  }

  function buildLyricsSearchQueries(track) {
    const out = new Set();
    const add = (...parts) => {
      const query = parts.map((part) => String(part || '').trim())
        .filter(Boolean)
        .join(' ')
        .replace(LYRICS_MULTI_SPACE_REGEX, ' ')
        .trim();
      if (query) out.add(query);
    };
    const artist = track.artist || '';
    const primary = track.primaryArtist || artist;
    const title = track.title || '';
    const trArtist = track.artistTransliterated || '';
    const trTitle = track.titleTransliterated || '';

    if (artist) add(artist, title);
    if (primary && primary.toLowerCase() !== artist.toLowerCase()) add(primary, title);
    if (trArtist || trTitle) {
      add(trArtist || artist, trTitle || title);
      const trPrimary = containsCyrillic(primary) ? transliterateCyrillic(primary) : primary;
      if (trPrimary && trPrimary.toLowerCase() !== trArtist.toLowerCase()) {
        add(trPrimary, trTitle || title);
      }
    }
    add(title);
    if (trTitle && trTitle.toLowerCase() !== title.toLowerCase()) add(trTitle);
    return Array.from(out);
  }

  function lyricsMatchKey(raw) {
    const transliterated = containsCyrillic(raw) ? transliterateCyrillic(raw) : String(raw || '');
    return transliterated.toLowerCase()
      .replace(LYRICS_MATCH_STRIP_REGEX, ' ')
      .replace(LYRICS_MULTI_SPACE_REGEX, ' ')
      .trim();
  }

  function lyricsMatchScore(candidateValue, targets, exact, contains, partial) {
    const candidate = lyricsMatchKey(candidateValue);
    if (!candidate) return 0;
    const keys = targets.map(lyricsMatchKey).filter(Boolean);
    if (!keys.length) return 0;
    if (keys.some((key) => key === candidate)) return exact;
    if (keys.some((key) => key.length >= 3 && candidate.length >= 3 &&
      (key.includes(candidate) || candidate.includes(key)))) {
      return contains;
    }
    const candidateTokens = new Set(candidate.split(' ').filter((token) => token.length >= 2));
    if (!candidateTokens.size) return 0;
    let bestOverlap = 0;
    for (const key of keys) {
      const targetTokens = new Set(key.split(' ').filter((token) => token.length >= 2));
      if (!targetTokens.size) continue;
      let overlap = 0;
      for (const token of candidateTokens) {
        if (targetTokens.has(token)) overlap++;
      }
      bestOverlap = Math.max(bestOverlap, Math.floor((overlap * 100) / targetTokens.size));
    }
    if (bestOverlap >= 60) return partial;
    if (bestOverlap > 0) return Math.trunc(partial / 2);
    return 0;
  }

  function lyricsHasSynced(candidate) {
    return !!(candidate && lyricsCleanString(candidate.syncedLyrics));
  }

  function lyricsHasPlain(candidate) {
    return !!(candidate && lyricsCleanString(candidate.plainLyrics));
  }

  function lyricsBestText(candidate) {
    if (!candidate) return '';
    const synced = lyricsCleanString(candidate.syncedLyrics);
    if (synced) return synced;
    return lyricsCleanString(candidate.plainLyrics);
  }

  function scoreLyricsCandidate(candidate, target, durationMs = 0) {
    if (!lyricsBestText(candidate)) return Number.NEGATIVE_INFINITY;
    const track = target || {};
    const titleTargets = [track.title || '', track.titleTransliterated || ''];
    const primaryArtist = track.primaryArtist || '';
    const artistTargets = [
      track.artist || '',
      primaryArtist,
      track.artistTransliterated || '',
      containsCyrillic(primaryArtist) ? transliterateCyrillic(primaryArtist) : '',
    ];
    let score = lyricsMatchScore(
      normalizeLyricsTitle(candidate.trackName), titleTargets, 100, 60, 40
    );
    const candidateArtists = [
      normalizeLyricsArtist(candidate.artistName),
      primaryLyricsArtist(candidate.artistName),
    ].filter(Boolean);
    const artistScore = candidateArtists.length
      ? Math.max(...candidateArtists.map((name) =>
        lyricsMatchScore(name, artistTargets, 60, 40, 25)))
      : 0;
    score += artistScore;

    const wantedMs = Number(durationMs) || 0;
    const candidateSeconds = Number(candidate.durationSeconds) || 0;
    if (wantedMs > 0 && candidateSeconds > 0) {
      const candidateMs = Math.trunc(candidateSeconds * 1000);
      const diff = Math.abs(candidateMs - wantedMs);
      if (diff <= 2000) score += 40;
      else if (diff <= 5000) score += 25;
      else if (diff <= 10000) score += 10;
      else if (diff > 30000) score -= 20;
    }

    if (lyricsHasSynced(candidate)) score += 25;
    else if (lyricsHasPlain(candidate)) score += 5;
    return score;
  }

  function chooseBestLyricsCandidate(candidates, target, durationMs = 0) {
    let best = null;
    let bestScore = Number.NEGATIVE_INFINITY;
    for (const candidate of Array.isArray(candidates) ? candidates : []) {
      if (!lyricsBestText(candidate)) continue;
      const score = scoreLyricsCandidate(candidate, target, durationMs);
      if (!best || score > bestScore ||
        (score === bestScore && lyricsHasSynced(candidate) && !lyricsHasSynced(best))) {
        best = candidate;
        bestScore = score;
      }
    }
    return best;
  }

  function isLyricsTitleOnlyQuery(query, track) {
    const value = String(query || '').toLowerCase();
    if (value === String(track.title || '').toLowerCase()) return true;
    return !!track.titleTransliterated &&
      value === String(track.titleTransliterated).toLowerCase();
  }

  function parseLyricsOvhResponse(body) {
    const text = String(body || '');
    if (!text.trim()) return null;
    const keyMatch = /"lyrics"\s*:\s*"/.exec(text);
    if (!keyMatch) return null;
    let i = keyMatch.index + keyMatch[0].length;
    let out = '';
    while (i < text.length) {
      const c = text[i];
      if (c === '"') {
        const value = out.trim();
        return value || null;
      }
      if (c === '\\') {
        i++;
        if (i >= text.length) break;
        const escaped = text[i];
        if (escaped === '"') out += '"';
        else if (escaped === '\\') out += '\\';
        else if (escaped === '/') out += '/';
        else if (escaped === 'n') out += '\n';
        else if (escaped === 'r') out += '\r';
        else if (escaped === 't') out += '\t';
        else if (escaped === 'b') out += '\b';
        else if (escaped === 'f') out += '\f';
        else if (escaped === 'u') {
          if (i + 4 < text.length) {
            const hex = text.slice(i + 1, i + 5);
            if (/^[0-9a-fA-F]{4}$/.test(hex)) {
              out += String.fromCharCode(parseInt(hex, 16));
              i += 4;
            }
          }
        } else out += escaped;
      } else {
        out += c;
      }
      i++;
    }
    return null;
  }

  function parseLrclibCandidate(row) {
    if (!row || typeof row !== 'object') return null;
    const synced = lyricsCleanString(row.syncedLyrics) || null;
    const plain = lyricsCleanString(row.plainLyrics) || null;
    if (!synced && !plain) return null;
    const rawDuration = Number(row.duration);
    const duration = isFinite(rawDuration) && !Number.isNaN(rawDuration) ? rawDuration : 0;
    return {
      trackName: lyricsCleanString(row.trackName),
      artistName: lyricsCleanString(row.artistName),
      albumName: lyricsCleanString(row.albumName),
      durationSeconds: duration,
      syncedLyrics: synced,
      plainLyrics: plain,
    };
  }

  async function fetchLyricsOvhText(url, timeoutMs = 12000) {
    const ctrl = new AbortController();
    const timer = setTimeout(() => ctrl.abort(), timeoutMs);
    try {
      const resp = await fetch(url, { signal: ctrl.signal, cache: 'no-store' });
      if (!resp.ok) throw new Error('HTTP ' + resp.status);
      if (typeof resp.text === 'function') return await resp.text();
      return JSON.stringify(await resp.json());
    } finally { clearTimeout(timer); }
  }

  async function queryLrclibSingle(url) {
    try {
      const result = await fetchJson(url, 12000);
      if (!result || typeof result !== 'object') return null;
      const synced = lyricsCleanString(result.syncedLyrics);
      if (synced) return synced;
      const raw = result.syncedLyrics || result.plainLyrics;
      return lyricsCleanString(result.plainLyrics) || lyricsCleanString(raw) || null;
    } catch (_) { return null; }
  }

  async function searchLrclib(query) {
    try {
      const url = 'https://lrclib.net/api/search?q=' + encodeURIComponent(query);
      const data = await fetchJson(url, 12000);
      return (Array.isArray(data) ? data : [])
        .map(parseLrclibCandidate)
        .filter(Boolean);
    } catch (_) { return []; }
  }

  async function findOnLrclib(track, durationMs) {
    const primary = track.primaryArtist || track.artist;
    if (track.title && primary) {
      let url = 'https://lrclib.net/api/get?artist_name=' + encodeURIComponent(primary) +
        '&track_name=' + encodeURIComponent(track.title);
      if (durationMs > 0) url += '&duration=' + Math.floor(durationMs / 1000);
      const single = await queryLrclibSingle(url);
      if (single) return single;
    }

    let best = null;
    let bestScore = Number.NEGATIVE_INFINITY;
    for (const query of buildLyricsSearchQueries(track)) {
      const titleOnly = isLyricsTitleOnlyQuery(query, track);
      if (titleOnly && best && bestScore >= LYRICS_PLAUSIBLE_MATCH_SCORE) continue;
      const results = await searchLrclib(query);
      if (!results.length) continue;
      const candidate = chooseBestLyricsCandidate(results, track, durationMs);
      if (candidate) {
        const score = scoreLyricsCandidate(candidate, track, durationMs);
        if (score > bestScore) {
          best = candidate;
          bestScore = score;
        }
      }
      if (best && bestScore >= LYRICS_STRONG_MATCH_SCORE) break;
    }
    return best ? lyricsBestText(best) : null;
  }

  async function queryLyricsOvh(artist, title) {
    try {
      const url = 'https://api.lyrics.ovh/v1/' + encodeURIComponent(artist) +
        '/' + encodeURIComponent(title);
      const body = await fetchLyricsOvhText(url, 12000);
      return parseLyricsOvhResponse(body);
    } catch (_) { return null; }
  }

  async function findOnLyricsOvh(track) {
    const artist = track.primaryArtist || track.artist;
    const title = track.title;
    if (!artist || !title) return null;
    const direct = await queryLyricsOvh(artist, title);
    if (direct) return direct;
    const trArtist = containsCyrillic(artist) ? transliterateCyrillic(artist) : '';
    const trTitle = containsCyrillic(title) ? transliterateCyrillic(title) : '';
    if (trArtist || trTitle) {
      return queryLyricsOvh(trArtist || artist, trTitle || title);
    }
    return null;
  }

  const lyricsCache = new Map();
  function lyricsCacheKey(track) {
    return String(track.title || '').toLowerCase().trim() + '|' +
      String(track.artist || '').toLowerCase().trim();
  }

  function lyricsCacheGet(key) {
    if (!lyricsCache.has(key)) return null;
    const value = lyricsCache.get(key);
    lyricsCache.delete(key);
    lyricsCache.set(key, value);
    return value;
  }

  function lyricsCachePut(key, value) {
    if (lyricsCache.has(key)) lyricsCache.delete(key);
    lyricsCache.set(key, value);
    while (lyricsCache.size > LYRICS_CACHE_MAX) {
      lyricsCache.delete(lyricsCache.keys().next().value);
    }
  }

  async function fetchLyrics(title, artist, durationMs = 0) {
    const track = resolveLyricsTrack(title, artist);
    const key = lyricsCacheKey(track);
    const cached = lyricsCacheGet(key);
    if (cached) return cached;

    const wantedMs = Number(durationMs) || 0;
    const lrclib = await findOnLrclib(track, wantedMs);
    if (lrclib && lrclib.trim()) {
      const clean = lrclib.trim();
      lyricsCachePut(key, clean);
      return clean;
    }

    const fallback = await findOnLyricsOvh(track);
    if (fallback && fallback.trim()) {
      const clean = fallback.trim();
      lyricsCachePut(key, clean);
      return clean;
    }
    throw new Error(LYRICS_NOT_FOUND);
  }

  VM.normalizeLyricsTitle = normalizeLyricsTitle;
  VM.normalizeLyricsArtist = normalizeLyricsArtist;
  VM.isGenericLyricsArtist = isGenericLyricsArtist;
  VM.primaryLyricsArtist = primaryLyricsArtist;
  VM.splitLyricsArtistTitle = splitLyricsArtistTitle;
  VM.resolveLyricsTrack = resolveLyricsTrack;
  VM.containsCyrillic = containsCyrillic;
  VM.transliterateCyrillic = transliterateCyrillic;
  VM.buildLyricsSearchQueries = buildLyricsSearchQueries;
  VM.scoreLyricsCandidate = scoreLyricsCandidate;
  VM.chooseBestLyricsCandidate = chooseBestLyricsCandidate;
  VM.parseLyricsOvhResponse = parseLyricsOvhResponse;
  VM.fetchLyrics = fetchLyrics;
  VM.clearLyricsCache = () => { lyricsCache.clear(); lyricsTranslationCache.clear(); };

  const lyricsTranslationCache = new Map();
  const TRANSLATION_CACHE_MAX = 64;
  function translationCachePut(key, value) {
    if (lyricsTranslationCache.has(key)) lyricsTranslationCache.delete(key);
    lyricsTranslationCache.set(key, value);
    while (lyricsTranslationCache.size > TRANSLATION_CACHE_MAX) {
      const oldest = lyricsTranslationCache.keys().next().value;
      if (oldest === undefined) break;
      lyricsTranslationCache.delete(oldest);
    }
  }

  async function translateLinesToRussian(lines) {
    const input = Array.isArray(lines) ? lines.map((l) => String(l == null ? '' : l)) : [];
    if (!input.length) return [];
    const cacheKey = input.join('\n');
    if (lyricsTranslationCache.has(cacheKey)) {
      const cached = lyricsTranslationCache.get(cacheKey);
      lyricsTranslationCache.delete(cacheKey);
      lyricsTranslationCache.set(cacheKey, cached);
      return cached.slice();
    }
    const out = new Array(input.length).fill('');
    const chunkSize = 18;
    for (let start = 0; start < input.length; start += chunkSize) {
      const end = Math.min(start + chunkSize, input.length);
      const slice = input.slice(start, end);
      if (slice.every((line) => !line.trim())) continue;
      const joined = slice.join('\n');
      const url = 'https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=ru&dt=t&q=' + encodeURIComponent(joined);
      let resp;
      try {
        resp = await fetch(url);
      } catch (_) {
        throw new Error('Не удалось перевести текст. Проверьте подключение к интернету.');
      }
      if (!resp || !resp.ok) {
        throw new Error('Сервис перевода временно недоступен. Попробуйте позже.');
      }
      let arr;
      try {
        arr = await resp.json();
      } catch (_) {
        throw new Error('Не удалось обработать ответ переводчика.');
      }
      const sentences = Array.isArray(arr && arr[0]) ? arr[0] : [];
      const translatedJoined = sentences.map((seg) => (Array.isArray(seg) && typeof seg[0] === 'string' ? seg[0] : '')).join('');
      const split = translatedJoined.split('\n');
      for (let offset = 0; offset < slice.length; offset += 1) {
        out[start + offset] = slice[offset].trim() ? String(split[offset] || slice[offset]).trim() : '';
      }
    }
    translationCachePut(cacheKey, out.slice());
    return out;
  }

  VM.translateLinesToRussian = translateLinesToRussian;
  VM.translateLyricsToRussian = async (rawText) => {
    const lines = String(rawText || '').split(/\r?\n/);
    const translated = await translateLinesToRussian(lines);
    return translated.join('\n');
  };

  VM.toggleLyricsTranslation = async () => {
    if (!player.lyricsText) {
      VM.toast('Сначала загрузите текст песни', true);
      return;
    }
    if (player.lyricsTranslationOpen) {
      player.lyricsTranslationOpen = false;
      emit();
      return;
    }
    player.lyricsTranslationOpen = true;
    if (player.lyricsTranslatedText) {
      emit();
      return;
    }
    const trackId = player.lyricsTrackId;
    player.lyricsTranslating = true;
    player.lyricsTranslationError = '';
    emit();
    try {
      const translated = await VM.translateLyricsToRussian(player.lyricsText);
      if (player.lyricsTrackId !== trackId) return;
      player.lyricsTranslatedText = translated;
    } catch (error) {
      if (player.lyricsTrackId !== trackId) return;
      player.lyricsTranslationError = (error && error.message) || 'Не удалось перевести текст песни.';
    } finally {
      if (player.lyricsTrackId === trackId) {
        player.lyricsTranslating = false;
        emit();
      }
    }
  };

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
    player.lyricsTranslatedText = '';
    player.lyricsTranslationOpen = false;
    player.lyricsTranslating = false;
    player.lyricsTranslationError = '';
    player.lyricsLoading = true;
    emit();
    try {
      // Normalized lookup combines track.artist and track.title across sources.
      const raw = await VM.fetchLyrics(track.title, track.artist, track.durationMs);
      if (player.current !== track) return;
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
  VM.toggleQueue = () => { player.queueOpen = !player.queueOpen; emit(); };
  VM.playQueueIndex = (index) => {
    const i = Number(index);
    if (!Number.isInteger(i) || i < 0 || i >= player.queue.length) return false;
    playIndex(i);
    return true;
  };
  VM.removeQueueIndex = (index) => {
    const i = Number(index);
    if (!Number.isInteger(i) || i < 0 || i >= player.queue.length || i === player.index) return false;
    player.queue.splice(i, 1);
    if (i < player.index) player.index -= 1;
    emit();
    return true;
  };
  VM.moveQueueIndex = (index, direction) => {
    const i = Number(index);
    const next = i + (Number(direction) < 0 ? -1 : 1);
    if (!Number.isInteger(i) || i < 0 || i >= player.queue.length || next < 0 || next >= player.queue.length) return false;
    const [item] = player.queue.splice(i, 1);
    player.queue.splice(next, 0, item);
    if (player.index === i) player.index = next;
    else if (i < player.index && next >= player.index) player.index -= 1;
    else if (i > player.index && next <= player.index) player.index += 1;
    emit();
    return true;
  };
  VM.clearQueue = () => {
    if (player.current) {
      player.queue = [player.current];
      player.index = 0;
    } else {
      player.queue = [];
      player.index = -1;
    }
    emit();
  };
  VM.cycleRepeat = () => {
    player.repeat = player.repeat === 'all' ? 'one' : (player.repeat === 'one' ? 'off' : 'all');
    emit();
  };
  VM.AUDIO_FX_MODES = [
    { id: 'normal', label: 'Обычный', speed: 1.0, preservesPitch: true, eqPreset: null },
    { id: 'slowed', label: 'Slowed', speed: 0.85, preservesPitch: false, eqPreset: 'Bass Boost' },
    { id: 'nightcore', label: 'Nightcore', speed: 1.22, preservesPitch: false, eqPreset: 'Pop' },
    { id: 'bass_boost', label: 'Бас+', speed: 1.0, preservesPitch: true, eqPreset: 'Bass Boost' },
    { id: 'podcast', label: '1.5×', speed: 1.5, preservesPitch: true, eqPreset: 'Vocal' },
  ];

  function applyAudioPitchAndRate(audio, speed, preservesPitch) {
    if (!audio) return;
    try { audio.playbackRate = speed; } catch (_) {}
    try {
      if ('preservesPitch' in audio) audio.preservesPitch = preservesPitch;
      else if ('mozPreservesPitch' in audio) audio.mozPreservesPitch = preservesPitch;
      else if ('webkitPreservesPitch' in audio) audio.webkitPreservesPitch = preservesPitch;
    } catch (_) {}
  }

  VM.applyAudioFxMode = (modeId) => {
    const mode = VM.AUDIO_FX_MODES.find((m) => m.id === modeId) || VM.AUDIO_FX_MODES[0];
    player.audioFxMode = mode.id;
    player.speed = mode.speed;
    applyAudioPitchAndRate(audioEl, mode.speed, mode.preservesPitch);
    applyAudioPitchAndRate(localAudioEl, mode.speed, mode.preservesPitch);
    if (mode.eqPreset && typeof VM.applyEqPreset === 'function') {
      VM.applyEqPreset(mode.eqPreset);
    } else if (mode.id === 'normal' && typeof VM.resetEq === 'function') {
      VM.resetEq();
    }
    emit();
    return mode;
  };

  VM.playNext = (track) => {
    if (!track || !track.title) return false;
    if (!player.queue.length || player.index < 0) {
      VM.playFromList([track], 0);
      return true;
    }
    const insertAt = Math.min(player.queue.length, player.index + 1);
    player.queue.splice(insertAt, 0, track);
    emit();
    return true;
  };

  VM.addToQueue = (track) => {
    if (!track || !track.title) return false;
    if (!player.queue.length) {
      VM.playFromList([track], 0);
      return true;
    }
    player.queue.push(track);
    emit();
    return true;
  };

  VM.QUOTE_CARD_THEMES = [
    { id: 'vibe_dark', label: 'Vibe Dark', top: '#0f172a', bot: '#090d16', card: 'rgba(255,255,255,0.07)', text: '#f8fafc', muted: '#cbd5e1', accent: '#1ed760' },
    { id: 'neon_glass', label: 'Неон', top: '#1e0b3a', bot: '#090d1f', card: 'rgba(255,255,255,0.09)', text: '#ffffff', muted: '#ddd6fe', accent: '#ff56b2' },
    { id: 'warm_sunset', label: 'Закат', top: '#3b1518', bot: '#120a14', card: 'rgba(255,255,255,0.08)', text: '#fff7ed', muted: '#fed7aa', accent: '#fb923c' },
    { id: 'soundcloud', label: 'SoundCloud', top: '#2b1306', bot: '#0e0b0a', card: 'rgba(255,255,255,0.08)', text: '#ffffff', muted: '#fed7aa', accent: '#ff5500' },
    { id: 'minimal_light', label: 'Светлая', top: '#f8fafc', bot: '#e2e8f0', card: 'rgba(15,23,42,0.06)', text: '#0f172a', muted: '#475569', accent: '#0ea5e9' },
  ];

  VM.exportLyricsQuoteCard = (track, rawText, themeId) => {
    if (typeof document === 'undefined') return false;
    const lines = String(rawText || '')
      .replace(/\[\d{1,2}:\d{2}(?:\.\d{1,3})?\]/g, '')
      .split(/\r?\n/)
      .map((s) => s.trim())
      .filter(Boolean)
      .slice(0, 6);
    if (!lines.length) return false;
    const W = 1080, H = 1350;
    const canvas = document.createElement('canvas');
    canvas.width = W;
    canvas.height = H;
    const ctx = canvas.getContext('2d');
    if (!ctx) return false;
    const theme = VM.QUOTE_CARD_THEMES.find((t) => t.id === themeId) || VM.QUOTE_CARD_THEMES[0];
    const accent = themeId ? theme.accent : ((VM.state && VM.state.theme && VM.state.theme.accent) || theme.accent);
    const grad = ctx.createLinearGradient(0, 0, W, H);
    grad.addColorStop(0, theme.top);
    grad.addColorStop(1, theme.bot);
    ctx.fillStyle = grad;
    ctx.fillRect(0, 0, W, H);

    ctx.fillStyle = theme.card;
    ctx.beginPath();
    if (ctx.roundRect) ctx.roundRect(72, 110, W - 144, H - 220, 44);
    else ctx.rect(72, 110, W - 144, H - 220);
    ctx.fill();

    ctx.fillStyle = accent;
    ctx.fillRect(112, 170, 12, 120);

    ctx.fillStyle = theme.text;
    ctx.font = '700 48px system-ui, -apple-system, Segoe UI, sans-serif';
    let y = 370;
    for (const rawLine of lines) {
      const words = rawLine.split(/\s+/);
      let cur = '';
      for (const word of words) {
        const cand = cur ? cur + ' ' + word : word;
        if (ctx.measureText(cand).width <= W - 240 || !cur) {
          cur = cand;
        } else {
          if (y < H - 340) { ctx.fillText(cur, 120, y); y += 68; }
          cur = word;
        }
      }
      if (cur && y < H - 340) { ctx.fillText(cur, 120, y); y += 74; }
    }

    ctx.fillStyle = accent;
    ctx.font = '700 34px system-ui, -apple-system, sans-serif';
    ctx.fillText(String((track && track.title) || 'VibeMusic').slice(0, 42), 120, H - 250);
    ctx.fillStyle = theme.muted;
    ctx.font = '500 28px system-ui, -apple-system, sans-serif';
    ctx.fillText(String((track && track.artist) || '').slice(0, 52), 120, H - 202);
    ctx.fillStyle = theme.muted;
    ctx.font = '700 24px system-ui, -apple-system, sans-serif';
    ctx.fillText('VibeMusic', 120, H - 144);

    const a = document.createElement('a');
    const safeName = String((track && track.title) || 'quote').replace(/[^\p{L}\p{N}_-]+/gu, '_').slice(0, 36) || 'quote';
    a.href = canvas.toDataURL('image/png');
    a.download = `quote_${safeName}_${theme.id}.png`;
    document.body.appendChild(a);
    a.click();
    a.remove();
    return true;
  };

  const QUEUE_STORAGE_KEY = 'vm_queue_snapshot_v1';
  function isEphemeralLocalTrack(tr) {
    if (!tr || typeof tr !== 'object') return true;
    const provider = String(tr.provider || '').trim().toLowerCase();
    const id = String(tr.id || '').trim();
    const streamUrl = String(tr.streamUrl || '').trim();
    if (provider === 'local_file') return true;
    if (tr.localFileId) return true;
    if (id.startsWith('local-file:')) return true;
    if (/^blob:/i.test(streamUrl)) return true;
    return false;
  }

  function filterAndRemapQueue(tracks, currentIndex, limit) {
    const cap = Math.max(1, Number(limit) || 80);
    const list = Array.isArray(tracks) ? tracks : [];
    const targetOrigIdx = Number.isFinite(Number(currentIndex)) ? Math.floor(Number(currentIndex)) : -1;
    const retained = [];
    for (let i = 0; i < list.length; i += 1) {
      const tr = list[i];
      if (!tr || !tr.title || isEphemeralLocalTrack(tr)) continue;
      retained.push({ origIndex: i, track: tr });
    }
    if (!retained.length) return { queue: [], index: -1 };
    let mappedPos = -1;
    if (targetOrigIdx >= 0) {
      mappedPos = retained.findIndex((entry) => entry.origIndex === targetOrigIdx);
      if (mappedPos < 0) mappedPos = retained.findIndex((entry) => entry.origIndex > targetOrigIdx);
      if (mappedPos < 0) mappedPos = retained.length - 1;
    } else {
      mappedPos = 0;
    }
    // If retained exceeds cap, keep a window around the current track so it survives slicing.
    let start = 0;
    if (retained.length > cap) {
      start = Math.max(0, Math.min(retained.length - cap, mappedPos - Math.floor(cap / 2)));
    }
    const sliced = retained.slice(start, start + cap);
    const finalIndex = VM.clamp(mappedPos - start, 0, sliced.length - 1);
    return {
      queue: sliced.map((entry) => entry.track),
      index: finalIndex,
    };
  }

  VM.saveQueueSnapshot = () => {
    try {
      const remapped = filterAndRemapQueue(player.queue, player.index, 80);
      const safeQueue = remapped.queue.map((tr) => ({
        id: tr.id, title: tr.title, artist: tr.artist || '', album: tr.album || '',
        artworkUrl: tr.artworkUrl || '', streamUrl: tr.streamUrl || '', webpageUrl: tr.webpageUrl || '',
        source: tr.source || '', provider: tr.provider || '', providerTrackId: tr.providerTrackId || '',
        durationMs: Number(tr.durationMs || 0), isPreview: Boolean(tr.isPreview),
      }));
      localStorage.setItem(QUEUE_STORAGE_KEY, JSON.stringify({
        queue: safeQueue,
        index: remapped.index,
        shuffle: Boolean(player.shuffle),
        repeat: player.repeat || 'all',
      }));
      return true;
    } catch (_) { return false; }
  };

  VM.restoreQueueSnapshot = () => {
    try {
      const raw = localStorage.getItem(QUEUE_STORAGE_KEY);
      if (!raw) return false;
      const parsed = JSON.parse(raw);
      if (!parsed || !Array.isArray(parsed.queue) || !parsed.queue.length) return false;
      const remapped = filterAndRemapQueue(parsed.queue, parsed.index, 80);
      if (!remapped.queue.length) return false;
      player.queue = remapped.queue;
      player.index = remapped.index;
      player.current = player.queue[player.index] || null;
      player.shuffle = Boolean(parsed.shuffle);
      if (['off', 'all', 'one'].includes(parsed.repeat)) player.repeat = parsed.repeat;
      emit();
      return true;
    } catch (_) { return false; }
  };

  VM.computeEffectiveVolume = (baseVolume, pos, dur, crossfadeSec, sleepFadeFactor) => {
    const base = VM.clamp(Number(baseVolume) || 0, 0, 1);
    const sleep = VM.clamp(sleepFadeFactor == null ? 1 : Number(sleepFadeFactor), 0, 1);
    const cf = Number(crossfadeSec) || 0;
    let cfFactor = 1;
    if (cf > 0 && isFinite(dur) && dur >= cf * 2 + 4 && isFinite(pos)) {
      const clampedPos = Math.max(0, pos);
      const rem = Math.max(0, dur - clampedPos);
      if (clampedPos < cf) cfFactor = 0.2 + 0.8 * (clampedPos / cf);
      else if (rem < cf) cfFactor = 0.12 + 0.88 * (rem / cf);
    }
    return VM.clamp(base * cfFactor * sleep, 0, 1);
  };

  VM.setSleepFadeFactor = (factor) => {
    player.sleepFadeFactor = VM.clamp(factor == null ? 1 : Number(factor), 0, 1);
    const a = VM.getAudio();
    if (a && !player.muted) {
      applyCrossfadeEnvelope(a);
    }
    return player.sleepFadeFactor;
  };

  VM.cycleCrossfade = () => {
    const steps = [0, 2, 4, 6];
    const idx = steps.indexOf(Number(player.crossfadeSec) || 0);
    player.crossfadeSec = steps[(idx + 1) % steps.length];
    try { localStorage.setItem('vm_crossfade_sec', String(player.crossfadeSec)); } catch (_) {}
    if (player.crossfadeSec === 0) {
      const a = VM.getAudio();
      if (a && !player.muted) {
        try { a.volume = VM.clamp(player.volume * (player.sleepFadeFactor == null ? 1 : player.sleepFadeFactor), 0, 1); } catch (_) {}
      }
    }
    VM.toast(player.crossfadeSec ? 'Кроссфейд: ' + player.crossfadeSec + ' сек' : 'Кроссфейд выключен');
    emit();
    return player.crossfadeSec;
  };

  function applyCrossfadeEnvelope(a) {
    if (!a || player.muted) return;
    const target = VM.computeEffectiveVolume(
      player.volume,
      Number(a.currentTime),
      Number(a.duration),
      player.crossfadeSec,
      player.sleepFadeFactor
    );
    if (Math.abs((a.volume || 0) - target) > 0.005) {
      try { a.volume = target; } catch (_) {}
    }
  }
  VM.applyCrossfadeEnvelope = applyCrossfadeEnvelope;

  VM.cycleSpeed = () => {
    const a = VM.getAudio();
    const steps = [1, 1.25, 1.5, 0.75];
    const idx = steps.indexOf(player.speed);
    player.speed = steps[(idx + 1) % steps.length];
    player.audioFxMode = 'normal';
    applyAudioPitchAndRate(a, player.speed, true);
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
    const eff = player.muted ? 0 : VM.clamp(player.volume * (player.sleepFadeFactor == null ? 1 : player.sleepFadeFactor), 0, 1);
    a.volume = eff; a.muted = player.muted;
    const other = a === localAudioEl ? audioEl : localAudioEl;
    if (other) { other.volume = eff; other.muted = player.muted; }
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
    VM.restoreQueueSnapshot();
    audioEl = document.getElementById('audio');
    localAudioEl = document.getElementById('audio-local');
    activeAudioEl = audioEl;
    [audioEl, localAudioEl].filter(Boolean).forEach((a) => {
      a.volume = player.volume;
      a.addEventListener('timeupdate', () => {
        if (a !== VM.getAudio()) return;
        applyCrossfadeEnvelope(a);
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
