'use strict';
const test = require('node:test');
const assert = require('node:assert/strict');
const { createCollectionStore } = require('../js/collection.js');
const { createCollectionSync, identityOf } = require('../js/collection-sync.js');

const USER_A = '11111111-1111-4111-8111-111111111111';
const USER_B = '22222222-2222-4222-8222-222222222222';

function uuid() {
  const hex = 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx';
  return hex.replace(/[xy]/g, c => {
    const r = Math.floor(Math.random() * 16);
    return (c === 'x' ? r : (r & 3) | 8).toString(16);
  });
}
function clone(value) { return JSON.parse(JSON.stringify(value)); }

function makeSupabaseMock(getUserId) {
  const tables = {
    user_library_tracks: [],
    user_library_favorites: [],
    user_library_playlists: [],
    user_library_playlist_items: [],
    user_library_history: [],
    user_library_changes: []
  };
  const revisions = new Map();
  const posts = [];
  let requests = 0;

  function recordChange(table, row) {
    const userId = row.user_id;
    const revision = (revisions.get(userId) || 0) + 1;
    revisions.set(userId, revision);
    row.server_revision = revision;
    row.updated_at = new Date(Date.now() + revision).toISOString();
    const entityTypes = {
      user_library_tracks: 'track',
      user_library_favorites: 'favorite',
      user_library_playlists: 'playlist',
      user_library_playlist_items: 'playlist_item',
      user_library_history: 'history_event'
    };
    const entityId = table === 'user_library_favorites' ? row.track_id : row.id;
    tables.user_library_changes.push({
      user_id: userId, server_revision: revision,
      entity_type: entityTypes[table], entity_id: entityId,
      operation: row.deleted_at ? 'delete' : 'upsert', payload: clone(row),
      created_at: row.updated_at
    });
  }

  function matches(row, params) {
    for (const [key, value] of params.entries()) {
      if (['select', 'order', 'limit'].includes(key)) continue;
      if (value.startsWith('eq.')) {
        if (String(row[key] == null ? '' : row[key]) !== value.slice(3)) return false;
      } else if (value === 'is.null') {
        if (row[key] != null) return false;
      } else if (value.startsWith('gt.')) {
        if (!(Number(row[key]) > Number(value.slice(3)))) return false;
      }
    }
    return true;
  }

  async function api(path, options = {}) {
    requests++;
    const url = new URL(path, 'https://supabase.test');
    const match = /^\/rest\/v1\/([a-z_]+)$/.exec(url.pathname);
    if (!match) throw new Error('Unexpected mock URL: ' + path);
    const table = match[1];
    if (!tables[table]) throw new Error('Unexpected table: ' + table);
    const method = options.method || 'GET';
    if (method === 'GET') {
      let rows = tables[table].filter(row => matches(row, url.searchParams));
      const order = url.searchParams.get('order');
      if (order) {
        const [column, direction] = order.split('.');
        rows = rows.slice().sort((a, b) => {
          const left = a[column], right = b[column];
          return (left < right ? -1 : left > right ? 1 : 0) * (direction === 'desc' ? -1 : 1);
        });
      }
      const limit = Number(url.searchParams.get('limit'));
      if (Number.isFinite(limit) && limit > 0) rows = rows.slice(0, limit);
      return clone(rows);
    }
    if (method === 'POST') {
      const body = clone(options.body || {});
      const userId = getUserId();
      const row = Object.assign({}, body, {
        user_id: userId,
        created_at: new Date().toISOString(),
        updated_at: new Date().toISOString(),
        deleted_at: null
      });
      if (table !== 'user_library_favorites' && !row.id) row.id = uuid();
      const duplicate = tables[table].some(existing => {
        if (existing.user_id !== userId) return false;
        if (table === 'user_library_tracks') return existing.provider === row.provider && existing.provider_track_id === row.provider_track_id;
        if (table === 'user_library_favorites') return existing.track_id === row.track_id;
        return existing.id === row.id;
      });
      if (duplicate) throw Object.assign(new Error('duplicate key'), { status: 409 });
      if (table === 'user_library_tracks') row.duration_ms = Number(row.duration_ms) || 0;
      if (table === 'user_library_history') {
        row.listened_ms = Number(row.listened_ms) || 0;
        row.completed = row.completed === true;
      }
      tables[table].push(row);
      recordChange(table, row);
      posts.push({ table, body });
      return [clone(row)];
    }
    if (method === 'PATCH') {
      const rows = tables[table].filter(row => matches(row, url.searchParams));
      for (const row of rows) {
        Object.assign(row, clone(options.body || {}));
        recordChange(table, row);
      }
      return clone(rows);
    }
    throw new Error('Unsupported mock method: ' + method);
  }

  return { api, tables, posts, getRequests: () => requests };
}

