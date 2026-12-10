package io.github.gambantein.whovtmgmt.data.backup

import android.content.Context
import com.google.common.truth.Truth.assertThat
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import io.github.gambantein.whovtmgmt.data.ItemRepository
import io.github.gambantein.whovtmgmt.data.barcode.BarcodeRepository
import io.github.gambantein.whovtmgmt.data.settings.ListSettingsRepository
import io.github.gambantein.whovtmgmt.domain.model.Column
import io.github.gambantein.whovtmgmt.domain.model.ItemDraft
import io.github.gambantein.whovtmgmt.domain.model.ListSettings
import io.github.gambantein.whovtmgmt.domain.model.SortKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject

/** 設計書 9章：バックアップ → 全削除 → 復元で元どおりになること、壊れたファイルで今のデータが変わらないこと */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class)
class BackupManagerTest {
    @get:Rule
    val hilt = HiltAndroidRule(this)

    @Inject lateinit var backup: BackupManager
    @Inject lateinit var items: ItemRepository
    @Inject lateinit var barcodes: BarcodeRepository
    @Inject lateinit var listSettings: ListSettingsRepository
    @Inject @ApplicationContext lateinit var context: Context

    private fun photo(name: String, bytes: ByteArray): String {
        val dir = File(context.filesDir, "photos").apply { mkdirs() }
        File(dir, name).writeBytes(bytes)
        return "photos/$name"
    }

    @Before
    fun setUp(): Unit = runBlocking {
        hilt.inject()
        items.insert(
            ItemDraft(
                officialName = "ナイロンナット M6", shortName = "ナイロンN", maker = "佐藤工業",
                inboundDate = LocalDate.of(2026, 11, 20), quantity = 40, address = "A-01-04", note = "箱入り",
                barcode = "4512345678906", barcodeFormat = "JAN",
            ),
            photo("a1.jpg", byteArrayOf(1, 2, 3)),
        )
        items.insert(ItemDraft(officialName = "結束バンド", quantity = 0, outboundDate = LocalDate.of(2026, 12, 9)), null)
        listSettings.replace(ListSettings(SortKey.INBOUND_DATE, ascending = false, visibleColumns = setOf(Column.OFFICIAL_NAME, Column.MAKER)))
    }

    private fun exportBytes(): ByteArray = runBlocking { ByteArrayOutputStream().also { backup.export(it) }.toByteArray() }

    private fun entries(zip: ByteArray): Map<String, ByteArray> =
        ZipInputStream(ByteArrayInputStream(zip)).use { z -> generateSequence { z.nextEntry }.associate { it.name to z.readBytes() } }

    @Test
    fun exportWritesManifestJsonAndPhotos() {
        val e = entries(exportBytes())
        assertThat(e.keys).containsAtLeast("manifest.json", "items.json", "barcode_master.json", "settings.json", "photos/a1.jpg")
        val manifest = JSONObject(e.getValue("manifest.json").toString(Charsets.UTF_8))
        assertThat(manifest.getString("format")).isEqualTo("whovt-backup")
        assertThat(manifest.getInt("itemCount")).isEqualTo(2)
        assertThat(manifest.getInt("photoCount")).isEqualTo(1)
        assertThat(e.getValue("photos/a1.jpg")).isEqualTo(byteArrayOf(1, 2, 3))
    }

    @Test
    fun restoreReplacesEverythingWithBackup(): Unit = runBlocking {
        val zip = exportBytes()
        val before = items.observeAll().first().sortedBy { it.id }

        // バックアップ後に変えたデータは、復元で消える
        items.insert(ItemDraft(officialName = "あとで足した品物"), photo("later.jpg", byteArrayOf(9)))
        listSettings.replace(ListSettings())

        val summary = backup.restore(ByteArrayInputStream(zip))
        assertThat(summary.itemCount).isEqualTo(2)
        assertThat(summary.missingPhotoCount).isEqualTo(0)

        val after = items.observeAll().first().sortedBy { it.id }
        assertThat(after).isEqualTo(before)
        assertThat(barcodes.find("4512345678906")?.maker).isEqualTo("佐藤工業")
        assertThat(File(context.filesDir, "photos/a1.jpg").readBytes()).isEqualTo(byteArrayOf(1, 2, 3))
        assertThat(File(context.filesDir, "photos/later.jpg").exists()).isFalse()
        val settings = listSettings.settings.first()
        assertThat(settings.sortKey).isEqualTo(SortKey.INBOUND_DATE)
        assertThat(settings.ascending).isFalse()
        assertThat(settings.visibleColumns).containsExactly(Column.OFFICIAL_NAME, Column.MAKER)
    }

