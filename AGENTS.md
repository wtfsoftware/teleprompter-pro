# AGENTS.md — Teleprompter Pro (Android)

Правила и контекст проекта для AI-агента **OpenCode**. Разделы ниже — требования к будущему
коду, сверённые с этим окружением.

## 0. Состояние и toolchain (проверено 2026-12-01)

- Проект собран (v1.0.0, master), этапы 0-5 дороги закрыты; состояние и находки —
  `docs/plans/MASTER.md`. Git: master + `origin` = github.com/wtfsoftware/teleprompter-pro
  (public, лицензия Source-Available Free Use (No Modification)); релиз v1.0.0 с подписанным APK.
  `gradlew.bat` существует и рабочий.
- `gradle`, `adb`, `sdkmanager` в PATH отсутствуют; Android Studio не установлена.
  При этом SDK содержит `platform-tools\adb.exe`, `emulator\` и образ API 33 x86_64
  (AVD `SparkleX86`), WHPX usable — headless смоук на эмуляторе возможен полными путями.
- `java -version` в PATH — JDK 11, **не использовать**. `JAVA_HOME` уже указывает на JDK 17;
  Gradle берёт JAVA_HOME.
- Android SDK: `%LOCALAPPDATA%\Android\Sdk`, переменные `ANDROID_HOME`/`ANDROID_SDK_ROOT`
  не заданы — сразу создать `local.properties` с `sdk.dir=...` (косые черточки экранировать).
- **compileSdk = 37 + compileSdkMinor = 2 / targetSdk = 37** (платформа `android-37.2` установлена
  2026-12-01; AGP 9.5.3 и Compose 1.13 требуют compileSdk >= 37.1 — android-36 больше не годится). Min SDK 26.
- **AGP 9 имеет built-in Kotlin**: плагин `org.jetbrains.kotlin.android` НЕ применять (ошибка при сборке);
  KGP подтягивается через `org.jetbrains.kotlin.plugin.compose`. KSP — отдельный плагин `com.google.devtools.ksp`.
- **Wrapper: Gradle 9.6.0** (скачан 2026-12-01; AGP 9.5.3 требует минимум 9.6.0 — кэшей 8.2/9.5.0 мало).
  JDK 17 достаточно (global `~\.gradle\gradle.properties` уже пинит `org.gradle.java.home`).
- Windows: команды только через `.\gradlew.bat` (не `./gradlew`).

## 1. Продукт

Телесуфлёр для самостоятельной съёмки и стримов: прокрутка текста (зеркально — под
beam-splitter стекло), плавающее окно поверх приложений, голосовое отслеживание без рук,
управление Bluetooth-пультом и веб-панелью с телефона/ноута.

**Вне скоупа, не воскресать без явного решения пользователя:** камера и запись видео,
собственные стримы; второй полноценный веб-редактор (панель — только управление);
импорт .pdf; облачная синхронизация; BLE GATT (пульты — HID); антицели — §8.

## 2. Функции v1 (зафиксированный скоуп)

Сценарии и редактор:
- plain text + управляющие теги `[ПАУЗА 3с]`, `[УСКОРИТЬ]`, `[ЗАМЕДЛИТЬ]`
  (распознаются эквиваленты на 6 языках интерфейса: EN/ES/FR/DE/ZH, парсер `ParseTags`);
- папки, поиск по всем сценариям (Room FTS5: title+body, bm25-ранжирование, префиксный);
- импорт `.txt`/`.md`/`.docx` + приём через share-интент и буфер обмена
  (docx — мини-парсер: zip → `word/document.xml` → текст абзацев, без POI).

Суфлёр:
- scroll engine 60/120 FPS, скорость от WPM, смарт-пауза на концах предложений (дыхание);
- зеркало X/Y/XY + инверсия цвета (под разные стёкла и OLED);
- линия фокуса (cue marker), выравнивание окна по `displayCutout`;
- обратный отсчёт 3-2-1, «продолжить с последней позиции» (сохраняется на сценарий),
  таймер сессии + прогноз остатка по WPM.

Голосовое отслеживание (офлайн):
- стриминговый ASR, sliding-window fuzzy match по сегментам, авто-пауза при тишине;
- адаптивная скорость: оценка реального темпа речи подстраивает WPM;
- глобальный словарь терминов/имён — bias распознавания (hotwords, если модель
  поддерживает) и вес fuzzy match;
- тап по сегменту = ручной якорь поверх распознавания.

Управление:
- Bluetooth-пульты как HID-клавиатуры: маппинг `onKeyDown` на действия;
- веб-пульт: Ktor (CIO) в локальной сети, страница play/pause, скорость ±, рестарт,
  прыжок к сегменту; доступ только по токену, QR с токеном показывает приложение;
  текст сценария на панель не отдаётся, только нумерованные первые слова сегментов.

Профили чтения: именованный набор (шрифт, размер, межстрочный, зеркало, скорость,
активность инверсии), переключение в один тап, активный профиль — в настройках.

## 3. Стек и архитектура

- Kotlin 2.0+, Jetpack Compose (Material 3), тема AMOLED `#000000` — минимум бликов на стекле.
- **Два Gradle-модуля** (решение пользователя 2026-12-01, отменяет «один модуль»):
  `:app` (всё Android) и `:domain` — чистая JVM (пакеты `domain.**` + pure-помощники
  `data.imports`/`data.settings`), пакеты не менялись. Границы — пакеты внутри
  `com.teleprompterpro`, направление: `feature → domain ← data`. `:domain` — цель
  мутационного гейта PIT (AGP-модули PIT не поддерживает).