function fixture(initial = null) {
  let userId = USER_A;
  const collectionData = { value: initial ? clone(initial) : null };
  const syncData = new Map();
  let failCollectionSave = false;
  let failSyncSaveForAppliedRevision = null;
  const collection = createCollectionStore({
    load: () => collectionData.value,
    save: value => {
      if (failCollectionSave) return false;
      collectionData.value = value;
      return true;
    }
  });
  const mock = makeSupabaseMock(() => userId);
  const sync = createCollectionSync({
    api: mock.api,
    getUserId: () => userId,
    collection,
    load: uid => syncData.get(uid) || null,
    save: (uid, value) => {
      if (failSyncSaveForAppliedRevision !== null &&
          (value.appliedRevisions || []).includes(failSyncSaveForAppliedRevision)) return false;
      syncData.set(uid, clone(value));
      return true;
    }
  });
  collection.subscribeMutations(sync.enqueue);
  return {
    collection, sync, mock, syncData,
    setUser: value => { userId = value; },
    setCollectionSaveFailure: value => { failCollectionSave = value; },
    setSyncSaveFailureForAppliedRevision: value => { failSyncSaveForAppliedRevision = value; },
    getPersistedCollection: () => collectionData.value ? clone(collectionData.value) : null,
    currentUser: () => userId
  };
}

test('sync identity accepts only explicit, validated provider IDs', () => {
  assert.deepEqual(identityOf({ provider: 'itunes', providerTrackId: '12345' }), {
    provider: 'itunes', providerTrackId: '12345'
  });
  assert.deepEqual(identityOf({ provider: 'community', providerTrackId: '550E8400-E29B-41D4-A716-446655440000' }), {
    provider: 'community', providerTrackId: '550e8400-e29b-41d4-a716-446655440000'
  });
  assert.equal(identityOf({ id: 'chart:3', provider: '', providerTrackId: '' }), null);
  assert.equal(identityOf({ provider: 'youtube_music', providerTrackId: '/cache/audio.mp3' }), null);
});

test('outbox is isolated by authenticated account', () => {
  const f = fixture();
  f.collection.toggleFavorite({
    id: 'itunes:12345', provider: 'itunes', providerTrackId: '12345',
    title: 'Track', artist: 'Artist'
  });
  assert.equal(f.sync.getSummary().pending, 1);
  f.setUser(USER_B);
  assert.equal(f.sync.getSummary().pending, 0);
  f.collection.toggleFavorite({
    id: 'itunes:67890', provider: 'itunes', providerTrackId: '67890',
    title: 'Other', artist: 'Artist'
  });
  assert.equal(f.sync.getSummary().pending, 1);
  f.setUser(USER_A);
  assert.equal(f.sync.getSummary().pending, 1);
});

test('sync pushes a favourite, pulls its change feed and updates the local collection without sending stream URLs', async () => {
  const f = fixture();
  const privateStream = 'https://temporary.example/signed-audio?token=do-not-upload';
  f.collection.toggleFavorite({
    id: 'itunes:12345', provider: 'itunes', providerTrackId: '12345',
    title: 'Track', artist: 'Artist', album: 'Album',
    artworkUrl: 'https://images.example/cover.jpg',
    streamUrl: privateStream, webpageUrl: 'https://music.example/track/12345',
    durationMs: 180000
  });

  const result = await f.sync.syncOnce();
  assert.equal(result.pushed, 1);
  assert.equal(result.pulled, 2);
  assert.equal(result.applied, 2);
  assert.equal(result.pending, 0);
  assert.equal(f.collection.getFavorites().length, 1);
  assert.equal(f.collection.getFavorites()[0].id, 'itunes:12345');
  assert.equal(f.collection.getFavorites()[0].streamUrl, privateStream);
  assert.equal(f.mock.posts.length, 2);
  const serializedPosts = JSON.stringify(f.mock.posts);
  const serializedOutbox = JSON.stringify(f.syncData.get(USER_A));
  assert.equal(serializedPosts.includes(privateStream), false);
  assert.equal(serializedPosts.includes('do-not-upload'), false);
  assert.equal(serializedPosts.includes('webpageUrl'), false);
  assert.equal(serializedOutbox.includes(privateStream), false);
  assert.equal(serializedOutbox.includes('do-not-upload'), false);
});

