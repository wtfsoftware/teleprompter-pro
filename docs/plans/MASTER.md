# MASTER план — Teleprompter Pro

Трекер этапов (дорожная карта в AGENTS.md §7) и находок. Каждую находку — сюда до конца сессии.

## Этапы

| Этап | Статус | Комментарий |
|---|---|---|
| 0. Скаффолд | done 2026-12-01 | Gradle 9.6.0 wrapper, AGP 9.5.3 (built-in Kotlin), compileSdk 37+minor2, targetSdk 37, minSdk 26, Compose BOM 2026.11.01. `assembleDebug` зелёный. |
| 1. Данные + редактор | done 2026-12-01 | Room(+FTS4 RawQuery), DataStore, Hilt, AMOLED-тема, список+редактор+настройки, импорт txt/md/docx + share-интент. 22 юнит-теста зелёные, assembleDebug зелёный. |
| 2. Экран суфлёра | done 2026-12-01 | PrompterScroll (чистый степпер: WPM, смарт-пауза/теги, seek, finished) + 9 тестов; экран: кадр через withFrameNanos, движение только graphicsLayer(translationY), зеркало X/Y/XY + инверсия на том же слое, cue line 30%, отсчёт 3-2-1, продолжение с lastSegmentIndex, таймер+прогноз, KEEP_SCREEN_ON. 31 тест зелёный, assembleDebug зелёный. |
| 3. Overlay | done 2026-12-01 | OverlayService (LifecycleService, FGS specialUse + subtype-property, канал уведомлений, action play/pause/stop), прозрачное click-through окно TYPE_APPLICATION_OVERLAY, TextView + замер через Layout, общий PrompterScroll, зеркало/инверсия на слое View, отсчёт, сохранение позиции. Вход: меню карточки «Читать в стекле» + запрос canDrawOverlays/POST_NOTIFICATIONS. 35 тестов зелёные. |
| 4. Voice tracking | done 2026-12-01 | Sherpa-ONNX v2.0.3 (vendored: 2 .so arm64-v8a + 5 файлов kotlin-api), RU streaming zipformer int8 из assets (28MB). SegmentTracker (sliding-window Левенштейн +0.08/термин, якорь только вперёд, WPM EMA), VoiceMatch normalize/levenshtein + тесты; chase в PrompterScroll 2.5x без дыхательных пауз; SherpaAsr (AudioRecord 16k → float, endpoint→final, RMS voiced), авто-пауза тишина ≥3с, ручной якорь тапом, MIC-кнопка + RECORD_AUDIO. 50 тестов зелёные, APK содержит .so и модель. |
| 5. Управление | todo | |

## Находки / rows

