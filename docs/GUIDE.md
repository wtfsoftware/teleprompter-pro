# Teleprompter Pro Guide

**English** · [Русский](GUIDE.ru.md) · [Español](GUIDE.es.md) · [Français](GUIDE.fr.md) · [Deutsch](GUIDE.de.md) · [中文](GUIDE.zh.md)

Teleprompter for solo filming and streams. The interface follows the system
language (EN, RU, ES, FR, DE, ZH); on Android 13+ you can pick a per-app
language in system settings.

## Script library

Scripts are plain text with control tags. "+" creates a script, the read button
launches the prompter right away, "⋮" — queue, "Read in glass", `.txt` export,
move to folder, delete. Search runs over the bodies of all scripts.

![Script list](images/01-list.png)

## Editor and tags

Title + text. Tags drive scrolling while reading:

- `[PAUSE 3s]` — stop for N seconds;
- `[SPEED UP]` / `[SLOW DOWN]` — speed multiplier until the next tag.

Tags are recognized in all six interface languages; the canonical form of your
language is shown in the editor hint (EN `[PAUSE 3s]`, `[SPEED UP]`,
`[SLOW DOWN]`; ES `[PAUSA 3 s]`, `[ACELERAR]`, `[DESACELERAR]`; FR `[PAUSE 3 s]`,
`[ACCÉLÉRER]`, `[RALENTIR]`; DE `[PAUSE 3 s]`, `[BESCHLEUNIGEN]`,
`[VERLANGSAMEN]`; ZH `[暂停3秒]`, `[加速]`, `[减速]`).

Import `.txt` / `.md` / `.docx` — with the import button, via a share intent
from another app, or by pasting from the clipboard.

![Editor](images/02-editor.png)

## Prompter screen

A 3-2-1 countdown, then scrolling at the profile speed (WPM) with micro-pauses
on punctuation. The active segment is highlighted, the focus line is pinned at
the profile height, a progress bar on the right. Top bar: exit, restart, MIC
(voice tracking), WEB (web remote), speed −/+ by 10 WPM, font A-/A+, LOOP,
profile, timer with remaining-time estimate. After exiting, reading continues
from the last position.

![Prompter screen](images/03-prompter.png)

## Web remote

WEB on the prompter screen shows a QR and an address like
`http://<ip>:<port>/?t=<token>`. The same address and token work for the panel
in a phone/laptop browser on the same network. The panel language follows the
browser language (EN, RU, ES, FR, DE, ZH). Controls: play/pause, step by
segments, speed, restart, jump to segment. Script text is never sent to the
panel — only segment numbers and first words.

![Web remote QR](images/04-web-dialog.png)

![Web panel](images/05-web-panel.png)

## Settings

Reading profiles (speed, font, line spacing, focus line, exhale, mirroring
NONE/X/Y/XY, color inversion), term glossary for voice mode, BT remote key
mapping (HID), backup and restore (`.zip` archive).

![Settings](images/06-settings.png)

## Floating window

"Read in glass" from the script menu — the prompter above other apps (requires
the "display over other apps" permission). Controls live in the Quick Settings
tile (Android 13+): play/pause and speed. The window is clickable only on its
own panel.

## Voice tracking

MIC on the prompter screen: offline speech recognition (Sherpa-ONNX, Russian
streaming model) drives scrolling along with the reading; a pause in speech
stops scrolling, tapping a segment is a manual anchor. The glossary from
settings raises the weight of names and terms during matching.