test('local tracks without a stable provider ID stay device-local and do not block the outbox', async () => {
  const f = fixture();
  f.collection.toggleFavorite({
    id: 'local:/music/demo.mp3', title: 'Local song', artist: 'Local artist',
    streamUrl: 'file:///music/demo.mp3'
  });
  const result = await f.sync.syncOnce();
  assert.equal(result.pushed, 0);
  assert.equal(result.skippedLocalOnly, 1);
  assert.equal(result.pending, 0);
  assert.equal(f.collection.getFavorites().length, 1);
  assert.equal(f.mock.posts.length, 0);
});

test('a remote playlist, membership and history feed can be applied idempotently', async () => {
  const f = fixture();
  const trackId = uuid();
  const playlistId = uuid();
  const itemId = uuid();
  const historyId = uuid();
  const cloudTrack = {
    id: trackId, user_id: USER_A, provider: 'itunes', provider_track_id: '998877',
    title: 'Remote track', artist: 'Remote artist', album: 'Album',
    artwork_url: '', duration_ms: 200000, created_at: new Date().toISOString(),
    updated_at: new Date().toISOString(), deleted_at: null
  };
  f.mock.tables.user_library_tracks.push(cloudTrack);
  const playlist = {
    id: playlistId, user_id: USER_A, name: 'Cloud playlist',
    created_at: new Date().toISOString(), updated_at: new Date().toISOString(), deleted_at: null
  };
  f.mock.tables.user_library_playlists.push(playlist);
  const item = {
    id: itemId, user_id: USER_A, playlist_id: playlistId, track_id: trackId,
    position: 1024, deleted_at: null
  };
  const history = {
    id: historyId, user_id: USER_A, track_id: trackId,
    played_at: new Date(500000).toISOString(), listened_ms: 0, completed: false, deleted_at: null
  };
  const changes = [
    { server_revision: 1, entity_type: 'track', entity_id: trackId, operation: 'upsert', payload: cloudTrack, user_id: USER_A },
    { server_revision: 2, entity_type: 'playlist', entity_id: playlistId, operation: 'upsert', payload: playlist, user_id: USER_A },
    { server_revision: 3, entity_type: 'playlist_item', entity_id: itemId, operation: 'upsert', payload: item, user_id: USER_A },
    { server_revision: 4, entity_type: 'history_event', entity_id: historyId, operation: 'upsert', payload: history, user_id: USER_A }
  ];
  f.mock.tables.user_library_changes.push(...changes.map(change => Object.assign({}, change, { created_at: new Date().toISOString() })));
  const count = await f.sync.pullPage(20);
  assert.equal(count, 4);
  assert.equal(await f.sync.applyInbox(20), 4);
  assert.equal(await f.sync.applyInbox(20), 0);
  assert.equal(f.collection.getPlaylists().length, 1);
  assert.equal(f.collection.getPlaylists()[0].id, playlistId);
  assert.equal(f.collection.getPlaylists()[0].tracks.length, 1);
  assert.equal(f.collection.getPlaylists()[0].tracks[0].syncId, itemId);
  assert.equal(f.collection.getHistory().length, 1);
  assert.equal(f.collection.getHistory()[0].eventId, historyId);
});


