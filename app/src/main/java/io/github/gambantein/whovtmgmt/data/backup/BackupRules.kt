package io.github.gambantein.whovtmgmt.data.backup

import io.github.gambantein.whovtmgmt.domain.model.BackupFrequency
import io.github.gambantein.whovtmgmt.domain.model.BackupSchedule
import io.github.gambantein.whovtmgmt.domain.model.Item
import io.github.gambantein.whovtmgmt.domain.model.ItemKind
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.Instant

/** 自動バックアップの次回日時（設計書 3.9） */
object BackupScheduleCalculator {

    /** [now] より後で、いちばん近い実行日時 */
    fun nextRun(schedule: BackupSchedule, now: ZonedDateTime): ZonedDateTime {
        val time = LocalTime.of(schedule.minuteOfDay / 60 % 24, schedule.minuteOfDay % 60)
        fun at(date: LocalDate) = ZonedDateTime.of(date, time, now.zone)
        val today = now.toLocalDate()
        return when (schedule.frequency) {
            BackupFrequency.DAILY -> at(today).let { if (it.isAfter(now)) it else at(today.plusDays(1)) }
            BackupFrequency.WEEKLY -> {
                val days = schedule.daysOfWeek.ifEmpty { setOf(today.dayOfWeek) }
                (0L..7L).asSequence()
                    .map { today.plusDays(it) }
                    .filter { it.dayOfWeek in days }
                    .map(::at)
                    .first { it.isAfter(now) }
            }
            BackupFrequency.MONTHLY -> {
                val start = YearMonth.from(today)
                (0L..12L).asSequence()
                    .map { start.plusMonths(it) }
                    .map { ym -> at(ym.atDay(schedule.dayOfMonth.coerceIn(1, 31).coerceAtMost(ym.lengthOfMonth()))) }
                    .first { it.isAfter(now) }
            }
        }
    }
}

/** 自動バックアップのファイル名と世代管理（設計書 3.9） */
object BackupRetention {
    const val AUTO_PREFIX = "whovt-autobackup-"
    private val AUTO_NAME = Regex("""^whovt-autobackup-\d{8}-\d{6}\.zip$""")
    private val AUTO_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
    private val MANUAL_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")

    fun autoFileName(now: ZonedDateTime): String = "$AUTO_PREFIX${now.format(AUTO_FORMAT)}.zip"

    fun manualFileName(now: ZonedDateTime): String = "whovt-backup-${now.format(MANUAL_FORMAT)}.zip"

    fun csvFileName(now: ZonedDateTime): String = "whovt-items-${now.format(MANUAL_FORMAT)}.csv"

    /** 自動バックアップのファイルを新しい順に数え、[keep] を超えた古いものの名前を返す。手動のものは対象外 */
    fun toDelete(names: List<String>, keep: Int): List<String> =
        names.filter { AUTO_NAME.matches(it) }
            .sortedDescending()
            .drop(keep.coerceAtLeast(1))
}

/** Excel で開ける CSV（設計書 3.8） */
object CsvFormat {
    const val BOM = "\uFEFF"
    private const val CRLF = "\r\n"
    private val DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy/MM/dd")
    private val DATE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm")

    val HEADER = listOf(
        "ID", "商品名正式名称／書籍名", "商品名略称／著者", "メーカー名／出版社", "種類", "製造年月日／出版年月日",
        "タグ", "入庫日", "出庫日", "数量",
        "アドレス", "備考", "バーコード", "バーコード種別", "写真", "登録日時", "更新日時",
    )

    fun write(items: List<Item>, out: Appendable, zone: ZoneId) {
        out.append(BOM)
        out.append(row(HEADER)).append(CRLF)
        items.forEach { item ->
            out.append(
                row(
                    listOf(
                        item.id.toString(),
                        item.officialName,
                        item.shortName,
                        item.maker,
                        if (item.kind == ItemKind.BOOK) "書籍" else "その他",
                        item.manufactureDate?.display().orEmpty(),
                        item.tagName.orEmpty(),
                        item.inboundDate?.format(DATE).orEmpty(),
                        item.outboundDate?.format(DATE).orEmpty(),
                        item.quantity.toString(),
                        item.address,
                        item.note,
                        item.barcode,
                        item.barcodeFormat,
                        if (item.photoPath != null) "あり" else "なし",
                        dateTime(item.createdAt, zone),
                        dateTime(item.updatedAt, zone),
                    ),
                ),
            ).append(CRLF)
        }
    }

    fun escape(value: String): String = "\"" + value.replace("\"", "\"\"") + "\""

    private fun row(values: List<String>) = values.joinToString(",") { escape(it) }

    private fun dateTime(millis: Long, zone: ZoneId) =
        if (millis <= 0) "" else Instant.ofEpochMilli(millis).atZone(zone).format(DATE_TIME)
}
