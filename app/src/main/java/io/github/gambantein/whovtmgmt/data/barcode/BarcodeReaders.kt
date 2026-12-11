package io.github.gambantein.whovtmgmt.data.barcode

import android.graphics.Bitmap
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import io.github.gambantein.whovtmgmt.data.book.Isbn
import io.github.gambantein.whovtmgmt.data.crash.CrashLog
import io.github.gambantein.whovtmgmt.domain.model.BarcodeFormat
import io.github.gambantein.whovtmgmt.domain.model.ScannedCode
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/** 読み取る形式を JAN（EAN-13・EAN-8・UPC-A）と QR に絞る（設計書 3.6） */
internal fun newBarcodeScanner(): BarcodeScanner = BarcodeScanning.getClient(
    BarcodeScannerOptions.Builder()
        .setBarcodeFormats(
            Barcode.FORMAT_EAN_13,
            Barcode.FORMAT_EAN_8,
            Barcode.FORMAT_UPC_A,
            Barcode.FORMAT_QR_CODE,
        )
        .build(),
)

internal fun Barcode.toScannedCode(): ScannedCode? {
    val raw = rawValue ?: return null
    return when (format) {
        Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A ->
            BarcodeNormalizer.normalize(raw, BarcodeFormat.JAN)
        Barcode.FORMAT_QR_CODE -> BarcodeNormalizer.normalize(raw, BarcodeFormat.QR)
        else -> null
    }
}

/**
 * カメラ映像からの連続読み取り（SC-08）。
 * 連続した2フレームで同じ値が読めたときに1回だけ確定する（誤読対策）。
 */
class BarcodeAnalyzer(
    private val onDetected: (ScannedCode) -> Unit,
    /** 読み取りで問題が起きたとき（最初の1回だけ呼ぶ。記録に残すため） */
    private val onError: (Throwable) -> Unit = {},
) : ImageAnalysis.Analyzer {
    private val scanner = newBarcodeScanner()
    private var lastValue: String? = null
    private var streak = 0

    @Volatile
    private var finished = false

    @Volatile
    private var errorReported = false

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(image: ImageProxy) {
        val media = image.image
        if (finished || media == null) {
            image.close()
            return
        }
        // 端末によってはフレームの変換・読み取りの開始で例外が出ることがある。落とさずにそのフレームを捨てる
        val task = try {
            scanner.process(InputImage.fromMediaImage(media, image.imageInfo.rotationDegrees))
        } catch (e: Exception) {
            report(e)
            image.close()
            return
        }
        task
            .addOnFailureListener { report(it) }
            .addOnSuccessListener { barcodes ->
                // 書籍の2段目（191・192 で始まる）は読み飛ばし、上段の ISBN を読む（設計書 3.13）
                val code = barcodes.mapNotNull { it.toScannedCode() }.firstOrNull { !it.isBookSecondCode() }
                if (code == null) {
                    streak = 0
                    lastValue = null
                    return@addOnSuccessListener
                }
                streak = if (code.value == lastValue) streak + 1 else 1
                lastValue = code.value
                if (streak >= CONFIRM_FRAMES && !finished) {
                    finished = true
                    onDetected(code)
                }
            }
            .addOnCompleteListener { image.close() }
    }

    fun close() = runCatching { scanner.close() }

    private fun report(e: Throwable) {
        if (errorReported || finished) return
        errorReported = true
        onError(e)
    }

    private companion object {
        const val CONFIRM_FRAMES = 2
    }
}

/** 撮影済みの写真からの読み取り（撮影から追加 F1） */
@Singleton
class StillBarcodeReader @Inject constructor(private val crashLog: CrashLog) {
    private val scanner by lazy { newBarcodeScanner() }

    suspend fun read(bitmap: Bitmap): List<ScannedCode> =
        runCatching { scanner.process(InputImage.fromBitmap(bitmap, 0)).await() }
            .onFailure { crashLog.recordProblem("写真のバーコードを読み取れなかった", it) }
            .getOrDefault(emptyList())
            .mapNotNull { it.toScannedCode() }
            .filterNot { it.isBookSecondCode() }
            .distinct()
}

private fun ScannedCode.isBookSecondCode() = format == BarcodeFormat.JAN && Isbn.isBookSecondCode(value)
