package io.github.gambantein.whovtmgmt.ui.textpick

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.gambantein.whovtmgmt.R
import io.github.gambantein.whovtmgmt.domain.InsertMode
import io.github.gambantein.whovtmgmt.domain.model.ItemKind
import io.github.gambantein.whovtmgmt.domain.model.TextTarget
import io.github.gambantein.whovtmgmt.ui.common.labelRes
import io.github.gambantein.whovtmgmt.ui.form.FormEvent
import io.github.gambantein.whovtmgmt.ui.form.ItemFormViewModel
import io.github.gambantein.whovtmgmt.ui.theme.AppColors
import kotlin.math.min

/**
 * SC-10 写真から文字を拾う（設計書 5.5.1）。
 * 写真の文字を行ごとの枠で表示し、選んだ枠の文字を正式名称・略称・メーカー名に入れる。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextPickerScreen(viewModel: ItemFormViewModel, onDone: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val tp = state.textPick
    val resources = LocalResources.current
    val snackbar = remember { SnackbarHostState() }
    var confirmTarget by remember { mutableStateOf<TextTarget?>(null) }

    LaunchedEffect(Unit) { viewModel.loadText() }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            if (event is FormEvent.Inserted) {
                snackbar.showSnackbar(
                    resources.getString(R.string.inserted_to, resources.getString(event.target.labelRes(viewModel.state.value.draft.kind))),
                )
            }
        }
    }

    // 種類が「書籍」なら、入れる先は書籍名・著者・出版社（設計書 3.12）
    val book = state.draft.kind == ItemKind.BOOK
    val apply: (TextTarget) -> Unit = { target ->
        if (viewModel.needsInsertConfirm(target)) confirmTarget = target else viewModel.applyPicked(target, InsertMode.REPLACE)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.text_pick_title)) },
                navigationIcon = {
                    IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back_cd)) }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                ),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Surface(shadowElevation = 4.dp) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = tp.pickedText,
                        onValueChange = viewModel::setPickedText,
                        label = { Text(stringResource(R.string.picked_text)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val enabled = tp.pickedText.isNotBlank()
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { apply(TextTarget.OFFICIAL_NAME) }, enabled = enabled, modifier = Modifier.weight(1f).height(48.dp)) {
                            Text(stringResource(if (book) R.string.to_book_title else R.string.to_official_name), maxLines = 1)
                        }
                        OutlinedButton(onClick = { apply(TextTarget.SHORT_NAME) }, enabled = enabled, modifier = Modifier.weight(1f).height(48.dp)) {
                            Text(stringResource(if (book) R.string.to_author else R.string.to_short_name), maxLines = 1)
                        }
                        OutlinedButton(onClick = { apply(TextTarget.MAKER) }, enabled = enabled, modifier = Modifier.weight(1f).height(48.dp)) {
                            Text(stringResource(if (book) R.string.to_publisher else R.string.to_maker), maxLines = 1)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = viewModel::clearSelection, enabled = tp.selected.isNotEmpty()) {
                            Text(stringResource(R.string.clear_selection))
                        }
                        Spacer(Modifier.weight(1f))
                        Button(onClick = onDone, modifier = Modifier.height(48.dp)) { Text(stringResource(R.string.done)) }
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).background(AppColors.Sub)) {
            val bitmap = tp.bitmap
            when {
                tp.loading -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.text_pick_loading), color = Color.White)
                }
                tp.failed || bitmap == null -> Message(stringResource(R.string.text_pick_failed))
                tp.lines.isEmpty() -> Message(stringResource(R.string.text_pick_none))
                else -> {
                    PhotoWithBoxes(
                        bitmap = bitmap,
                        state = tp,
                        onTapLine = viewModel::toggleLine,
                    )
                    Text(
                        stringResource(R.string.text_pick_hint),
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 8.dp)
                            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }

    confirmTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmTarget = null },
            title = { Text(stringResource(R.string.insert_conflict_title, stringResource(target.labelRes(state.draft.kind)))) },
            text = { Text(state.draft.text(target)) },
            confirmButton = {
                Row {
                    TextButton(onClick = {
                        viewModel.applyPicked(target, InsertMode.APPEND)
                        confirmTarget = null
                    }) { Text(stringResource(R.string.append)) }
                    TextButton(onClick = {
                        viewModel.applyPicked(target, InsertMode.REPLACE)
                        confirmTarget = null
                    }) { Text(stringResource(R.string.replace)) }
                }
            },
            dismissButton = { TextButton(onClick = { confirmTarget = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun Message(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, color = Color.White, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
    }
}

/** 写真の上に行ごとの枠を重ねる。写真は拡大・移動でき、枠のタップで選ぶ */
@Composable
private fun PhotoWithBoxes(
    bitmap: android.graphics.Bitmap,
    state: io.github.gambantein.whovtmgmt.ui.form.TextPickState,
    onTapLine: (Int) -> Unit,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val transform = rememberTransformableState { _, zoom, pan, _ ->
        scale = (scale * zoom).coerceIn(1f, 5f)
        offset = if (scale == 1f) Offset.Zero else offset + pan
    }
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current

    BoxWithConstraints(Modifier.fillMaxSize().transformable(transform)) {
        val viewW = constraints.maxWidth.toFloat()
        val viewH = constraints.maxHeight.toFloat()
        // ContentScale.Fit と同じ計算で、画像上の座標を画面上の座標に直す
        val fit = min(viewW / bitmap.width, viewH / bitmap.height)
        val dx = (viewW - bitmap.width * fit) / 2
        val dy = (viewH - bitmap.height * fit) / 2

        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                }
                .pointerInput(state.lines, fit) {
                    detectTapGestures { tap ->
                        val x = (tap.x - dx) / fit
                        val y = (tap.y - dy) / fit
                        val slop = 12 / fit
                        val index = state.lines.indexOfFirst { line ->
                            val b = line.box
                            x >= b.left - slop && x <= b.right + slop && y >= b.top - slop && y <= b.bottom + slop
                        }
                        if (index >= 0) onTapLine(index)
                    }
                },
        ) {
            Image(image, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            Canvas(Modifier.fillMaxSize()) {
                val stroke = with(density) { 2.dp.toPx() } / scale
                state.lines.forEachIndexed { i, line ->
                    val b = line.box
                    val topLeft = Offset(dx + b.left * fit, dy + b.top * fit)
                    val size = Size((b.right - b.left) * fit, (b.bottom - b.top) * fit)
                    val order = state.selected.indexOf(i)
                    if (order >= 0) {
                        drawRoundRect(AppColors.Accent.copy(alpha = 0.3f), topLeft, size, CornerRadius(4f))
                        drawRoundRect(AppColors.Accent, topLeft, size, CornerRadius(4f), style = Stroke(stroke * 1.5f))
                        // 選んだ順の番号
                        val r = with(density) { 10.dp.toPx() } / scale
                        val center = Offset(topLeft.x + size.width, topLeft.y)
                        drawCircle(AppColors.Accent, r, center)
                        val label = textMeasurer.measure(
                            (order + 1).toString(),
                            TextStyle(fontSize = (12 / scale).sp, fontWeight = FontWeight.Bold, color = AppColors.Text),
                        )
                        drawText(label, topLeft = Offset(center.x - label.size.width / 2f, center.y - label.size.height / 2f))
                    } else {
                        drawRoundRect(AppColors.Main, topLeft, size, CornerRadius(4f), style = Stroke(stroke))
                    }
                }
            }
        }
    }
}
