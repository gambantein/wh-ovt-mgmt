package io.github.gambantein.whovtmgmt.ui.form

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import androidx.annotation.StringRes
import io.github.gambantein.whovtmgmt.R
import io.github.gambantein.whovtmgmt.domain.Suggestions
import io.github.gambantein.whovtmgmt.domain.model.ItemKind
import io.github.gambantein.whovtmgmt.domain.model.PartialDate
import io.github.gambantein.whovtmgmt.domain.model.Tag
import io.github.gambantein.whovtmgmt.domain.model.TextTarget
import io.github.gambantein.whovtmgmt.ui.common.display
import io.github.gambantein.whovtmgmt.ui.common.displayOrDash
import io.github.gambantein.whovtmgmt.ui.common.labelRes
import io.github.gambantein.whovtmgmt.ui.common.manufactureDateLabelRes
import io.github.gambantein.whovtmgmt.ui.detail.photoFile
import io.github.gambantein.whovtmgmt.ui.scan.ManualInputDialog
import io.github.gambantein.whovtmgmt.ui.theme.AppColors
import java.time.LocalDate

/**
 * SC-04 品物登録・編集（設計書 5.5）。追加と編集で共通。
 * @param onTakeAndSave 入力から追加（F2）の「撮影して保存」。null のときは「保存」ボタン
 * @param onRetake 編集時の「写真を撮り直す」。null のときは出さない
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemFormScreen(
    viewModel: ItemFormViewModel,
    onBack: () -> Unit,
    onScanBarcode: () -> Unit,
    onPickText: () -> Unit,
    onSaved: (id: Long, isNew: Boolean) -> Unit,
    onOpenExisting: (barcode: String) -> Unit,
    onTakeAndSave: (() -> Unit)? = null,
    onRetake: (() -> Unit)? = null,
    onEditTags: () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val tags by viewModel.tags.collectAsStateWithLifecycle()
    val makerCandidates by viewModel.makerCandidates.collectAsStateWithLifecycle()
    val addressCandidates by viewModel.addressCandidates.collectAsStateWithLifecycle()
    val draft = state.draft
    val resources = LocalResources.current
    val snackbar = remember { SnackbarHostState() }
    val currentOnSaved by rememberUpdatedState(onSaved)
    var confirmDiscard by remember { mutableStateOf(false) }
    var manualInput by remember { mutableStateOf(false) }
    var datePickerFor by remember { mutableStateOf<DateField?>(null) }
    var quantityText by remember(state.initialized) { mutableStateOf(draft.quantity.toString()) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is FormEvent.Saved -> currentOnSaved(event.id, event.isNew)
                FormEvent.SaveFailed -> snackbar.showSnackbar(resources.getString(R.string.save_failed))
                FormEvent.NameRequired -> snackbar.showSnackbar(resources.getString(nameRequiredRes(viewModel.state.value.draft.kind)))
                is FormEvent.Autofilled -> {
                    val result = snackbar.showSnackbar(
                        message = resources.getString(R.string.autofilled),
                        actionLabel = if (event.canOverwrite) resources.getString(R.string.overwrite) else null,
                        duration = if (event.canOverwrite) SnackbarDuration.Long else SnackbarDuration.Short,
                    )
                    if (result == SnackbarResult.ActionPerformed) viewModel.overwriteFromMaster()
                }
                // 書籍DBから入れたときは、出典（国立国会図書館サーチなど）をお知らせに出す（設計書 3.13）
                is FormEvent.BookFilled -> {
                    val message = if (event.withCover) R.string.book_filled_with_cover else R.string.book_filled
                    val result = snackbar.showSnackbar(
                        message = resources.getString(message, event.source.displayName),
                        actionLabel = if (event.canOverwrite) resources.getString(R.string.overwrite) else null,
                        duration = if (event.canOverwrite) SnackbarDuration.Long else SnackbarDuration.Short,
                    )
                    if (result == SnackbarResult.ActionPerformed) viewModel.overwriteFromMaster()
                }
                FormEvent.BookNotFound -> snackbar.showSnackbar(resources.getString(R.string.book_not_found))
                FormEvent.BookLookupFailed -> snackbar.showSnackbar(resources.getString(R.string.book_lookup_failed))
                FormEvent.BookSecondCode -> snackbar.showSnackbar(resources.getString(R.string.book_second_code), duration = SnackbarDuration.Long)
                is FormEvent.Inserted -> Unit
                FormEvent.NotFound -> onBack()
            }
        }
    }

    // 入力途中で戻るときは破棄してよいか確認する（編集時は変更がある場合のみ）
    val tryBack = { if (state.dirty) confirmDiscard = true else onBack() }
    BackHandler(enabled = state.dirty) { confirmDiscard = true }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (state.isEdit) R.string.form_title_edit else R.string.form_title_add)) },
                navigationIcon = {
                    IconButton(onClick = tryBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back_cd)) }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                ),
            )
        },
        bottomBar = {
            Surface(shadowElevation = 4.dp) {
                val enabled = state.initialized && !state.saving && !state.processingPhoto
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // 入力から追加（F2）は、写真を撮らずに保存することもできる（設計書 Q4）
                    if (onTakeAndSave != null) {
                        OutlinedButton(
                            onClick = viewModel::requestSave,
                            enabled = enabled,
                            modifier = Modifier.weight(1f).height(56.dp),
                        ) {
                            // 表紙の画像が入っていれば「撮らずに保存」（その画像で保存する）
                            val label = if (draft.currentPhoto != null) R.string.save_without_capture else R.string.save_without_photo
                            Text(stringResource(label), maxLines = 1)
                        }
                    }
                    Button(
                        onClick = {
                            if (onTakeAndSave != null) {
                                if (viewModel.validate()) onTakeAndSave()
                            } else {
                                viewModel.requestSave()
                            }
                        },
                        enabled = enabled,
                        modifier = Modifier.weight(1f).height(56.dp),
                    ) {
                        if (state.saving) {
                            CircularProgressIndicator(Modifier.size(24.dp), color = Color.White, strokeWidth = 2.dp)
                        } else if (onTakeAndSave != null) {
                            Icon(Icons.Filled.PhotoCamera, null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.take_and_save))
                        } else {
                            Text(stringResource(R.string.save))
                        }
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (!state.initialized) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val photo = draft.currentPhoto
            if (photo != null) {
                PhotoRow(
                    photoPath = photo,
                    emphasizePick = draft.officialName.isBlank(),
                    processing = state.processingPhoto,
                    onPickText = onPickText,
                    onRetake = onRetake,
                )
            } else if (onRetake != null) {
                // 写真なしで登録した品物は、編集からあとで写真を撮れる
                OutlinedButton(onClick = onRetake, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Icon(Icons.Filled.PhotoCamera, null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.take_photo))
                }
            }

            // バーコード欄：読み取った値で下の名前欄が埋まるため先頭に置く（設計書 5.5）
            BarcodeField(
                value = draft.barcode,
                lookingUp = state.lookingUpBook,
                onScan = onScanBarcode,
                onManual = { manualInput = true },
                onClear = viewModel::clearBarcode,
            )
            if (state.barcodeCandidates.isNotEmpty()) {
                Text(stringResource(R.string.barcode_candidates_title), style = MaterialTheme.typography.bodyMedium, color = AppColors.Sub)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.barcodeCandidates.forEach { code ->
                        AssistChip(onClick = { viewModel.onBarcode(code) }, label = { Text(code.value) })
                    }
                }
            }
            if (state.duplicateCount > 0 && !state.isEdit) {
                Card(colors = CardDefaults.cardColors(containerColor = AppColors.SelectedRow)) {
                    Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.duplicate_found, state.duplicateCount),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { onOpenExisting(draft.barcode) }) { Text(stringResource(R.string.open_existing)) }
                    }
                }
            }

            // 種類：書籍なら下の見出しが書籍名・著者・出版社・出版年月日に変わる（設計書 3.12）
            KindSelector(kind = draft.kind, onSelect = viewModel::setKind)
            NameField(
                target = TextTarget.OFFICIAL_NAME,
                kind = draft.kind,
                value = draft.officialName,
                autofilled = TextTarget.OFFICIAL_NAME in state.autofilled,
                required = true,
                isError = state.showNameError,
                onChange = { viewModel.updateText(TextTarget.OFFICIAL_NAME, it) },
            )
            NameField(
                target = TextTarget.SHORT_NAME,
                kind = draft.kind,
                value = draft.shortName,
                autofilled = TextTarget.SHORT_NAME in state.autofilled,
                onChange = { viewModel.updateText(TextTarget.SHORT_NAME, it) },
            )
            NameField(
                target = TextTarget.MAKER,
                kind = draft.kind,
                value = draft.maker,
                autofilled = TextTarget.MAKER in state.autofilled,
                onChange = { viewModel.updateText(TextTarget.MAKER, it) },
                candidates = makerCandidates,
            )
            DateBox(
                label = stringResource(draft.kind.manufactureDateLabelRes()),
                text = draft.manufactureDate.displayOrDash(),
                hasValue = draft.manufactureDate != null,
                highlighted = state.autofilledDate,
                onPick = { datePickerFor = DateField.MANUFACTURE },
                onClear = { viewModel.setManufactureDate(null) },
                modifier = Modifier.fillMaxWidth(),
            )
            TagSelector(
                tags = tags,
                selectedId = draft.tagId,
                onSelect = { id -> viewModel.updateDraft { it.copy(tagId = id) } },
                onEditTags = onEditTags,
            )
            SuggestTextField(
                value = draft.address,
                onValueChange = { v -> viewModel.updateDraft { it.copy(address = v.take(50)) } },
                candidates = addressCandidates,
                label = { Text(stringResource(R.string.field_address)) },
            )
            DateBox(
                label = stringResource(R.string.field_inbound_date),
                text = draft.inboundDate.display(),
                hasValue = draft.inboundDate != null,
                onPick = { datePickerFor = DateField.INBOUND },
                onClear = { viewModel.updateDraft { it.copy(inboundDate = null) } },
                modifier = Modifier.fillMaxWidth(),
            )
            DateBox(
                label = stringResource(R.string.field_outbound_date),
                text = draft.outboundDate.display(),
                hasValue = draft.outboundDate != null,
                onPick = { datePickerFor = DateField.OUTBOUND },
                onClear = { viewModel.updateDraft { it.copy(outboundDate = null) } },
                modifier = Modifier.fillMaxWidth(),
            )
            QuantityField(
                text = quantityText,
                onText = { raw ->
                    val digits = raw.filter { it.isDigit() }.take(6)
                    quantityText = digits
                    viewModel.updateDraft { it.copy(quantity = digits.toIntOrNull() ?: 0) }
                },
                onStep = { delta ->
                    val next = (draft.quantity + delta).coerceAtLeast(0)
                    quantityText = next.toString()
                    viewModel.updateDraft { it.copy(quantity = next) }
                },
            )
            OutlinedTextField(
                value = draft.note,
                onValueChange = { v -> viewModel.updateDraft { it.copy(note = v.take(1000)) } },
                label = { Text(stringResource(R.string.field_note)) },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.discard_title)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    onBack()
                }) { Text(stringResource(R.string.discard), color = AppColors.Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text(stringResource(R.string.keep_editing)) } },
        )
    }
    if (manualInput) {
        ManualInputDialog(
            initial = draft.barcode,
            onDismiss = { manualInput = false },
            onConfirm = {
                manualInput = false
                viewModel.onBarcode(it)
            },
        )
    }
    datePickerFor?.let { field ->
        val initial = when (field) {
            DateField.INBOUND -> draft.inboundDate
            DateField.OUTBOUND -> draft.outboundDate
            DateField.MANUFACTURE -> draft.manufactureDate?.toLocalDate()
        }
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initial?.let { it.toEpochDay() * MILLIS_PER_DAY })
        DatePickerDialog(
            onDismissRequest = { datePickerFor = null },
            confirmButton = {
                TextButton(onClick = {
                    val picked = pickerState.selectedDateMillis?.let { LocalDate.ofEpochDay(Math.floorDiv(it, MILLIS_PER_DAY)) }
                    when (field) {
                        DateField.INBOUND -> viewModel.updateDraft { it.copy(inboundDate = picked) }
                        DateField.OUTBOUND -> viewModel.updateDraft { it.copy(outboundDate = picked) }
                        DateField.MANUFACTURE -> viewModel.setManufactureDate(picked?.let(PartialDate::of))
                    }
                    datePickerFor = null
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { datePickerFor = null }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(state = pickerState) }
    }
}

private enum class DateField { INBOUND, OUTBOUND, MANUFACTURE }

@StringRes
private fun nameRequiredRes(kind: ItemKind): Int =
    if (kind == ItemKind.BOOK) R.string.error_book_title_required else R.string.error_official_name_required

/** 種類（設計書 3.12）：書籍・その他のどちらか */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KindSelector(kind: ItemKind, onSelect: (ItemKind) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.field_kind), style = MaterialTheme.typography.bodyMedium, color = AppColors.Sub)
        val options = listOf(ItemKind.BOOK, ItemKind.OTHER)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, option ->
                SegmentedButton(
                    selected = kind == option,
                    onClick = { onSelect(option) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(option.labelRes())) }
            }
        }
    }
}

