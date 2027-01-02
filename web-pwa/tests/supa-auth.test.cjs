'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const supaSrc = fs.readFileSync(path.resolve(__dirname, '..', 'js', 'supa.js'), 'utf8');

function loadSupaHarness({ anonKey = 'sb_publishable_test_key_1234567890123456', fetchImpl } = {}) {
  const store = new Map();
  const context = {
    console, URL, URLSearchParams, Set, Map, Date, Math, JSON, Number, String, Boolean, Array, Object, RegExp, Error, Promise,
    Blob, FormData, ArrayBuffer, AbortController, setTimeout, clearTimeout,
    encodeURIComponent,
    fetch: fetchImpl || (async () => ({ ok: true, status: 200, text: async () => '{}' })),
    VIBEMUSIC_CONFIG: {
      supabaseUrl: 'https://demo.supabase.co',
      supabaseAnonKey: anonKey,
    },
    window: null,
  };
  context.window = context;
  context.VM = {
    lsGet: (k, def) => (store.has(k) ? JSON.parse(store.get(k)) : def),
    lsSet: (k, v) => store.set(k, JSON.stringify(v)),
    lsDel: (k) => store.delete(k),
  };
  vm.createContext(context);
  vm.runInContext(supaSrc, context, { filename: 'supa.js' });
  return { VM: context.VM, store };
}

test('publishable apikey is never sent as Authorization Bearer on unauthenticated calls', async () => {
  const seenHeaders = [];
  const { VM } = loadSupaHarness({
    anonKey: 'sb_publishable_1234567890abcdef1234567890',
    fetchImpl: async (_url, opts) => {
      seenHeaders.push(opts.headers);
      return { ok: true, status: 200, text: async () => '[]' };
    },
  });
  await VM.testConnection();
  assert.equal(seenHeaders.length, 1);
  assert.equal(seenHeaders[0].apikey, 'sb_publishable_1234567890abcdef1234567890');
  assert.equal(seenHeaders[0].Authorization, undefined);
});

test('concurrent 401 responses share a single token refresh and retry with the new token', async () => {
  let refreshCount = 0;
  const authHeaders = [];
  const { VM } = loadSupaHarness({
    fetchImpl: async (url, opts) => {
      const target = String(url);
      if (target.includes('/auth/v1/token?grant_type=refresh_token')) {
        refreshCount += 1;
        await new Promise((r) => setTimeout(r, 10));
        return {
          ok: true,
          status: 200,
          text: async () => JSON.stringify({
            access_token: 'fresh-access-token',
            refresh_token: 'fresh-refresh-token',
            user: { id: 'u1', email: 'test@mail.com' },
          }),
        };
      }
      authHeaders.push(opts.headers.Authorization);
      if (opts.headers.Authorization === 'Bearer expired-token') {
        return { ok: false, status: 401, text: async () => '{"message":"JWT expired"}' };
      }
      return { ok: true, status: 200, text: async () => '{"ok":true}' };
    },
  });
  VM.session = { accessToken: 'expired-token', refreshToken: 'old-refresh', userId: 'u1', email: 'test@mail.com' };

  const [r1, r2] = await Promise.all([
    VM.api('/rest/v1/profiles?select=id'),
    VM.api('/rest/v1/community_tracks?select=id'),
  ]);
  assert.deepEqual(r1, { ok: true });
  assert.deepEqual(r2, { ok: true });
  assert.equal(refreshCount, 1, 'Expected exactly one shared refresh request');
  assert.equal(VM.session.accessToken, 'fresh-access-token');
  assert.ok(authHeaders.includes('Bearer fresh-access-token'));
});

test('logout uses scope=local so other devices keep their refresh tokens', async () => {
  const urls = [];
  const { VM } = loadSupaHarness({
    fetchImpl: async (url) => {
      urls.push(String(url));
      return { ok: true, status: 204, text: async () => '' };
    },
  });
  VM.session = { accessToken: 'tok', refreshToken: 'ref', userId: 'u1', email: 'a@mail.com' };
  await VM.logout();
  assert.ok(urls.some((u) => u.includes('/auth/v1/logout?scope=local')), `expected scope=local in ${urls}`);
  assert.equal(VM.session, null);
});

test('VM.validateEmail allows mail.com and rejects typos and disposable domains', async () => {
  const { VM } = loadSupaHarness({
    fetchImpl: async () => ({
      ok: true,
      status: 200,
      json: async () => ({ Status: 0, Answer: [{ type: 15, data: '10 mx00.mail.com.' }] }),
    }),
  });
  await VM.validateEmail('user@mail.com');
  await assert.rejects(() => VM.validateEmail('user@gmial.com'), /gmail\.com/);
  await assert.rejects(() => VM.validateEmail('user@tempmail.org'), /Одноразовые|временные/i);
});
