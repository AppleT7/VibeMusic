const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const pwaRoot = path.resolve(__dirname, '..');
const music = fs.readFileSync(path.join(pwaRoot, 'js', 'music.js'), 'utf8');
const views = fs.readFileSync(path.join(pwaRoot, 'js', 'views.js'), 'utf8');
const app = fs.readFileSync(path.join(pwaRoot, 'js', 'app.js'), 'utf8');

function jsonResponse(data, ok = true, status = 200) {
  return {
    ok,
    status,
    json: async () => data,
    text: async () => JSON.stringify(data),
  };
}

function textResponse(text, ok = true, status = 200) {
  return {
    ok,
    status,
    json: async () => JSON.parse(text),
    text: async () => text,
  };
}

function loadMusicModule(fetchImpl = async (url) => {
  throw new Error('unexpected fetch: ' + url);
}) {
  const requests = [];
  const context = {
    console,
    AbortController,
    setTimeout,
    clearTimeout,
    fetch: async (url, options) => {
      requests.push(String(url));
      return fetchImpl(String(url), options, requests);
    },
    window: {
      VM: {
        clamp: (value, min, max) => Math.min(Math.max(value, min), max),
        isConfigured: () => true,
        api: async () => ({}),
      },
    },
  };
  vm.runInNewContext(music, context, { filename: 'music.js' });
  return { VM: context.window.VM, requests };
}

test('PWA lyrics are loaded from LRCLIB for the selected track', () => {
  assert.match(music, /VM\.toggleLyrics = async/);
  assert.match(music, /https:\/\/lrclib\.net\/api\/search\?q=/);
  assert.match(music, /track\.artist.*track\.title/);
  assert.match(music, /result\.syncedLyrics \|\| result\.plainLyrics/);
});

test('PWA lyrics loading is tied to the selected track and reports missing/error states', () => {
  assert.match(music, /player\.lyricsLoading = true/);
  assert.match(music, /player\.lyricsError = ''/);
  assert.match(music, /player\.current !== track/);
  assert.match(music, /Текст песни не найден/);
  assert.match(music, /Не удалось загрузить текст/);
});

test('PWA standard and custom player layouts both expose the lyrics viewer', () => {
  assert.match(views, /data-action="player-lyrics"/);
  assert.match(views, /class="lyrics-panel"/);
  assert.match(views, /class="lyrics-text"/);
  assert.match(views, /class="lyrics-panel lyrics-hud"/);
  assert.match(app, /case 'player-lyrics': await VM\.toggleLyrics\(\)/);
});

test('PWA lyrics normalization strips noise tags and trailing markers', () => {
  const { VM } = loadMusicModule();
  const expectedTitles = [
    ['Song (Official Video)', 'Song'],
    ['Song [Lyrics]', 'Song'],
    ['Song (Visualizer)', 'Song'],
    ['Song (Audio)', 'Song'],
    ['Song (Remastered 2024)', 'Song'],
    ['Song (Live)', 'Song'],
    ['Song (Explicit)', 'Song'],
    ['Song (Slowed + Reverb)', 'Song'],
    ['Song feat. Guest Artist', 'Song'],
    ['Song ft. Guest Artist', 'Song'],
    ['Song prod. Some Producer', 'Song'],
    ['Song - Topic', 'Song'],
    ['Song  -  Official Audio', 'Song'],
  ];
  for (const [input, expected] of expectedTitles) {
    assert.equal(VM.normalizeLyricsTitle(input), expected, input);
  }

  assert.equal(VM.normalizeLyricsArtist('Artist - Topic'), 'Artist');
  assert.equal(VM.normalizeLyricsArtist('ArtistVEVO'), 'Artist');
  assert.equal(VM.normalizeLyricsArtist('Artist feat. Guest'), 'Artist');
  assert.equal(VM.normalizeLyricsArtist('Artist (Official Video)'), 'Artist');
});