- MVI: на экран — один иммутабельный `data class State` + события; Compose не знает
  про репозитории.
- DI: Hilt.
- Room: `Script` (title, plain-text body с тегами, lastSegmentIndex), `Folder`, FTS5-индекс
  title+body (аннотации FTS5 в Room нет — external-content таблица и триггеры синхронизации
  заданы ручным SQL в `data/db/Migrations.kt`, `tokenize=unicode61 remove_diacritics 2`,
  `prefix='2 3'`; миграция схемы v1→v2). БД открыта на **bundled SQLite**
  (`com.osmerion.sqlite.android:sqlite-android`, фабрика `OsmerionSQLiteOpenHelperFactory`
  в `di/AppModule`): попались vendor-ROM без FTS5 в системной SQLite (планшет Android 11,
  «no such module: fts5») — доверять framework-библиотеке нельзя, см. ADR 0001; на свежей
  установке FTS-таблицы создаёт колбэк `Fts5OnCreate` (onCreate миграции не вызывает).
  Истории версий нет.
- Preferences DataStore (**не Proto**): настройки, профили, словарь терминов, маппинг клавиш.
- ASR: **Sherpa-ONNX v2.0.3, вендоринг** (Maven Central артефактов нет): 2 .so из релизного
  `sherpa-onnx-vX-android.tar.bz2` в `app/src/main/jniLibs/arm64-v8a/` + 5 файлов официальных
  Kotlin-биндингов (`sherpa-onnx/kotlin-api/`) в `app/src/main/java/com/k2fsa/sherpa/onnx/`;
  апгрейд — перекачать с нового тега, биндинги не править. **Языковые модели в APK не лежат**
  (v1.1): пакеты 6 языков (ru/en/es/fr/de/zh, стриминговый zipformer, int8 где есть) догружаются
  по требованию из GitHub-релиза `asr-models-v1` (`AsrPackManifest`/`AsrPackStore`: sha256,
  атомарная публикация, `filesDir/asr/<lang>`); сборка пакетов — `tools/build-asr-packs.ps1`.
  Инференс и fuzzy match — только вне Main (`Dispatchers.Default` или выделенный поток).
  Vosk как ASR-движок не рассматривать (maintenance стагнирует).
- Веб-пульт: Ktor server **CIO** (не Netty — на Android не работает), слушает LAN-интерфейс,
  обязательная проверка токена на каждом запросе.

Пакеты: `core` (тема, permissions, common), `domain` (модели `Script`/`ScrollConfig`/
`ReadingProfile`/`KeyAction`, интерфейсы репозиториев, usecase `FuzzyMatch`, `ParseTags`,
`EstimateRemaining`), `data` (реализации репозиториев, `asr`, импорт, `webremote`),
`feature` (`editor`, `prompter`, `overlay`, `remote`, `settings`).

## 4. Два ключевых механизма (вся сложность приложения здесь)

1. **Scroll Engine.** Тик кадра через `withFrameNanos`/`Choreographer`; позиция меняется
   только через `graphicsLayer { translationY }` — рекомпозиция дерева текста запрещена.
   Входные величины: базовый WPM профиля, модификаторы тегов, оценка темпа из голосового
   режима, смарт-пауза на пунктуации.
2. **Voice Tracking.** AudioRecord → стрим Sherpa-ONNX (bias словарём) → частичные гипотезы →
   sliding-window Левенштейн по нормализованным сегментам на `Dispatchers.Default`
   → якорная позиция → плавная доводка к якорю (без скачков). Таймаут тишины → авто-пауза;
   тап по сегменту переопределяет якорь вручную.

Сценарий отображается **сегментами-предложениями**, активный подсвечивается: сегмент —
единица навигации, подсветки, матчинга, прыжков веб-пульта и сохранения позиции.
Это связывает все механизмы, менять с осторожностью.

## 5. Правила платформы и кода

- Зеркалирование только аппаратное: `graphicsLayer(scaleX/scaleY = -1f)`; инверсия —
  `ColorFilter` на слое, не перекраска текста.
- Верх окна текста — вплотную к вырезу экрана (`WindowInsets.displayCutout`): взгляд чтеца
  совпадает с объективом внешнего устройства за стеклом.
