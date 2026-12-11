package io.github.gambantein.whovtmgmt.ui.list

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import io.github.gambantein.whovtmgmt.R
import io.github.gambantein.whovtmgmt.domain.model.Column as ListColumn
import io.github.gambantein.whovtmgmt.domain.model.ItemKind
import io.github.gambantein.whovtmgmt.ui.common.displayOrDash
import io.github.gambantein.whovtmgmt.ui.common.manufactureRowRes
import io.github.gambantein.whovtmgmt.domain.model.Item
import io.github.gambantein.whovtmgmt.domain.model.ListSettings
import io.github.gambantein.whovtmgmt.domain.model.ScannedCode
import io.github.gambantein.whovtmgmt.domain.model.SortKey
import io.github.gambantein.whovtmgmt.ui.common.display
import io.github.gambantein.whovtmgmt.ui.common.labelRes
import io.github.gambantein.whovtmgmt.ui.detail.ItemDetailDialog
import io.github.gambantein.whovtmgmt.ui.theme.AppColors

/** SC-01 品物一覧（設計書 5.2） */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemListScreen(
    viewModel: ItemListViewModel,
    onAddFromPhoto: () -> Unit,
    onAddFromForm: () -> Unit,
    onScan: () -> Unit,
    onEdit: (Long) -> Unit,
    onRegisterBarcode: (ScannedCode) -> Unit,
    onOpenDataManagement: () -> Unit = {},
    onOpenTags: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    val snackbar = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    var sortMenu by remember { mutableStateOf(false) }
    var settingsSheet by rememberSaveable { mutableStateOf(false) }
    var searchSheet by rememberSaveable { mutableStateOf(false) }
    var addMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            val text = when (event) {
                ListEvent.Deleted -> resources.getString(R.string.deleted)
                ListEvent.Saved -> resources.getString(R.string.saved)
            }
            snackbar.showSnackbar(text)
        }
    }
    // 保存直後・スキャン検索で1件見つかったとき、その行を画面内に出す
    LaunchedEffect(state.scrollTarget, state.rows) {
        val target = state.scrollTarget ?: return@LaunchedEffect
        val index = state.rows.indexOfFirst { it.id == target }
        if (index >= 0) {
            listState.animateScrollToItem(index)
            viewModel.consumeScrollTarget()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.list_title)) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = Color.White,
                    actionIconContentColor = Color.White,
                ),
                actions = {
                    IconButton(onClick = { searchSheet = true }) {
                        Icon(Icons.Filled.Search, stringResource(R.string.action_search))
                    }
                    Box {
                        IconButton(onClick = { sortMenu = true }) {
                            Icon(Icons.AutoMirrored.Filled.Sort, stringResource(R.string.action_sort))
                        }
                        SortMenu(
                            expanded = sortMenu,
                            settings = state.settings,
                            onDismiss = { sortMenu = false },
                            onSelect = {
                                viewModel.onSortSelected(it)
                                sortMenu = false
                            },
                        )
                    }
                    IconButton(onClick = { settingsSheet = true }) {
                        Icon(Icons.Filled.Tune, stringResource(R.string.action_display_settings))
                    }
                    Box {
                        IconButton(onClick = { moreMenu = true }) {
                            Icon(Icons.Filled.MoreVert, stringResource(R.string.more_cd))
                        }
                        DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.tags_title)) },
                                leadingIcon = { Icon(Icons.Filled.Sell, null) },
                                onClick = {
                                    moreMenu = false
                                    onOpenTags()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.data_title)) },
                                leadingIcon = { Icon(Icons.Filled.Backup, null) },
                                onClick = {
                                    moreMenu = false
                                    onOpenDataManagement()
                                },
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            Surface(shadowElevation = 4.dp) {
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(onClick = onScan, modifier = Modifier.weight(1f).height(56.dp)) {
                        Icon(Icons.Filled.QrCodeScanner, null)
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(R.string.action_scan))
                    }
                    Button(
                        onClick = viewModel::openDetail,
                        enabled = state.selectedItemId != null,
                        modifier = Modifier.weight(1f).height(56.dp),
                    ) { Text(stringResource(R.string.action_detail)) }
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { addMenu = !addMenu },
                containerColor = AppColors.Accent,
                contentColor = AppColors.Text,
            ) { Icon(if (addMenu) Icons.Filled.Close else Icons.Filled.Add, stringResource(R.string.action_add)) }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            Column(Modifier.fillMaxSize()) {
                state.barcodeFilter?.let { code ->
                    InputChip(
                        selected = true,
                        onClick = viewModel::clearFilter,
                        label = { Text(stringResource(R.string.filter_barcode, code)) },
                        leadingIcon = { Icon(Icons.Filled.QrCodeScanner, null, Modifier.size(18.dp)) },
                        trailingIcon = { Icon(Icons.Filled.Close, stringResource(R.string.clear_filter_cd), Modifier.size(18.dp)) },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
                if (state.search.isActive) {
                    InputChip(
                        selected = true,
                        onClick = { searchSheet = true },
                        label = {
                            Text(
                                stringResource(R.string.search_active, searchSummary(state.search, state.tags), state.rows.size),
                                maxLines = 2,
                            )
                        },
                        leadingIcon = { Icon(Icons.Filled.Search, null, Modifier.size(18.dp)) },
                        trailingIcon = {
                            IconButton(onClick = viewModel::clearSearch, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Filled.Close, stringResource(R.string.search_clear_cd), Modifier.size(18.dp))
                            }
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                    if (state.rows.isEmpty()) {
                        Text(
                            stringResource(R.string.search_no_result),
                            textAlign = TextAlign.Center,
                            color = AppColors.Sub,
                            modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
                        )
                    }
                }
                if (state.loaded && state.totalCount == 0) {
                    Text(
                        stringResource(R.string.list_empty),
                        textAlign = TextAlign.Center,
                        color = AppColors.Sub,
                        modifier = Modifier.fillMaxWidth().padding(top = 64.dp),
                    )
                }
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(bottom = 88.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(state.rows, key = { it.id }) { item ->
                        ItemRow(
                            item = item,
                            selected = item.id == state.selectedItemId,
                            visible = state.settings.visibleColumns,
                            showAddress = state.barcodeFilter != null,
                            onClick = { viewModel.toggleSelect(item.id) },
                        )
                        HorizontalDivider(color = AppColors.Line)
                    }
                }
            }
            // 追加メニュー（撮影から／入力から）。外側をタップすると閉じる
            AnimatedVisibility(visible = addMenu) {
                Box(
                    Modifier.fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.4f))
                        // 暗幕は読み上げの対象にしない（中のボタンはそれぞれ独立して読み上げる）
                        .pointerInput(Unit) { detectTapGestures { addMenu = false } },
                ) {
                    val photoLabel = stringResource(R.string.add_from_photo)
                    val formLabel = stringResource(R.string.add_from_form)
                    Column(
                        // ＋ボタン（56dp）の上に並べる
                        Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 88.dp),
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ExtendedFloatingActionButton(
                            onClick = { addMenu = false; onAddFromPhoto() },
                            icon = { Icon(Icons.Filled.PhotoCamera, null) },
                            text = { Text(stringResource(R.string.add_from_photo)) },
                            containerColor = Color.White,
                            contentColor = AppColors.Main,
                            // 文字が読み上げ対象から外れるため、ボタン自体に名前を付ける
                            modifier = Modifier.semantics { contentDescription = photoLabel },
                        )
                        ExtendedFloatingActionButton(
                            onClick = { addMenu = false; onAddFromForm() },
                            icon = { Icon(Icons.Filled.EditNote, null) },
                            text = { Text(stringResource(R.string.add_from_form)) },
                            containerColor = Color.White,
                            contentColor = AppColors.Main,
                            // 文字が読み上げ対象から外れるため、ボタン自体に名前を付ける
                            modifier = Modifier.semantics { contentDescription = formLabel },
                        )
                    }
                }
            }
        }
    }

    if (searchSheet) {
        ModalBottomSheet(
            onDismissRequest = { searchSheet = false },
            // 途中までの開き方をやめ、全体に開く（下の「検索」ボタンが隠れないように）
            sheetState = rememberBottomSheetState(
                SheetValue.Hidden,
                setOf(SheetValue.Hidden, SheetValue.Expanded),
            ),
        ) {
            SearchSheet(
                initial = state.search,
                tags = state.tags,
                onApply = {
                    viewModel.applySearch(it)
                    searchSheet = false
                },
                onClear = viewModel::clearSearch,
            )
        }
    }

    if (settingsSheet) {
        ModalBottomSheet(onDismissRequest = { settingsSheet = false }) {
            DisplaySettingsSheet(state.settings, onChange = viewModel::setColumnVisible)
        }
    }

    state.showDetailFor?.let { id ->
        ItemDetailDialog(
            itemId = id,
            onDismiss = viewModel::closeDetail,
            onEdit = { onEdit(id) },
            onDeleted = viewModel::onDeleted,
        )
    }

    state.unregisteredBarcode?.let { code ->
        UnregisteredDialog(
            code = code.value,
            onDismiss = viewModel::dismissUnregistered,
            onRegister = {
                viewModel.dismissUnregistered()
                onRegisterBarcode(code)
            },
        )
    }
}

