'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const root = path.resolve(__dirname, '..', '..');
const bridge = fs.readFileSync(path.join(root, 'web-pwa/js/oauth-bridge.js'), 'utf8');
const supabase = fs.readFileSync(path.join(root, 'ios/VibeMusic/SupabaseService.swift'), 'utf8');
const app = fs.readFileSync(path.join(root, 'web-pwa/js/app.js'), 'utf8');
const html = fs.readFileSync(path.join(root, 'web-pwa/index.html'), 'utf8');

function runBridge({ search = '', sessionInit = {}, supabaseUrl = 'https://demo.supabase.co' } = {}) {
  const sessionMap = new Map(Object.entries(sessionInit));
  const redirects = [];
  const renderedNodes = [];
  let replacedHistory = false;
  const makeEl = (tag) => ({
    tag, textContent: '', style: { cssText: '' }, children: [],
    append(...items) { this.children.push(...items); },
  });
  const context = {
    URL, URLSearchParams, String, RegExp, Boolean,
    VIBEMUSIC_CONFIG: { supabaseUrl },
    sessionStorage: {
      getItem: (k) => (sessionMap.has(k) ? sessionMap.get(k) : null),
      setItem: (k, v) => sessionMap.set(k, String(v)),
      removeItem: (k) => sessionMap.delete(k),
    },
    document: {
      documentElement: { lang: '' },
      title: '',
      createElement: makeEl,
      body: { replaceChildren(node) { renderedNodes.push(node); } },
    },
    location: {
      origin: 'https://applet7.github.io',
      pathname: '/VibeMusic/',
      search,
      replace(target) { redirects.push(String(target)); },
    },
    history: {
      replaceState() { replacedHistory = true; },
    },
    setTimeout(fn) { fn(); },
    window: null,
  };
  context.window = context;
  vm.createContext(context);
  vm.runInContext(bridge, context, { filename: 'oauth-bridge.js' });
  return { context, sessionMap, redirects, renderedNodes, replacedHistory };
}

test('native Google OAuth uses a branded VibeMusic callback for Desktop and iOS', () => {
  assert.match(bridge, /vm_desktop_callback/);
  assert.match(bridge, /vm_ios_callback/);
  assert.match(bridge, /vibemusic:/);
  assert.match(bridge, /127\.0\.0\.1/);
  assert.match(bridge, /code_challenge/);
  assert.match(supabase, /vm_ios_callback/);
  assert.match(supabase, /vm_ios_challenge/);
  assert.match(html, /\.\/js\/oauth-bridge\.js/);
  assert.match(app, /__VM_DESKTOP_OAUTH_BRIDGE__/);
});

test('oauth-bridge accepts trusted Desktop and iOS callback targets with valid 43-char PKCE challenge', () => {
  const challenge = 'A'.repeat(43);
  const desktopCallback = 'http://127.0.0.1:43821/auth/callback/' + 'a'.repeat(32);
  const d = runBridge({
    search: '?vm_desktop_callback=' + encodeURIComponent(desktopCallback) + '&vm_desktop_challenge=' + challenge,
  });
  assert.equal(d.redirects.length, 1);
  assert.match(d.redirects[0], /^https:\/\/demo\.supabase\.co\/auth\/v1\/authorize\?/);
  assert.ok(d.redirects[0].includes('code_challenge=' + challenge));
  assert.equal(d.sessionMap.get('vm.native.oauth.callback'), desktopCallback);
  assert.equal(d.sessionMap.get('vm.native.oauth.kind'), 'desktop');
  assert.equal(d.replacedHistory, true);

  const iosCallback = 'vibemusic://auth/callback';
  const i = runBridge({
    search: '?vm_ios_callback=' + encodeURIComponent(iosCallback) + '&vm_ios_challenge=' + challenge,
  });
  assert.equal(i.redirects.length, 1);
  assert.equal(i.sessionMap.get('vm.native.oauth.callback'), iosCallback);
  assert.equal(i.sessionMap.get('vm.native.oauth.kind'), 'ios');
});

test('oauth-bridge rejects untrusted targets, wrong ports, userinfo, hashes, and invalid challenges', () => {
  const goodChallenge = 'B'.repeat(43);
  const badCases = [
    '?vm_desktop_callback=' + encodeURIComponent('http://127.0.0.1:9999/auth/callback/' + 'a'.repeat(32)) + '&vm_desktop_challenge=' + goodChallenge,
    '?vm_desktop_callback=' + encodeURIComponent('http://user@127.0.0.1:43821/auth/callback/' + 'a'.repeat(32)) + '&vm_desktop_challenge=' + goodChallenge,
    '?vm_desktop_callback=' + encodeURIComponent('http://127.0.0.1:43821/auth/callback/' + 'a'.repeat(32) + '#frag') + '&vm_desktop_challenge=' + goodChallenge,
    '?vm_ios_callback=' + encodeURIComponent('javascript:alert(1)') + '&vm_ios_challenge=' + goodChallenge,
    '?vm_ios_callback=' + encodeURIComponent('https://evil.example/callback') + '&vm_ios_challenge=' + goodChallenge,
    '?vm_ios_callback=' + encodeURIComponent('vibemusic://auth/callback') + '&vm_ios_challenge=short',
  ];
  for (const search of badCases) {
    const res = runBridge({ search });
    assert.equal(res.redirects.length, 0, `must not redirect for ${search}`);
    assert.equal(res.sessionMap.size, 0, `must not persist session for ${search}`);
  }
});

test('oauth-bridge clears one-time session keys and forwards code or error_description', () => {
  const challenge = 'C'.repeat(43);
  const ok = runBridge({
    search: '?code=auth_code_123',
    sessionInit: {
      'vm.native.oauth.callback': 'vibemusic://auth/callback',
      'vm.native.oauth.challenge': challenge,
      'vm.native.oauth.kind': 'ios',
    },
  });
  assert.equal(ok.sessionMap.size, 0);
  assert.equal(ok.redirects[0], 'vibemusic://auth/callback?code=auth_code_123');

  const err = runBridge({
    search: '?error_description=access+denied',
    sessionInit: {
      'vm.native.oauth.callback': 'http://127.0.0.1:43821/auth/callback/' + 'd'.repeat(32),
      'vm.native.oauth.challenge': challenge,
      'vm.native.oauth.kind': 'desktop',
    },
  });
  assert.equal(err.sessionMap.size, 0);
  assert.match(err.redirects[0], /error_description=access(\+|%20)denied/);
});
