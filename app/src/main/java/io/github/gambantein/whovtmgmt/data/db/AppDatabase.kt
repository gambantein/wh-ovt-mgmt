package io.github.gambantein.whovtmgmt.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [ItemEntity::class, BarcodeMasterEntity::class],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun itemDao(): ItemDao
    abstract fun barcodeMasterDao(): BarcodeMasterDao

    companion object {
        const val NAME = "warehouse.db"
    }
}
