package io.github.gambantein.whovtmgmt.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.github.gambantein.whovtmgmt.R
import io.github.gambantein.whovtmgmt.domain.model.Item
import io.github.gambantein.whovtmgmt.domain.model.TextTarget
import io.github.gambantein.whovtmgmt.ui.common.display
import io.github.gambantein.whovtmgmt.ui.common.displayOrDash
import io.github.gambantein.whovtmgmt.ui.common.labelRes
import io.github.gambantein.whovtmgmt.ui.common.manufactureDateLabelRes
import io.github.gambantein.whovtmgmt.ui.common.orDash
import io.github.gambantein.whovtmgmt.ui.theme.AppColors
import kotlinx.coroutines.delay
import java.io.File

/** SC-05 詳細ダイアログ（設計書 5.6） */
@Composable
fun ItemDetailDialog(
    itemId: Long,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDeleted: () -> Unit,
    viewModel: ItemDetailViewModel = hiltViewModel(key = "detail"),
) {
    LaunchedEffect(itemId) { viewModel.setId(itemId) }
    val item by viewModel.item.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    var zoom by remember { mutableStateOf(false) }

    LaunchedEffect(message) {
        if (message != null) {
            delay(2_500)
            viewModel.clearMessage()
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            modifier = Modifier.fillMaxWidth(0.92f),
        ) {
            val current = item
            Column(Modifier.padding(20.dp)) {
                Text(stringResource(R.string.detail_title), style = MaterialTheme.typography.titleLarge, color = AppColors.DarkSurface)
                Spacer(Modifier.height(12.dp))
                // 内容が長い場合はダイアログ内をスクロール（ボタン行は固定）
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    if (current != null) {
                        DetailPhoto(current.photoPath, onClick = { zoom = true })
                        Spacer(Modifier.height(12.dp))
                        DetailFields(current)
                    }
                }
                Spacer(Modifier.height(12.dp))
                message?.let {
                    val text = when (it) {
                        is DetailMessage.StockedIn -> stringResource(R.string.stock_in_done, it.quantity)
                        is DetailMessage.StockedOut -> stringResource(R.string.stock_out_done, it.quantity)
                        DetailMessage.OutOfStock -> stringResource(R.string.stock_out_empty)
                    }
                    Text(text, color = AppColors.Main, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = viewModel::stockIn,
                        enabled = current != null && !busy,
                        modifier = Modifier.weight(1f).height(56.dp),
                    ) { Text(stringResource(R.string.stock_in)) }
                    Button(
                        onClick = viewModel::stockOut,
                        enabled = current != null && current.quantity > 0 && !busy,
                        modifier = Modifier.weight(1f).height(56.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent, contentColor = AppColors.Text),
                    ) { Text(stringResource(R.string.stock_out)) }
                }
                Spacer(Modifier.height(8.dp))
                // 削除は赤字にし、入庫・出庫から離して置く
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onEdit, enabled = current != null && !busy, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.edit))
                    }
                    TextButton(
                        onClick = { confirmDelete = true },
                        enabled = current != null && !busy,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.delete), color = AppColors.Danger) }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.close), color = AppColors.DarkSurface)
                    }
                }
            }
        }
    }

    val current = item
    if (confirmDelete && current != null) {
        DeleteConfirmDialog(
            name = current.officialName,
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                viewModel.delete(onDeleted)
            },
        )
    }
    if (zoom && current?.photoPath != null) {
        PhotoZoomDialog(path = current.photoPath, onDismiss = { zoom = false })
    }
}

@Composable
private fun DetailPhoto(photoPath: String?, onClick: () -> Unit) {
    val modifier = Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(8.dp)).background(AppColors.Line)
    if (photoPath == null) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Filled.Inventory2, null, tint = Color.White, modifier = Modifier.size(48.dp))
                Text(stringResource(R.string.no_photo), color = Color.White)
            }
        }
    } else {
        AsyncImage(
            model = photoFile(photoPath),
            contentDescription = stringResource(R.string.photo_cd),
            contentScale = ContentScale.Crop,
            modifier = modifier.clickable(onClick = onClick),
        )
    }
}

@Composable
private fun DetailFields(item: Item) {
    // 種類が「書籍」なら、見出しを書籍名・著者・出版社・出版年月日にする（設計書 3.12）
    val rows = listOf(
        R.string.field_kind to stringResource(item.kind.labelRes()),
        TextTarget.OFFICIAL_NAME.labelRes(item.kind) to item.officialName.orDash(),
        TextTarget.SHORT_NAME.labelRes(item.kind) to item.shortName.orDash(),
        TextTarget.MAKER.labelRes(item.kind) to item.maker.orDash(),
        item.kind.manufactureDateLabelRes() to item.manufactureDate.displayOrDash(),
        R.string.field_tag to (item.tagName ?: "—"),
        R.string.field_address to item.address.orDash(),
        R.string.field_inbound_date to item.inboundDate.display(),
        R.string.field_outbound_date to item.outboundDate.display(),
        R.string.field_quantity to item.quantity.toString(),
        R.string.field_note to item.note.orDash(),
        R.string.field_barcode to item.barcode.orDash(),
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEach { (label, value) ->
            Row {
                Text(
                    stringResource(label),
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppColors.Sub,
                    modifier = Modifier.width(120.dp),
                )
                Text(
                    value,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (label == R.string.field_quantity) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}

/** SC-07 削除確認 */
@Composable
private fun DeleteConfirmDialog(name: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.DeleteOutline, null, tint = AppColors.Danger) },
        title = { Text(stringResource(R.string.delete_confirm_title)) },
        text = { Text(stringResource(R.string.delete_confirm_message, name)) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Danger, contentColor = Color.White),
            ) { Text(stringResource(R.string.delete_confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** SC-06 写真拡大 */
@Composable
private fun PhotoZoomDialog(path: String, onDismiss: () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val transform = rememberTransformableState { _, zoomChange, panChange, _ ->
        scale = (scale * zoomChange).coerceIn(1f, 6f)
        offset = if (scale == 1f) Offset.Zero else offset + panChange
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AsyncImage(
                model = photoFile(path),
                contentDescription = stringResource(R.string.photo_cd),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .transformable(transform)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    },
            )
            IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp)) {
                Icon(Icons.Filled.Close, stringResource(R.string.close), tint = Color.White)
            }
            Text(
                stringResource(R.string.pinch_zoom),
                color = AppColors.Line,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 32.dp),
            )
        }
    }
}

@Composable
internal fun photoFile(path: String): File {
    val context = androidx.compose.ui.platform.LocalContext.current
    return remember(path) { if (path.startsWith("/")) File(path) else File(context.filesDir, path) }
}
