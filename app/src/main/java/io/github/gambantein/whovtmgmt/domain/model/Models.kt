package io.github.gambantein.whovtmgmt.domain.model

import java.time.LocalDate

/** 品物（設計書 3.1） */
data class Item(
    val id: Long,
    val officialName: String,
    val shortName: String,
    val maker: String,
    val inboundDate: LocalDate?,
    val outboundDate: LocalDate?,
    val quantity: Int,
    val address: String,
    val note: String,
    val photoPath: String?,
    val barcode: String,
    val barcodeFormat: String,
    val createdAt: Long,
    val updatedAt: Long,
    val tagId: Long? = null,
    /** タグの名前（タグなしは null） */
    val tagName: String? = null,
    /** タグの並び順（タグでソートするときに使う） */
    val tagOrder: Int? = null,
    /** 種類（設計書 3.12）。書籍のときは名前などの見出しが変わる */
    val kind: ItemKind = ItemKind.OTHER,
    /** 製造年月日（書籍は出版年月日）。年だけ・年月だけでもよい */
    val manufactureDate: PartialDate? = null,
)

/** 品物の種類（設計書 3.12）。DB には name を保存する */
enum class ItemKind {
    BOOK,
    OTHER,
    ;

    companion object {
        fun parse(value: String?): ItemKind = entries.firstOrNull { it.name == value } ?: OTHER
    }
}

/** タグ（設計書 3.10）。最初から用意したもの（builtIn）は削除できない */
data class Tag(val id: Long, val name: String, val builtIn: Boolean, val sortOrder: Int) {
    companion object {
        /** 最初から用意するタグ（この順に並べる） */
        val BUILT_IN = listOf("小説", "コミック", "CD", "DVD", "プラモデル", "雑誌")
        const val MAX_NAME_LENGTH = 20
    }
}

/** 一覧のソート項目（設計書 3.5） */
enum class SortKey { OFFICIAL_NAME, SHORT_NAME, MAKER, TAG, OUTBOUND_DATE, INBOUND_DATE }

/**
 * 一覧の行に表示できる項目（設計書 3.5）。
 * [defaultVisible] は設定がまだないときの表示（あとから足した製造年月日は、最初は表示しない）。
 */
enum class Column(val defaultVisible: Boolean = true) {
    OFFICIAL_NAME,
    SHORT_NAME,
    MAKER,
    KIND,
    MANUFACTURE_DATE(defaultVisible = false),
    TAG,
    OUTBOUND_DATE,
    INBOUND_DATE,
    ;

    companion object {
        val DEFAULT_VISIBLE: Set<Column> = entries.filter { it.defaultVisible }.toSet()
    }
}

data class ListSettings(
    val sortKey: SortKey = SortKey.OFFICIAL_NAME,
    val ascending: Boolean = true,
    val visibleColumns: Set<Column> = Column.DEFAULT_VISIBLE,
)

/** バーコード種別（設計書 3.6）。DB には name を保存する */
enum class BarcodeFormat { JAN, QR }

/** 正規化済みのバーコード */
data class ScannedCode(val value: String, val format: BarcodeFormat)

/** バーコード台帳の1件 */
data class BarcodeMaster(
    val barcode: String,
    val format: BarcodeFormat,
    val officialName: String,
    val shortName: String,
    val maker: String,
    val kind: ItemKind = ItemKind.OTHER,
    val manufactureDate: PartialDate? = null,
)

/** 画像上の位置（ピクセル） */
data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int)

/** 写真から読み取った1行（設計書 7章） */
data class RecognizedLine(val text: String, val box: Box)

/** 写真の文字・台帳の値を入れる先 */
enum class TextTarget { OFFICIAL_NAME, SHORT_NAME, MAKER }

/** 追加フロー（設計書 7章） */
enum class AddFlow { PHOTO_FIRST, FORM_FIRST }

/** 追加・編集の下書き（設計書 7章） */
data class ItemDraft(
    val officialName: String = "",
    val shortName: String = "",
    val maker: String = "",
    val inboundDate: LocalDate? = null,
    val outboundDate: LocalDate? = null,
    val quantity: Int = 0,
    val address: String = "",
    val note: String = "",
    val photoPath: String? = null,
    val photoTempPath: String? = null,
    val barcode: String = "",
    val barcodeFormat: String = "",
    val tagId: Long? = null,
    val kind: ItemKind = ItemKind.OTHER,
    val manufactureDate: PartialDate? = null,
) {
    fun text(target: TextTarget): String = when (target) {
        TextTarget.OFFICIAL_NAME -> officialName
        TextTarget.SHORT_NAME -> shortName
        TextTarget.MAKER -> maker
    }

    fun withText(target: TextTarget, value: String): ItemDraft = when (target) {
        TextTarget.OFFICIAL_NAME -> copy(officialName = value)
        TextTarget.SHORT_NAME -> copy(shortName = value)
        TextTarget.MAKER -> copy(maker = value)
    }

    /** 表示・読み取りに使う写真（未確定の写真を優先） */
    val currentPhoto: String? get() = photoTempPath ?: photoPath

    companion object {
        /** 追加（F1・F2 共通）の初期値 */
        fun newDefault(today: LocalDate) = ItemDraft(inboundDate = today, quantity = 1)

        fun from(item: Item) = ItemDraft(
            officialName = item.officialName,
            shortName = item.shortName,
            maker = item.maker,
            inboundDate = item.inboundDate,
            outboundDate = item.outboundDate,
            quantity = item.quantity,
            address = item.address,
            note = item.note,
            photoPath = item.photoPath,
            barcode = item.barcode,
            barcodeFormat = item.barcodeFormat,
            tagId = item.tagId,
            kind = item.kind,
            manufactureDate = item.manufactureDate,
        )
    }
}
