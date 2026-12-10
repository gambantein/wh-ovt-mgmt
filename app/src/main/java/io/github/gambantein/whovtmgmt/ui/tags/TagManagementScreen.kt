package io.github.gambantein.whovtmgmt.ui.tags

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.gambantein.whovtmgmt.R
import io.github.gambantein.whovtmgmt.data.AddTagResult
import io.github.gambantein.whovtmgmt.data.TagRepository
import io.github.gambantein.whovtmgmt.domain.model.Tag
import io.github.gambantein.whovtmgmt.ui.theme.AppColors
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TagRow(val tag: Tag, val usage: Int)

sealed interface TagEvent {
    data class Added(val name: String) : TagEvent
    data class Deleted(val name: String) : TagEvent
}

@HiltViewModel
class TagManagementViewModel @Inject constructor(private val repository: TagRepository) : ViewModel() {
    val rows: StateFlow<List<TagRow>> = combine(repository.observeAll(), repository.observeUsage()) { tags, usage ->
        tags.map { TagRow(it, usage[it.id] ?: 0) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _events = Channel<TagEvent>(Channel.BUFFERED)
    val events: Flow<TagEvent> = _events.receiveAsFlow()

    /** 追加できなかったときは理由を返す（null は成功または処理中） */
    fun add(name: String, onResult: (AddTagResult) -> Unit) {
        viewModelScope.launch {
            val result = repository.add(name)
            if (result == AddTagResult.ADDED) _events.trySend(TagEvent.Added(name.trim()))
            onResult(result)
        }
    }

    fun delete(tag: Tag) {
        viewModelScope.launch {
            if (repository.delete(tag.id)) _events.trySend(TagEvent.Deleted(tag.name))
        }
    }
}

/** SC-12 タグの管理（設計書 5.9） */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagManagementScreen(viewModel: TagManagementViewModel, onBack: () -> Unit) {
    val rows by viewModel.rows.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val snackbar = remember { SnackbarHostState() }
    var name by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<AddTagResult?>(null) }
    var confirmDelete by remember { mutableStateOf<TagRow?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            snackbar.showSnackbar(
                when (event) {
                    is TagEvent.Added -> resources.getString(R.string.tag_added, event.name)
                    is TagEvent.Deleted -> resources.getString(R.string.tag_deleted, event.name)
                },
            )
        }
    }

    val submit = {
        viewModel.add(name) { result ->
            if (result == AddTagResult.ADDED) {
                name = ""
                error = null
            } else {
                error = result
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.tags_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back_cd)) }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                ),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.tags_desc), style = MaterialTheme.typography.bodyMedium, color = AppColors.Sub)
                Row(verticalAlignment = Alignment.Top) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = {
                            name = it
                            error = null
                        },
                        label = { Text(stringResource(R.string.tag_new_label)) },
                        isError = error != null,
                        supportingText = error?.let { e ->
                            {
                                Text(
                                    stringResource(
                                        when (e) {
                                            AddTagResult.BLANK -> R.string.tag_error_blank
                                            AddTagResult.TOO_LONG -> R.string.tag_error_too_long
                                            AddTagResult.DUPLICATE -> R.string.tag_error_duplicate
                                            AddTagResult.ADDED -> R.string.tag_add
                                        },
                                    ),
                                )
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = submit, modifier = Modifier.padding(top = 8.dp).heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.tag_add))
                    }
                }
            }
            HorizontalDivider(color = AppColors.Line)
            LazyColumn(contentPadding = PaddingValues(bottom = 32.dp)) {
                items(rows, key = { it.tag.id }) { row ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(row.tag.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text(stringResource(R.string.tag_usage, row.usage), style = MaterialTheme.typography.bodyMedium, color = AppColors.Sub)
                        Spacer(Modifier.width(8.dp))
                        if (row.tag.builtIn) {
                            Icon(
                                Icons.Filled.Lock,
                                stringResource(R.string.tag_builtin_cd),
                                tint = AppColors.Sub,
                                modifier = Modifier.padding(12.dp).size(24.dp),
                            )
                        } else {
                            IconButton(onClick = { confirmDelete = row }) {
                                Icon(Icons.Filled.DeleteOutline, stringResource(R.string.tag_delete_cd, row.tag.name), tint = AppColors.Danger)
                            }
                        }
                    }
                    HorizontalDivider(color = AppColors.SelectedRow)
                }
            }
        }
    }

    confirmDelete?.let { row ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(stringResource(R.string.tag_delete_title)) },
            text = {
                Text(
                    if (row.usage > 0) stringResource(R.string.tag_delete_message_used, row.tag.name, row.usage)
                    else stringResource(R.string.tag_delete_message, row.tag.name),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.delete(row.tag)
                        confirmDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Danger, contentColor = Color.White),
                ) { Text(stringResource(R.string.delete_confirm)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
