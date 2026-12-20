/* VibeMusic PWA — account-scoped Supabase collection sync. */
(function attachCollectionSync(root, factory) {
  'use strict';
  const api = factory();
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  if (root && root.VM) root.VM.createCollectionSync = api.createCollectionSync;
})(typeof window !== 'undefined' ? window : globalThis, function collectionSyncFactory() {
  'use strict';

  const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i;
  const PROVIDERS = {
    itunes: /^[1-9][0-9]*$/,
    apple_music: /^[A-Za-z0-9._-]{1,512}$/,
    youtube_music: /^[A-Za-z0-9_-]{11}$/,
    youtube: /^[A-Za-z0-9_-]{11}$/,
    community: /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i
  };
  const ENTITY_TYPES = new Set(['track', 'favorite', 'playlist', 'playlist_item', 'history_event']);
  const MAX_QUEUE = 2000;
  const MAX_INBOX = 2000;

  function clone(value) { return JSON.parse(JSON.stringify(value)); }
  function isUuid(value) { return UUID.test(String(value || '')); }
  function makeUuid() {
    try { if (typeof crypto !== 'undefined' && crypto.randomUUID) return crypto.randomUUID(); } catch (_) {}
    const bytes = new Uint8Array(16);
    try {
      if (typeof crypto !== 'undefined' && crypto.getRandomValues) crypto.getRandomValues(bytes);
      else for (let i = 0; i < bytes.length; i++) bytes[i] = Math.floor(Math.random() * 256);
    } catch (_) {
      for (let i = 0; i < bytes.length; i++) bytes[i] = Math.floor(Math.random() * 256);
    }
    bytes[6] = (bytes[6] & 15) | 64;
    bytes[8] = (bytes[8] & 63) | 128;
    const hex = Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
    return hex.slice(0, 8) + '-' + hex.slice(8, 12) + '-' + hex.slice(12, 16) + '-' + hex.slice(16, 20) + '-' + hex.slice(20);
  }
  function clean(value, max) { return String(value == null ? '' : value).trim().slice(0, max); }
  function safeArtwork(value) {
    const raw = clean(value, 2048);
    try {
      const url = new URL(raw);
      return url.protocol === 'https:' && !url.username && !url.password ? url.toString() : '';
    } catch (_) { return ''; }
  }
  function dateIso(value) {
    const date = new Date(Number(value) || Date.now());
    if (!Number.isFinite(date.getTime())) throw new Error('Invalid collection timestamp');
    return date.toISOString();
  }
  function identityOf(track) {
    if (!track || typeof track !== 'object') return null;
    const provider = clean(track.provider, 32).toLowerCase();
    const providerTrackId = clean(track.providerTrackId, 512);
    const pattern = PROVIDERS[provider];
    if (!pattern || !pattern.test(providerTrackId)) return null;
    return { provider, providerTrackId: provider === 'community' ? providerTrackId.toLowerCase() : providerTrackId };
  }
  function identityKey(identity) { return identity.provider + '|' + identity.providerTrackId; }

  function createCollectionSync(adapters) {
    const io = adapters || {};
    const api = io.api;
    const getUserId = typeof io.getUserId === 'function' ? io.getUserId : () => '';
    const onStatus = typeof io.onStatus === 'function' ? io.onStatus : () => {};
    const stateCache = new Map();
    const locks = new Map();

    function stateKey(userId) { return 'library-sync:' + userId; }
    function newState(userId) {
      return {
        version: 1, userId, lastServerRevision: 0,
        queue: [], inbox: [], appliedRevisions: [],
        mappings: {}, tracks: {}, skippedLocalOnly: 0,
        lastSyncAt: 0, initialSnapshotQueued: false,
        bootstrapMutations: null, bootstrapCursor: 0
      };
    }
    function stateFor(userId) {
      if (stateCache.has(userId)) return stateCache.get(userId);
      let stored = null;
      try { stored = typeof io.load === 'function' ? io.load(userId, stateKey(userId)) : null; } catch (_) {}
      if (!stored || stored.version !== 1 || stored.userId !== userId) stored = newState(userId);
      stored.queue = Array.isArray(stored.queue) ? stored.queue.filter((x) => x && x.mutation && isUuid(x.operationId)).slice(0, MAX_QUEUE) : [];
      stored.inbox = Array.isArray(stored.inbox) ? stored.inbox.filter((x) => x && Number.isSafeInteger(Number(x.server_revision))).slice(-MAX_INBOX) : [];
      stored.appliedRevisions = Array.isArray(stored.appliedRevisions) ? stored.appliedRevisions.filter((x) => Number.isSafeInteger(Number(x))).slice(-MAX_INBOX) : [];
      stored.mappings = stored.mappings && typeof stored.mappings === 'object' ? stored.mappings : {};
      stored.tracks = stored.tracks && typeof stored.tracks === 'object' ? stored.tracks : {};
      stateCache.set(userId, stored);
      return stored;
    }
    function persist(userId, state) {
      try {
        return typeof io.save === 'function' && io.save(userId, clone(state), stateKey(userId)) !== false;
      } catch (_) { return false; }
    }
    function currentUser() {
      const userId = clean(getUserId(), 64).toLowerCase();
      if (!isUuid(userId)) throw new Error('Войдите в аккаунт VibeMusic, чтобы синхронизировать библиотеку');
      return userId;
    }
    function assertSameAccount(userId) {
      if (clean(getUserId(), 64).toLowerCase() !== userId) {
        throw new Error('Аккаунт изменился во время синхронизации. Повторите операцию.');
      }
    }
    function status(value) {
      try { onStatus(clone(value)); } catch (_) {}
    }
    function sanitizeTrack(track) {
      if (!track || typeof track !== 'object') return null;
      return {
        id: clean(track.id, 300),
        provider: clean(track.provider, 32).toLowerCase(),
        providerTrackId: clean(track.providerTrackId, 512),
        title: clean(track.title, 300),
        artist: clean(track.artist, 300),
        album: clean(track.album, 300),
        artworkUrl: safeArtwork(track.artworkUrl),
        durationMs: Math.max(0, Math.min(86400000, Number(track.durationMs) || 0))
      };
    }
    function sanitizeMutation(mutation) {
      const result = { entityType: mutation.entityType, operation: mutation.operation };
      if (mutation.track) result.track = sanitizeTrack(mutation.track);
      if (mutation.playlist) result.playlist = {
        id: clean(mutation.playlist.id, 64),
        name: clean(mutation.playlist.name, 80)
      };
      if (mutation.previousName != null) result.previousName = clean(mutation.previousName, 80);
      if (mutation.item) {
        result.item = Object.assign(sanitizeTrack(mutation.item) || {}, {
          syncId: clean(mutation.item.syncId, 64),
          position: Math.max(0, Number(mutation.item.position) || 0)
        });
      }
      if (mutation.event) result.event = {
        eventId: clean(mutation.event.eventId, 64),
        playedAt: Math.max(0, Number(mutation.event.playedAt) || 0)
      };
      return result;
    }

    function enqueue(mutation) {
      // Device-local audio references must never enter the account sync outbox.
      if ((mutation && mutation.track && mutation.track.localFileId) ||
          (mutation && mutation.item && mutation.item.localFileId) ||
          (mutation && mutation.event && mutation.event.localFileId)) return false;
      let userId;
      try { userId = currentUser(); } catch (_) { return false; }
      if (!mutation || !ENTITY_TYPES.has(mutation.entityType)) return false;
      const state = stateFor(userId);
      if (state.queue.length >= MAX_QUEUE) {
        status({ type: 'error', message: 'Очередь синхронизации переполнена; локальная библиотека сохранена.' });
        return false;
      }
      const entry = {
        operationId: makeUuid(), createdAt: Date.now(), attempts: 0,
        mutation: sanitizeMutation(mutation)
      };
      state.queue.push(entry);
      const saved = persist(userId, state);
      if (!saved) state.queue.pop();
      return saved;
    }

    function buildBootstrapMutations() {
      if (!io.collection || typeof io.collection.getData !== 'function') return [];
      const data = io.collection.getData() || {};
      const mutations = [];
      (Array.isArray(data.favorites) ? data.favorites : []).forEach((track) => {
        if (identityOf(track)) mutations.push({ entityType: 'favorite', operation: 'upsert', track });
      });
      (Array.isArray(data.playlists) ? data.playlists : []).forEach((playlist) => {
        if (!playlist || !isUuid(playlist.id)) return;
        mutations.push({
          entityType: 'playlist', operation: 'upsert', playlist: { id: playlist.id, name: playlist.name }
        });
        (Array.isArray(playlist.tracks) ? playlist.tracks : []).forEach((item, index) => {
          if (!item || !identityOf(item) || !isUuid(item.syncId)) return;
          mutations.push({
            entityType: 'playlist_item', operation: 'upsert',
            playlist: { id: playlist.id, name: playlist.name },
            item: Object.assign({}, item, { position: Math.max(0, Number(item.position) || index * 1024) })
          });
        });
      });
      (Array.isArray(data.history) ? data.history : []).forEach((event) => {
        if (event && isUuid(event.eventId) && identityOf(event)) {
          mutations.push({ entityType: 'history_event', operation: 'upsert', track: event, event });
        }
      });
      return mutations.map(sanitizeMutation);
    }

    function bootstrapOperationKey(mutation) {
      if (!mutation) return '';
      if (mutation.entityType === 'favorite') {
        const identity = identityOf(mutation.track);
        return identity ? 'favorite|' + identityKey(identity) : '';
      }
      if (mutation.entityType === 'playlist') {
        return isUuid(mutation.playlist && mutation.playlist.id) ? 'playlist|' + mutation.playlist.id : '';
      }
      if (mutation.entityType === 'playlist_item') {
        const item = mutation.item || mutation.track;
        return isUuid(item && item.syncId) ? 'playlist_item|' + item.syncId : '';
      }
      if (mutation.entityType === 'history_event') {
        const event = mutation.event || {};
        return isUuid(event.eventId) ? 'history_event|' + event.eventId : '';
      }
      return '';
    }

    // Stores a fixed, URL-free snapshot once per account, then moves it into the
    // regular outbox in bounded batches. Queue and cursor are committed atomically.
    function seedInitialSnapshot(userId) {
      const state = stateFor(userId);
      if (state.initialSnapshotQueued) return true;
      if (!Array.isArray(state.bootstrapMutations)) state.bootstrapMutations = buildBootstrapMutations();
      let cursor = Math.max(0, Number(state.bootstrapCursor) || 0);
      const capacity = Math.max(0, MAX_QUEUE - state.queue.length);
      const queuedKeys = new Set(state.queue.map((entry) => bootstrapOperationKey(entry.mutation)).filter(Boolean));
      const batch = [];
      while (cursor < state.bootstrapMutations.length && batch.length < capacity) {
        const mutation = state.bootstrapMutations[cursor++];
        const key = bootstrapOperationKey(mutation);
        if (key && queuedKeys.has(key)) continue;
        if (key) queuedKeys.add(key);
        batch.push(mutation);
      }
      batch.forEach((mutation) => state.queue.push({
        operationId: makeUuid(), createdAt: Date.now(), attempts: 0,
        mutation: sanitizeMutation(mutation)
      }));
      state.bootstrapCursor = cursor;
      const complete = state.bootstrapCursor >= state.bootstrapMutations.length;
      if (complete) {
        state.initialSnapshotQueued = true;
        state.bootstrapMutations = null;
        state.bootstrapCursor = 0;
      }
      if (!persist(userId, state)) throw new Error('Could not persist the initial library snapshot');
      return complete;
    }

    async function request(userId, path, options) {
      assertSameAccount(userId);
      if (typeof api !== 'function') throw new Error('Supabase REST client is unavailable');
      return api(path, options || {});
    }
    function queryPart(value) { return encodeURIComponent(String(value)); }
    function tableQuery(table, select, filters, extra) {
      const parts = ['select=' + queryPart(select)];
      Object.keys(filters || {}).forEach((key) => parts.push(key + '=' + queryPart(filters[key])));
      Object.keys(extra || {}).forEach((key) => parts.push(key + '=' + queryPart(extra[key])));
      return '/rest/v1/' + table + '?' + parts.join('&');
    }
    async function getRows(userId, table, select, filters, extra) {
      const rows = await request(userId, tableQuery(table, select, filters, extra), { method: 'GET' });
      if (!Array.isArray(rows)) throw new Error('Supabase returned an invalid ' + table + ' response');
      return rows;
    }
    async function getOne(userId, table, select, filters) {
      const rows = await getRows(userId, table, select, filters, { limit: 1 });
      return rows[0] || null;
    }
    async function post(userId, table, payload) {
      return request(userId, '/rest/v1/' + table, {
        method: 'POST', body: payload, prefer: 'return=representation'
      });
    }
    async function patch(userId, table, filters, payload) {
      return request(userId, tableQuery(table, '*', filters), {
        method: 'PATCH', body: payload, prefer: 'return=representation'
      });
    }
    function firstRow(value) {
      if (Array.isArray(value)) return value[0] || null;
      return value && typeof value === 'object' ? value : null;
    }
    function isConflict(error) { return Number(error && error.status) === 409; }
    function trackPayload(track, identity) {
      return {
        provider: identity.provider,
        provider_track_id: identity.providerTrackId,
        title: clean(track.title, 300) || 'Без названия',
        artist: clean(track.artist, 300) || 'Неизвестный исполнитель',
        album: clean(track.album, 300),
        artwork_url: safeArtwork(track.artworkUrl),
        duration_ms: Math.max(0, Math.min(86400000, Number(track.durationMs) || 0))
      };
    }
    async function findTrack(userId, identity) {
      return getOne(userId, 'user_library_tracks', 'id,provider,provider_track_id,deleted_at,server_revision',
        { user_id: 'eq.' + userId, provider: 'eq.' + identity.provider, provider_track_id: 'eq.' + identity.providerTrackId });
    }
    async function ensureTrack(userId, track) {
      const identity = identityOf(track);
      if (!identity) return null;
      const key = identityKey(identity);
      const state = stateFor(userId);
      const mappedId = state.mappings[key];
      let row = null;
      if (isUuid(mappedId)) {
        row = await getOne(userId, 'user_library_tracks', 'id,provider,provider_track_id,deleted_at,server_revision',
          { user_id: 'eq.' + userId, id: 'eq.' + mappedId });
        if (row && (row.provider !== identity.provider || row.provider_track_id !== identity.providerTrackId)) {
          throw new Error('Cloud track mapping identity mismatch; remote row preserved');
        }
      }
      if (!row) row = await findTrack(userId, identity);
      if (!row) {
        try {
          row = firstRow(await post(userId, 'user_library_tracks', trackPayload(track, identity)));
        } catch (error) {
          if (!isConflict(error)) throw error;
          row = await findTrack(userId, identity);
          if (!row) throw error;
        }
      }
      if (!row || !isUuid(row.id)) throw new Error('Supabase did not return a valid cloud track UUID');
      if (row.deleted_at) throw new Error('This track is deleted in the cloud library; stale upload was blocked');
      state.mappings[key] = row.id;
      state.tracks[row.id] = trackPayload(track, identity);
      if (!persist(userId, state)) throw new Error('Could not persist the local track mapping');
      return row;
    }
    async function resolveTrack(userId, track) {
      const identity = identityOf(track);
      if (!identity) return null;
      const state = stateFor(userId);
      const mappedId = state.mappings[identityKey(identity)];
      if (isUuid(mappedId)) {
        const mapped = await getOne(userId, 'user_library_tracks', 'id,provider,provider_track_id,deleted_at,server_revision',
          { user_id: 'eq.' + userId, id: 'eq.' + mappedId });
        if (mapped && mapped.provider === identity.provider && mapped.provider_track_id === identity.providerTrackId) return mapped;
      }
      const row = await findTrack(userId, identity);
      if (row) {
        state.mappings[identityKey(identity)] = row.id;
        if (!persist(userId, state)) throw new Error('Could not persist the local track mapping');
      }
      return row;
    }
    async function ensurePlaylist(userId, playlist, previousName) {
      if (!playlist || !isUuid(playlist.id)) throw new Error('Playlist does not have a stable UUID');
      const id = String(playlist.id).toLowerCase();
      const filters = { user_id: 'eq.' + userId, id: 'eq.' + id };
      let row = await getOne(userId, 'user_library_playlists', 'id,name,deleted_at,server_revision', filters);
      if (!row) {
        try {
          row = firstRow(await post(userId, 'user_library_playlists', { id, name: clean(playlist.name, 80) }));
        } catch (error) {
          if (!isConflict(error)) throw error;
          row = await getOne(userId, 'user_library_playlists', 'id,name,deleted_at,server_revision', filters);
          if (!row) throw error;
        }
      }
      if (!row || row.id !== id) throw new Error('Supabase did not return the expected playlist');
      if (row.deleted_at) throw new Error('Playlist was deleted remotely; stale upload was blocked');
      const desiredName = clean(playlist.name, 80);
      if (row.name !== desiredName) {
        if (!previousName || row.name !== previousName) throw new Error('Playlist name conflict; remote version was preserved');
        const result = await patch(userId, 'user_library_playlists', {
          user_id: 'eq.' + userId, id: 'eq.' + id, name: 'eq.' + previousName, deleted_at: 'is.null'
        }, { name: desiredName });
        const updated = firstRow(result);
        if (!updated || updated.name !== desiredName) throw new Error('Playlist was renamed on another device; remote version was preserved');
        row = updated;
      }
      return row;
    }
    async function deletePlaylist(userId, playlist) {
      if (!playlist || !isUuid(playlist.id)) return;
      const row = await getOne(userId, 'user_library_playlists', 'id,deleted_at',
        { user_id: 'eq.' + userId, id: 'eq.' + playlist.id });
      if (!row || row.deleted_at) return;
      await patch(userId, 'user_library_playlists', {
        user_id: 'eq.' + userId, id: 'eq.' + playlist.id, deleted_at: 'is.null'
      }, { deleted_at: new Date().toISOString() });
    }
    async function syncFavorite(userId, mutation) {
      const track = mutation.track;
      if (mutation.operation === 'upsert') {
        const trackRow = await ensureTrack(userId, track);
        if (!trackRow) return 'skipped';
        const filters = { user_id: 'eq.' + userId, track_id: 'eq.' + trackRow.id };
        const row = await getOne(userId, 'user_library_favorites', 'track_id,deleted_at', filters);
        if (!row) {
          try { await post(userId, 'user_library_favorites', { track_id: trackRow.id }); }
          catch (error) { if (!isConflict(error)) throw error; }
        } else if (row.deleted_at) {
          await patch(userId, 'user_library_favorites', filters, { deleted_at: null });
        }
        return 'sent';
      }
      const trackRow = await resolveTrack(userId, track);
      if (!trackRow) return 'skipped';
      const filters = { user_id: 'eq.' + userId, track_id: 'eq.' + trackRow.id, deleted_at: 'is.null' };
      await patch(userId, 'user_library_favorites', filters, { deleted_at: new Date().toISOString() });
      return 'sent';
    }
    async function syncPlaylist(userId, mutation) {
      if (mutation.operation === 'delete') return deletePlaylist(userId, mutation.playlist);
      await ensurePlaylist(userId, mutation.playlist, mutation.previousName || null);
      return 'sent';
    }
    async function syncPlaylistItem(userId, mutation) {
      const playlist = mutation.playlist;
      const item = mutation.item || mutation.track;
      if (!playlist || !item || !isUuid(item.syncId)) return 'skipped';
      if (mutation.operation === 'upsert') {
        await ensurePlaylist(userId, playlist, null);
        const trackRow = await ensureTrack(userId, item);
        if (!trackRow) return 'skipped';
        const position = Math.max(0, Number(item.position) || Math.max(0, (playlist.tracks || []).findIndex((x) => x.syncId === item.syncId)) * 1024);
        const filters = { user_id: 'eq.' + userId, id: 'eq.' + item.syncId };
        let row = await getOne(userId, 'user_library_playlist_items', 'id,playlist_id,track_id,position,deleted_at', filters);
        if (!row) {
          try {
            row = firstRow(await post(userId, 'user_library_playlist_items', {
              id: item.syncId, playlist_id: playlist.id, track_id: trackRow.id, position
            }));
            if (!row) {
              row = await getOne(userId, 'user_library_playlist_items', 'id,playlist_id,track_id,position,deleted_at', filters);
            }
          } catch (error) {
            if (!isConflict(error)) throw error;
            row = await getOne(userId, 'user_library_playlist_items', 'id,playlist_id,track_id,position,deleted_at', filters);
            if (!row) throw error;
          }
        }
        if (row) {
          if (row.playlist_id !== playlist.id || row.track_id !== trackRow.id) throw new Error('Playlist item UUID collision; remote row preserved');
          if (row.deleted_at) throw new Error('Playlist item was deleted remotely; stale upload was blocked');
          if (Number(row.position) !== position) throw new Error('Playlist order conflict; remote order was preserved');
        }
        return 'sent';
      }
      const trackRow = await resolveTrack(userId, item);
      if (!trackRow) return 'sent';
      const row = await getOne(userId, 'user_library_playlist_items', 'id,playlist_id,track_id,deleted_at',
        { user_id: 'eq.' + userId, id: 'eq.' + item.syncId, playlist_id: 'eq.' + playlist.id });
      if (row && row.track_id !== trackRow.id) throw new Error('Playlist item identity conflict; remote row preserved');
      if (row && !row.deleted_at) {
        await patch(userId, 'user_library_playlist_items', {
          user_id: 'eq.' + userId, id: 'eq.' + item.syncId, playlist_id: 'eq.' + playlist.id, deleted_at: 'is.null'
        }, { deleted_at: new Date().toISOString() });
      }
      return 'sent';
    }
    async function syncHistory(userId, mutation) {
      const event = mutation.event || {};
      if (!isUuid(event.eventId)) return 'skipped';
      if (mutation.operation === 'delete') {
        const row = await getOne(userId, 'user_library_history', 'id,deleted_at',
          { user_id: 'eq.' + userId, id: 'eq.' + event.eventId });
        if (row && !row.deleted_at) {
          await patch(userId, 'user_library_history', {
            user_id: 'eq.' + userId, id: 'eq.' + event.eventId, deleted_at: 'is.null'
          }, { deleted_at: new Date().toISOString() });
        }
        return 'sent';
      }
      const trackRow = await ensureTrack(userId, mutation.track);
      if (!trackRow) return 'skipped';
      const payload = {
        id: event.eventId, track_id: trackRow.id, played_at: dateIso(event.playedAt),
        listened_ms: 0, completed: false
      };
      try {
        await post(userId, 'user_library_history', payload);
      } catch (error) {
        if (!isConflict(error)) throw error;
        const row = await getOne(userId, 'user_library_history', 'id,track_id,played_at,listened_ms,completed',
          { user_id: 'eq.' + userId, id: 'eq.' + event.eventId });
        if (!row || row.track_id !== trackRow.id || Date.parse(row.played_at) !== Date.parse(payload.played_at) ||
            Number(row.listened_ms) !== 0 || row.completed !== false) {
          throw new Error('History event UUID conflict; remote event was preserved');
        }
      }
      return 'sent';
    }
    async function pushOne(userId, mutation) {
      switch (mutation.entityType) {
        case 'favorite': return syncFavorite(userId, mutation);
        case 'playlist': return syncPlaylist(userId, mutation);
        case 'playlist_item': return syncPlaylistItem(userId, mutation);
        case 'history_event': return syncHistory(userId, mutation);
        default: return 'skipped';
      }
    }
    async function flushOutbox(userId) {
      const state = stateFor(userId);
      let sent = 0, skipped = 0;
      while (state.queue.length) {
        assertSameAccount(userId);
        const entry = state.queue[0];
        try {
          const outcome = await pushOne(userId, entry.mutation);
          if (outcome === 'skipped') { skipped++; state.skippedLocalOnly++; }
          else sent++;
          state.queue.shift();
          if (!persist(userId, state)) throw new Error('Could not acknowledge the local sync operation');
        } catch (error) {
          entry.attempts = (Number(entry.attempts) || 0) + 1;
          entry.lastError = clean(error && error.message, 500);
          persist(userId, state);
          throw error;
        }
      }
      return { sent, skipped, pending: state.queue.length };
    }

    function localTrackFromCloud(row) {
      const provider = clean(row && row.provider, 32).toLowerCase();
      const providerTrackId = clean(row && row.provider_track_id, 512);
      const pattern = PROVIDERS[provider];
      if (!pattern || !pattern.test(providerTrackId)) throw new Error('Cloud track has an invalid provider identity');
      let id;
      if (provider === 'itunes') id = 'itunes:' + providerTrackId;
      else if (provider === 'apple_music') id = 'chart-am:' + providerTrackId;
      else if (provider === 'community') id = 'community:' + providerTrackId.toLowerCase();
      else id = provider + ':' + providerTrackId;
      return {
        id, provider, providerTrackId,
        title: clean(row.title, 300) || 'Без названия',
        artist: clean(row.artist, 300) || 'Неизвестный исполнитель',
        album: clean(row.album, 300),
        artworkUrl: safeArtwork(row.artwork_url),
        streamUrl: '', durationMs: Math.max(0, Number(row.duration_ms) || 0),
        source: 'Облачная библиотека', webpageUrl: '', isPreview: false
      };
    }
    function getCloudTrack(userId, cloudTrackId) {
      const row = stateFor(userId).tracks[cloudTrackId];
      if (!row) throw new Error('Change feed references a track not yet received');
      return localTrackFromCloud(row);
    }
    function persistRemoteCollectionChange(saved, entityType) {
      if (saved === false) {
        throw new Error('Could not persist remote ' + entityType + ' change');
      }
    }

    function applyChange(userId, change) {
      const state = stateFor(userId);
      const payload = change.payload || {};
      if (payload.user_id !== userId) throw new Error('Cloud change belongs to another account');
      if (change.entity_type === 'track') {
        if (change.operation === 'upsert') {
          if (!isUuid(payload.id) || payload.id !== change.entity_id) throw new Error('Cloud track ID mismatch');
          localTrackFromCloud(payload);
          state.tracks[payload.id] = payload;
        }
        return;
      }
      if (!io.collection) throw new Error('Collection store is not attached');
      if (change.entity_type === 'favorite') {
        const cloudTrackId = payload.track_id;
        if (!isUuid(cloudTrackId) || cloudTrackId !== change.entity_id) throw new Error('Cloud favourite ID mismatch');
        const track = getCloudTrack(userId, cloudTrackId);
        persistRemoteCollectionChange(
          io.collection.applyRemoteFavorite(track, change.operation === 'upsert' && !payload.deleted_at),
          'favorite'
        );
        return;
      }
      if (change.entity_type === 'playlist') {
        if (!isUuid(payload.id) || payload.id !== change.entity_id) throw new Error('Cloud playlist ID mismatch');
        persistRemoteCollectionChange(io.collection.applyRemotePlaylist({
          id: payload.id, name: payload.name,
          createdAt: Date.parse(payload.created_at) || Date.now(),
          updatedAt: Date.parse(payload.updated_at) || Date.now()
        }, change.operation === 'delete' || !!payload.deleted_at), 'playlist');
        return;
      }
      if (change.entity_type === 'playlist_item') {
        if (!isUuid(payload.id) || payload.id !== change.entity_id || !isUuid(payload.playlist_id)) {
          throw new Error('Cloud playlist item ID mismatch');
        }
        const track = getCloudTrack(userId, payload.track_id);
        track.syncId = payload.id;
        track.position = Number(payload.position) || 0;
        persistRemoteCollectionChange(
          io.collection.applyRemotePlaylistItem(payload.playlist_id, track,
            change.operation === 'delete' || !!payload.deleted_at),
          'playlist item'
        );
        return;
      }
      if (change.entity_type === 'history_event') {
        if (!isUuid(payload.id) || payload.id !== change.entity_id) throw new Error('Cloud history event ID mismatch');
        const track = getCloudTrack(userId, payload.track_id);
        const playedAt = Date.parse(payload.played_at);
        persistRemoteCollectionChange(io.collection.applyRemoteHistory(Object.assign(track, {
          eventId: payload.id, playedAt: Number.isFinite(playedAt) ? playedAt : 0
        }), change.operation === 'delete' || !!payload.deleted_at), 'history');
      }
    }
    async function applyInbox(userId, limit) {
      const state = stateFor(userId);
      const pending = state.inbox.slice().sort((a, b) => Number(a.server_revision) - Number(b.server_revision)).slice(0, limit);
      let applied = 0;
      for (const change of pending) {
        assertSameAccount(userId);
        applyChange(userId, change);

        // Update the in-memory acknowledgement only after the durable sync-state write succeeds.
        const previousInbox = state.inbox;
        const previousAppliedRevisions = state.appliedRevisions;
        state.inbox = previousInbox.filter(
          (entry) => Number(entry.server_revision) !== Number(change.server_revision)
        );
        state.appliedRevisions = previousAppliedRevisions.concat(Number(change.server_revision)).slice(-MAX_INBOX);
        if (!persist(userId, state)) {
          state.inbox = previousInbox;
          state.appliedRevisions = previousAppliedRevisions;
          throw new Error('Could not persist the applied cloud change');
        }
        applied++;
      }
      return applied;
    }
    async function pullPage(userId, limit) {
      const state = stateFor(userId);
      if (state.inbox.length) return 0;
      const cursor = Number(state.lastServerRevision) || 0;
      const rows = await getRows(userId, 'user_library_changes',
        'server_revision,entity_type,entity_id,operation,payload,created_at',
        { user_id: 'eq.' + userId, server_revision: 'gt.' + cursor },
        { order: 'server_revision.asc', limit: String(limit) });
      let previous = cursor;
      const page = [];
      rows.forEach((row) => {
        const revision = Number(row.server_revision);
        if (!Number.isSafeInteger(revision) || revision <= previous) throw new Error('Server change revisions are not strictly increasing');
        if (!ENTITY_TYPES.has(row.entity_type) || !isUuid(row.entity_id)) throw new Error('Server change row has an invalid entity identity');
        if (row.operation !== 'upsert' && row.operation !== 'delete') throw new Error('Server change row has an invalid operation');
        if (!row.payload || row.payload.user_id !== userId) throw new Error('Server change row has an invalid account payload');
        page.push(row);
        previous = revision;
      });
      if (!page.length) return 0;
      if (state.inbox.length + page.length > MAX_INBOX) throw new Error('Pending cloud inbox is full; apply changes before fetching more');
      state.inbox = state.inbox.concat(page);
      state.lastServerRevision = previous;
      if (!persist(userId, state)) throw new Error('Could not persist cloud inbox and cursor');
      return page.length;
    }
    async function runSync(options) {
      const userId = currentUser();
      if (locks.has(userId)) return locks.get(userId);
      const promise = (async () => {
        const settings = options || {};
        const pageSize = Math.max(1, Math.min(500, Number(settings.pageSize) || 100));
        const maxPages = Math.max(1, Math.min(20, Number(settings.maxPages) || 10));
        status({ type: 'busy', userId });
        try {
          let pushed = { sent: 0, skipped: 0, pending: 0 };
          let bootstrapComplete = seedInitialSnapshot(userId);
          while (!bootstrapComplete) {
            const batch = await flushOutbox(userId);
            pushed.sent += batch.sent;
            pushed.skipped += batch.skipped;
            pushed.pending = batch.pending;
            bootstrapComplete = seedInitialSnapshot(userId);
          }
          const flushed = await flushOutbox(userId);
          pushed.sent += flushed.sent;
          pushed.skipped += flushed.skipped;
          pushed.pending = flushed.pending;
          let applied = await applyInbox(userId, 500);
          let pulled = 0;
          for (let page = 0; page < maxPages; page++) {
            const count = await pullPage(userId, pageSize);
            if (!count) break;
            pulled += count;
            applied += await applyInbox(userId, 500);
            if (count < pageSize) break;
          }
          const state = stateFor(userId);
          state.lastSyncAt = Date.now();
          if (!persist(userId, state)) throw new Error('Could not persist sync completion');
          const result = { pushed: pushed.sent, skippedLocalOnly: pushed.skipped, pulled, applied, pending: state.queue.length };
          status({ type: 'success', result });
          return result;
        } catch (error) {
          status({ type: 'error', message: clean(error && error.message, 500) || 'Collection sync failed' });
          throw error;
        } finally {
          locks.delete(userId);
        }
      })();
      locks.set(userId, promise);
      return promise;
    }
    function getSummary() {
      let userId;
      try { userId = currentUser(); } catch (_) { return { signedIn: false, pending: 0, lastSyncAt: 0 }; }
      const state = stateFor(userId);
      return {
        signedIn: true, pending: state.queue.length, inbox: state.inbox.length,
        lastServerRevision: Number(state.lastServerRevision) || 0,
        lastSyncAt: Number(state.lastSyncAt) || 0,
        skippedLocalOnly: Number(state.skippedLocalOnly) || 0
      };
    }

    return {
      enqueue, syncOnce: runSync, flushOutbox: async () => flushOutbox(currentUser()),
      pullPage: async (limit) => pullPage(currentUser(), Math.max(1, Math.min(500, Number(limit) || 100))),
      applyInbox: async (limit) => applyInbox(currentUser(), Math.max(1, Math.min(500, Number(limit) || 200))),
      getSummary, identityOf
    };
  }

  return { createCollectionSync, identityOf, isUuid };
});
