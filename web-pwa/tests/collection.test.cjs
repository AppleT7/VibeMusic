'use strict';
const test = require('node:test');
const assert = require('node:assert/strict');
const { createCollectionStore, migrateLegacyFavorites } = require('../js/collection.js');

function fixture(legacy = []) {
  let saved = null;
  let nextId = 0;
  const store = createCollectionStore({
    load: () => saved,
    save: (value) => { saved = value; },
    loadLegacyFavorites: () => legacy,
    createId: () => 'playlist-' + (++nextId)
  });
  return { store, readSaved: () => saved };
}

const track = (id, extras = {}) => ({
  id, title: 'Track ' + id, artist: 'Artist', streamUrl: 'https://example.test/' + id + '.mp3',
  artworkUrl: 'https://example.test/' + id + '.jpg', ...extras
});

test('migrates legacy favourite IDs without dropping them', () => {
  const { store } = fixture(['legacy-a', 'legacy-b']);
  assert.equal(store.getLegacyFavoriteCount(), 2);
  assert.equal(store.isFavorite('legacy-a'), true);
  assert.equal(store.toggleFavorite(track('legacy-a')), false);
  assert.equal(store.isFavorite('legacy-a'), false);
  assert.equal(store.getLegacyFavoriteCount(), 1);
});

test('favourites preserve safe track metadata and can be toggled', () => {
  const { store, readSaved } = fixture();
  assert.equal(store.toggleFavorite(track('a', { title: 'A track', artworkUrl: 'javascript:alert(1)' })), true);
  assert.equal(store.getFavorites()[0].title, 'A track');
  assert.equal(store.getFavorites()[0].artworkUrl, '');
  assert.equal(readSaved().version, 1);
  assert.equal(store.toggleFavorite(track('a')), false);
  assert.equal(store.getFavorites().length, 0);
});

test('playlists reject duplicate tracks and support removal', () => {
  const { store } = fixture();
  const playlist = store.createPlaylist('Road trip');
  assert.ok(playlist);
  assert.equal(store.addToPlaylist(playlist.id, track('a')), true);
  assert.equal(store.addToPlaylist(playlist.id, track('a')), false);
  assert.equal(store.removeFromPlaylist(playlist.id, 'a'), true);
  assert.equal(store.removeFromPlaylist(playlist.id, 'a'), false);
  assert.equal(store.deletePlaylist(playlist.id), true);
  assert.equal(store.getPlaylists().length, 0);
});

test('remote membership delete is idempotent after its parent playlist was deleted', () => {
  const { store } = fixture();
  assert.equal(store.applyRemotePlaylistItem(
    '33333333-3333-4333-8333-333333333333',
    { syncId: '44444444-4444-4444-8444-444444444444' },
    true
  ), true);
});

test('history deduplicates quick resume events and can be cleared', () => {
  const { store } = fixture();
  assert.equal(store.recordPlay(track('a'), 100000), true);
  assert.equal(store.recordPlay(track('a'), 120000), false);
  assert.equal(store.recordPlay(track('b'), 130000), true);
  assert.deepEqual(store.getHistory().map((entry) => entry.id), ['b', 'a']);
  assert.equal(store.clearHistory(), true);
  assert.equal(store.getHistory().length, 0);
});

test('legacy favourites are cleared only after migration is saved and stay removed after reload', () => {
  let legacyIds = ['legacy-a'], persisted = null, nextId = 0;
  const makeStore = () => createCollectionStore({
    load: () => persisted, save: (value) => { persisted = value; },
    loadLegacyFavorites: () => legacyIds, createId: () => 'playlist-' + (++nextId)
  });
  const first = makeStore();
  assert.equal(migrateLegacyFavorites(first, data => { persisted = data; return true; }, () => { legacyIds = []; }), true);
  assert.deepEqual(legacyIds, []);
  assert.equal(first.toggleFavorite(track('legacy-a')), false);
  const reloaded = makeStore();
  assert.equal(reloaded.isFavorite('legacy-a'), false);
  assert.equal(reloaded.getLegacyFavoriteCount(), 0);
});

test('legacy favourite migration does not clear the old key when saving fails', () => {
  let legacyIds = ['legacy-a'];
  const store = createCollectionStore({ load: () => null, loadLegacyFavorites: () => legacyIds });
  assert.equal(migrateLegacyFavorites(store, () => false, () => { legacyIds = []; }), false);
  assert.deepEqual(legacyIds, ['legacy-a']);
});

test('preserves explicit provider identity and rejects malformed provider identifiers', () => {
  const { store } = fixture();
  store.toggleFavorite(track('itunes:12345', {
    provider: 'itunes', providerTrackId: '12345'
  }));
  const saved = store.getFavorites()[0];
  assert.equal(saved.provider, 'itunes');
  assert.equal(saved.providerTrackId, '12345');

  const invalid = store.snapshotTrack({
    id: 'local:/music/a.mp3', title: 'Local', artist: 'Artist',
    provider: 'youtube_music', providerTrackId: '/music/a.mp3'
  });
  assert.equal(invalid.provider, '');
  assert.equal(invalid.providerTrackId, '');
});

test('playlists, memberships and history events receive stable UUIDs and emit mutations', () => {
  const { store, readSaved } = fixture();
  const mutations = [];
  store.subscribeMutations(event => mutations.push(event));
  const playlist = store.createPlaylist('UUID test');
  assert.match(playlist.id, /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i);
  assert.equal(store.addToPlaylist(playlist.id, track('itunes:12345', {
    provider: 'itunes', providerTrackId: '12345'
  })), true);
  const savedPlaylist = readSaved().playlists[0];
  assert.match(savedPlaylist.tracks[0].syncId, /^[0-9a-f-]{36}$/i);
  assert.equal(savedPlaylist.tracks[0].position, 0);
  assert.equal(store.recordPlay(track('itunes:12345', {
    provider: 'itunes', providerTrackId: '12345'
  }), 200000), true);
  assert.match(readSaved().history[0].eventId, /^[0-9a-f-]{36}$/i);
  const eventId = readSaved().history[0].eventId;
  assert.deepEqual(mutations.map(x => x.entityType), ['playlist', 'playlist_item', 'history_event']);
  assert.equal(store.clearHistory(), true);
  assert.equal(mutations[3].operation, 'delete');
  assert.equal(mutations[3].event.eventId, eventId);
});

test('legacy non-UUID collection IDs are normalized once and remain stable after reload', () => {
  let persisted = {
    version: 1, favorites: [], legacyFavoriteIds: [],
    playlists: [{ id: 'playlist-old-1', name: 'Old', createdAt: 1, updatedAt: 1, tracks: [track('a')] }],
    history: [Object.assign(track('b'), { playedAt: 5000 })]
  };
  const makeStore = () => createCollectionStore({
    load: () => persisted,
    save: value => { persisted = value; return true; }
  });
  const first = makeStore();
  const playlistId = first.getPlaylists()[0].id;
  const membershipId = first.getPlaylists()[0].tracks[0].syncId;
  const eventId = first.getHistory()[0].eventId;
  assert.match(playlistId, /^[0-9a-f-]{36}$/i);
  assert.match(membershipId, /^[0-9a-f-]{36}$/i);
  assert.match(eventId, /^[0-9a-f-]{36}$/i);
  const reloaded = makeStore();
  assert.equal(reloaded.getPlaylists()[0].id, playlistId);
  assert.equal(reloaded.getPlaylists()[0].tracks[0].syncId, membershipId);
  assert.equal(reloaded.getHistory()[0].eventId, eventId);
});
