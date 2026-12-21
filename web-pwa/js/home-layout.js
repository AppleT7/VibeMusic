/* VibeMusic PWA — portable Home screen presets and local layout storage. */
(function attachHomeLayout(root, factory) {
  'use strict';
  const api = factory();
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (root && root.VM) {
    let storage = null;
    try { storage = root.localStorage; } catch (_) {}
    root.VM.homeLayout = api.createStore(storage);
  }
})(typeof window !== 'undefined' ? window : null, function homeLayoutFactory() {
  'use strict';

  const STORAGE_KEY = 'vm.homeLayout.v1';
  const DEFAULT_ORDER = Object.freeze([
    'WAVE', 'SHORTCUTS', 'MIXES', 'RECENT',
    'DOWNLOADED', 'ADDED', 'RECOMMENDATIONS', 'CHARTS'
  ]);
  const SECTIONS = Object.freeze([
    Object.freeze({ id: 'WAVE', label: 'Моя волна' }),
    Object.freeze({ id: 'SHORTCUTS', label: 'Быстрый доступ' }),
    Object.freeze({ id: 'MIXES', label: 'Миксы дня' }),
    Object.freeze({ id: 'RECENT', label: 'Недавно слушали' }),
    Object.freeze({ id: 'DOWNLOADED', label: 'Скачано для офлайна' }),
    Object.freeze({ id: 'ADDED', label: 'Недавно добавленные' }),
    Object.freeze({ id: 'RECOMMENDATIONS', label: 'Новое по вкусу' }),
    Object.freeze({ id: 'CHARTS', label: 'Чарты мира и РФ' })
  ]);

  const PRESETS = Object.freeze({
    VIBEMUSIC: Object.freeze({
      label: 'VibeMusic', headerStyle: 'GREETING', waveStyle: 'GLASS_CARD',
      shortcutsStyle: 'TILES_2X2', cardsStyle: 'STANDARD',
      sectionOrder: DEFAULT_ORDER
    }),
    SPOTIFY: Object.freeze({
      label: 'Spotify', headerStyle: 'SPOTIFY_PILLS', waveStyle: 'COMPACT_BAR',
      shortcutsStyle: 'SPOTIFY_GRID_2X3', cardsStyle: 'SPOTIFY_SQUARES',
      sectionOrder: Object.freeze(['SHORTCUTS', 'MIXES', 'RECENT', 'WAVE', 'RECOMMENDATIONS', 'DOWNLOADED', 'ADDED', 'CHARTS'])
    }),
    SOUNDCLOUD: Object.freeze({
      label: 'SoundCloud', headerStyle: 'SOUNDCLOUD_TABS', waveStyle: 'COMPACT_BAR',
      shortcutsStyle: 'SOUNDCLOUD_FEED', cardsStyle: 'SOUNDCLOUD_DENSE',
      sectionOrder: Object.freeze(['SHORTCUTS', 'CHARTS', 'RECENT', 'MIXES', 'WAVE', 'RECOMMENDATIONS', 'DOWNLOADED', 'ADDED'])
    }),
    YANDEX: Object.freeze({
      label: 'Яндекс Музыка', headerStyle: 'YANDEX_MINIMAL', waveStyle: 'YANDEX_HERO',
      shortcutsStyle: 'PILL_STRIP', cardsStyle: 'YANDEX_BENTO',
      sectionOrder: Object.freeze(['WAVE', 'SHORTCUTS', 'MIXES', 'RECENT', 'CHARTS', 'RECOMMENDATIONS', 'DOWNLOADED', 'ADDED'])
    }),
    APPLE: Object.freeze({
      label: 'Apple Music', headerStyle: 'APPLE_EDITORIAL', waveStyle: 'COMPACT_BAR',
      shortcutsStyle: 'PILL_STRIP', cardsStyle: 'APPLE_SHOWCASE',
      sectionOrder: Object.freeze(['MIXES', 'RECENT', 'SHORTCUTS', 'RECOMMENDATIONS', 'DOWNLOADED', 'ADDED', 'WAVE', 'CHARTS'])
    }),
    DEEZER: Object.freeze({
      label: 'Deezer', headerStyle: 'GREETING', waveStyle: 'DEEZER_FLOW',
      shortcutsStyle: 'PILL_STRIP', cardsStyle: 'YANDEX_BENTO',
      sectionOrder: Object.freeze(['WAVE', 'MIXES', 'SHORTCUTS', 'RECENT', 'CHARTS', 'RECOMMENDATIONS', 'DOWNLOADED', 'ADDED'])
    })
  });

  const VALID = Object.freeze({
    headerStyle: Object.freeze(['GREETING', 'SPOTIFY_PILLS', 'APPLE_EDITORIAL', 'SOUNDCLOUD_TABS', 'YANDEX_MINIMAL', 'MINIMAL']),
    waveStyle: Object.freeze(['GLASS_CARD', 'YANDEX_HERO', 'DEEZER_FLOW', 'COMPACT_BAR', 'HIDDEN']),
    shortcutsStyle: Object.freeze(['TILES_2X2', 'SPOTIFY_GRID_2X3', 'SOUNDCLOUD_FEED', 'PILL_STRIP', 'HIDDEN']),
    cardsStyle: Object.freeze(['STANDARD', 'SPOTIFY_SQUARES', 'APPLE_SHOWCASE', 'SOUNDCLOUD_DENSE', 'YANDEX_BENTO'])
  });

  function normalizePreset(value) {
    const key = String(value || '').trim().toUpperCase();
    return Object.prototype.hasOwnProperty.call(PRESETS, key) ? key : 'VIBEMUSIC';
  }

  function defaultConfig(preset) {
    const key = normalizePreset(preset);
    const item = PRESETS[key];
    return {
      headerStyle: item.headerStyle,
      waveStyle: item.waveStyle,
      shortcutsStyle: item.shortcutsStyle,
      cardsStyle: item.cardsStyle,
      sectionOrder: item.sectionOrder.slice(),
      hiddenSections: []
    };
  }

  function normalizeConfig(value, preset) {
    const base = defaultConfig(preset);
    const source = value && typeof value === 'object' && !Array.isArray(value) ? value : {};
    const validSections = new Set(DEFAULT_ORDER);
    const order = [];
    const candidates = Array.isArray(source.sectionOrder) ? source.sectionOrder : [];
    candidates.forEach(function (id) {
      const key = String(id || '').toUpperCase();
      if (validSections.has(key) && order.indexOf(key) < 0) order.push(key);
    });
    base.sectionOrder.forEach(function (id) {
      if (order.indexOf(id) < 0) order.push(id);
    });
    DEFAULT_ORDER.forEach(function (id) {
      if (order.indexOf(id) < 0) order.push(id);
    });
    const hidden = Array.isArray(source.hiddenSections) ? source.hiddenSections : [];
    const normalizedHidden = Array.from(new Set(hidden.map(function (id) {
      return String(id || '').toUpperCase();
    }).filter(function (id) { return validSections.has(id); })));
    return {
      headerStyle: VALID.headerStyle.indexOf(source.headerStyle) >= 0 ? source.headerStyle : base.headerStyle,
      waveStyle: VALID.waveStyle.indexOf(source.waveStyle) >= 0 ? source.waveStyle : base.waveStyle,
      shortcutsStyle: VALID.shortcutsStyle.indexOf(source.shortcutsStyle) >= 0 ? source.shortcutsStyle : base.shortcutsStyle,
      cardsStyle: VALID.cardsStyle.indexOf(source.cardsStyle) >= 0 ? source.cardsStyle : base.cardsStyle,
      sectionOrder: order,
      hiddenSections: normalizedHidden
    };
  }

  function moveSection(config, sectionId, direction, preset) {
    const next = normalizeConfig(config, preset);
    const index = next.sectionOrder.indexOf(String(sectionId || '').toUpperCase());
    const step = Number(direction) < 0 ? -1 : 1;
    const target = index + step;
    if (index < 0 || target < 0 || target >= next.sectionOrder.length) return next;
    const value = next.sectionOrder[index];
    next.sectionOrder[index] = next.sectionOrder[target];
    next.sectionOrder[target] = value;
    return next;
  }

  function setSectionVisible(config, sectionId, visible, preset) {
    const next = normalizeConfig(config, preset);
    const id = String(sectionId || '').toUpperCase();
    if (DEFAULT_ORDER.indexOf(id) < 0) return next;
    next.hiddenSections = visible
      ? next.hiddenSections.filter(function (item) { return item !== id; })
      : Array.from(new Set(next.hiddenSections.concat(id)));
    return next;
  }

  function setVariant(config, key, value, preset) {
    const next = normalizeConfig(config, preset);
    if (!Object.prototype.hasOwnProperty.call(VALID, key) || VALID[key].indexOf(value) < 0) return next;
    next[key] = value;
    return next;
  }

  function encodeConfig(config, preset) {
    const value = normalizeConfig(config, preset);
    return [
      'hl1', value.headerStyle, value.waveStyle, value.shortcutsStyle, value.cardsStyle,
      value.sectionOrder.join(','),
      DEFAULT_ORDER.filter(function (id) { return value.hiddenSections.indexOf(id) >= 0; }).join(',')
    ].join('|');
  }

  function decodeConfig(raw, preset) {
    const fallback = defaultConfig(preset);
    if (typeof raw !== 'string' || !raw.trim()) return fallback;
    const parts = raw.split('|');
    if (parts.length < 7 || parts[0] !== 'hl1') return fallback;
    if (VALID.headerStyle.indexOf(parts[1]) < 0 || VALID.waveStyle.indexOf(parts[2]) < 0 ||
        VALID.shortcutsStyle.indexOf(parts[3]) < 0 || VALID.cardsStyle.indexOf(parts[4]) < 0) return fallback;
    return normalizeConfig({
      headerStyle: parts[1],
      waveStyle: parts[2],
      shortcutsStyle: parts[3],
      cardsStyle: parts[4],
      sectionOrder: parts[5].split(','),
      hiddenSections: parts[6] ? parts[6].split(',') : []
    }, preset);
  }

  function createStore(storage) {
    function read() {
      try {
        if (!storage || typeof storage.getItem !== 'function') return {};
        const raw = storage.getItem(STORAGE_KEY);
        const value = raw ? JSON.parse(raw) : {};
        return value && typeof value === 'object' && !Array.isArray(value) ? value : {};
      } catch (_) { return {}; }
    }
    function write(value) {
      try {
        if (!storage || typeof storage.setItem !== 'function') return false;
        storage.setItem(STORAGE_KEY, JSON.stringify(value));
        return true;
      } catch (_) { return false; }
    }
    function getConfig(preset) {
      const key = normalizePreset(preset);
      const data = read();
      const saved = data.layouts && data.layouts[key];
      if (typeof saved === 'string') return decodeConfig(saved, key);
      return normalizeConfig(saved, key);
    }
    function update(preset, config) {
      const key = normalizePreset(preset);
      const data = read();
      const layouts = data.layouts && typeof data.layouts === 'object' && !Array.isArray(data.layouts)
        ? Object.assign({}, data.layouts) : {};
      const normalized = normalizeConfig(config, key);
      layouts[key] = normalized;
      write({ version: 1, layouts: layouts });
      return normalized;
    }
    function applyPreset(preset) {
      const key = normalizePreset(preset);
      return update(key, defaultConfig(key));
    }
    function move(preset, sectionId, direction) {
      return update(preset, moveSection(getConfig(preset), sectionId, direction, preset));
    }
    function setVisible(preset, sectionId, visible) {
      return update(preset, setSectionVisible(getConfig(preset), sectionId, visible, preset));
    }
    function setStyle(preset, key, value) {
      return update(preset, setVariant(getConfig(preset), key, value, preset));
    }
    function reset(preset) { return applyPreset(preset); }
    return Object.freeze({ getConfig: getConfig, update: update, applyPreset: applyPreset, move: move, setVisible: setVisible, setStyle: setStyle, reset: reset });
  }

  return Object.freeze({
    STORAGE_KEY: STORAGE_KEY, DEFAULT_ORDER: DEFAULT_ORDER, SECTIONS: SECTIONS, PRESETS: PRESETS, VALID: VALID,
    normalizePreset: normalizePreset, defaultConfig: defaultConfig, normalizeConfig: normalizeConfig,
    moveSection: moveSection, setSectionVisible: setSectionVisible, setVariant: setVariant,
    encodeConfig: encodeConfig, decodeConfig: decodeConfig, createStore: createStore
  });
});
