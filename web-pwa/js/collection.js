/* VibeMusic PWA — persistent device-local favourites, playlists and play history. */
(function attachCollectionStore(root, factory) {
  'use strict';
  const api = factory();
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (root && root.VM) {
    root.VM.createCollectionStore = api.createCollectionStore;
    // app.js calls this during startup; expose it in the browser as well as CommonJS.
    root.VM.migrateLegacyFavorites = api.migrateLegacyFavorites;
  }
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
      localFileId: /^[0-9a-f]{32}$|^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(cleanText(track.localFileId, 64))
        ? cleanText(track.localFileId, 64).toLowerCase()
        : '',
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

  function isUuid(value) {
    return /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(String(value || ''));
  }

  function createUuid() {
    try { if (typeof crypto !== 'undefined' && crypto.randomUUID) return crypto.randomUUID(); } catch (_) {}
    const bytes = new Uint8Array(16);
    try {
      if (typeof crypto !== 'undefined' && crypto.getRandomValues) crypto.getRandomValues(bytes);
      else for (let i = 0; i < bytes.length; i++) bytes[i] = Math.floor(Math.random() * 256);
    } catch (_) {
      for (let i = 0; i < bytes.length; i++) bytes[i] = Math.floor(Math.random() * 256);
    }
    bytes[6] = (bytes[6] & 0x0f) | 0x40;
    bytes[8] = (bytes[8] & 0x3f) | 0x80;
    const hex = Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
    return hex.slice(0, 8) + '-' + hex.slice(8, 12) + '-' + hex.slice(12, 16) + '-' + hex.slice(16, 20) + '-' + hex.slice(20);
  }

  function uniqueIds(values) {
    if (!Array.isArray(values)) return [];
    return Array.from(new Set(values.map((value) => cleanText(value, 300)).filter(Boolean)));
  }

  function createCollectionStore(adapters) {
    const io = adapters || {};
    const makeId = () => {
      try {
        const supplied = typeof io.createId === 'function' ? io.createId() : '';
        if (isUuid(supplied)) return String(supplied).toLowerCase();
      } catch (_) {}
      return createUuid();
    };
    const mutationListeners = new Set();

    function readStored() {
      try {
        const raw = typeof io.load === 'function' ? io.load() : null;
        const value = raw && typeof raw === 'object' && !Array.isArray(raw) ? raw : {};
        const playlists = Array.isArray(value.playlists) ? value.playlists.slice(0, MAX_PLAYLISTS).map((p) => ({
          id: isUuid(p && p.id) ? String(p.id).toLowerCase() : makeId(),
          name: cleanText(p && p.name, 60) || 'Мой плейлист',
          createdAt: Math.max(0, Number(p && p.createdAt) || 0),
          updatedAt: Math.max(0, Number(p && p.updatedAt) || 0),
          tracks: (Array.isArray(p && p.tracks) ? p.tracks : []).map((track) => {
            const item = snapshotTrack(track);
            if (!item) return null;
            item.syncId = isUuid(track && track.syncId) ? String(track.syncId).toLowerCase() : makeId();
            item.position = Math.max(0, Number(track && track.position) || 0);
            return item;
          }).filter(Boolean).slice(0, MAX_PLAYLIST_TRACKS)
        })) : [];
        const favorites = (Array.isArray(value.favorites) ? value.favorites : [])
          .map(snapshotTrack).filter(Boolean).slice(0, MAX_FAVORITES);
        const history = (Array.isArray(value.history) ? value.history : []).map((entry) => {
          const track = snapshotTrack(entry);
          return track ? Object.assign(track, {
            eventId: isUuid(entry && entry.eventId) ? String(entry.eventId).toLowerCase() : makeId(),
            playedAt: Math.max(0, Number(entry.playedAt) || 0)
          }) : null;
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

    function persist(mutations) {
      try {
        if (typeof io.save === 'function' && io.save(clone(data)) === false) return false;
        const events = Array.isArray(mutations) ? mutations : (mutations ? [mutations] : []);
        events.forEach((event) => {
          mutationListeners.forEach((listener) => {
            try { listener(clone(event)); } catch (_) {}
          });
        });
        return true;
      } catch (_) { return false; }
    }

    function subscribeMutations(listener) {
      if (typeof listener !== 'function') return () => {};
      mutationListeners.add(listener);
      return () => mutationListeners.delete(listener);
    }

    // Persist normalized UUIDs for legacy playlists, memberships and history entries once.
    persist();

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
        persist({ entityType: 'favorite', operation: 'delete', track: item });
        return false;
      }
      data.legacyFavoriteIds = data.legacyFavoriteIds.filter((id) => id !== item.id);
      data.favorites = [item].concat(data.favorites.filter((entry) => entry.id !== item.id)).slice(0, MAX_FAVORITES);
      persist({ entityType: 'favorite', operation: 'upsert', track: item });
      return true;
    }

    function createPlaylist(name) {
      const title = cleanText(name, 60);
      if (!title || data.playlists.length >= MAX_PLAYLISTS) return null;
      const now = Date.now();
      const playlist = { id: makeId(), name: title, createdAt: now, updatedAt: now, tracks: [] };
      data.playlists.push(playlist);
      persist({ entityType: 'playlist', operation: 'upsert', playlist, previousName: null });
      return clone(playlist);
    }

    function renamePlaylist(playlistId, name) {
      const title = cleanText(name, 60);
      const playlist = data.playlists.find((entry) => entry.id === cleanText(playlistId, 100));
      if (!playlist || !title || playlist.name === title) return false;
      const previousName = playlist.name;
      playlist.name = title;
      playlist.updatedAt = Date.now();
      persist({ entityType: 'playlist', operation: 'upsert', playlist, previousName });
      return true;
    }

    function deletePlaylist(playlistId) {
      const playlist = data.playlists.find((entry) => entry.id === cleanText(playlistId, 100));
      if (!playlist) return false;
      const mutations = playlist.tracks.map((track) => ({
        entityType: 'playlist_item', operation: 'delete', playlist: clone(playlist), track: clone(track), item: clone(track)
      }));
      mutations.push({ entityType: 'playlist', operation: 'delete', playlist: clone(playlist) });
      data.playlists = data.playlists.filter((entry) => entry.id !== playlist.id);
      persist(mutations);
      return true;
    }

    function addToPlaylist(playlistId, track) {
      const item = snapshotTrack(track);
      const playlist = data.playlists.find((entry) => entry.id === cleanText(playlistId, 100));
      if (!item || !playlist || playlist.tracks.some((entry) => entry.id === item.id) || playlist.tracks.length >= MAX_PLAYLIST_TRACKS) return false;
      item.syncId = makeId();
      item.position = playlist.tracks.length * 1024;
      playlist.tracks.push(item);
      playlist.updatedAt = Date.now();
      persist({ entityType: 'playlist_item', operation: 'upsert', playlist: clone(playlist), track: item, item });
      return true;
    }

    function removeFromPlaylist(playlistId, trackId) {
      const playlist = data.playlists.find((entry) => entry.id === cleanText(playlistId, 100));
      if (!playlist) return false;
      const removed = playlist.tracks.find((track) => track.id === cleanText(trackId, 300));
      if (!removed) return false;
      playlist.tracks = playlist.tracks.filter((track) => track.id !== removed.id);
      playlist.updatedAt = Date.now();
      persist({ entityType: 'playlist_item', operation: 'delete', playlist: clone(playlist), track: removed, item: removed });
      return true;
    }

    function recordPlay(track, playedAt) {
      const item = snapshotTrack(track);
      if (!item) return false;
      const timestamp = Math.max(0, Number(playedAt) || Date.now());
      const first = data.history[0];
      if (first && first.id === item.id && timestamp >= first.playedAt && timestamp - first.playedAt < 60000) return false;
      const event = Object.assign(item, { eventId: makeId(), playedAt: timestamp });
      data.history = [event].concat(
        data.history.filter((entry) => !(entry.id === item.id && timestamp >= entry.playedAt && timestamp - entry.playedAt < 60000))
      ).slice(0, MAX_HISTORY);
      persist({ entityType: 'history_event', operation: 'upsert', track: item, event });
      return true;
    }

    function removeLocalTrackReferences(trackId, localFileId) {
      const id = cleanText(trackId, 300);
      const localId = cleanText(localFileId, 64).toLowerCase();
      if (!id || !localId) return false;

      const matches = (track) => track &&
        (track.id === id || (track.localFileId || '').toLowerCase() === localId);
      const oldFavorites = data.favorites.length;
      data.favorites = data.favorites.filter((track) => !matches(track));
      let changed = data.favorites.length !== oldFavorites;

      for (const playlist of data.playlists) {
        const oldCount = playlist.tracks.length;
        playlist.tracks = playlist.tracks.filter((track) => !matches(track));
        if (playlist.tracks.length !== oldCount) {
          playlist.updatedAt = Date.now();
          changed = true;
        }
      }

      const oldHistory = data.history.length;
      data.history = data.history.filter((event) => !matches(event));
      changed = changed || data.history.length !== oldHistory;

      // No sync mutations are emitted: local audio never has a provider identity.
      return changed ? persist() : false;
    }

    function clearHistory() {
      if (!data.history.length) return false;
      const mutations = data.history.map((event) => ({
        entityType: 'history_event', operation: 'delete', track: clone(event), event: clone(event)
      }));
      data.history = [];
      persist(mutations);
      return true;
    }

    function applyRemoteFavorite(track, isFavorite) {
      const item = snapshotTrack(track);
      if (!item) return false;
      const exists = data.favorites.some((entry) => entry.id === item.id);
      if (isFavorite && !exists) data.favorites = [item].concat(data.favorites).slice(0, MAX_FAVORITES);
      if (!isFavorite && exists) data.favorites = data.favorites.filter((entry) => entry.id !== item.id);
      return persist();
    }

    function applyRemotePlaylist(playlist, deleted) {
      if (!playlist || !isUuid(playlist.id)) return false;
      const id = String(playlist.id).toLowerCase();
      const existing = data.playlists.find((entry) => entry.id === id);
      if (deleted) {
        if (!existing) return true;
        data.playlists = data.playlists.filter((entry) => entry.id !== id);
        return persist();
      }
      const next = {
        id, name: cleanText(playlist.name, 60) || 'Мой плейлист',
        createdAt: Math.max(0, Number(playlist.createdAt) || Date.now()),
        updatedAt: Math.max(0, Number(playlist.updatedAt) || Date.now()),
        tracks: existing ? existing.tracks : []
      };
      if (existing) Object.assign(existing, next);
      else data.playlists.push(next);
      return persist();
    }

    function applyRemotePlaylistItem(playlistId, item, deleted) {
      if (!isUuid(playlistId) || !item || !isUuid(item.syncId)) return false;
      const playlist = data.playlists.find((entry) => entry.id === String(playlistId).toLowerCase());
      // A membership tombstone is already satisfied when its parent playlist was deleted.
      if (!playlist) return deleted === true;
      if (deleted) {
        playlist.tracks = playlist.tracks.filter((entry) => entry.syncId !== String(item.syncId).toLowerCase());
        return persist();
      }
      const track = snapshotTrack(item);
      if (!track) return false;
      track.syncId = String(item.syncId).toLowerCase();
      track.position = Math.max(0, Number(item.position) || 0);
      const byId = playlist.tracks.find((entry) => entry.syncId === track.syncId);
      const byTrack = playlist.tracks.find((entry) => entry.id === track.id);
      if (byId) Object.assign(byId, track);
      else if (byTrack) Object.assign(byTrack, track);
      else playlist.tracks.push(track);
      playlist.tracks.sort((a, b) => Number(a.position || 0) - Number(b.position || 0));
      return persist();
    }

    function applyRemoteHistory(event, deleted) {
      if (!event || !isUuid(event.eventId)) return false;
      const eventId = String(event.eventId).toLowerCase();
      if (deleted) {
        data.history = data.history.filter((entry) => entry.eventId !== eventId);
        return persist();
      }
      const track = snapshotTrack(event);
      if (!track) return false;
      const value = Object.assign(track, { eventId, playedAt: Math.max(0, Number(event.playedAt) || 0) });
      data.history = [value].concat(data.history.filter((entry) => entry.eventId !== eventId)).slice(0, MAX_HISTORY);
      return persist();
    }

    return {
      getData, getFavorites, getPlaylists, getHistory, getLegacyFavoriteCount, isFavorite,
      toggleFavorite, createPlaylist, renamePlaylist, deletePlaylist, addToPlaylist, removeFromPlaylist,
      recordPlay, clearHistory, snapshotTrack, removeLocalTrackReferences, subscribeMutations,
      applyRemoteFavorite, applyRemotePlaylist, applyRemotePlaylistItem, applyRemoteHistory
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
