'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

test('PWA app version matches the single release-version source', () => {
  const root = path.resolve(__dirname, '../..');
  const releaseVersion = fs.readFileSync(path.join(root, 'release-version.txt'), 'utf8').trim();
  const source = fs.readFileSync(path.join(root, 'web-pwa/js/util.js'), 'utf8');
  const match = source.match(/VM\\.APP_VERSION = '([^']+)'/);

  assert.ok(match, 'PWA must expose its app version');
  assert.match(releaseVersion, /^\\d+\\.\\d+\\.\\d+$/);
  assert.equal(match[1], releaseVersion);
});
