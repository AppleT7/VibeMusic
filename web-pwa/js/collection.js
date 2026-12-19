/* VibeMusic PWA — persistent device-local favourites, playlists and play history. */
(function attachCollectionStore(root, factory) {
  'use strict';
  const api = factory();
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (root && root.VM) root.VM.createCollectionStore = api.createCollectionStore;
})(typeof window !== 'undefined' ? window : globalThis, function collectionStoreFactory() {
  'use strict';

  const MAX_FAVORITES = 500;
  const MAX_PLAYLISTS = 50;
  const MAX_PLAYLIST_TRACKS = 500;
  const MAX_HISTORY = 100;

  function cleanText(value, maxLength) {
    return String(value == null ? '' : value).trim().slice(0, maxLength);
  }

  function safeUrl(value, maxLength) {
    const url = cleanText(value, maxLength);
    return /^https?:\/\/[^\s]+$/i.test(url) ? url : '';
  }

  function snapshotTrack(track) {
    if (!track || typeof track !== 'object') return null;
    const id = cleanText(track.id, 300);
    if (!id) return null;
    const provider = cleanText(track.provider, 32);
    const rawProviderTrackId = cleanText(track.providerTrackId, 512);
    const providerPatterns = {
      itunes: /^[1-9][0-9]*$/,
      apple_music: /^[A-Za-z0-9._-]{1,512}$/,
      youtube_music: /^[A-Za-z0-9_-]{11}$/,
      youtube: /^[A-Za-z0-9_-]{11}$/,
      community: /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i
    };
    const validProviderId = providerPatterns[provider] && providerPatterns[provider].test(rawProviderTrackId);
    return {
      id,
      provider: validProviderId ? provider : '',
      providerTrackId: validProviderId
        ? (provider === 'community' ? rawProviderTrackId.toLowerCase() : rawProviderTrackId)
        : '',
      title: cleanText(track.title, 300) || 'Без названия',
      artist: cleanText(track.artist, 300) || 'Неизвестный исполнитель',
      album: cleanText(track.album, 300),
      artworkUrl: safeUrl(track.artworkUrl, 2048),
      streamUrl: safeUrl(track.streamUrl, 4096),
      durationMs: Math.max(0, Math.min(24 * 60 * 60 * 1000, Number(track.durationMs) || 0)),
      source: cleanText(track.source, 120),
      webpageUrl: safeUrl(track.webpageUrl, 4096),
      isPreview: track.isPreview === true
    };
  }

  function clone(value) {
    return JSON.parse(JSON.stringify(value));
  }

  function uniqueIds(values) {
    if (!Array.isArray(values)) return [];
    return Array.from(new Set(values.map((value) => cleanText(value, 300)).filter(Boolean)));
  }

  function createCollectionStore(adapters) {
    const io = adapters || {};
    const makeId = typeof io.createId === 'function'
      ? io.createId
      : () => {
          try { if (typeof crypto !== 'undefined' && crypto.randomUUID) return crypto.randomUUID(); } catch (_) {}
          return 'pl-' + Date.now().toString(36) + '-' + Math.random().toString(36).slice(2, 10);
        };

    function readStored() {
      try {
        const raw = typeof io.load === 'function' ? io.load() : null;
        const value = raw && typeof raw === 'object' && !Array.isArray(raw) ? raw : {};
        const playlists = Array.isArray(value.playlists) ? value.playlists.slice(0, MAX_PLAYLISTS).map((p) => ({
          id: cleanText(p && p.id, 100) || makeId(),
          name: cleanText(p && p.name, 60) || 'Мой плейлист',
          createdAt: Math.max(0, Number(p && p.createdAt) || 0),
          updatedAt: Math.max(0, Number(p && p.updatedAt) || 0),
          tracks: (Array.isArray(p && p.tracks) ? p.tracks : []).map(snapshotTrack).filter(Boolean).slice(0, MAX_PLAYLIST_TRACKS)
        })) : [];
        const favorites = (Array.isArray(value.favorites) ? value.favorites : [])
          .map(snapshotTrack).filter(Boolean).slice(0, MAX_FAVORITES);
        const history = (Array.isArray(value.history) ? value.history : []).map((entry) => {
          const track = snapshotTrack(entry);
          return track ? Object.assign(track, { playedAt: Math.max(0, Number(entry.playedAt) || 0) }) : null;
        }).filter(Boolean).slice(0, MAX_HISTORY);
        let oldIds = uniqueIds(value.legacyFavoriteIds);
        try {
          const legacy = typeof io.loadLegacyFavorites === 'function' ? io.loadLegacyFavorites() : [];
          oldIds = uniqueIds(oldIds.concat(uniqueIds(legacy)));
        } catch (_) {}
        const storedFavoriteIds = new Set(favorites.map((track) => track.id));
        oldIds = oldIds.filter((id) => !storedFavoriteIds.has(id));
        return { version: 1, favorites, legacyFavoriteIds: oldIds, playlists, history };
      } catch (_) {
        return { version: 1, favorites: [], legacyFavoriteIds: [], playlists: [], history: [] };
      }
    }

    let data = readStored();

    function persist() {
      try {
        if (typeof io.save === 'function') io.save(clone(data));
        return true;
      } catch (_) { return false; }
    }

    function getData() { return clone(data); }
    function getFavorites() { return clone(data.favorites); }
    function getPlaylists() { return clone(data.playlists); }
    function getHistory() { return clone(data.history); }
    function getLegacyFavoriteCount() { return data.legacyFavoriteIds.length; }
    function isFavorite(trackId) {
      const id = cleanText(trackId, 300);
      return data.favorites.some((track) => track.id === id) || data.legacyFavoriteIds.includes(id);
    }

    function toggleFavorite(track) {
      const item = snapshotTrack(track);
      if (!item) return false;
      if (isFavorite(item.id)) {
        data.favorites = data.favorites.filter((entry) => entry.id !== item.id);
        data.legacyFavoriteIds = data.legacyFavoriteIds.filter((id) => id !== item.id);
        persist();
        return false;
      }
      data.legacyFavoriteIds = data.legacyFavoriteIds.filter((id) => id !== item.id);
      data.favorites = [item].concat(data.favorites.filter((entry) => entry.id !== item.id)).slice(0, MAX_FAVORITES);
      persist();
      return true;
    }

    function createPlaylist(name) {
      const title = cleanText(name, 60);
      if (!title || data.playlists.length >= MAX_PLAYLISTS) return null;
      const now = Date.now();
      const playlist = { id: makeId(), name: title, createdAt: now, updatedAt: now, tracks: [] };
      data.playlists.push(playlist);
      persist();
      return clone(playlist);
    }

    function deletePlaylist(playlistId) {
      const before = data.playlists.length;
      data.playlists = data.playlists.filter((playlist) => playlist.id !== cleanText(playlistId, 100));
      if (data.playlists.length === before) return false;
      persist();
      return true;
    }

    function addToPlaylist(playlistId, track) {
      const item = snapshotTrack(track);
      const playlist = data.playlists.find((entry) => entry.id === cleanText(playlistId, 100));
      if (!item || !playlist || playlist.tracks.some((entry) => entry.id === item.id) || playlist.tracks.length >= MAX_PLAYLIST_TRACKS) return false;
      playlist.tracks.push(item);
      playlist.updatedAt = Date.now();
      persist();
      return true;
    }

    function removeFromPlaylist(playlistId, trackId) {
      const playlist = data.playlists.find((entry) => entry.id === cleanText(playlistId, 100));
      if (!playlist) return false;
      const before = playlist.tracks.length;
      playlist.tracks = playlist.tracks.filter((track) => track.id !== cleanText(trackId, 300));
      if (playlist.tracks.length === before) return false;
      playlist.updatedAt = Date.now();
      persist();
      return true;
    }

    function recordPlay(track, playedAt) {
      const item = snapshotTrack(track);
      if (!item) return false;
      const timestamp = Math.max(0, Number(playedAt) || Date.now());
      const first = data.history[0];
      if (first && first.id === item.id && timestamp >= first.playedAt && timestamp - first.playedAt < 60000) return false;
      data.history = [Object.assign(item, { playedAt: timestamp })].concat(
        data.history.filter((entry) => !(entry.id === item.id && timestamp - entry.playedAt < 60000))
      ).slice(0, MAX_HISTORY);
      persist();
      return true;
    }

    function clearHistory() {
      if (!data.history.length) return false;
      data.history = [];
      persist();
      return true;
    }

    return {
      getData, getFavorites, getPlaylists, getHistory, getLegacyFavoriteCount, isFavorite,
      toggleFavorite, createPlaylist, deletePlaylist, addToPlaylist, removeFromPlaylist,
      recordPlay, clearHistory, snapshotTrack
    };
  }

  function migrateLegacyFavorites(store, persist, clearLegacy) {
    if (!store || typeof store.getLegacyFavoriteCount !== 'function' || store.getLegacyFavoriteCount() === 0) return false;
    let saved = false;
    try { saved = typeof persist === 'function' && persist(store.getData()) === true; } catch (_) {}
    if (!saved) return false;
    try { if (typeof clearLegacy === 'function') clearLegacy(); return true; }
    catch (_) { return false; }
  }
  return { createCollectionStore, snapshotTrack, migrateLegacyFavorites };
});
