'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const root = path.resolve(__dirname, '..', '..');
const music = fs.readFileSync(path.join(root, 'web-pwa/js/music.js'), 'utf8');
const app = fs.readFileSync(path.join(root, 'web-pwa/js/app.js'), 'utf8');
const views = fs.readFileSync(path.join(root, 'web-pwa/js/views.js'), 'utf8');
const edge = fs.readFileSync(path.join(root, 'supabase/functions/music-discovery/index.ts'), 'utf8');
const serviceWorker = fs.readFileSync(path.join(root, 'web-pwa/sw.js'), 'utf8');

test('PWA search uses the shared multi-source discovery endpoint', () => {
  assert.match(music, /\/functions\/v1\/music-discovery/);
  assert.match(music, /action: 'search'/);
  for (const provider of ['youtube_music', 'youtube', 'soundcloud', 'itunes']) {
    assert.ok(edge.includes(provider), 'missing discovery provider: ' + provider);
  }
  assert.match(app, /VM\.searchOnline\(q, state\.search\.provider/);
  assert.match(views, /data-action="search-provider"/);
});

test('PWA charts expose source and region selection and use the shared endpoint', () => {
  assert.match(music, /action: 'charts'/);
  for (const provider of ['yandex', 'apple', 'spotify', 'deezer']) {
    assert.ok(edge.includes(provider), 'missing chart provider: ' + provider);
  }
  assert.match(app, /case 'chart-platform'/);
  assert.match(views, /data-action="chart-platform"/);
  assert.match(views, /data-action="chart-region"/);
});

test('PWA exposes external source links and only displays permitted download actions', () => {
  assert.match(views, /t\.canDownload === true && t\.downloadUrl/);
  assert.match(app, /item\.canDownload !== true/);
  assert.match(edge, /item\?\.downloadable === true/);
  assert.match(edge, /canDownload: downloadable/);
  assert.match(edge, /cf-connecting-ip/);
  assert.match(edge, /recent\.length >= 60/);
  assert.match(app, /open-search-source/);
});

test('PWA shell cache changes when discovery client code changes', () => {
  const match = serviceWorker.match(/const VERSION = '([^']+)'/);
  assert.ok(match);
  const { readSwVersion } = require('./helpers/sw-version.cjs');
  assert.equal(match[1], readSwVersion());
});

function loadMusicModule(api) {
  const context = {
    URL,
    window: {
      VM: {
        clamp: (value, min, max) => Math.min(Math.max(value, min), max),
        isConfigured: () => true,
        api,
      },
    },
  };
  vm.runInNewContext(music, context, { filename: 'music.js' });
  return context.window.VM;
}

test('PWA search providers expose one unified YouTube entry', () => {
  const VM = loadMusicModule(async () => ({}));
  const ids = VM.SEARCH_PROVIDERS.map((provider) => provider.id);
  const youtubeEntries = VM.SEARCH_PROVIDERS.filter((provider) => provider.id === 'youtube');
  assert.equal(youtubeEntries.length, 1);
  assert.equal(youtubeEntries[0].label, 'YouTube');
  assert.equal(ids.includes('youtube_music'), false);
  assert.equal(VM.SEARCH_PROVIDERS.some((provider) => provider.label === 'YouTube Music'), false);
  assert.equal(VM.normalizeSearchProvider('youtube_music'), 'youtube');
});

test('unified YouTube filter matches both youtube and youtube_music results', async () => {
  let requestBody = null;
  const VM = loadMusicModule(async (path, options) => {
    requestBody = options.body;
    return {
      results: [
        { id: 'ytm:1', title: 'Music result', artist: 'Artist A', provider: 'youtube_music', providerTrackId: 'aaaaaaaaaaa', source: 'YouTube Music' },
        { id: 'youtube:2', title: 'Video result', artist: 'Artist B', provider: 'youtube', providerTrackId: 'bbbbbbbbbbb', source: 'YouTube · открыть видео' },
        { id: 'sc:3', title: 'SoundCloud result', artist: 'Artist C', provider: 'soundcloud', providerTrackId: '3' },
        { id: 'itunes:4', title: 'iTunes result', artist: 'Artist D', provider: 'itunes', providerTrackId: '4' },
      ],
      providers: [
        { id: 'youtube_music', count: 1, error: '' },
        { id: 'youtube', count: 1, error: '' },
        { id: 'soundcloud', count: 1, error: '' },
        { id: 'itunes', count: 1, error: '' },
      ],
    };
  });

  const response = await VM.searchOnline('track', 'youtube');
  assert.equal(requestBody.provider, 'all');
  assert.deepEqual(response.results.map((item) => item.provider), ['youtube_music', 'youtube']);
  assert.deepEqual(response.results.map((item) => item.source), ['YouTube', 'YouTube']);
  assert.equal(JSON.stringify(response.providers), JSON.stringify([{ id: 'youtube', count: 2, error: '' }]));
});

