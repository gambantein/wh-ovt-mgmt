package io.github.gambantein.whovtmgmt.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import io.github.gambantein.whovtmgmt.domain.model.BarcodeFormat
import io.github.gambantein.whovtmgmt.domain.model.BarcodeMaster
import io.github.gambantein.whovtmgmt.domain.model.Item
import java.time.LocalDate

/** 品物（設計書 3.2） */
@Entity(tableName = "items", indices = [Index("barcode")])
data class ItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "official_name") val officialName: String,
    @ColumnInfo(name = "short_name") val shortName: String = "",
    val maker: String = "",
    @ColumnInfo(name = "inbound_date") val inboundDate: LocalDate? = null,
    @ColumnInfo(name = "outbound_date") val outboundDate: LocalDate? = null,
    val quantity: Int = 0,
    val address: String = "",
    val note: String = "",
    @ColumnInfo(name = "photo_path") val photoPath: String? = null,
    val barcode: String = "",
    @ColumnInfo(name = "barcode_format") val barcodeFormat: String = "",
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
) {
    fun toModel() = Item(
        id, officialName, shortName, maker, inboundDate, outboundDate, quantity,
        address, note, photoPath, barcode, barcodeFormat, createdAt, updatedAt,
    )
}

/** バーコード台帳（設計書 3.2）。品物を削除しても残す */
@Entity(tableName = "barcode_master")
data class BarcodeMasterEntity(
    @PrimaryKey val barcode: String,
    val format: String,
    @ColumnInfo(name = "official_name") val officialName: String,
    @ColumnInfo(name = "short_name") val shortName: String = "",
    val maker: String = "",
    val source: String = SOURCE_LOCAL,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
) {
    fun toModel() = BarcodeMaster(
        barcode = barcode,
        format = runCatching { BarcodeFormat.valueOf(format) }.getOrDefault(BarcodeFormat.QR),
        officialName = officialName,
        shortName = shortName,
        maker = maker,
    )

    companion object {
        const val SOURCE_LOCAL = "LOCAL"
    }
}

class Converters {
    @TypeConverter
    fun fromEpochDay(value: Long?): LocalDate? = value?.let(LocalDate::ofEpochDay)

    @TypeConverter
    fun toEpochDay(date: LocalDate?): Long? = date?.toEpochDay()
}
