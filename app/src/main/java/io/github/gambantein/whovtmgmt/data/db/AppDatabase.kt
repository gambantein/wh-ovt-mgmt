package io.github.gambantein.whovtmgmt.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.gambantein.whovtmgmt.domain.model.Tag

@Database(
    entities = [ItemEntity::class, BarcodeMasterEntity::class, TagEntity::class],
    version = 3,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun itemDao(): ItemDao
    abstract fun barcodeMasterDao(): BarcodeMasterDao
    abstract fun tagDao(): TagDao

    companion object {
        const val NAME = "warehouse.db"

        /** v1 → v2：タグを追加（設計書 3.10） */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `tags` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `builtin` INTEGER NOT NULL, `sort_order` INTEGER NOT NULL)",
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tags_name` ON `tags` (`name`)")
                db.execSQL("ALTER TABLE `items` ADD COLUMN `tag_id` INTEGER")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_items_tag_id` ON `items` (`tag_id`)")
                seedBuiltInTags(db)
            }
        }

        /** v2 → v3：種類と製造年月日を追加（設計書 3.12）。既存の品物・台帳は「その他」になる */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (table in listOf("items", "barcode_master")) {
                    db.execSQL("ALTER TABLE `$table` ADD COLUMN `kind` TEXT NOT NULL DEFAULT 'OTHER'")
                    db.execSQL("ALTER TABLE `$table` ADD COLUMN `manufacture_date` TEXT")
                }
            }
        }

        /** 新しく DB を作ったとき、最初から用意するタグを入れる */
        val SEED_CALLBACK = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) = seedBuiltInTags(db)
        }

        private fun seedBuiltInTags(db: SupportSQLiteDatabase) {
            Tag.BUILT_IN.forEachIndexed { index, name ->
                db.execSQL(
                    "INSERT OR IGNORE INTO `tags` (`name`, `builtin`, `sort_order`) VALUES (?, 1, ?)",
                    arrayOf<Any>(name, index + 1),
                )
            }
        }
    }
}
