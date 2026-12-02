# Teleprompter Pro (Android)

**English** · [Русский](README.ru.md) · [Español](README.es.md) · [Français](README.fr.md) · [Deutsch](README.de.md) · [中文](README.zh.md)

Teleprompter for solo filming and streams: scrolling text under a beam-splitter
glass (X/Y/XY mirror, color inversion), a floating window above other apps,
offline voice tracking, a Bluetooth remote (HID) and a web control panel from a
phone or laptop.

## Interface

| Script library | Editor | Prompter |
|---|---|---|
| ![List](docs/images/01-list.png) | ![Editor](docs/images/02-editor.png) | ![Prompter](docs/images/03-prompter.png) |
| **Web remote (QR)** | **Web panel** | **Settings** |
| ![QR](docs/images/04-web-dialog.png) | ![Panel](docs/images/05-web-panel.png) | ![Settings](docs/images/06-settings.png) |

Full feature guide — [docs/GUIDE.md](docs/GUIDE.md).

## Build

Requirements: JDK 17, Android SDK with platform `android-37.2` (compileSdk 37 + minor 2), minSdk 26.

```powershell
# Windows
.\gradlew.bat assembleDebug      # app/build/outputs/apk/debug/app-debug.apk
```

```bash
# Linux/macOS
./gradlew assembleDebug
```

Checks (tests, mutation gate, build) — in `AGENTS.md` §6; CI definition:
`.github/workflows/ci.yml`.

## Release signing

Without `keystore.properties` the release builds unsigned (this is how CI lives).
For a signed APK:

1. Copy `keystore.properties.example` → `keystore.properties` (not committed).
2. Generate the key with the command from the comment in the example.
3. `.\gradlew.bat assembleRelease` → `app/build/outputs/apk/release/teleprompter-pro-1.0.0.apk`.

## Install

```powershell
adb install -r teleprompter-pro-1.0.0.apk
```

The native ASR ABI is `arm64-v8a` (all modern phones). On devices without arm64
the app stays alive: voice mode honestly reports the model load error, all other
features work.

## Quick start

1. Create a script (or import `.txt`/`.md`/`.docx` / share intent);
   tags: `[PAUSE 3s]`, `[SPEED UP]`, `[SLOW DOWN]`.
2. Open the prompter: speed from the profile WPM, focus line, mirror and
   inversion in the profile panel, resume from the last position.
3. "Read in glass" — a floating window above any app; play/pause, voice
   tracking and stop live in its notification.
4. MIC — offline voice tracking; download the language model you need
   (RU/EN/ES/FR/DE/ZH) in Settings, nothing is shipped in the APK;
   the term glossary is configured in settings.
5. Web remote: settings → web remote → QR code (same Wi-Fi); the panel does
   play/pause, speed, restart, jump to segment. Script text is never sent to
   the panel — only segment numbers and first words; access by token.
6. Bluetooth remote (HID keyboard): settings → remote keys → assign.

## License

© WTF Software. Repository code and materials are distributed under the
[Source-Available Free Use License (No Modification)](LICENSE): using, running
and distributing unmodified copies is free, including for commercial purposes;
the source is open for review and audit. Charging for copies or for access to
the software is prohibited; modifying it requires prior written permission
from WTF Software.

Third-party components (Sherpa-ONNX, the ASR model and libraries) stay under
their own licenses — see [THIRD-PARTY-LICENSES.md](THIRD-PARTY-LICENSES.md).

## On-device checklist

Release gating after every build; a machine cannot verify this:

- [ ] Install debug and release APKs, first run, empty list screen
- [ ] Import `.docx` from Files, share intent from another app
- [ ] Prompter: start/pause, WPM up/down, pause on `[PAUSE 3s]`
- [ ] X/Y/XY mirror + inversion under a real glass (readability)
- [ ] 3-2-1 countdown, resume from last position after app restart
- [ ] Overlay: launch above Notes, click-through, stop notification
- [ ] Voice: reading aloud holds the anchor, silence ≥3 s → auto-pause, tap = manual anchor
- [ ] Web panel from a phone: play/pause/speed/jump; wrong token → 401
- [ ] BT remote: assigned keys work (the MASTER "on-device" row)
- [ ] 30+ min session: screen stays on, no position drift
