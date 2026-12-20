'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const root = path.resolve(__dirname, '..', '..');
const bridge = fs.readFileSync(path.join(root, 'web-pwa/js/oauth-bridge.js'), 'utf8');
const supabase = fs.readFileSync(path.join(root, 'ios/VibeMusic/SupabaseService.swift'), 'utf8');
const app = fs.readFileSync(path.join(root, 'web-pwa/js/app.js'), 'utf8');
const html = fs.readFileSync(path.join(root, 'web-pwa/index.html'), 'utf8');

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
