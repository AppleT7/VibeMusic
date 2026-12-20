'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

test('PWA app version matches the current native release', () => {
  const source = fs.readFileSync(path.resolve(__dirname, '../js/util.js'), 'utf8');
  assert.match(source, /VM\.APP_VERSION = '1\.2\.2'/);
});
