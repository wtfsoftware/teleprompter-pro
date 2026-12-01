# Teleprompter Pro — Handbuch

[English](GUIDE.md) · [Русский](GUIDE.ru.md) · [Español](GUIDE.es.md) · [Français](GUIDE.fr.md) · **Deutsch** · [中文](GUIDE.zh.md)

Teleprompter für Solo-Aufnahmen und Streams. Die Oberflächensprache folgt der
Systemsprache (EN, RU, ES, FR, DE, ZH); ab Android 13 kann die Sprache pro App in
den Systemeinstellungen gewählt werden.

## Skriptbibliothek

Skripte sind Klartext mit Steuerungs-Tags. „+“ erstellt ein Skript, die
Vorlese-Taste startet sofort den Prompter, „⋮“ — Warteschlange, „Im Glas lesen“,
`.txt`-Export, Verschieben in Ordner, Löschen. Die Suche läuft über den Körper
aller Skripte.

![Skriptliste](images/01-list.png)

## Editor und Tags

Titel + Text. Tags steuern das Scrollen während des Lesens:

- `[PAUSE 3 s]` — Stopp für N Sekunden;
- `[BESCHLEUNIGEN]` / `[VERLANGSAMEN]` — Geschwindigkeitsfaktor bis zum nächsten Tag.

Tags werden in allen sechs Oberflächensprachen erkannt; die kanonische Form
deiner Sprache steht im Editor-Hinweis (EN `[PAUSE 3s]`, `[SPEED UP]`,
`[SLOW DOWN]`; RU `[ПАУЗА 3с]`, `[УСКОРИТЬ]`, `[ЗАМЕДЛИТЬ]`; ES `[PAUSA 3 s]`,
`[ACELERAR]`, `[DESACELERAR]`; FR `[PAUSE 3 s]`, `[ACCÉLÉRER]`, `[RALENTIR]`;
ZH `[暂停3秒]`, `[加速]`, `[减速]`).

Import von `.txt` / `.md` / `.docx` — über die Import-Taste, per Share-Intent aus
einer anderen App oder Einfügen aus der Zwischenablage.

![Editor](images/02-editor.png)

## Prompter-Bildschirm

3-2-1-Auszählung, dann Scrollen mit Profilgeschwindigkeit (WPM) mit Mikro-Pausen
bei Satzzeichen. Das aktive Segment ist hervorgehoben, die Fokuslinie auf
Profilhöhe fixiert, rechts ein Fortschrittsbalken. Obere Leiste: Beenden,
Neustart, MIC (Sprachführung), WEB (Web-Fernbedienung), Tempo −/+ um 10 WPM,
Schrift A-/A+, LOOP, Profil, Timer mit Restzeit-Schätzung. Nach dem Beenden wird
ab der letzten Position weitergelesen.

![Prompter-Bildschirm](images/03-prompter.png)

## Web-Fernbedienung

WEB auf dem Prompter-Bildschirm zeigt einen QR und eine Adresse der Form
`http://<ip>:<port>/?t=<token>`. Dieselbe Adresse und dasselbe Token gelten für
das Panel im Browser des Telefons/Laptops im gleichen Netz. Die Panelsprache
folgt der Browservorsprache (EN, RU, ES, FR, DE, ZH). Steuerung: play/pause,
Schritt über Segmente, Tempo, Neustart, Sprung zum Segment. Der Skripttext wird
nie ans Panel gesendet — nur Nummern und erste Wörter der Segmente.

![QR der Web-Fernbedienung](images/04-web-dialog.png)

![Web-Panel](images/05-web-panel.png)

## Einstellungen

Leseprofils (Tempo, Schrift, Zeilenabstand, Fokuslinie, Ausatmen, Spiegelung
NONE/X/Y/XY, Farbinversion), Begriffs-Glossar für den Sprachmodus, Tasten-
Mapping der BT-Fernbedienung (HID), Sicherung und Wiederherstellung
(`.zip`-Archiv).

![Einstellungen](images/06-settings.png)

## Schwebendes Fenster

„Im Glas lesen“ aus dem Skriptmenü — der Prompter über anderen Apps (erfordert
die Berechtigung „über anderen Apps anzeigen“). Steuerung über die Quick-Settings-
Kachel (Android 13+): play/pause und Tempo. Das Fenster ist nur auf seinem
eigenen Panel klickbar.

## Sprachführung

MIC auf dem Prompter-Bildschirm: die offline Spracherkennung (Sherpa-ONNX,
russisches Streaming-Modell) führt das Scrollen beim Lesen; eine Sprechpause
stoppt das Scrollen, ein Tap auf ein Segment ist ein manueller Anker. Das
Glossar aus den Einstellungen erhöht das Gewicht von Namen und Begriffen beim
Abgleich.
