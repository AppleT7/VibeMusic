'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

test('PWA app version matches the single release-version source', () => {
  const root = path.resolve(__dirname, '../..');
  const releaseVersion = fs.readFileSync(path.join(root, 'release-version.txt'), 'utf8').trim();
  const source = fs.readFileSync(path.join(root, 'web-pwa/js/util.js'), 'utf8');
  const marker = "VM.APP_VERSION = '";
  const start = source.indexOf(marker);

  assert.notEqual(start, -1, 'PWA must expose its app version');
  const versionStart = start + marker.length;
  const versionEnd = source.indexOf("'", versionStart);
  assert.notEqual(versionEnd, -1, 'PWA version must be quoted');
  const pwaVersion = source.slice(versionStart, versionEnd);

  const versionParts = releaseVersion.split('.');
  assert.equal(versionParts.length, 3, 'release version must use MAJOR.MINOR.PATCH');
  assert.ok(versionParts.every(part => Number.isSafeInteger(Number(part)) && String(Number(part)) === part), 'release version parts must be canonical integers');
  assert.equal(pwaVersion, releaseVersion);
});