@Composable
private fun ItemRow(
    item: Item,
    selected: Boolean,
    visible: Set<ListColumn>,
    showAddress: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (selected) AppColors.SelectedRow else Color.White)
            .clickable(role = Role.Checkbox, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        // 見た目はチェックボックス、動作は単一選択（設計書 5.2）
        Icon(
            if (selected) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
            contentDescription = null,
            tint = if (selected) AppColors.Main else AppColors.Sub,
            modifier = Modifier.padding(4.dp).size(28.dp),
        )
        Column(Modifier.weight(1f).padding(start = 8.dp)) {
            if (ListColumn.OFFICIAL_NAME in visible) {
                Text(
                    item.officialName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val middle = buildList {
                if (ListColumn.SHORT_NAME in visible && item.shortName.isNotBlank()) add(item.shortName)
                if (ListColumn.MAKER in visible && item.maker.isNotBlank()) add(item.maker)
                if (showAddress && item.address.isNotBlank()) add(item.address)
            }
            val tag = item.tagName?.takeIf { ListColumn.TAG in visible }
            // 種類は書籍のときだけ札を出す（その他は出さない）
            val book = ListColumn.KIND in visible && item.kind == ItemKind.BOOK
            if (middle.isNotEmpty() || tag != null || book) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (book) {
                        KindLabel(stringResource(R.string.kind_book))
                        Spacer(Modifier.width(6.dp))
                    }
                    tag?.let {
                        TagLabel(it)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        middle.joinToString(" ｜ "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppColors.DarkSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            val dates = buildList {
                if (ListColumn.INBOUND_DATE in visible) add(stringResource(R.string.row_inbound, item.inboundDate.display()))
                if (ListColumn.OUTBOUND_DATE in visible) add(stringResource(R.string.row_outbound, item.outboundDate.display()))
                // 製造年月日は、書籍なら「出版」と出す
                if (ListColumn.MANUFACTURE_DATE in visible) {
                    add(stringResource(item.kind.manufactureRowRes(), item.manufactureDate.displayOrDash()))
                }
            }
            if (dates.isNotEmpty()) {
                Text(
                    dates.joinToString("　"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppColors.Sub,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 行に出す「書籍」の札（タグの札と見分けるため塗りつぶす） */
@Composable
private fun KindLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Bold,
        color = Color.White,
        maxLines = 1,
        modifier = Modifier
            .background(AppColors.Main, RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp),
    )
}

/** 行に出すタグの小さな札 */
@Composable
private fun TagLabel(name: String) {
    Text(
        name,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Bold,
        color = AppColors.Main,
        maxLines = 1,
        modifier = Modifier
            .background(AppColors.SelectedRow, RoundedCornerShape(4.dp))
            .border(1.dp, AppColors.Main, RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp),
    )
}

@Composable
private fun SortMenu(expanded: Boolean, settings: ListSettings, onDismiss: () -> Unit, onSelect: (SortKey) -> Unit) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        Text(
            stringResource(R.string.sort_header),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = AppColors.Sub,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        SortKey.entries.forEach { key ->
            val current = key == settings.sortKey
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(key.labelRes()),
                        fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                        color = if (current) AppColors.Main else AppColors.Text,
                    )
                },
                trailingIcon = if (current) {
                    {
                        Icon(
                            if (settings.ascending) Icons.Filled.ArrowUpward else Icons.Filled.ArrowDownward,
                            stringResource(if (settings.ascending) R.string.sort_ascending_cd else R.string.sort_descending_cd),
                            tint = AppColors.Main,
                        )
                    }
                } else {
                    null
                },
                onClick = { onSelect(key) },
                modifier = if (current) Modifier.background(AppColors.SelectedRow) else Modifier,
            )
        }
    }
}

/** SC-02 表示設定。最後の1つは OFF にできない（設計書 5.3） */
@Composable
private fun DisplaySettingsSheet(settings: ListSettings, onChange: (ListColumn, Boolean) -> Unit) {
    // 項目が8つあり、画面が小さいと入りきらないのでスクロールできるようにする
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 32.dp)) {
        Text(
            stringResource(R.string.display_settings_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        ListColumn.entries.forEach { column ->
            val checked = column in settings.visibleColumns
            val isLast = checked && settings.visibleColumns.size == 1
            Row(
                Modifier.fillMaxWidth().height(56.dp).clickable(enabled = !isLast, role = Role.Checkbox) {
                    onChange(column, !checked)
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = checked, onCheckedChange = null, enabled = !isLast)
                Spacer(Modifier.size(12.dp))
                Text(
                    stringResource(column.labelRes()),
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isLast) AppColors.Sub else AppColors.Text,
                )
            }
        }
    }
}

/** SC-09 未登録の確認 */
@Composable
private fun UnregisteredDialog(code: String, onDismiss: () -> Unit, onRegister: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.SearchOff, null) },
        title = { Text(stringResource(R.string.unregistered_title)) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text(code, fontWeight = FontWeight.Bold, color = AppColors.Main)
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.unregistered_message), textAlign = TextAlign.Center)
            }
        },
        confirmButton = { Button(onClick = onRegister) { Text(stringResource(R.string.register_new)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
