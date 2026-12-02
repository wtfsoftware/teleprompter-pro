package com.teleprompterpro.feature.editor

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teleprompterpro.R
import com.teleprompterpro.data.imports.ImportFiles
import com.teleprompterpro.domain.repository.ScriptRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class EditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val scripts: ScriptRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    data class UiState(
        val id: Long = 0L,
        val title: String = "",
        val body: String = "",
        val loaded: Boolean = false,
        val canSave: Boolean = false,
        val error: String? = null,
    )

    sealed interface Event {
        data class Saved(val id: Long) : Event
        data class ImportFailed(val reason: String) : Event
        data object PasteEmpty : Event
    }

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state
    private val events = Channel<Event>(capacity = 64)
    val navEvents = events.receiveAsFlow()

    /** Снимок последнего сохранённого состояния — по нему считаем «есть изменения». */
    private var savedSnapshot: UiState? = null

    init {
        val id = savedStateHandle.get<Long>(ARG_ID) ?: 0L
        if (id == 0L) {
            _state.update { it.copy(loaded = true) }
        } else {
            viewModelScope.launch {
                val script = scripts.byId(id)
                val loaded = UiState(
                    id = id,
                    title = script?.title.orEmpty(),
                    body = script?.body.orEmpty(),
                    loaded = true,
                )
                savedSnapshot = loaded
                _state.value = loaded
            }
        }
    }

    fun onTitleChange(value: String) = update { it.copy(title = value) }

    fun onBodyChange(value: String) = update { it.copy(body = value) }

    fun onImportText(text: String) = update { current ->
        val body = if (current.body.isBlank()) text else current.body + "\n\n" + text
        current.copy(body = body, title = current.title.ifBlank { deriveTitle(body) })
    }

    fun pasteFromClipboard() {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        val text = clipboard?.primaryClip?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
        if (text.isEmpty()) events.trySend(Event.PasteEmpty) else onImportText(text)
    }

    fun importFromUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        ImportFiles.read(null, context.contentResolver.getType(uri), stream)
                    } ?: error(context.getString(R.string.err_open_file))
                }
            }.onSuccess { onImportText(it.trim()) }
                .onFailure { events.send(Event.ImportFailed(it.message ?: context.getString(R.string.err_read))) }
        }
    }

    fun save() {
        viewModelScope.launch {
            val current = _state.value
            if (current.title.isBlank() && current.body.isBlank()) return@launch
            val id = scripts.save(
                com.teleprompterpro.domain.model.Script(
                    id = current.id,
                    title = current.title.ifBlank { deriveTitle(current.body) },
                    body = current.body,
                ),
            )
            val snapshot = current.copy(id = id, canSave = false)
            savedSnapshot = snapshot
            _state.value = snapshot
            events.send(Event.Saved(id))
        }
    }

    private fun update(block: (UiState) -> UiState) {
        _state.update { old ->
            val new = block(old).copy(canSave = false)
            new.copy(canSave = new != savedSnapshot && new.loaded)
        }
    }

    private fun deriveTitle(body: String): String =
        body.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }
            .orEmpty().take(60).trimEnd('.', '!', '?').ifEmpty { context.getString(R.string.new_script) }

    companion object {
        const val ARG_ID = "id"
    }
}
