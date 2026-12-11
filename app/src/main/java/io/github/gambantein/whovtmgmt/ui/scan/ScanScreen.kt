package io.github.gambantein.whovtmgmt.ui.scan

import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.gambantein.whovtmgmt.R
import io.github.gambantein.whovtmgmt.data.barcode.BarcodeAnalyzer
import io.github.gambantein.whovtmgmt.data.barcode.BarcodeNormalizer
import io.github.gambantein.whovtmgmt.domain.model.ScannedCode
import io.github.gambantein.whovtmgmt.data.crash.crashLogOf
import io.github.gambantein.whovtmgmt.ui.common.CameraPermissionGate
import io.github.gambantein.whovtmgmt.ui.common.CameraStartError
import kotlinx.coroutines.CancellationException
import io.github.gambantein.whovtmgmt.ui.theme.AppColors
import java.util.concurrent.Executors

/**
 * SC-08 バーコードスキャン。シャッターはなく、読み取れたら短く振動して結果を返す。
 * 入力フォーム（F12）と一覧のスキャン検索（F13）の両方から使う。
 */
@Composable
fun ScanScreen(onResult: (ScannedCode) -> Unit, onBack: () -> Unit) {
    CameraPermissionGate {
        val context = LocalContext.current
        val lifecycleOwner = LocalLifecycleOwner.current
        val haptics = LocalHapticFeedback.current
        val currentOnResult by rememberUpdatedState(onResult)
        val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
        var camera by remember { mutableStateOf<Camera?>(null) }
        var torchOn by remember { mutableStateOf(false) }
        var showManual by remember { mutableStateOf(false) }
        var delivered by remember { mutableStateOf(false) }

        val deliver: (ScannedCode) -> Unit = { code ->
            if (!delivered) {
                delivered = true
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                currentOnResult(code)
            }
        }
        val mainExecutor = remember { ContextCompat.getMainExecutor(context) }
        val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
        val crashLog = remember { crashLogOf(context) }
        // 読み取りの部品（ML Kit）はカメラと一緒に起動する。作れなかったときも落とさずに知らせる
        var analyzer by remember { mutableStateOf<BarcodeAnalyzer?>(null) }
        // カメラを起動できなかったら、落とさずに知らせる（番号の手入力は使える）
        var cameraError by remember { mutableStateOf(false) }
        var attempt by remember { mutableIntStateOf(0) }

        LaunchedEffect(attempt) {
            cameraError = false
            try {
                val reader = analyzer ?: BarcodeAnalyzer(
                    onDetected = { code -> mainExecutor.execute { deliver(code) } },
                    onError = { crashLog.recordProblem("バーコードの読み取りで問題が起きた", it) },
                ).also { analyzer = it }
                val provider = ProcessCameraProvider.awaitInstance(context)
                val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { it.setAnalyzer(analysisExecutor, reader) }
                provider.unbindAll()
                camera = provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                crashLog.recordProblem("バーコード読み取りのカメラを起動できなかった", e)
                camera = null
                cameraError = true
            }
        }
        LaunchedEffect(torchOn, camera) { camera?.cameraControl?.enableTorch(torchOn) }
        DisposableEffect(Unit) {
            onDispose {
                ProcessCameraProvider.getInstance(context).addListener(
                    { runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() } },
                    mainExecutor,
                )
                analyzer?.close()
                analysisExecutor.shutdown()
            }
        }

        Box(Modifier.fillMaxSize().background(Color.Black)) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back_cd), tint = Color.White)
                    }
                    Text(
                        stringResource(R.string.scan_title),
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { torchOn = !torchOn }) {
                        Icon(
                            if (torchOn) Icons.Filled.FlashlightOn else Icons.Filled.FlashlightOff,
                            stringResource(R.string.torch_cd),
                            tint = if (torchOn) AppColors.Accent else Color.White,
                        )
                    }
                }
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
                    if (cameraError) {
                        CameraStartError(onRetry = { attempt++ }, modifier = Modifier.fillMaxSize())
                    } else {
                        ScanFrame(Modifier.fillMaxSize())
                    }
                    if (!cameraError) {
                        Text(
                            stringResource(R.string.scan_hint),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 32.dp)
                                .background(Color.Black.copy(alpha = 0.5f))
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
                Box(
                    Modifier.fillMaxWidth().navigationBarsPadding().height(96.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    OutlinedButton(
                        onClick = { showManual = true },
                        border = BorderStroke(1.dp, Color.White),
                        modifier = Modifier.height(56.dp),
                    ) {
                        Icon(Icons.Filled.Keyboard, null, tint = Color.White)
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(R.string.manual_input), color = Color.White)
                    }
                }
            }
        }

        if (showManual) {
            ManualInputDialog(onDismiss = { showManual = false }, onConfirm = { code ->
                showManual = false
                deliver(code)
            })
        }
    }
}

/** 読み取り枠（四隅の目印） */
@Composable
private fun ScanFrame(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width * 0.75f
        val h = w * 0.6f
        val left = (size.width - w) / 2
        val top = (size.height - h) / 2
        val len = w * 0.12f
        val stroke = 6.dp.toPx()
        val c = AppColors.Accent
        fun corner(x: Float, y: Float, dx: Float, dy: Float) {
            drawLine(c, Offset(x, y), Offset(x + dx * len, y), stroke, StrokeCap.Square)
            drawLine(c, Offset(x, y), Offset(x, y + dy * len), stroke, StrokeCap.Square)
        }
        corner(left, top, 1f, 1f)
        corner(left + w, top, -1f, 1f)
        corner(left, top + h, 1f, -1f)
        corner(left + w, top + h, -1f, -1f)
    }
}

/** ラベルが読めないときの手入力。JAN は数字・桁数・チェックデジットを確認する */
@Composable
fun ManualInputDialog(onDismiss: () -> Unit, onConfirm: (ScannedCode) -> Unit, initial: String = "") {
    var text by remember { mutableStateOf(initial) }
    var error by remember { mutableStateOf(false) }
    val submit = {
        val code = BarcodeNormalizer.fromManualInput(text)
        if (code == null) error = true else onConfirm(code)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.manual_input)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it
                    error = false
                },
                label = { Text(stringResource(R.string.manual_input_label)) },
                isError = error,
                supportingText = if (error) {
                    { Text(stringResource(R.string.barcode_invalid)) }
                } else {
                    null
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
            )
        },
        confirmButton = { TextButton(onClick = submit) { Text(stringResource(R.string.confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
