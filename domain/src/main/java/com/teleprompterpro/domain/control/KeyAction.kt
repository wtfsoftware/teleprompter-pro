package com.teleprompterpro.domain.control

/**
 * Действия пульта (Bluetooth HID и веб-панель дают одно и то же).
 * Маппинг клавиш настраиваемый (DataStore), значения по умолчанию — типовые
 * клавиши BT-презентеров: DPAD/ENTER/перематка.
 */
enum class KeyAction(val label: String) {
    PLAY_PAUSE("Пуск/пауза"),
    SPEED_UP("Ускорить"),
    SPEED_DOWN("Замедлить"),
    RESTART("Сначала"),
    PREV_SEGMENT("Предыдущий сегмент"),
    NEXT_SEGMENT("Следующий сегмент"),
}

// Константы android.view.KeyEvent (инлайнятся; домен остаётся чистым JVM).
const val KEY_DPAD_UP = 19
const val KEY_DPAD_DOWN = 20
const val KEY_DPAD_LEFT = 21
const val KEY_DPAD_RIGHT = 22
const val KEY_DPAD_CENTER = 23
const val KEY_MEDIA_PREVIOUS = 85
const val KEY_ENTER = 66

val defaultKeyMap: Map<KeyAction, Int> = mapOf(
    KeyAction.PLAY_PAUSE to KEY_DPAD_CENTER,
    KeyAction.SPEED_UP to KEY_DPAD_UP,
    KeyAction.SPEED_DOWN to KEY_DPAD_DOWN,
    KeyAction.RESTART to KEY_MEDIA_PREVIOUS,
    KeyAction.PREV_SEGMENT to KEY_DPAD_LEFT,
    KeyAction.NEXT_SEGMENT to KEY_DPAD_RIGHT,
)

fun toRemoteCommand(action: KeyAction): RemoteCommand = when (action) {
    KeyAction.PLAY_PAUSE -> RemoteCommand.TogglePlay
    KeyAction.SPEED_UP -> RemoteCommand.SpeedUp
    KeyAction.SPEED_DOWN -> RemoteCommand.SpeedDown
    KeyAction.RESTART -> RemoteCommand.Restart
    KeyAction.PREV_SEGMENT -> RemoteCommand.Prev
    KeyAction.NEXT_SEGMENT -> RemoteCommand.Next
}
