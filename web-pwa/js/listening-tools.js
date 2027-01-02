/* VibeMusic PWA — local listening statistics and procedural ambient sounds. */
(function attachListeningTools(root, factory) {
  'use strict';
  const api = factory();
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (root && root.VM) {
    root.VM.createListeningStats = api.createListeningStats;
    root.VM.createAmbientMixer = api.createAmbientMixer;
    root.VM.buildVibeWrapped = api.buildVibeWrapped;
    root.VM.splitArtists = api.splitArtists;
    root.VM.normalizeArtistKey = api.normalizeArtistKey;
    root.VM.listeningTools = { wrappedHtml: api.wrappedHtml, ambientHtml: api.ambientHtml };
  }
})(typeof window !== 'undefined' ? window : globalThis, function listeningToolsFactory() {
  'use strict';

  const DAY = 24 * 60 * 60 * 1000;
  const MAX_EVENTS = 12000;
  const SOUND_NAMES = ['rain', 'vinyl', 'fire', 'wind'];
  const SOUND_LABELS = {
    rain: 'Дождь', vinyl: 'Виниловый треск', fire: 'Камин', wind: 'Ночной ветер',
  };

  function safeText(value) { return String(value == null ? '' : value).trim(); }
  function clone(value) { return JSON.parse(JSON.stringify(value)); }
  function normalizeStats(raw) {
    const source = raw && typeof raw === 'object' && !Array.isArray(raw) ? raw : {};
    return {
      version: 1,
      events: (Array.isArray(source.events) ? source.events : []).filter(function (event) {
        return event && typeof event === 'object' && safeText(event.trackId) && Number(event.startedAt) > 0;
      }).slice(-MAX_EVENTS).map(function (event) {
        return {
          trackId: safeText(event.trackId).slice(0, 300),
          title: safeText(event.title).slice(0, 300),
          artist: safeText(event.artist).slice(0, 300),
          startedAt: Math.max(0, Number(event.startedAt) || 0),
          listenedMs: Math.max(0, Math.min(24 * 60 * 60 * 1000, Number(event.listenedMs) || 0)),
        };
      }),
    };
  }
  function eventTrackKey(track) {
    return safeText(track && (track.id || track.providerTrackId || track.title + '|' + track.artist));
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
  function normalizeArtistKey(name) {
    const cleaned = safeText(name).replace(/\s*-\s*topic$/i, '').replace(/\bvevo$/i, '').trim().toLowerCase();
    return ARTIST_ALIASES[cleaned] || cleaned;
  }
  function splitArtists(raw) {
    const cleanedRaw = safeText(raw).replace(/\s*-\s*topic$/i, '').replace(/\bvevo$/i, '').trim();
    if (!cleanedRaw) return [];
    if (SINGLE_BAND_WHITELIST.has(cleanedRaw.toLowerCase())) return [cleanedRaw];
    const tokens = cleanedRaw
      .split(/\s*(?:,|;|\/|×|\+|&|\bfeat\.?\b|\bft\.?\b|\bfeaturing\b|\band\b|\s+[xх]\s+|\s+и\s+)\s*/i)
      .map(function (part) {
        return safeText(part).replace(/^[\s()[\],;&+/]+|[\s()[\],;&+/]+$/g, '');
      })
      .filter(function (part) {
        if (!part) return false;
        const low = part.toLowerCase();
        return low !== 'unknown' && low !== 'unknown artist' && !low.includes('неизвестный');
      });
    const seen = new Set();
    const out = [];
    tokens.forEach(function (tok) {
      const key = tok.toLowerCase();
      if (!seen.has(key)) {
        seen.add(key);
        out.push(tok);
      }
    });
    return out;
  }

  function buildVibeWrapped(history, stats, periodDays, now) {
    const days = [7, 30, 365].includes(Number(periodDays)) ? Number(periodDays) : 30;
    const timestamp = Number(now) || Date.now();
    const from = timestamp - days * DAY;
    const recentHistory = (Array.isArray(history) ? history : []).filter(function (entry) {
      const playedAt = Number(entry && entry.playedAt) || 0;
      return playedAt >= from && playedAt <= timestamp;
    });
    const data = normalizeStats(stats);
    const recentEvents = data.events.filter(function (event) { return event.startedAt >= from && event.startedAt <= timestamp; });
    const actualMs = recentEvents.reduce(function (sum, event) { return sum + event.listenedMs; }, 0);
    const approximateMs = recentHistory.reduce(function (sum, entry) {
      return sum + Math.min(Math.max(0, Number(entry.durationMs) || 0), 30 * 60 * 1000);
    }, 0);
    const estimated = actualMs <= 0;
    const listenedMs = estimated ? approximateMs : actualMs;
    const artists = new Map(), tracks = new Map();
    const playGroups = new Map();
    function registerPlay(track, trackKey, sourceName) {
      const key = safeText(trackKey) || (safeText(track.artist) + '|' + safeText(track.title));
      let group = playGroups.get(key);
      if (!group) {
        group = { track: track, eventCount: 0, historyCount: 0 };
        playGroups.set(key, group);
      }
      if (sourceName === 'events') group.eventCount += 1;
      else group.historyCount += 1;
    }
    function addPlay(track, trackKey, count) {
      const artistName = safeText(track.artist) || 'Неизвестный исполнитель';
      const trackName = safeText(track.title) || 'Без названия';
      const key = safeText(trackKey) || (artistName + '|' + trackName);
      tracks.set(key, {
        id: key, title: trackName, artist: artistName,
        artworkUrl: safeText(track.artworkUrl), plays: count,
      });
      const individualArtists = splitArtists(artistName);
      const list = individualArtists.length ? individualArtists : [artistName];
      list.forEach(function (solo) {
        const normKey = normalizeArtistKey(solo);
        let agg = artists.get(normKey);
        if (!agg) {
          agg = { plays: 0, forms: new Map() };
          artists.set(normKey, agg);
        }
        agg.plays += count;
        agg.forms.set(solo, (agg.forms.get(solo) || 0) + count);
      });
    }
    // Detailed local listening events cover the full year; collection history
    // supplements the count when it contains more recent plays of the same track.
    recentEvents.forEach(function (event) { registerPlay(event, event.trackId, 'events'); });
    recentHistory.forEach(function (entry) {
      const key = safeText(entry.id) || (safeText(entry.artist) + '|' + safeText(entry.title));
      registerPlay(entry, key, 'history');
    });
    let aggregatedPlayCount = 0;
    playGroups.forEach(function (group, key) {
      const count = Math.max(group.eventCount, group.historyCount);
      aggregatedPlayCount += count;
      addPlay(group.track, key, count);
    });
    const topArtists = Array.from(artists.values())
      .map(function (agg) {
        let bestName = '';
        let bestScore = -1;
        agg.forms.forEach(function (freq, form) {
          const hasUpper = form !== form.toLowerCase() ? 0.25 : 0;
          if (freq + hasUpper > bestScore) {
            bestScore = freq + hasUpper;
            bestName = form;
          }
        });
        return { name: bestName, plays: agg.plays };
      })
      .sort(function (a, b) { return b.plays - a.plays || a.name.localeCompare(b.name); })
      .slice(0, 5);
    const topTracks = Array.from(tracks.values())
      .sort(function (a, b) { return b.plays - a.plays || a.title.localeCompare(b.title); })
      .slice(0, 5);
    return {
      periodDays: days,
      from: from,
      to: timestamp,
      hours: listenedMs / (60 * 60 * 1000),
      listenedMs: listenedMs,
      estimated: estimated,
      playCount: aggregatedPlayCount,
      uniqueTracks: tracks.size,
      topArtists: topArtists,
      topTracks: topTracks,
    };
  }

  function createListeningStats(options) {
    const io = options || {};
    const load = typeof io.load === 'function' ? io.load : function () { return null; };
    const save = typeof io.save === 'function' ? io.save : function () {};
    const now = typeof io.now === 'function' ? io.now : Date.now;
    let data;
    try { data = normalizeStats(load()); } catch (_) { data = normalizeStats(null); }
    let previous = null;
    let currentSession = null;

    function persist() { try { save(clone(data)); } catch (_) {} }
    function resetClock() { previous = null; currentSession = null; }
    function recordProgress(track, currentTime, playing) {
      if (!track || !playing) { resetClock(); return 0; }
      const id = eventTrackKey(track);
      const position = Number(currentTime);
      const wall = now();
      if (!id || !Number.isFinite(position) || position < 0) { resetClock(); return 0; }
      if (!previous || previous.id !== id) {
        currentSession = { id: id, startedAt: wall };
        previous = { id: id, position: position, wall: wall };
        return 0;
      }
      const audioDelta = position - previous.position;
      const wallDelta = wall - previous.wall;
      previous = { id: id, position: position, wall: wall };
      if (audioDelta <= 0 || audioDelta > 5 || wallDelta <= 0 || wallDelta > 10000) return 0;
      const accepted = Math.min(audioDelta * 1000, wallDelta + 650, 4200);
      if (accepted <= 0) return 0;
      let event = data.events[data.events.length - 1];
      if (!event || event.trackId !== id || event.startedAt !== currentSession.startedAt) {
        event = {
          trackId: id,
          title: safeText(track.title).slice(0, 300),
          artist: safeText(track.artist).slice(0, 300),
          startedAt: currentSession.startedAt,
          listenedMs: 0,
        };
        data.events.push(event);
      }
      event.listenedMs += accepted;
      if (track.title) event.title = safeText(track.title).slice(0, 300);
      if (track.artist) event.artist = safeText(track.artist).slice(0, 300);
      if (data.events.length > MAX_EVENTS) data.events = data.events.slice(-MAX_EVENTS);
      persist();
      return accepted;
    }
    function onPlaybackChange(track, playing) {
      if (!track || !playing) resetClock();
    }
    function getData() { return clone(data); }
    function getWrapped(history, periodDays) { return buildVibeWrapped(history, data, periodDays, now()); }
    return {
      recordProgress: recordProgress,
      onPlaybackChange: onPlaybackChange,
      reset: resetClock,
      getData: getData,
      getWrapped: getWrapped,
    };
  }

  function makeNoiseBuffer(context, seconds, color) {
    const rate = context.sampleRate || 44100;
    const length = Math.max(1, Math.floor(rate * seconds));
    const buffer = context.createBuffer(1, length, rate);
    const channel = buffer.getChannelData(0);
    let last = 0;
    for (let i = 0; i < length; i++) {
      const white = Math.random() * 2 - 1;
      if (color === 'brown') {
        last = (last + 0.02 * white) / 1.02;
        channel[i] = last * 3.5;
      } else if (color === 'pink') {
        last = 0.985 * last + 0.015 * white;
        channel[i] = last * 2.2;
      } else channel[i] = white;
    }
    return buffer;
  }

  function createAmbientMixer(options) {
    const io = options || {};
    const load = typeof io.load === 'function' ? io.load : function () { return null; };
    const save = typeof io.save === 'function' ? io.save : function () {};
    const makeContext = typeof io.contextFactory === 'function' ? io.contextFactory : function () {
      const Ctor = (typeof window !== 'undefined' && (window.AudioContext || window.webkitAudioContext)) ||
        (typeof globalThis !== 'undefined' && (globalThis.AudioContext || globalThis.webkitAudioContext));
      return Ctor ? new Ctor() : null;
    };
    let saved = {};
    try { saved = load() || {}; } catch (_) {}
    const levels = {};
    SOUND_NAMES.forEach(function (name) {
      levels[name] = Math.max(0, Math.min(1, Number(saved.levels && saved.levels[name]) || 0));
    });
    let context = null;
    let active = false;
    let nodes = null;
    let crackleTimer = null;

    function persist() { try { save({ version: 1, levels: Object.assign({}, levels) }); } catch (_) {} }
    function connectNoise(color, filterType, frequency, gainValue) {
      const source = context.createBufferSource();
      source.buffer = makeNoiseBuffer(context, 4, color);
      source.loop = true;
      const filter = context.createBiquadFilter();
      filter.type = filterType;
      filter.frequency.value = frequency;
      const gain = context.createGain();
      gain.gain.value = gainValue;
      source.connect(filter);
      filter.connect(gain);
      gain.connect(context.destination);
      source.start();
      return { source: source, filter: filter, gain: gain };
    }
    function buildGraph() {
      if (nodes || !context) return;
      const rain = connectNoise('white', 'bandpass', 2400, 0);
      const rainLow = context.createBiquadFilter();
      rainLow.type = 'highpass'; rainLow.frequency.value = 450;
      rain.filter.disconnect(); rain.source.disconnect();
      rain.source.connect(rainLow); rainLow.connect(rain.filter); rain.filter.connect(rain.gain);
      const vinyl = connectNoise('pink', 'highpass', 950, 0);
      const vinylLow = context.createBiquadFilter();
      vinylLow.type = 'lowpass'; vinylLow.frequency.value = 7600;
      vinyl.filter.disconnect(); vinyl.source.disconnect();
      vinyl.source.connect(vinyl.filter); vinyl.filter.connect(vinylLow); vinylLow.connect(vinyl.gain);
      const fire = connectNoise('brown', 'lowpass', 520, 0);
      const wind = connectNoise('brown', 'lowpass', 360, 0);
      const lfo = context.createOscillator();
      const lfoGain = context.createGain();
      lfo.type = 'sine'; lfo.frequency.value = 0.075; lfoGain.gain.value = 120;
      lfo.connect(lfoGain); lfoGain.connect(wind.filter.frequency); lfo.start();
      nodes = { rain: rain, vinyl: vinyl, fire: fire, wind: wind, lfo: lfo, lfoGain: lfoGain };
      SOUND_NAMES.forEach(function (name) { nodes[name].gain.gain.value = levels[name] * 0.24; });
    }
    function setCrackleTimer() {
      if (crackleTimer || !context || !nodes) return;
      crackleTimer = setInterval(function () {
        if (!active || !context || !nodes) return;
        ['vinyl', 'fire'].forEach(function (name) {
          if (levels[name] <= 0.005 || Math.random() > (name === 'fire' ? 0.36 : 0.18)) return;
          const source = context.createBufferSource();
          source.buffer = makeNoiseBuffer(context, 0.035, 'white');
          const filter = context.createBiquadFilter();
          filter.type = 'bandpass';
          filter.frequency.value = name === 'fire' ? 1200 + Math.random() * 1800 : 2400 + Math.random() * 3800;
          const gain = context.createGain();
          const peak = (name === 'fire' ? 0.035 : 0.018) * levels[name];
          gain.gain.setValueAtTime(0.0001, context.currentTime);
          gain.gain.exponentialRampToValueAtTime(Math.max(0.0002, peak), context.currentTime + 0.004);
          gain.gain.exponentialRampToValueAtTime(0.0001, context.currentTime + 0.035);
          source.connect(filter); filter.connect(gain); gain.connect(context.destination);
          source.start(); source.stop(context.currentTime + 0.04);
        });
      }, 120);
    }
    async function start() {
      if (!context) {
        try { context = makeContext(); } catch (_) { context = null; }
      }
      if (!context) return false;
      buildGraph();
      try { await context.resume(); } catch (_) { return false; }
      active = true;
      setCrackleTimer();
      return true;
    }
    function setLevel(name, value) {
      if (!SOUND_NAMES.includes(name)) return false;
      levels[name] = Math.max(0, Math.min(1, Number(value) || 0));
      persist();
      if (nodes) nodes[name].gain.gain.setTargetAtTime(levels[name] * 0.24, context.currentTime, 0.035);
      if (levels[name] > 0 && !active) return start();
      return true;
    }
    async function stop() {
      active = false;
      if (crackleTimer) { clearInterval(crackleTimer); crackleTimer = null; }
      if (context && context.state === 'running') {
        try { await context.suspend(); } catch (_) {}
      }
      return true;
    }
    function getState() {
      const available = !!context || (typeof window !== 'undefined' && !!(window.AudioContext || window.webkitAudioContext)) ||
        (typeof globalThis !== 'undefined' && !!(globalThis.AudioContext || globalThis.webkitAudioContext));
      return { active: active, levels: Object.assign({}, levels), supported: available };
    }
    function close() {
      stop();
      if (context) { try { context.close(); } catch (_) {} }
      context = null; nodes = null;
    }
    return { start: start, stop: stop, setLevel: setLevel, getState: getState, close: close };
  }

  function wrappedHtml(history, stats, periodDays, esc) {
    const e = typeof esc === 'function' ? esc : function (s) { return String(s); };
    const result = buildVibeWrapped(history, stats, periodDays);
    const periods = [7, 30, 365].map(function (days) {
      return '<button class="chip ' + (days === result.periodDays ? 'active' : '') + '" type="button" data-action="wrapped-period" data-days="' + days + '">' +
        (days === 365 ? 'Год' : days + ' дней') + '</button>';
    }).join('');
    const artistRows = result.topArtists.map(function (artist, index) {
      return '<div class="wrapped-rank"><span>' + (index + 1) + '</span><b>' + e(artist.name) + '</b><small>' + artist.plays + ' треков</small></div>';
    }).join('');
    const trackRows = result.topTracks.map(function (track, index) {
      const artwork = /^https?:\/\//i.test(track.artworkUrl) ? '<img src="' + e(track.artworkUrl) + '" alt="">' : '<span>♫</span>';
      return '<div class="wrapped-track"><span class="wrapped-track-rank">' + (index + 1) + '</span><div class="wrapped-art">' + artwork + '</div><div class="wrapped-track-meta"><b>' + e(track.title) + '</b><small>' + e(track.artist) + '</small></div><strong>' + track.plays + '×</strong></div>';
    }).join('');
    return '<div class="wrapped-modal"><div class="wrapped-cover">' +
      '<span class="wrapped-kicker">ВАША МУЗЫКАЛЬНАЯ ИСТОРИЯ</span><h2>Vibe Wrapped</h2>' +
      '<p>Звуки, к которым вы возвращались.</p><div class="wrapped-periods">' + periods + '</div></div>' +
      '<div class="wrapped-metrics"><article><strong>' + result.hours.toFixed(1).replace('.', ',') + '</strong><span>часов прослушивания' + (result.estimated ? ' · оценка' : '') + '</span></article>' +
      '<article><strong>' + result.playCount + '</strong><span>включений</span></article><article><strong>' + result.uniqueTracks + '</strong><span>разных треков</span></article></div>' +
      '<section class="wrapped-section"><h3>Ваши любимые исполнители</h3>' + (artistRows || '<p class="note">Здесь появятся исполнители из вашей истории.</p>') + '</section>' +
      '<section class="wrapped-section"><h3>Чаще всего звучали</h3>' + (trackRows || '<p class="note">История прослушивания пока пуста.</p>') + '</section>' +
      '<p class="wrapped-footnote">' + (result.estimated
        ? 'Часы оценены по длительности треков в истории. Более точная статистика появится по мере прослушивания в приложении.'
        : 'Время рассчитано по фактическому воспроизведению на этом устройстве.') + '</p>' +
      '<button class="btn block" type="button" data-action="modal-close">Закрыть</button></div>';
  }

  function ambientHtml(mixer, esc) {
    const e = typeof esc === 'function' ? esc : function (s) { return String(s); };
    const state = mixer && typeof mixer.getState === 'function'
      ? mixer.getState() : { active: false, levels: { rain: 0, vinyl: 0, fire: 0, wind: 0 } };
    const controls = SOUND_NAMES.map(function (name) {
      const value = Number(state.levels[name]) || 0;
      return '<label class="ambient-control"><span class="ambient-icon">' +
        ({ rain: '☔', vinyl: '◉', fire: '♨', wind: '✧' }[name]) + '</span><span class="ambient-control-main"><span class="ambient-control-title">' +
        e(SOUND_LABELS[name]) + '</span><input type="range" min="0" max="1" step="0.01" value="' + value.toFixed(2) +
        '" data-ambient-level="' + name + '" aria-label="' + e(SOUND_LABELS[name]) + '"></span><output data-ambient-value="' + name + '">' +
        Math.round(value * 100) + '%</output></label>';
    }).join('');
    return '<div class="ambient-modal"><div class="ambient-cover"><span>ТИХИЙ ФОН ДЛЯ ВАШЕГО МОМЕНТА</span><h2>Фоновые звуки</h2><p>Смешайте звуки дождя, винила, камина и ночного ветра.</p></div>' +
      '<div class="ambient-controls">' + controls + '</div><div class="row wrap">' +
      '<button class="btn primary" type="button" data-action="ambient-toggle">' + (state.active ? 'Пауза' : 'Включить звуки') + '</button>' +
      '<button class="btn" type="button" data-action="ambient-stop">Выключить всё</button></div>' +
      '<p class="note ambient-note">Звуки создаются прямо в приложении. Дополнительные аудиофайлы не нужны.</p>' +
      '<button class="btn block" type="button" data-action="modal-close">Закрыть</button></div>';
  }

  return {
    splitArtists: splitArtists,
    normalizeArtistKey: normalizeArtistKey,
    buildVibeWrapped: buildVibeWrapped,
    createListeningStats: createListeningStats,
    createAmbientMixer: createAmbientMixer,
    wrappedHtml: wrappedHtml,
    ambientHtml: ambientHtml,
    SOUND_NAMES: SOUND_NAMES,
    SOUND_LABELS: SOUND_LABELS,
  };
});
