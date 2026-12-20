# VibeMusic

Бесплатный музыкальный плеер с онлайн-поиском, скачиванием треков для офлайна, чартами, социальными функциями и гибкой кастомизацией интерфейса.

Доступен на **Android**, **Windows**, **Linux**, **iPhone (веб-версия и IPA)** и в любом браузере.

---

## Скачать и открыть

**Веб-версия:** [Открыть VibeMusic в браузере](https://applet7.github.io/VibeMusic/)

| Платформа | Как установить |
|---|---|
| **Android** | Скачай `.apk` со страницы [GitHub Releases](https://github.com/AppleT7/VibeMusic/releases/latest) и установи на телефон |
| **Windows** | Скачай `.exe` или `.msi` со страницы [GitHub Releases](https://github.com/AppleT7/VibeMusic/releases/latest) |
| **Linux** | Скачай `.AppImage` или `.deb` со страницы [GitHub Releases](https://github.com/AppleT7/VibeMusic/releases/latest) |
| **iPhone / iPad (без App Store)** | Открой [веб-версию](https://applet7.github.io/VibeMusic/) в Safari → **«Поделиться» → «На экран Домой»** |
| **iPhone / iPad (IPA)** | Скачай `VibeMusic-iOS-unsigned.ipa` в [GitHub Releases](https://github.com/AppleT7/VibeMusic/releases/latest) и установи по [инструкции](ios/SIDELOAD_IOS.md) |

---

## Основные возможности

- **Онлайн и офлайн музыка** — поиск треков, прослушивание в фоне, сохранение на устройство и работа с локальной медиатекой (`FLAC`, `MP3`, `M4A`, `WAV`).
- **Чарты и «Моя Волна»** — чарты мира и РФ с фильтрами по площадкам и периоду, персональные рекомендации, отдельная лента с треками независимых авторов.
- **Кастомизация интерфейса и плеер как конструктор** — 5 стилей оформления (VibeMusic, Яндекс Музыка, Apple Music, Spotify, Deezer), свои цвета, шрифты, иконка приложения, живой визуализатор и свободный редактор расположения элементов плеера с перетаскиванием по экрану, размером и прозрачностью. Готовым оформлением можно делиться с друзьями кодом темы.
- **Тексты песен и клипы** — синхронизированный текст с подсветкой строк, встроенный перевод прямо в плеере и подбор клипов к трекам.
- **Звук и удобные режимы** — параметрический эквалайзер, фоновые звуки (дождь, винил), обрезка рингтонов, режим «За рулём», таймер сна, Vibe Jam и перенос музыки по Wi-Fi с ПК.
- **Аккаунты, друзья и чат** — вход по почте с 2FA или через Google, уникальный ID вида `VM-XXXXXX`, визитки профиля, добавление друзей, обмен треками и темами в чате, публикация своих треков.

---

## Поддержка и обратная связь

По вопросам, ошибкам и идеям — Telegram [@VAYRO012](https://t.me/VAYRO012).

Поддержать автора: [Boosty](https://boosty.to/vibemusic) — добровольная поддержка разработки VibeMusic.

---

<details>
<summary>Для разработчиков: сборка из исходников</summary>

1. Для облачных функций скопируйте `local.properties.example` → `local.properties` и заполните ключи Supabase (и при необходимости выполните `supabase_schema.sql` в SQL Editor своего проекта Supabase).

- **Android:**
  ```bash
  gradle assembleDebug assembleRelease --no-daemon
  ```
- **Desktop (Windows / Linux):**
  ```bash
  cd desktop
  gradle packageDeb packageAppImageFile --no-daemon   # Linux (.deb / .AppImage)
  gradle packageMsi packageExe --no-daemon            # Windows (.msi / .exe)
  ```
- **Web / PWA:**
  ```bash
  cd web-pwa && python3 -m http.server 8765
  ```
  *(Шаблон конфигурации — `web-pwa/config.example.js`.)*
- **iOS (macOS + XcodeGen):**
  ```bash
  cd ios && xcodegen generate
  ```

</details>
