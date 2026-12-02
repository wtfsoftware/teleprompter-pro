package com.teleprompterpro.feature.settings

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.view.KeyEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.teleprompterpro.R
import com.teleprompterpro.data.asr.AsrPackManifest
import com.teleprompterpro.data.asr.PackState
import com.teleprompterpro.domain.control.KeyAction
import com.teleprompterpro.domain.model.MirrorMode
import kotlin.math.roundToInt

private const val GITHUB_URL = "https://github.com/wtfsoftware/teleprompter-pro"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var rebinding by remember { mutableStateOf<KeyAction?>(null) }
    var aboutOpen by remember { mutableStateOf(false) }

    val createBackup = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri -> if (uri != null) viewModel.writeExportTo(uri) }
    val openBackup = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) viewModel.importLibrary(uri) }
    LaunchedEffect(state.pendingExport) {
        if (state.pendingExport != null) createBackup.launch("teleprompter-backup.zip")
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        if (!state.loaded) return@Scaffold
        val profile = state.profiles[state.activeIndex]
        Column(
            modifier = Modifier
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.profiles_title), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.profiles.forEachIndexed { index, p ->
                    FilterChip(
                        selected = index == state.activeIndex,
                        onClick = { viewModel.onActiveSelected(index) },
                        label = { Text(p.name) },
                    )
                }
                IconButton(onClick = viewModel::onProfileAdd) {
                    Icon(Icons.Default.Add, contentDescription = stringResource(R.string.add_profile))
                }
                if (state.profiles.size > 1) {
                    IconButton(onClick = viewModel::onProfileRemove) {
                        Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.remove_profile))
                    }
                }
            }
            OutlinedTextField(
                value = profile.name,
                onValueChange = viewModel::onNameChange,
                label = { Text(stringResource(R.string.profile_name)) },
                singleLine = true,
            )
            LabeledSlider(
                label = stringResource(R.string.speed_fmt, profile.wpm),
                value = profile.wpm.toFloat(),
                valueRange = 60f..300f,
                onValueChange = { viewModel.onWpmChange(it.roundToInt()) },
            )
            LabeledSlider(
                label = stringResource(R.string.font_fmt, profile.fontSizeSp.roundToInt()),
                value = profile.fontSizeSp,
                valueRange = 14f..64f,
                onValueChange = viewModel::onFontSizeChange,
            )
            LabeledSlider(
                label = stringResource(R.string.line_spacing_fmt, profile.lineSpacing),
                value = profile.lineSpacing,
                valueRange = 1f..2.5f,
                onValueChange = viewModel::onLineSpacingChange,
            )
            LabeledSlider(
                label = stringResource(R.string.cue_line_fmt, (profile.cueLine * 100).roundToInt()),
                value = profile.cueLine,
                valueRange = 0.15f..0.60f,
                onValueChange = viewModel::onCueLineChange,
            )
            LabeledSlider(
                label = stringResource(R.string.breath_fmt, profile.breathMs),
                value = profile.breathMs.toFloat(),
                valueRange = 0f..1500f,
                steps = 29,
                onValueChange = { viewModel.onBreathChange(it.roundToInt()) },
            )
            Text(stringResource(R.string.mirror_title), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MirrorMode.entries.forEach { mode ->
                    FilterChip(
                        selected = profile.mirror == mode,
                        onClick = { viewModel.onMirrorChange(mode) },
                        label = { Text(mode.name) },
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(stringResource(R.string.invert_color))
                Switch(checked = profile.invert, onCheckedChange = viewModel::onInvertChange)
            }
            OutlinedButton(onClick = viewModel::saveProfiles) { Text(stringResource(R.string.save_profiles)) }

            Text(
                stringResource(R.string.glossary_hint),
                style = MaterialTheme.typography.titleMedium,
            )
            OutlinedTextField(
                value = state.glossaryText,
                onValueChange = viewModel::onGlossaryChange,
                minLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedButton(onClick = viewModel::saveGlossary) { Text(stringResource(R.string.save_glossary)) }

            Text(stringResource(R.string.packs_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.packs_hint), style = MaterialTheme.typography.bodySmall)
            AsrPackManifest.packs.forEach { pack ->
                val packState = state.packStates[pack.lang] ?: PackState.NotInstalled
                val installed = packState == PackState.Installed
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(
                        selected = installed && state.asrLang == pack.lang,
                        enabled = installed,
                        onClick = { viewModel.selectAsrLang(pack.lang) },
                    )
                    Column(Modifier.weight(1f)) {
                        Text(pack.nativeName)
                        Text(
                            stringResource(R.string.pack_size_mb, pack.sizeBytes / 1_048_576.0),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    when (packState) {
                        PackState.NotInstalled -> TextButton(onClick = { viewModel.downloadPack(pack.lang) }) {
                            Text(stringResource(R.string.pack_download))
                        }
                        PackState.Downloading -> LinearProgressIndicator(
                            progress = { state.packProgress?.takeIf { it.first == pack.lang }?.second ?: 0f },
                            modifier = Modifier.fillMaxWidth(0.4f),
                        )
                        PackState.Installed -> IconButton(onClick = { viewModel.deletePack(pack.lang) }) {
                            Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.pack_delete))
                        }
                    }
                }
            }

            Text(stringResource(R.string.remote_bt_title), style = MaterialTheme.typography.titleMedium)
            KeyAction.entries.forEach { action ->
                TextButton(
                    onClick = { rebinding = action },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(stringResource(keyActionLabelRes(action)))
                        Text(state.keyMap[action]?.let(::keyName) ?: "—")
                    }
                }
            }
            OutlinedButton(onClick = viewModel::resetKeys) { Text(stringResource(R.string.reset_keys)) }

            Text(stringResource(R.string.backup_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.backup_note),
                style = MaterialTheme.typography.bodySmall,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = viewModel::exportLibrary) { Text(stringResource(R.string.export_library)) }
                OutlinedButton(onClick = { openBackup.launch(arrayOf("application/zip", "application/octet-stream")) }) {
                    Text(stringResource(R.string.import_backup))
                }
            }

            state.savedMessage?.let { message ->
                Text(message, color = MaterialTheme.colorScheme.primary)
            }

            TextButton(onClick = { aboutOpen = true }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.about))
            }
        }
    }

    // Диалог слушает следующую нажатую клавишу пульта; ESC/Отмена — без изменений.
    // Слушатель обязан жить внутри контента dialog-окна на focusable-узле:
    // модификатор на AlertDialog в дерево диалога не попадает и клавиши не видит
    // (проверено на устройстве 02.12: PAGE_UP не доходил, ESC/back — только window policy).
    rebinding?.let { action ->
        val capture = remember { FocusRequester() }
        AlertDialog(
            onDismissRequest = { rebinding = null },
            title = { Text(stringResource(keyActionLabelRes(action))) },
            text = {
                Box(
                    Modifier
                        .onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown &&
                                event.nativeKeyEvent.keyCode != KeyEvent.KEYCODE_ESCAPE
                            ) {
                                viewModel.rebindKey(action, event.nativeKeyEvent.keyCode)
                            }
                            rebinding = null
                            true
                        }
                        .focusRequester(capture)
                        .focusable(),
                ) {
                    Text(stringResource(R.string.press_remote_key))
                }
            },
            confirmButton = { TextButton(onClick = { rebinding = null }) { Text(stringResource(R.string.cancel)) } },
        )
        LaunchedEffect(action) { capture.requestFocus() }
    }

    if (aboutOpen) {
        val context = LocalContext.current
        val version = remember { appVersionName(context) }
        AlertDialog(
            onDismissRequest = { aboutOpen = false },
            icon = {
                Image(
                    painter = painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = null,
                    modifier = Modifier.size(64.dp),
                )
            },
            title = { Text("Teleprompter Pro") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(stringResource(R.string.about_by))
                    Text(
                        stringResource(R.string.about_version, version),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val uriHandler = LocalUriHandler.current
                    TextButton(onClick = { uriHandler.openUri(GITHUB_URL) }) { Text("GitHub") }
                }
            },
            confirmButton = { TextButton(onClick = { aboutOpen = false }) { Text(stringResource(R.string.ok)) } },
        )
    }
}

/** KEYCODE_DPAD_CENTER -> DPAD_CENTER: короткое имя для списка маппинга. */
private fun keyName(keyCode: Int): String =
    KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_")

/** versionName установленного пакета; на API < 33 — устаревшая перегрузка без flags. */
@Suppress("DEPRECATION")
private fun appVersionName(context: Context): String =
    (
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            context.packageManager.getPackageInfo(context.packageName, 0)
        }
    ).versionName ?: ""

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onValueChange: (Float) -> Unit,
) {
    Column {
        Text(label)
        Slider(value = value, onValueChange = onValueChange, valueRange = valueRange, steps = steps)
    }
}
