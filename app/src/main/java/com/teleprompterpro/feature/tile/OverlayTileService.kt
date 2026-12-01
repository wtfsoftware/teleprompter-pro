package com.teleprompterpro.feature.tile

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import com.teleprompterpro.data.settings.SettingsStore
import com.teleprompterpro.domain.repository.ScriptRepository
import com.teleprompterpro.feature.overlay.OverlayService
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Плитка Quick Settings: суфлёр в стекле с последним открытым сценарием одним свайпом
 * шторки, без входа в приложение. Tiles появились в API 34 — на старых устройствах
 * система класс не нагружает.
 */
@AndroidEntryPoint
@RequiresApi(34)
class OverlayTileService : TileService() {

    @Inject
    lateinit var settingsStore: SettingsStore

    @Inject
    lateinit var scripts: ScriptRepository

    // TileService не LifecycleOwner — свой короткий скоуп на чтение DataStore.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onClick() {
        if (!Settings.canDrawOverlays(this)) {
            startActivityAndCollapse(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")),
            )
            return
        }
        scope.launch {
            val id = settingsStore.lastScript() ?: return@launch
            if (scripts.byId(id) != null) {
                OverlayService.start(this@OverlayTileService, id)
            }
        }
    }
}
