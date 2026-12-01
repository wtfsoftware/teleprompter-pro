package com.teleprompterpro.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.teleprompterpro.domain.model.MirrorMode
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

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

            state.savedMessage?.let { message ->
                Text(message, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column {
        Text(label)
        Slider(value = value, onValueChange = onValueChange, valueRange = valueRange)
    }
}