test('legacy youtube_music filter value normalizes to the unified YouTube source', async () => {
  let requestBody = null;
  const VM = loadMusicModule(async (path, options) => {
    requestBody = options.body;
    return {
      results: [
        { id: 'ytm:1', title: 'Music result', artist: 'Artist A', provider: 'youtube_music', providerTrackId: 'aaaaaaaaaaa' },
        { id: 'youtube:2', title: 'Video result', artist: 'Artist B', provider: 'youtube', providerTrackId: 'bbbbbbbbbbb' },
      ],
      providers: [],
    };
  });

  const response = await VM.searchOnline('track', 'youtube_music');
  assert.equal(requestBody.provider, 'all');
  assert.deepEqual(response.results.map((item) => item.provider), ['youtube_music', 'youtube']);
});

test('PWA resolves SoundCloud tracks on demand and never substitutes unrelated iTunes previews', () => {
  assert.match(music, /action: 'resolve', provider: 'soundcloud'/);
  assert.equal(music.includes('searchItunes(track.title'), false);
  assert.doesNotMatch(app, /Мульти-поиск временно недоступен; показан резервный каталог iTunes/);
  assert.match(edge, /resolveSoundCloudTrack/);
  assert.match(edge, /displayTitle/);
});

test('PWA bulk playback includes unresolved SoundCloud results for lazy resolution', () => {
  assert.match(app, /state\.search\.items\.filter\(\(item\) => item\.streamUrl \|\| item\.provider === 'soundcloud'\)/);
});