test('PWA lyrics helpers extract primary artist and split missing/generic artist titles', () => {
  const { VM } = loadMusicModule();
  assert.equal(VM.primaryLyricsArtist('Drake feat. Rihanna'), 'Drake');
  assert.equal(VM.primaryLyricsArtist('Drake, Rihanna & Future'), 'Drake');
  assert.equal(VM.primaryLyricsArtist('Drake x Rihanna'), 'Drake');
  assert.equal(VM.primaryLyricsArtist('Artist & Band'), 'Artist');

  for (const generic of ['', '   ', 'Неизвестный исполнитель', 'Unknown Artist', 'Various Artists']) {
    assert.equal(VM.isGenericLyricsArtist(generic), true, generic);
  }
  assert.equal(VM.isGenericLyricsArtist('Kino'), false);

  const blankArtist = VM.resolveLyricsTrack('Kino - Группа крови', '');
  assert.equal(blankArtist.title, 'Группа крови');
  assert.equal(blankArtist.artist, 'Kino');
  assert.equal(blankArtist.primaryArtist, 'Kino');

  const genericArtist = VM.resolveLyricsTrack('Miyagi — Captain', 'Unknown Artist');
  assert.equal(genericArtist.title, 'Captain');
  assert.equal(genericArtist.artist, 'Miyagi');

  const dashArtist = VM.resolveLyricsTrack('Zemfira – Хочешь?', 'Неизвестный исполнитель');
  assert.equal(dashArtist.title, 'Хочешь?');
  assert.equal(dashArtist.artist, 'Zemfira');

  const noDash = VM.resolveLyricsTrack('Song (Official Video)', 'Various Artists');
  assert.equal(noDash.title, 'Song');
  assert.equal(noDash.artist, '');
  assert.equal(noDash.primaryArtist, '');

  const existingArtist = VM.resolveLyricsTrack('Kino - Группа крови', 'Kino');
  assert.equal(existingArtist.title, 'Kino - Группа крови');
  assert.equal(existingArtist.artist, 'Kino');
});

test('PWA lyrics helpers transliterate Cyrillic and build multi-query searches', () => {
  const { VM } = loadMusicModule();
  assert.equal(VM.transliterateCyrillic('Группа крови'), 'Gruppa krovi');
  assert.equal(VM.transliterateCyrillic('Земфира'), 'Zemfira');
  assert.equal(VM.transliterateCyrillic('Хочешь?'), 'Khochesh?');
  assert.equal(VM.transliterateCyrillic('Ё'), 'Yo');
  assert.equal(VM.containsCyrillic('Привет'), true);
  assert.equal(VM.containsCyrillic('Hello'), false);

  const track = VM.resolveLyricsTrack('Земфира - Хочешь?', 'Неизвестный исполнитель');
  assert.equal(track.artistTransliterated, 'Zemfira');
  assert.equal(track.titleTransliterated, 'Khochesh?');
  const queries = Array.from(VM.buildLyricsSearchQueries(track));
  for (const expected of ['Земфира Хочешь?', 'Zemfira Khochesh?', 'Хочешь?']) {
    assert.ok(queries.includes(expected), `missing query: ${expected}`);
  }
});

