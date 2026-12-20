'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const source = fs.readFileSync(
  path.resolve(__dirname, '../js/collection.js'),
  'utf8'
);

test('browser collection module exposes migration helper required by app startup', () => {
  const context = { window: { VM: {} } };
  vm.runInNewContext(source, context, { filename: 'collection.js' });

  const VM = context.window.VM;
  assert.equal(typeof VM.createCollectionStore, 'function');
  assert.equal(typeof VM.migrateLegacyFavorites, 'function');

  const store = VM.createCollectionStore({
    load: () => null,
    loadLegacyFavorites: () => ['legacy-track-id']
  });
  let saved = false;
  let cleared = false;

  assert.equal(
    VM.migrateLegacyFavorites(
      store,
      () => { saved = true; return true; },
      () => { cleared = true; }
    ),
    true
  );
  assert.equal(saved, true);
  assert.equal(cleared, true);
});
