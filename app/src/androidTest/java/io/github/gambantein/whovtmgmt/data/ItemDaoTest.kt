package io.github.gambantein.whovtmgmt.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import io.github.gambantein.whovtmgmt.data.db.AppDatabase
import io.github.gambantein.whovtmgmt.data.photo.PhotoStorage
import io.github.gambantein.whovtmgmt.domain.model.ItemDraft
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** 設計書 9章 DB テスト（Room in-memory DB） */
@RunWith(AndroidJUnit4::class)
class ItemDaoTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: ItemRepository
    private val today = LocalDate.of(2026, 12, 10)
    private val clock = Clock.fixed(Instant.parse("2026-12-10T03:00:00Z"), ZoneId.of("Asia/Tokyo"))

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).addCallback(AppDatabase.SEED_CALLBACK).build()
        repo = ItemRepository(db, PhotoStorage(context), clock)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun stockInAddsOneAndSetsInboundDate() = runTest {
        val id = repo.insert(ItemDraft(officialName = "ナイロンナット M6", quantity = 1), null)
        assertThat(repo.stockIn(id)).isEqualTo(2)
        assertThat(repo.getById(id)!!.inboundDate).isEqualTo(today)
    }

    @Test
    fun stockOutRefusesAtZero() = runTest {
        val id = repo.insert(ItemDraft(officialName = "結束バンド", quantity = 1), null)
        assertThat(repo.stockOut(id)).isEqualTo(0)
        assertThat(repo.getById(id)!!.outboundDate).isEqualTo(today)
        assertThat(repo.stockOut(id)).isNull()
        assertThat(repo.getById(id)!!.quantity).isEqualTo(0)
    }

    @Test
    fun saveUpdatesBarcodeMasterAndDeleteKeepsIt() = runTest {
        val draft = ItemDraft(
            officialName = "ボールベアリング 6202ZZ",
            maker = "日本精機",
            barcode = "4901234567894",
            barcodeFormat = "JAN",
        )
        val id = repo.insert(draft, null)
        assertThat(repo.findByBarcode("4901234567894").map { it.id }).containsExactly(id)

        repo.update(id, draft.copy(shortName = "ベアリング6202"), null, createdAt = 0)
        val master = db.barcodeMasterDao().find("4901234567894")!!
        assertThat(master.shortName).isEqualTo("ベアリング6202")

        assertThat(repo.delete(id)).isTrue()
        assertThat(repo.observeAll().first()).isEmpty()
        assertThat(db.barcodeMasterDao().find("4901234567894")).isNotNull()
    }
}
