package io.github.gambantein.whovtmgmt.ui.common

import androidx.annotation.StringRes
import io.github.gambantein.whovtmgmt.R
import io.github.gambantein.whovtmgmt.domain.model.Column
import io.github.gambantein.whovtmgmt.domain.model.ItemKind
import io.github.gambantein.whovtmgmt.domain.model.PartialDate
import io.github.gambantein.whovtmgmt.domain.model.SortKey
import io.github.gambantein.whovtmgmt.domain.model.TextTarget
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy/MM/dd")

/** 日付は yyyy/MM/dd、未設定は「—」（設計書 5.2） */
fun LocalDate?.display(): String = this?.format(DATE_FORMAT) ?: "—"

/** 文字列の未設定は「—」 */
fun String.orDash(): String = ifBlank { "—" }

/** 製造年月日（出版年月日）：わかる所まで（yyyy/MM/dd・yyyy/MM・yyyy）、未設定は「—」 */
fun PartialDate?.displayOrDash(): String = this?.display() ?: "—"

/** 並べ替えの項目名。書籍のときの見出しも併記する（設計書 3.12） */
@StringRes
fun SortKey.labelRes(): Int = when (this) {
    SortKey.OFFICIAL_NAME -> R.string.column_official_name_dual
    SortKey.SHORT_NAME -> R.string.column_short_name_dual
    SortKey.MAKER -> R.string.column_maker_dual
    SortKey.TAG -> R.string.column_tag
    SortKey.OUTBOUND_DATE -> R.string.column_outbound_date
    SortKey.INBOUND_DATE -> R.string.column_inbound_date
}

/** 表示設定の項目名。書籍のときの見出しも併記する（設計書 3.12） */
@StringRes
fun Column.labelRes(): Int = when (this) {
    Column.OFFICIAL_NAME -> R.string.column_official_name_dual
    Column.SHORT_NAME -> R.string.column_short_name_dual
    Column.MAKER -> R.string.column_maker_dual
    Column.KIND -> R.string.column_kind
    Column.MANUFACTURE_DATE -> R.string.column_manufacture_date_dual
    Column.TAG -> R.string.column_tag
    Column.OUTBOUND_DATE -> R.string.column_outbound_date
    Column.INBOUND_DATE -> R.string.column_inbound_date
}

/** 名前の欄の見出し。種類が「書籍」なら書籍名・著者・出版社にする（設計書 3.12） */
@StringRes
fun TextTarget.labelRes(kind: ItemKind): Int = if (kind == ItemKind.BOOK) {
    when (this) {
        TextTarget.OFFICIAL_NAME -> R.string.field_book_title
        TextTarget.SHORT_NAME -> R.string.field_author
        TextTarget.MAKER -> R.string.field_publisher
    }
} else {
    when (this) {
        TextTarget.OFFICIAL_NAME -> R.string.column_official_name
        TextTarget.SHORT_NAME -> R.string.column_short_name
        TextTarget.MAKER -> R.string.column_maker
    }
}

/** 製造年月日の見出し。書籍なら出版年月日 */
@StringRes
fun ItemKind.manufactureDateLabelRes(): Int =
    if (this == ItemKind.BOOK) R.string.field_published_date else R.string.field_manufacture_date

/** 一覧の行の日付の頭（製造／出版） */
@StringRes
fun ItemKind.manufactureRowRes(): Int = if (this == ItemKind.BOOK) R.string.row_published else R.string.row_manufacture

@StringRes
fun ItemKind.labelRes(): Int = if (this == ItemKind.BOOK) R.string.kind_book else R.string.kind_other