test('PWA lyrics candidate scoring prefers synced lyrics and matching metadata/duration', () => {
  const { VM } = loadMusicModule();
  const target = VM.resolveLyricsTrack('Song (Official Video)', 'Artist feat. Other');
  const synced = {
    trackName: 'Song', artistName: 'Artist', durationSeconds: 123,
    syncedLyrics: '[00:01.00] Line', plainLyrics: 'Line',
  };
  const plainOnly = {
    trackName: 'Song', artistName: 'Artist', durationSeconds: 123,
    plainLyrics: 'Line',
  };
  const wrongTitle = {
    trackName: 'Different Song', artistName: 'Artist', durationSeconds: 123,
    syncedLyrics: '[00:01.00] Line',
  };
  const wrongArtist = {
    trackName: 'Song', artistName: 'Someone Else', durationSeconds: 123,
    syncedLyrics: '[00:01.00] Line',
  };
  const nearDuration = {
    trackName: 'Song', artistName: 'Artist', durationSeconds: 124,
    syncedLyrics: '[00:01.00] Line',
  };
  const farDuration = {
    trackName: 'Song', artistName: 'Artist', durationSeconds: 240,
    syncedLyrics: '[00:01.00] Line',
  };

  const syncedScore = VM.scoreLyricsCandidate(synced, target, 123000);
  assert.ok(syncedScore > VM.scoreLyricsCandidate(plainOnly, target, 123000));
  assert.ok(syncedScore > VM.scoreLyricsCandidate(wrongTitle, target, 123000));
  assert.ok(syncedScore > VM.scoreLyricsCandidate(wrongArtist, target, 123000));
  assert.ok(
    VM.scoreLyricsCandidate(nearDuration, target, 123000) >
      VM.scoreLyricsCandidate(farDuration, target, 123000)
  );
  const best = VM.chooseBestLyricsCandidate([plainOnly, wrongTitle, synced], target, 123000);
  assert.equal(best, synced);

  const transliteratedTarget = VM.resolveLyricsTrack('Группа крови', 'Кино');
  const transliteratedCandidate = {
    trackName: 'Gruppa Krovi', artistName: 'Kino',
    syncedLyrics: '[00:01.00] Line',
  };
  assert.ok(VM.scoreLyricsCandidate(transliteratedCandidate, transliteratedTarget) > 100);
});

test('PWA lyrics search uses LRCLIB scoring and prefers synced candidate', async () => {
  const { VM, requests } = loadMusicModule(async (url) => {
    if (url.startsWith('https://lrclib.net/api/get?')) return jsonResponse({}, false, 404);
    if (url.startsWith('https://lrclib.net/api/search?q=')) {
      return jsonResponse([
        {
          trackName: 'Song', artistName: 'Artist', duration: 123,
          plainLyrics: 'Plain line',
        },
        {
          trackName: 'Song', artistName: 'Artist', duration: 123,
          syncedLyrics: '[00:01.00] Synced line', plainLyrics: 'Plain line',
        },
        {
          trackName: 'Other', artistName: 'Artist', duration: 123,
          syncedLyrics: '[00:01.00] Wrong line',
        },
      ]);
    }
    return jsonResponse({}, false, 404);
  });

  const raw = await VM.fetchLyrics('Song (Official Video)', 'Artist feat. Other', 123000);
  assert.equal(raw, '[00:01.00] Synced line');
  assert.ok(requests.some((url) => url.includes('https://lrclib.net/api/get?artist_name=Artist&track_name=Song&duration=123')));
  assert.ok(requests.some((url) => url.startsWith('https://lrclib.net/api/search?q=')));
});

test('PWA lyrics fall back to lyrics.ovh when LRCLIB returns no lyrics', async () => {
  const { VM, requests } = loadMusicModule(async (url) => {
    if (url.startsWith('https://lrclib.net/api/get?')) return jsonResponse({}, false, 404);
    if (url.startsWith('https://lrclib.net/api/search?q=')) return jsonResponse([]);
    if (url.startsWith('https://api.lyrics.ovh/v1/')) {
      return textResponse('{"lyrics":"Line one\\nLine two \\"quoted\\"\\u041f"}');
    }
    return jsonResponse({}, false, 404);
  });

  const raw = await VM.fetchLyrics('Song', 'Artist');
  assert.equal(raw, 'Line one\nLine two "quoted"П');
  assert.ok(requests.includes('https://api.lyrics.ovh/v1/Artist/Song'));
  assert.equal(VM.parseLyricsOvhResponse('{"error":"No lyrics found"}'), null);
  assert.equal(VM.parseLyricsOvhResponse('{"lyrics":"   "}'), null);
  assert.equal(VM.parseLyricsOvhResponse(''), null);
});

