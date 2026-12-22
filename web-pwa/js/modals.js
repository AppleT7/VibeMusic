/* VibeMusic PWA — bottom-sheet modals (auth/2FA, publish, profile, share, etc.). */
(() => {
  'use strict';
  const VM = window.VM;
  const esc = VM.esc;
  const icon = VM.icon;
  const app = () => VM.app;
  const st = () => VM.state;

  const modals = (VM.modals = {});

  function open(modal) {
    VM.state.modal = modal;
    render();
  }
  modals.open = open;

  function close() {
    VM.state.modal = null;
    render();
  }
  modals.close = close;

  function setError(msg) {
    const el = document.querySelector('#modal-root .js-modal-error');
    if (el) { el.textContent = msg || ''; el.classList.toggle('hidden', !msg); }
  }
  function busy(btn, isBusy, text) {
    if (!btn) return;
    if (isBusy) {
      btn.dataset.origHtml = btn.innerHTML;
      btn.disabled = true;
      btn.textContent = text || 'Подождите…';
    } else {
      btn.disabled = false;
      if (btn.dataset.origHtml) { btn.innerHTML = btn.dataset.origHtml; delete btn.dataset.origHtml; }
    }
  }
  modals.setError = setError;

  function sharePayload(track) {
    return {
      title: track.title || '',
      artist: track.artist || '',
      url: track.streamUrl || track.webpageUrl || '',
      stream: track.streamUrl || '',
      artwork: track.artworkUrl || '',
      source: track.source || 'VibeMusic',
      page: track.webpageUrl || '',
    };
  }
  modals.sharePayload = sharePayload;

  function friendsBlock(actionName, modal) {
    if (!VM.isLoggedIn()) {
      return `<div class="alert info">Войдите в аккаунт, чтобы отправлять треки и темы друзьям в чат.</div>
        <button class="btn primary block" type="button" data-action="open-auth" data-mode="login" style="margin-top:10px">Войти</button>`;
    }
    const friends = modal.friends || [];
    if (!friends.length) {
      return `<p class="note">У вас пока нет друзей. Добавьте друга в разделе «Друзья» и отправьте ему трек или тему.</p>`;
    }
    return `<div class="stack" style="gap:7px;margin-top:10px">${friends.map((f) => `<div class="friend-row">
      ${VM.views.avatarHtml(f.peer)}
      <div class="grow">
        <div class="track-title">${esc(f.peer.displayName)}</div>
        <div class="track-artist">@${esc(f.peer.username)} • ${esc(f.peer.publicId || '')}</div>
      </div>
      <button class="btn small primary" type="button" data-action="${actionName}" data-peer-id="${esc(f.peer.id)}">${icon('send')} Отправить</button>
    </div>`).join('')}</div>`;
  }

  function authHtml(m) {
    if (m.step === 'otp') {
      const isLogin = m.mode === 'login';
      return `<h2>Подтверждение почты</h2>
        <p class="note" style="margin-top:5px">${isLogin
          ? 'Пароль верный. Для входа обязателен код 2FA — он отправлен на'
          : 'Аккаунт создан. Введите код подтверждения, отправленный на'} <b>${esc(m.email)}</b>.</p>
        <form class="stack" data-form="verify-otp" style="margin-top:13px">
          <div class="field">
            <label>Код из письма</label>
            <input class="input" name="code" inputmode="numeric" pattern="[0-9]*" maxlength="8" autocomplete="one-time-code"
              required placeholder="000000" style="text-align:center;font-size:1.45rem;letter-spacing:.4em;font-weight:800">
          </div>
          <div class="alert error hidden js-modal-error"></div>
          <button class="btn primary block" type="submit">Подтвердить</button>
        </form>
        <div class="row between" style="margin-top:10px">
          <button class="link-btn" type="button" data-action="resend-otp">Отправить код ещё раз</button>
          <button class="link-btn" type="button" data-action="auth-change-email">Изменить email</button>
        </div>
        <p class="note" style="margin-top:8px">Не пришло письмо? Проверьте папку «Спам». Повторная отправка доступна раз в 60 секунд.</p>`;
    }
    const isReg = m.step === 'register';
    return `<h2>${isReg ? 'Регистрация в VibeMusic' : 'Вход в VibeMusic'}</h2>
      <p class="note" style="margin-top:4px">${isReg
        ? 'После регистрации на почту придёт код подтверждения. Пароль — не короче 6 символов.'
        : 'Введите почту и пароль. Мы отправим код подтверждения на почту.'}</p>
      <div class="auth-tabs" style="margin-top:12px">
        <button type="button" class="${!isReg ? 'active' : ''}" data-action="auth-tab" data-tab="login">Вход</button>
        <button type="button" class="${isReg ? 'active' : ''}" data-action="auth-tab" data-tab="register">Регистрация</button>
      </div>
      <button class="btn block" type="button" data-action="google-sign-in" style="margin-top:12px">Продолжить с Google</button>
      <p class="note" style="margin-top:6px">Либо используйте вход по email и паролю.</p>
      <form class="stack" data-form="${isReg ? 'register' : 'login'}" style="margin-top:12px">
        <div class="field"><label>Email</label>
          <input class="input" name="email" type="email" autocomplete="email" required placeholder="you@example.com"></div>
        ${isReg ? `<div class="field"><label>Логин (@username)</label>
          <input class="input" name="username" type="text" autocomplete="username" required minlength="3" maxlength="24"
            pattern="[A-Za-z0-9_.]{3,24}" placeholder="vibemusic_fan"></div>
          <div class="field"><label>Отображаемое имя</label>
          <input class="input" name="displayName" type="text" maxlength="40" placeholder="Как вас показывать"></div>` : ''}
        <div class="field"><label>Пароль</label>
          <input class="input" name="password" type="password" autocomplete="${isReg ? 'new-password' : 'current-password'}"
            required minlength="6" placeholder="••••••••"></div>
        <div class="alert error hidden js-modal-error"></div>
        <button class="btn primary block" type="submit">${isReg ? 'Создать аккаунт' : 'Войти и получить код 2FA'}</button>
      </form>
      ${!isReg ? '<p class="note" style="margin-top:9px">Забыли пароль? Восстановление — через поддержку в Telegram.</p>' : ''}
      <p class="note" style="margin-top:8px">Продолжая, вы соглашаетесь с правилами VibeMusic.</p>`;
  }

  function publishHtml() {
    return `<h2>Выложить трек в общий чарт</h2>
      <p class="note" style="margin-top:4px">Трек увидят все пользователи после модерации. Имена популярных артистов защищены от подделок.</p>
      <form class="stack" data-form="publish-form" style="margin-top:12px">
        <div class="field"><label>Название трека</label>
          <input class="input" name="title" required minlength="2" maxlength="100" placeholder="Название"></div>
        <div class="field"><label>Артист / автор</label>
          <input class="input" name="artist" required minlength="2" maxlength="80" placeholder="Ваш псевдоним"></div>
        <div class="field"><label>Жанр</label>
          <input class="input" name="genre" maxlength="40" placeholder="Независимый"></div>
        <div class="field"><label>Описание</label>
          <textarea class="textarea" name="description" maxlength="500" placeholder="О треке (необязательно)"></textarea></div>
        <div class="field"><label>Ссылка на соцсеть автора</label>
          <input class="input" name="socialLink" type="url" placeholder="https://t.me/…"></div>
        <div class="field"><label>Аудиофайл (MP3/M4A/WAV, до 60 МБ)</label>
          <input class="input" name="audio" type="file" accept="audio/*" required></div>
        <div class="field"><label>Обложка (необязательно, до 8 МБ)</label>
          <input class="input" name="cover" type="file" accept="image/*"></div>
        <div class="alert error hidden js-modal-error"></div>
        <button class="btn primary block" type="submit">${icon('upload')} Опубликовать</button>
        <p class="note">Нажимая «Опубликовать», вы подтверждаете, что трек ваш или у вас есть права на публикацию.</p>
      </form>`;
  }

  function profileEditHtml() {
    const p = VM.profile || {};
    return `<h2>Редактировать профиль</h2>
      <form class="stack" data-form="profile-form" style="margin-top:12px">
        <div class="field"><label>Логин (@username)</label>
          <input class="input" name="username" required minlength="3" maxlength="24" pattern="[A-Za-z0-9_.]{3,24}" value="${esc(p.username || '')}"></div>
        <div class="field"><label>Отображаемое имя</label>
          <input class="input" name="display_name" required maxlength="40" value="${esc(p.displayName || '')}"></div>
        <div class="field"><label>О себе</label>
          <textarea class="textarea" name="bio" maxlength="200" placeholder="Пара слов о себе">${esc(p.bio || '')}</textarea></div>
        <div class="field"><label>Новый аватар (необязательно, до 5 МБ)</label>
          <input class="input" name="avatar" type="file" accept="image/*"></div>
        <label class="switch"><input type="checkbox" name="share_listening" ${p.shareListening !== false ? 'checked' : ''}> Показывать друзьям, что я слушаю</label>
        <div class="alert error hidden js-modal-error"></div>
        <button class="btn primary block" type="submit">Сохранить профиль</button>
      </form>
      <p class="note" style="margin-top:8px">Ваш публичный ID: <b>${esc(p.publicId || 'VM-...')}</b> (генерируется автоматически и не меняется).</p>`;
  }

  function reportHtml(m) {
    const t = (VM.state.community.items || []).find((x) => x.id === m.trackId);
    return `<h2>Пожаловаться на трек</h2>
      ${t ? `<p class="note" style="margin-top:4px">${esc(t.artist)} — ${esc(t.title)}</p>` : ''}
      <form class="stack" data-form="report-form" style="margin-top:12px">
        <div class="field"><label>Причина</label>
          <select class="select" name="reason">
            <option value="Подделка под известного артиста / фейк">Подделка под известного артиста / фейк</option>
            <option value="Нарушение авторских прав">Нарушение авторских прав</option>
            <option value="Спам или реклама">Спам или реклама</option>
            <option value="Оскорбительное содержание">Оскорбительное содержание</option>
            <option value="Другое">Другое</option>
          </select></div>
        <div class="alert error hidden js-modal-error"></div>
        <button class="btn primary block" type="submit">Отправить жалобу</button>
      </form>
      <p class="note" style="margin-top:8px">При 3 жалобах трек автоматически скрывается на модерацию.</p>`;
  }

  function deleteAccountHtml() {
    return `<h2 style="color:#f87171">Удалить аккаунт навсегда?</h2>
      <div class="alert error" style="margin-top:9px">Профиль, друзья, сообщения и публикации будут удалены без возможности восстановления.</div>
      <form class="stack" data-form="delete-account-form" style="margin-top:12px">
        <div class="field"><label>Введите слово <b>УДАЛИТЬ</b> для подтверждения</label>
          <input class="input" name="confirm" required autocomplete="off" placeholder="УДАЛИТЬ"></div>
        <div class="alert error hidden js-modal-error"></div>
        <button class="btn danger block" type="submit">${icon('trash')} Удалить аккаунт</button>
        <button class="btn block" type="button" data-action="modal-close">Отмена</button>
      </form>`;
  }

  function shareTrackHtml(m) {
    const t = m.track;
    const payload = sharePayload(t);
    const art = /^https?:/i.test(t.artworkUrl || '') ? `<img src="${esc(t.artworkUrl)}" alt="">` : icon('music');
    return `<h2>Поделиться треком</h2>
      <div class="row" style="padding:10px;border-radius:14px;background:var(--card);border:1px solid var(--line);margin-top:10px">
        <div class="artwork">${art}</div>
        <div class="grow">
          <div class="track-title">${esc(t.title)}</div>
          <div class="track-artist">${esc(t.artist)}${t.source ? ' • ' + esc(t.source) : ''}</div>
        </div>
      </div>
      <div class="row wrap" style="margin-top:9px">
        <button class="btn small" type="button" data-action="copy-modal-text" data-text="${esc(JSON.stringify(payload))}">${icon('copy')} Копировать трек</button>
      </div>
      ${friendsBlock('send-track-to', m)}
      <div style="margin-top:12px"><button class="btn block" type="button" data-action="modal-close">Закрыть</button></div>`;
  }

  function shareThemeHtml(m) {
    const code = m.code || VM.exportVm2(VM.state.theme);
    return `<h2>Поделиться темой VM2</h2>
      <textarea class="textarea mono" readonly rows="3" style="margin-top:10px">${esc(code)}</textarea>
      <div class="row wrap" style="margin-top:9px">
        <button class="btn small" type="button" data-action="copy-modal-text" data-text="${esc(code)}">${icon('copy')} Копировать VM2</button>
      </div>
      ${friendsBlock('send-theme-to', m)}
      <div style="margin-top:12px"><button class="btn block" type="button" data-action="modal-close">Закрыть</button></div>`;
  }

  function installHelpHtml() {
    return `<h2>Установка VibeMusic</h2>
      <div class="stack" style="margin-top:11px">
        <div class="card tight"><h3>iPhone / iPad (Safari)</h3>
          <p class="note" style="margin-top:5px">1. Откройте сайт в <b>Safari</b>.<br>2. Нажмите «Поделиться» <b>⎋</b>.<br>3. Выберите «На экран “Домой”» → «Добавить».<br>Приложение откроется на весь экран, без сертификатов и 7-дневного переподписания. Управление с экрана блокировки работает через Media Session.</p></div>
        <div class="card tight"><h3>Android (Chrome / Яндекс)</h3>
          <p class="note" style="margin-top:5px">Меню браузера <b>⋮</b> → «Установить приложение» или «Добавить на главный экран».</p></div>
        <div class="card tight"><h3>Компьютер (Chrome / Edge)</h3>
          <p class="note" style="margin-top:5px">Иконка установки в адресной строке → «Установить VibeMusic».</p></div>
        <div class="alert info">PWA кэширует интерфейс для офлайна (Service Worker), но поиск, чарты и чат требуют интернет.</div>
        ${VM.state.installPrompt ? '<button class="btn primary block" type="button" data-action="install-from-modal">Установить сейчас</button>' : ''}
        <button class="btn block" type="button" data-action="modal-close">Понятно</button>
      </div>`;
  }

  function aboutHtml() {
    return `<h2>О VibeMusic PWA</h2>
      <p class="note" style="margin-top:6px">Версия ${VM.APP_VERSION}. Лёгкий мобильный плеер, устанавливаемый на iPhone и Android как PWA.</p>
      <div class="stack" style="gap:0;margin-top:10px">
        <div class="kv"><span>Чарты</span><span>iTunes / Apple Music топ-50</span></div>
        <div class="kv"><span>Поиск</span><span>iTunes (превью 30 сек)</span></div>
        <div class="kv"><span>Общий чарт</span><span>Загрузка треков авторов</span></div>
        <div class="kv"><span>Аккаунт</span><span>Email + 2FA OTP</span></div>
        <div class="kv"><span>ID профиля</span><span>VM-XXXXXX</span></div>
        <div class="kv"><span>Темы</span><span>Совместимы между платформами</span></div>
        <div class="kv"><span>Экран блокировки</span><span>Media Session API</span></div>
      </div>
      <div class="row wrap" style="margin-top:12px">
        <button class="btn small primary" type="button" data-action="check-app-update">${icon('refresh')} Проверить обновления</button>
        <button class="btn small" type="button" data-action="open-telegram">${icon('telegram')} Поддержка @VAYRO012</button>
        <button class="btn small" type="button" data-action="open-install-help">${icon('install')} Как установить</button>
      </div>
      <div style="margin-top:12px"><button class="btn block" type="button" data-action="modal-close">Закрыть</button></div>`;
  }

  function html(m) {
    if (!m) return '';
    let body = '';
    let label = 'VibeMusic';
    switch (m.type) {
      case 'auth': body = authHtml(m); label = 'Аккаунт VibeMusic'; break;
      case 'publish': body = publishHtml(); label = 'Выложить трек'; break;
      case 'profile-edit': body = profileEditHtml(); label = 'Профиль'; break;
      case 'report': body = reportHtml(m); label = 'Жалоба'; break;
      case 'delete-account': body = deleteAccountHtml(); label = 'Удаление аккаунта'; break;
      case 'share-track': body = shareTrackHtml(m); label = 'Поделиться треком'; break;
      case 'share-theme': body = shareThemeHtml(m); label = 'Поделиться темой'; break;
      case 'install-help': body = installHelpHtml(); label = 'Установка'; break;
      case 'about': body = aboutHtml(); label = 'О приложении'; break;
      case 'wrapped':
        body = VM.listeningTools.wrappedHtml(VM.collection.getHistory(), VM.listeningStats.getData(), m.days || 30, esc);
        label = 'Vibe Wrapped'; break;
      case 'ambient': body = VM.listeningTools.ambientHtml(VM.ambientMixer, esc); label = 'Фоновые звуки'; break;
      case 'raw': body = m.html || ''; label = m.label || 'Исполнитель'; break;
      default: body = '';
    }
    return `<div class="sheet-backdrop"><div class="sheet" role="dialog" aria-modal="true" aria-label="${esc(label)}">${body}</div></div>`;
  }
  modals.html = html;

  function render() {
    const root = document.getElementById('modal-root');
    if (!root) return;
    const m = VM.state.modal;
    root.innerHTML = m ? html(m) : '';
  }
  modals.render = render;

  function openAuth(mode) {
    open({ type: 'auth', step: mode === 'register' ? 'register' : 'login', mode: 'login', email: '', meta: null });
  }
  modals.openAuth = openAuth;

  async function openShareTrack(track) {
    if (!track) { VM.toast('Нет трека для отправки', true); return; }
    let friends = [];
    if (VM.isLoggedIn()) {
      friends = (VM.state.social.items || []).filter((x) => x.status === 'ACCEPTED');
      if (!VM.state.social.loaded) {
        try {
          const items = await VM.fetchFriends();
          VM.state.social.items = items;
          VM.state.social.loaded = true;
          friends = items.filter((x) => x.status === 'ACCEPTED');
        } catch (_) {}
      }
    }
    open({ type: 'share-track', track, friends });
  }
  modals.openShareTrack = openShareTrack;

  async function openShareTheme() {
    let friends = [];
    if (VM.isLoggedIn()) {
      friends = (VM.state.social.items || []).filter((x) => x.status === 'ACCEPTED');
      if (!VM.state.social.loaded) {
        try {
          const items = await VM.fetchFriends();
          VM.state.social.items = items;
          VM.state.social.loaded = true;
          friends = items.filter((x) => x.status === 'ACCEPTED');
        } catch (_) {}
      }
    }
    open({ type: 'share-theme', code: VM.exportVm2(VM.state.theme), friends });
  }
  modals.openShareTheme = openShareTheme;

  async function resendOtp(btn) {
    const m = st().modal;
    if (!m || m.type !== 'auth' || m.step !== 'otp') return;
    busy(btn, true, 'Отправляем…');
    try {
      await VM.api('/auth/v1/otp', { method: 'POST', auth: false, body: { email: m.email, create_user: m.mode === 'signup' } });
      VM.toast('Код отправлен повторно на ' + m.email);
    } catch (e) {
      setError(e.message || 'Не удалось отправить код');
      VM.toast(e.message || 'Не удалось отправить код', true);
    } finally { busy(btn, false); }
  }
  modals.resendOtp = resendOtp;

  async function audioDurationMs(file) {
    return new Promise((resolve) => {
      let done = false;
      const finish = (v) => { if (!done) { done = true; resolve(v); } };
      try {
        const url = URL.createObjectURL(file);
        const a = new Audio();
        const timer = setTimeout(() => { try { URL.revokeObjectURL(url); } catch (_) {} finish(0); }, 4500);
        a.preload = 'metadata';
        a.onloadedmetadata = () => {
          clearTimeout(timer);
          const ms = isFinite(a.duration) ? Math.round(a.duration * 1000) : 0;
          try { URL.revokeObjectURL(url); } catch (_) {}
          finish(ms);
        };
        a.onerror = () => { clearTimeout(timer); try { URL.revokeObjectURL(url); } catch (_) {} finish(0); };
        a.src = url;
      } catch (_) { finish(0); }
    });
  }

  async function onSubmit(kind, form) {
    if (kind === 'login') {
      const fd = new FormData(form);
      const btn = form.querySelector('button[type=submit]');
      busy(btn, true, 'Проверяем пароль…'); setError('');
      try {
        const res = await VM.login({ email: fd.get('email'), password: fd.get('password') });
        open({ type: 'auth', step: 'otp', mode: res.mode, email: res.email, meta: null });
        VM.toast('Код подтверждения отправлен на ' + res.email);
      } catch (e) { setError(e.message || String(e)); VM.toast(e.message || 'Ошибка входа', true); busy(btn, false); }
      return true;
    }
    if (kind === 'register') {
      const fd = new FormData(form);
      const btn = form.querySelector('button[type=submit]');
      busy(btn, true, 'Создаём аккаунт…'); setError('');
      const meta = { username: String(fd.get('username') || '').trim(), displayName: String(fd.get('displayName') || '').trim() };
      try {
        const res = await VM.signUp({ email: fd.get('email'), password: fd.get('password'), username: meta.username, displayName: meta.displayName || meta.username });
        if (res.step === 'done') {
          close();
          app().afterLogin();
          VM.toast('Аккаунт создан! Ваш ID: ' + ((VM.profile && VM.profile.publicId) || 'VM-...'));
        } else {
          open({ type: 'auth', step: 'otp', mode: 'signup', email: res.email, meta });
          VM.toast('Код подтверждения отправлен на ' + res.email);
        }
      } catch (e) { setError(e.message || String(e)); VM.toast(e.message || 'Ошибка регистрации', true); busy(btn, false); }
      return true;
    }
    if (kind === 'verify-otp') {
      const fd = new FormData(form);
      const m = st().modal;
      const btn = form.querySelector('button[type=submit]');
      busy(btn, true, 'Подтверждаем…'); setError('');
      try {
        const profile = await VM.verifyOtp({ email: m.email, code: fd.get('code'), mode: m.mode, meta: m.meta });
        close();
        app().afterLogin();
        VM.toast('Добро пожаловать, ' + ((profile && profile.displayName) || '') + '! ID: ' + ((profile && profile.publicId) || 'VM-...'));
      } catch (e) { setError(e.message || String(e)); VM.toast(e.message || 'Неверный код', true); busy(btn, false); }
      return true;
    }
    if (kind === 'publish-form') {
      const fd = new FormData(form);
      const btn = form.querySelector('button[type=submit]');
      const audio = fd.get('audio');
      const cover = fd.get('cover');
      if (!(audio instanceof File) || !audio.size) { setError('Выберите аудиофайл трека'); return true; }
      busy(btn, true, 'Загружаем и публикуем…'); setError('');
      try {
        const durationMs = await audioDurationMs(audio);
        await VM.publishTrack({
          title: fd.get('title'), artist: fd.get('artist'), genre: fd.get('genre'),
          description: fd.get('description'), socialLink: fd.get('socialLink'),
          audioBlob: audio, audioName: audio.name, audioType: audio.type || 'audio/mpeg',
          coverBlob: (cover instanceof File && cover.size) ? cover : null,
          coverName: cover && cover.name, coverType: cover && cover.type,
          durationMs,
        });
        close();
        VM.toast('Трек отправлен на модерацию. После проверки он появится в общем чарте.');
        app().loadCommunity();
      } catch (e) { setError(e.message || String(e)); VM.toast(e.message || 'Не удалось опубликовать', true); busy(btn, false); }
      return true;
    }
    if (kind === 'profile-form') {
      const fd = new FormData(form);
      const btn = form.querySelector('button[type=submit]');
      const avatar = fd.get('avatar');
      busy(btn, true, 'Сохраняем…'); setError('');
      try {
        if (avatar instanceof File && avatar.size) await VM.uploadAvatar(avatar);
        const shareBox = form.querySelector('[name=share_listening]');
        await VM.updateProfile({
          username: fd.get('username'), displayName: fd.get('display_name'),
          bio: fd.get('bio'), shareListening: !!(shareBox && shareBox.checked),
        });
        close();
        app().render();
        VM.toast('Профиль сохранён');
        if (st().route === 'social') app().loadSocial();
      } catch (e) { setError(e.message || String(e)); VM.toast(e.message || 'Ошибка сохранения', true); busy(btn, false); }
      return true;
    }
    if (kind === 'report-form') {
      const fd = new FormData(form);
      const m = st().modal;
      const btn = form.querySelector('button[type=submit]');
      busy(btn, true, 'Отправляем…'); setError('');
      try {
        await VM.reportTrack(m.trackId, fd.get('reason'));
        close();
        VM.toast('Жалоба отправлена. При 3 жалобах трек скрывается автоматически.');
      } catch (e) { setError(e.message || String(e)); VM.toast(e.message || 'Ошибка', true); busy(btn, false); }
      return true;
    }
    if (kind === 'delete-account-form') {
      const fd = new FormData(form);
      const btn = form.querySelector('button[type=submit]');
      if (String(fd.get('confirm') || '').trim().toUpperCase() !== 'УДАЛИТЬ') {
        setError('Введите слово УДАЛИТЬ для подтверждения');
        return true;
      }
      busy(btn, true, 'Удаляем аккаунт…'); setError('');
      try {
        await VM.deleteAccount();
        close();
        app().resetSocial();
        if (st().route === 'chat' || st().route === 'social') app().navigate('home');
        else app().render();
        VM.toast('Аккаунт удалён');
      } catch (e) { setError(e.message || String(e)); VM.toast(e.message || 'Не удалось удалить аккаунт', true); busy(btn, false); }
      return true;
    }
    return false;
  }
  modals.onSubmit = onSubmit;

  // ---------- Artist detail modal (multi-source tracks + split collaborators) ----------
  VM.openArtistModal = async function (artistName) {
    const clean = String(artistName || '').trim();
    if (!clean) return;
    const norm = (s) => String(s || '').trim().toLowerCase();
    const target = norm(clean);
    const matchesArtist = (raw) => {
      const parts = VM.splitArtists ? VM.splitArtists(raw) : [raw];
      return parts.some((p) => norm(p) === target);
    };
    const localFavs = (VM.collection && VM.collection.getFavorites ? VM.collection.getFavorites() : []).filter((t) => matchesArtist(t.artist));
    const localHist = (VM.collection && VM.collection.getHistory ? VM.collection.getHistory() : []).filter((t) => matchesArtist(t.artist));
    const renderBody = (online, loading) => {
      const rows = (list, tag) => list.map((t) => `
        <div class="track-row" style="margin:6px 0">
          <div class="track-meta">
            <div class="track-title">${esc(t.title || 'Без названия')}</div>
            <div class="track-artist">${VM.views && VM.views.renderClickableArtists ? VM.views.renderClickableArtists(t.artist) : esc(t.artist || '')}${tag ? ' • ' + esc(tag) : ''}</div>
          </div>
          <div class="track-actions">
            <button class="play-mini" type="button" data-artist-play-id="${esc(t.id || '')}" aria-label="Слушать">${VM.icon('play')}</button>
          </div>
        </div>`).join('');
      return `
        <div class="modal-head"><h3>${esc(clean)}</h3><button class="icon-btn" type="button" data-action="modal-close">${VM.icon('close')}</button></div>
        <div style="max-height:62vh;overflow:auto;padding-right:4px">
          ${localFavs.length ? `<h4 style="margin:8px 0 4px">В избранном (${localFavs.length})</h4>${rows(localFavs, 'Избранное')}` : ''}
          ${loading ? '<p class="note" style="margin:12px 0">Ищем треки на всех площадках…</p>' : ''}
          ${!loading && online.length ? `<h4 style="margin:12px 0 4px">Треки онлайн (${online.length})</h4>${rows(online, '')}` : ''}
          ${!loading && !online.length && !localFavs.length ? '<p class="note">Треки этого исполнителя пока не найдены.</p>' : ''}
        </div>`;
    };
    let mergedPool = localFavs.concat(localHist);
    const mount = (online, loading) => {
      open({ type: 'raw', html: renderBody(online, loading) });
      const root = document.querySelector('#modal-root');
      if (!root) return;
      root.querySelectorAll('[data-artist-play-id]').forEach((btn) => {
        btn.addEventListener('click', () => {
          const id = btn.getAttribute('data-artist-play-id');
          const track = mergedPool.find((x) => String(x.id || '') === id);
          if (track) {
            VM.playQueue([track], 0);
            close();
          }
        });
      });
    };
    mount([], true);
    try {
      const music = VM.music;
      const results = await Promise.all([
        music && music.search ? music.search(clean, 'all').catch(() => []) : [],
        music && music.search ? music.search(clean, 'soundcloud').catch(() => []) : [],
        music && music.search ? music.search(clean, 'youtube').catch(() => []) : [],
      ]);
      const seen = new Set();
      const online = results.flat().filter((t) => {
        if (!t || !t.title) return false;
        const ok = matchesArtist(t.artist) || String(t.artist || '').toLowerCase().includes(target) || String(t.title || '').toLowerCase().includes(target);
        if (!ok) return false;
        const k = norm(t.title) + '|' + norm(t.artist);
        if (seen.has(k)) return false;
        seen.add(k);
        return true;
      }).slice(0, 40);
      mergedPool = localFavs.concat(online).concat(localHist);
      mount(online, false);
    } catch (_) {
      mount([], false);
    }
  };
})();
