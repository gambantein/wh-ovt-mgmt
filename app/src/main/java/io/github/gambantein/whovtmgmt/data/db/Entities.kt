package io.github.gambantein.whovtmgmt.data.db

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import io.github.gambantein.whovtmgmt.domain.model.BarcodeFormat
import io.github.gambantein.whovtmgmt.domain.model.BarcodeMaster
import io.github.gambantein.whovtmgmt.domain.model.Item
import io.github.gambantein.whovtmgmt.domain.model.ItemKind
import io.github.gambantein.whovtmgmt.domain.model.PartialDate
import io.github.gambantein.whovtmgmt.domain.model.Tag
import java.time.LocalDate

/** 品物（設計書 3.2） */
@Entity(tableName = "items", indices = [Index("barcode"), Index("tag_id")])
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
    /** タグ（設計書 3.10）。タグを削除したら null に戻す */
    @ColumnInfo(name = "tag_id") val tagId: Long? = null,
    /** 種類（設計書 3.12）：BOOK / OTHER */
    @ColumnInfo(defaultValue = "OTHER") val kind: String = ItemKind.OTHER.name,
    /** 製造年月日（出版年月日）。`2019`・`2019-08`・`2019-08-15` の形 */
    @ColumnInfo(name = "manufacture_date") val manufactureDate: String? = null,
) {
    fun toModel(tagName: String? = null, tagOrder: Int? = null) = Item(
        id, officialName, shortName, maker, inboundDate, outboundDate, quantity,
        address, note, photoPath, barcode, barcodeFormat, createdAt, updatedAt,
        tagId = tagId, tagName = tagName, tagOrder = tagOrder,
        kind = ItemKind.parse(kind),
        manufactureDate = PartialDate.parseIso(manufactureDate),
    )
}

/** 品物とタグの名前・並び順（LEFT JOIN の結果） */
data class ItemWithTag(
    @Embedded val item: ItemEntity,
    @ColumnInfo(name = "tag_name") val tagName: String?,
    @ColumnInfo(name = "tag_order") val tagOrder: Int?,
) {
    fun toModel() = item.toModel(tagName, tagOrder)
}

/** タグ（設計書 3.10） */
@Entity(tableName = "tags", indices = [Index(value = ["name"], unique = true)])
data class TagEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val builtin: Boolean = false,
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
) {
    fun toModel() = Tag(id, name, builtin, sortOrder)
}

/** タグごとの品物の数 */
data class TagCount(
    @ColumnInfo(name = "tag_id") val tagId: Long,
    val count: Int,
)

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
    @ColumnInfo(defaultValue = "OTHER") val kind: String = ItemKind.OTHER.name,
    @ColumnInfo(name = "manufacture_date") val manufactureDate: String? = null,
) {
    fun toModel() = BarcodeMaster(
        barcode = barcode,
        format = runCatching { BarcodeFormat.valueOf(format) }.getOrDefault(BarcodeFormat.QR),
        officialName = officialName,
        shortName = shortName,
        maker = maker,
        kind = ItemKind.parse(kind),
        manufactureDate = PartialDate.parseIso(manufactureDate),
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
