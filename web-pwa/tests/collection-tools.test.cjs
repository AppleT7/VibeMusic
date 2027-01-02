'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const {
  createCollectionStore,
  parseM3u8Playlist,
  exportM3u8Playlist,
  parseTextOrCsvPlaylist,
  exportLibraryBackup,
  parseAndValidateBackup,
  findDuplicateGroups,
} = require('../js/collection.js');

test('M3U8 import/export handles BOM, CRLF, -1 duration, and skips blob/local entries on export', () => {
  const m3u = '\uFEFF#EXTM3U\r\n' +
    '#PLAYLIST:Ночной драйв\r\n' +
    '#EXTINF:185,5opka - Алмазы\r\n' +
    'https://cdn.example.com/almaz.mp3\r\n' +
    '#EXTINF:-1,Solo Track\r\n' +
    'https://cdn.example.com/solo.m4a\r\n';
  const imported = parseM3u8Playlist(m3u, 'Fallback');
  assert.equal(imported.name, 'Ночной драйв');
  assert.equal(imported.tracks.length, 2);
  assert.equal(imported.tracks[0].artist, '5opka');
  assert.equal(imported.tracks[0].title, 'Алмазы');
  assert.equal(imported.tracks[0].durationMs, 185000);
  assert.equal(imported.tracks[1].durationMs, 0);

  const exported = exportM3u8Playlist({
    name: 'Ночной драйв',
    tracks: [
      imported.tracks[0],
      { id: 'local-file:abc', localFileId: 'abc', title: 'Local Blob', artist: 'Me', streamUrl: 'blob:http://localhost/x' },
      imported.tracks[1],
    ],
  });
  assert.match(exported, /^#EXTM3U\n#PLAYLIST:Ночной драйв\n/);
  assert.ok(exported.includes('https://cdn.example.com/almaz.mp3'));
  assert.ok(exported.includes('https://cdn.example.com/solo.m4a'));
  assert.ok(!exported.includes('blob:'), 'export must exclude local blob entries');
});

test('Exportify BOM CSV and numbered plain-text playlist import with case-insensitive dedupe', () => {
  const csv = '\uFEFFTrack Name,Artist Name(s),Album Name,Duration (ms)\r\n' +
    '"Blinding Lights","The Weeknd","After Hours",200040\r\n' +
    '"Hello, World","Artist A;Artist B","Best ""Album""",180000\r\n' +
    '"blinding lights","the weeknd","Dup",200040\r\n';
  const parsedCsv = parseTextOrCsvPlaylist(csv, 'Spotify Mix');
  assert.equal(parsedCsv.name, 'Spotify Mix');
  assert.equal(parsedCsv.tracks.length, 2);
  assert.equal(parsedCsv.tracks[0].durationMs, 200040);
  assert.equal(parsedCsv.tracks[1].title, 'Hello, World');
  assert.equal(parsedCsv.tracks[1].artist, 'Artist A, Artist B');
  assert.equal(parsedCsv.tracks[1].album, 'Best "Album"');

  const txt = '1. Кино — Группа крови\n2) 5opka - Алмазы\n3. кино - группа крови\n';
  const parsedTxt = parseTextOrCsvPlaylist(txt, 'Мой список');
  assert.equal(parsedTxt.tracks.length, 2);
  assert.equal(parsedTxt.tracks[0].artist, 'Кино');
  assert.equal(parsedTxt.tracks[0].title, 'Группа крови');
});

test('Library JSON backup round-trips favorites/playlists/history and strips local/blob tracks', () => {
  let saved = null;
  const storeA = createCollectionStore({ load: () => saved, save: (v) => { saved = v; return true; } });
  storeA.toggleFavorite({
    id: 'yt:dQw4w9WgXcQ', title: 'Never Gonna Give You Up', artist: 'Rick Astley',
    provider: 'youtube', providerTrackId: 'dQw4w9WgXcQ', durationMs: 213000,
  });
  storeA.toggleFavorite({
    id: 'local-file:0123456789abcdef0123456789abcdef', localFileId: '0123456789abcdef0123456789abcdef',
    title: 'Local Audio', artist: 'Device', streamUrl: 'blob:http://localhost/local',
  });
  const pl = storeA.createPlaylist('Roadtrip');
  storeA.addToPlaylist(pl.id, {
    id: 'itunes:123456', title: 'Track One', artist: 'Singer', provider: 'itunes', providerTrackId: '123456',
  });
  storeA.recordPlay({ id: 'itunes:123456', title: 'Track One', artist: 'Singer', provider: 'itunes', providerTrackId: '123456' }, 1700000000000);

  const jsonStr = exportLibraryBackup(storeA.getData());
  assert.ok(!jsonStr.includes('local-file:'), 'backup must never leak local-file tracks');
  assert.ok(!jsonStr.includes('blob:'), 'backup must never leak blob URLs');

  let savedB = null;
  const storeB = createCollectionStore({ load: () => savedB, save: (v) => { savedB = v; return true; } });
  const res = storeB.importBackup(jsonStr);
  assert.equal(res.ok, true);
  assert.equal(res.addedFavorites, 1);
  assert.equal(res.addedPlaylists, 1);
  assert.equal(res.addedHistory, 1);
  assert.equal(storeB.getFavorites()[0].providerTrackId, 'dQw4w9WgXcQ');
  assert.equal(storeB.getPlaylists()[0].name, 'Roadtrip');

  // Corrupt and oversized payloads are rejected cleanly
  assert.equal(parseAndValidateBackup('{not json').ok, false);
  assert.equal(parseAndValidateBackup(JSON.stringify({ schema: 'other', version: 1 })).ok, false);
  assert.equal(parseAndValidateBackup('x'.repeat(2 * 1024 * 1024 + 10)).ok, false);
});

test('Safe duplicate finder groups aliases/official suffixes and deduplicateFavorites keeps richest track', () => {
  const groups = findDuplicateGroups([
    { id: '1', title: 'Алмазы (Official Audio)', artist: 'Пятёрка', durationMs: 150000 },
    { id: '2', title: 'Алмазы', artist: '5opka', durationMs: 153000, provider: 'youtube', providerTrackId: 'abcdefghijk', artworkUrl: 'https://img.example/1.jpg' },
    { id: '3', title: 'Другая песня', artist: 'Кино', durationMs: 200000 },
  ]);
  assert.equal(groups.length, 1);
  assert.equal(groups[0].length, 2);

  let saved = null;
  const store = createCollectionStore({ load: () => saved, save: (v) => { saved = v; return true; } });
  store.toggleFavorite({ id: '1', title: 'Алмазы (Official Audio)', artist: 'Пятёрка', durationMs: 150000 });
  store.toggleFavorite({
    id: '2', title: 'Алмазы', artist: '5opka', durationMs: 153000,
    provider: 'youtube', providerTrackId: 'abcdefghijk', artworkUrl: 'https://img.example/1.jpg',
  });
  const res = store.deduplicateFavorites();
  assert.equal(res.removedCount, 1);
  assert.equal(store.getFavorites().length, 1);
  assert.equal(store.getFavorites()[0].id, '2', 'must keep the richer provider-backed track');
});
