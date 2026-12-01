package com.teleprompterpro

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.teleprompterpro.core.common.SharedIntent
import com.teleprompterpro.core.theme.TeleprompterTheme
import com.teleprompterpro.feature.nav.AppNav
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var sharedIntent: SharedIntent

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sharedIntent.flow.value = intent
        setContent {
            TeleprompterTheme {
                AppNav()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        sharedIntent.flow.value = intent
    }
}
