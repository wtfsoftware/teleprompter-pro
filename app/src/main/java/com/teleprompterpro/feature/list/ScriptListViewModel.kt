package com.teleprompterpro.feature.list

import android.content.Context
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.teleprompterpro.R
import com.teleprompterpro.core.common.SharedIntent
import com.teleprompterpro.data.imports.ImportScripts
import com.teleprompterpro.domain.model.Folder
import com.teleprompterpro.domain.model.Script
import com.teleprompterpro.domain.repository.FolderRepository
import com.teleprompterpro.domain.repository.ScriptRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ScriptListViewModel @Inject constructor(
    private val scripts: ScriptRepository,
    private val folders: FolderRepository,
    private val importScripts: ImportScripts,
    sharedIntent: SharedIntent,
    @ApplicationContext private val app: Context,
) : ViewModel() {

    data class Row(
        val id: Long,
        val title: String,
        val updatedAt: Long,
        val folderName: String?,
    )

    data class UiState(
        val rows: List<Row> = emptyList(),
        val folders: List<Folder> = emptyList(),
        val activeFolderId: Long? = null,
        val query: String = "",
        val loaded: Boolean = false,
        /** Очередь чтения: id в порядке запуска, живёт пока открыт список. */
        val queue: List<Long> = emptyList(),
    )

    sealed interface NavEvent {
        data class OpenScript(val id: Long) : NavEvent
    }

    private data class Filter(val query: String = "", val folderId: Long? = null)

    private val filter = MutableStateFlow(Filter())
    private val queue = MutableStateFlow(emptyList<Long>())
    private val navChannel = Channel<NavEvent>(capacity = 64)
    val navEvents = navChannel.receiveAsFlow()

    /** Готовый к выгрузке .txt: имя файла + тело; экран открывает SAF «Сохранить как». */
    private val exportReq = MutableStateFlow<Pair<String, ByteArray>?>(null)
    val export: StateFlow<Pair<String, ByteArray>?> = exportReq

    val uiState: StateFlow<UiState> = combine(
        filter.debounce(250.milliseconds).flatMapLatest { f -> rowsFlow(f) },
        folders.observeAll(),
        filter,
        queue,
    ) { rows, folderList, f, q ->
        val names = folderList.associate { it.id to it.name }
        UiState(
            rows = rows.map { s -> Row(s.id, s.title, s.updatedAt, s.folderId?.let(names::get)) },
            folders = folderList,
            activeFolderId = f.folderId,
            query = f.query,
            loaded = true,
            queue = q,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    /** Поиск — по всем сценариям (AGENTS.md §2), фильтр по папке снимается. */
    private fun rowsFlow(f: Filter): Flow<List<Script>> =
        if (f.query.isBlank()) scripts.observeAll(f.folderId)
        else flow { emit(scripts.search(f.query)) }

    init {
        viewModelScope.launch {
            sharedIntent.flow.collect { intent ->
                if (intent == null) return@collect
                sharedIntent.flow.value = null
                if (!importScripts.isImport(intent)) return@collect
                try {
                    importScripts.fromIntent(intent)?.let { navChannel.send(NavEvent.OpenScript(it)) }
                } catch (e: Exception) {
                    // Молчаливый провал импорта = «приложение съело файл»; показываем причину.
                    Log.w("ImportScripts", "import failed", e)
                    Toast.makeText(app, app.getString(R.string.import_failed, e.message), Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    fun onQueryChange(query: String) {
        filter.value = filter.value.copy(query = query)
    }

    fun onFolderSelected(folderId: Long?) {
        filter.value = Filter(query = "", folderId = folderId)
    }

    fun onCreateScript() {
        viewModelScope.launch {
            val id = scripts.save(Script(title = app.getString(R.string.new_script), body = "", folderId = filter.value.folderId))
            navChannel.send(NavEvent.OpenScript(id))
        }
    }

    fun onDeleteScript(id: Long) {
        viewModelScope.launch { scripts.delete(id) }
    }

    fun onMoveToFolder(scriptId: Long, folderId: Long?) {
        viewModelScope.launch { scripts.setFolder(scriptId, folderId) }
    }

    fun onCreateFolder(name: String) {
        viewModelScope.launch { folders.create(name) }
    }

    fun onDeleteFolder(id: Long) {
        viewModelScope.launch { folders.delete(id) }
    }

    fun onQueueToggle(id: Long) {
        queue.value = if (id in queue.value) queue.value - id else queue.value + id
    }

    fun onQueueCleared() {
        queue.value = emptyList()
    }

    fun onExportScript(id: Long) {
        viewModelScope.launch {
            val s = scripts.byId(id) ?: return@launch
            val name = s.title.replace(Regex("[\\\\/:*?\"<>|\\t\\r\\n]"), " ").trim()
                .take(60).ifBlank { "scenario" }
            exportReq.value = "$name.txt" to s.body.toByteArray()
        }
    }

    fun writeExport(uri: Uri) {
        val (name, bytes) = exportReq.value ?: return
        exportReq.value = null
        runCatching {
            app.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: error(app.getString(R.string.err_open_file))
        }.onSuccess {
            Toast.makeText(app, app.getString(R.string.export_done, name), Toast.LENGTH_SHORT).show()
        }.onFailure { e ->
            Toast.makeText(app, app.getString(R.string.export_failed, e.message), Toast.LENGTH_LONG).show()
        }
    }
}
