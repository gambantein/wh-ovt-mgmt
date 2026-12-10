package io.github.gambantein.whovtmgmt.ui.common

import androidx.annotation.StringRes
import io.github.gambantein.whovtmgmt.R
import io.github.gambantein.whovtmgmt.domain.model.Column
import io.github.gambantein.whovtmgmt.domain.model.SortKey
import io.github.gambantein.whovtmgmt.domain.model.TextTarget
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy/MM/dd")

/** 日付は yyyy/MM/dd、未設定は「—」（設計書 5.2） */
fun LocalDate?.display(): String = this?.format(DATE_FORMAT) ?: "—"

/** 文字列の未設定は「—」 */
fun String.orDash(): String = ifBlank { "—" }

@StringRes
fun SortKey.labelRes(): Int = when (this) {
    SortKey.OFFICIAL_NAME -> R.string.column_official_name
    SortKey.SHORT_NAME -> R.string.column_short_name
    SortKey.MAKER -> R.string.column_maker
    SortKey.TAG -> R.string.column_tag
    SortKey.OUTBOUND_DATE -> R.string.column_outbound_date
    SortKey.INBOUND_DATE -> R.string.column_inbound_date
}

@StringRes
fun Column.labelRes(): Int = when (this) {
    Column.OFFICIAL_NAME -> R.string.column_official_name
    Column.SHORT_NAME -> R.string.column_short_name
    Column.MAKER -> R.string.column_maker
    Column.TAG -> R.string.column_tag
    Column.OUTBOUND_DATE -> R.string.column_outbound_date
    Column.INBOUND_DATE -> R.string.column_inbound_date
}

@StringRes
fun TextTarget.labelRes(): Int = when (this) {
    TextTarget.OFFICIAL_NAME -> R.string.column_official_name
    TextTarget.SHORT_NAME -> R.string.column_short_name
    TextTarget.MAKER -> R.string.column_maker
}
