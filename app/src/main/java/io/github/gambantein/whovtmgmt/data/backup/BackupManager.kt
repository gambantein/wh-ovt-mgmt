package io.github.gambantein.whovtmgmt.data.backup

import android.content.Context
import androidx.room.withTransaction
import dagger.hilt.android.qualifiers.ApplicationContext
import androidx.core.content.pm.PackageInfoCompat
import io.github.gambantein.whovtmgmt.data.db.AppDatabase
import io.github.gambantein.whovtmgmt.data.db.BarcodeMasterEntity
import io.github.gambantein.whovtmgmt.data.db.ItemEntity
import io.github.gambantein.whovtmgmt.data.db.TagEntity
import io.github.gambantein.whovtmgmt.data.photo.PhotoStorage
import io.github.gambantein.whovtmgmt.data.settings.ListSettingsRepository
import io.github.gambantein.whovtmgmt.domain.model.BackupManifest
import io.github.gambantein.whovtmgmt.domain.model.BackupSummary
import io.github.gambantein.whovtmgmt.domain.model.Column
import io.github.gambantein.whovtmgmt.domain.model.ItemKind
import io.github.gambantein.whovtmgmt.domain.model.ListSettings
import io.github.gambantein.whovtmgmt.domain.model.PartialDate
import io.github.gambantein.whovtmgmt.domain.model.RestoreSummary
import io.github.gambantein.whovtmgmt.domain.model.SortKey
import io.github.gambantein.whovtmgmt.domain.model.Tag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.time.Clock
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/** バックアップ・復元で起きた、利用者に伝えるべき問題 */
class BackupException(val reason: Reason, cause: Throwable? = null) : Exception(reason.name, cause) {
    enum class Reason {
        /** このアプリのバックアップファイルではない */
        NOT_BACKUP,

        /** 今のアプリより新しい形式 */
        TOO_NEW,

        /** ファイルが壊れている */
        BROKEN,
    }
}

/**
 * バックアップ（F15）・復元（F16）・CSV 書き出し（F17）。設計書 3.7・3.8。
 * 入出力は Stream で受け取り、保存先（SAF の URI など）は呼び出し側が開く。
 */
