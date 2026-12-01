package com.teleprompterpro.core.common

import android.content.Intent
import kotlinx.coroutines.flow.MutableStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Проброс входящего интента (share/open) из Activity во ViewModel списка. */
@Singleton
class SharedIntent @Inject constructor() {
    val flow = MutableStateFlow<Intent?>(null)
}
