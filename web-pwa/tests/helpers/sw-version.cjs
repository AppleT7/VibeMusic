'use strict';

const fs = require('node:fs');
const path = require('node:path');

function readSwVersion() {
  const swPath = path.resolve(__dirname, '../../sw.js');
  const source = fs.readFileSync(swPath, 'utf8');
  const match = source.match(/const VERSION = '(vibemusic-pwa-v[^']+)';/);
  if (!match) {
    throw new Error('Could not find VERSION banner in web-pwa/sw.js');
  }
  return match[1];
}

module.exports = { readSwVersion };
