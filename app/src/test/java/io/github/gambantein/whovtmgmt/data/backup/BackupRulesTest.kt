package io.github.gambantein.whovtmgmt.data.backup

import com.google.common.truth.Truth.assertThat
import io.github.gambantein.whovtmgmt.domain.model.BackupFrequency
import io.github.gambantein.whovtmgmt.domain.model.BackupSchedule
import io.github.gambantein.whovtmgmt.domain.model.Item
import io.github.gambantein.whovtmgmt.domain.model.ItemKind
import io.github.gambantein.whovtmgmt.domain.model.PartialDate
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class BackupRulesTest {
    private val tokyo = ZoneId.of("Asia/Tokyo")
    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int = 0) = ZonedDateTime.of(y, m, d, h, min, 0, 0, tokyo)

    // ---------- 次回日時 ----------

    @Test fun dailyRunsTodayIfTimeIsAhead() {
        val s = BackupSchedule(BackupFrequency.DAILY, minuteOfDay = 3 * 60)
        assertThat(BackupScheduleCalculator.nextRun(s, at(2026, 12, 10, 1))).isEqualTo(at(2026, 12, 10, 3))
    }

    @Test fun dailyMovesToTomorrowWhenTimePassed() {
        val s = BackupSchedule(BackupFrequency.DAILY, minuteOfDay = 3 * 60)
        assertThat(BackupScheduleCalculator.nextRun(s, at(2026, 12, 10, 3))).isEqualTo(at(2026, 12, 11, 3))
        assertThat(BackupScheduleCalculator.nextRun(s, at(2026, 12, 31, 23, 59))).isEqualTo(at(2027, 1, 1, 3))
    }

    @Test fun weeklyPicksNextSelectedDay() {
        // 2026-12-10 は木曜
        val s = BackupSchedule(BackupFrequency.WEEKLY, minuteOfDay = 22 * 60, daysOfWeek = setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY))
        assertThat(BackupScheduleCalculator.nextRun(s, at(2026, 12, 10, 21))).isEqualTo(at(2026, 12, 10, 22))
        assertThat(BackupScheduleCalculator.nextRun(s, at(2026, 12, 10, 23))).isEqualTo(at(2026, 12, 14, 22))
    }

    @Test fun weeklySameDayNextWeekWhenOnlyTodayAndPassed() {
        val s = BackupSchedule(BackupFrequency.WEEKLY, minuteOfDay = 9 * 60, daysOfWeek = setOf(DayOfWeek.THURSDAY))
        assertThat(BackupScheduleCalculator.nextRun(s, at(2026, 12, 10, 10))).isEqualTo(at(2026, 12, 17, 9))
    }

    @Test fun monthlyUsesMonthEndForMissingDays() {
        val s = BackupSchedule(BackupFrequency.MONTHLY, minuteOfDay = 2 * 60, dayOfMonth = 31)
        assertThat(BackupScheduleCalculator.nextRun(s, at(2026, 11, 10, 0))).isEqualTo(at(2026, 11, 30, 2))
        assertThat(BackupScheduleCalculator.nextRun(s, at(2027, 2, 1, 0))).isEqualTo(at(2027, 2, 28, 2))
        assertThat(BackupScheduleCalculator.nextRun(s, at(2026, 12, 31, 3))).isEqualTo(at(2027, 1, 31, 2))
    }

    @Test fun monthlyMovesToNextMonthWhenPassed() {
        val s = BackupSchedule(BackupFrequency.MONTHLY, minuteOfDay = 2 * 60, dayOfMonth = 10)
        assertThat(BackupScheduleCalculator.nextRun(s, at(2026, 12, 10, 1))).isEqualTo(at(2026, 12, 10, 2))
        assertThat(BackupScheduleCalculator.nextRun(s, at(2026, 12, 10, 2))).isEqualTo(at(2027, 1, 10, 2))
    }

    // ---------- 世代管理 ----------

    @Test fun retentionKeepsNewestAutoBackupsOnly() {
        val names = listOf(
            "whovt-autobackup-20261207-030000.zip",
            "whovt-autobackup-20261210-030000.zip",
            "whovt-autobackup-20261208-030000.zip",
            "whovt-autobackup-20261209-030000.zip",
            "whovt-backup-20261201-1530.zip", // 手動は消さない
            "memo.txt",
            "whovt-autobackup-20261206-030000 (1).zip", // 名前の形が違うものは触らない
        )
        assertThat(BackupRetention.toDelete(names, keep = 2))
            .containsExactly("whovt-autobackup-20261208-030000.zip", "whovt-autobackup-20261207-030000.zip")
        assertThat(BackupRetention.toDelete(names, keep = 10)).isEmpty()
    }

    @Test fun fileNames() {
        val now = at(2026, 12, 10, 15, 30)
        assertThat(BackupRetention.autoFileName(now)).isEqualTo("whovt-autobackup-20261210-153000.zip")
        assertThat(BackupRetention.manualFileName(now)).isEqualTo("whovt-backup-20261210-1530.zip")
        assertThat(BackupRetention.csvFileName(now)).isEqualTo("whovt-items-20261210-1530.csv")
    }

    // ---------- CSV ----------

    @Test fun csvHasBomHeaderAndEscapedValues() {
        val item = Item(
            id = 7, officialName = "ボルト \"特注\", M6", shortName = "", maker = "山田製作所",
            inboundDate = LocalDate.of(2026, 12, 1), outboundDate = null, quantity = 12, address = "A-01-03",
            note = "1行目\n2行目", photoPath = "photos/a.jpg", barcode = "4901234567894", barcodeFormat = "JAN",
            createdAt = at(2026, 12, 1, 9).toInstant().toEpochMilli(), updatedAt = at(2026, 12, 10, 15, 30).toInstant().toEpochMilli(),
            tagId = 2, tagName = "コミック", tagOrder = 2,
        )
        val csv = StringBuilder().also { CsvFormat.write(listOf(item), it, tokyo) }.toString()
        assertThat(csv).startsWith("﻿\"ID\",\"商品名正式名称／書籍名\",\"商品名略称／著者\",\"メーカー名／出版社\",\"種類\",\"製造年月日／出版年月日\",\"タグ\"")
        val lines = csv.removePrefix("﻿").split("\r\n")
        assertThat(lines[1]).isEqualTo(
            "\"7\",\"ボルト \"\"特注\"\", M6\",\"\",\"山田製作所\",\"その他\",\"\",\"コミック\",\"2026/12/01\",\"\",\"12\",\"A-01-03\"," +
                "\"1行目\n2行目\",\"4901234567894\",\"JAN\",\"あり\",\"2026/12/01 09:00\",\"2026/12/10 15:30\"",
        )
        assertThat(csv).endsWith("\r\n")
    }

    @Test fun csvWritesKindAndPartialPublishedDate() {
        val item = Item(
            id = 8, officialName = "ゆらぎ荘の幽奈さん 17", shortName = "ミウラタダヒロ", maker = "集英社",
            inboundDate = null, outboundDate = null, quantity = 1, address = "", note = "", photoPath = null,
            barcode = "9784088820194", barcodeFormat = "JAN", createdAt = 0, updatedAt = 0,
            kind = ItemKind.BOOK, manufactureDate = PartialDate(2019, 8),
        )
        val csv = StringBuilder().also { CsvFormat.write(listOf(item), it, tokyo) }.toString()
        val row = csv.removePrefix("﻿").split("\r\n")[1]
        assertThat(row).startsWith("\"8\",\"ゆらぎ荘の幽奈さん 17\",\"ミウラタダヒロ\",\"集英社\",\"書籍\",\"2019/08\",\"\"")
    }
}
