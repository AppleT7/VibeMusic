/* VibeMusic PWA — announce a newly activated app shell and let the user reload. */
(() => {
  'use strict';
  const VM = (window.VM = window.VM || {});
  let attached = false;

  function showUpdateNotice() {
    if (!document.body || document.getElementById('vm-update-notice')) return;

    const notice = document.createElement('aside');
    notice.id = 'vm-update-notice';
    notice.className = 'vm-update-notice';
    notice.setAttribute('role', 'status');
    notice.setAttribute('aria-live', 'polite');
    notice.innerHTML = `
      <div class="vm-update-notice__icon" aria-hidden="true">↻</div>
      <div class="vm-update-notice__copy">
        <strong>Вышло обновление VibeMusic</strong>
        <span>Новая версия уже загружена. Обновите приложение, чтобы использовать её.</span>
      </div>
      <div class="vm-update-notice__actions">
        <button type="button" class="vm-update-notice__later">Позже</button>
        <button type="button" class="vm-update-notice__apply">Обновить</button>
      </div>`;

    notice.querySelector('.vm-update-notice__later')?.addEventListener('click', () => notice.remove());
    notice.querySelector('.vm-update-notice__apply')?.addEventListener('click', () => {
      window.location.reload();
    });
    document.body.appendChild(notice);
  }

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

    // Ask the browser to check for a new worker on launch and when the app
    // returns to the foreground. The worker installs the new cached shell.
    const checkForUpdate = () => {
      if (document.visibilityState === 'hidden') return;
      registration.update().catch(() => {});
    };
    checkForUpdate();
    window.addEventListener('focus', checkForUpdate);
    document.addEventListener('visibilitychange', checkForUpdate);
  };
})();
