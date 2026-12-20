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
  assert.match(app, /VM\.startGoogleOAuth\(\)\.catch/);
});

test('PWA Google OAuth uses PKCE and a same-origin callback', () => {
  assert.match(supa, /searchParams\.set\('provider', 'google'\)/);
  assert.match(supa, /searchParams\.set\('code_challenge', challenge\)/);
  assert.match(supa, /searchParams\.set\('code_challenge_method', 's256'\)/);
  assert.match(supa, /window\.location\.origin \+ window\.location\.pathname/);
  assert.match(supa, /\/auth\/v1\/authorize/);
});

test('PWA exchanges the one-time authorization code and removes it from browser history', () => {
  assert.match(supa, /VM\.consumeGoogleOAuthCallback = async/);
  assert.match(supa, /\/auth\/v1\/token\?grant_type=pkce/);
  assert.match(supa, /auth_code: code, code_verifier: verifier/);
  assert.match(supa, /window\.history\.replaceState/);
  assert.match(app, /VM\.consumeGoogleOAuthCallback\(\)/);
  assert.match(app, /VM\.app\.afterLogin\(\)/);
  assert.doesNotMatch(supa, /window\.location\.hash.*access_token/);
});