@Singleton
class BackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: AppDatabase,
    private val photoStorage: PhotoStorage,
    private val listSettings: ListSettingsRepository,
    private val clock: Clock,
) {
    // ---------- バックアップ ----------

    suspend fun export(out: OutputStream): BackupSummary = withContext(Dispatchers.IO) {
        // 途中の変更が混ざらないよう、読み取りは1つのトランザクションで行う
        val (items, masters, tags) = db.withTransaction {
            Triple(db.itemDao().getAll(), db.barcodeMasterDao().getAll(), db.tagDao().getAll())
        }
        val tagNames = tags.associate { it.id to it.name }
        val settings = listSettings.settings.first()
        val photos = items.mapNotNull { it.photoPath }.distinct()
            .map { it to photoStorage.photoFile(it) }
            .filter { (_, file) -> file.isFile }

        ZipOutputStream(BufferedOutputStream(out)).use { zip ->
            zip.setLevel(Deflater.DEFAULT_COMPRESSION)
            zip.putText(MANIFEST, manifestJson(items.size, masters.size, photos.size).toString(2))
            zip.putText(ITEMS, JSONArray(items.map { itemJson(it, it.tagId?.let(tagNames::get)) }).toString(2))
            zip.putText(TAGS, JSONArray(tags.map(::tagJson)).toString(2))
            zip.putText(MASTERS, JSONArray(masters.map(::masterJson)).toString(2))
            zip.putText(SETTINGS, settingsJson(settings).toString(2))
            // JPEG は圧縮しても小さくならないので、圧縮せずに入れる
            zip.setLevel(Deflater.NO_COMPRESSION)
            photos.forEach { (path, file) ->
                zip.putNextEntry(ZipEntry(path))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        BackupSummary(items.size, photos.size)
    }

    // ---------- 復元 ----------

    /** 確認ダイアログ用に manifest.json だけを読む */
    suspend fun readManifest(input: InputStream): BackupManifest = withContext(Dispatchers.IO) {
        try {
            ZipInputStream(BufferedInputStream(input)).use { zip ->
                generateSequence { zip.nextEntry }.forEach { entry ->
                    if (entry.name == MANIFEST) return@withContext parseManifest(JSONObject(zip.readText()))
                }
            }
        } catch (e: BackupException) {
            throw e
        } catch (e: Exception) {
            throw BackupException(BackupException.Reason.NOT_BACKUP, e)
        }
        throw BackupException(BackupException.Reason.NOT_BACKUP)
    }

    /**
     * 今のデータ（品物・バーコード台帳・写真・一覧の設定）をすべて置き換える。
     * 先にファイル全体を一時フォルダに展開して確かめ、問題があれば今のデータには触らない。
     */
    suspend fun restore(input: InputStream): RestoreSummary = withContext(Dispatchers.IO) {
        val work = File(context.cacheDir, "restore").apply { deleteRecursively(); mkdirs() }
        try {
            val photosDir = File(work, "photos").apply { mkdirs() }
            var manifest: JSONObject? = null
            var itemsText: String? = null
            var mastersText: String? = null
            var settingsText: String? = null
            var tagsText: String? = null
            try {
                ZipInputStream(BufferedInputStream(input)).use { zip ->
                    generateSequence { zip.nextEntry }.forEach { entry ->
                        when {
                            entry.isDirectory -> Unit
                            entry.name == MANIFEST -> manifest = JSONObject(zip.readText())
                            entry.name == ITEMS -> itemsText = zip.readText()
                            entry.name == MASTERS -> mastersText = zip.readText()
                            entry.name == SETTINGS -> settingsText = zip.readText()
                            entry.name == TAGS -> tagsText = zip.readText()
                            entry.name.startsWith(PHOTO_PREFIX) -> {
                                // ZIP の中のパスをそのまま使わない（フォルダの外に書かないため）
                                val name = entry.name.removePrefix(PHOTO_PREFIX)
                                if (SAFE_NAME.matches(name)) File(photosDir, name).outputStream().use { zip.copyTo(it) }
                            }
                        }
                    }
                }
            } catch (e: ZipException) {
                throw BackupException(BackupException.Reason.BROKEN, e)
            } catch (e: JSONException) {
                throw BackupException(BackupException.Reason.BROKEN, e)
            }

            val version = parseManifest(manifest ?: throw BackupException(BackupException.Reason.NOT_BACKUP)).formatVersion
            val items = try {
                parseItems(itemsText ?: throw BackupException(BackupException.Reason.BROKEN))
            } catch (e: JSONException) {
                throw BackupException(BackupException.Reason.BROKEN, e)
            }
            val masters = try {
                mastersText?.let(::parseMasters).orEmpty()
            } catch (e: JSONException) {
                throw BackupException(BackupException.Reason.BROKEN, e)
            }
            val tags = try {
                tagsText?.let(::parseTags).orEmpty()
            } catch (e: JSONException) {
                throw BackupException(BackupException.Reason.BROKEN, e)
            }
            val settings = settingsText?.let { runCatching { parseSettings(JSONObject(it), version) }.getOrNull() }

            // ZIP に写真がない品物は、写真なしで復元する
            var missing = 0
            val restoredItems = items.map { (item, _) ->
                val path = item.photoPath ?: return@map item
                if (File(photosDir, path.removePrefix(PHOTO_PREFIX)).isFile) item else {
                    missing++
                    item.copy(photoPath = null)
                }
            }
            val used = restoredItems.mapNotNull { it.photoPath?.removePrefix(PHOTO_PREFIX) }.toSet()
            photosDir.listFiles()?.forEach { if (it.name !in used) it.delete() }

            // DB はまとめて置き換え、成功してから写真を入れ替える
            db.withTransaction {
                db.itemDao().deleteAll()
                db.barcodeMasterDao().deleteAll()
                db.tagDao().deleteAll()
                db.tagDao().insertAllIgnoringDuplicates(tags)
                // 最初から用意するタグは、バックアップになくても必ず入れる
                db.tagDao().insertAllIgnoringDuplicates(
                    Tag.BUILT_IN.mapIndexed { i, name -> TagEntity(name = name, builtin = true, sortOrder = i + 1) },
                )
                val tagIds = db.tagDao().getAll().associate { it.name to it.id }
                db.itemDao().insertAll(
                    restoredItems.zip(items) { item, (_, tagName) -> item.copy(tagId = tagName?.let(tagIds::get)) },
                )
                db.barcodeMasterDao().insertAll(masters)
            }
            photoStorage.replaceAll(photosDir)
            settings?.let { listSettings.replace(it) }

            RestoreSummary(
                itemCount = restoredItems.size,
                barcodeMasterCount = masters.size,
                photoCount = used.size,
                missingPhotoCount = missing,
            )
        } finally {
            work.deleteRecursively()
        }
    }

    // ---------- CSV ----------

    suspend fun exportCsv(out: OutputStream): Int = withContext(Dispatchers.IO) {
        val items = db.itemDao().getAllWithTag().map { it.toModel() }
            .sortedWith(compareBy(java.text.Collator.getInstance(java.util.Locale.JAPANESE)) { it.officialName })
        OutputStreamWriter(out, Charsets.UTF_8).buffered().use { writer ->
            CsvFormat.write(items, writer, clock.zone)
        }
        items.size
    }

    // ---------- JSON ----------

    private fun manifestJson(items: Int, masters: Int, photos: Int) = JSONObject()
        .put("format", FORMAT_NAME)
        .put("formatVersion", FORMAT_VERSION)
        .put("createdAt", ZonedDateTime.now(clock).toOffsetDateTime().toString())
        .put("appVersionCode", appVersionCode())
        .put("itemCount", items)
        .put("barcodeMasterCount", masters)
        .put("photoCount", photos)

    private fun parseManifest(json: JSONObject): BackupManifest {
        if (json.optString("format") != FORMAT_NAME) throw BackupException(BackupException.Reason.NOT_BACKUP)
        val version = json.optInt("formatVersion", -1)
        if (version < 1) throw BackupException(BackupException.Reason.NOT_BACKUP)
        if (version > FORMAT_VERSION) throw BackupException(BackupException.Reason.TOO_NEW)
        return BackupManifest(
            formatVersion = version,
            createdAt = json.optString("createdAt"),
            appVersionCode = json.optLong("appVersionCode"),
            itemCount = json.optInt("itemCount"),
            barcodeMasterCount = json.optInt("barcodeMasterCount"),
            photoCount = json.optInt("photoCount"),
        )
    }

    private fun itemJson(e: ItemEntity, tagName: String?) = JSONObject()
        .put("id", e.id)
        .put("officialName", e.officialName)
        .put("shortName", e.shortName)
        .put("maker", e.maker)
        .put("inboundDate", e.inboundDate?.toString() ?: JSONObject.NULL)
        .put("outboundDate", e.outboundDate?.toString() ?: JSONObject.NULL)
        .put("quantity", e.quantity)
        .put("address", e.address)
        .put("note", e.note)
        .put("photo", e.photoPath ?: JSONObject.NULL)
        .put("barcode", e.barcode)
        .put("barcodeFormat", e.barcodeFormat)
        .put("tag", tagName ?: JSONObject.NULL)
        .put("kind", e.kind)
        .put("manufactureDate", e.manufactureDate ?: JSONObject.NULL)
        .put("createdAt", e.createdAt)
        .put("updatedAt", e.updatedAt)

    /** 品物と、そのタグの名前（タグの ID は復元先で付け直す） */
    private fun parseItems(text: String): List<Pair<ItemEntity, String?>> {
        val array = JSONArray(text)
        return (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            ItemEntity(
                id = o.getLong("id"),
                officialName = o.getString("officialName"),
                shortName = o.optString("shortName"),
                maker = o.optString("maker"),
                inboundDate = o.optDate("inboundDate"),
                outboundDate = o.optDate("outboundDate"),
                quantity = o.optInt("quantity").coerceAtLeast(0),
                address = o.optString("address"),
                note = o.optString("note"),
                photoPath = o.optNullableString("photo")?.takeIf { it.startsWith(PHOTO_PREFIX) && SAFE_NAME.matches(it.removePrefix(PHOTO_PREFIX)) },
                barcode = o.optString("barcode"),
                barcodeFormat = o.optString("barcodeFormat"),
                createdAt = o.optLong("createdAt"),
                updatedAt = o.optLong("updatedAt"),
                kind = ItemKind.parse(o.optNullableString("kind")).name,
                manufactureDate = PartialDate.parseIso(o.optNullableString("manufactureDate"))?.toIso(),
            ) to o.optNullableString("tag")
        }
    }

    private fun tagJson(e: TagEntity) = JSONObject()
        .put("name", e.name)
        .put("builtin", e.builtin)
        .put("sortOrder", e.sortOrder)

    private fun parseTags(text: String): List<TagEntity> {
        val array = JSONArray(text)
        return (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            TagEntity(
                name = o.getString("name").trim().take(Tag.MAX_NAME_LENGTH),
                builtin = o.optBoolean("builtin"),
                sortOrder = o.optInt("sortOrder", i + 1),
            )
        }.filter { it.name.isNotEmpty() }
    }

    private fun masterJson(e: BarcodeMasterEntity) = JSONObject()
        .put("barcode", e.barcode)
        .put("format", e.format)
        .put("officialName", e.officialName)
        .put("shortName", e.shortName)
        .put("maker", e.maker)
        .put("source", e.source)
        .put("updatedAt", e.updatedAt)
        .put("kind", e.kind)
        .put("manufactureDate", e.manufactureDate ?: JSONObject.NULL)

    private fun parseMasters(text: String): List<BarcodeMasterEntity> {
        val array = JSONArray(text)
        return (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            BarcodeMasterEntity(
                barcode = o.getString("barcode"),
                format = o.optString("format"),
                officialName = o.getString("officialName"),
                shortName = o.optString("shortName"),
                maker = o.optString("maker"),
                source = o.optString("source", BarcodeMasterEntity.SOURCE_LOCAL),
                updatedAt = o.optLong("updatedAt"),
                kind = ItemKind.parse(o.optNullableString("kind")).name,
                manufactureDate = PartialDate.parseIso(o.optNullableString("manufactureDate"))?.toIso(),
            )
        }.distinctBy { it.barcode }
    }

    private fun settingsJson(s: ListSettings) = JSONObject()
        .put("sortKey", s.sortKey.name)
        .put("ascending", s.ascending)
        .put("visibleColumns", JSONArray(s.visibleColumns.map { it.name }))

    private fun parseSettings(o: JSONObject, formatVersion: Int): ListSettings {
        val columns = o.optJSONArray("visibleColumns")
        var visible = if (columns == null) Column.DEFAULT_VISIBLE else {
            (0 until columns.length()).mapNotNull { runCatching { Column.valueOf(columns.getString(it)) }.getOrNull() }.toSet()
        }
        // 版 1 にはタグの列がなかったので、表示する側に入れる
        if (formatVersion < 2) visible = visible + Column.TAG
        // 版 2 までは種類の列がなかったので、表示する側に入れる（製造年月日は最初は表示しない）
        if (formatVersion < 3) visible = visible + Column.KIND
        return ListSettings(
            sortKey = runCatching { SortKey.valueOf(o.getString("sortKey")) }.getOrDefault(SortKey.OFFICIAL_NAME),
            ascending = o.optBoolean("ascending", true),
            visibleColumns = visible.ifEmpty { Column.DEFAULT_VISIBLE },
        )
    }

    private fun appVersionCode(): Long = runCatching {
        PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0))
    }.getOrDefault(0L)

    private fun JSONObject.optNullableString(key: String): String? = if (isNull(key)) null else optString(key).ifEmpty { null }

    private fun JSONObject.optDate(key: String): LocalDate? = optNullableString(key)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    private fun ZipOutputStream.putText(name: String, text: String) {
        putNextEntry(ZipEntry(name))
        write(text.toByteArray(Charsets.UTF_8))
        closeEntry()
    }

    private fun ZipInputStream.readText(): String = readBytes().toString(Charsets.UTF_8)

    companion object {
        const val FORMAT_NAME = "whovt-backup"
        /** 2: タグを追加。3: 種類と製造年月日を追加 */
        const val FORMAT_VERSION = 3
        private const val MANIFEST = "manifest.json"
        private const val ITEMS = "items.json"
        private const val MASTERS = "barcode_master.json"
        private const val SETTINGS = "settings.json"
        private const val TAGS = "tags.json"
        private const val PHOTO_PREFIX = "photos/"
        private val SAFE_NAME = Regex("""^[A-Za-z0-9_-][A-Za-z0-9._-]{0,99}$""")
    }
}
