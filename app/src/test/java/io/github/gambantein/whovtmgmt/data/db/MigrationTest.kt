package io.github.gambantein.whovtmgmt.data.db

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import io.github.gambantein.whovtmgmt.domain.model.ItemKind
import io.github.gambantein.whovtmgmt.domain.model.Tag
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * DB の版上げで、既存のデータが残ること。
 * - v1 → v2：タグの追加。最初から用意するタグが入る
 * - v2 → v3：種類と製造年月日の追加。既存の品物・台帳は「その他」、製造年月日はなし
 */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "migration-test.db"

    @Before fun setUp() {
        context.deleteDatabase(name)
    }

    @After fun tearDown() {
        context.deleteDatabase(name)
    }

    @Test
    fun v1ToLatestKeepsItemsAndAddsBuiltInTags() {
        createOldDatabase(version = 1) { db ->
            db.execSQL(
                "INSERT INTO items (official_name, short_name, maker, quantity, address, note, barcode, barcode_format, created_at, updated_at) " +
                    "VALUES ('ナイロンナット M6', 'ナイロンN', '佐藤工業', 40, 'A-01-04', '', '4512345678906', 'JAN', 1, 1)",
            )
        }
        val db = openLatest()
        runBlocking {
            val items = db.itemDao().getAll()
            assertThat(items.map { it.officialName }).containsExactly("ナイロンナット M6")
            assertThat(items.single().tagId).isNull()
            assertThat(items.single().toModel().kind).isEqualTo(ItemKind.OTHER)
            val tags = db.tagDao().getAll()
            assertThat(tags.map { it.name }).containsExactlyElementsIn(Tag.BUILT_IN).inOrder()
            assertThat(tags.all { it.builtin }).isTrue()
        }
        db.close()
    }

    @Test
    fun v2ToV3KeepsItemsAndLedgerAsOther() {
        createOldDatabase(version = 2) { db ->
            db.execSQL("INSERT INTO tags (name, builtin, sort_order) VALUES ('コミック', 1, 2)")
            db.execSQL(
                "INSERT INTO items (official_name, short_name, maker, quantity, address, note, barcode, barcode_format, created_at, updated_at, tag_id) " +
                    "VALUES ('ゆらぎ荘の幽奈さん 17', '', '集英社', 3, '', '', '9784088820194', 'JAN', 1, 1, 1)",
            )
            db.execSQL(
                "INSERT INTO barcode_master (barcode, format, official_name, short_name, maker, source, updated_at) " +
                    "VALUES ('9784088820194', 'JAN', 'ゆらぎ荘の幽奈さん 17', '', '集英社', 'LOCAL', 1)",
            )
        }
        val db = openLatest()
        runBlocking {
            val item = db.itemDao().getAllWithTag().single().toModel()
            assertThat(item.officialName).isEqualTo("ゆらぎ荘の幽奈さん 17")
            assertThat(item.tagName).isEqualTo("コミック")
            assertThat(item.kind).isEqualTo(ItemKind.OTHER)
            assertThat(item.manufactureDate).isNull()
            val master = db.barcodeMasterDao().find("9784088820194")!!.toModel()
            assertThat(master.maker).isEqualTo("集英社")
            assertThat(master.kind).isEqualTo(ItemKind.OTHER)
            assertThat(master.manufactureDate).isNull()
        }
        db.close()
    }

    private fun openLatest(): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
            .addCallback(AppDatabase.SEED_CALLBACK)
            .allowMainThreadQueries()
            .build()

    /** 古い版の DB を、エクスポート済みのスキーマ（schemas/…/N.json）から作る */
    private fun createOldDatabase(version: Int, fill: (SupportSQLiteDatabase) -> Unit) {
        val schema = JSONObject(
            File("schemas/io.github.gambantein.whovtmgmt.data.db.AppDatabase/$version.json").readText(),
        ).getJSONObject("database")
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(name)
                .callback(object : SupportSQLiteOpenHelper.Callback(version) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        val entities = schema.getJSONArray("entities")
                        for (i in 0 until entities.length()) {
                            val e = entities.getJSONObject(i)
                            val table = e.getString("tableName")
                            db.execSQL(e.getString("createSql").replace("\${TABLE_NAME}", table))
                            val indices = e.optJSONArray("indices") ?: continue
                            for (j in 0 until indices.length()) {
                                db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
                            }
                        }
                        val setup = schema.getJSONArray("setupQueries")
                        for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build(),
        )
        fill(helper.writableDatabase)
        helper.close()
    }
}