test('SoundCloud resolver exposes only progressive streams to the HTML audio player', () => {
  const resolver = edge.match(/async function resolveSoundCloudTrack[\s\S]*?\n}\n/);
  assert.ok(resolver, 'SoundCloud resolver function should exist');
  assert.match(resolver[0], /t\?\.format\?\.protocol === "progressive"/);
  assert.doesNotMatch(resolver[0], /candidates = transcodings\.filter\([\s\S]{0,180}\.sort\(/);
});

test('PWA play actions stay inside the built-in player instead of redirecting to external sites', () => {
  const playSearchBlock = app.match(/case 'play-search':[\s\S]*?break;/);
  assert.ok(playSearchBlock, 'play-search handler should exist');
  assert.doesNotMatch(playSearchBlock[0], /VM\.openLink/);
  assert.match(music, /findMatchingSoundCloudStream/);
});

test('PWA detects encrypted /cbcs/ HLS streams and parses fMP4 playlists', () => {
  const VM = loadMusicModule(async () => ({}));
  assert.equal(VM.isEncryptedHlsUrl('https://playback.media-streaming.soundcloud.cloud/cbcs/abc/playlist.m3u8'), true);
  assert.equal(VM.isEncryptedHlsUrl('https://playback.media-streaming.soundcloud.cloud/abc/playlist.m3u8'), false);
  assert.equal(VM.isHlsUrl('https://playback.media-streaming.soundcloud.cloud/abc/playlist.m3u8?expires=1'), true);
  assert.equal(VM.isHlsUrl('https://example.com/song.mp3'), false);

  const parsed = VM.parseHlsPlaylist([
    '#EXTM3U',
    '#EXT-X-VERSION:7',
    '#EXT-X-MAP:URI="init.mp4?tok=1"',
    '#EXTINF:10.0,',
    'data000.m4s?tok=1',
    '#EXTINF:10.0,',
    'https://cdn.example.com/data001.m4s?tok=2',
  ].join('\n'), 'https://cdn.example.com/track/playlist.m3u8');
  assert.equal(parsed.encrypted, false);
  assert.equal(parsed.initUrl, 'https://cdn.example.com/track/init.mp4?tok=1');
  assert.deepEqual(Array.from(parsed.segments), [
    'https://cdn.example.com/track/data000.m4s?tok=1',
    'https://cdn.example.com/data001.m4s?tok=2',
  ]);

  const encrypted = VM.parseHlsPlaylist('#EXTM3U\n#EXT-X-KEY:METHOD=SAMPLE-AES,URI="key"\nseg.m4s', 'https://cdn.example.com/a.m3u8');
  assert.equal(encrypted.encrypted, true);
});

test('resolveStream skips DRM /cbcs/ SoundCloud stream and picks unencrypted match', async () => {
  const VM = loadMusicModule(async (_path, options) => {
    if (options.body.action === 'resolve') throw new Error('Неизвестное действие');
    return {
      results: [
        {
          provider: 'soundcloud',
          providerTrackId: '1',
          title: 'Алмазы',
          artist: '5opka',
          streamUrl: 'https://playback.media-streaming.soundcloud.cloud/cbcs/drm/playlist.m3u8',
        },
        {
          provider: 'soundcloud',
          providerTrackId: '2',
          title: 'Алмазы - 5opka',
          artist: 'whiterr33',
          streamUrl: 'https://playback.media-streaming.soundcloud.cloud/clear/playlist.m3u8',
        },
      ],
    };
  });
  const track = {
    id: 'sc:1',
    title: 'Алмазы',
    artist: '5opka',
    provider: 'soundcloud',
    providerTrackId: '1',
    streamUrl: 'https://playback.media-streaming.soundcloud.cloud/cbcs/drm/playlist.m3u8',
  };
  const resolved = await VM.resolveStream(track);
  assert.equal(resolved, 'https://playback.media-streaming.soundcloud.cloud/clear/playlist.m3u8');
});

test('resolveStream upgrades a 30s iTunes preview to full SoundCloud HLS stream', async () => {
  const VM = loadMusicModule(async (_path, options) => {
    if (options.body.action === 'search') {
      return {
        results: [
          {
            provider: 'soundcloud',
            providerTrackId: '99',
            title: 'Blinding Lights',
            artist: 'The Weeknd',
            durationMs: 200000,
            streamUrl: 'https://playback.media-streaming.soundcloud.cloud/full/playlist.m3u8',
          },
        ],
      };
    }
    return {};
  });
  const track = {
    id: 'itunes:123',
    title: 'Blinding Lights',
    artist: 'The Weeknd',
    provider: 'itunes',
    providerTrackId: '123',
    isPreview: true,
    durationMs: 30000,
    streamUrl: 'https://audio-ssl.itunes.apple.com/itunes-assets/preview.m4a',
  };
  const resolved = await VM.resolveStream(track);
  assert.equal(resolved, 'https://playback.media-streaming.soundcloud.cloud/full/playlist.m3u8');
  assert.equal(track.isPreview, false);
  assert.equal(track.durationMs, 200000);
});

test('fetchHlsAudioBlob combines init and segments into a full Blob', async () => {
  const fetched = [];
  const context = {
    URL,
    Blob,
    fetch: async (u) => {
      fetched.push(String(u));
      if (String(u).endsWith('playlist.m3u8')) {
        return {
          ok: true,
          text: async () => [
            '#EXTM3U',
            '#EXT-X-MAP:URI="init.mp4"',
            '#EXTINF:10.0,',
            'seg0.m4s',
            '#EXTINF:10.0,',
            'seg1.m4s',
          ].join('\n'),
        };
      }
      const data = new Uint8Array([1, 2, 3, 4]);
      return { ok: true, arrayBuffer: async () => data.buffer };
    },
    window: {
      VM: {
        clamp: (v, a, b) => Math.min(Math.max(v, a), b),
        isConfigured: () => true,
        api: async () => ({}),
      },
    },
  };
  vm.runInNewContext(music, context, { filename: 'music.js' });
  const result = await context.window.VM.fetchHlsAudioBlob('https://cdn.example.com/t/playlist.m3u8');
  assert.equal(result.ext, 'm4a');
  assert.equal(result.blob.size, 12);
  assert.equal(fetched.length, 4);
});

test('PWA wires offline save and file download actions on tracks and player', () => {
  assert.match(views, /save-offline-search/);
  assert.match(views, /save-offline-chart/);
  assert.match(views, /player-save-offline/);
  assert.match(views, /player-download-file/);
  assert.match(app, /case 'save-offline-search'/);
  assert.match(app, /case 'player-save-offline'/);
  assert.match(app, /case 'player-download-file'/);
  assert.match(app, /case 'export-local-file'/);
});

test('iTunes chart fallback only emits provider metadata for valid numeric im:id values', async () => {
  const context = {
    URL,
    AbortController,
    setTimeout,
    clearTimeout,
    fetch: async (url) => {
      assert.match(String(url), /itunes\.apple\.com\/ru\/rss\/topsongs/);
      return {
        ok: true,
        json: async () => ({
          feed: {
            entry: [
              {
                'im:name': { label: 'Valid Track' },
                'im:artist': { label: 'Artist 1' },
                'im:image': [{ label: 'https://img.example/100x100bb.jpg' }],
                id: { attributes: { 'im:id': '123456789' } },
                link: [{ attributes: { type: 'audio/x-m4a', href: 'https://cdn.example/1.m4a' } }],
              },
              {
                'im:name': { label: 'Missing Id Track' },
                'im:artist': { label: 'Artist 2' },
                'im:image': [{ label: 'https://img.example/100x100bb.jpg' }],
                id: { attributes: {} },
                link: [{ attributes: { type: 'audio/x-m4a', href: 'https://cdn.example/2.m4a' } }],
              },
            ],
          },
        }),
      };
    },
    window: {
      VM: {
        clamp: (v, a, b) => Math.min(Math.max(v, a), b),
        isConfigured: () => true,
        api: async () => { throw new Error('edge down'); },
      },
    },
  };
  vm.runInNewContext(music, context, { filename: 'music.js' });
  const items = await context.window.VM.fetchChart('США', 'yandex');
  assert.equal(items.length, 2);
  assert.equal(items[0].provider, 'itunes');
  assert.equal(items[0].providerTrackId, '123456789');
  assert.equal(items[0].source, 'Чарт РФ · резерв');
  assert.equal(items[1].provider, '');
  assert.equal(items[1].providerTrackId, '');
  assert.equal(items[1].id, 'chart-fallback:row-1');
});
