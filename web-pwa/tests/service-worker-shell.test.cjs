const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const pwaRoot = path.resolve(__dirname, '..');
const html = fs.readFileSync(path.join(pwaRoot, 'index.html'), 'utf8');
const serviceWorker = fs.readFileSync(path.join(pwaRoot, 'sw.js'), 'utf8');

function shellAssets() {
  const match = serviceWorker.match(/const SHELL_ASSETS = \[([\s\S]*?)\];/);
  assert.ok(match, 'SHELL_ASSETS must be declared in sw.js');
  return [...match[1].matchAll(/'([^']+)'/g)].map((item) => item[1]);
}

test('service worker precaches every local dependency referenced by index.html', () => {
  const assets = new Set(shellAssets());
  const htmlDependencies = [...html.matchAll(/(?:src|href)="(\.\/[^"#?]+)"/g)]
    .map((item) => item[1]);

  assert.ok(htmlDependencies.length > 0, 'expected local HTML dependencies');
  for (const dependency of htmlDependencies) {
    assert.ok(assets.has(dependency), `missing from SHELL_ASSETS: ${dependency}`);
  }
});

test('every shell cache entry resolves to an existing PWA asset', () => {
  for (const asset of shellAssets()) {
    if (asset === './') continue;
    const localPath = path.resolve(pwaRoot, asset.replace(/^\.\//, ''));
    assert.ok(
      localPath.startsWith(pwaRoot + path.sep),
      `shell path escapes web-pwa: ${asset}`
    );
    assert.ok(fs.existsSync(localPath), `missing shell asset: ${asset}`);
  }
});

test('service worker cache version changes when its shell is updated', () => {
  const version = serviceWorker.match(/const VERSION = '([^']+)'/);
  assert.ok(version, 'service worker cache version must exist');
  const { readSwVersion } = require('./helpers/sw-version.cjs');
  assert.equal(version[1], readSwVersion());
});
test('Supabase deployment config is network-first with cached offline fallback', () => {
  assert.ok(serviceWorker.includes("if (sameOrigin && url.pathname.endsWith('/config.js'))"));
  assert.match(
    serviceWorker,
    /fetch\(req, \{ cache: 'no-store' \}\)[\s\S]*?\.catch\(async \(\) => \{[\s\S]*?activeCache\.match\(req\)/
  );
});

test('failed shell pre-cache rejects installation instead of activating a partial worker', () => {
  const installStart = serviceWorker.indexOf("self.addEventListener('install'");
  const activateStart = serviceWorker.indexOf("self.addEventListener('activate'", installStart);
  assert.ok(installStart >= 0 && activateStart > installStart, 'install and activate handlers must exist');

  const installHandler = serviceWorker.slice(installStart, activateStart);
  assert.match(installHandler, /cache\.addAll\(SHELL_ASSETS/);
  assert.match(installHandler, /\.then\(\(\) => self\.skipWaiting\(\)\)/);
  assert.doesNotMatch(installHandler, /\.catch\(/);
});

test('runtime asset lookups never read partial caches from another worker version', () => {
  assert.doesNotMatch(serviceWorker, /caches\.match\(/);
  assert.match(serviceWorker, /caches\.open\(VERSION\)[\s\S]*?activeCache\.match\(/);
  assert.match(serviceWorker, /caches\.open\(VERSION \+ '-media'\)[\s\S]*?mediaCache\.match\(/);
});
