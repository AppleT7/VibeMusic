/* VibeMusic PWA — persistent device-local audio files (IndexedDB). */
(() => {
  'use strict';
  const VM = window.VM;
  const DB_NAME = 'vibemusic-local-audio';
  const DB_VERSION = 1;
  const STORE_NAME = 'tracks';
  const MAX_FILE_BYTES = 100 * 1024 * 1024;
  const ALLOWED_EXTENSIONS = new Set([
    'mp3', 'm4a', 'aac', 'wav', 'ogg', 'opus', 'flac', 'aif', 'aiff', 'webm'
  ]);
  const objectUrls = new Map();
  let databasePromise = null;

  function openDatabase() {
    if (databasePromise) return databasePromise;
    databasePromise = new Promise((resolve, reject) => {
      if (!('indexedDB' in window)) {
        databasePromise = null;
        reject(new Error('В этом браузере нет локального хранилища IndexedDB.'));
        return;
      }
      const request = indexedDB.open(DB_NAME, DB_VERSION);
      request.onupgradeneeded = () => {
        const db = request.result;
        if (!db.objectStoreNames.contains(STORE_NAME)) {
          const store = db.createObjectStore(STORE_NAME, { keyPath: 'id' });
          store.createIndex('createdAt', 'createdAt', { unique: false });
        }
      };
      request.onsuccess = () => {
        const db = request.result;
        db.onversionchange = () => {
          databasePromise = null;
          try { db.close(); } catch (_) {}
        };
        resolve(db);
      };
      request.onerror = () => {
        databasePromise = null;
        reject(request.error || new Error('Не удалось открыть локальную медиатеку.'));
      };
      request.onblocked = () => {
        databasePromise = null;
        reject(new Error('Закройте другие вкладки VibeMusic и повторите попытку.'));
      };
    });
    return databasePromise;
  }

  function runTransaction(mode, operation) {
    return openDatabase().then((db) => new Promise((resolve, reject) => {
      const transaction = db.transaction(STORE_NAME, mode);
      const store = transaction.objectStore(STORE_NAME);
      let result;
      try { result = operation(store); }
      catch (error) { reject(error); return; }
      transaction.oncomplete = () => resolve(result && result.result !== undefined ? result.result : result);
      transaction.onerror = () => reject(transaction.error || new Error('Ошибка локального хранилища.'));
      transaction.onabort = () => reject(transaction.error || new Error('Операция локального хранилища отменена.'));
    }));
  }

  let fallbackIdSeq = 0;
  function makeId() {
    if (window.crypto && typeof window.crypto.randomUUID === 'function') return window.crypto.randomUUID();
    if (window.crypto && typeof window.crypto.getRandomValues === 'function') {
      const bytes = new Uint8Array(16);
      window.crypto.getRandomValues(bytes);
      return Array.from(bytes, (byte) => byte.toString(16).padStart(2, '0')).join('');
    }
    fallbackIdSeq += 1;
    return 'lm-' + Date.now().toString(36) + '-' + fallbackIdSeq.toString(36) + '-' + Math.random().toString(36).slice(2, 10);
  }

  function safeBlobFilename(artist, title, ext) {
    const safeExt = String(ext || 'm4a').toLowerCase().replace(/[^a-z0-9]/g, '') || 'm4a';
    const rawName = [artist, title].map((v) => String(v || '').trim()).filter(Boolean).join(' - ');
    const sanitized = rawName
      .replace(/[\\/:*?"<>|\u0000-\u001f]+/g, '_')
      .replace(/\s+/g, ' ')
      .replace(/^\.+/, '')
      .trim()
      .slice(0, 90);
    return (sanitized || 'track') + '.' + safeExt;
  }

  function splitFilename(filename) {
    const title = String(filename || '').replace(/\.[^.]+$/, '').trim() || 'Без названия';
    const parts = title.split(' - ');
    return parts.length > 1
      ? { artist: parts.shift().trim() || 'Локальный файл', title: parts.join(' - ').trim() || 'Без названия' }
      : { artist: 'Локальный файл', title };
  }

  function toTrack(record) {
    let url = objectUrls.get(record.id);
    if (!url) {
      url = URL.createObjectURL(record.blob);
      objectUrls.set(record.id, url);
    }
    const meta = splitFilename(record.name);
    return {
      id: 'local-file:' + record.id,
      localFileId: record.id,
      sourceTrackId: record.sourceTrackId || '',
      title: record.title || meta.title,
      artist: record.artist || meta.artist,
      album: record.album || '',
      artworkUrl: record.artworkUrl || '',
      streamUrl: url,
      size: Number(record.size) || (record.blob && Number(record.blob.size)) || 0,
      durationMs: Number(record.durationMs) || 0,
      source: record.sourceTrackId ? 'Офлайн · VibeMusic' : 'Файл на устройстве',
      webpageUrl: '',
      isPreview: false,
      provider: '',
      providerTrackId: '',
    };
  }

  async function loadAll() {
    const records = await runTransaction('readonly', (store) => store.getAll());
    return (Array.isArray(records) ? records : [])
      .filter((record) => record && record.blob instanceof Blob)
      .sort((a, b) => Number(b.createdAt || 0) - Number(a.createdAt || 0))
      .map(toTrack);
  }

  async function importFiles(files) {
    const input = Array.from(files || []);
    const imported = [];
    let rejected = 0;
    for (const file of input) {
      const extension = String(file.name || '').split('.').pop().toLowerCase();
      const supportedType = String(file.type || '').toLowerCase().startsWith('audio/');
      if (!(supportedType || ALLOWED_EXTENSIONS.has(extension)) ||
          !ALLOWED_EXTENSIONS.has(extension) ||
          !file.size || file.size > MAX_FILE_BYTES) {
        rejected += 1;
        continue;
      }

      const meta = splitFilename(file.name);
      const record = {
        id: makeId(),
        name: String(file.name || 'audio.' + extension),
        title: meta.title,
        artist: meta.artist,
        type: file.type || 'audio/' + extension,
        size: Number(file.size),
        durationMs: 0,
        createdAt: Date.now(),
        blob: file,
      };
      try {
        await runTransaction('readwrite', (store) => store.put(record));
        imported.push(toTrack(record));
      } catch (_) {
        rejected += 1;
      }
    }
    return { tracks: imported, rejected };
  }

  async function removeFile(id) {
    const key = String(id || '').replace(/^local-file:/, '');
    if (!key) return false;
    const url = objectUrls.get(key);
    if (url) {
      try { URL.revokeObjectURL(url); } catch (_) {}
      objectUrls.delete(key);
    }
    await runTransaction('readwrite', (store) => store.delete(key));
    return true;
  }

  async function saveBlobTrack(track, blob, ext = 'm4a') {
    if (!track || !(blob instanceof Blob) || !blob.size) {
      throw new Error('Пустой аудиофайл');
    }
    if (blob.size > MAX_FILE_BYTES) {
      throw new Error('Файл превышает 100 МБ');
    }
    const existingRecords = await runTransaction('readonly', (store) => store.getAll());
    const sourceTrackId = String(track.id || '').trim();
    const existing = sourceTrackId
      ? (Array.isArray(existingRecords) ? existingRecords : []).find((r) => r && r.sourceTrackId === sourceTrackId)
      : null;
    const id = existing ? existing.id : makeId();
    const safeExt = String(ext || 'm4a').toLowerCase().replace(/[^a-z0-9]/g, '') || 'm4a';
    const name = safeBlobFilename(track.artist, track.title, safeExt);
    const record = {
      id,
      name,
      title: String(track.title || 'Без названия'),
      artist: String(track.artist || 'Неизвестный исполнитель'),
      album: String(track.album || ''),
      artworkUrl: String(track.artworkUrl || ''),
      sourceTrackId,
      type: blob.type || ('audio/' + safeExt),
      size: Number(blob.size),
      durationMs: Number(track.durationMs || 0),
      createdAt: Date.now(),
      blob,
    };
    const oldUrl = objectUrls.get(id);
    if (oldUrl) {
      try { URL.revokeObjectURL(oldUrl); } catch (_) {}
      objectUrls.delete(id);
    }
    await runTransaction('readwrite', (store) => store.put(record));
    return toTrack(record);
  }

  async function getBlobById(id) {
    const key = String(id || '').replace(/^local-file:/, '');
    if (!key) return null;
    const record = await runTransaction('readonly', (store) => store.get(key));
    if (!record || !(record.blob instanceof Blob)) return null;
    return { blob: record.blob, name: record.name || 'track.m4a', title: record.title || '', artist: record.artist || '' };
  }

  function formatBytes(bytes) {
    const num = Math.max(0, Number(bytes) || 0);
    if (num < 1024) return Math.round(num) + ' Б';
    if (num < 1024 * 1024) return (num / 1024).toFixed(1) + ' КБ';
    if (num < 1024 * 1024 * 1024) return (num / (1024 * 1024)).toFixed(1) + ' МБ';
    return (num / (1024 * 1024 * 1024)).toFixed(2) + ' ГБ';
  }

  function getStorageSummary(tracks) {
    const list = Array.isArray(tracks) ? tracks : [];
    const totalBytes = list.reduce((sum, item) => sum + Math.max(0, Number(item && item.size) || 0), 0);
    return { count: list.length, totalBytes, formatted: formatBytes(totalBytes) };
  }

  async function removeAll() {
    for (const url of objectUrls.values()) {
      try { URL.revokeObjectURL(url); } catch (_) {}
    }
    objectUrls.clear();
    await runTransaction('readwrite', (store) => store.clear());
    return true;
  }

  VM.localMedia = {
    loadAll, importFiles, removeFile, removeAll, saveBlobTrack, getBlobById,
    safeBlobFilename, formatBytes, getStorageSummary,
  };
})();
