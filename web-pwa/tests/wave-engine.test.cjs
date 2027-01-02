'use strict';
const test = require('node:test');
const assert = require('node:assert/strict');
const {
  MAX_HISTORY_KEYS,
  normalizeCoreTitle,
  canonicalKey,
  buildWaveQueries,
  generateDailyMixes,
  createWaveEngine,
} = require('../js/wave-engine.js');

const track = (id, title, artist, extra = {}) => ({
  id, title, artist, provider: 'youtube', providerTrackId: id, ...extra
});

test('title normalization removes feat clauses and official-video labels', () => {
  assert.equal(
    normalizeCoreTitle('Night Drive (feat. Guest) [Official Video]'),
    'night drive'
  );
  assert.equal(canonicalKey('Artist feat. Guest', 'Night Drive - Official Audio'), 'artist|night drive');
  assert.equal(normalizeCoreTitle('Night Drive Official Video'), 'night drive');
});

test('query builder applies mood, character, language and unlimited seed tracks', () => {
  const library = [
    track('a', 'Song A', 'Artist A', { isFavorite: true }),
    track('b', 'Song B', 'Artist B'),
  ];
  const seeds = [track('a', 'Song A', 'Artist A'), track('b', 'Song B', 'Artist B')];
  const queries = buildWaveQueries({
    library, seeds, mood: 'ENERGETIC', character: 'DISCOVERY',
    language: 'RUSSIAN', random: () => 0,
  });
  assert.ok(queries.length > 0 && queries.length <= 6);
  assert.ok(queries.some((query) => query.includes('русская музыка')));
  assert.ok(queries.some((query) => /Artist A|Artist B/.test(query)));
  assert.equal(MAX_HISTORY_KEYS, 200);
});

test('daily mixes use local history, saved tracks and the current time of day', () => {
  const now = 2_000_000_000_000;
  const old = now - 45 * 24 * 60 * 60 * 1000;
  const library = [
    track('a', 'Bright Morning', 'Artist A', { moodTags: ['energy'] }),
    track('b', 'Quiet River', 'Artist B', { localFileId: 'local-a' }),
  ];
  const history = [
    { ...track('a', 'Bright Morning', 'Artist A'), playedAt: now - 1000 },
    { ...track('old', 'Old Song', 'Artist A'), playedAt: old },
  ];
  const mixes = generateDailyMixes({
    library, history, favorites: [library[0]], downloads: [library[1]],
    now, hour: 8, random: () => 0.3,
  });
  assert.ok(mixes.some((mix) => mix.title === 'Микс дня #1'));
  assert.ok(mixes.some((mix) => mix.title === 'Утренний заряд'));
  assert.ok(mixes.some((mix) => mix.title === 'Забытые жемчужины'));
  assert.ok(mixes.some((mix) => mix.title === 'Золотой запас'));
  assert.ok(mixes.every((mix) => mix.tracks.length <= 25));
});

test('My Wave strictly excludes saved titles even when a candidate adds feat and video labels', async () => {
  const saved = track('saved-id', 'Night Drive', 'Saved Artist');
  const results = [
    track('repeat-id', 'Night Drive (feat. Guest) [Official Video]', 'Different Artist'),
    track('fresh-id', 'Open Sky', 'New Artist'),
    track('fresh-id-2', 'Blue Hour', 'Another Artist'),
  ];
  const player = { queue: [], index: -1, current: null };
  const engine = createWaveEngine({
    load: () => null, save: () => {},
    getLibrary: () => [saved], getHistory: () => [],
    search: async () => ({ results }),
    getPlayer: () => player,
    playQueue: (items, index) => {
      player.queue = items.slice(); player.index = index; player.current = items[index];
    },
    random: () => 0,
  });
  const result = await engine.start();
  assert.equal(result.ok, true);
  assert.ok(player.queue.every((item) => normalizeCoreTitle(item.title) !== 'night drive'));
  assert.ok(player.queue.some((item) => item.id === 'fresh-id'));
});

test('seed selection accepts only library tracks and allows more than five', () => {
  const items = Array.from({ length: 7 }, (_, index) => track('id-' + index, 'Track ' + index, 'Artist'));
  const engine = createWaveEngine({
    load: () => null, save: () => {},
    getLibrary: () => items,
  });
  const selected = engine.setSeedTracks(items.map((item) => item.id).concat(['not-in-library']));
  assert.equal(selected.length, 7);
  assert.ok(selected.every((id) => items.some((item) => item.id === id)));
});

test('recent My Wave history is trimmed to the last 200 entries', () => {
  const recent = Array.from({ length: 230 }, (_, index) => ({ key: 'artist|track-' + index, at: index }));
  const engine = createWaveEngine({
    load: () => ({ recent }), save: () => {},
  });
  const state = engine.getState();
  assert.equal(state.recent.length, 200);
  assert.equal(state.recent[0].key, 'artist|track-30');
  assert.equal(state.recent[199].key, 'artist|track-229');
});

test('queue is refilled after the active wave reaches three remaining tracks', async () => {
  const player = { queue: [], index: -1, current: null };
  let id = 0;
  let queueChanges = 0;
  const engine = createWaveEngine({
    load: () => null, save: () => {},
    getLibrary: () => [],
    getHistory: () => [],
    search: async () => ({
      results: Array.from({ length: 3 }, () => {
        id += 1;
        return track('wave-' + id, 'Wave Song ' + id, 'Wave Artist ' + id);
      }),
    }),
    getPlayer: () => player,
    playQueue: (items, index) => {
      player.queue = items.slice(); player.index = index; player.current = items[index];
    },
    onQueueChange: () => { queueChanges += 1; },
    random: () => 0,
  });
  const result = await engine.start();
  assert.equal(result.ok, true);
  await new Promise((resolve) => setTimeout(resolve, 0));
  assert.ok(player.queue.length > 2);
  assert.ok(queueChanges >= 1);
});

