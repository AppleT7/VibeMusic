/* VibeMusic PWA — detect published versions and safely refresh the cached app shell. */
(() => {
  'use strict';
  const VM = (window.VM = window.VM || {});
  let attached = false;
  let dismissedVersion = '';

  function isNewerVersion(candidate, current) {
    const parse = (value) => {
      const parts = String(value || '').split('.');
      if (parts.length !== 3) return null;
      const numbers = parts.map((part) => Number(part));
      if (!numbers.every((part, index) =>
        Number.isSafeInteger(part) && part >= 0 && String(part) === parts[index]
      )) return null;
      return numbers;
    };

    const next = parse(candidate);
    const installed = parse(current);
    if (!next || !installed) return false;
    for (let index = 0; index < 3; index += 1) {
      if (next[index] !== installed[index]) return next[index] > installed[index];
    }
    return false;
  }

  function showUpdateNotice(latestVersion = '') {
    if (!document.body || document.getElementById('vm-update-notice')) return;
    if (latestVersion && latestVersion === dismissedVersion) return;

    const notice = document.createElement('aside');
    notice.id = 'vm-update-notice';
    notice.className = 'vm-update-notice';
    notice.setAttribute('role', 'status');
    notice.setAttribute('aria-live', 'polite');

    const icon = document.createElement('div');
    icon.className = 'vm-update-notice__icon';
    icon.setAttribute('aria-hidden', 'true');
    icon.textContent = '↻';

    const copy = document.createElement('div');
    copy.className = 'vm-update-notice__copy';
    const title = document.createElement('strong');
    title.textContent = 'Вышло обновление VibeMusic';
    const description = document.createElement('span');
    description.textContent = latestVersion
      ? `Доступна версия ${latestVersion}. Нажмите «Обновить», чтобы загрузить её.`
      : 'Новая версия приложения готова. Обновите VibeMusic, чтобы использовать её.';
    copy.append(title, description);

    const actions = document.createElement('div');
    actions.className = 'vm-update-notice__actions';
    const later = document.createElement('button');
    later.type = 'button';
    later.className = 'vm-update-notice__later';
    later.textContent = 'Позже';
    const apply = document.createElement('button');
    apply.type = 'button';
    apply.className = 'vm-update-notice__apply';
    apply.textContent = 'Обновить';

    later.addEventListener('click', () => {
      dismissedVersion = latestVersion;
      notice.remove();
    });

    apply.addEventListener('click', () => {
      if (!navigator.onLine) {
        description.textContent = 'Для обновления подключитесь к интернету и попробуйте снова.';
        return;
      }

      apply.disabled = true;
      apply.textContent = 'Обновляем…';
      const controller = navigator.serviceWorker && navigator.serviceWorker.controller;
      if (!controller || typeof MessageChannel === 'undefined') {
        window.location.reload();
        return;
      }

      // Stage the new shell before reloading. The active worker otherwise
      // serves cached JavaScript first and only downloads new files in the
      // background, which can make a version-only release appear stuck.
      const channel = new MessageChannel();
      channel.port1.onmessage = (event) => {
        if (event.data && event.data.ok === true) {
          window.location.reload();
          return;
        }
        description.textContent = 'Не удалось скачать новую версию. Старая версия сохранена — проверьте интернет и попробуйте ещё раз.';
        apply.disabled = false;
        apply.textContent = 'Обновить';
      };
      channel.port1.onmessageerror = () => {
        description.textContent = 'Не удалось подтвердить загрузку обновления. Старая версия приложения сохранена.';
        apply.disabled = false;
        apply.textContent = 'Обновить';
      };
      try {
        controller.postMessage('REFRESH_APP_CACHE', [channel.port2]);
      } catch (_) {
        description.textContent = 'Не удалось начать обновление. Старая версия приложения сохранена.';
        apply.disabled = false;
        apply.textContent = 'Обновить';
      }
    });

    actions.append(later, apply);
    notice.append(icon, copy, actions);
    document.body.appendChild(notice);
  }

  async function checkPublishedVersion() {
    const installedVersion = String(VM.APP_VERSION || '').trim();
    try {
      const response = await fetch('./version.json', {
        cache: 'no-store',
        headers: { Accept: 'application/json' },
      });
      if (!response.ok) return { status: 'error' };
      const payload = await response.json();
      const latestVersion = typeof payload.version === 'string' ? payload.version.trim() : '';
      if (isNewerVersion(latestVersion, installedVersion)) {
        if (dismissedVersion && dismissedVersion !== latestVersion) {
          dismissedVersion = '';
        }
        showUpdateNotice(latestVersion);
        return { status: 'available', latestVersion };
      }
      return { status: 'up-to-date', version: installedVersion };
    } catch (_) {
      // Offline launches and older deployments without version.json remain usable.
      return { status: 'error' };
    }
  }

  VM.isNewerVersion = isNewerVersion;
  VM.checkForAppUpdate = async () => {
    if ('serviceWorker' in navigator && typeof navigator.serviceWorker.getRegistration === 'function') {
      try {
        const reg = await navigator.serviceWorker.getRegistration();
        if (reg && typeof reg.update === 'function') reg.update().catch(() => {});
      } catch (_) {}
    }
    return checkPublishedVersion();
  };

  VM.attachUpdateNotice = (registration) => {
    if (attached || !registration || !('serviceWorker' in navigator)) return;
    attached = true;

    // The first controller on a fresh install is not an update.
    let hasControlledBefore = Boolean(navigator.serviceWorker.controller);
    navigator.serviceWorker.addEventListener('controllerchange', () => {
      if (!hasControlledBefore) {
        hasControlledBefore = true;
        return;
      }
      showUpdateNotice();
    });

    // Check both the worker script and the public release version. A release
    // that changes only release-version.txt must still be detected.
    const checkForUpdate = () => {
      if (document.visibilityState === 'hidden') return;
      registration.update().catch(() => {});
      checkPublishedVersion();
    };
    checkForUpdate();
    window.addEventListener('focus', checkForUpdate);
    document.addEventListener('visibilitychange', checkForUpdate);
  };
})();
