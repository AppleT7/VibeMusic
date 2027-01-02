(function attachCollectionView() {
  'use strict';
  const VM = window.VM;
  const esc = VM.esc;
  const icon = VM.icon;
  const views = VM.views;

  views.collection = () => {
    const preset = String((VM.state.theme && VM.state.theme.preset) || 'VIBEMUSIC').toLowerCase();
    const tab = VM.state.collectionTab || 'favorites';
    const favorites = VM.collection.getFavorites();
    const playlists = VM.collection.getPlaylists();
    const history = VM.collection.getHistory();
    const legacyCount = VM.collection.getLegacyFavoriteCount();

    const selectedIds = new Set(Array.isArray(VM.state.selectedCollectionIds) ? VM.state.selectedCollectionIds : []);
    const allFavSelected = favorites.length > 0 && favorites.every((t) => selectedIds.has(t.id));

    const tabButton = (key, label, count) =>
      `<button class="chip ${tab === key ? 'active' : ''}" type="button" data-action="collection-tab" data-tab="${key}">${label} <span>${count}</span></button>`;

    const trackRowLocal = (track, source, index, playlistId) => {
      const checked = selectedIds.has(track.id);
      const selectBox = source === 'favorites'
        ? `<input type="checkbox" data-collection-select="${esc(track.id)}" ${checked ? 'checked' : ''} aria-label="Выбрать" style="width:18px;height:18px;accent-color:var(--accent,#1db954);flex:0 0 auto">`
        : '';
      const remove = source === 'favorites'
        ? `<button class="icon-btn" type="button" data-action="collection-remove-favorite" data-track-id="${esc(track.id)}" aria-label="Убрать из избранного">${icon('heart')}</button>`
        : (source === 'playlist'
          ? `<button class="icon-btn" type="button" data-action="collection-remove-playlist-track" data-playlist-id="${esc(playlistId)}" data-track-id="${esc(track.id)}" aria-label="Убрать из плейлиста">${icon('trash')}</button>`
          : '');
      const sub = source === 'history' && track.playedAt
        ? new Date(track.playedAt).toLocaleString()
        : (track.album || track.source || '');
      return `<div class="track-row ${VM.player.current && VM.player.current.id === track.id ? 'playing' : ''}">
        ${selectBox}
        <div class="artwork">${/^https?:/i.test(track.artworkUrl || '') ? `<img src="${esc(track.artworkUrl)}" alt="" loading="lazy">` : icon('music')}</div>
        <div class="track-meta">
          <div class="track-title">${esc(track.title || 'Без названия')}</div>
          <div class="track-artist">${esc(track.artist || 'Неизвестный исполнитель')}</div>
          ${sub ? `<div class="track-sub">${esc(sub)}</div>` : ''}
        </div>
        <div class="track-actions">
          ${remove}
          <button class="play-mini" type="button" data-action="collection-play" data-source="${source}" data-index="${index}" ${playlistId ? `data-playlist-id="${esc(playlistId)}"` : ''} aria-label="Слушать">${icon('play')}</button>
        </div>
      </div>`;
    };

    const dupGroups = (VM.collectionTools && typeof VM.collectionTools.findDuplicateGroups === 'function')
      ? VM.collectionTools.findDuplicateGroups(favorites)
      : [];
    const dupCount = dupGroups.reduce((sum, g) => sum + Math.max(0, g.length - 1), 0);
    const batchPlaylistBar = favorites.length
      ? `<div class="row wrap between" style="gap:8px">
          <div class="row wrap" style="gap:8px">
            <button class="btn small" type="button" data-action="collection-select-all">${allFavSelected ? 'Снять все' : 'Выбрать все'}</button>
            ${dupCount ? `<button class="btn small" type="button" data-action="collection-dedup-favorites">Удалить дубликаты (${dupCount})</button>` : ''}
            ${selectedIds.size ? `<span class="note">Выбрано: ${selectedIds.size}</span>` : ''}
          </div>
          ${selectedIds.size && playlists.length ? `<div class="row wrap" style="gap:6px">
            <select id="collection-batch-playlist-target" class="input" style="max-width:200px">
              ${playlists.map((p) => `<option value="${esc(p.id)}">${esc(p.name)}</option>`).join('')}
            </select>
            <button class="btn small primary" type="button" data-action="collection-batch-add-playlist">В плейлист (${selectedIds.size})</button>
          </div>` : ''}
        </div>`
      : '';

    const favoritesContent = favorites.length
      ? `${batchPlaylistBar}<div class="track-list">${favorites.map((track, i) => trackRowLocal(track, 'favorites', i, '')).join('')}</div>`
      : `<div class="empty"><div class="big">♡</div><div>Все лайкнутые треки автоматически попадают в «♥ Любимые» и синхронизируются между устройствами.</div><button class="btn small" type="button" data-action="nav" data-route="charts">Открыть чарты</button></div>`;

    const playlistsContent = `<form class="row wrap" data-form="collection-create" style="gap:8px">
        <input class="input grow" name="name" type="text" maxlength="60" placeholder="Название нового плейлиста" aria-label="Название плейлиста" required>
        <button class="btn primary small" type="submit">${icon('plus')} Создать</button>
        <button class="btn small" type="button" data-action="collection-import-playlist">↑ Импорт M3U8 / CSV</button>
      </form>
      <input id="playlist-import-picker" type="file" accept=".m3u,.m3u8,.csv,.txt,text/plain,audio/x-mpegurl" hidden>
      <section class="card collection-playlist">
        <div class="row between">
          <div class="grow">
            <h3>♥ Любимые</h3>
            <p class="note">${favorites.length} треков • все лайки синхронизируются автоматически</p>
          </div>
        </div>
        <div class="row wrap" style="margin-top:8px">
          <button class="btn small primary" type="button" data-action="collection-play" data-source="favorites" data-index="0" ${favorites.length ? '' : 'disabled'}>${icon('play')} Слушать</button>
          <button class="btn small" type="button" data-action="collection-tab" data-tab="favorites">Открыть</button>
        </div>
      </section>
      ${playlists.length ? playlists.map((playlist) => `<section class="card collection-playlist">
        <div class="row between">
          <div class="grow">
            <h3>${esc(playlist.name)}</h3>
            <p class="note">${playlist.tracks.length} треков</p>
          </div>
          <button class="icon-btn" type="button" data-action="collection-delete-playlist" data-playlist-id="${esc(playlist.id)}" aria-label="Удалить плейлист">${icon('trash')}</button>
        </div>
        <div class="row wrap" style="margin-top:8px">
          <button class="btn small primary" type="button" data-action="collection-add-current" data-playlist-id="${esc(playlist.id)}">${icon('plus')} Добавить текущий трек</button>
          <button class="btn small" type="button" data-action="collection-play" data-source="playlist" data-playlist-id="${esc(playlist.id)}" data-index="0" ${playlist.tracks.length ? '' : 'disabled'}>${icon('play')} Слушать</button>
          <button class="btn small" type="button" data-action="collection-export-m3u8" data-playlist-id="${esc(playlist.id)}" ${playlist.tracks.length ? '' : 'disabled'}>↓ M3U8</button>
        </div>
        ${playlist.tracks.length ? `<div class="track-list" style="margin-top:10px">${playlist.tracks.map((track, i) => trackRowLocal(track, 'playlist', i, playlist.id)).join('')}</div>` : '<p class="note" style="margin-top:10px">Включите песню и нажмите «Добавить текущий трек».</p>'}
      </section>`).join('') : '<div class="empty"><div class="big">♫</div><div>Создайте первый плейлист. Треки можно добавлять прямо из плеера.</div></div>'}`;

    const historyContent = history.length
      ? `<div class="row between"><p class="note">Последние ${history.length} запусков</p><button class="link-btn" type="button" data-action="collection-clear-history">Очистить</button></div>
         <div class="track-list">${history.map((track, i) => trackRowLocal(track, 'history', i, '')).join('')}</div>`
      : `<div class="empty"><div class="big">◷</div><div>История появится после начала воспроизведения.</div></div>`;

    const localFiles = Array.isArray(VM.state.localAudioFiles) ? VM.state.localAudioFiles : [];
    const storageSummary = (VM.localMedia && typeof VM.localMedia.getStorageSummary === 'function')
      ? VM.localMedia.getStorageSummary(localFiles)
      : { count: localFiles.length, totalBytes: 0, formatted: '0 Б' };
    const localFilesContent = `<div class="stack">
        <div class="row wrap between" style="gap:8px">
          <div class="grow">
            <h3>Файлы на устройстве</h3>
            <p class="note">${localFiles.length} аудиофайлов • ${esc(storageSummary.formatted)} сохранено офлайн</p>
          </div>
          <div class="row wrap" style="gap:6px">
            <button class="btn primary small" type="button" data-action="local-audio-import">${icon('plus')} Добавить файлы</button>
            ${localFiles.length ? `<button class="btn small" type="button" data-action="local-audio-remove-all">Удалить все</button>` : ''}
          </div>
        </div>
        <input id="local-audio-picker" type="file" accept="audio/*,.mp3,.m4a,.aac,.wav,.ogg,.opus,.flac,.aif,.aiff,.webm" multiple hidden>
        ${VM.state.localAudioLoading ? '<div class="spinner"></div>' : ''}
        ${VM.state.localAudioError ? `<div class="alert error">${esc(VM.state.localAudioError)}</div>` : ''}
        ${localFiles.length ? `<div class="track-list">${localFiles.map((track, index) => `<div class="track-row">
          <div class="artwork">${icon('music')}</div>
          <div class="track-meta">
            <div class="track-title">${esc(track.title || 'Без названия')}</div>
            <div class="track-artist">${esc(track.artist || 'Локальный файл')}</div>
            <div class="track-sub">${track.durationMs ? VM.fmtDuration(track.durationMs) : 'Файл хранится на этом устройстве'}</div>
          </div>
          <div class="track-actions">
            <button class="icon-btn" type="button" data-action="export-local-file" data-local-file-id="${esc(track.localFileId || '')}" aria-label="Скачать файл">↓</button>
            <button class="icon-btn" type="button" data-action="local-audio-remove" data-local-file-id="${esc(track.localFileId || '')}" aria-label="Удалить файл">${icon('trash')}</button>
            <button class="play-mini" type="button" data-action="local-audio-play" data-index="${index}" aria-label="Слушать">${icon('play')}</button>
          </div>
        </div>`).join('')}</div>` : `<div class="empty"><div class="big">♫</div><div>Выберите аудиофайлы с устройства. Они сохранятся здесь и будут доступны без интернета.</div></div>`}
        <p class="note">Аудиофайлы остаются в IndexedDB этого браузера и не отправляются в аккаунт или облачную синхронизацию. Очистка данных сайта удалит эту локальную медиатеку.</p>
      </div>`;

    return `<div class="stack collection-screen collection-screen--${esc(preset)}">
      <div class="section-head">
        <div><h1>Моя музыка</h1><p class="note" style="margin-top:4px">Сохранено на этом устройстве</p></div>
        <button class="icon-btn" type="button" data-action="nav" data-route="more" aria-label="Назад">${icon('arrowleft')}</button>
      </div>
      <div class="row wrap between" style="gap:8px">
        <p class="note">${VM.isLoggedIn() ? 'Облачная синхронизация запускается вручную.' : 'Войдите, чтобы подготовить синхронизацию между устройствами.'}</p>
        <div class="row wrap" style="gap:6px">
          <button class="btn small" type="button" data-action="collection-backup-export">↓ Копия JSON</button>
          <button class="btn small" type="button" data-action="collection-backup-import">↑ Восстановить</button>
          <button class="btn small" type="button" data-action="collection-sync" ${VM.state.collectionSyncBusy ? 'disabled' : ''}>
            ${icon('refresh-cw')} ${VM.state.collectionSyncBusy ? 'Синхронизация…' : (VM.isLoggedIn() ? 'Синхронизировать' : 'Войти')}
          </button>
        </div>
      </div>
      <input id="collection-backup-picker" type="file" accept=".json,application/json" hidden>
      <div class="collection-tabs">
        ${tabButton('favorites', 'Избранное', favorites.length + legacyCount)}
        ${tabButton('playlists', 'Плейлисты', playlists.length)}
        ${tabButton('history', 'История', history.length)}
        ${tabButton('local', 'Файлы', localFiles.length)}
      </div>
      ${tab === 'favorites' ? favoritesContent : (tab === 'playlists' ? playlistsContent : (tab === 'history' ? historyContent : localFilesContent))}
      ${tab === 'favorites' && legacyCount ? `<p class="note">Сохранены ${legacyCount} старых отметок избранного. В прежней версии хранились только ID треков, поэтому названия и обложки для них восстановить автоматически нельзя. Новые отметки сохраняются полностью.</p>` : ''}
      <p class="note">Локальная библиотека сохраняется и работает офлайн. Синхронизация доступна вручную для треков с проверенным ID провайдера; аудиофайлы и временные ссылки не загружаются. Локальные аудиофайлы доступны во вкладке «Файлы».</p>
    </div>`;
  };
})();