test('remote inbox entry remains pending when collection persistence fails', async () => {
  const f = fixture();
  const trackId = uuid();
  const cloudTrack = {
    id: trackId, user_id: USER_A, provider: 'itunes', provider_track_id: '778899',
    title: 'Retryable remote track', artist: 'Remote artist', album: 'Album',
    artwork_url: '', duration_ms: 190000, created_at: new Date().toISOString(),
    updated_at: new Date().toISOString(), deleted_at: null
  };
  const favorite = {
    user_id: USER_A, track_id: trackId, created_at: new Date().toISOString(),
    updated_at: new Date().toISOString(), deleted_at: null
  };
  f.mock.tables.user_library_changes.push(
    { user_id: USER_A, server_revision: 1, entity_type: 'track', entity_id: trackId,
      operation: 'upsert', payload: cloudTrack, created_at: cloudTrack.updated_at },
    { user_id: USER_A, server_revision: 2, entity_type: 'favorite', entity_id: trackId,
      operation: 'upsert', payload: favorite, created_at: favorite.updated_at }
  );

  f.setCollectionSaveFailure(true);
  await assert.rejects(f.sync.syncOnce(), /Could not persist remote favorite change/);

  const stateAfterFailure = f.syncData.get(USER_A);
  assert.equal(stateAfterFailure.inbox.length, 1);
  assert.equal(Number(stateAfterFailure.inbox[0].server_revision), 2);
  const persistedAfterFailure = f.getPersistedCollection();
  assert.deepEqual(persistedAfterFailure.favorites, []);
  assert.deepEqual(persistedAfterFailure.playlists, []);
  assert.deepEqual(persistedAfterFailure.history, []);

  f.setCollectionSaveFailure(false);
  const retry = await f.sync.syncOnce();
  assert.equal(retry.applied, 1);
  assert.equal(f.sync.getSummary().inbox, 0);
  assert.equal(f.collection.getFavorites().length, 1);
  assert.equal(f.collection.getFavorites()[0].id, 'itunes:778899');
});


test('PWA keeps a failed sync-state acknowledgement in memory for same-session retry', async () => {
  const f = fixture();
  const trackId = uuid();
  const cloudTrack = {
    id: trackId, user_id: USER_A, provider: 'itunes', provider_track_id: '778800',
    title: 'Retryable track', artist: 'Remote artist', album: 'Album',
    artwork_url: '', duration_ms: 190000, created_at: new Date().toISOString(),
    updated_at: new Date().toISOString(), deleted_at: null
  };
  const favorite = {
    user_id: USER_A, track_id: trackId, created_at: new Date().toISOString(),
    updated_at: new Date().toISOString(), deleted_at: null
  };
  f.mock.tables.user_library_changes.push(
    { user_id: USER_A, server_revision: 1, entity_type: 'track', entity_id: trackId,
      operation: 'upsert', payload: cloudTrack, created_at: cloudTrack.updated_at },
    { user_id: USER_A, server_revision: 2, entity_type: 'favorite', entity_id: trackId,
      operation: 'upsert', payload: favorite, created_at: favorite.updated_at }
  );

  assert.equal(await f.sync.pullPage(20), 2);
  f.setSyncSaveFailureForAppliedRevision(2);
  await assert.rejects(f.sync.applyInbox(20), /Could not persist the applied cloud change/);

  // The track snapshot was acknowledged first; the favourite's collection write succeeded,
  // but its inbox acknowledgement failed and must remain retryable without a page reload.
  assert.equal(f.sync.getSummary().inbox, 1);
  assert.equal(f.collection.getFavorites().length, 1);
  assert.equal(f.syncData.get(USER_A).inbox.length, 1);

  f.setSyncSaveFailureForAppliedRevision(null);
  assert.equal(await f.sync.applyInbox(20), 1);
  assert.equal(f.sync.getSummary().inbox, 0);
  assert.equal(f.collection.getFavorites().length, 1);
});

