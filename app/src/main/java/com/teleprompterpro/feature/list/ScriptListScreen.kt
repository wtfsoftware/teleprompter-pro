package com.teleprompterpro.feature.list

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.teleprompterpro.R
import com.teleprompterpro.domain.model.Folder
import com.teleprompterpro.feature.overlay.OverlayService
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScriptListScreen(
    onOpenScript: (Long) -> Unit,
    onPlayScript: (Long, List<Long>) -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: ScriptListViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var deleteScriptId by remember { mutableStateOf<Long?>(null) }
    var deleteFolderId by remember { mutableStateOf<Long?>(null) }
    var showFolderDialog by remember { mutableStateOf(false) }
    var menuScriptId by remember { mutableStateOf<Long?>(null) }

    val saveTxt = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri -> if (uri != null) viewModel.writeExport(uri) }
    val exportReq by viewModel.export.collectAsStateWithLifecycle()
    LaunchedEffect(exportReq) { exportReq?.let { saveTxt.launch(it.first) } }

    val context = LocalContext.current
    val activity = LocalActivity.current
    val askNotifications =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    fun startInOverlay(id: Long) {
        if (!Settings.canDrawOverlays(context)) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            // Сервис стартует и без разрешения — уведомление появится после выдачи.
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        OverlayService.start(context, id)
        // Уводим своё UI с переднего плана: текст должен идти поверх чистого экрана,
        // а не поверх списка этого же приложения.
        activity?.moveTaskToBack(true)
    }

    LaunchedEffect(Unit) {
        viewModel.navEvents.collect { event ->
            when (event) {
                is ScriptListViewModel.NavEvent.OpenScript -> onOpenScript(event.id)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Teleprompter Pro") },
                actions = {
                    if (state.queue.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                onPlayScript(state.queue.first(), state.queue.drop(1))
                                viewModel.onQueueCleared()
                            },
                        ) {
                            Text(stringResource(R.string.queue_count, state.queue.size))
                        }
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.settings))
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = viewModel::onCreateScript) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.new_script))
            }
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding)) {
            OutlinedTextField(
                value = state.query,
                onValueChange = viewModel::onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                placeholder = { Text(stringResource(R.string.search_hint)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
            )
            FolderChips(
                folders = state.folders,
                activeFolderId = state.activeFolderId,
                onSelect = viewModel::onFolderSelected,
                onAdd = { showFolderDialog = true },
                onDelete = { deleteFolderId = it },
            )
            if (state.rows.isEmpty() && state.loaded) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.no_scripts), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
                items(state.rows, key = { it.id }) { row ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .clickable { onOpenScript(row.id) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(row.title, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = buildString {
                                        append(DateFormat.getDateInstance().format(Date(row.updatedAt)))
                                        row.folderName?.let { append(" · $it") }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { onPlayScript(row.id, emptyList()) }) {
                                Icon(Icons.Default.PlayArrow, contentDescription = stringResource(R.string.read))
                            }
                            Box {
                                IconButton(onClick = { menuScriptId = row.id }) {
                                    Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.more))
                                }
                                DropdownMenu(
                                    expanded = menuScriptId == row.id,
                                    onDismissRequest = { menuScriptId = null },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.read_in_glass)) },
                                        onClick = {
                                            menuScriptId = null
                                            startInOverlay(row.id)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (row.id in state.queue) stringResource(R.string.remove_from_queue) else stringResource(R.string.add_to_queue)) },
                                        onClick = {
                                            menuScriptId = null
                                            viewModel.onQueueToggle(row.id)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.export_txt)) },
                                        onClick = {
                                            menuScriptId = null
                                            viewModel.onExportScript(row.id)
                                        },
                                    )
                                    if (state.folders.isNotEmpty()) {
                                        HorizontalDivider()
                                        state.folders.forEach { f ->
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.move_to_folder, f.name)) },
                                                onClick = {
                                                    menuScriptId = null
                                                    viewModel.onMoveToFolder(row.id, f.id)
                                                },
                                            )
                                        }
                                        if (row.folderName != null) {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.no_folder)) },
                                                onClick = {
                                                    menuScriptId = null
                                                    viewModel.onMoveToFolder(row.id, null)
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                            IconButton(onClick = { deleteScriptId = row.id }) {
                                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete))
                            }
                        }
                    }
                }
            }
        }
    }

    deleteScriptId?.let { id ->
        AlertDialog(
            onDismissRequest = { deleteScriptId = null },
            title = { Text(stringResource(R.string.delete_script_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.onDeleteScript(id)
                    deleteScriptId = null
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deleteScriptId = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    deleteFolderId?.let { id ->
        AlertDialog(
            onDismissRequest = { deleteFolderId = null },
            title = { Text(stringResource(R.string.delete_folder_confirm)) },
            text = { Text(stringResource(R.string.delete_folder_note)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.onDeleteFolder(id)
                    deleteFolderId = null
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { deleteFolderId = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    if (showFolderDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showFolderDialog = false },
            title = { Text(stringResource(R.string.new_folder)) },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (name.isNotBlank()) viewModel.onCreateFolder(name.trim())
                        showFolderDialog = false
                    },
                ) { Text(stringResource(R.string.create)) }
            },
            dismissButton = {
                TextButton(onClick = { showFolderDialog = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun FolderChips(
    folders: List<Folder>,
    activeFolderId: Long?,
    onSelect: (Long?) -> Unit,
    onAdd: () -> Unit,
    onDelete: (Long) -> Unit,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
    ) {
        item {
            FilterChip(
                selected = activeFolderId == null,
                onClick = { onSelect(null) },
                label = { Text(stringResource(R.string.folder_all)) },
            )
        }
        items(folders, key = { it.id }) { folder ->
            FilterChip(
                selected = activeFolderId == folder.id,
                onClick = { onSelect(folder.id) },
                label = { Text(folder.name) },
            )
        }
        if (activeFolderId != null) {
            item {
                FilterChip(
                    selected = false,
                    onClick = { onDelete(activeFolderId) },
                    label = { Text(stringResource(R.string.delete_folder)) },
                    leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                )
            }
        }
        item {
            FilterChip(
                selected = false,
                onClick = onAdd,
                label = { Text(stringResource(R.string.add_folder)) },
                leadingIcon = { Icon(Icons.Default.Create, contentDescription = null) },
            )
        }
    }
}