    @Test
    fun readManifestShowsCounts(): Unit = runBlocking {
        val manifest = backup.readManifest(ByteArrayInputStream(exportBytes()))
        assertThat(manifest.itemCount).isEqualTo(2)
        assertThat(manifest.photoCount).isEqualTo(1)
    }

    @Test
    fun missingPhotoIsRestoredWithoutPhoto(): Unit = runBlocking {
        val withoutPhotos = rezip(entries(exportBytes()).filterKeys { !it.startsWith("photos/") })
        val summary = backup.restore(ByteArrayInputStream(withoutPhotos))
        assertThat(summary.missingPhotoCount).isEqualTo(1)
        assertThat(items.observeAll().first().single { it.officialName == "ナイロンナット M6" }.photoPath).isNull()
    }

    @Test
    fun brokenOrForeignFilesDoNotTouchCurrentData(): Unit = runBlocking {
        val before = items.observeAll().first()

        val notZip = "hello".toByteArray()
        val foreign = rezip(mapOf("readme.txt" to "x".toByteArray()))
        val tooNew = rezip(
            entries(exportBytes()).toMutableMap().apply {
                put("manifest.json", """{"format":"whovt-backup","formatVersion":99}""".toByteArray())
            },
        )
        val brokenItems = rezip(
            entries(exportBytes()).toMutableMap().apply { put("items.json", "{not json".toByteArray()) },
        )

        assertThat(assertThrows(BackupException::class.java) { runBlocking { backup.restore(ByteArrayInputStream(foreign)) } }.reason)
            .isEqualTo(BackupException.Reason.NOT_BACKUP)
        assertThat(assertThrows(BackupException::class.java) { runBlocking { backup.restore(ByteArrayInputStream(tooNew)) } }.reason)
            .isEqualTo(BackupException.Reason.TOO_NEW)
        assertThat(assertThrows(BackupException::class.java) { runBlocking { backup.restore(ByteArrayInputStream(brokenItems)) } }.reason)
            .isEqualTo(BackupException.Reason.BROKEN)
        assertThrows(BackupException::class.java) { runBlocking { backup.restore(ByteArrayInputStream(notZip)) } }
        assertThrows(BackupException::class.java) { runBlocking { backup.readManifest(ByteArrayInputStream(notZip)) } }

        assertThat(items.observeAll().first()).isEqualTo(before)
        assertThat(File(context.filesDir, "photos/a1.jpg").exists()).isTrue()
    }

    @Test
    fun zipEntriesCannotEscapeThePhotoFolder(): Unit = runBlocking {
        val evil = rezip(
            entries(exportBytes()).toMutableMap().apply { put("photos/../../evil.txt", "x".toByteArray()) },
        )
        backup.restore(ByteArrayInputStream(evil))
        assertThat(File(context.filesDir, "evil.txt").exists()).isFalse()
        assertThat(File(context.cacheDir, "evil.txt").exists()).isFalse()
    }

    @Test
    fun csvListsAllItems(): Unit = runBlocking {
        val out = ByteArrayOutputStream()
        assertThat(backup.exportCsv(out)).isEqualTo(2)
        val text = out.toByteArray().toString(Charsets.UTF_8)
        assertThat(text).startsWith("﻿")
        assertThat(text).contains("\"ナイロンナット M6\"")
        assertThat(text.split("\r\n").filter { it.isNotEmpty() }).hasSize(3)
    }

    private fun rezip(entries: Map<String, ByteArray>): ByteArray = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { z ->
            entries.forEach { (name, bytes) ->
                z.putNextEntry(ZipEntry(name))
                z.write(bytes)
                z.closeEntry()
            }
        }
    }.toByteArray()
}