test('replacing the player queue ends the wave refill session', async () => {
  const player = { queue: [], index: -1, current: null };
  let id = 0;
  const engine = createWaveEngine({
    load: () => null, save: () => {},
    getLibrary: () => [], getHistory: () => [],
    search: async () => ({ results: [track('new-' + (++id), 'New ' + id, 'Artist ' + id)] }),
    getPlayer: () => player,
    playQueue: (items, index) => { player.queue = items.slice(); player.index = index; player.current = items[index]; },
    random: () => 0,
  });
  await engine.start();
  player.queue = [track('other', 'Other Queue', 'Other Artist')];
  player.index = 0; player.current = player.queue[0];
  engine.onPlayerChange();
  assert.equal(engine.getState().active, false);
});

test('foreign-language filter and remembered dislikes exclude matching results', async () => {
  const player = { queue: [], index: -1, current: null };
  let saved = null;
  let variant = false;
  const makeEngine = () => createWaveEngine({
    load: () => saved, save: (value) => { saved = value; },
    getLibrary: () => [], getHistory: () => [],
    search: async () => ({
      results: [
        track(variant ? 'fresh-new-id' : 'fresh-old-id',
          variant ? 'Fresh Song (feat. Guest) [Official Video]' : 'Fresh Song', variant ? 'Different Artist' : 'Fresh Artist'),
        track('russian-id', 'Русская песня', 'Исполнитель'),
        track('other-id', 'Clear Morning', 'Other Artist'),
      ],
    }),
    getPlayer: () => player,
    playQueue: (items, index) => {
      player.queue = items.slice(); player.index = index; player.current = items[index];
    },
    random: () => 0,
  });
  const first = makeEngine();
  first.setFilters({ language: 'FOREIGN' });
  await first.start();
  assert.ok(player.queue.every((item) => !/[а-яё]/i.test(item.title + item.artist)));
  assert.equal(player.current.title, 'Fresh Song');
  assert.equal(first.dislikeCurrent(), true);
  assert.equal(saved.disliked.length, 1);
  first.stop();

  // The rolling repeat list is separate from the dislike list.
  saved.recent = [];
  variant = true;
  const second = makeEngine();
  await second.start();
  assert.ok(player.queue.every((item) => canonicalKey(item.artist, item.title) !== canonicalKey('Fresh Artist', 'Fresh Song')));
});


test('disliking the current wave track removes it from the active queue', async () => {
  const player = { queue: [], index: -1, current: null };
  let id = 0;
  let nextCalls = 0;
  const engine = createWaveEngine({
    load: () => null, save: () => {},
    getLibrary: () => [], getHistory: () => [],
    search: async () => ({
      results: Array.from({ length: 3 }, () => {
        id += 1;
        return track('dislike-' + id, 'Song ' + id, 'Artist ' + id);
      }),
    }),
    getPlayer: () => player,
    playQueue: (items, index) => {
      player.queue = items.slice(); player.index = index; player.current = items[index];
    },
    next: () => {
      nextCalls += 1;
      if (player.queue.length) {
        player.index = (player.index + 1) % player.queue.length;
        player.current = player.queue[player.index];
      }
    },
    random: () => 0,
  });
  await engine.start();
  const disliked = player.current;
  const originalCount = player.queue.length;
  assert.equal(engine.dislikeCurrent(), true);
  assert.equal(nextCalls, 1);
  assert.equal(player.queue.length, originalCount - 1);
  assert.notEqual(player.current && player.current.id, disliked.id);
});

test('generateDailyMixes splits collaborations and avoids substring artist false positives', () => {
  const { generateDailyMixes } = require('../js/wave-engine.js');
  const now = 1_800_000_000_000;
  const mixes = generateDailyMixes({
    library: [
      track('k1', 'Группа крови', 'Кино'),
      track('k2', 'Чужая песня', 'Кинокартина'),
      track('p1', 'Алмазы', 'Пятёрка х MellSher'),
      track('p2', 'Соло', '5opka'),
    ],
    history: [
      { id: 'k1', title: 'Группа крови', artist: 'Кино', playedAt: now - 1000 },
      { id: 'k1', title: 'Группа крови', artist: 'Кино', playedAt: now - 2000 },
      { id: 'k1', title: 'Группа крови', artist: 'Кино', playedAt: now - 3000 },
      { id: 'p1', title: 'Алмазы', artist: 'Пятёрка feat. MellSher', playedAt: now - 4000 },
    ],
    now,
    hour: 14,
    random: () => 0.1,
  });
  const artistMix = mixes.find((m) => m.id === 'mix_artist');
  assert.ok(artistMix, 'expected mix_artist');
  const ids = artistMix.tracks.map((t) => t.id);
  assert.ok(ids.includes('k1'), 'Кино must be included');
  assert.ok(!ids.includes('k2'), 'Кинокартина must NOT match Кино via substring');
  assert.ok(ids.includes('p1') && ids.includes('p2'), 'Пятёрка and 5opka aliases must match together');
});