test('first account sync bootstraps the existing offline library exactly once', async () => {
  const localFavorite = {
    id: 'itunes:10101', provider: 'itunes', providerTrackId: '10101',
    title: 'Saved before login', artist: 'Local artist', album: 'Album',
    streamUrl: 'https://temporary.example/private?sig=never-upload',
    webpageUrl: 'https://music.example/private-track',
    artworkUrl: 'https://images.example/saved.jpg', durationMs: 180000
  };
  const playlistId = '33333333-3333-4333-8333-333333333333';
  const membershipId = '44444444-4444-4444-8444-444444444444';
  const historyId = '55555555-5555-4555-8555-555555555555';
  const initial = {
    version: 1,
    favorites: [localFavorite],
    legacyFavoriteIds: [],
    playlists: [{
      id: playlistId, name: 'Offline playlist', createdAt: 1000, updatedAt: 2000,
      tracks: [{
        id: 'itunes:20202', provider: 'itunes', providerTrackId: '20202',
        title: 'Playlist track', artist: 'Artist', syncId: membershipId, position: 1024,
        streamUrl: 'https://temporary.example/playlist-stream?sig=private'
      }]
    }],
    history: [{
      id: 'itunes:10101', provider: 'itunes', providerTrackId: '10101',
      title: 'Saved before login', artist: 'Local artist', eventId: historyId, playedAt: 3000,
      streamUrl: 'https://temporary.example/history-stream?sig=private'
    }]
  };
  const f = fixture(initial);
  const first = await f.sync.syncOnce();
  assert.equal(first.pushed, 4);
  assert.equal(f.mock.tables.user_library_tracks.length, 2);
  assert.equal(f.mock.tables.user_library_favorites.length, 1);
  assert.equal(f.mock.tables.user_library_playlists.length, 1);
  assert.equal(f.mock.tables.user_library_playlist_items.length, 1);
  assert.equal(f.mock.tables.user_library_history.length, 1);
  assert.equal(f.collection.getFavorites()[0].streamUrl, localFavorite.streamUrl);

  const firstPostCount = f.mock.posts.length;
  const second = await f.sync.syncOnce();
  assert.equal(second.pushed, 0);
  assert.equal(f.mock.posts.length, firstPostCount);

  const serializedPosts = JSON.stringify(f.mock.posts);
  const serializedSyncState = JSON.stringify(f.syncData.get(USER_A));
  for (const secret of ['temporary.example', 'never-upload', 'sig=private', 'webpageUrl']) {
    assert.equal(serializedPosts.includes(secret), false);
    assert.equal(serializedSyncState.includes(secret), false);
  }
  assert.equal(f.mock.tables.user_library_playlist_items[0].id, membershipId);
  assert.equal(f.mock.tables.user_library_history[0].id, historyId);
  assert.equal(f.collection.getPlaylists()[0].tracks[0].syncId, membershipId);
  assert.equal(f.collection.getHistory()[0].eventId, historyId);
});

test('device-local audio can be favorited and added to playlists without entering cloud sync', async () => {
  const f = fixture();
  const localFileId = 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa';
  const localTrack = {
    id: 'local-file:' + localFileId,
    localFileId,
    title: 'Offline song',
    artist: 'Device artist',
    source: 'Файл на устройстве',
    provider: '',
    providerTrackId: '',
    streamUrl: 'blob:https://vibemusic.test/private-audio'
  };

  assert.equal(f.collection.toggleFavorite(localTrack), true);
  assert.equal(f.sync.getSummary().pending, 0);
  assert.equal(f.collection.getFavorites()[0].localFileId, localFileId);
  assert.equal(f.collection.getFavorites()[0].streamUrl, '');

  const playlist = f.collection.createPlaylist('Local audio');
  assert.ok(playlist && playlist.id);
  const playlistId = playlist.id;
  const pendingAfterPlaylistCreate = f.sync.getSummary().pending;
  assert.equal(pendingAfterPlaylistCreate, 1);
  assert.equal(f.collection.addToPlaylist(playlistId, localTrack), true);
  assert.equal(f.sync.getSummary().pending, pendingAfterPlaylistCreate);
  assert.equal(f.collection.getPlaylists()[0].tracks[0].localFileId, localFileId);

  f.collection.recordPlay(localTrack, Date.now());
  assert.equal(f.sync.getSummary().pending, pendingAfterPlaylistCreate);
  assert.equal(f.collection.getHistory()[0].localFileId, localFileId);

  assert.equal(f.collection.removeLocalTrackReferences(localTrack.id, localFileId), true);
  assert.equal(f.collection.getFavorites().length, 0);
  assert.equal(f.collection.getPlaylists()[0].tracks.length, 0);
  assert.equal(f.collection.getHistory().length, 0);
  assert.equal(f.sync.getSummary().pending, pendingAfterPlaylistCreate);

  await f.sync.syncOnce();
  assert.equal(f.mock.tables.user_library_tracks.length, 0);
  assert.equal(f.mock.tables.user_library_favorites.length, 0);
  assert.equal(f.mock.tables.user_library_playlist_items.length, 0);
  assert.equal(f.mock.tables.user_library_history.length, 0);
  assert.equal(f.mock.tables.user_library_playlists.length, 1);
});
