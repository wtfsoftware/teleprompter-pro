package com.teleprompterpro.domain.control

/** Команда пульта: клавиатуры HID дают безадресные, веб-панель — ещё и прыжок. */
sealed interface RemoteCommand {
    data object TogglePlay : RemoteCommand
    data object SpeedUp : RemoteCommand
    data object SpeedDown : RemoteCommand
    data object Restart : RemoteCommand
    data object Prev : RemoteCommand
    data object Next : RemoteCommand
    data class Jump(val index: Int) : RemoteCommand
}

/** Разбор имени команды веб-панели; null — неизвестная команда (400 на сервере). */
fun parseRemoteCmd(name: String, index: String?): RemoteCommand? = when (name) {
    "toggle" -> RemoteCommand.TogglePlay
    "up" -> RemoteCommand.SpeedUp
    "down" -> RemoteCommand.SpeedDown
    "restart" -> RemoteCommand.Restart
    "prev" -> RemoteCommand.Prev
    "next" -> RemoteCommand.Next
    "jump" -> index?.toIntOrNull()?.takeIf { it >= 0 }?.let { RemoteCommand.Jump(it) }
    else -> null
}
