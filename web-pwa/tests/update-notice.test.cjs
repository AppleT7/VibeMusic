'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const root = path.resolve(__dirname, '..');
const read = (file) => fs.readFileSync(path.join(root, file), 'utf8');

const notice = read('js/update-notice.js');
const app = read('js/app.js');
const html = read('index.html');
const serviceWorker = read('sw.js');
const css = read('styles.css');
const pagesWorkflow = fs.readFileSync(path.resolve(root, '../.github/workflows/pages.yml'), 'utf8');

test('PWA checks the public release version even when the service worker script is unchanged', () => {
  assert.ok(notice.includes("fetch('./version.json'"));
  assert.ok(notice.includes("cache: 'no-store'"));
  assert.ok(notice.includes('isNewerVersion(latestVersion, installedVersion)'));
  assert.ok(notice.includes('window.addEventListener(\'focus\', checkForUpdate)'));
  assert.ok(notice.includes('document.addEventListener(\'visibilitychange\', checkForUpdate)'));
  assert.ok(pagesWorkflow.includes('version.json'));
  assert.ok(pagesWorkflow.includes('release-version.txt'));
  assert.ok(app.includes('VM.attachUpdateNotice(registration)'));
});

test('the update button stages a full app-shell download before replacing the offline cache', () => {
  assert.ok(notice.includes("controller.postMessage('REFRESH_APP_CACHE'"));
  assert.ok(notice.includes('channel.port1.onmessage'));
  assert.ok(serviceWorker.includes("event.data === 'REFRESH_APP_CACHE'"));
  assert.ok(serviceWorker.includes('refreshCache.addAll'));
  assert.ok(serviceWorker.includes("url.pathname.endsWith('/version.json')"));
  assert.ok(serviceWorker.includes("fetch(req, { cache: 'no-store' })"));
});

test('the update notice module is loaded and precached with the app shell', () => {
  assert.ok(html.includes('./js/update-notice.js'));
  assert.ok(serviceWorker.includes("'./js/update-notice.js'"));
  assert.ok(css.includes('.vm-update-notice'));
});

test('dismissing update notice suppresses subsequent versionless controllerchange for same release', async () => {
  const vm = require('node:vm');
  let activeNotice = null;
  const swListeners = {};
  const makeEl = (tag) => {
    const listeners = {};
    const el = {
      tag, id: '', className: '', textContent: '', type: '', disabled: false, children: [],
      setAttribute() {},
      append(...nodes) { this.children.push(...nodes); },
      addEventListener(ev, fn) { listeners[ev] = fn; },
      click() { if (listeners.click) listeners.click(); },
      remove() { if (activeNotice === el) activeNotice = null; },
    };
    return el;
  };
  let publishedVersion = '1.4.2';
  const context = {
    console, Promise, String, Number, Boolean, Array, Object,
    fetch: async () => ({ ok: true, json: async () => ({ version: publishedVersion }) }),
    navigator: {
      onLine: true,
      serviceWorker: {
        controller: { postMessage() {} },
        addEventListener(ev, fn) { swListeners[ev] = fn; },
        getRegistration: async () => ({ update: async () => {} }),
      },
    },
    document: {
      visibilityState: 'visible',
      body: { appendChild(el) { activeNotice = el; } },
      getElementById(id) { return activeNotice && activeNotice.id === id ? activeNotice : null; },
      createElement: makeEl,
      addEventListener() {},
    },
    window: null,
  };
  context.window = context;
  context.window.addEventListener = () => {};
  context.VM = { APP_VERSION: '1.4.1' };
  vm.createContext(context);
  vm.runInContext(notice, context);

  assert.equal(context.VM.isNewerVersion('1.4.2', '1.4.1'), true);
  assert.equal(context.VM.isNewerVersion('v1.4.2', '1.4.1'), true);
  assert.equal(context.VM.isNewerVersion('1.4.10', '1.4.2'), true);
  assert.equal(context.VM.isNewerVersion('1.5', '1.4.9'), true);
  assert.equal(context.VM.isNewerVersion('1.4.2-beta.1', '1.4.1'), false);
  assert.equal(context.VM.isNewerVersion('1.4.1', '1.4.1'), false);

  context.VM.attachUpdateNotice({ update: async () => {} });
  await context.VM.checkForAppUpdate();
  assert.ok(activeNotice, 'Notice should appear for 1.4.2');

  // Click «Позже»
  const actions = activeNotice.children[2];
  const laterBtn = actions.children[0];
  laterBtn.click();
  assert.equal(activeNotice, null, 'Notice should close on Позже');

  // Firing controllerchange must NOT pop the notice back up for dismissed 1.4.2
  swListeners.controllerchange();
  assert.equal(activeNotice, null, 'controllerchange must respect dismissedVersion');

  // Newer version 1.4.3 MUST show again
  publishedVersion = '1.4.3';
  await context.VM.checkForAppUpdate();
  assert.ok(activeNotice, 'Notice must reappear for newer version 1.4.3');
});
