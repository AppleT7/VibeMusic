/* VibeMusic PWA — infinite My Wave and local Daily Mixes. */
(function attachWaveEngine(root, factory) {
  'use strict';
  const api = factory();
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (root && root.VM) root.VM.createWaveEngine = api.createWaveEngine;
})(typeof window !== 'undefined' ? window : globalThis, function waveEngineFactory() {
  'use strict';

  const MAX_HISTORY_KEYS = 200;
  const MOODS = {
    ANY: { label: 'Любое', keywords: [] },
    ENERGETIC: { label: 'Бодрое', keywords: ['phonk', 'electronic', 'dance', 'hyperpop'] },
    HAPPY: { label: 'Весёлое', keywords: ['pop', 'summer', 'dance'] },
    CALM: { label: 'Спокойное', keywords: ['chill', 'lofi', 'ambient', 'acoustic'] },
    SAD: { label: 'Грустное', keywords: ['sad', 'indie', 'melancholy'] },
    GYM: { label: 'Для зала', keywords: ['phonk', 'workout', 'hardstyle', 'trap'] },
  };
  const CHARACTERS = {
    MIX: 'Микс', FAVORITE: 'Любимое', DISCOVERY: 'Новое', POPULAR: 'Хиты',
  };
  const LANGUAGES = {
    ALL: 'Все языки', RUSSIAN: 'Русский', FOREIGN: 'Зарубежный',
  };
  const NOISE_PARENS = /\s*[\(\[]\s*(?:official\s*(?:music\s*)?(?:video|audio|lyric(?:s)?|visualizer)|lyrics?|audio|video|hd|4k|hq|explicit|clean|radio\s*edit|remaster(?:ed)?|prod\.?[^)\]]*|feat\.?[^)\]]*|ft\.?[^)\]]*)[\)\]]/ig;
  const FEAT_TAIL = /\s+(?:feat\.?|ft\.?|featuring)\s+.*$/i;
  const NON_WORD = /[^\p{L}\p{N}]+/gu;
  const ARTIST_SPLIT = /[,&/]|(?:\b(?:feat\.?|ft\.?|featuring|x|with)\b)/i;
  const CYRILLIC = /[а-яё]/i;

  function clean(value) { return String(value == null ? '' : value).trim(); }
  function normalizeCoreTitle(raw) {
    let value = clean(raw);
    if (!value) return '';
    value = value.replace(NOISE_PARENS, ' ');
    value = value.replace(FEAT_TAIL, ' ');
    value = value.replace(/\s*[-–—]\s*(?:topic|official(?:\s+(?:music\s+)?)?(?:video|audio|lyrics?)|lyrics?|visualizer|audio|video)\s*$/i, ' ');
    value = value.replace(/\s+(?:official\s+(?:music\s+)?(?:video|audio|lyrics?)|lyrics?|visualizer|audio|video|hd|4k|hq|explicit|clean)\s*$/i, ' ');
    return value.toLocaleLowerCase().replace(NON_WORD, ' ').trim().replace(/\s+/g, ' ');
  }
  const SINGLE_BAND_WHITELIST = new Set([
    'король и шут', 'simon & garfunkel', 'florence + the machine',
    'above & beyond', 'chase & status', 'hall & oates',
    'earth, wind & fire', 'kool & the gang', 'brooks & dunn',
    'angus & julia stone', 'mumford & sons', 'of monsters and men',
    'каспийский груз', 'время и стекло', 'пошлая молли', 'мария и медведи',
  ]);
  const ARTIST_ALIASES = {
    'пятёрка': '5opka', 'пятерка': '5opka', '5орка': '5opka', 'pyatyorka': '5opka', 'pyaterka': '5opka', 'pyatorka': '5opka', 'piaterka': '5opka', '5orka': '5opka',
    'меллшер': 'mellsher', 'мелшер': 'mellsher',
    'моргенштерн': 'morgenshtern', 'morgenstern': 'morgenshtern',
    'кизару': 'kizaru', 'kizary': 'kizaru',
    'токсис': 'toxis', 'toxi$': 'toxis',
    'макан': 'macan', 'баста': 'basta', 'скриптонит': 'skryptonite', 'лсп': 'lsp', 'фараон': 'pharaoh',
    'мияги': 'miyagi', 'мийаги': 'miyagi',
  };
  function splitArtistNames(raw) {
    const cleanedRaw = clean(raw).replace(/\s*-\s*topic$/i, '').replace(/\bvevo$/i, '').trim();
    if (!cleanedRaw) return [];
    if (SINGLE_BAND_WHITELIST.has(cleanedRaw.toLocaleLowerCase())) return [cleanedRaw];
    const parts = cleanedRaw
      .split(/\s*(?:,|;|\/|×|\+|&|\bfeat\.?\b|\bft\.?\b|\bfeaturing\b|\bwith\b|\band\b|\s+[xх]\s+|\s+и\s+)\s*/i)
      .map(function (part) { return clean(part).replace(/^[\s()[\],;&+/]+|[\s()[\],;&+/]+$/g, ''); })
      .filter(function (part) {
        if (!part) return false;
        const low = part.toLocaleLowerCase();
        return low !== 'unknown' && low !== 'unknown artist' && !low.includes('неизвестный') && !['topic', 'vevo', 'official'].includes(low);
      });
    const seen = new Set();
    const out = [];
    parts.forEach(function (part) {
      const k = part.toLocaleLowerCase();
      if (!seen.has(k)) { seen.add(k); out.push(part); }
    });
    return out;
  }
  function artistKey(name) {
    const cleaned = clean(name).replace(/\s*-\s*topic$/i, '').replace(/\bvevo$/i, '').trim().toLocaleLowerCase();
    return ARTIST_ALIASES[cleaned] || cleaned;
  }
  function normalizeArtistTokens(raw) {
    return splitArtistNames(raw)
      .map(function (part) { return artistKey(part).replace(NON_WORD, ' ').trim(); })
      .filter(function (part) { return part.length >= 2 && !['topic', 'vevo', 'official'].includes(part); });
  }
  function canonicalKey(artist, title) {
    return (normalizeArtistTokens(artist)[0] || '') + '|' + normalizeCoreTitle(title);
  }
  function trackIdentity(track) {
    if (!track) return '';
    return clean(track.providerTrackId || track.videoId || track.remoteId || track.id);
  }
  function uniqueTracks(items) {
    const seen = new Set();
    return (Array.isArray(items) ? items : []).filter(function (track) {
      if (!track || !clean(track.title)) return false;
      const id = trackIdentity(track);
      const key = canonicalKey(track.artist, track.title);
      const identity = id ? 'id:' + id : 'key:' + key;
      if (!key || key === '|') return false;
      if (seen.has(identity)) return false;
      seen.add(identity);
      return true;
    });
  }
  function shuffle(items, random) {
    const out = items.slice();
    for (let i = out.length - 1; i > 0; i--) {
      const j = Math.floor(random() * (i + 1));
      const tmp = out[i]; out[i] = out[j]; out[j] = tmp;
    }
    return out;
  }
  function buildLibraryExclusionIndex(tracks) {
    const remoteIds = new Set(), artistTitleKeys = new Set(), strictCoreTitles = new Set();
    const titlesByArtist = new Map();
    (Array.isArray(tracks) ? tracks : []).forEach(function (track) {
      const id = trackIdentity(track);
      if (id) remoteIds.add(id);
      const core = normalizeCoreTitle(track && track.title);
      if (!core) return;
      strictCoreTitles.add(core);
      const tokens = normalizeArtistTokens(track && track.artist);
      if (!tokens.length) artistTitleKeys.add('|' + core);
      tokens.forEach(function (token) {
        artistTitleKeys.add(token + '|' + core);
        if (!titlesByArtist.has(token)) titlesByArtist.set(token, new Set());
        titlesByArtist.get(token).add(core);
      });
    });
    return { remoteIds: remoteIds, artistTitleKeys: artistTitleKeys, strictCoreTitles: strictCoreTitles, titlesByArtist: titlesByArtist };
  }
  function isRussianTrack(track) {
    return CYRILLIC.test(clean(track && track.title) + ' ' + clean(track && track.artist));
  }
  function matchesLanguage(track, language) {
    if (language === 'RUSSIAN') return isRussianTrack(track);
    if (language === 'FOREIGN') return !isRussianTrack(track);
    return true;
  }
  function matchesMood(track, mood) {
    const words = MOODS[mood] ? MOODS[mood].keywords : [];
    if (!words.length) return true;
    const searchable = [track && track.title, track && track.artist, track && track.album]
      .concat(Array.isArray(track && track.moodTags) ? track.moodTags : [])
      .join(' ').toLocaleLowerCase();
    return words.some(function (word) { return searchable.includes(word.toLocaleLowerCase()); });
  }
  function createEmptyState() {
    return {
      version: 1,
      filters: { mood: 'ANY', character: 'MIX', language: 'ALL' },
      seedIds: [],
      recent: [],
      disliked: [],
      batchIndex: 0,
    };
  }
  function normalizeState(raw) {
    const base = createEmptyState();
    if (!raw || typeof raw !== 'object' || Array.isArray(raw)) return base;
    const filters = raw.filters && typeof raw.filters === 'object' ? raw.filters : {};
    base.filters = {
      mood: Object.prototype.hasOwnProperty.call(MOODS, filters.mood) ? filters.mood : 'ANY',
      character: Object.prototype.hasOwnProperty.call(CHARACTERS, filters.character) ? filters.character : 'MIX',
      language: Object.prototype.hasOwnProperty.call(LANGUAGES, filters.language) ? filters.language : 'ALL',
    };
    base.seedIds = Array.from(new Set((Array.isArray(raw.seedIds) ? raw.seedIds : []).map(clean).filter(Boolean)));
    base.recent = (Array.isArray(raw.recent) ? raw.recent : []).filter(function (entry) {
      return entry && typeof entry === 'object' && clean(entry.key);
    }).slice(-MAX_HISTORY_KEYS);
    base.disliked = Array.from(new Set((Array.isArray(raw.disliked) ? raw.disliked : []).map(clean).filter(Boolean))).slice(-500);
    base.batchIndex = Math.max(0, Math.floor(Number(raw.batchIndex) || 0));
    return base;
  }

  function buildWaveQueries(options) {
    const opts = options || {};
    const tracks = Array.isArray(opts.library) ? opts.library : [];
    const seeds = Array.isArray(opts.seeds) ? opts.seeds : [];
    const mood = MOODS[opts.mood] || MOODS.ANY;
    const character = opts.character || 'MIX';
    const language = opts.language || 'ALL';
    const batchIndex = Math.max(0, Number(opts.batchIndex) || 0);
    const random = typeof opts.random === 'function' ? opts.random : Math.random;
    const moodWord = mood.keywords.length ? mood.keywords[(batchIndex + Math.floor(random() * mood.keywords.length)) % mood.keywords.length] : '';
    const languageHint = language === 'RUSSIAN' ? 'русская музыка' : (language === 'FOREIGN' ? 'music' : '');
    const queries = [];
    if (seeds.length) {
      const templates = [
        function (t) { return t.artist + ' ' + t.title + ' mix'; },
        function (t) { return 'similar to ' + t.artist; },
        function (t) { return t.artist + ' tracks'; },
        function (t) { return t.artist + ' ' + t.title + ' radio'; },
        function (t) { return t.artist + (moodWord ? ' ' + moodWord : ' new'); },
      ];
      shuffle(seeds, random).forEach(function (track, index) {
        if (queries.length >= 4) return;
        queries.push(templates[(batchIndex + index) % templates.length](track).trim());
        if (queries.length < 4 && languageHint) queries.push((track.artist + ' ' + languageHint).trim());
      });
      if (moodWord) queries.push((moodWord + ' ' + languageHint).trim());
      return Array.from(new Set(queries.filter(Boolean))).slice(0, 6);
    }

    const artists = new Map();
    tracks.forEach(function (track) {
      const artist = clean(track && track.artist);
      if (!artist || /^(unknown artist|неизвестный исполнитель)$/i.test(artist)) return;
      if (opts.dislikedKeys && opts.dislikedKeys.has(canonicalKey(artist, track.title))) return;
      const weight = (track.isFavorite ? 5 : 1) + Math.min(20, Number(track.playCount) || 0);
      artists.set(artist, (artists.get(artist) || 0) + weight);
    });
    let pool = Array.from(artists.entries()).sort(function (a, b) { return b[1] - a[1]; }).slice(0, 24).map(function (entry) { return entry[0]; });
    pool = shuffle(pool, random).slice(0, 4);
    if (!pool.length) {
      const fallback = language === 'RUSSIAN'
        ? ['русский рэп новинки', 'инди поп россия', 'фонк микс', 'рок хиты']
        : (language === 'FOREIGN'
          ? ['indie pop mix', 'hip hop new', 'electronic chill', 'alternative rock']
          : ['pop hits', 'hip hop mix', 'indie chill', 'phonk', 'electronic vibe', 'rock new']);
      pool = shuffle(fallback, random).slice(0, 4);
    }
    const suffixes = {
      DISCOVERY: ['new songs', 'underrated', 'similar artists', 'mix'],
      FAVORITE: ['best tracks', 'favorites', 'playlist', 'mix'],
      POPULAR: ['top hits', 'popular', 'chart', 'best'],
      MIX: ['mix', 'radio', 'new', 'playlist', 'vibe'],
    }[character] || ['mix', 'radio', 'new'];
    if (moodWord) {
      queries.push([moodWord, languageHint].filter(Boolean).join(' '));
      if (pool.length) queries.push((pool[0] + ' ' + moodWord).trim());
    }
    pool.forEach(function (artist, index) {
      const suffix = suffixes[(batchIndex + index + Math.floor(random() * suffixes.length)) % suffixes.length];
      queries.push((artist + ' ' + suffix).trim());
    });
    if (batchIndex > 0 && languageHint) queries.push('новинки ' + languageHint + ' ' + (batchIndex + 1));
    return Array.from(new Set(queries.filter(Boolean))).slice(0, 6);
  }

  function generateDailyMixes(options) {
    const opts = options || {};
    const library = uniqueTracks(opts.library || []);
    const history = Array.isArray(opts.history) ? opts.history : [];
    const favorites = uniqueTracks(opts.favorites || []);
    const downloads = uniqueTracks(opts.downloads || []);
    const now = Number(opts.now) || Date.now();
    const hour = opts.hour == null ? new Date(now).getHours() : Number(opts.hour);
    const random = typeof opts.random === 'function' ? opts.random : Math.random;
    const mixes = [];
    if (!library.length && !history.length && !favorites.length && !downloads.length) return mixes;

    const artistBuckets = new Map();
    function countArtists(rawArtist, weight) {
      splitArtistNames(rawArtist).forEach(function (name) {
        const key = artistKey(name);
        if (!key) return;
        let bucket = artistBuckets.get(key);
        if (!bucket) {
          bucket = { key: key, label: name, score: 0 };
          artistBuckets.set(key, bucket);
        }
        bucket.score += weight;
      });
    }
    history.forEach(function (entry) { countArtists(entry && entry.artist, 2); });
    library.forEach(function (track) {
      splitArtistNames(track && track.artist).forEach(function (name) {
        const key = artistKey(name);
        if (key && !artistBuckets.has(key)) {
          artistBuckets.set(key, { key: key, label: name, score: 1 });
        }
      });
    });
    const topBuckets = Array.from(artistBuckets.values())
      .sort(function (a, b) { return b.score - a.score; })
      .slice(0, 3);
    const topArtistKeySet = new Set(topBuckets.map(function (b) { return b.key; }));
    if (topBuckets.length) {
      const tracks = shuffle(library.filter(function (track) {
        const trackKeys = splitArtistNames(track && track.artist).map(artistKey);
        return trackKeys.some(function (k) { return topArtistKeySet.has(k); });
      }), random).slice(0, 25);
      if (tracks.length) mixes.push({ id: 'mix_artist', title: 'Микс дня #1', subtitle: topBuckets.slice(0, 2).map(function (b) { return b.label; }).join(' • '), accent: '#1ed760', tracks: tracks });
    }

    const dayParts = hour >= 5 && hour <= 11
      ? { title: 'Утренний заряд', subtitle: 'Бодрое начало дня', accent: '#f59e0b', keys: ['кач', 'зал', 'energy', 'pop'] }
      : (hour >= 12 && hour <= 17
        ? { title: 'Дневной фокус', subtitle: 'Ровный ритм для дел', accent: '#06b6d4', keys: ['фокус', 'chill', 'lofi'] }
        : (hour >= 18 && hour <= 22
          ? { title: 'Вечерний вайб', subtitle: 'Тёплая подборка на вечер', accent: '#a855f7', keys: ['ночь', 'грусть', 'chill'] }
          : { title: 'Ночной драйв', subtitle: 'Для поздних дорог и мыслей', accent: '#6366f1', keys: ['ночь', 'фонк', 'машина'] }));
    const matching = library.filter(function (track) {
      const searchable = [track.title, track.artist].concat(Array.isArray(track.moodTags) ? track.moodTags : []).join(' ').toLocaleLowerCase();
      return dayParts.keys.some(function (key) { return searchable.includes(key); });
    });
    const playedPopular = history.map(function (entry) { return entry; }).sort(function (a, b) { return (Number(b.playedAt) || 0) - (Number(a.playedAt) || 0); });
    const timeTracks = uniqueTracks(shuffle(matching, random).concat(shuffle(playedPopular, random), shuffle(library, random))).slice(0, 25);
    if (timeTracks.length) mixes.push({ id: 'mix_time', title: dayParts.title, subtitle: dayParts.subtitle, accent: dayParts.accent, tracks: timeTracks });

    const monthAgo = now - 30 * 24 * 60 * 60 * 1000;
    let forgotten = history.filter(function (entry) { return Number(entry.playedAt) > 0 && Number(entry.playedAt) < monthAgo; });
    if (!forgotten.length) {
      const recentIds = new Set(history.filter(function (entry) { return Number(entry.playedAt) >= monthAgo; }).map(trackIdentity));
      forgotten = library.filter(function (track) { return !recentIds.has(trackIdentity(track)); });
    }
    forgotten = shuffle(uniqueTracks(forgotten), random).slice(0, 25);
    if (forgotten.length) mixes.push({ id: 'mix_gems', title: 'Забытые жемчужины', subtitle: 'Треки, к которым приятно вернуться', accent: '#ec4899', tracks: forgotten });

    const golden = shuffle(uniqueTracks(favorites.concat(downloads)), random).slice(0, 25);
    if (golden.length) mixes.push({ id: 'mix_energy', title: 'Золотой запас', subtitle: 'Избранное и музыка на устройстве', accent: '#3b82f6', tracks: golden });
    return mixes;
  }

  function createWaveEngine(options) {
    const io = options || {};
    const load = typeof io.load === 'function' ? io.load : function () { return null; };
    const save = typeof io.save === 'function' ? io.save : function () {};
    const getLibrary = typeof io.getLibrary === 'function' ? io.getLibrary : function () { return []; };
    const getHistory = typeof io.getHistory === 'function' ? io.getHistory : function () { return []; };
    const search = typeof io.search === 'function' ? io.search : async function () { return []; };
    const getPlayer = typeof io.getPlayer === 'function' ? io.getPlayer : function () { return null; };
    const playQueue = typeof io.playQueue === 'function' ? io.playQueue : function () {};
    const onQueueChange = typeof io.onQueueChange === 'function' ? io.onQueueChange : function () {};
    const random = typeof io.random === 'function' ? io.random : Math.random;
    let state;
    try { state = normalizeState(load()); } catch (_) { state = createEmptyState(); }
    let queueRef = null;
    let active = false;
    let busy = false;
    let batchIndex = state.batchIndex;
    let sessionIds = new Set();

    function persist() {
      state.recent = state.recent.slice(-MAX_HISTORY_KEYS);
      try { save(JSON.parse(JSON.stringify(state))); } catch (_) {}
    }
    function library() { try { return uniqueTracks(getLibrary()); } catch (_) { return []; } }
    function allSaved() {
      const items = library();
      return items.concat(state.disliked.map(function (key) {
        return { id: key, title: key.split('|').slice(1).join('|'), artist: '' };
      }));
    }
    function historyKeys() {
      const keys = new Set();
      state.recent.forEach(function (entry) { if (entry.key) keys.add(entry.key); });
      (Array.isArray(getHistory()) ? getHistory() : []).forEach(function (track) {
        const key = canonicalKey(track.artist, track.title);
        if (key && key !== '|') keys.add(key);
      });
      return keys;
    }
    function exclusionIndex() { return buildLibraryExclusionIndex(allSaved()); }
    function currentFilters() { return Object.assign({}, state.filters); }
    function setFilters(filters) {
      const next = Object.assign({}, state.filters, filters || {});
      state.filters = {
        mood: Object.prototype.hasOwnProperty.call(MOODS, next.mood) ? next.mood : 'ANY',
        character: Object.prototype.hasOwnProperty.call(CHARACTERS, next.character) ? next.character : 'MIX',
        language: Object.prototype.hasOwnProperty.call(LANGUAGES, next.language) ? next.language : 'ALL',
      };
      persist();
      return currentFilters();
    }
    function setSeedTracks(ids) {
      const available = new Set(library().map(function (track) { return clean(track.id); }));
      state.seedIds = Array.from(new Set((Array.isArray(ids) ? ids : []).map(clean).filter(function (id) { return id && available.has(id); })));
      persist();
      return state.seedIds.slice();
    }
    function seedTracks() {
      const ids = new Set(state.seedIds);
      return library().filter(function (track) { return ids.has(clean(track.id)); });
    }
    function remember(track) {
      const key = canonicalKey(track && track.artist, track && track.title);
      if (!key || key === '|') return;
      state.recent = [{ key: key, id: trackIdentity(track), at: Date.now() }]
        .concat(state.recent.filter(function (entry) { return entry.key !== key; }))
        .slice(0, MAX_HISTORY_KEYS);
      persist();
    }
    function isExcluded(track, index, recent) {
      if (!track || !clean(track.title) || !trackIdentity(track)) return true;
      const id = trackIdentity(track);
      if (index.remoteIds.has(id)) return true;
      const key = canonicalKey(track.artist, track.title);
      const core = normalizeCoreTitle(track.title);
      if (!core || recent.has(key) || state.disliked.includes(key)) return true;
      if (index.strictCoreTitles.has(core)) return true;
      const tokens = normalizeArtistTokens(track.artist);
      for (const token of tokens) {
        if (index.artistTitleKeys.has(token + '|' + core)) return true;
        if (index.titlesByArtist.has(token) && index.titlesByArtist.get(token).has(core)) return true;
      }
      const language = state.filters.language;
      // Mood and character shape the discovery queries; language is a strict result filter.
      if (!matchesLanguage(track, language)) return true;
      if (sessionIds.has(id) || sessionIds.has(key)) return true;
      return false;
    }
    function buildQueries() {
      return buildWaveQueries({
        library: library(),
        seeds: seedTracks(),
        mood: state.filters.mood,
        character: state.filters.character,
        language: state.filters.language,
        batchIndex: batchIndex,
        dislikedKeys: new Set(state.disliked),
        random: random,
      });
    }
    async function collectCandidates(targetCount) {
      const found = [];
      const seen = new Set();
      const index = exclusionIndex();
      const recent = historyKeys();
      const queries = buildQueries();
      for (const query of queries) {
        if (found.length >= targetCount) break;
        try {
          const result = await search(query);
          const items = Array.isArray(result) ? result : (Array.isArray(result && result.results) ? result.results : []);
          const filtered = items.filter(function (track) { return !isExcluded(track, index, recent); });
          filtered.forEach(function (track) {
            if (found.length >= targetCount) return;
            const id = trackIdentity(track), key = canonicalKey(track.artist, track.title);
            if (!id || seen.has(id) || seen.has(key)) return;
            seen.add(id); seen.add(key); found.push(track);
          });
        } catch (_) { /* A failed source/query must not stop the rest of the wave. */ }
      }
      batchIndex += 1;
      state.batchIndex = batchIndex;
      return found;
    }
    function queueState() {
      const player = getPlayer();
      if (!player || !Array.isArray(player.queue)) return null;
      return {
        player: player,
        queue: player.queue,
        remaining: Math.max(0, player.queue.length - Number(player.index) - 1),
      };
    }
    function refill() {
      if (!active || busy) return Promise.resolve([]);
      const before = queueState();
      if (!before || before.queue !== queueRef || before.remaining > 3) return Promise.resolve([]);
      busy = true;
      return collectCandidates(12).then(function (tracks) {
        const after = queueState();
        if (!active || !after || after.queue !== queueRef || after.queue !== before.queue) return [];
        const additions = tracks.filter(function (track) {
          const id = trackIdentity(track), key = canonicalKey(track.artist, track.title);
          return id && !sessionIds.has(id) && !sessionIds.has(key);
        });
        additions.forEach(function (track) {
          sessionIds.add(trackIdentity(track));
          sessionIds.add(canonicalKey(track.artist, track.title));
          remember(track);
        });
        if (additions.length) {
          after.queue.push.apply(after.queue, additions);
          onQueueChange();
        } else if (batchIndex > 5) {
          // No matching results across several batches: avoid a silent request loop.
          active = false;
        }
        return additions;
      }).finally(function () { busy = false; });
    }
    async function start() {
      active = false; queueRef = null; busy = false; sessionIds = new Set();
      batchIndex = 0; state.batchIndex = 0; persist();
      const tracks = await collectCandidates(2);
      if (!tracks.length) return { ok: false, count: 0 };
      tracks.forEach(function (track) {
        sessionIds.add(trackIdentity(track));
        sessionIds.add(canonicalKey(track.artist, track.title));
        remember(track);
      });
      playQueue(tracks, 0);
      const current = queueState();
      queueRef = current ? current.queue : null;
      active = !!queueRef;
      if (active && current.remaining <= 3) refill();
      return { ok: true, count: tracks.length };
    }
    function onPlayerChange() {
      if (!active) return;
      const current = queueState();
      if (!current || current.queue !== queueRef) { active = false; queueRef = null; return; }
      const track = getPlayer().current;
      if (track) {
        const id = trackIdentity(track), key = canonicalKey(track.artist, track.title);
        if (!sessionIds.has(id) && !sessionIds.has(key)) { active = false; queueRef = null; return; }
        remember(track);
      }
      if (current.remaining <= 3) refill();
    }
    function dislikeCurrent() {
      const player = getPlayer();
      const track = player && player.current;
      if (!track) return false;
      const key = canonicalKey(track.artist, track.title);
      if (!key || key === '|') return false;
      state.disliked = Array.from(new Set(state.disliked.concat([key]))).slice(-500);
      persist();
      const queue = player && Array.isArray(player.queue) ? player.queue : [];
      let index = Number(player && player.index);
      if (!Number.isInteger(index) || queue[index] !== track) {
        index = queue.findIndex(function (item) {
          return trackIdentity(item) === trackIdentity(track) || canonicalKey(item && item.artist, item && item.title) === key;
        });
      }
      if (index >= 0) {
        queue.splice(index, 1);
        player.index = index - 1;
      }
      if (typeof io.next === 'function') io.next();
      return true;
    }
    function getDailyMixes() {
      const tracks = library();
      const history = Array.isArray(getHistory()) ? getHistory() : [];
      const favoriteTracks = tracks.filter(function (track) { return track.isFavorite || (io.isFavorite && io.isFavorite(track)); });
      const localTracks = tracks.filter(function (track) { return !!track.localFileId || /download|local/i.test(clean(track.source)); });
      const current = io.now ? io.now() : Date.now();
      const localDate = new Date(current);
      let seed = localDate.getFullYear() * 10000 + (localDate.getMonth() + 1) * 100 + localDate.getDate();
      const dailyRandom = function () { seed = (seed * 9301 + 49297) % 233280; return seed / 233280; };
      return generateDailyMixes({ library: uniqueTracks(tracks.concat(history)), history: history, favorites: favoriteTracks, downloads: localTracks, now: current, random: dailyRandom });
    }
    function getState() {
      return {
        filters: currentFilters(),
        seedIds: state.seedIds.slice(),
        recent: state.recent.slice(),
        disliked: state.disliked.slice(),
        batchIndex: batchIndex,
        active: active,
      };
    }
    function homeHtml(esc) {
      const e = typeof esc === 'function' ? esc : function (s) { return String(s); };
      const tracks = library();
      const selected = new Set(state.seedIds);
      const mixes = getDailyMixes();
      const moodOptions = Object.keys(MOODS).map(function (key) {
        return '<option value="' + key + '"' + (state.filters.mood === key ? ' selected' : '') + '>' + e(MOODS[key].label) + '</option>';
      }).join('');
      const characterOptions = Object.keys(CHARACTERS).map(function (key) {
        return '<option value="' + key + '"' + (state.filters.character === key ? ' selected' : '') + '>' + e(CHARACTERS[key]) + '</option>';
      }).join('');
      const languageOptions = Object.keys(LANGUAGES).map(function (key) {
        return '<option value="' + key + '"' + (state.filters.language === key ? ' selected' : '') + '>' + e(LANGUAGES[key]) + '</option>';
      }).join('');
      const seedRows = tracks.map(function (track) {
        return '<label class="wave-seed"><input type="checkbox" data-wave-seed="' + e(track.id) + '"' +
          (selected.has(clean(track.id)) ? ' checked' : '') +
          '><span><b>' + e(track.title) + '</b><small>' + e(track.artist) + '</small></span></label>';
      }).join('');
      const mixCards = mixes.map(function (mix) {
        return '<button class="wave-mix-card" type="button" data-action="wave-play-mix" data-mix-id="' + e(mix.id) + '" style="--mix-accent:' + e(mix.accent) + '">' +
          '<span class="wave-mix-icon">♫</span><b>' + e(mix.title) + '</b><small>' + e(mix.subtitle) + '</small><span class="wave-mix-count">' + mix.tracks.length + ' треков</span></button>';
      }).join('');
      return '<section class="card wave-panel">' +
        '<div class="section-head"><div><h2>〰 Моя волна</h2><p class="note">Музыка, которая открывает новое и не повторяет вашу библиотеку.</p></div>' +
        '<button class="btn primary small" type="button" data-action="wave-start">▶ Запустить</button></div>' +
        '<div class="wave-filters">' +
        '<label>Настроение<select class="input" data-wave-filter="mood">' + moodOptions + '</select></label>' +
        '<label>Характер<select class="input" data-wave-filter="character">' + characterOptions + '</select></label>' +
        '<label>Язык<select class="input" data-wave-filter="language">' + languageOptions + '</select></label></div>' +
        '<details class="wave-seeds"><summary>Опорные треки (' + selected.size + ')</summary>' +
        '<div class="wave-seed-list">' + (seedRows || '<p class="note">Добавьте музыку в избранное или плейлист — она появится здесь.</p>') + '</div></details>' +
        (active ? '<button class="btn small" type="button" data-action="wave-dislike-current">Не нравится этот трек</button>' : '') +
        '<div class="section-head wave-mixes-head"><h3>Миксы дня</h3></div>' +
        '<div class="wave-mixes">' + (mixCards || '<p class="note">Слушайте музыку и сохраняйте любимые треки — здесь появятся ваши подборки.</p>') + '</div>' +
        '<div class="row wrap wave-tools"><button class="btn small" type="button" data-action="open-wrapped">Vibe Wrapped</button>' +
        '<button class="btn small" type="button" data-action="open-ambient">Фоновые звуки</button></div></section>';
    }
    return {
      start: start,
      refill: refill,
      onPlayerChange: onPlayerChange,
      setFilters: setFilters,
      setSeedTracks: setSeedTracks,
      getState: getState,
      getDailyMixes: getDailyMixes,
      dislikeCurrent: dislikeCurrent,
      homeHtml: homeHtml,
      stop: function () { active = false; queueRef = null; },
    };
  }

  return {
    MAX_HISTORY_KEYS: MAX_HISTORY_KEYS,
    MOODS: MOODS,
    CHARACTERS: CHARACTERS,
    LANGUAGES: LANGUAGES,
    normalizeCoreTitle: normalizeCoreTitle,
    normalizeArtistTokens: normalizeArtistTokens,
    canonicalKey: canonicalKey,
    buildLibraryExclusionIndex: buildLibraryExclusionIndex,
    buildWaveQueries: buildWaveQueries,
    generateDailyMixes: generateDailyMixes,
    createWaveEngine: createWaveEngine,
  };
});