test('PWA lyrics fallback retries lyrics.ovh with transliterated Cyrillic names', async () => {
  const { VM, requests } = loadMusicModule(async (url) => {
    if (url.startsWith('https://lrclib.net/')) return jsonResponse([], true);
    if (url.includes(encodeURIComponent('Земфира'))) return jsonResponse({}, false, 404);
    if (url.startsWith('https://api.lyrics.ovh/v1/')) {
      return textResponse('{"lyrics":"Transliterated fallback"}');
    }
    return jsonResponse({}, false, 404);
  });

  const raw = await VM.fetchLyrics('Земфира - Хочешь?', 'Неизвестный исполнитель');
  assert.equal(raw, 'Transliterated fallback');
  assert.ok(requests.some((url) => url === 'https://api.lyrics.ovh/v1/' +
    encodeURIComponent('Zemfira') + '/' + encodeURIComponent('Khochesh?')));
});

test('PWA lyrics cache returns repeated normalized lookups instantly', async () => {
  const { VM, requests } = loadMusicModule(async (url) => {
    if (url.startsWith('https://lrclib.net/api/get?')) {
      return jsonResponse({ syncedLyrics: '[00:01.00] Cached line' });
    }
    return jsonResponse([], true);
  });

  const first = await VM.fetchLyrics('Song (Official Video)', 'Artist - Topic', 60000);
  const requestCount = requests.length;
  assert.equal(first, '[00:01.00] Cached line');

  const second = await VM.fetchLyrics('Song', 'Artist', 61000);
  assert.equal(second, first);
  assert.equal(requests.length, requestCount);
  assert.equal(requestCount, 1);
});

test('PWA lyrics cache stays bounded and evicts old entries', async () => {
  const { VM, requests } = loadMusicModule(async (url) => {
    if (url.startsWith('https://lrclib.net/api/get?')) {
      return jsonResponse({ plainLyrics: 'Lyrics for ' + url });
    }
    return jsonResponse([], true);
  });

  for (let i = 0; i < 130; i++) {
    await VM.fetchLyrics('Song ' + i, 'Artist ' + i);
  }
  const beforeRepeat = requests.length;
  await VM.fetchLyrics('Song 0', 'Artist 0');
  assert.equal(requests.length, beforeRepeat + 1);
});

test('PWA lyrics translation batches lines, preserves line count, caches results, and handles errors in Russian', async () => {
  const { VM, requests } = loadMusicModule(async (url) => {
    if (url.startsWith('https://translate.googleapis.com/translate_a/single')) {
      const q = new URL(url).searchParams.get('q') || '';
      const lines = q.split('\n').map((l) => 'РУ:' + l);
      return jsonResponse([lines.map((l, i) => [l + (i < lines.length - 1 ? '\n' : ''), ''])]);
    }
    return jsonResponse({}, false, 404);
  });

  const input = Array.from({ length: 22 }, (_, i) => (i === 5 ? '' : `Line ${i + 1}`));
  const first = await VM.translateLinesToRussian(input);
  assert.equal(first.length, 22, 'must preserve exact line count across chunks');
  assert.equal(first[0], 'РУ:Line 1');
  assert.equal(first[5], '', 'blank lines stay blank');
  assert.equal(first[21], 'РУ:Line 22');
  assert.equal(requests.length, 2, '22 lines should split into 2 chunks of <=18');

  // Cached repeat should make 0 new network calls
  const second = await VM.translateLinesToRussian(input);
  assert.deepEqual(second, first);
  assert.equal(requests.length, 2);

  // Graceful Russian error on network failure
  const failing = loadMusicModule(async () => { throw new Error('network down'); });
  await assert.rejects(
    () => failing.VM.translateLinesToRussian(['Hello world']),
    /Не удалось перевести текст/
  );
});
