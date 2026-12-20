const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const pwaRoot = path.resolve(__dirname, '..');
const supa = fs.readFileSync(path.join(pwaRoot, 'js', 'supa.js'), 'utf8');
const modals = fs.readFileSync(path.join(pwaRoot, 'js', 'modals.js'), 'utf8');
const app = fs.readFileSync(path.join(pwaRoot, 'js', 'app.js'), 'utf8');

test('PWA exposes Google OAuth in the account form and routes the click', () => {
  assert.match(modals, /data-action="google-sign-in"/);
  assert.match(app, /case 'google-sign-in'/);
  assert.match(app, /VM\.startGoogleOAuth\(\)/);
});

test('PWA Google OAuth uses Supabase Auth and a same-origin callback', () => {
  assert.match(supa, /searchParams\.set\('provider', 'google'\)/);
  assert.match(supa, /window\.location\.origin \+ window\.location\.pathname/);
  assert.match(supa, /\/auth\/v1\/authorize/);
});

test('PWA consumes and removes OAuth tokens before completing login', () => {
  assert.match(supa, /VM\.consumeGoogleOAuthCallback = async/);
  assert.match(supa, /api\('\/auth\/v1\/user', \{ auth: false, token: accessToken \}\)/);
  assert.match(supa, /window\.history\.replaceState/);
  assert.match(app, /VM\.consumeGoogleOAuthCallback\(\)/);
  assert.match(app, /VM\.app\.afterLogin\(\)/);
});
