package io.github.gambantein.whovtmgmt.data.photo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.core.graphics.scale
import androidx.exifinterface.media.ExifInterface
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 写真の保存（設計書 3.4）。
 * - 撮影直後は cacheDir/capture/ に置き、保存確定時に filesDir/photos/ へ移す。
 * - 長辺 1920px に縮小し、EXIF の向きを反映して JPEG 品質 85 で保存する。
 * - DB には filesDir からの相対パス（photos/xxx.jpg）だけを保存する。
 */
@Singleton
class PhotoStorage @Inject constructor(@ApplicationContext private val context: Context) {
    private val photosDir get() = File(context.filesDir, PHOTOS_DIR)
    private val captureDir get() = File(context.cacheDir, CAPTURE_DIR)

    /** 撮影用の一時ファイル */
    fun newCaptureFile(): File = File(captureDir.apply { mkdirs() }, "${UUID.randomUUID()}.jpg")

    /** 相対パス（確定済み）・絶対パス（一時ファイル）のどちらからでも File を得る */
    fun resolve(path: String): File = if (path.startsWith("/")) File(path) else File(context.filesDir, path)

    /** 撮影した写真を縮小・回転補正して上書きする */
    suspend fun normalizeCapture(file: File) = withContext(Dispatchers.IO) {
        val bitmap = decodeScaled(file, MAX_EDGE) ?: return@withContext
        val rotated = applyExifRotation(file, bitmap)
        file.outputStream().use { rotated.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
        if (rotated !== bitmap) bitmap.recycle()
        rotated.recycle()
    }

    /** 一時ファイルを photos/ に移し、DB に保存する相対パスを返す */
    /**
     * 書籍DBから取った表紙の画像を、撮影した写真と同じ一時ファイル（JPEG）にする（設計書 3.13）。
     * 画像として読めなければ null。
     */
    suspend fun saveDownloadedImage(bytes: ByteArray): File? = withContext(Dispatchers.IO) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_EDGE) sample *= 2
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return@withContext null
        val file = newCaptureFile()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
        file
    }

    suspend fun commit(tempPath: String): String = withContext(Dispatchers.IO) {
        val source = resolve(tempPath)
        photosDir.mkdirs()
        val name = "${UUID.randomUUID()}.jpg"
        val target = File(photosDir, name)
        if (!source.renameTo(target)) {
            source.copyTo(target, overwrite = true)
            source.delete()
        }
        "$PHOTOS_DIR/$name"
    }

    suspend fun delete(path: String) = withContext(Dispatchers.IO) {
        resolve(path).delete()
        Unit
    }

    /** 読み取り用に読み込む（保存済みの写真はすでに回転補正済み） */
    suspend fun loadBitmap(path: String): Bitmap? = withContext(Dispatchers.IO) {
        decodeScaled(resolve(path), MAX_EDGE)
    }

    /**
     * 起動時の後始末：一時ファイルと、DB に紐づかない写真を消す。
     * 起動後に撮った写真・保存中の写真を消さないよう、[olderThan] より前のファイルだけを対象にする。
     */
    suspend fun cleanup(validPaths: Collection<String>, olderThan: Long) = withContext(Dispatchers.IO) {
        captureDir.listFiles()?.forEach { if (it.lastModified() < olderThan) it.delete() }
        val valid = validPaths.toSet()
        photosDir.listFiles()?.forEach { file ->
            if ("$PHOTOS_DIR/${file.name}" !in valid && file.lastModified() < olderThan) file.delete()
        }
    }

    /** 写真のファイル（DB に保存した相対パス photos/xxx.jpg から） */
    fun photoFile(relativePath: String): File = File(context.filesDir, relativePath)

    /**
     * 復元（F16）：photos/ の中身を [sourceDir] の写真で置き換える。
     * DB の置き換えが成功してから呼ぶ。
     */
    suspend fun replaceAll(sourceDir: File) = withContext(Dispatchers.IO) {
        photosDir.mkdirs()
        photosDir.listFiles()?.forEach { it.delete() }
        sourceDir.listFiles()?.forEach { file ->
            val target = File(photosDir, file.name)
            if (!file.renameTo(target)) {
                file.copyTo(target, overwrite = true)
                file.delete()
            }
        }
    }

    private fun decodeScaled(file: File, maxEdge: Int): Bitmap? {
        if (!file.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val longEdge = max(bounds.outWidth, bounds.outHeight)
        if (longEdge <= 0) return null
        var sample = 1
        while (longEdge / (sample * 2) >= maxEdge) sample *= 2
        val decoded = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return null
        val edge = max(decoded.width, decoded.height)
        if (edge <= maxEdge) return decoded
        val scale = maxEdge.toFloat() / edge
        val scaled = decoded.scale((decoded.width * scale).roundToInt(), (decoded.height * scale).roundToInt())
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }

    private fun applyExifRotation(file: File, bitmap: Bitmap): Bitmap {
        val orientation = ExifInterface(file.path)
            .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.postRotate(90f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.postRotate(270f); matrix.postScale(-1f, 1f) }
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private companion object {
        const val PHOTOS_DIR = "photos"
        const val CAPTURE_DIR = "capture"
        const val MAX_EDGE = 1920
        const val JPEG_QUALITY = 85
    }
}
