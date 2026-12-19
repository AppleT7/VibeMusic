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