| Источник | Описание | Оценка |
|---|---|---|
| этап 0 | AGP 9.5.3 требует Gradle >= 9.6.0; кэшей 8.2/9.5.0 не хватило, скачан 9.6.0. Закрыто: wrapper 9.6.0. | done |
| этап 0 | AGP 9 built-in Kotlin: `org.jetbrains.kotlin.android` применять нельзя; KGP через compose-плагин. KSP >= 2.3.10 совместим с built-in Kotlin (fix #2857). Закрыто: правило в AGENTS.md §0. | done |
| этап 0 | Compose 1.13/androidx-core 1.19 требуют compileSdk >= 37.1; установлена платформа android-37.2 через sdkmanager (JAR-вызов, sdkmanager.bat в SDK отсутствует). Закрыто. | done |
| этап 0 | Maven Central search API (search.maven.org) таймаутит в этой среде; рабочий путь — `repo1.maven.org/.../maven-metadata.xml` (GET) и `dl.google.com/android/maven2` для androidx. Координаты sherpa-onnx так и не найдены (404 на `com/k2fsa/sherpa/onnx`) — выяснить на этапе 4 из официального README. Закрыто на этапе 4: артефактов Maven Central нет в принципе — вендоринг из релиза GitHub. | done |
| этап 1 | Версии зафиксированы по maven-metadata 2026-12-01: ksp 2.3.14, room 2.8.5, hilt 2.60.1, hilt-navigation-compose 1.4.0, datastore-preferences 1.3.0, coroutines 1.11.0, junit 4.13.2. | done |
| этап 1 | Room не компилирует `ORDER BY rank` в @Query к FTS4-таблице («no such column: rank» — rank есть только в рантайме SQLite). Поиск через @RawQuery + SimpleSQLiteQuery с параметром MATCH. Закрыто тестом зелёной сборкой. | done |
| этап 1 | datastore-preferences 1.3.0 НЕ содержит stringListPreferencesKey/stringSet-аналогов для списков с порядком (проверено javap-инвентаризацией классов библиотеки). Списки сериализуются одной строкой через '\n' (ProfileCodec уже валидирует каждую строку). | done |
| этап 1 | material-icons заморожен Google на 1.7.8 и выведен из состава Compose BOM — базовые `Icons.*` требуют явной зависимости material-icons-core:1.7.8. В базовом наборе НЕТ Save/CreateNewFolder — использованы Done/Create. | done |
| этап 1 | coroutines 1.11: `Channel.BUFFER` как аргумент конструктора канала не компилируется — вместимость задавать литералом (capacity = 64). | done |
| этап 1 | Опровергнуто: префиксный `*` в FTS4 строит запрос ПРАВИЛЬНО вне кавычки (`"токен"*`, см. fts3query — wildcard после строки); первоначальный тест ожидал `"токен*"` и был красным по вине теста, не кода. Тест исправлен. | done |
| этап 1 | DocxParser не разворачивал `&amp;` (красный тест зафиксирован до фикса, зелёный после; `&amp;` декодируется последним, чтобы `&amp;lt;` оставался литералом). | done |
| этап 2 | `android.graphics.ColorMatrix` НЕ содержит `setToScale`/`postTranslate` (это методы `androidx.compose.ui.graphics.ColorMatrix`); у платформенного — `setScale`. Инверсия собрана фабрикой `ColorFilter.colorMatrix(ColorMatrix(FloatArray))` из 4x5 массива. Смешение импортов даёт ARGUMENT_TYPE_MISMATCH. Закрыто. | done |
| этап 2 | hilt-navigation-compose 1.4.0: `hiltViewModel` из `androidx.hilt.navigation.compose` deprecated — переехал в `androidx.hilt.lifecycle.viewmodel.compose` (тот же артефакт). Переехали все 4 экрана. Закрыто. | done |
| этап 2 | Кадр-гигант (торможение/сворачивание) телепортировал текст: dt в кадровом цикле ограничен 50 мс (`coerceAtMost`). Закрыто. | done |
| этап 3 | FGS specialUse: тип сообщать через ServiceCompat.startForeground только с API 34 (ниже система не знает constant specialUse — 0-safe путь из документации). Ресурса launcher-иконки в проекте нет — FGS-уведомление использует android.R.drawable.ic_menu_view; собственная иконка приложения — отдельная polish-задача. | done |
| этап 3 | Нет launcher-иконки приложения (в res только themes.xml) — в ленчере дефолтная системная. Полирование продукта, не этап. | open (polish) |
| этап 3 | Мутационный гейт (PIT) неприменим к Android-модулю: pitest-gradle не поддерживает AGP-модули, mutmut — только Python. Апстрим-путь: вынести чистые функции (ParseTags/FtsQuery/DocxParser/ProfileCodec/ImportFiles) в отдельный Kotlin/JVM-модуль и гонять PIT на нём. Требует решения пользователя (конфликт с «один Gradle-модуль» в AGENTS.md §3). | open (решение) |
| этап 4 | Sherpa-ONNX публикуется только как `sherpa-onnx-vX.Y.Z-android.tar.bz2` на GitHub Releases (jniLibs по ABI) + Kotlin-биндинги в `sherpa-onnx/kotlin-api/` (в `android/SherpaOnnxAar` — симлинки, при скачивании Windows-архивом не работают). Забрано: 2 .so (libsherpa-onnx-jni ссылается только на libonnxruntime — проверено поиском по байтам SONAME) + 5 .kt в репозиторий. Апгрейд: перекачать tar.bz2 и kotlin-api с нового тега. | done |
| этап 4 | jniLibs оставлены только для arm64-v8a — на x86_64-эмуляторе голосовой режим не заработает (остальные три ABI лежат в локальной папке извлечённого архива). Апгрейд: положить x86_64 .so рядом. Отмечено `shortcut:` в SherpaAsr.kt. | open (polish) |
| этап 4 | ASR-модель расходится с текстом в окончаниях, целословное сравнение термина не спасает: термины речника сравниваются по 7-символьному префиксу (красный тест на «графитация»/«гравитация» зафиксирован до изменения). | done |
| этап 4 | Красный тест поймал реальный баг WPM: `(prev?.let { it*0.7 } ?: 0.0) + sample*0.3` сеет EMA от нуля (первый замер 50 давал 15). Исправлено: первый образец — затравка, дальше EMA 0.7/0.3. | done |
| этап 4 | В длинный русский текст (комментарий PrompterViewModel) влез CJK-иероглиф в середину слова «поток» — просканирован до коммита; правило скана CJK в RU-файлах уже в глобальных AGENTS. | done |
| этап 4 | Голосовой якорь применяется только когда голосовй режим включён и трекер дал новый индекс; при выключении voice target сбрасывается, чтобы погонка не «доезжала» после выключения MIC. | done |
