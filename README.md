# Antigravity Remote

> [!IMPORTANT]
> **This project is frozen and closed.** On December 21, 2026 Google released the [official Antigravity app for Android and iPhone](https://9to5google.com/2026/12/21/google-antigravity-android-iphone/), so this unofficial client is no longer needed.
> There will be no new versions, fixes or support. The code and the last release stay available as is.
>
> 🇺🇦 **Проєкт заморожено й закрито.** 21 грудня 2026 року Google випустила офіційний застосунок Antigravity для Android та iPhone. Нових версій, виправлень і підтримки не буде, код і останній випуск залишаються доступними.
>
> 🇷🇺 **Проект заморожен и закрыт.** 21 декабря 2026 года Google выпустила официальное приложение Antigravity для Android и iPhone. Новых версий, исправлений и поддержки не будет, код и последний выпуск остаются доступны.

Unofficial Android client for Google Antigravity on your PC. Kotlin · Jetpack Compose · Python bridge · part of the BlackFox ecosystem.

## Screenshots

App screens rendered from the source with sample conversations.

<table>
  <tr>
    <td align="center" valign="top"><a href="docs/screenshots/home.png"><img src="docs/screenshots/home.png" width="250" alt="Start screen"></a><br><sub>Start screen</sub></td>
    <td align="center" valign="top"><a href="docs/screenshots/chat.png"><img src="docs/screenshots/chat.png" width="250" alt="Chat with tool calls"></a><br><sub>Chat with tool calls</sub></td>
    <td align="center" valign="top"><a href="docs/screenshots/conversations.png"><img src="docs/screenshots/conversations.png" width="250" alt="Conversations"></a><br><sub>Conversations</sub></td>
  </tr>
  <tr>
    <td align="center" valign="top"><a href="docs/screenshots/models.png"><img src="docs/screenshots/models.png" width="250" alt="Model picker and thinking level"></a><br><sub>Model picker and thinking level</sub></td>
    <td align="center" valign="top"><a href="docs/screenshots/inspector.png"><img src="docs/screenshots/inspector.png" width="250" alt="Session inspector"></a><br><sub>Session inspector</sub></td>
    <td align="center" valign="top"><a href="docs/screenshots/settings.png"><img src="docs/screenshots/settings.png" width="250" alt="Connection settings"></a><br><sub>Connection settings</sub></td>
  </tr>
</table>

## About

**Antigravity Remote** is an unofficial native Android client (Kotlin, Jetpack Compose) for Google Antigravity running on your PC. A small companion bridge on the PC (`bridge/server.py`, Python, no required dependencies) exposes the installed `agy` CLI over HTTP and SSE, so you can talk to the models you are signed into straight from your phone.

- Streaming chat with Markdown, model picker, thinking level, stop and regenerate.
- Conversations: pin, star, rename, delete and search. Preview of the artifacts from Antigravity sessions on the PC.
- Connects over Wi-Fi, Tailscale or USB, finds the bridge on the local network by itself, optional access token.
- Fallbacks: the Google Antigravity Python SDK, or the Gemini API with your own `GEMINI_API_KEY`.

Not affiliated with or endorsed by Google. "Antigravity" and "Gemini" are trademarks of Google LLC.

<details>
<summary>🇺🇦 Про проєкт (українською)</summary>

**Antigravity Remote** це неофіційний нативний Android-клієнт (Kotlin, Jetpack Compose) для Google Antigravity, запущеного на вашому ПК. Невеликий міст-компаньйон на ПК (`bridge/server.py`, Python, без обов'язкових залежностей) відкриває встановлений `agy` CLI через HTTP і SSE, тож ви можете спілкуватися з моделями, в які увійшли, просто з телефона.

- Потоковий чат з Markdown, вибір моделі, рівень міркування, зупинка й повторна генерація.
- Розмови: закріплення, зірочки, перейменування, видалення й пошук. Перегляд артефактів із сесій Antigravity на ПК.
- Підключення через Wi-Fi, Tailscale або USB, міст у локальній мережі знаходиться сам, необов'язковий токен доступу.
- Запасні варіанти: Python SDK Google Antigravity або Gemini API з вашим власним `GEMINI_API_KEY`.

Проєкт не пов'язаний з Google і не схвалений нею. «Antigravity» і «Gemini» є торговими марками Google LLC.

</details>

<details>
<summary>🇷🇺 О проекте (на русском)</summary>

**Antigravity Remote** это неофициальный нативный Android-клиент (Kotlin, Jetpack Compose) для Google Antigravity, запущенного на вашем ПК. Небольшой мост-компаньон на ПК (`bridge/server.py`, Python, без обязательных зависимостей) открывает установленный `agy` CLI через HTTP и SSE, так что с моделями, в которые вы вошли, можно общаться прямо с телефона.

- Потоковый чат с Markdown, выбор модели, уровень рассуждения, остановка и повторная генерация.
- Разговоры: закрепление, звёздочки, переименование, удаление и поиск. Просмотр артефактов из сессий Antigravity на ПК.
- Подключение через Wi-Fi, Tailscale или USB, мост в локальной сети находится сам, необязательный токен доступа.
- Запасные варианты: Python SDK Google Antigravity или Gemini API с вашим собственным `GEMINI_API_KEY`.

Проект не связан с Google и не одобрен ею. «Antigravity» и «Gemini» являются товарными знаками Google LLC.

</details>

## Quick start

On the PC (Python 3.10+, `agy` installed and signed in):

```powershell
python bridge\server.py --port 8787 --workspace D:\Projects --token <your-secret>
```

Build the app (Android SDK required):

```powershell
cd android
.\gradlew assembleDebug
```

Install `android\app\build\outputs\apk\debug\app-debug.apk`, open Settings in the app and enter `http://<PC address>:8787` and the token.

Optional: a `bridge/data/device_binding.json` file present at build time bakes the PC address and token into the APK. Never share an APK built that way, because it contains your token.

> [!NOTE]
> **🇬🇧 A note from the author**
>
> Hi to anyone who clicked the wrong link and ended up here. I'm a beginner "vibe coder" (lol) from Ukraine, and everything you see here is my new hobby, which I picked up in summer 2026. Fair warning: I build all of this mostly for my own needs. A random idea pops into my head, and I start hammering the keyboard like a maniac at night, while something explodes over the rooftops again.
>
> The big idea: an ecosystem for running and managing LLMs comfortably, using every method available, on a tight budget. Long story short, money's tight. Have you SEEN RAM prices?? :(
>
> I'm not chasing attention or stars, but I'll be glad if any of this turns out useful to someone.

<details>
<summary>🇺🇦 Від автора (українською)</summary>

Привіт тим, хто випадково натиснув не те посилання й опинився тут. Я «вайбкодер»-початківець (лол) з України, і все, що ви тут бачите, це моє нове захоплення, яким я займаюся з літа 2026 року. Одразу попереджаю: усе це я роблю насамперед під власні потреби. Приходить випадкова ідея, і я починаю маніакально гамселити по клавішах уночі, поки над дахом знову щось вибухає.

Головна ідея: екосистема для зручного запуску й керування LLM усіма доступними способами за обмеженого бюджету. Коротше, грошей мало. Ви взагалі бачили ціни на пам'ять?? :(

Я не женуся за увагою та зірочками, але буду радий, якщо мої напрацювання комусь знадобляться.

</details>

<details>
<summary>🇷🇺 От автора (на русском)</summary>

Привет тем, кто случайно нажал не ту ссылку и оказался здесь. Я начинающий «вайб-кодер» (лол) из Украины, и всё, что вы тут видите, это моё новое увлечение, которым я занимаюсь с лета 2026 года. Сразу предупреждаю: всё это я делаю в первую очередь под свои нужды. Приходит случайная идея, и я начинаю маниакально долбить по клавишам ночью, пока над крышей что-то опять взрывается.

Основная идея: экосистема для удобного запуска и управления LLM всеми доступными способами при ограниченном бюджете. Короче, денег мало. Вы вообще видели цены на память?? :(

Я не гонюсь за вниманием и звёздочками, но буду рад, если мои наработки кому-то пригодятся.

</details>

## Download · Завантажити · Скачать

📦 [**APK 1.1.0**](https://github.com/donkon773-afk/Antigravity-Remote/releases/latest) (Android 8+)

- 🇬🇧 Debug-signed build. Allow installs from unknown sources, then open the APK.
- 🇺🇦 Збірка з debug-підписом. Дозвольте встановлення з невідомих джерел і відкрийте APK.
- 🇷🇺 Сборка с debug-подписью. Разрешите установку из неизвестных источников и откройте APK.

## 🦊 BlackFox ecosystem

| Project | What it is |
|---|---|
| [BlackFox Link](https://github.com/donkon773-afk/blackfox-link) | Several PCs as one local AI workstation: one LLM across machines, plus the BFCode agent |
| [BlackFox AI Workstation](https://github.com/donkon773-afk/BlackFoxAI-public) | Web platform for a cluster of local LLMs: hub, node agents, PWA |
| [OnePC Plus](https://github.com/donkon773-afk/OnePC-Plus) | Links your Windows PCs: files, programs, shared compute, remote windows, AI agent |
| [BlackFox Multi-Harness](https://github.com/donkon773-afk/BlackFox-Multi-Harness) | Android remote for Claude Code, Codex, Antigravity and Mistral Vibe on your PC |
| [Antigravity Remote](https://github.com/donkon773-afk/Antigravity-Remote) | Unofficial Android client for Google Antigravity on your PC |

## License

[MIT](LICENSE)
