const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const pwaRoot = path.resolve(__dirname, '..');
const music = fs.readFileSync(path.join(pwaRoot, 'js', 'music.js'), 'utf8');
const views = fs.readFileSync(path.join(pwaRoot, 'js', 'views.js'), 'utf8');
const app = fs.readFileSync(path.join(pwaRoot, 'js', 'app.js'), 'utf8');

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