private const val MILLIS_PER_DAY = 86_400_000L

@Composable
private fun PhotoRow(
    photoPath: String,
    emphasizePick: Boolean,
    processing: Boolean,
    onPickText: () -> Unit,
    onRetake: (() -> Unit)?,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(96.dp).clip(RoundedCornerShape(8.dp)).background(AppColors.Line), contentAlignment = Alignment.Center) {
            AsyncImage(
                model = photoFile(photoPath),
                contentDescription = stringResource(R.string.photo_cd),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (processing) CircularProgressIndicator(Modifier.size(32.dp), color = Color.White)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // 正式名称が空のときは「写真から文字を拾う」を目立たせる（設計書 5.5）
            if (emphasizePick) {
                Button(onClick = onPickText, enabled = !processing, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Icon(Icons.Filled.TextFields, null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.pick_text))
                }
            } else {
                OutlinedButton(onClick = onPickText, enabled = !processing, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Icon(Icons.Filled.TextFields, null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.pick_text))
                }
            }
            onRetake?.let {
                OutlinedButton(onClick = it, enabled = !processing, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Icon(Icons.Filled.PhotoCamera, null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.retake_photo))
                }
            }
        }
    }
}

@Composable
private fun BarcodeField(value: String, lookingUp: Boolean, onScan: () -> Unit, onManual: () -> Unit, onClear: () -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = {},
        readOnly = true,
        label = { Text(stringResource(R.string.field_barcode)) },
        singleLine = true,
        supportingText = if (lookingUp) {
            {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.book_looking_up))
                }
            }
        } else {
            null
        },
        trailingIcon = {
            Row {
                IconButton(onClick = onScan) { Icon(Icons.Filled.QrCodeScanner, stringResource(R.string.barcode_scan_cd), tint = AppColors.Main) }
                IconButton(onClick = onManual) { Icon(Icons.Filled.Keyboard, stringResource(R.string.manual_input), tint = AppColors.Main) }
                if (value.isNotEmpty()) {
                    IconButton(onClick = onClear) { Icon(Icons.Filled.Close, stringResource(R.string.barcode_clear_cd)) }
                }
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun NameField(
    target: TextTarget,
    kind: ItemKind,
    value: String,
    autofilled: Boolean,
    onChange: (String) -> Unit,
    required: Boolean = false,
    isError: Boolean = false,
    candidates: List<String> = emptyList(),
) {
    val label = stringResource(target.labelRes(kind))
    // 台帳・写真から入れた欄は色を変えて示す
    val colors = if (autofilled) {
        OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = AppColors.SelectedRow,
            focusedContainerColor = AppColors.SelectedRow,
            unfocusedBorderColor = AppColors.Main,
        )
    } else {
        OutlinedTextFieldDefaults.colors()
    }
    val maxLength = when (target) {
        TextTarget.OFFICIAL_NAME -> 200
        TextTarget.SHORT_NAME -> 50
        TextTarget.MAKER -> 100
    }
    SuggestTextField(
        value = value,
        onValueChange = { onChange(it.take(maxLength)) },
        candidates = candidates,
        label = { Text(if (required) stringResource(R.string.required_label, label) else label) },
        isError = isError,
        supportingText = if (isError) {
            { Text(stringResource(nameRequiredRes(kind))) }
        } else {
            null
        },
        colors = colors,
    )
}

/**
 * 入力候補つきのテキスト欄（設計書 5.5）。
 * 文字を打つと、登録済みの値から候補を欄のすぐ下に出す。候補をタップするとその値が入る。
 */
@Composable
private fun SuggestTextField(
    value: String,
    onValueChange: (String) -> Unit,
    candidates: List<String>,
    label: @Composable () -> Unit,
    isError: Boolean = false,
    supportingText: (@Composable () -> Unit)? = null,
    colors: TextFieldColors = OutlinedTextFieldDefaults.colors(),
) {
    var typing by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    val suggestions = remember(value, candidates) { Suggestions.filter(candidates, value) }
    Column(Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = {
                typing = true
                onValueChange(it)
            },
            label = label,
            isError = isError,
            supportingText = supportingText,
            singleLine = true,
            colors = colors,
            modifier = Modifier.fillMaxWidth().onFocusChanged {
                focused = it.isFocused
                if (!it.isFocused) typing = false
            },
        )
        if (typing && focused && suggestions.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            ) {
                suggestions.forEach { suggestion ->
                    Text(
                        suggestion,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) {
                                onValueChange(suggestion)
                                typing = false
                            }
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}

/** タグ（設計書 3.10）。1つだけ選べる。選んだタグをもう一度押すとタグなしに戻る */
@Composable
private fun TagSelector(tags: List<Tag>, selectedId: Long?, onSelect: (Long?) -> Unit, onEditTags: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.field_tag), style = MaterialTheme.typography.bodyMedium, color = AppColors.Sub)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tags.forEach { tag ->
                FilterChip(
                    selected = tag.id == selectedId,
                    onClick = { onSelect(if (tag.id == selectedId) null else tag.id) },
                    label = { Text(tag.name) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
            AssistChip(
                onClick = onEditTags,
                label = { Text(stringResource(R.string.edit_tags)) },
                leadingIcon = { Icon(Icons.Filled.Sell, null, Modifier.size(18.dp)) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }
}

@Composable
private fun DateBox(
    label: String,
    text: String,
    hasValue: Boolean,
    onPick: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier,
    highlighted: Boolean = false,
) {
    OutlinedTextField(
        value = text,
        onValueChange = {},
        readOnly = true,
        label = { Text(label) },
        singleLine = true,
        // 台帳・書籍DBから入れたときは色を変えて示す
        colors = if (highlighted) {
            OutlinedTextFieldDefaults.colors(
                unfocusedContainerColor = AppColors.SelectedRow,
                focusedContainerColor = AppColors.SelectedRow,
                unfocusedBorderColor = AppColors.Main,
            )
        } else {
            OutlinedTextFieldDefaults.colors()
        },
        trailingIcon = {
            Row {
                if (hasValue) IconButton(onClick = onClear) { Icon(Icons.Filled.Close, stringResource(R.string.date_clear_cd)) }
                IconButton(onClick = onPick) { Icon(Icons.Filled.CalendarToday, stringResource(R.string.date_pick_cd), tint = AppColors.Main) }
            }
        },
        modifier = modifier,
    )
}

@Composable
private fun QuantityField(text: String, onText: (String) -> Unit, onStep: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onStep(-1) }, modifier = Modifier.size(56.dp)) {
            Icon(Icons.Filled.RemoveCircleOutline, stringResource(R.string.qty_minus_cd), tint = AppColors.Main, modifier = Modifier.size(32.dp))
        }
        OutlinedTextField(
            value = text,
            onValueChange = onText,
            label = { Text(stringResource(R.string.field_quantity)) },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.Center),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.width(140.dp),
        )
        IconButton(onClick = { onStep(1) }, modifier = Modifier.size(56.dp)) {
            Icon(Icons.Filled.AddCircleOutline, stringResource(R.string.qty_plus_cd), tint = AppColors.Main, modifier = Modifier.size(32.dp))
        }
    }
}
