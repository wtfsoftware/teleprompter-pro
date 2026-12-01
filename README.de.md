# Teleprompter Pro (Android)

[English](README.md) · [Русский](README.ru.md) · [Español](README.es.md) · [Français](README.fr.md) · **Deutsch** · [中文](README.zh.md)

Teleprompter für Solo-Aufnahmen und Streams: scrollender Text hinter einem
Beam-Splitter-Glas (X/Y/XY-Spiegelung, Farbinversion), schwebendes Fenster über
anderen Apps, offline Spracherkennung-Führung, Bluetooth-Fernbedienung (HID)
und Web-Bedienpanel vom Telefon oder Laptop.

## Oberfläche

| Skriptbibliothek | Editor | Prompter |
|---|---|---|
| ![Liste](docs/images/01-list.png) | ![Editor](docs/images/02-editor.png) | ![Prompter](docs/images/03-prompter.png) |
| **Web-Fernbedienung (QR)** | **Web-Panel** | **Einstellungen** |
| ![QR](docs/images/04-web-dialog.png) | ![Panel](docs/images/05-web-panel.png) | ![Einstellungen](docs/images/06-settings.png) |

Vollständiges Handbuch — [docs/GUIDE.de.md](docs/GUIDE.de.md).

## Build

Voraussetzungen: JDK 17, Android SDK mit Plattform `android-37.2` (compileSdk 37 + minor 2), minSdk 26.

```powershell
# Windows
.\gradlew.bat assembleDebug      # app/build/outputs/apk/debug/app-debug.apk
```

```bash
# Linux/macOS
./gradlew assembleDebug
```

Prüfungen (Tests, Mutations-Gate, Build) — in `AGENTS.md` §6; CI-Definition:
`.github/workflows/ci.yml`.

## Release-Signierung

Ohne `keystore.properties` wird die Release unsigniert gebaut (so lebt die CI).
Für ein signiertes APK:

1. `keystore.properties.example` → `keystore.properties` kopieren (nicht committen).
2. Schlüssel mit dem Befehl aus dem Kommentar im Beispiel erzeugen.
3. `.\gradlew.bat assembleRelease` → `app/build/outputs/apk/release/teleprompter-pro-1.0.0.apk`.

## Installation

```powershell
adb install -r teleprompter-pro-1.0.0.apk
```

Die native ASR-ABI ist `arm64-v8a` (alle modernen Phones). Auf Geräten ohne
arm64 bleibt die App lebendig: der Sprachmodus meldet den Ladefehler des Modells
ehrlich, alle übrigen Funktionen arbeiten.

## Schnelleinstieg

1. Skript anlegen (oder `.txt`/`.md`/`.docx` importieren / Share-Intent);
   Tags: `[PAUSE 3 s]`, `[BESCHLEUNIGEN]`, `[VERLANGSAMEN]`.
2. Prompter öffnen: Geschwindigkeit aus dem Profil-WPM, Fokuslinie, Spiegelung
   und Inversion im Profilpanel, Fortsetzung ab letzter Position.
3. „Im Glas lesen" — schwebendes Fenster über jeder App.
4. MIC — offline Sprachführung (RU-Streaming-Modell, ~28 MB aus assets);
   das Begriffs-Glossar wird in den Einstellungen konfiguriert.
5. Web-Fernbedienung: Einstellungen → Web-Fernbedienung → QR-Code (gleiches
   Wi-Fi); das Panel kann play/pause, Tempo, Neustart, Sprung zum Segment. Der
   Skripttext wird nie ans Panel gesendet — nur Nummern und erste Wörter der
   Segmente; Zugriff per Token.
6. Bluetooth-Fernbedienung (HID-Tastatur): Einstellungen → Tasten → zuweisen.

## Lizenz

© WTF Software. Code und Materialien des Repository werden unter der
[Source-Available Free Use License (No Modification)](LICENSE) verteilt: Nutzung,
Ausführung und Verbreitung unveränderter Kopien sind kostenlos, auch zu
kommerziellen Zwecken; der Quellcode kann studiert und geprüft werden. Zahlung
für Kopien oder Zugang zur Software zu verlangen, ist verboten; Änderungen
bedürfen der vorherigen schriftlichen Genehmigung von WTF Software.

Drittkomponenten (Sherpa-ONNX, das ASR-Modell und Bibliotheken) bleiben unter
ihren eigenen Lizenzen — siehe [THIRD-PARTY-LICENSES.md](THIRD-PARTY-LICENSES.md).

## Checkliste auf dem echten Gerät

Release-Gating nach jedem Build; eine Maschine kann das nicht prüfen:

- [ ] Debug- und Release-APK installieren, erster Start, leere Liste
- [ ] `.docx` aus Dateien importieren, Share-Intent aus einer anderen App
- [ ] Prompter: Start/Pause, WPM rauf/runter, Pause bei `[PAUSE 3 s]`
- [ ] X/Y/XY-Spiegelung + Inversion unter echtem Glas (Lesbarkeit)
- [ ] 3-2-1-Auszählung, Fortsetzung ab letzter Position nach App-Neustart
- [ ] Overlay: Start über Notizen, Click-through, Stopp-Benachrichtigung
- [ ] Sprache: Vorlesen hält den Anker, Stille ≥3 s → Auto-Pause, Tap = manueller Anker
- [ ] Web-Panel vom Telefon: play/pause/Tempo/Sprung; falsches Token → 401
- [ ] BT-Fernbedienung: zugewiesene Tasten steuern (die MASTER-Zeile „auf dem Gerät")
- [ ] 30+ Min-Sitzung: Bildschirm bleibt an, kein Positionsdrift
