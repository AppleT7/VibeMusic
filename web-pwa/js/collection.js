/* VibeMusic PWA — persistent device-local favourites, playlists and play history. */
(function attachCollectionStore(root, factory) {
  'use strict';
  const api = factory();
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (root && root.VM) {
    root.VM.createCollectionStore = api.createCollectionStore;
    // app.js calls this during startup; expose it in the browser as well as CommonJS.
    root.VM.migrateLegacyFavorites = api.migrateLegacyFavorites;
    root.VM.collectionTools = {
      parseM3u8Playlist: api.parseM3u8Playlist,
      exportM3u8Playlist: api.exportM3u8Playlist,
      parseTextOrCsvPlaylist: api.parseTextOrCsvPlaylist,
      exportLibraryBackup: api.exportLibraryBackup,
      parseAndValidateBackup: api.parseAndValidateBackup,
      findDuplicateGroups: api.findDuplicateGroups,
    };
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

    function importBackup(rawJson) {
      const parsed = parseAndValidateBackup(rawJson);
      if (!parsed.ok) return parsed;
      const incoming = parsed.data;
      let addedFavorites = 0;
      let addedPlaylists = 0;
      let addedHistory = 0;

      const favIds = new Set(data.favorites.map((t) => t.id));
      for (const fav of incoming.favorites) {
        if (data.favorites.length >= MAX_FAVORITES) break;
        if (!favIds.has(fav.id)) {
          data.favorites.push(fav);
          favIds.add(fav.id);
          addedFavorites += 1;
        }
      }

      for (const pl of incoming.playlists) {
        const existing = data.playlists.find((p) => p.id === pl.id);
        if (existing) {
          const existingIds = new Set(existing.tracks.map((t) => t.id));
          for (const tr of pl.tracks) {
            if (existing.tracks.length >= MAX_PLAYLIST_TRACKS) break;
            if (!existingIds.has(tr.id)) {
              const copy = Object.assign({}, tr, { syncId: tr.syncId || makeId(), position: existing.tracks.length * 1024 });
              existing.tracks.push(copy);
              existingIds.add(copy.id);
            }
          }
          existing.updatedAt = Date.now();
        } else if (data.playlists.length < MAX_PLAYLISTS) {
          data.playlists.push({
            id: isUuid(pl.id) ? pl.id.toLowerCase() : makeId(),
            name: cleanText(pl.name, 60) || 'Импортированный плейлист',
            createdAt: pl.createdAt || Date.now(),
            updatedAt: Date.now(),
            tracks: pl.tracks.slice(0, MAX_PLAYLIST_TRACKS).map((tr, idx) => Object.assign({}, tr, {
              syncId: isUuid(tr.syncId) ? tr.syncId.toLowerCase() : makeId(),
              position: idx * 1024,
            })),
          });
          addedPlaylists += 1;
        }
      }

      const histKeys = new Set(data.history.map((e) => e.eventId));
      for (const ev of incoming.history) {
        if (data.history.length >= MAX_HISTORY) break;
        if (!histKeys.has(ev.eventId)) {
          data.history.push(ev);
          histKeys.add(ev.eventId);
          addedHistory += 1;
        }
      }
      data.history.sort((a, b) => (Number(b.playedAt) || 0) - (Number(a.playedAt) || 0));
      data.history = data.history.slice(0, MAX_HISTORY);

      persist();
      return { ok: true, addedFavorites, addedPlaylists, addedHistory };
    }

    function deduplicateFavorites() {
      const groups = findDuplicateGroups(data.favorites);
      if (!groups.length) return { removedCount: 0, keptCount: data.favorites.length };
      const toRemove = new Set();
      const mutations = [];
      for (const group of groups) {
        const sorted = group.slice().sort((a, b) => scoreTrackRichness(b) - scoreTrackRichness(a));
        for (let i = 1; i < sorted.length; i += 1) {
          toRemove.add(sorted[i].id);
          mutations.push({ entityType: 'favorite', operation: 'delete', track: sorted[i] });
        }
      }
      data.favorites = data.favorites.filter((t) => !toRemove.has(t.id));
      persist(mutations);
      return { removedCount: toRemove.size, keptCount: data.favorites.length };
    }

    return {
      getData, getFavorites, getPlaylists, getHistory, getLegacyFavoriteCount, isFavorite,
      toggleFavorite, createPlaylist, renamePlaylist, deletePlaylist, addToPlaylist, removeFromPlaylist,
      recordPlay, clearHistory, snapshotTrack, removeLocalTrackReferences, subscribeMutations,
      applyRemoteFavorite, applyRemotePlaylist, applyRemotePlaylistItem, applyRemoteHistory,
      importBackup, deduplicateFavorites
    };
  }

  // ---------- Playlist M3U8 / CSV / Text Codecs, JSON Backup & Safe Duplicate Finder ----------
  const MAX_BACKUP_BYTES = 2 * 1024 * 1024;
  const BACKUP_SCHEMA = 'vibemusic-library-backup';
  const DUP_ALIASES = {
    'пятёрка': '5opka', 'пятерка': '5opka', '5орка': '5opka', 'pyatyorka': '5opka', 'pyaterka': '5opka', 'pyatorka': '5opka', 'piaterka': '5opka', '5orka': '5opka',
    'меллшер': 'mellsher', 'мелшер': 'mellsher',
    'моргенштерн': 'morgenshtern', 'morgenstern': 'morgenshtern',
    'кизару': 'kizaru', 'kizary': 'kizaru',
    'токсис': 'toxis', 'toxi$': 'toxis',
    'макан': 'macan', 'баста': 'basta', 'скриптонит': 'skryptonite', 'лсп': 'lsp', 'фараон': 'pharaoh',
    'мияги': 'miyagi', 'мийаги': 'miyagi',
  };

  function stripBom(text) {
    return String(text == null ? '' : text).replace(/^\uFEFF/, '');
  }

  function splitArtistTitleDash(raw) {
    const line = cleanText(raw, 400);
    const sep = line.match(/\s[-–—]\s/);
    if (sep && sep.index > 0) {
      const artist = line.slice(0, sep.index).trim();
      const title = line.slice(sep.index + sep[0].length).trim();
      if (artist && title) return { artist, title };
    }
    return { artist: 'Неизвестный исполнитель', title: line || 'Без названия' };
  }

  function parseM3u8Playlist(rawText, fallbackName) {
    const lines = stripBom(rawText).split(/\r?\n/);
    let name = cleanText(fallbackName, 60) || 'Импортированный плейлист';
    const tracks = [];
    let pendingTitle = '';
    let pendingArtist = '';
    let pendingDurationMs = 0;

    for (const rawLine of lines) {
      const line = rawLine.trim();
      if (!line) continue;
      if (/^#PLAYLIST:/i.test(line)) {
        const parsedName = cleanText(line.slice(10), 60);
        if (parsedName) name = parsedName;
        continue;
      }
      if (/^#EXTINF:/i.test(line)) {
        const rest = line.slice(8);
        const commaIdx = rest.indexOf(',');
        const secRaw = commaIdx >= 0 ? rest.slice(0, commaIdx).trim() : rest.trim();
        const secNum = parseFloat(secRaw);
        pendingDurationMs = Number.isFinite(secNum) && secNum > 0 ? Math.round(secNum * 1000) : 0;
        const label = commaIdx >= 0 ? rest.slice(commaIdx + 1).trim() : '';
        if (label) {
          const split = splitArtistTitleDash(label);
          pendingArtist = split.artist;
          pendingTitle = split.title;
        }
        continue;
      }
      if (line.startsWith('#')) continue;

      const isHttp = /^https?:\/\/[^\s]+$/i.test(line);
      const baseTitle = pendingTitle || cleanText(line.split(/[\\/]/).pop().replace(/\.[^.]+$/, ''), 200) || 'Без названия';
      const baseArtist = pendingArtist || 'Неизвестный исполнитель';
      tracks.push({
        id: 'import:' + createUuid(),
        title: baseTitle,
        artist: baseArtist,
        album: '',
        artworkUrl: '',
        streamUrl: isHttp ? line : '',
        webpageUrl: isHttp ? line : '',
        durationMs: pendingDurationMs,
        source: 'Импорт M3U8',
        isPreview: false,
        provider: '',
        providerTrackId: '',
      });
      pendingTitle = '';
      pendingArtist = '';
      pendingDurationMs = 0;
      if (tracks.length >= MAX_PLAYLIST_TRACKS) break;
    }
    return { name, tracks };
  }

  function exportM3u8Playlist(playlist) {
    const pl = playlist && typeof playlist === 'object' ? playlist : { name: 'VibeMusic', tracks: [] };
    const name = cleanText(pl.name, 60) || 'VibeMusic';
    const out = ['#EXTM3U', '#PLAYLIST:' + name];
    const items = Array.isArray(pl.tracks) ? pl.tracks : [];
    for (const tr of items) {
      if (!tr) continue;
      const targetUrl = safeUrl(tr.streamUrl, 4096) || safeUrl(tr.webpageUrl, 4096);
      // Skip device-local or blob entries that cannot play outside this session.
      if (!targetUrl || tr.localFileId || String(tr.id || '').startsWith('local-file:')) continue;
      const sec = tr.durationMs > 0 ? Math.round(Number(tr.durationMs) / 1000) : -1;
      const label = [cleanText(tr.artist, 200), cleanText(tr.title, 200)].filter(Boolean).join(' - ') || 'Track';
      out.push(`#EXTINF:${sec},${label}`);
      out.push(targetUrl);
    }
    return out.join('\n') + '\n';
  }

  function parseCsvRow(line) {
    const cells = [];
    let cur = '';
    let inQuotes = false;
    for (let i = 0; i < line.length; i += 1) {
      const ch = line[i];
      if (ch === '"') {
        if (inQuotes && line[i + 1] === '"') {
          cur += '"';
          i += 1;
        } else {
          inQuotes = !inQuotes;
        }
      } else if (ch === ',' && !inQuotes) {
        cells.push(cur.trim());
        cur = '';
      } else {
        cur += ch;
      }
    }
    cells.push(cur.trim());
    return cells;
  }

  function parseTextOrCsvPlaylist(rawText, fallbackName) {
    const cleaned = stripBom(rawText);
    const lines = cleaned.split(/\r?\n/).map((l) => l.trim()).filter(Boolean);
    const name = cleanText(fallbackName, 60) || 'Импортированный плейлист';
    if (!lines.length) return { name, tracks: [] };
    if (/^#EXTM3U/i.test(lines[0])) return parseM3u8Playlist(cleaned, name);

    const headerCells = parseCsvRow(lines[0]).map((c) => c.toLowerCase());
    const titleIdx = headerCells.findIndex((c) => c === 'track name' || c === 'title' || c === 'song' || c === 'название');
    const artistIdx = headerCells.findIndex((c) => c === 'artist name(s)' || c === 'artist' || c === 'artists' || c === 'исполнитель');
    const albumIdx = headerCells.findIndex((c) => c === 'album name' || c === 'album' || c === 'альбом');
    const durationIdx = headerCells.findIndex((c) => c === 'duration (ms)' || c === 'duration_ms');
    const isCsv = titleIdx >= 0 && artistIdx >= 0;

    const tracks = [];
    const seen = new Set();
    const startIdx = isCsv ? 1 : 0;

    for (let i = startIdx; i < lines.length; i += 1) {
      let title = '';
      let artist = '';
      let album = '';
      let durationMs = 0;
      if (isCsv) {
        const row = parseCsvRow(lines[i]);
        title = cleanText(row[titleIdx], 300);
        artist = cleanText(row[artistIdx], 300).replace(/;/g, ', ');
        album = albumIdx >= 0 ? cleanText(row[albumIdx], 300) : '';
        durationMs = durationIdx >= 0 ? Math.max(0, Number(row[durationIdx]) || 0) : 0;
      } else {
        const stripped = lines[i].replace(/^\d+\s*[.)\-:]\s*/, '').trim();
        if (!stripped || stripped.startsWith('#')) continue;
        const split = splitArtistTitleDash(stripped);
        artist = split.artist;
        title = split.title;
      }
      if (!title) continue;
      const dedupeKey = (artist + '|' + title).toLocaleLowerCase();
      if (seen.has(dedupeKey)) continue;
      seen.add(dedupeKey);
      tracks.push({
        id: 'import:' + createUuid(),
        title,
        artist: artist || 'Неизвестный исполнитель',
        album,
        artworkUrl: '',
        streamUrl: '',
        webpageUrl: '',
        durationMs,
        source: isCsv ? 'Импорт CSV' : 'Импорт текста',
        isPreview: false,
        provider: '',
        providerTrackId: '',
      });
      if (tracks.length >= MAX_PLAYLIST_TRACKS) break;
    }
    return { name, tracks };
  }

  function sanitizeBackupTrack(track) {
    const snap = snapshotTrack(track);
    if (!snap) return null;
    // Per LIBRARY_SYNC_CONTRACT.md: backups never include device-local file IDs or ephemeral blob URLs.
    if (snap.localFileId || String(snap.id).startsWith('local-file:') || /^blob:/i.test(String(track.streamUrl || ''))) {
      return null;
    }
    return Object.assign({}, snap, { localFileId: '' });
  }

  function exportLibraryBackup(data) {
    const src = data && typeof data === 'object' ? data : {};
    const favorites = (Array.isArray(src.favorites) ? src.favorites : [])
      .map(sanitizeBackupTrack).filter(Boolean).slice(0, MAX_FAVORITES);
    const playlists = (Array.isArray(src.playlists) ? src.playlists : []).slice(0, MAX_PLAYLISTS).map((pl) => ({
      id: isUuid(pl && pl.id) ? String(pl.id).toLowerCase() : createUuid(),
      name: cleanText(pl && pl.name, 60) || 'Мой плейлист',
      createdAt: Math.max(0, Number(pl && pl.createdAt) || 0),
      updatedAt: Math.max(0, Number(pl && pl.updatedAt) || 0),
      tracks: (Array.isArray(pl && pl.tracks) ? pl.tracks : [])
        .map((t, idx) => {
          const clean = sanitizeBackupTrack(t);
          if (!clean) return null;
          clean.syncId = isUuid(t && t.syncId) ? String(t.syncId).toLowerCase() : createUuid();
          clean.position = Number.isFinite(Number(t && t.position)) ? Math.max(0, Number(t.position)) : idx * 1024;
          return clean;
        }).filter(Boolean).slice(0, MAX_PLAYLIST_TRACKS),
    }));
    const history = (Array.isArray(src.history) ? src.history : []).map((ev) => {
      const clean = sanitizeBackupTrack(ev);
      if (!clean) return null;
      return Object.assign(clean, {
        eventId: isUuid(ev && ev.eventId) ? String(ev.eventId).toLowerCase() : createUuid(),
        playedAt: Math.max(0, Number(ev && ev.playedAt) || 0),
      });
    }).filter(Boolean).slice(0, MAX_HISTORY);

    return JSON.stringify({
      schema: BACKUP_SCHEMA,
      version: 1,
      exportedAt: Date.now(),
      favorites,
      playlists,
      history,
    }, null, 2);
  }

  function parseAndValidateBackup(rawJson) {
    const text = stripBom(rawJson);
    if (!text || text.length > MAX_BACKUP_BYTES) {
      return { ok: false, error: 'Файл резервной копии пустой или превышает 2 МБ.' };
    }
    let obj;
    try {
      obj = JSON.parse(text);
    } catch (_) {
      return { ok: false, error: 'Некорректный JSON-файл резервной копии.' };
    }
    if (!obj || typeof obj !== 'object' || Array.isArray(obj)) {
      return { ok: false, error: 'Неверный формат резервной копии.' };
    }
    if (obj.schema && obj.schema !== BACKUP_SCHEMA) {
      return { ok: false, error: 'Неподдерживаемый формат резервной копии.' };
    }
    if (obj.version !== undefined && Number(obj.version) !== 1) {
      return { ok: false, error: 'Неподдерживаемая версия резервной копии.' };
    }
    const favorites = (Array.isArray(obj.favorites) ? obj.favorites : [])
      .map(sanitizeBackupTrack).filter(Boolean).slice(0, MAX_FAVORITES);
    const playlists = (Array.isArray(obj.playlists) ? obj.playlists : []).slice(0, MAX_PLAYLISTS).map((pl) => ({
      id: isUuid(pl && pl.id) ? String(pl.id).toLowerCase() : createUuid(),
      name: cleanText(pl && pl.name, 60) || 'Мой плейлист',
      createdAt: Math.max(0, Number(pl && pl.createdAt) || 0),
      updatedAt: Math.max(0, Number(pl && pl.updatedAt) || 0),
      tracks: (Array.isArray(pl && pl.tracks) ? pl.tracks : [])
        .map((t, idx) => {
          const clean = sanitizeBackupTrack(t);
          if (!clean) return null;
          clean.syncId = isUuid(t && t.syncId) ? String(t.syncId).toLowerCase() : createUuid();
          clean.position = Number.isFinite(Number(t && t.position)) ? Math.max(0, Number(t.position)) : idx * 1024;
          return clean;
        }).filter(Boolean).slice(0, MAX_PLAYLIST_TRACKS),
    }));
    const history = (Array.isArray(obj.history) ? obj.history : []).map((ev) => {
      const clean = sanitizeBackupTrack(ev);
      if (!clean) return null;
      return Object.assign(clean, {
        eventId: isUuid(ev && ev.eventId) ? String(ev.eventId).toLowerCase() : createUuid(),
        playedAt: Math.max(0, Number(ev && ev.playedAt) || 0),
      });
    }).filter(Boolean).slice(0, MAX_HISTORY);

    return { ok: true, data: { favorites, playlists, history } };
  }

  function normalizeDupTitle(raw) {
    return cleanText(raw, 300)
      .replace(/[\(\[]\s*(?:official(?:\s*(?:music\s*)?(?:video|audio|lyric(?:s)?|visualizer))?|lyrics?|audio|video|hd|4k|hq|explicit|clean|radio\s*edit|remaster(?:ed)?|hitmo\.net|feat\.?[^)\]]*|ft\.?[^)\]]*)[\)\]]/ig, ' ')
      .replace(/\s+(?:feat\.?|ft\.?|featuring)\s+.*$/i, ' ')
      .toLocaleLowerCase()
      .replace(/[^\p{L}\p{N}]+/gu, ' ')
      .trim()
      .replace(/\s+/g, ' ');
  }

  function normalizeDupArtist(raw) {
    const base = cleanText(raw, 300)
      .replace(/\s*-\s*topic$/i, '')
      .replace(/\bvevo$/i, '')
      .toLocaleLowerCase()
      .replace(/[^\p{L}\p{N}]+/gu, ' ')
      .trim()
      .replace(/\s+/g, ' ');
    return DUP_ALIASES[base] || base;
  }

  function scoreTrackRichness(track) {
    let score = 0;
    if (track.provider && track.providerTrackId) score += 10;
    if (track.artworkUrl) score += 4;
    if (track.streamUrl && !track.isPreview) score += 4;
    if (track.durationMs > 45000) score += 2;
    if (track.album) score += 1;
    return score;
  }

  function findDuplicateGroups(tracks, options) {
    const opts = options || {};
    const excludeCloudSynced = opts.excludeCloudSynced === true;
    const toleranceMs = Number(opts.durationToleranceMs) > 0 ? Number(opts.durationToleranceMs) : 8000;
    const items = [];
    for (const tr of (Array.isArray(tracks) ? tracks : [])) {
      if (!tr || !cleanText(tr.title, 300)) continue;
      if (excludeCloudSynced && String(tr.source || '').toUpperCase() === 'SYNCED') continue;
      items.push(tr);
    }
    if (items.length < 2) return [];

    // Union-Find so a track matches both by canonical provider ID AND by normalized metadata key.
    const parent = items.map((_, i) => i);
    function find(x) {
      while (parent[x] !== x) { parent[x] = parent[parent[x]]; x = parent[x]; }
      return x;
    }
    function union(a, b) {
      const ra = find(a), rb = find(b);
      if (ra !== rb) parent[rb] = ra;
    }

    const keyToFirst = new Map();
    items.forEach((tr, idx) => {
      const keys = [];
      if (tr.provider && tr.providerTrackId) {
        const prov = tr.provider === 'youtube_music' ? 'youtube' : tr.provider;
        keys.push('prov:' + prov + ':' + tr.providerTrackId);
      }
      const normArtist = normalizeDupArtist(tr.artist);
      const normTitle = normalizeDupTitle(tr.title);
      if (normArtist && normTitle) {
        keys.push('meta:' + normArtist + '|' + normTitle);
      }
      for (const k of keys) {
        if (keyToFirst.has(k)) union(keyToFirst.get(k), idx);
        else keyToFirst.set(k, idx);
      }
    });

    const buckets = new Map();
    items.forEach((tr, idx) => {
      const root = find(idx);
      let list = buckets.get(root);
      if (!list) { list = []; buckets.set(root, list); }
      list.push(tr);
    });

    const groups = [];
    for (const list of buckets.values()) {
      if (list.length < 2) continue;
      const unknown = list.filter((t) => !(Number(t.durationMs) > 0));
      const timed = list.filter((t) => Number(t.durationMs) > 0)
        .sort((a, b) => Number(a.durationMs) - Number(b.durationMs));
      if (!timed.length) {
        if (unknown.length >= 2) groups.push(unknown);
        continue;
      }
      const clusters = [];
      let cur = [timed[0]];
      for (let i = 1; i < timed.length; i += 1) {
        if (Number(timed[i].durationMs) - Number(timed[i - 1].durationMs) <= toleranceMs) {
          cur.push(timed[i]);
        } else {
          clusters.push(cur);
          cur = [timed[i]];
        }
      }
      clusters.push(cur);
      if (unknown.length) clusters[0] = clusters[0].concat(unknown);
      for (const c of clusters) {
        if (c.length >= 2) groups.push(c);
      }
    }
    return groups;
  }

  function migrateLegacyFavorites(store, persist, clearLegacy) {
    if (!store || typeof store.getLegacyFavoriteCount !== 'function' || store.getLegacyFavoriteCount() === 0) return false;
    let saved = false;
    try { saved = typeof persist === 'function' && persist(store.getData()) === true; } catch (_) {}
    if (!saved) return false;
    try { if (typeof clearLegacy === 'function') clearLegacy(); return true; }
    catch (_) { return false; }
  }
  return {
    createCollectionStore, snapshotTrack, migrateLegacyFavorites,
    parseM3u8Playlist, exportM3u8Playlist, parseTextOrCsvPlaylist,
    exportLibraryBackup, parseAndValidateBackup, findDuplicateGroups,
  };
});
