package com.teleprompterpro.feature.settings

import com.teleprompterpro.R
import com.teleprompterpro.domain.control.KeyAction

/** Доменный [KeyAction.label] остаётся техническим; UI показывает локализованную метку. */
fun keyActionLabelRes(action: KeyAction): Int = when (action) {
    KeyAction.PLAY_PAUSE -> R.string.key_play_pause
    KeyAction.SPEED_UP -> R.string.key_speed_up
    KeyAction.SPEED_DOWN -> R.string.key_speed_down
    KeyAction.RESTART -> R.string.key_restart
    KeyAction.PREV_SEGMENT -> R.string.key_prev_segment
    KeyAction.NEXT_SEGMENT -> R.string.key_next_segment
}
