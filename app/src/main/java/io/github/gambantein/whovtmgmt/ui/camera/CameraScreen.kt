package io.github.gambantein.whovtmgmt.ui.camera

import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import io.github.gambantein.whovtmgmt.R
import io.github.gambantein.whovtmgmt.ui.common.CameraPermissionGate
import io.github.gambantein.whovtmgmt.ui.common.androidClickable
import io.github.gambantein.whovtmgmt.data.crash.crashLogOf
import io.github.gambantein.whovtmgmt.ui.common.CameraStartError
import io.github.gambantein.whovtmgmt.ui.theme.AppColors
import kotlinx.coroutines.CancellationException
import java.io.File

/**
 * SC-03 撮影。撮影 → 確認（撮り直す／この写真を使う）。
 * 「この写真を使う」の後の動きは呼び出し元が決める（設計書 6章）。
 */
@Composable
fun CameraScreen(
    newFile: () -> File,
    onUse: (File) -> Unit,
    onBack: () -> Unit,
    busy: Boolean = false,
) {
    CameraPermissionGate {
        var captured by remember { mutableStateOf<File?>(null) }
        val file = captured
        if (file == null) {
            CapturePreview(newFile = newFile, onCaptured = { captured = it }, onBack = onBack)
        } else {
            ConfirmCapture(
                file = file,
                busy = busy,
                onRetake = {
                    file.delete()
                    captured = null
                },
                onUse = { onUse(file) },
                onBack = {
                    file.delete()
                    captured = null
                },
            )
        }
    }
}

@Composable
private fun CapturePreview(newFile: () -> File, onCaptured: (File) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    val imageCapture = remember {
        ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
    }
    // 倉庫内は暗所が多いので 自動 → ON → OFF を切り替えられる（設計書 5.4）
    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_AUTO) }
    var capturing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val crashLog = remember { crashLogOf(context) }
    // カメラを起動できなかったら、落とさずに知らせてやり直せるようにする
    var cameraError by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(flashMode) { imageCapture.flashMode = flashMode }
    LaunchedEffect(attempt) {
        cameraError = false
        try {
            val provider = ProcessCameraProvider.awaitInstance(context)
            val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
            provider.unbindAll()
            provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            crashLog.recordProblem("撮影のカメラを起動できなかった", e)
            cameraError = true
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            ProcessCameraProvider.getInstance(context).addListener(
                { runCatching { ProcessCameraProvider.getInstance(context).get().unbindAll() } },
                ContextCompat.getMainExecutor(context),
            )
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
                Spacer(Modifier.weight(1f))
                IconButton(onClick = {
                    flashMode = when (flashMode) {
                        ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                        ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_OFF
                        else -> ImageCapture.FLASH_MODE_AUTO
                    }
                }) {
                    val (icon, cd) = when (flashMode) {
                        ImageCapture.FLASH_MODE_AUTO -> Icons.Filled.FlashAuto to R.string.flash_auto_cd
                        ImageCapture.FLASH_MODE_ON -> Icons.Filled.FlashOn to R.string.flash_on_cd
                        else -> Icons.Filled.FlashOff to R.string.flash_off_cd
                    }
                    Icon(icon, stringResource(cd), tint = Color.White)
                }
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
                if (cameraError) CameraStartError(onRetry = { attempt++ }, modifier = Modifier.fillMaxSize())
            }
            Box(
                Modifier.fillMaxWidth().navigationBarsPadding().height(120.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (error) {
                    Text(
                        stringResource(R.string.capture_failed),
                        color = Color.White,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 4.dp),
                    )
                }
                Box(
                    Modifier
                        .size(72.dp)
                        .border(BorderStroke(4.dp, Color.White), CircleShape)
                        .padding(8.dp)
                        .background(if (capturing) Color.Gray else Color.White, CircleShape)
                        .let { m ->
                            if (capturing || cameraError) m else m.then(
                                Modifier.androidClickable(stringResource(R.string.shutter_cd)) {
                                    capturing = true
                                    error = false
                                    val target = newFile()
                                    try {
                                        imageCapture.takePicture(
                                            ImageCapture.OutputFileOptions.Builder(target).build(),
                                            ContextCompat.getMainExecutor(context),
                                            object : ImageCapture.OnImageSavedCallback {
                                                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                                                    capturing = false
                                                    onCaptured(target)
                                                }

                                                override fun onError(exception: ImageCaptureException) {
                                                    capturing = false
                                                    error = true
                                                    target.delete()
                                                    crashLog.recordProblem("撮影に失敗した", exception)
                                                }
                                            },
                                        )
                                    } catch (e: Exception) {
                                        // カメラがまだ使えない状態でシャッターを押したときなど
                                        capturing = false
                                        error = true
                                        target.delete()
                                        crashLog.recordProblem("撮影を始められなかった", e)
                                    }
                                },
                            )
                        },
                )
            }
        }
    }
}

@Composable
private fun ConfirmCapture(file: File, busy: Boolean, onRetake: () -> Unit, onUse: () -> Unit, onBack: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(4.dp)) {
                IconButton(onClick = onBack, enabled = !busy) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back_cd), tint = Color.White)
                }
            }
            AsyncImage(
                model = file,
                contentDescription = stringResource(R.string.photo_cd),
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().weight(1f),
            )
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                OutlinedButton(
                    onClick = onRetake,
                    enabled = !busy,
                    modifier = Modifier.weight(1f).height(56.dp),
                    border = BorderStroke(1.dp, Color.White),
                ) { Text(stringResource(R.string.retake), color = Color.White) }
                Button(
                    onClick = onUse,
                    enabled = !busy,
                    modifier = Modifier.weight(1f).height(56.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Accent, contentColor = AppColors.Text),
                ) {
                    if (busy) CircularProgressIndicator(Modifier.size(24.dp), color = AppColors.Text, strokeWidth = 2.dp)
                    else Text(stringResource(R.string.use_photo))
                }
            }
        }
    }
}
