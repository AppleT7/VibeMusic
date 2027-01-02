'use strict';
const test = require('node:test');
const assert = require('node:assert/strict');
const {
  buildVibeWrapped,
  createListeningStats,
  createAmbientMixer,
} = require('../js/listening-tools.js');

test('Wrapped calculates actual listened time and ranks artists and tracks from local history', () => {
  let timestamp = 1_800_000_000_000;
  let stored = null;
  const stats = createListeningStats({
    load: () => stored,
    save: (value) => { stored = value; },
    now: () => timestamp,
  });
  const current = { id: 'track-1', title: 'First Song', artist: 'Artist A' };
  stats.recordProgress(current, 0, true);
  timestamp += 2000;
  assert.equal(stats.recordProgress(current, 2, true), 2000);

  const history = [
    { id: 'track-1', title: 'First Song', artist: 'Artist A', playedAt: timestamp, durationMs: 180000 },
    { id: 'track-1', title: 'First Song', artist: 'Artist A', playedAt: timestamp - 1000, durationMs: 180000 },
    { id: 'track-2', title: 'Second Song', artist: 'Artist B', playedAt: timestamp - 2000, durationMs: 200000 },
  ];
  const wrapped = stats.getWrapped(history, 7);
  assert.equal(wrapped.estimated, false);
  assert.ok(Math.abs(wrapped.hours - 2000 / 3600000) < 1e-10);
  assert.equal(wrapped.playCount, 3);
  assert.equal(wrapped.uniqueTracks, 2);
  assert.equal(wrapped.topArtists[0].name, 'Artist A');
  assert.equal(wrapped.topTracks[0].title, 'First Song');
  assert.equal(wrapped.topTracks[0].plays, 2);
});

test('Wrapped supports 7, 30 and 365 day windows and estimates from history when needed', () => {
  const now = 1_800_000_000_000;
  const history = [
    { id: 'recent', title: 'Recent', artist: 'A', playedAt: now - 2 * 86400000, durationMs: 120000 },
    { id: 'month', title: 'Month', artist: 'B', playedAt: now - 20 * 86400000, durationMs: 240000 },
    { id: 'year', title: 'Year', artist: 'C', playedAt: now - 200 * 86400000, durationMs: 360000 },
  ];
  const seven = buildVibeWrapped(history, null, 7, now);
  const thirty = buildVibeWrapped(history, null, 30, now);
  const year = buildVibeWrapped(history, null, 365, now);
  assert.equal(seven.playCount, 1);
  assert.equal(thirty.playCount, 2);
  assert.equal(year.playCount, 3);
  assert.equal(year.estimated, true);
  assert.ok(Math.abs(year.hours - 720000 / 3600000) < 1e-10);
});

test('seeking and paused playback do not inflate listening time', () => {
  let timestamp = 10_000;
  const stats = createListeningStats({ now: () => timestamp });
  const track = { id: 'seek', title: 'Seek', artist: 'Artist' };
  stats.recordProgress(track, 1, true);
  timestamp += 1000;
  assert.equal(stats.recordProgress(track, 2, true), 1000);
  timestamp += 1000;
  assert.equal(stats.recordProgress(track, 20, true), 0);
  timestamp += 1000;
  assert.equal(stats.recordProgress(track, 21, false), 0);
  const total = stats.getData().events.reduce((sum, event) => sum + event.listenedMs, 0);
  assert.equal(total, 1000);
});

test('ambient mixer stores separate sound levels without needing downloaded audio', async () => {
  let stored = null;
  const mixer = createAmbientMixer({
    load: () => stored,
    save: (value) => { stored = value; },
    contextFactory: () => null,
  });
  assert.equal(await mixer.setLevel('rain', 0.35), false);
  mixer.setLevel('vinyl', 0);
  assert.equal(mixer.getState().levels.rain, 0.35);
  assert.equal(mixer.getState().levels.vinyl, 0);
  assert.deepEqual(stored.levels, { rain: 0.35, vinyl: 0, fire: 0, wind: 0 });
  assert.equal(await mixer.start(), false);
});

test('Wrapped splits collaborations so comma-joined artists are never duplicated in topArtists', () => {
  const now = 1_800_000_000_000;
  const history = [
    { id: 't1', title: 'Track 1', artist: '5opka, MellSher', playedAt: now - 1000, durationMs: 180000 },
    { id: 't2', title: 'Track 2', artist: '5opka', playedAt: now - 2000, durationMs: 180000 },
    { id: 't3', title: 'Track 3', artist: 'MellSher & 5opka', playedAt: now - 3000, durationMs: 180000 },
    { id: 't4', title: 'Track 4', artist: 'Кино', playedAt: now - 4000, durationMs: 180000 },
  ];
  const wrapped = buildVibeWrapped(history, null, 30, now);
  assert.deepEqual(wrapped.topArtists, [
    { name: '5opka', plays: 3 },
    { name: 'MellSher', plays: 2 },
    { name: 'Кино', plays: 1 },
  ]);
});

test('Wrapped supports Cyrillic х collaboration separator and piaterka/pyatorka aliases', () => {
  const now = 1_800_000_000_000;
  const history = [
    { id: 'a1', title: 'Song 1', artist: 'Piaterka х MellSher', playedAt: now - 1000, durationMs: 180000 },
    { id: 'a2', title: 'Song 2', artist: 'Pyatorka', playedAt: now - 2000, durationMs: 180000 },
    { id: 'a3', title: 'Song 3', artist: '5opka', playedAt: now - 3000, durationMs: 180000 },
  ];
  const wrapped = buildVibeWrapped(history, null, 30, now);
  assert.equal(wrapped.topArtists.length, 2);
  assert.equal(wrapped.topArtists[0].plays, 3);
  assert.equal(wrapped.topArtists[1].name, 'MellSher');
  assert.equal(wrapped.topArtists[1].plays, 1);
});
