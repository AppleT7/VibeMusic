/* VibeMusic PWA — named, device-local appearance presets. */
(() => {
  'use strict';
  const VM = window.VM;
  const STORAGE_KEY = 'vm.themePresets';
  const MAX_PRESETS = 50;
  const MAX_NAME_LENGTH = 48;
  const THEME_FIELDS = [
    'preset', 'accent', 'bg', 'surface', 'card', 'text', 'radius', 'cardRadius',
    'fontScale', 'buttonScale', 'fontFamily', 'accentContrast', 'playerLayout', 'visualizer',
    'seekbar', 'dockActions', 'hudLayouts', 'visualizerColorMode', 'visualizerCustomColor', 'visualizerPalette',
    'visualizerPlacement', 'visualizerHeightDp', 'visualizerGlowIntensity', 'visualizerBarGapDp',
    'visualizerMirrorReflection', 'visualizerSymmetric', 'visualizerPeakCaps', 'visualizerAutoGain',
    'visualizerBarCount', 'visualizerSensitivity', 'visualizerSmoothing', 'visualizerThicknessDp',
    'visualizerCornerRadiusDp', 'visualizerOpacity', 'visualizerBassBoost', 'visualizerSecondaryColor',
    'homeLayout',
  ];
  function cleanName(value) { return String(value == null ? '' : value).trim().replace(/\s+/g, ' ').slice(0, MAX_NAME_LENGTH); }
  function clone(value) { return JSON.parse(JSON.stringify(value)); }
  function safeTheme(value) {
    if (!value || typeof value !== 'object' || Array.isArray(value)) return null;
    const result = {};
    THEME_FIELDS.forEach((key) => { if (Object.prototype.hasOwnProperty.call(value, key)) result[key] = value[key]; });
    if (!result.preset || typeof result.preset !== 'string') result.preset = 'VIBEMUSIC';
    if (result.hudLayouts && (typeof result.hudLayouts !== 'object' || Array.isArray(result.hudLayouts))) result.hudLayouts = {};
    if (result.dockActions && !Array.isArray(result.dockActions)) result.dockActions = [];
    if (!['ACCENT', 'COVER', 'GRADIENT', 'WHITE', 'CUSTOM', 'RAINBOW'].includes(result.visualizerColorMode)) result.visualizerColorMode = 'ACCENT';
    if (!['BELOW_COVER', 'BEHIND_COVER', 'FULL_BACKGROUND', 'AROUND_COVER'].includes(result.visualizerPlacement)) result.visualizerPlacement = 'BELOW_COVER';
    const finite = (value, fallback, min, max) => Math.max(min, Math.min(max, Number.isFinite(Number(value)) ? Number(value) : fallback));
    result.visualizerHeightDp = Math.round(finite(result.visualizerHeightDp, 84, 36, 220));
    result.visualizerGlowIntensity = finite(result.visualizerGlowIntensity, 0.65, 0, 1);
    result.visualizerBarGapDp = finite(result.visualizerBarGapDp, 2.4, 0, 8);
    if (typeof result.visualizerMirrorReflection !== 'boolean') result.visualizerMirrorReflection = true;
    if (typeof result.visualizerSymmetric !== 'boolean') result.visualizerSymmetric = false;
    if (typeof result.visualizerPeakCaps !== 'boolean') result.visualizerPeakCaps = true;
    if (typeof result.visualizerAutoGain !== 'boolean') result.visualizerAutoGain = true;
    if (typeof result.visualizerCustomColor !== 'string' || !/^#[0-9a-f]{6}$/i.test(result.visualizerCustomColor)) result.visualizerCustomColor = '#1ed760';
    if (!Array.isArray(result.visualizerPalette)) result.visualizerPalette = ['#1ed760', '#ff5500', '#1db954', '#fa243c', '#ffcc00', '#a238ff', '#ffffff', '#00d1ff', '#ff4fa3', '#7cff6b', '#8b8bff', '#ff9f43'];
    result.visualizerPalette = result.visualizerPalette.filter((color) => typeof color === 'string' && /^#[0-9a-f]{6}$/i.test(color)).slice(0, 24);
    return result;
  }
  function list() {
    const stored = VM.lsGet(STORAGE_KEY, []);
    if (!Array.isArray(stored)) return [];
    return stored.filter((entry) => entry && typeof entry.id === 'string' && typeof entry.name === 'string' && safeTheme(entry.theme))
      .map((entry) => ({ id: entry.id, name: cleanName(entry.name), theme: safeTheme(entry.theme), updatedAt: Number(entry.updatedAt) || 0 }))
      .filter((entry) => entry.name);
  }
  function persist(entries) { return VM.lsSet(STORAGE_KEY, entries); }
  function nameTaken(name, entries, exceptId) {
    const normalized = name.toLocaleLowerCase();
    return entries.some((entry) => entry.id !== exceptId && entry.name.toLocaleLowerCase() === normalized);
  }
  function uniqueCopyName(name, entries) {
    const copySuffix = ' (копия)';
    const trimmedSource = cleanName(name).slice(0, MAX_NAME_LENGTH - copySuffix.length).trimEnd();
    const base = cleanName((trimmedSource || 'Новый вариант') + copySuffix) || 'Новый вариант';
    if (!nameTaken(base, entries)) return base;
    for (let index = 2; index < 1000; index += 1) {
      const suffix = ' (копия ' + index + ')';
      const stem = cleanName(name).slice(0, MAX_NAME_LENGTH - suffix.length).trimEnd() || 'Новый вариант';
      const candidate = cleanName(stem + suffix);
      if (!nameTaken(candidate, entries)) return candidate;
    }
    return cleanName('Новый вариант ' + Date.now());
  }
  function save(name, theme) {
    const label = cleanName(name);
    if (!label) return { ok: false, reason: 'name' };
    const entries = list();
    if (entries.length >= MAX_PRESETS) return { ok: false, reason: 'limit' };
    if (nameTaken(label, entries)) return { ok: false, reason: 'duplicate' };
    const normalizedTheme = safeTheme(theme);
    if (!normalizedTheme) return { ok: false, reason: 'theme' };
    const entry = { id: VM.uuid(), name: label, theme: clone(normalizedTheme), updatedAt: Date.now() };
    if (!persist(entries.concat(entry))) return { ok: false, reason: 'storage' };
    return { ok: true, preset: clone(entry) };
  }
  function get(id) {
    const entry = list().find((item) => item.id === String(id || ''));
    return entry ? clone(entry) : null;
  }
  function rename(id, name) {
    const label = cleanName(name);
    if (!label) return { ok: false, reason: 'name' };
    const entries = list();
    const index = entries.findIndex((entry) => entry.id === String(id || ''));
    if (index < 0) return { ok: false, reason: 'missing' };
    if (nameTaken(label, entries, entries[index].id)) return { ok: false, reason: 'duplicate' };
    entries[index].name = label;
    entries[index].updatedAt = Date.now();
    if (!persist(entries)) return { ok: false, reason: 'storage' };
    return { ok: true, preset: clone(entries[index]) };
  }
  function duplicate(id) {
    const entries = list();
    const source = entries.find((entry) => entry.id === String(id || ''));
    if (!source) return { ok: false, reason: 'missing' };
    if (entries.length >= MAX_PRESETS) return { ok: false, reason: 'limit' };
    const entry = { id: VM.uuid(), name: uniqueCopyName(source.name, entries), theme: clone(source.theme), updatedAt: Date.now() };
    if (!persist(entries.concat(entry))) return { ok: false, reason: 'storage' };
    return { ok: true, preset: clone(entry) };
  }
  function remove(id) {
    const entries = list();
    const filtered = entries.filter((entry) => entry.id !== String(id || ''));
    if (filtered.length === entries.length) return false;
    return persist(filtered);
  }
  VM.themeStudio = Object.freeze({ list, get, save, rename, duplicate, remove, maxPresets: MAX_PRESETS });
})();
