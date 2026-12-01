package com.teleprompterpro.feature.settings

import android.view.KeyEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.teleprompterpro.domain.control.KeyAction
import com.teleprompterpro.domain.model.MirrorMode
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var rebinding by remember { mutableStateOf<KeyAction?>(null) }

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
                title = { Text("Настройки") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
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
            Text("Профили чтения", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.profiles.forEachIndexed { index, p ->
                    FilterChip(
                        selected = index == state.activeIndex,
                        onClick = { viewModel.onActiveSelected(index) },
                        label = { Text(p.name) },
                    )
                }
                IconButton(onClick = viewModel::onProfileAdd) {
                    Icon(Icons.Default.Add, contentDescription = "Добавить профиль")
                }
                if (state.profiles.size > 1) {
                    IconButton(onClick = viewModel::onProfileRemove) {
                        Icon(Icons.Default.Delete, contentDescription = "Удалить профиль")
                    }
                }
            }
            OutlinedTextField(
                value = profile.name,
                onValueChange = viewModel::onNameChange,
                label = { Text("Имя профиля") },
                singleLine = true,
            )
            LabeledSlider(
                label = "Скорость: ${profile.wpm} слов/мин",
                value = profile.wpm.toFloat(),
                valueRange = 60f..300f,
                onValueChange = { viewModel.onWpmChange(it.roundToInt()) },
            )
            LabeledSlider(
                label = "Шрифт: ${profile.fontSizeSp.roundToInt()} sp",
                value = profile.fontSizeSp,
                valueRange = 14f..64f,
                onValueChange = viewModel::onFontSizeChange,
            )
            LabeledSlider(
                label = "Межстрочный: %.2f".format(profile.lineSpacing),
                value = profile.lineSpacing,
                valueRange = 1f..2.5f,
                onValueChange = viewModel::onLineSpacingChange,
            )
            LabeledSlider(
                label = "Линия фокуса: ${(profile.cueLine * 100).roundToInt()}% высоты",
                value = profile.cueLine,
                valueRange = 0.15f..0.60f,
                onValueChange = viewModel::onCueLineChange,
            )
            LabeledSlider(
                label = "Выдох: ${profile.breathMs} мс",
                value = profile.breathMs.toFloat(),
                valueRange = 0f..1500f,
                steps = 29,
                onValueChange = { viewModel.onBreathChange(it.roundToInt()) },
            )
            Text("Зеркалирование", style = MaterialTheme.typography.titleMedium)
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
                Text("Инверсия цвета")
                Switch(checked = profile.invert, onCheckedChange = viewModel::onInvertChange)
            }
            OutlinedButton(onClick = viewModel::saveProfiles) { Text("Сохранить профили") }

            Text(
                "Словарь терминов (по одному в строке)",
                style = MaterialTheme.typography.titleMedium,
            )
            OutlinedTextField(
                value = state.glossaryText,
                onValueChange = viewModel::onGlossaryChange,
                minLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedButton(onClick = viewModel::saveGlossary) { Text("Сохранить словарь") }

            Text("Пульт (клавиша BT-HID)", style = MaterialTheme.typography.titleMedium)
            KeyAction.entries.forEach { action ->
                TextButton(
                    onClick = { rebinding = action },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(action.label)
                        Text(state.keyMap[action]?.let(::keyName) ?: "—")
                    }
                }
            }
            OutlinedButton(onClick = viewModel::resetKeys) { Text("Сбросить клавиши") }

            Text("Резервная копия", style = MaterialTheme.typography.titleMedium)
            Text(
                "zip со сценариями и настройками. Импорт добавляет сценарии и заменяет настройки.",
                style = MaterialTheme.typography.bodySmall,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = viewModel::exportLibrary) { Text("Экспорт библиотеки") }
                OutlinedButton(onClick = { openBackup.launch(arrayOf("application/zip", "application/octet-stream")) }) {
                    Text("Импорт из копии")
                }
            }

            state.savedMessage?.let { message ->
                Text(message, color = MaterialTheme.colorScheme.primary)
            }
        }
    }

    // Диалог слушает следующую нажатую клавишу пульта; ESC/Отмена — без изменений.
    rebinding?.let { action ->
        AlertDialog(
            onDismissRequest = { rebinding = null },
            modifier = Modifier.onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.nativeKeyEvent.keyCode != KeyEvent.KEYCODE_ESCAPE) {
                    viewModel.rebindKey(action, event.nativeKeyEvent.keyCode)
                }
                rebinding = null
                true
            },
            title = { Text(action.label) },
            text = { Text("Нажмите клавишу пульта") },
            confirmButton = { TextButton(onClick = { rebinding = null }) { Text("Отмена") } },
        )
    }
}

/** KEYCODE_DPAD_CENTER -> DPAD_CENTER: короткое имя для списка маппинга. */
private fun keyName(keyCode: Int): String =
    KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_")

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
