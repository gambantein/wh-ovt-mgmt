package io.github.gambantein.whovtmgmt.data.db

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import io.github.gambantein.whovtmgmt.domain.model.Tag
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** DB v1 → v2（タグの追加）で、既存の品物が残り、最初から用意するタグが入ること */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {

    @Test
    fun v1ToV2KeepsItemsAndAddsBuiltInTags() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-test.db"
        context.deleteDatabase(name)

        // v1 の DB を、エクスポート済みのスキーマ（schemas/…/1.json）から作る
        val schema = JSONObject(
            File("schemas/io.github.gambantein.whovtmgmt.data.db.AppDatabase/1.json").readText(),
        ).getJSONObject("database")
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(name)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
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
        helper.writableDatabase.execSQL(
            "INSERT INTO items (official_name, short_name, maker, quantity, address, note, barcode, barcode_format, created_at, updated_at) " +
                "VALUES ('ナイロンナット M6', 'ナイロンN', '佐藤工業', 40, 'A-01-04', '', '4512345678906', 'JAN', 1, 1)",
        )
        helper.close()

        val db = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(AppDatabase.MIGRATION_1_2)
            .addCallback(AppDatabase.SEED_CALLBACK)
            .allowMainThreadQueries()
            .build()
        runBlocking {
            val items = db.itemDao().getAll()
            assertThat(items.map { it.officialName }).containsExactly("ナイロンナット M6")
            assertThat(items.single().tagId).isNull()
            val tags = db.tagDao().getAll()
            assertThat(tags.map { it.name }).containsExactlyElementsIn(Tag.BUILT_IN).inOrder()
            assertThat(tags.all { it.builtin }).isTrue()
        }
        db.close()
        context.deleteDatabase(name)
    }
}
