/* VibeMusic PWA — HTML views (rendered from VM.state / VM.player / VM.profile). */
(() => {
  'use strict';
  const VM = window.VM;
  const esc = VM.esc;
  const icon = VM.icon;

  const views = (VM.views = {});

  function activeProfile() { return VM.profile || null; }

  function avatarHtml(entity, cls = 'friend-avatar') {
    if (!entity) return `<div class="${cls}">${icon('user')}</div>`;
    const url = entity.avatarUrl || '';
    if (/^https?:/i.test(url)) return `<div class="${cls}"><img src="${esc(url)}" alt="" loading="lazy"></div>`;
    const name = (entity.displayName || entity.username || 'V').trim();
    return `<div class="${cls}">${esc(name.slice(0, 1).toUpperCase())}</div>`;
  }
  views.avatarHtml = avatarHtml;

  function artworkHtml(url, cls = 'artwork') {
    if (/^https?:/i.test(url || '')) return `<div class="${cls}"><img src="${esc(url)}" alt="" loading="lazy"></div>`;
    return `<div class="${cls}">${icon('music')}</div>`;
  }

  function renderClickableArtists(rawArtist) {
    const text = String(rawArtist || '');
    const parts = (VM.splitArtists ? VM.splitArtists(text) : []).filter(Boolean);
    if (!parts.length) return esc(text);
    return '<span class="artist-links">' + parts.map((name) =>
      `<button type="button" class="artist-link" data-action="open-artist" data-artist="${esc(name)}">${esc(name)}</button>`
    ).join(', ') + '</span>';
  }
  views.renderClickableArtists = renderClickableArtists;

  function isCurrent(trackId) {
    return !!(VM.player.current && VM.player.current.id === trackId);
  }
  function isPlayingCurrent(trackId) {
    return isCurrent(trackId) && VM.player.playing;
  }

  function isSavedOffline(trackId) {
    if (!trackId) return false;
    const list = (VM.state && Array.isArray(VM.state.localAudioFiles)) ? VM.state.localAudioFiles : [];
    return list.some((f) => f && f.sourceTrackId === trackId);
  }

  function trackRow(t, opts) {
    const cur = isCurrent(t.id);
    const playing = isPlayingCurrent(t.id);
    const shareBtn = opts.shareAction
      ? `<button class="icon-btn" type="button" data-action="${opts.shareAction}" ${opts.shareAttrs || ''} aria-label="Поделиться">${icon('share')}</button>`
      : '';
    const sourceBtn = opts.sourceAction
      ? `<button class="icon-btn" type="button" data-action="${opts.sourceAction}" ${opts.sourceAttrs || ''} aria-label="Открыть источник">${icon('link')}</button>`
      : '';
    const downloadBtn = opts.downloadAction && t.canDownload === true && t.downloadUrl
      ? `<button class="icon-btn" type="button" data-action="${opts.downloadAction}" ${opts.downloadAttrs || ''} aria-label="Скачать">↓</button>`
      : '';
    const savedOffline = opts.offlineAction && isSavedOffline(t.id);
    const offlineBtn = opts.offlineAction && !(opts.downloadAction && t.canDownload === true && t.downloadUrl)
      ? `<button class="icon-btn ${savedOffline ? 'accent' : ''}" type="button" data-action="${opts.offlineAction}" ${opts.offlineAttrs || ''} aria-label="${savedOffline ? 'Сохранено офлайн' : 'Сохранить офлайн'}">${savedOffline ? '✓' : '↓'}</button>`
      : '';
    const queueBtn = opts.queueAction
      ? `<button class="icon-btn" type="button" data-action="${opts.queueAction}" ${opts.queueAttrs || ''} aria-label="В очередь" title="Добавить в очередь">+</button>`
      : '';
    return `<div class="track-row ${cur ? 'playing' : ''}">
      ${opts.rank != null ? `<div class="track-rank">${opts.rank}</div>` : ''}
      ${artworkHtml(t.artworkUrl, 'artwork')}
      <div class="track-meta">
        <div class="track-title">${esc(t.title)}</div>
        <div class="track-artist">${renderClickableArtists(t.artist)}${t.album ? ' • ' + esc(t.album) : ''}</div>
        ${opts.sub ? `<div class="track-sub">${esc(opts.sub)}</div>` : ''}
      </div>
      <div class="track-actions">
        ${queueBtn}
        ${shareBtn}
        ${sourceBtn}
        ${downloadBtn}
        ${offlineBtn}
        <button class="play-mini" type="button" data-action="${opts.playAction}" ${opts.playAttrs || ''} aria-label="${cur && playing ? 'Пауза' : 'Слушать'}">
          ${cur && playing ? icon('pause') : icon('play')}
        </button>
      </div>
    </div>`;
  }

  // ---------- Home ----------
  views.home = () => {
    const s = VM.state;
    const preset = String((s.theme && s.theme.preset) || 'VIBEMUSIC').toUpperCase();
    const presetClass = preset.toLowerCase();
    const config = VM.homeLayout ? VM.homeLayout.getConfig(preset) : {
      headerStyle: 'GREETING', waveStyle: 'GLASS_CARD', shortcutsStyle: 'TILES_2X2',
      cardsStyle: 'STANDARD',
      sectionOrder: ['WAVE', 'SHORTCUTS', 'MIXES', 'RECENT', 'DOWNLOADED', 'ADDED', 'RECOMMENDATIONS', 'CHARTS'],
      hiddenSections: []
    };
    const logged = VM.isLoggedIn();
    const favorites = VM.collection.getFavorites();
    const playlists = VM.collection.getPlaylists();
    const history = VM.collection.getHistory();
    const localFiles = Array.isArray(s.localAudioFiles) ? s.localAudioFiles : [];
    const chartItems = s.charts.items || [];
    const communityItems = (s.community.items || []).slice(0, 3);
    const waveMixes = VM.waveEngine ? VM.waveEngine.getDailyMixes() : [];
    const waveState = VM.waveEngine ? VM.waveEngine.getState() : { filters: { mood: 'any', character: 'mixed', language: 'all' }, seedIds: [], active: false };
    const known = new Set(history.map((track) => track.id));
    favorites.forEach((track) => known.add(track.id));
    const recs = chartItems.map((track, index) => ({ track: track, index: index }))
      .filter((entry) => !known.has(entry.track.id) && !/(rudolph|christmas|jingle bell|silent night|santa|snowing|winter wonderland|frosty the snowman|all i want for christmas)/i.test(String(entry.track.title || '')))
      .slice(0, 10);
    const hour = new Date().getHours();
    const greeting = hour < 12 && hour >= 5 ? 'Доброе утро' : (hour < 18 && hour >= 12 ? 'Добрый день' : (hour < 23 && hour >= 18 ? 'Добрый вечер' : 'Доброй ночи'));
    const wfBars = [34, 62, 48, 86, 54, 72, 40, 92, 66, 50, 78, 44, 64, 88, 52, 38, 70, 56, 82, 46, 60, 36, 74, 58, 90, 42, 68, 50];
    const renderWf = (playedRatio) => wfBars.map((h, i) => '<i style="height:' + h + '%" class="' + (i / wfBars.length <= playedRatio ? 'is-played' : '') + '"></i>').join('');
    const button = (label, action, attrs, cls) => '<button class="' + (cls || 'btn small') + '" type="button" data-action="' + action + '" ' + (attrs || '') + '>' + label + '</button>';
    const section = (id, label, html, cls) => {
      if (config.hiddenSections.includes(id) || (id === 'WAVE' && config.waveStyle === 'HIDDEN') || (id === 'SHORTCUTS' && config.shortcutsStyle === 'HIDDEN')) return '';
      const head = label ? '<div class="section-head"><h2>' + label + '</h2></div>' : '';
      return '<section class="home-section ' + cls + '" data-home-section="' + id + '">' + head + html + '</section>';
    };
    const renderCarousel = (items, playAction, attrsBuilder) => '<div class="home-carousel home-carousel--' + String(config.cardsStyle).toLowerCase() + '">' +
      items.map((track, idx) => {
        const art = /^https?:/i.test(track.artworkUrl || '')
          ? '<img src="' + esc(track.artworkUrl) + '" alt="" loading="lazy">'
          : '<span class="home-art-fallback">' + icon('music') + '</span>';
        return '<button class="home-shelf-card" type="button" data-action="' + playAction + '" ' + attrsBuilder(track, idx) + '>' +
          '<div class="home-shelf-art">' + art + '<span class="home-shelf-play">' + icon('play') + '</span></div>' +
          '<strong class="ellipsis">' + esc(track.title || 'Без названия') + '</strong>' +
          '<small class="ellipsis">' + esc(track.artist || 'Неизвестен') + '</small></button>';
      }).join('') + '</div>';

    // Header
    let header = '';
    if (config.headerStyle === 'SPOTIFY_PILLS') {
      header = '<div class="home-header home-header--spotify"><div class="home-pill-row">' +
        button('Все', 'home-open-collection', 'data-tab="favorites"', 'home-pill active') +
        button('Музыка', 'home-open-collection', 'data-tab="playlists"', 'home-pill') +
        button('Волна', 'wave-start', '', 'home-pill') +
        button('Офлайн', 'home-open-collection', 'data-tab="local"', 'home-pill') +
        '</div></div>';
    } else if (config.headerStyle === 'APPLE_EDITORIAL') {
      header = '<div class="home-header home-header--apple"><h1>Слушать сейчас</h1><div class="home-thin-divider"></div></div>';
    } else if (config.headerStyle === 'SOUNDCLOUD_TABS') {
      header = '<div class="home-header home-header--soundcloud"><h1>Главная</h1><div class="home-soundcloud-tabs">' +
        button('Лента', 'nav', 'data-route="home"', 'home-sc-tab active') +
        button('В тренде', 'nav', 'data-route="charts"', 'home-sc-tab') +
        button('Волна', 'wave-start', '', 'home-sc-tab') +
        button('Офлайн', 'home-open-collection', 'data-tab="local"', 'home-sc-tab') +
        '</div></div>';
    } else if (config.headerStyle === 'YANDEX_MINIMAL') {
      header = '<div class="home-header home-header--yandex"><h1>Главная</h1></div>';
    } else if (config.headerStyle === 'MINIMAL') {
      header = '<div class="home-header home-header--minimal"><h1>Главная</h1></div>';
    } else {
      header = '<div class="home-header home-header--vibe"><h1>' + greeting + '</h1>' +
        '<p class="home-status-line"><i class="home-dot ' + (s.online ? 'is-online' : '') + '"></i>' +
        (s.online ? 'Онлайн • ' + chartItems.length + ' треков в чартах' : 'Офлайн • ' + localFiles.length + ' локальных') + '</p></div>';
    }

    // Unified Wave Hero with real infinite VM.waveEngine controls
    const moods = (VM.waveEngine && VM.MOODS) ? VM.MOODS : { any: { label: 'Любое' }, energetic: { label: 'Бодрое' }, calm: { label: 'Спокойное' }, gym: { label: 'Для зала' } };
    const chars = (VM.waveEngine && VM.CHARACTERS) ? VM.CHARACTERS : { mixed: 'Микс' };
    const langs = (VM.waveEngine && VM.LANGUAGES) ? VM.LANGUAGES : { all: 'Все языки' };
    const waveSubtitle = (moods[waveState.filters.mood] ? moods[waveState.filters.mood].label : 'Любое') + ' • ' +
      (chars[waveState.filters.character] || 'Микс') + ' • ' + (langs[waveState.filters.language] || 'Все языки');
    const waveTuneDrawer = '<details class="home-wave-tune"><summary>' + icon('sliders') + ' Настроить волну</summary>' +
      '<div class="home-wave-tune-body"><div class="wave-filters">' +
      '<label>Настроение<select class="input" data-wave-filter="mood">' + Object.keys(moods).map((k) => '<option value="' + k + '"' + (waveState.filters.mood === k ? ' selected' : '') + '>' + esc(moods[k].label) + '</option>').join('') + '</select></label>' +
      '<label>Характер<select class="input" data-wave-filter="character">' + Object.keys(chars).map((k) => '<option value="' + k + '"' + (waveState.filters.character === k ? ' selected' : '') + '>' + esc(chars[k]) + '</option>').join('') + '</select></label>' +
      '<label>Язык<select class="input" data-wave-filter="language">' + Object.keys(langs).map((k) => '<option value="' + k + '"' + (waveState.filters.language === k ? ' selected' : '') + '>' + esc(langs[k]) + '</option>').join('') + '</select></label>' +
      '</div>' +
      (waveState.active ? '<button class="btn small" type="button" data-action="wave-dislike-current">Не предлагать текущий трек</button>' : '') +
      '</div></details>';
    const moodQuickRow = '<div class="home-mood-chips">' +
      ['energetic', 'calm', 'gym'].filter((k) => moods[k]).map((k) => button(esc(moods[k].label), 'wave-mood-quick', 'data-mood="' + k + '"', 'home-mood-chip' + (waveState.filters.mood === k ? ' active' : ''))).join('') +
      '</div>';

    let wave = '';
    if (config.waveStyle === 'YANDEX_HERO') {
      wave = '<div class="home-wave-hero home-wave-hero--yandex"><div class="home-wave-glow"></div>' +
        '<div class="home-wave-kicker">БЕСКОНЕЧНЫЙ ПОТОК</div>' +
        '<h3>Моя волна</h3><p class="home-wave-sub">' + esc(waveSubtitle) + '</p>' +
        '<button class="home-wave-orb-btn" type="button" data-action="wave-start" aria-label="Запустить волну"><span>' + icon('play') + '</span></button>' +
        moodQuickRow + waveTuneDrawer + '</div>';
    } else if (config.waveStyle === 'DEEZER_FLOW') {
      wave = '<div class="home-wave-hero home-wave-hero--flow"><div class="home-wave-glow"></div>' +
        '<div class="home-flow-row"><button class="home-flow-ring" type="button" data-action="wave-start" aria-label="Запустить Flow">' + icon('play') + '</button>' +
        '<div class="grow"><div class="home-wave-kicker">FLOW</div><h3>Моя волна</h3><p class="home-wave-sub">' + esc(waveSubtitle) + '</p></div></div>' +
        moodQuickRow + waveTuneDrawer + '</div>';
    } else if (config.waveStyle === 'COMPACT_BAR') {
      wave = '<div class="home-wave-compact-wrap"><div class="home-wave-compact">' +
        '<button class="home-wave-compact-play" type="button" data-action="wave-start" aria-label="Запустить волну">' + icon('play') + '</button>' +
        '<div class="grow" data-action="wave-start"><strong>Моя волна</strong><small>' + esc(waveSubtitle) + '</small></div>' +
        '<button class="home-circle-btn" type="button" data-action="open-wrapped" aria-label="Статистика">' + icon('charts') + '</button></div>' +
        waveTuneDrawer + '</div>';
    } else if (config.waveStyle !== 'HIDDEN') {
      wave = '<div class="home-wave-card home-wave-card--glass"><div class="home-wave-glow"></div>' +
        '<div class="home-wave-row"><div class="grow">' +
        '<div class="home-wave-kicker">ПОТОК ПОД ВКУС</div><h3>Моя волна</h3><p class="home-wave-sub">' + esc(waveSubtitle) + '</p></div>' +
        '<div class="home-wave-btns">' +
        '<button class="home-circle-btn" type="button" data-action="open-wrapped" aria-label="Статистика">' + icon('charts') + '</button>' +
        '<button class="home-wave-play" type="button" data-action="wave-start" aria-label="Запустить волну">' + icon('play') + '</button>' +
        '</div></div>' + waveTuneDrawer + '</div>';
    }

    // Shortcuts matching Android 1-to-1
    const sourcePool = history.concat(chartItems).slice(0, 6);
    let shortcuts = '';
    if (config.shortcutsStyle === 'SPOTIFY_GRID_2X3') {
      const slots = [{ kind: 'fav' }].concat(sourcePool.slice(0, 5).map((t, idx) => ({ kind: 'track', t, idx })));
      shortcuts = '<div class="home-spotify-grid">' + slots.map((slot) => {
        if (slot.kind === 'fav') {
          return '<button class="home-sp-tile" type="button" data-action="home-open-collection" data-tab="favorites">' +
            '<span class="home-sp-art is-fav">' + icon('heart') + '</span><strong class="clamp2">Любимые треки</strong></button>';
        }
        const art = /^https?:/i.test(slot.t.artworkUrl || '')
          ? '<img src="' + esc(slot.t.artworkUrl) + '" alt="" loading="lazy">' : icon('music');
        const fromHistory = slot.idx < history.length;
        const act = fromHistory ? 'collection-play' : 'play-chart';
        const attrs = fromHistory ? 'data-source="history" data-index="' + slot.idx + '"' : 'data-index="' + (slot.idx - history.length) + '"';
        return '<button class="home-sp-tile" type="button" data-action="' + act + '" ' + attrs + '>' +
          '<span class="home-sp-art">' + art + '</span><strong class="clamp2">' + esc(slot.t.title || 'Трек') + '</strong></button>';
      }).join('') + '</div>';
    } else if (config.shortcutsStyle === 'SOUNDCLOUD_FEED') {
      const feed = sourcePool.slice(0, 3);
      shortcuts = feed.length ? '<div class="home-sc-feed">' + feed.map((t, idx) => {
        const art = /^https?:/i.test(t.artworkUrl || '') ? '<img src="' + esc(t.artworkUrl) + '" alt="" loading="lazy">' : icon('music');
        const fromHistory = idx < history.length;
        const act = fromHistory ? 'collection-play' : 'play-chart';
        const attrs = fromHistory ? 'data-source="history" data-index="' + idx + '"' : 'data-index="' + (idx - history.length) + '"';
        return '<button class="home-sc-card" type="button" data-action="' + act + '" ' + attrs + '>' +
          '<div class="home-sc-top"><span class="home-sc-art">' + art + '</span>' +
          '<span class="home-sc-meta"><small class="ellipsis">' + esc(t.artist || '') + '</small><strong class="ellipsis">' + esc(t.title || '') + '</strong></span>' +
          '<span class="home-sc-play">' + icon('play') + '</span></div>' +
          '<span class="home-sc-wave" aria-hidden="true">' + renderWf(0.22 + (idx * 0.14)) + '</span></button>';
      }).join('') + '</div>' : '';
    } else if (config.shortcutsStyle === 'PILL_STRIP') {
      shortcuts = '<div class="home-shortcut-pills">' +
        button(icon('heart') + ' Любимые (' + favorites.length + ')', 'home-open-collection', 'data-tab="favorites"', 'home-shortcut-pill') +
        button(icon('install') + ' Офлайн (' + localFiles.length + ')', 'home-open-collection', 'data-tab="local"', 'home-shortcut-pill') +
        button(icon('charts') + ' Wrapped', 'open-wrapped', '', 'home-shortcut-pill') +
        button(icon('sliders') + ' Эмбиент', 'open-ambient', '', 'home-shortcut-pill') + '</div>';
    } else if (config.shortcutsStyle !== 'HIDDEN') {
      shortcuts = '<div class="home-lush-grid">' +
        '<button class="home-lush-tile is-fav" type="button" data-action="home-open-collection" data-tab="favorites"><span class="home-lush-ic">' + icon('heart') + '</span><span><strong>Любимые</strong><small>' + favorites.length + ' треков</small></span></button>' +
        '<button class="home-lush-tile is-dl" type="button" data-action="home-open-collection" data-tab="local"><span class="home-lush-ic">' + icon('install') + '</span><span><strong>Офлайн</strong><small>' + localFiles.length + ' файлов</small></span></button>' +
        '<button class="home-lush-tile is-hist" type="button" data-action="open-wrapped"><span class="home-lush-ic">' + icon('charts') + '</span><span><strong>Wrapped</strong><small>Ваша статистика</small></span></button>' +
        '<button class="home-lush-tile is-amb" type="button" data-action="open-ambient"><span class="home-lush-ic">' + icon('sliders') + '</span><span><strong>Эмбиент</strong><small>Дождь, камин, фон</small></span></button>' +
        '</div>';
    }

    // Mixes driven by real VM.waveEngine.getDailyMixes() or playlists
    const mixesTitle = config.cardsStyle === 'APPLE_SHOWCASE' ? 'Топ-подборки для вас' : 'Миксы дня';
    const mixCards = waveMixes.length
      ? waveMixes.map((mix) => {
        const firstArt = mix.tracks.find((t) => /^https?:/i.test(t.artworkUrl || ''));
        const art = firstArt ? '<img src="' + esc(firstArt.artworkUrl) + '" alt="" loading="lazy">' : icon('music');
        return '<button class="home-mix-card" type="button" data-action="wave-play-mix" data-mix-id="' + esc(mix.id) + '" style="--mix-accent:' + esc(mix.accent || '#1ed760') + '">' +
          '<span class="home-mix-art">' + art + '<span class="home-mix-play">' + icon('play') + '</span></span>' +
          '<span class="home-mix-meta"><strong class="ellipsis">' + esc(mix.title) + '</strong><small class="ellipsis">' + esc(mix.subtitle) + '</small></span></button>';
      }).join('')
      : playlists.slice(0, 4).map((p) => {
        const firstArt = (p.tracks || []).find((t) => /^https?:/i.test(t.artworkUrl || ''));
        const art = firstArt ? '<img src="' + esc(firstArt.artworkUrl) + '" alt="" loading="lazy">' : icon('music');
        return '<button class="home-mix-card" type="button" data-action="collection-play" data-source="playlist" data-playlist-id="' + esc(p.id) + '" data-index="0">' +
          '<span class="home-mix-art">' + art + '<span class="home-mix-play">' + icon('play') + '</span></span>' +
          '<span class="home-mix-meta"><strong class="ellipsis">' + esc(p.name) + '</strong><small>' + p.tracks.length + ' треков</small></span></button>';
      }).join('');
    const mixes = mixCards
      ? '<div class="home-mix-shelf home-mix-shelf--' + String(config.cardsStyle).toLowerCase() + '">' + mixCards + '</div>'
      : '<div class="home-empty-card"><span>' + icon('music') + '</span><div><strong>Создайте первый микс</strong><p>Послушайте пару треков или добавьте в избранное.</p></div>' + button('Открыть чарты', 'nav', 'data-route="charts"', 'btn small') + '</div>';

    const recent = history.length
      ? renderCarousel(history.slice(0, 12), 'collection-play', (t, i) => 'data-source="history" data-index="' + i + '"')
      : '<div class="home-empty-card"><span>' + icon('music') + '</span><div><strong>Здесь появятся ваши треки</strong><p>Включите любую песню из чартов или поиска.</p></div></div>';
    const downloaded = localFiles.length
      ? '<div class="home-count-card"><div><strong>' + localFiles.length + '</strong><span>треков без интернета</span></div>' + button('Открыть', 'home-open-collection', 'data-tab="local"', 'btn small') + '</div>'
      : '<div class="home-count-card"><div><strong>0</strong><span>локальных аудиофайлов</span></div>' + button('Добавить', 'home-open-collection', 'data-tab="local"', 'btn small') + '</div>';
    const added = localFiles.length
      ? '<div class="track-list home-track-list">' + localFiles.slice(0, 4).map((track, index) => '<div class="track-row"><div class="artwork">' + icon('music') + '</div><div class="track-meta"><div class="track-title">' + esc(track.title || 'Без названия') + '</div><div class="track-artist">' + esc(track.artist || 'Файл на устройстве') + '</div></div><div class="track-actions"><button class="play-mini" type="button" data-action="local-audio-play" data-index="' + index + '" aria-label="Слушать">' + icon('play') + '</button></div></div>').join('') + '</div>'
      : '';
    const recommendationHtml = recs.length
      ? renderCarousel(recs.map((e) => e.track), 'play-chart', (t, i) => 'data-index="' + recs[i].index + '"')
      : '';
    const chartList = s.charts.loading && !chartItems.length ? '<div class="spinner"></div>'
      : (s.charts.error && !chartItems.length ? '<div class="alert error">' + esc(s.charts.error) + ' ' + button('Повторить', 'refresh-charts', '', 'link-btn') + '</div>'
      : (chartItems.length ? '<div class="track-list home-track-list">' + chartItems.slice(0, 10).map((track, index) => trackRow(track, { rank: track.rank || index + 1, playAction: 'play-chart', playAttrs: 'data-index="' + index + '"' })).join('') + '</div>'
      : '<div class="empty"><div class="big">🎧</div><div>Чарты загрузятся при подключении к сети.</div></div>'));

    const sections = {
      WAVE: () => section('WAVE', '', wave, 'home-section--wave'),
      SHORTCUTS: () => section('SHORTCUTS', '', shortcuts, 'home-section--shortcuts'),
      MIXES: () => section('MIXES', mixesTitle, mixes, 'home-section--mixes'),
      RECENT: () => history.length ? section('RECENT', 'Недавно слушали', recent, 'home-section--recent') : '',
      DOWNLOADED: () => section('DOWNLOADED', 'Офлайн-музыка', downloaded, 'home-section--downloaded'),
      ADDED: () => added ? section('ADDED', 'Добавленные файлы', added, 'home-section--added') : '',
      RECOMMENDATIONS: () => recommendationHtml ? section('RECOMMENDATIONS', 'Новое по вкусу', recommendationHtml, 'home-section--recommendations') : '',
      CHARTS: () => section('CHARTS', 'Чарты мира и РФ' + (s.charts.region !== 'Мир' ? ' • ' + esc(s.charts.region) : ''),
        '<div class="home-chart-actions">' + button(icon('play') + ' Слушать всё', 'play-chart-all', '', 'btn primary small') +
        button('Все 50', 'nav', 'data-route="charts"', 'btn small ghost') + '</div>' + chartList, 'home-section--charts')
    };
    const ordered = config.sectionOrder.map((id) => sections[id] ? sections[id]() : '').join('');
    const community = communityItems.length
      ? '<div class="track-list">' + communityItems.map((track) => '<div class="track-row">' + artworkHtml(track.coverUrl, 'artwork') +
        '<div class="track-meta"><div class="track-title">' + esc(track.title) + '</div><div class="track-artist">' + esc(track.artist) +
        (track.artistVerified ? ' • ✔' : '') + '</div><div class="track-sub">' + esc(track.genre || 'Общий чарт') +
        '</div></div><div class="track-actions"><button class="play-mini" type="button" data-action="play-community" data-id="' + esc(track.id) +
        '" aria-label="Слушать">' + (isPlayingCurrent('community:' + track.id) ? icon('pause') : icon('play')) + '</button></div></div>').join('') + '</div>'
      : '';

    return '<div class="stack home-screen home-screen--' + presetClass + ' home-cards--' + String(config.cardsStyle).toLowerCase() + '">' +
      header + ordered +
      (community ? '<section class="home-section home-extra-section"><div class="section-head"><h2>Выложенные здесь</h2>' + button('Все', 'nav', 'data-route="community"', 'btn small ghost') + '</div>' + community + '</section>' : '') +
      '</div>';
  };


  // ---------- Charts ----------
  views.charts = () => {
    const s = VM.state.charts;
    const rows = s.items.map((t, i) => trackRow(t, {
      rank: t.rank || (i + 1), playAction: 'play-chart', playAttrs: `data-index="${i}"`,
      queueAction: 'queue-chart', queueAttrs: `data-index="${i}"`,
      shareAction: 'share-chart', shareAttrs: `data-index="${i}"`,
      sourceAction: 'open-chart-source', sourceAttrs: `data-index="${i}"`,
      offlineAction: 'save-offline-chart', offlineAttrs: `data-index="${i}"`,
      sub: t.source + (t.sourceCount > 1 ? ' • ' + t.sourceCount + ' источника' : '') + (t.isPreview ? ' • превью 30 сек' : ''),
    })).join('');
    return `
      <div class="stack">
        <div class="section-head">
          <div>
            <h1>Чарты</h1>
            <p class="note" style="margin-top:3px">Выбирай площадку и регион. «Все площадки» объединяет позиции из нескольких рейтингов.</p>
          </div>
        </div>
        <div class="chips">
          ${(VM.CHART_PLATFORMS || []).map((p) => `<button class="chip ${s.platform === p.id ? 'active' : ''}" type="button" data-action="chart-platform" data-platform="${p.id}">${esc(p.label)}</button>`).join('')}
        </div>
        <div class="chips">
          ${VM.REGIONS.map((r) => `<button class="chip ${s.region === r.label ? 'active' : ''}" type="button" data-action="chart-region" data-region="${esc(r.label)}">${esc(r.label)}</button>`).join('')}
        </div>
        <div class="row wrap">
          <button class="btn primary small" type="button" data-action="play-chart-all">${icon('play')} Слушать доступные</button>
          <button class="btn small" type="button" data-action="refresh-charts">${icon('refresh')} Обновить</button>
          <span class="badge">${esc(s.region)} • ${s.items.length} треков</span>
        </div>
        ${s.loading && !s.items.length ? '<div class="spinner"></div>' : ''}
        ${s.error ? `<div class="alert error">${esc(s.error)} <button class="link-btn" type="button" data-action="refresh-charts">Повторить</button></div>` : ''}
        ${!s.loading && !s.error && !s.items.length ? '<div class="empty"><div class="big">📊</div><div>Чарт пуст</div></div>' : ''}
        ${rows ? `<div class="track-list">${rows}</div>` : ''}
      </div>`;
  };

  // ---------- Search ----------
  views.searchResults = () => {
    const s = VM.state.search;
    if (s.loading) return '<div class="spinner"></div>';
    if (s.error) return `<div class="alert error">${esc(s.error)}</div>`;
    if (!s.searched) {
      return `<div class="empty"><div class="big">🔎</div><div>Введите название трека или артиста.<br><span class="tiny">Поиск по YouTube, SoundCloud и iTunes.</span></div></div>`;
    }
    if (!s.items.length) {
      const issues = (s.providers || []).filter((p) => p.error).map((p) => esc(p.id) + ': ' + esc(p.error)).join(' • ');
      return '<div class="empty"><div class="big">🎵</div><div>Ничего не найдено. Попробуйте изменить запрос или выбрать другой источник.</div>' +
        (issues ? `<p class="note">${issues}</p>` : '') + '</div>';
    }
    const rows = s.items.map((t, i) => trackRow(t, {
      playAction: 'play-search', playAttrs: `data-index="${i}"`,
      queueAction: 'queue-search', queueAttrs: `data-index="${i}"`,
      shareAction: 'share-search', shareAttrs: `data-index="${i}"`,
      sourceAction: 'open-search-source', sourceAttrs: `data-index="${i}"`,
      downloadAction: 'download-search', downloadAttrs: `data-index="${i}"`,
      offlineAction: 'save-offline-search', offlineAttrs: `data-index="${i}"`,
      sub: t.source + (t.album ? ' • ' + t.album : '') + (t.isPreview ? ' • превью' : ''),
    })).join('');
    const issues = (s.providers || []).filter((p) => p.error);
    return `
      <div class="section-head">
        <h2>Найдено: ${s.items.length}</h2>
        <button class="btn small primary" type="button" data-action="play-search-all">${icon('play')} Слушать доступные</button>
      </div>
      ${issues.length ? `<p class="note">Некоторые источники не ответили: ${issues.map((p) => esc(p.id)).join(', ')}.</p>` : ''}
      <div class="track-list">${rows}</div>`;
  };

  views.recentSearchChips = () => {
    const list = Array.isArray(VM.state.recentSearches) ? VM.state.recentSearches.slice(0, 8) : [];
    if (!list.length) return '';
    return `
      <div class="row wrap" style="gap:6px;margin-top:8px;align-items:center">
        <span class="tiny muted">Недавние:</span>
        ${list.map((q) => `<button class="chip" type="button" data-action="search-history-pick" data-query="${esc(q)}">${esc(q)}</button>`).join('')}
        <button class="link-btn tiny" type="button" data-action="search-history-clear">Очистить</button>
      </div>`;
  };

  views.search = () => {
    const s = VM.state.search;
    const activeProvider = VM.normalizeSearchProvider ? VM.normalizeSearchProvider(s.provider) : s.provider;
    const providerStatus = (s.providers || []).map((p) => {
      const label = (VM.SEARCH_PROVIDERS || []).find((x) => x.id === p.id)?.label || p.id;
      return `<span class="search-source ${p.error ? 'is-error' : 'is-ok'}"><i></i>${esc(label)} ${p.error ? '· недоступен' : '· ' + Number(p.count || 0)}</span>`;
    }).join('');
    return `
      <div class="stack search-page">
        <section class="hero search-hero">
          <div class="search-kicker">${icon('sparkles')} VIBEMUSIC DISCOVERY</div>
          <h1>Найди свою музыку</h1>
          <p>Ищи треки сразу на нескольких площадках, слушай доступные версии и сохраняй музыку, которую разрешено скачивать.</p>
          <form class="search-form" data-form="search-form" autocomplete="off">
            <label class="search-input-wrap">
              ${icon('search')}
              <input class="input" id="search-input" name="q" type="search" enterkeyhint="search"
                value="${esc(s.query)}" placeholder="Название трека или исполнитель…" aria-label="Поиск музыки">
            </label>
            <button class="btn primary search-submit" type="submit">${icon('search')} Найти</button>
          </form>
          <div class="search-provider-chips">
            ${(VM.SEARCH_PROVIDERS || []).map((p) => `<button class="chip ${activeProvider === p.id ? 'active' : ''}" type="button" data-action="search-provider" data-provider="${p.id}">${esc(p.label)}</button>`).join('')}
          </div>
          <div id="recent-search-chips">${views.recentSearchChips()}</div>
          <div class="search-source-legend">
            <span>SoundCloud — полные потоки, когда доступны</span>
            <span>YouTube — официальный плеер</span>
            <span>iTunes — только 30-секундные превью</span>
          </div>
        </section>
        ${providerStatus ? `<div class="search-source-status">${providerStatus}</div>` : ''}
        <div id="search-results">${views.searchResults()}</div>
      </div>`;
  };

  // ---------- Community ----------
  views.community = () => {
    const s = VM.state.community;
    const logged = VM.isLoggedIn();
    const myId = VM.session ? VM.session.userId : '';
    const items = s.items.map((t) => {
      const trackId = 'community:' + t.id;
      const playing = isPlayingCurrent(trackId);
      const mine = logged && t.uploaderId === myId;
      return `<article class="card" style="display:flex;flex-direction:column;gap:10px">
        <div class="row" style="align-items:flex-start">
          ${artworkHtml(t.coverUrl, 'artwork lg')}
          <div class="grow">
            <div class="row wrap" style="gap:6px">
              <h3 style="flex:1;min-width:140px">${esc(t.title)}</h3>
              ${t.artistVerified ? '<span class="badge">✔ Подтверждён</span>' : ''}
              <span class="badge blue">${esc(t.genre || 'Независимый')}</span>
            </div>
            <div class="track-artist" style="font-size:0.82rem;margin-top:3px">${esc(t.artist)}</div>
            <div class="track-sub">Автор: ${esc(t.uploaderPublicId || 'VibeMusic')}${t.uploaderPublicId ? ' • ' + esc(t.uploaderPublicId) : ''}${t.durationMs ? ' • ' + VM.fmtDuration(t.durationMs) : ''}</div>
          </div>
          <button class="play-mini" type="button" data-action="play-community" data-id="${esc(t.id)}" aria-label="Слушать">${playing ? icon('pause') : icon('play')}</button>
        </div>
        ${t.description ? `<p class="note" style="color:color-mix(in srgb, var(--text) 82%, transparent)">${esc(t.description)}</p>` : ''}
        <div class="row wrap" style="gap:6px">
          ${t.socialLink ? `<button class="btn small" type="button" data-action="open-link" data-url="${esc(t.socialLink)}">${icon('link')} Соцсеть автора</button>` : ''}
          <button class="btn small" type="button" data-action="save-offline-community" data-id="${esc(t.id)}">${isSavedOffline(trackId) ? '✓ Офлайн' : '↓ Офлайн'}</button>
          <button class="btn small" type="button" data-action="share-community" data-id="${esc(t.id)}">${icon('share')} Поделиться</button>
          ${logged && !mine ? `<button class="btn small danger" type="button" data-action="report-community" data-id="${esc(t.id)}">${icon('info')} Пожаловаться</button>` : ''}
          <span class="tiny muted" style="margin-left:auto">▶ ${esc(t.plays)} • ♥ ${esc(t.likes)}</span>
        </div>
      </article>`;
    }).join('');

    return `
      <div class="stack">
        <div class="section-head">
          <div>
            <h1>Выложенные здесь</h1>
            <p class="note" style="margin-top:3px">Общий чарт независимых авторов VibeMusic: полные треки, защита от фейков и жалобы.</p>
          </div>
        </div>
        <div class="row wrap">
          <button class="btn primary small" type="button" data-action="open-publish">${icon('upload')} Выложить трек</button>
          <button class="btn small" type="button" data-action="refresh-community">${icon('refresh')} Обновить</button>
          ${!logged ? '<span class="badge warn">Войдите, чтобы выложить трек</span>' : ''}
        </div>
        <div class="alert info">Авторство проверяется автоматически: имена популярных артистов защищены, а при 3 жалобах трек скрывается на модерацию. Новые публикации попадают на проверку.</div>
        ${s.loading && !s.items.length ? '<div class="spinner"></div>' : ''}
        ${s.error ? `<div class="alert error">${esc(s.error)} <button class="link-btn" type="button" data-action="refresh-community">Повторить</button></div>` : ''}
        ${!s.loading && !s.error && !s.items.length ? `<div class="empty"><div class="big">🎼</div><div>Пока нет одобренных треков.<br>Выложите свой трек — он появится после модерации.</div><button class="btn primary small" type="button" data-action="open-publish">Выложить трек</button></div>` : ''}
        ${items ? `<div class="stack">${items}</div>` : ''}
      </div>`;
  };

  // ---------- Social ----------
  function findRelation(peerId) {
    const item = (VM.state.social.items || []).find((x) => x.peer.id === peerId);
    return item ? item.status : null;
  }
  views.peopleResults = () => {
    const s = VM.state.social;
    if (s.searching) return '<div class="spinner"></div>';
    if (s.error) return `<div class="alert error">${esc(s.error)}</div>`;
    if (!s.searched) return '';
    if (!s.results.length) return '<p class="note">Пользователи не найдены. Проверьте ID или логин.</p>';
    return `<div class="stack" style="gap:7px">${s.results.map((p) => {
      const rel = findRelation(p.id);
      let btn = `<button class="btn small primary" type="button" data-action="add-friend" data-id="${esc(p.id)}">${icon('plus')} Добавить</button>`;
      if (rel === 'ACCEPTED') btn = `<button class="btn small" type="button" data-action="open-chat" data-id="${esc(p.id)}">${icon('friends')} Чат</button>`;
      else if (rel === 'OUTGOING') btn = '<button class="btn small" type="button" disabled>Запрос отправлен</button>';
      else if (rel === 'INCOMING') btn = `<button class="btn small primary" type="button" data-action="accept-friend" data-id="${esc(p.id)}">${icon('check')} Принять</button>`;
      return `<div class="friend-row">
        ${avatarHtml(p)}
        <div class="grow">
          <div class="track-title">${esc(p.displayName)}${p.verifiedArtistName ? ' <span class="badge">✔ ' + esc(p.verifiedArtistName) + '</span>' : ''}</div>
          <div class="track-artist">@${esc(p.username)}${p.publicId ? ' • ' + esc(p.publicId) : ''}</div>
        </div>
        ${btn}
      </div>`;
    }).join('')}</div>`;
  };

  views.social = () => {
    const s = VM.state.social;
    const logged = VM.isLoggedIn();
    if (!logged) {
      return `<div class="stack">
        <section class="hero">
          <h1>Друзья и чат</h1>
          <p>Войдите в аккаунт VibeMusic, чтобы находить друзей по ID <b>VM-XXXXXX</b>, @логину или визитке <b>VMU:</b>, делиться треками и делиться оформлением плеера в чате.</p>
          <div class="hero-actions">
            <button class="btn primary" type="button" data-action="open-auth" data-mode="login">Войти</button>
            <button class="btn" type="button" data-action="open-auth" data-mode="register">Регистрация</button>
          </div>
        </section>
        <section class="card">
          <h3>Как это работает</h3>
          <ul class="note" style="margin:8px 0 0;padding-left:18px;line-height:1.7">
            <li>Вход по email и паролю с обязательным кодом 2FA на почту.</li>
            <li>У каждого профиля есть уникальный публичный ID вида <b>VM-XXXXXX</b>.</li>
            <li>В чате можно отправить текст, трек (с кнопкой «Слушать») и тему (с кнопкой «Применить в 1 клик»).</li>
          </ul>
        </section>
      </div>`;
    }
    const p = activeProfile();
    const incoming = s.items.filter((x) => x.status === 'INCOMING');
    const outgoing = s.items.filter((x) => x.status === 'OUTGOING');
    const friends = s.items.filter((x) => x.status === 'ACCEPTED');

    const friendRow = (item, incomingRow) => `<div class="friend-row">
      ${avatarHtml(item.peer)}
      <div class="grow">
        <div class="track-title">${esc(item.peer.displayName)}${item.peer.verifiedArtistName ? ' <span class="badge">✔ ' + esc(item.peer.verifiedArtistName) + '</span>' : ''}</div>
        <div class="track-artist">@${esc(item.peer.username)} • ${esc(item.peer.publicId || 'VM-...')}</div>
        ${item.peer.nowPlayingTitle ? `<div class="track-sub">▶ ${esc(item.peer.nowPlayingTitle)}${item.peer.nowPlayingArtist ? ' — ' + esc(item.peer.nowPlayingArtist) : ''}</div>` : ''}
      </div>
      ${incomingRow
        ? `<button class="btn small primary" type="button" data-action="accept-friend" data-id="${esc(item.peer.id)}">${icon('check')}</button>
           <button class="btn small danger" type="button" data-action="remove-friend" data-id="${esc(item.peer.id)}" aria-label="Отклонить">${icon('close')}</button>`
        : `<button class="btn small primary" type="button" data-action="open-chat" data-id="${esc(item.peer.id)}">${icon('send')} Чат</button>
           <button class="icon-btn" type="button" data-action="remove-friend" data-id="${esc(item.peer.id)}" aria-label="Удалить друга">${icon('trash')}</button>`}
    </div>`;

    return `<div class="stack">
      <div class="card" style="display:flex;gap:12px;align-items:center">
        ${avatarHtml(p)}
        <div class="grow">
          <div class="row wrap" style="gap:6px">
            <h3>${esc(p.displayName)}</h3>
            ${p.role === 'verified_artist' ? `<span class="badge">✔ ${esc(p.verifiedArtistName || 'Артист')}</span>` : ''}
          </div>
          <div class="track-artist">@${esc(p.username)} • <b>${esc(p.publicId || 'VM-...')}</b></div>
        </div>
        <div class="row" style="gap:4px">
          <button class="icon-btn" type="button" data-action="copy-text" data-text="${esc(p.publicId || '')}" aria-label="Копировать ID">${icon('copy')}</button>
          <button class="icon-btn" type="button" data-action="copy-vmu" aria-label="Копировать визитку VMU">${icon('share')}</button>
          <button class="icon-btn" type="button" data-action="refresh-social" aria-label="Обновить">${icon('refresh')}</button>
        </div>
      </div>

      <section class="card">
        <h3>Найти друзей</h3>
        <p class="note" style="margin:5px 0 9px">Поиск по ID <b>VM-XXXXXX</b>, @логину, имени или вставьте визитку <b>VMU:</b></p>
        <form class="row" data-form="people-search" autocomplete="off">
          <input class="input" name="q" type="search" value="${esc(s.query)}" placeholder="VM-XXXXXX, @username или VMU:…" aria-label="Найти пользователя">
          <button class="btn primary" type="submit">${icon('search')}</button>
        </form>
        <div id="people-results" style="margin-top:10px">${views.peopleResults()}</div>
      </section>

      ${incoming.length ? `<section>
        <div class="section-head"><h2>Входящие заявки <span class="badge">${incoming.length}</span></h2></div>
        <div class="stack" style="gap:7px">${incoming.map((x) => friendRow(x, true)).join('')}</div>
      </section>` : ''}

      ${outgoing.length ? `<section>
        <div class="section-head"><h2>Исходящие заявки</h2></div>
        <div class="stack" style="gap:7px">${outgoing.map((x) => friendRow(x, false)).join('')}</div>
      </section>` : ''}

      <section>
        <div class="section-head">
          <h2>Мои друзья ${friends.length ? `<span class="badge">${friends.length}</span>` : ''}</h2>
          <span class="tiny muted">Ваш ID: ${esc(p.publicId || '—')}</span>
        </div>
        ${s.loading && !s.items.length ? '<div class="spinner"></div>' : ''}
        ${s.error && !s.items.length ? `<div class="alert error">${esc(s.error)}</div>` : ''}
        ${friends.length ? `<div class="stack" style="gap:7px">${friends.map((x) => friendRow(x, false)).join('')}</div>`
          : '<div class="empty"><div class="big">👥</div><div>Друзей пока нет. Найдите друга по его ID <b>VM-XXXXXX</b> выше.</div></div>'}
      </section>
    </div>`;
  };

  // ---------- Chat ----------
  views.chatMessages = () => {
    const s = VM.state.social;
    if (s.chatLoading && !s.messages.length) return '<div class="spinner"></div>';
    if (s.chatError && !s.messages.length) return `<div class="alert error">${esc(s.chatError)}</div>`;
    if (!s.messages.length) return '<div class="empty" style="border:0"><div class="big">💬</div><div>Сообщений пока нет. Напишите первым!</div></div>';
    const peerName = s.activePeer ? s.activePeer.displayName : 'Собеседник';
    return s.messages.map((m) => {
      const who = m.isMine ? 'Вы' : esc(peerName);
      let content = '';
      if (m.type === 'THEME') {
        const code = m.payloadJson || '';
        const preview = code.length > 120 ? code.slice(0, 120) + '…' : code;
        content = `<div class="track-sub" style="font-weight:800;font-size:0.82rem">🎨 Оформление VibeMusic</div>
          <div class="tiny muted" style="word-break:break-all">${esc(preview)}</div>
          <div class="card-actions">
            <button class="btn small primary" type="button" data-action="chat-apply-theme" data-id="${esc(m.id)}">Применить тему в 1 клик</button>
            <button class="btn small" type="button" data-action="chat-copy" data-id="${esc(m.id)}">Копировать код оформления</button>
          </div>`;
      } else if (m.type === 'TRACK') {
        let p = {};
        try { p = JSON.parse(m.payloadJson || '{}') || {}; } catch (_) {}
        const title = p.title || m.body || 'Трек';
        const artist = p.artist || '';
        const source = p.source || '';
        const playable = !!(p.stream || p.url);
        content = `<div class="track-sub" style="font-weight:800;font-size:0.82rem">🎵 Трек из VibeMusic</div>
          <div style="font-weight:700">${esc(title)}</div>
          <div class="tiny muted">${esc(artist)}${source ? ' • ' + esc(source) : ''}</div>
          <div class="card-actions">
            ${playable ? `<button class="btn small primary" type="button" data-action="chat-play-track" data-id="${esc(m.id)}">▶ Слушать</button>` : ''}
            <button class="btn small" type="button" data-action="chat-copy" data-id="${esc(m.id)}">Копировать</button>
          </div>`;
      } else {
        content = `<div style="white-space:pre-wrap">${esc(m.body)}</div>`;
      }
      return `<div class="bubble-row ${m.isMine ? 'mine' : ''}">
        <div class="bubble"><div class="who">${who}</div>${content}</div>
      </div>`;
    }).join('');
  };

  views.chat = () => {
    const s = VM.state.social;
    const peer = s.activePeer;
    if (!peer) return '<div class="empty"><div class="big">💬</div><div>Выберите друга в разделе «Друзья»</div><button class="btn primary small" data-action="nav" data-route="social">К друзьям</button></div>';
    return `<div class="stack" style="gap:10px">
      <div class="row" style="gap:8px">
        <button class="icon-btn" type="button" data-action="leave-chat" aria-label="Назад">${icon('arrowleft')}</button>
        ${avatarHtml(peer)}
        <div class="grow">
          <div class="track-title">${esc(peer.displayName)}</div>
          <div class="track-artist">@${esc(peer.username)} • ${esc(peer.publicId || '')}</div>
        </div>
      </div>
      <div class="row wrap" style="gap:6px">
        <button class="btn small" type="button" data-action="chat-share-track">${icon('music')} Поделиться треком</button>
        <button class="btn small" type="button" data-action="chat-share-theme">${icon('palette')} Поделиться оформлением</button>
      </div>
      ${peer.nowPlayingTitle ? `<div class="tiny muted">Сейчас слушает: ${esc(peer.nowPlayingTitle)}${peer.nowPlayingArtist ? ' — ' + esc(peer.nowPlayingArtist) : ''}</div>` : ''}
      <div class="chat-box" id="chat-box">${views.chatMessages()}</div>
      <form class="chat-compose" data-form="chat-send" autocomplete="off">
        <input class="input" id="chat-input" name="message" maxlength="1000" placeholder="Сообщение…" aria-label="Сообщение" enterkeyhint="send">
        <button class="btn primary" type="submit" aria-label="Отправить">${icon('send')}</button>
      </form>
      <p class="note">Сообщения обновляются автоматически. Тема применяется в 1 клик и сохраняется в оформлении.</p>
    </div>`;
  };

  function homeLayoutStudioHtml(theme) {
    const preset = String((theme && theme.preset) || 'VIBEMUSIC').toUpperCase();
    const config = VM.homeLayout ? VM.homeLayout.getConfig(preset) : {
      headerStyle: 'GREETING', waveStyle: 'GLASS_CARD', shortcutsStyle: 'TILES_2X2',
      cardsStyle: 'STANDARD',
      sectionOrder: ['WAVE', 'SHORTCUTS', 'MIXES', 'RECENT', 'DOWNLOADED', 'ADDED', 'RECOMMENDATIONS', 'CHARTS'],
      hiddenSections: []
    };
    const labels = {
      WAVE: 'Моя волна', SHORTCUTS: 'Быстрый доступ', MIXES: 'Миксы дня',
      RECENT: 'Недавно слушали', DOWNLOADED: 'Скачано для офлайна',
      ADDED: 'Недавно добавленные', RECOMMENDATIONS: 'Новое по вкусу', CHARTS: 'Чарты мира и РФ'
    };
    const fields = [
      ['headerStyle', 'Шапка', [['GREETING', 'Приветствие'], ['SPOTIFY_PILLS', 'Капсулы Spotify'], ['APPLE_EDITORIAL', 'Витрина Apple'], ['SOUNDCLOUD_TABS', 'Вкладки SoundCloud'], ['YANDEX_MINIMAL', 'Минимальная Яндекс'], ['MINIMAL', 'Компактная']]],
      ['waveStyle', 'Моя волна', [['GLASS_CARD', 'Стеклянная карточка'], ['YANDEX_HERO', 'Крупная волна Яндекс'], ['DEEZER_FLOW', 'Flow Deezer'], ['COMPACT_BAR', 'Компактная строка'], ['HIDDEN', 'Скрыть']]],
      ['shortcutsStyle', 'Быстрый доступ', [['TILES_2X2', 'Плитки 2×2'], ['SPOTIFY_GRID_2X3', 'Сетка Spotify 2×3'], ['SOUNDCLOUD_FEED', 'Лента SoundCloud'], ['PILL_STRIP', 'Кнопки в ряд'], ['HIDDEN', 'Скрыть']]],
      ['cardsStyle', 'Карточки', [['STANDARD', 'Стандартные'], ['SPOTIFY_SQUARES', 'Квадратные Spotify'], ['APPLE_SHOWCASE', 'Высокие Apple'], ['SOUNDCLOUD_DENSE', 'Плотные SoundCloud'], ['YANDEX_BENTO', 'Блоки Яндекс']]]
    ];
    const fieldHtml = fields.map(function (field) {
      const options = field[2].map(function (option) {
        return '<option value="' + option[0] + '"' + (config[field[0]] === option[0] ? ' selected' : '') + '>' + option[1] + '</option>';
      }).join('');
      return '<label class="field home-layout-field"><span>' + field[1] + '</span><select class="select" data-home-layout-variant="' + field[0] + '">' + options + '</select></label>';
    }).join('');
    const orderHtml = config.sectionOrder.map(function (id, index) {
      const visible = config.hiddenSections.indexOf(id) < 0;
      return '<div class="home-layout-row"><span class="home-layout-order">' + (index + 1) + '</span><strong>' + labels[id] + '</strong><div class="home-layout-row-actions">' +
        '<button class="icon-btn" type="button" data-action="home-layout-move" data-section="' + id + '" data-direction="up" aria-label="Переместить выше" ' + (index === 0 ? 'disabled' : '') + '>↑</button>' +
        '<button class="icon-btn" type="button" data-action="home-layout-move" data-section="' + id + '" data-direction="down" aria-label="Переместить ниже" ' + (index === config.sectionOrder.length - 1 ? 'disabled' : '') + '>↓</button>' +
        '<button class="home-layout-visibility ' + (visible ? 'active' : '') + '" type="button" data-action="home-layout-toggle" data-section="' + id + '" data-visible="' + visible + '">' +
        (visible ? 'Показывать' : 'Скрыто') + '</button></div></div>';
    }).join('');
    return '<section class="card home-layout-studio"><div class="section-head"><div><h2>Конструктор Главного экрана</h2>' +
      '<p class="note">Порядок разделов и оформление сохраняются отдельно для каждого стиля.</p></div>' +
      '<button class="btn small ghost" type="button" data-action="home-layout-reset">Сбросить</button></div>' +
      '<div class="home-layout-variants">' + fieldHtml + '</div><div class="home-layout-sections">' + orderHtml + '</div></section>';
  }

  // ---------- Themes ----------
  function detectHudPreset(theme) {
    const cur = JSON.stringify(theme.hudLayouts || {});
    for (const [key, preset] of Object.entries(VM.HUD_PRESETS)) {
      if (JSON.stringify(preset.layouts) === cur) return key;
    }
    return 'custom';
  }

  views.themes = () => {
    const t = VM.state.theme;
    const presetCards = Object.entries(VM.PRESETS).map(([key, p]) => {
      const active = t.preset === key && !t.modified ? 'active' : (t.preset === key ? 'active' : '');
      return `<button class="preset-card ${active}" type="button" data-action="preset-apply" data-preset="${key}"
        style="background: ${VM.argbToCss(p.bg)}; color: ${VM.argbToCss(p.text)}; border-color: ${active ? VM.argbToCss(p.accent) : ''}">
        <div class="preset-dot" style="background:${VM.argbToCss(p.accent)}"></div>
        <div class="preset-name">${esc(p.label)}</div>
        <div class="preset-sub">${esc(p.sub)}</div>
        <div class="row" style="gap:4px;margin-top:auto">
          <span style="width:14px;height:14px;border-radius:5px;background:${VM.argbToCss(p.card)};display:inline-block"></span>
          <span style="width:14px;height:14px;border-radius:50%;background:${VM.argbToCss(p.surface)};display:inline-block"></span>
        </div>
      </button>`;
    }).join('');

    const colorField = (key, label) => `<label class="color-line">
      <input type="color" value="${VM.argbToCss(t[key])}" data-theme-color="${key}" aria-label="${label}">
      <span style="min-width:110px">${label}</span>
      <span class="tiny muted">${VM.argbToCss(t[key]).toUpperCase()}</span>
    </label>`;

    const rangeField = (key, label, min, max, step, fmt) => `<div class="field">
      <label>${label}: <span data-range-out="${key}">${fmt(t[key])}</span></label>
      <input type="range" min="${min}" max="${max}" step="${step}" value="${t[key]}" data-theme-range="${key}">
    </div>`;

    const hudKey = detectHudPreset(t);
    const hudOptions = Object.entries(VM.HUD_PRESETS).map(([k, p]) =>
      `<option value="${k}" ${hudKey === k ? 'selected' : ''}>${esc(p.name)}</option>`).join('') +
      (hudKey === 'custom' ? '<option value="custom" selected>Своя раскладка</option>' : '');

    const savedPresets = VM.themeStudio.list();
    const savedPresetCards = savedPresets.map((saved) => {
      if (VM.state.renamingThemePreset === saved.id) {
        return `<form class="theme-saved-item theme-rename-form" data-form="theme-rename-preset" data-id="${esc(saved.id)}">
          <div class="theme-saved-dot" style="background:${VM.argbToCss(saved.theme.accent || VM.PRESETS.VIBEMUSIC.accent)}"></div>
          <input class="input" name="name" maxlength="48" value="${esc(saved.name)}" aria-label="Новое название оформления" required>
          <button class="btn primary small" type="submit">Сохранить</button>
          <button class="btn small" type="button" data-action="theme-preset-rename-cancel">Отмена</button>
        </form>`;
      }
      return `<div class="theme-saved-item">
        <div class="theme-saved-dot" style="background:${VM.argbToCss(saved.theme.accent || VM.PRESETS.VIBEMUSIC.accent)}"></div>
        <div class="grow theme-saved-meta"><strong>${esc(saved.name)}</strong><span>Сохранено на этом устройстве</span></div>
        <div class="row wrap theme-saved-actions">
          <button class="btn primary small" type="button" data-action="theme-preset-apply" data-id="${esc(saved.id)}">Применить</button>
          <button class="btn small" type="button" data-action="theme-preset-rename" data-id="${esc(saved.id)}">Переименовать</button>
          <button class="btn small" type="button" data-action="theme-preset-duplicate" data-id="${esc(saved.id)}">Дублировать</button>
          <button class="btn small danger" type="button" data-action="theme-preset-delete" data-id="${esc(saved.id)}">Удалить</button>
        </div>
      </div>`;
    }).join('');
    const vm2 = VM.exportVm2(t);
    const layoutOptions = [['CLASSIC', 'Классический'], ['FULLSCREEN', 'На весь экран'], ['VINYL', 'Винил'], ['MINIMAL', 'Минимализм'], ['CUSTOM_HUD', 'Своя компоновка']];
    const visOptions = [['OFF', 'Выкл'], ['BARS', 'Полосы'], ['MIRRORED_BARS', 'Зеркальные полосы'], ['SOUNDCLOUD_WAVE', 'Волна SoundCloud'], ['SMOOTH_WAVE', 'Плавная волна'], ['RING', 'Кольцо'], ['GLOW_PULSE', 'Световой импульс'], ['DOTS', 'Точки']];
    const visualizerColorOptions = [['ACCENT', 'Акцент темы'], ['COVER', 'Цвет обложки'], ['GRADIENT', 'Градиент'], ['WHITE', 'Белый'], ['CUSTOM', 'Свой цвет'], ['RAINBOW', 'Радуга']];
    const visualizerPlacementOptions = [['BELOW_COVER', 'Под обложкой'], ['BEHIND_COVER', 'За обложкой'], ['FULL_BACKGROUND', 'На весь фон'], ['AROUND_COVER', 'Вокруг обложки']];
    const seekOptions = [['WAVEFORM', 'Волна'], ['SLIDER', 'Классика'], ['NEON', 'Неон']];
    const visualizerPresets = VM.visualizerStudio ? VM.visualizerStudio.presets : [];
    const selectField = (key, label, options) => `<div class="field">
      <label>${label}</label>
      <select class="select" data-theme-select="${key}">
        ${options.map(([v, l]) => `<option value="${v}" ${(key === 'visualizer' && t[key] === 'WAVE' ? 'SOUNDCLOUD_WAVE' : t[key]) === v ? 'selected' : ''}>${l}</option>`).join('')}
      </select>
    </div>`;

    return `<div class="stack">
      <div>
        <h1>Оформление и темы</h1>
        <p class="note" style="margin-top:4px">Шесть полноценных стилей для всего интерфейса и ваши собственные оформления. Поддерживается импорт и экспорт оформлений.</p>
      </div>

      <section>
        <div class="section-head"><h2>Стили приложения</h2><span class="badge">${Object.keys(VM.PRESETS).length} стилей</span></div>
        <div class="preset-row">${presetCards}</div>
      </section>

      <section class="card theme-saved-panel">
        <div class="section-head"><h2>Мои оформления</h2><span class="badge">${savedPresets.length} / ${VM.themeStudio.maxPresets}</span></div>
        <p class="note" style="margin:5px 0 10px">Сохраняйте свои сочетания цветов, формы, шрифта и настроек плеера.</p>
        <form class="theme-save-form" data-form="theme-save-preset">
          <input class="input" name="name" maxlength="48" placeholder="Название оформления" aria-label="Название оформления" required>
          <button class="btn primary" type="submit">${icon('plus')} Сохранить текущее</button>
        </form>
        <div class="theme-saved-list">${savedPresetCards || '<div class="empty">Здесь появятся ваши сохранённые оформления.</div>'}</div>
      </section>

      ${homeLayoutStudioHtml(t)}

      <div class="home-grid">
        <div class="stack">
          <section class="card">
            <h3>Цвета</h3>
            <div class="stack" style="gap:9px;margin-top:10px">
              ${colorField('accent', 'Акцент')}
              ${colorField('bg', 'Фон')}
              ${colorField('surface', 'Поверхность')}
              ${colorField('card', 'Карточки')}
              ${colorField('text', 'Текст')}
            </div>
          </section>

          <section class="card">
            <h3>Форма и масштаб</h3>
            <div class="stack" style="gap:8px;margin-top:10px">
              ${rangeField('radius', 'Скругление кнопок', 0, 28, 1, (v) => v + 'px')}
              ${rangeField('cardRadius', 'Скругление карточек', 0, 28, 1, (v) => v + 'px')}
              ${rangeField('fontScale', 'Размер шрифта', 0.8, 1.35, 0.05, (v) => Math.round(v * 100) + '%')}
              ${rangeField('buttonScale', 'Размер кнопок плеера', 0.75, 1.35, 0.05, (v) => Math.round(v * 100) + '%')}
            </div>
          </section>
        </div>

        <div class="stack">
          <section class="card">
            <h3>Плеер и расположение элементов</h3>
            <div class="stack" style="gap:8px;margin-top:10px">
              ${selectField('playerLayout', 'Раскладка плеера', layoutOptions)}
              <div class="field">
                <label>Готовые настройки визуализатора</label>
                <select class="select" data-visualizer-preset>
                  <option value="custom" selected>Свои настройки</option>
                  ${visualizerPresets.map((preset) => `<option value="${esc(preset.id)}">${esc(preset.name)}</option>`).join('')}
                </select>
              </div>
              ${selectField('visualizer', 'Режим визуализатора', visOptions)}
              ${selectField('visualizerColorMode', 'Цвет визуализатора', visualizerColorOptions)}
              ${selectField('visualizerPlacement', 'Расположение визуализатора', visualizerPlacementOptions)}
              <div class="field"><label>Палитра цветов</label><div class="vm-viz-palette">${(t.visualizerPalette || []).map((color) => `<button type="button" class="vm-viz-swatch ${color.toLowerCase() === String(t.visualizerCustomColor).toLowerCase() ? 'active' : ''}" data-action="viz-color" data-viz-color="${esc(color)}" style="--swatch:${esc(color)}" aria-label="Выбрать цвет ${esc(color)}"></button>`).join('')}</div><label class="color-line"><input type="color" value="${esc(t.visualizerCustomColor || '#1ed760')}" data-viz-custom-color><span>Пользовательский цвет</span><span class="tiny muted">${esc(t.visualizerCustomColor || '#1ed760')}</span></label></div>
              ${rangeField('visualizerHeightDp', 'Высота визуализатора', 36, 220, 1, (v) => Math.round(v) + ' ед.')}
              ${rangeField('visualizerGlowIntensity', 'Интенсивность свечения', 0, 1, 0.05, (v) => Math.round(v * 100) + '%')}
              ${rangeField('visualizerBarGapDp', 'Расстояние между полосами', 0, 8, 0.2, (v) => Number(v).toFixed(1) + ' ед.')}
              <div class="field">
                <label class="switch"><input type="checkbox" data-theme-toggle="visualizerMirrorReflection" ${t.visualizerMirrorReflection ? 'checked' : ''}><span>Зеркальное отражение</span></label>
                <label class="switch"><input type="checkbox" data-theme-toggle="visualizerSymmetric" ${t.visualizerSymmetric ? 'checked' : ''}><span>Симметричный спектр</span></label>
                <label class="switch"><input type="checkbox" data-theme-toggle="visualizerPeakCaps" ${t.visualizerPeakCaps ? 'checked' : ''}><span>Маркеры пиков</span></label>
                <label class="switch"><input type="checkbox" data-theme-toggle="visualizerAutoGain" ${t.visualizerAutoGain ? 'checked' : ''}><span>Автоусиление</span></label>
              </div>
              ${selectField('seekbar', 'Стиль перемотки', seekOptions)}
              <div class="field">
                <label>Расположение элементов</label>
                <select class="select" data-hud-preset>
                  ${hudOptions}
                </select>
              </div>
              <button class="btn small block" type="button" data-action="open-player">${icon('play')} Открыть плеер (превью)</button>
            </div>
          </section>

          <section class="card">
            <h3>Экспорт оформления</h3>
            <textarea class="textarea mono" id="vm2-out" readonly rows="4" style="margin-top:9px">${esc(vm2)}</textarea>
            <p class="note" style="margin-top:6px">${t.hudLayouts && Object.keys(t.hudLayouts).length ? 'Настроено элементов плеера: ' + Object.keys(t.hudLayouts).length : 'Стандартное расположение элементов'}${t.playerLayout === 'CUSTOM_HUD' ? ' • индивидуальная компоновка' : ''}</p>
            <div class="row wrap" style="margin-top:9px">
              <button class="btn primary small" type="button" data-action="theme-export-copy">${icon('copy')} Копировать код оформления</button>
              <button class="btn small" type="button" data-action="theme-share-modal">${icon('send')} Отправить другу</button>
            </div>
          </section>
        </div>
      </div>

      <section class="card">
        <h3>Импорт оформления</h3>
        <form class="stack" data-form="theme-import" style="margin-top:9px">
          <textarea class="textarea mono" name="code" rows="3" placeholder="Вставьте код оформления или данные в формате JSON" required></textarea>
          <div class="row wrap">
            <button class="btn primary small" type="submit">${icon('check')} Применить тему</button>
            <button class="btn small" type="button" data-action="theme-reset">${icon('refresh')} Сбросить оформление</button>
          </div>
        </form>
      </section>
    </div>`;
  };

  // ---------- More ----------
  views.more = () => {
    const logged = VM.isLoggedIn();
    const p = logged ? activeProfile() : null;
    const online = VM.state.online;
    const profileCard = logged && p
      ? `<section class="card">
          <div class="row">
            ${avatarHtml(p)}
            <div class="grow">
              <div class="row wrap" style="gap:6px">
                <h3>${esc(p.displayName)}</h3>
                ${p.role === 'verified_artist' ? `<span class="badge">✔ ${esc(p.verifiedArtistName || 'Подтверждённый артист')}</span>` : ''}
                ${p.role === 'admin' || p.role === 'moderator' ? `<span class="badge warn">${esc(p.role)}</span>` : ''}
              </div>
              <div class="track-artist">@${esc(p.username)} • ${esc(p.email || '')}</div>
              <div class="track-sub">${p.shareListening ? 'Трансляция «сейчас играет» включена' : 'Трансляция «сейчас играет» выключена'}</div>
            </div>
          </div>
          <div class="row wrap" style="margin-top:12px">
            <span class="badge" style="font-size:0.8rem">ID: ${esc(p.publicId || 'VM-...')}</span>
            <button class="btn small" type="button" data-action="copy-text" data-text="${esc(p.publicId || '')}">${icon('copy')} Копировать ID</button>
            <button class="btn small" type="button" data-action="copy-vmu">${icon('share')} Визитка VMU</button>
          </div>
          ${p.bio ? `<p class="note" style="margin-top:9px">${esc(p.bio)}</p>` : ''}
          <div class="row wrap" style="margin-top:12px">
            <button class="btn small primary" type="button" data-action="open-edit-profile">${icon('edit')} Редактировать профиль</button>
            <button class="btn small" type="button" data-action="logout">${icon('logout')} Выйти</button>
          </div>
        </section>`
      : `<section class="card">
          <div class="row">
            <div class="friend-avatar">${icon('user')}</div>
            <div class="grow">
              <h3>Гость</h3>
              <div class="track-artist">Гостевой режим</div>
              <div class="track-sub">Войдите, чтобы получить профиль</div>
            </div>
          </div>
          <p class="note" style="margin-top:10px">Войдите, чтобы получить облачный профиль с ID <b>VM-XXXXXX</b>, друзьями, чатом и публикацией треков. Вход защищён обязательным кодом 2FA на почту.</p>
          <div class="row wrap" style="margin-top:11px">
            <button class="btn small primary" type="button" data-action="open-auth" data-mode="login">Войти</button>
            <button class="btn small" type="button" data-action="open-auth" data-mode="register">Регистрация</button>
          </div>
        </section>`;

    const tile = (iconName, title, sub, action, attrs = '') =>
      `<button class="more-tile" type="button" data-action="${action}" ${attrs}>
        <span class="ico">${icon(iconName)}</span>
        <strong>${title}</strong><span>${sub}</span>
      </button>`;

    return `<div class="stack">
      <h1>Ещё</h1>
      ${profileCard}

      <section>
        <div class="section-head"><h2>Разделы</h2></div>
        <div class="more-grid">
          ${tile('heart', 'Моя музыка', 'Избранное, плейлисты и история', 'nav', 'data-route="collection"')}
          ${tile('palette', 'Оформление и темы', '6 стилей и ваши оформления', 'nav', 'data-route="themes"')}
          ${tile('music', 'Общий чарт', 'Треки независимых авторов', 'nav', 'data-route="community"')}
          ${tile('friends', 'Друзья и чат', 'VM-XXXXXX, VMU, треки и темы', 'nav', 'data-route="social"')}
          ${tile('install', 'Установить PWA', 'На iPhone и Android', 'install')}
          ${tile('telegram', 'Поддержка', '@VAYRO012 в Telegram', 'open-telegram')}
          ${tile('heart', 'Поддержать автора', 'Добровольная поддержка VibeMusic', 'open-donate')}
          ${tile('info', 'О приложении', 'VibeMusic PWA v' + VM.APP_VERSION, 'open-about')}
        </div>
      </section>

      <section class="card">
        <div class="row between">
          <h3>${icon('install')} PWA-статус</h3>
          <span class="badge ${online ? '' : 'warn'}">${online ? 'Онлайн' : 'Офлайн'}</span>
        </div>
        <div class="kv"><span>Режим</span><span>${window.matchMedia('(display-mode: standalone)').matches ? 'Установлено (standalone)' : 'Браузер'}</span></div>
        <div class="kv"><span>Аккаунт</span><span>${logged ? 'Вход выполнен' : 'Гость'}</span></div>
        <div class="kv"><span>Сервис-воркер</span><span>${('serviceWorker' in navigator) && navigator.serviceWorker.controller ? 'Активен (офлайн-кэш)' : 'Регистрация…'}</span></div>
        <p class="note" style="margin-top:10px">iPhone: Safari → «Поделиться» → «На экран “Домой”» — приложение откроется на весь экран без сертификатов и переустановок.</p>
      </section>

      ${logged ? `<section class="card" style="border-color: color-mix(in srgb, #f87171 35%, transparent)">
        <h3 style="color:#f87171">Удаление аккаунта</h3>
        <p class="note" style="margin:6px 0 10px">Безвозвратно удаляет профиль, друзей, сообщения и треки.</p>
        <button class="btn small danger" type="button" data-action="delete-account">${icon('trash')} Удалить аккаунт</button>
      </section>` : ''}

      <section class="card" style="text-align:center">
        <p class="note">VibeMusic • Версия ${VM.APP_VERSION} • Поддержка: <button class="link-btn" type="button" data-action="open-telegram">t.me/VAYRO012</button></p>
        <div style="margin-top:10px">
          <button class="btn small" type="button" data-action="check-app-update">Проверить обновления</button>
        </div>
      </section>
    </div>`;
  };

  // ---------- Player ----------
  function vizHtml(visualizer, playing, artworkUrl) {
    if (visualizer === 'OFF') return '';
    return `<canvas class="vm-visualizer-canvas ${playing ? 'is-playing' : 'is-paused'}" data-vm-visualizer="${esc(visualizer)}" data-cover-url="${esc(artworkUrl || '')}" aria-label="Аудиовизуализатор" role="img"></canvas>`;
  }

  function favoriteIds() {
    const saved = VM.collection.getData();
    return saved.favorites.map((track) => track.id).concat(saved.legacyFavoriteIds);
  }

  function equalizerPanel(p) {
    const frequencies = VM.eqFrequencies || [31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000];
    const isLocal = !!(p.current && String(p.current.streamUrl || '').startsWith('blob:'));
    const controls = frequencies.map((frequency, index) => {
      const value = Number(p.eqBands[index]) || 0;
      const label = frequency >= 1000 ? (frequency / 1000) + 'k' : String(frequency);
      return '<label class="eq-band"><span>' + label + '</span>' +
        '<input type="range" min="-12" max="12" step="1" value="' + value + '" data-eq-band="' + index + '" aria-label="Эквалайзер ' + frequency + ' Гц">' +
        '<output data-eq-value="' + index + '">' + value + ' dB</output></label>';
    }).join('');
    const presets = (VM.eqPresets || []).map((preset) =>
      '<button class="eq-preset-btn" type="button" data-action="player-eq-preset" data-preset="' + esc(preset.key) + '">' +
      esc(preset.title) + '</button>'
    ).join('');
    return '<section class="lyrics-panel eq-panel">' +
      '<div class="row wrap" style="justify-content:space-between;align-items:center"><strong>10-полосный эквалайзер</strong>' +
      '<button class="link-btn" type="button" data-action="player-eq-reset">Сбросить</button></div>' +
      '<div class="eq-presets" aria-label="Готовые настройки эквалайзера">' + presets + '</div>' +
      '<label class="switch eq-enable"><input type="checkbox" data-eq-enabled ' +
      (p.eqEnabled && isLocal ? 'checked' : '') + (isLocal ? '' : 'disabled') +
      '><span>Включить обработку звука</span></label>' +
      '<p class="note">' + (isLocal
        ? 'Обработка Web Audio применяется к выбранному локальному файлу на этом устройстве.'
        : 'Потоковые источники не пропускаются через Web Audio из-за ограничений CORS. Выберите импортированный локальный аудиофайл, чтобы применить эквалайзер.') +
      '</p><div class="eq-bands">' + controls + '</div></section>';
  }

  function queuePanel(p) {
    const items = (p.queue || []).slice(0, 60).map((track, idx) => {
      const isCur = idx === p.index;
      return `<div class="queue-item ${isCur ? 'is-current' : ''}">
        <button class="queue-item-main" type="button" data-action="player-queue-play" data-index="${idx}">
          <span class="queue-num">${idx + 1}</span>
          <span class="queue-meta"><strong>${esc(track.title || 'Без названия')}</strong><small>${esc(track.artist || '')}</small></span>
        </button>
        <div class="queue-item-actions">
          ${idx > 0 ? `<button class="icon-btn tiny" type="button" data-action="player-queue-move" data-index="${idx}" data-dir="-1" aria-label="Выше">↑</button>` : ''}
          ${idx < p.queue.length - 1 ? `<button class="icon-btn tiny" type="button" data-action="player-queue-move" data-index="${idx}" data-dir="1" aria-label="Ниже">↓</button>` : ''}
          ${!isCur ? `<button class="icon-btn tiny" type="button" data-action="player-queue-remove" data-index="${idx}" aria-label="Убрать">✕</button>` : ''}
        </div>
      </div>`;
    }).join('');
    return `<section class="queue-panel">
      <div class="row wrap" style="justify-content:space-between;align-items:center;gap:8px;margin-bottom:8px">
        <strong>Очередь (${(p.queue || []).length})</strong>
        <div class="row wrap" style="gap:6px">
          <button class="btn small" type="button" data-action="player-queue-save">В плейлист</button>
          <button class="btn small" type="button" data-action="player-queue-clear">Очистить</button>
          <button class="link-btn" type="button" data-action="player-queue">Закрыть</button>
        </div>
      </div>
      <div class="queue-list">${items || '<p class="note">Очередь пуста.</p>'}</div>
    </section>`;
  }

  function playerStandard(cur) {
    const p = VM.player;
    const t = VM.state.theme;
    const art = /^https?:/i.test(cur.artworkUrl || '')
      ? `<img src="${esc(cur.artworkUrl)}" alt="" crossorigin="anonymous">` : icon('music');
    const repeatLabel = p.repeat === 'one' ? '<span style="position:absolute;font-size:9px;font-weight:900;transform:translate(9px,8px)">1</span>' : '';
    const fav = favoriteIds().includes(cur.id);
    const presetClass = String(t.preset || 'VIBEMUSIC').toLowerCase();
    const layoutClass = String(t.playerLayout || 'CLASSIC').toLowerCase();
    return `<div class="player-overlay theme-player theme-player-${esc(presetClass)} theme-layout-${esc(layoutClass)} ${p.playing ? 'is-playing' : ''}">
      <div class="player-head">
        <button class="icon-btn" type="button" data-action="close-player" aria-label="Свернуть">${icon('arrowleft')}</button>
        <div class="tiny muted" style="font-weight:800;letter-spacing:.09em;text-transform:uppercase">Сейчас играет</div>
        <button class="icon-btn" type="button" data-action="player-share" aria-label="Поделиться">${icon('share')}</button>
      </div>
      <div class="player-stage">
        <div class="player-art-wrap"><div class="player-art">${art}</div></div>
        ${vizHtml(VM.state.theme.visualizer, p.playing, cur.artworkUrl)}
        <div class="player-title">${esc(cur.title)}</div>
        <div class="player-artist">${renderClickableArtists(cur.artist)}${cur.album ? ' • ' + esc(cur.album) : ''}${cur.source ? ' • ' + esc(cur.source) : ''}</div>
        <div class="player-progress">
          <input type="range" class="js-seek" min="0" max="100" step="0.1" value="0" data-player-seek aria-label="Позиция">
          <div class="player-times"><span class="js-time-cur">0:00</span><span class="js-time-dur">0:00</span></div>
        </div>
        <div class="player-controls">
          <button class="icon-btn ${p.shuffle ? 'accent' : ''}" type="button" data-action="player-shuffle" aria-label="Перемешать">${icon('shuffle')}</button>
          <button class="icon-btn" type="button" data-action="player-prev" aria-label="Предыдущий">${icon('prev')}</button>
          <button class="play-btn" type="button" data-action="player-toggle" aria-label="Играть/пауза">${p.playing ? icon('pause') : icon('play')}</button>
          <button class="icon-btn" type="button" data-action="player-next" aria-label="Следующий">${icon('next')}</button>
          <button class="icon-btn ${p.repeat !== 'off' ? 'accent' : ''}" type="button" data-action="player-repeat" aria-label="Повтор" style="position:relative">${icon('repeat')}${repeatLabel}</button>
        </div>
        <div class="player-extra">
          <div class="volume-wrap">${icon('volume')}<input type="range" min="0" max="1" step="0.01" value="${p.volume}" data-player-volume aria-label="Громкость"></div>
          <div class="row wrap" style="gap:6px">
            <button class="btn small" type="button" data-action="player-favorite">${icon('heart')} ${fav ? 'В избранном' : 'В избранное'}</button>
            <button class="btn small" type="button" data-action="player-track-radio">Радио по треку</button>
            <button class="btn small ${isSavedOffline(cur.id) ? 'primary' : ''}" type="button" data-action="player-save-offline">${isSavedOffline(cur.id) ? '✓ Офлайн' : '↓ Сохранить офлайн'}</button>
            <button class="btn small" type="button" data-action="player-download-file">↓ Скачать файл</button>
            <button class="btn small" type="button" data-action="player-speed">${esc(String(p.speed))}×</button>
            <button class="btn small ${p.crossfadeSec ? 'primary' : ''}" type="button" data-action="player-crossfade">${p.crossfadeSec ? 'Кроссфейд ' + p.crossfadeSec + 'с' : 'Кроссфейд'}</button>
            <button class="btn small" type="button" data-action="player-timer">${VM.state.sleepMinutes === -1 ? 'До конца' : (VM.state.sleepMinutes ? 'Сон ' + VM.state.sleepMinutes + 'м' : 'Таймер сна')}</button>
            <button class="btn small" type="button" data-action="player-lyrics">${p.lyricsOpen ? 'Скрыть текст' : 'Текст песни'}</button>
            <button class="btn small ${p.queueOpen ? 'primary' : ''}" type="button" data-action="player-queue">Очередь (${p.queue.length})</button>
            <button class="btn small ${p.eqOpen ? 'primary' : ''}" type="button" data-action="player-eq">10-полосный EQ</button>
          </div>
          <div class="row wrap" style="gap:6px;margin-top:8px">
            ${(VM.AUDIO_FX_MODES || []).map((fx) => `<button class="btn small ${p.audioFxMode === fx.id ? 'primary' : ''}" type="button" data-action="player-audio-fx" data-fx="${esc(fx.id)}">${esc(fx.label)}</button>`).join('')}
          </div>
        </div>
        ${p.eqOpen ? equalizerPanel(p) : ''}
        ${p.queueOpen ? queuePanel(p) : ''}
        ${p.lyricsOpen ? `<section class="lyrics-panel">
          <div class="row wrap" style="justify-content:space-between;align-items:center;gap:8px">
            <strong>Текст песни</strong>
            <div class="row wrap" style="gap:6px;align-items:center">
              ${p.lyricsText ? `<button class="btn small ${p.lyricsTranslationOpen ? 'primary' : ''}" type="button" data-action="player-lyrics-translate">${p.lyricsTranslating ? 'Перевод…' : (p.lyricsTranslationOpen ? 'Оригинал' : 'Перевести на русский')}</button>` : ''}
              ${p.lyricsText ? (VM.QUOTE_CARD_THEMES || []).map((qt) => `<button class="btn small" type="button" data-action="player-quote-card" data-theme="${esc(qt.id)}" title="Скачать открытку (${esc(qt.label)})">PNG: ${esc(qt.label)}</button>`).join('') : ''}
              <button class="link-btn" type="button" data-action="player-lyrics">Закрыть</button>
            </div>
          </div>
          ${p.lyricsLoading ? '<p class="note">Загружаем текст…</p>' : ''}
          ${p.lyricsError ? `<p class="note error-text">${esc(p.lyricsError)}</p>` : ''}
          ${p.lyricsTranslationOpen && p.lyricsTranslationError ? `<p class="note error-text">${esc(p.lyricsTranslationError)}</p>` : ''}
          ${p.lyricsText ? `<pre class="lyrics-text">${esc(p.lyricsTranslationOpen && p.lyricsTranslatedText ? p.lyricsTranslatedText : p.lyricsText)}</pre>` : ''}
        </section>` : ''}
        <p class="note" style="text-align:center;margin-top:12px">${cur.isPreview ? 'Превью 30 сек' : 'Полный трек'} • В очереди: ${p.queue.length}</p>
      </div>
    </div>`;
  }

  function playerHud(cur) {
    const p = VM.player;
    const t = VM.state.theme;
    const layout = {};
    for (const id of VM.HUD_ELEMENT_IDS) {
      const def = VM.HUD_DEFAULTS[id] || { x: 0.5, y: 0.5, scale: 1, alpha: 1, visible: true };
      const custom = (t.hudLayouts || {})[id] || {};
      layout[id] = {
        x: VM.clamp(Number(custom.x != null ? custom.x : def.x), 0, 1),
        y: VM.clamp(Number(custom.y != null ? custom.y : def.y), 0, 1),
        scale: VM.clamp(Number(custom.scale != null ? custom.scale : def.scale), 0.3, 2.5),
        alpha: VM.clamp(Number(custom.alpha != null ? custom.alpha : def.alpha), 0.1, 1),
        visible: custom.visible !== undefined ? custom.visible !== false : def.visible !== false,
      };
    }
    const wrap = (id, inner) => {
      const l = layout[id];
      if (!l || !l.visible) return '';
      return `<div class="hud-item" data-hud="${id}" style="left:${(l.x * 100).toFixed(2)}%;top:${(l.y * 100).toFixed(2)}%;transform:translate(-50%,-50%) scale(${l.scale.toFixed(3)});opacity:${l.alpha.toFixed(2)}">${inner}</div>`;
    };
    const art = /^https?:/i.test(cur.artworkUrl || '')
      ? `<img src="${esc(cur.artworkUrl)}" alt="" crossorigin="anonymous">` : icon('music');
    const fav = favoriteIds().includes(cur.id);
    const pieces = [];
    pieces.push(t.visualizer === 'OFF' ? '' : wrap('VISUALIZER_RING', `<canvas class="vm-visualizer-canvas hud-visualizer-canvas ${p.playing ? 'is-playing' : 'is-paused'}" data-vm-visualizer="${esc(t.visualizer || 'BARS')}" data-cover-url="${esc(cur.artworkUrl || '')}" aria-label="Аудиовизуализатор" role="img"></canvas>`));
    pieces.push(wrap('ARTWORK', `<div class="player-art hud-art">${art}</div>`));
    pieces.push(wrap('TITLE_ARTIST', `<div class="hud-title-wrap"><div class="player-title">${esc(cur.title)}</div><div class="player-artist">${esc(cur.artist)}</div></div>`));
    pieces.push(wrap('FAVORITE_BTN', `<button class="icon-btn hud-round ${fav ? 'accent' : ''}" type="button" data-action="player-favorite" aria-label="В избранное">${icon('heart')}</button>`));
    pieces.push(wrap('OUTPUT_BTN', `<button class="icon-btn hud-round" type="button" data-action="player-toast" data-msg="Вывод звука: системный (Media Session)" aria-label="Вывод">${icon('volume')}</button>`));
    pieces.push(wrap('SEEKBAR', `<div class="hud-seek"><input type="range" class="js-seek" min="0" max="100" step="0.1" value="0" data-player-seek aria-label="Позиция"><div class="player-times"><span class="js-time-cur">0:00</span><span class="js-time-dur">0:00</span></div></div>`));
    pieces.push(wrap('SHUFFLE_BTN', `<button class="icon-btn hud-round ${p.shuffle ? 'accent' : ''}" type="button" data-action="player-shuffle" aria-label="Перемешать">${icon('shuffle')}</button>`));
    pieces.push(wrap('PREV_BTN', `<button class="icon-btn hud-round" type="button" data-action="player-prev" aria-label="Предыдущий">${icon('prev')}</button>`));
    pieces.push(wrap('PLAY_PAUSE', `<button class="play-btn hud-play" type="button" data-action="player-toggle" aria-label="Играть/пауза">${p.playing ? icon('pause') : icon('play')}</button>`));
    pieces.push(wrap('NEXT_BTN', `<button class="icon-btn hud-round" type="button" data-action="player-next" aria-label="Следующий">${icon('next')}</button>`));
    pieces.push(wrap('REPEAT_BTN', `<button class="icon-btn hud-round ${p.repeat !== 'off' ? 'accent' : ''}" type="button" data-action="player-repeat" aria-label="Повтор">${icon('repeat')}</button>`));
    pieces.push(wrap('LYRICS_PILL', `<button class="chip active" type="button" data-action="player-lyrics">${p.lyricsOpen ? 'Скрыть текст' : 'Текст песни'}</button>`));
    pieces.push(wrap('EQ_BTN', `<button class="chip ${p.eqOpen ? 'active' : ''}" type="button" data-action="player-eq">EQ</button>`));
    pieces.push(wrap('SPEED_BTN', `<button class="chip active" type="button" data-action="player-speed">${esc(String(p.speed))}×</button>`));
    pieces.push(wrap('TIMER_BTN', `<button class="chip" type="button" data-action="player-timer">${VM.state.sleepMinutes === -1 ? 'До конца' : (VM.state.sleepMinutes ? 'Сон ' + VM.state.sleepMinutes + 'м' : 'Таймер сна')}</button>`));
    pieces.push(wrap('SHARE_BTN', `<button class="icon-btn hud-round" type="button" data-action="player-share" aria-label="Поделиться">${icon('share')}</button>`));
    return `<div class="player-overlay hud-mode ${p.playing ? 'is-playing' : ''}">
      <div class="hud-top">
        <button class="icon-btn" type="button" data-action="close-player" aria-label="Свернуть">${icon('arrowleft')}</button>
        <span class="tiny muted" style="font-weight:800;letter-spacing:.09em;text-transform:uppercase">${esc(cur.title)}</span>
        <div class="row" style="gap:6px">
          <button class="icon-btn" type="button" data-action="player-save-offline" aria-label="Сохранить офлайн">${isSavedOffline(cur.id) ? '✓' : '↓'}</button>
          <button class="icon-btn" type="button" data-action="player-download-file" aria-label="Скачать файл">⤓</button>
        </div>
      </div>
      <div class="hud-layer">${pieces.join('')}</div>
      ${p.eqOpen ? equalizerPanel(p) : ''}
      ${p.lyricsOpen ? `<section class="lyrics-panel lyrics-hud">
        <div class="row wrap" style="justify-content:space-between;align-items:center;gap:8px">
          <strong>Текст песни</strong>
          <div class="row wrap" style="gap:6px;align-items:center">
            ${p.lyricsText ? `<button class="btn small ${p.lyricsTranslationOpen ? 'primary' : ''}" type="button" data-action="player-lyrics-translate">${p.lyricsTranslating ? 'Перевод…' : (p.lyricsTranslationOpen ? 'Оригинал' : 'Перевести')}</button>` : ''}
            <button class="link-btn" type="button" data-action="player-lyrics">Закрыть</button>
          </div>
        </div>
        ${p.lyricsLoading ? '<p class="note">Загружаем текст…</p>' : ''}
        ${p.lyricsError ? `<p class="note error-text">${esc(p.lyricsError)}</p>` : ''}
        ${p.lyricsTranslationOpen && p.lyricsTranslationError ? `<p class="note error-text">${esc(p.lyricsTranslationError)}</p>` : ''}
        ${p.lyricsText ? `<pre class="lyrics-text">${esc(p.lyricsTranslationOpen && p.lyricsTranslatedText ? p.lyricsTranslatedText : p.lyricsText)}</pre>` : ''}
      </section>` : ''}
    </div>`;
  }

  views.player = () => {
    const cur = VM.player.current;
    if (!cur) {
      return `<div class="stack">
        <div class="empty"><div class="big">🎧</div><div>Сейчас ничего не играет.<br>Выберите трек в чартах, поиске или общем чарте.</div>
          <div class="row wrap" style="justify-content:center"><button class="btn primary small" data-action="nav" data-route="charts">Чарты</button><button class="btn small" data-action="nav" data-route="search">Поиск</button></div>
        </div>
      </div>`;
    }
    return VM.state.theme.playerLayout === 'CUSTOM_HUD' ? playerHud(cur) : playerStandard(cur);
  };

  // ---------- Persistent chrome ----------
  views.topbar = () => {
    const logged = VM.isLoggedIn();
    const p = logged ? activeProfile() : null;
    const chartCount = (VM.state.charts && Array.isArray(VM.state.charts.items)) ? VM.state.charts.items.length : 0;
    const sub = !VM.state.online ? 'Офлайн'
      : (logged && p ? `${p.displayName}` : (chartCount ? `Онлайн • ${chartCount} треков` : 'Онлайн'));
    const av = p && p.avatarUrl ? `<img src="${esc(p.avatarUrl)}" alt="">` : (p ? esc((p.displayName || 'V').slice(0, 1).toUpperCase()) : icon('user'));
    return `<div class="brand">
        <button class="brand-logo" type="button" data-action="nav" data-route="home" aria-label="VibeMusic">V</button>
        <div class="grow">
          <div class="brand-name">VibeMusic</div>
          <div class="brand-sub">${esc(sub)}</div>
        </div>
      </div>
      <div class="top-actions">
        <button class="icon-btn top-glass-btn" type="button" data-action="open-wrapped" aria-label="Статистика">${icon('charts')}</button>
        <button class="icon-btn top-glass-btn" type="button" data-action="open-ambient" aria-label="Фоновые звуки">${icon('sliders')}</button>
        <button class="icon-btn top-glass-btn" type="button" data-action="nav" data-route="themes" aria-label="Оформление">${icon('palette')}</button>
        ${VM.state.installPrompt ? `<button class="icon-btn accent" type="button" data-action="install" aria-label="Установить приложение">${icon('install')}</button>` : ''}
        <button class="avatar-btn" type="button" data-action="top-account" aria-label="Аккаунт">${av}</button>
      </div>`;
  };

  views.miniPlayer = () => {
    const p = VM.player;
    const cur = p.current;
    if (!cur) return '';
    const art = /^https?:/i.test(cur.artworkUrl || '') ? `<img src="${esc(cur.artworkUrl)}" alt="">` : icon('music');
    return `<div class="mini-progress"><div class="mini-progress-fill js-mini-progress"></div></div>
      <div class="mini-inner">
        <button class="mini-artwork" type="button" data-action="open-player" aria-label="Открыть плеер">${art}</button>
        <button class="mini-meta" type="button" data-action="open-player" style="text-align:left;background:none">
          <div class="mini-title">${esc(cur.title)}</div>
          <div class="mini-artist">${esc(cur.artist)}${p.loading ? ' • загрузка…' : ''}</div>
        </button>
        <button class="icon-btn" type="button" data-action="player-prev" aria-label="Предыдущий">${icon('prev')}</button>
        <button class="play-btn small" type="button" data-action="player-toggle" aria-label="Играть/пауза">${p.playing ? icon('pause') : icon('play')}</button>
        <button class="icon-btn" type="button" data-action="player-next" aria-label="Следующий">${icon('next')}</button>
        <button class="icon-btn" type="button" data-action="open-player" aria-label="Развернуть">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="m6 15 6-6 6 6"/></svg>
        </button>
      </div>`;
  };

  views.bottomNav = () => {
    const route = VM.state.route === 'chat' ? 'social' : VM.state.route;
    const items = [
      ['home', 'home', 'Главная'],
      ['charts', 'charts', 'Чарты'],
      ['search', 'search', 'Поиск'],
      ['social', 'friends', 'Друзья'],
      ['more', 'more', 'Ещё'],
    ];
    return items.map(([r, ic, label]) => `<button class="nav-item ${route === r ? 'active' : ''}" type="button" data-action="nav" data-route="${r}">
      ${icon(ic)}<span>${label}</span>
    </button>`).join('');
  };

  views.routeView = () => {
    switch (VM.state.route) {
      case 'charts': return views.charts();
      case 'search': return views.search();
      case 'community': return views.community();
      case 'social': return views.social();
      case 'chat': return views.chat();
      case 'themes': return views.themes();
      case 'more': return views.more();
      case 'collection': return views.collection();
      case 'player': return views.player();
      case 'home':
      default: return views.home();
    }
  };
})();