- Overlay: `LifecycleService`, `foregroundServiceType="microphone|specialUse"`
  (требования Android 14/15), `FLAG_NOT_TOUCHABLE`. FGS-уведомление на API 33+ требует
  `POST_NOTIFICATIONS`.
- Экран суфлёра держит `FLAG_KEEP_SCREEN_ON`.
- Редактор — plain text + управляющие теги; rich-форматирование (bold/italic/span-сериализация)
  не вводить.
- Именованные аргументы в Compose при >3 параметрах; никаких `TODO()` в критических путях;
  после каждого этапа проект собирается.
- Share-интент объявляет в манифесте каждый принимаемый MIME-тип: необъявленный тип ОС просто не
  отдаёт приложению (`.docx` терялся без ошибки); импорт всегда показывает результат — при неудаче
  Toast с причиной и запись в лог, `runCatching` без обработки молча теряет файл.

## 6. Команды проверки

```powershell
.\gradlew.bat :domain:test          # чистая логика: FuzzyMatch, парсер тегов, docx-импорт, scroll engine
.\gradlew.bat :domain:pitest        # мутационный гейт (праг 85; разбор выживших — MASTER.md)
.\gradlew.bat compileDebugKotlin
.\gradlew.bat testDebugUnitTest     # + WebRemoteServerTest (нужны сокеты, остаётся в app)
.\gradlew.bat assembleDebug
.\gradlew.bat assembleRelease     # подписан при наличии keystore.properties (см. README)
```
Прогон e2e на планшете ставит подписанный RELEASE APK: `adb install -r` debug-сборки
поверх него падает с INSTALL_FAILED_UPDATE_INCOMPATIBLE (подписи разные) — изменения для
устройства собирать и проверять через `assembleRelease`.
- Свайп ползунка (`input swipe`) до конца трека Compose Slider не дотягивает до максимума на
  thumb radius (для цели 60% приехало 58–59%): не assert'ить целевой экстремум — парсить
  значение, которое показывает сам виджет, и сверять downstream-геометрию с ним.
- Скриншоты веб-панели для доков — только клиент без UI браузера: `adb forward` + headless
  Chromium (иначе в кадр попадают адресная строка/закладки). URL с токеном брать regex
  `https?://[0-9.]+:\d+/\?t=\w+` из uiautomator dump (в диалоге это не отдельный text-узел);
  сервер CIO стартует асинхронно — полить. Язык панели — заголовком `Accept-Language`.
- Для EN-скриншотов на RU-планшете (API 30, per-app locale нет): `settings put system
  system_locales en-US` + reboot; после съёмки обязательно вернуть ru-RU + reboot —
  e2e-драйвер/assert'ы работают по RU-текстам. Право overlay после переустановки APK
  сброшено: `appops set com.teleprompterpro SYSTEM_ALERT_WINDOW allow`.

## 7. Дорожная карта (этапы последовательные, сборка после каждого)

- **0:** `git init`, скаффолд Gradle-проекта (Version Catalog, wrapper из кэша, `local.properties`).
- **1:** Hilt, Room (script/folder/FTS5/lastSegmentIndex), DataStore (настройки, профили,
  словарь), AMOLED-тема, список сценариев + редактор с тегами, импорт txt/md/docx + share-интент.
- **2:** экран суфлёра: scroll engine (WPM, смарт-пауза, теги), зеркало X/Y/XY + инверсия,
  cue marker, `displayCutout`, отсчёт 3-2-1, продолжение с позиции, таймер + прогноз.
- **3:** floating overlay: `LifecycleService`, прозрачность, click-through.
- **4:** voice tracking: Sherpa-ONNX (RU, стриминг), fuzzy match по сегментам + bias
  словарём, адаптивная скорость, авто-пауза при тишине, ручной якорь тапом.
- **5:** управление: маппинг `onKeyDown` BT-пультов + веб-пульт (Ktor CIO, токен/QR,
  play/pause/скорость/прыжок к сегменту).

## 8. Отказано и антицели (возвращать только под подтверждённый спрос)

- CameraX/Camera2, запись видео, AE/AF, ISO, VU-метр — продукт только телесуфлёр
  (решение пользователя).
- Веб-редактор (вторая копия редактора) → заменён веб-пультом: управление без дублирования
  логики редактирования.
- BLE Companion: обычные BT-пульты — HID-клавиатуры, покрывает `onKeyDown`; GATT/bonding не нужен.
- Импорт .pdf: тяжёлые парсеры ради редкого случая — конвертация на ПК; .docx остался
  (частый формат сценариев) и дешёв как zip+xml-извлечение.
- Rich-форматирование: суфлёру нужны теги и скорость, не стили; span-сериализация — лишний вес.
- История версий сценариев: отмена в редакторе + копирование достаточно.
- Proto DataStore → Preferences DataStore: всё настроенческое — ключ-значение.
- Антицели (не предлагать): eye-tracking (требует камеру, точность рекламная),
  AI-переписывание текста, облачная синхронизация, TTS-тренажёр, второй дисплей-режим.
