package io.github.gambantein.whovtmgmt.domain.model

import java.time.LocalDate
import java.util.Locale

/**
 * 年だけ・年月だけでもよい日付（設計書 3.12）。製造年月日（出版年月日）に使う。
 * 書籍DBの出版年月日は「2019.8」のように日がないことが多いため、わかる所までを持つ。
 * 保存は ISO 8601 の短い形（`2019`・`2019-08`・`2019-08-15`）。
 */
data class PartialDate(val year: Int, val month: Int? = null, val day: Int? = null) {
    init {
        require(year in 1..9999) { "year" }
        require(month == null || month in 1..12) { "month" }
        require(day == null || (month != null && isValidDay(year, month, day))) { "day" }
    }

    /** 保存用の文字列 */
    fun toIso(): String = buildString {
        append(String.format(Locale.ROOT, "%04d", year))
        month?.let { append(String.format(Locale.ROOT, "-%02d", it)) }
        day?.let { append(String.format(Locale.ROOT, "-%02d", it)) }
    }

    /** 画面・CSV 用：yyyy/MM/dd、日がなければ yyyy/MM、月もなければ yyyy */
    fun display(): String = buildString {
        append(String.format(Locale.ROOT, "%04d", year))
        month?.let { append(String.format(Locale.ROOT, "/%02d", it)) }
        day?.let { append(String.format(Locale.ROOT, "/%02d", it)) }
    }

    /** 日付の選択画面の初期値（足りない所は1日・1月で埋める） */
    fun toLocalDate(): LocalDate = LocalDate.of(year, month ?: 1, day ?: 1)

    companion object {
        private fun isValidDay(year: Int, month: Int, day: Int) = runCatching { LocalDate.of(year, month, day) }.isSuccess

        fun of(date: LocalDate) = PartialDate(date.year, date.monthValue, date.dayOfMonth)

        /** 保存用の文字列から読む。読めなければ null */
        fun parseIso(text: String?): PartialDate? {
            val m = ISO.matchEntire(text?.trim().orEmpty()) ?: return null
            return runCatching {
                PartialDate(
                    m.groupValues[1].toInt(),
                    m.groupValues[2].takeIf { it.isNotEmpty() }?.toInt(),
                    m.groupValues[3].takeIf { it.isNotEmpty() }?.toInt(),
                )
            }.getOrNull()
        }

        /**
         * 書籍DBの日付を読む（例：`2019.8`・`c2009`・`2009-07-31`・`201908`・`2019`）。
         * 最初に出てくる4桁の年と、それに続く月・日を使う。おかしな月・日は捨てる。
         */
        fun parseLoose(text: String?): PartialDate? {
            val m = COMPACT.matchEntire(text?.trim().orEmpty()) ?: LOOSE.find(text.orEmpty()) ?: return null
            val year = m.groupValues[1].toInt()
            val month = m.groupValues[2].takeIf { it.isNotEmpty() }?.toInt()?.takeIf { it in 1..12 }
            val day = if (month == null) null else m.groupValues[3].takeIf { it.isNotEmpty() }?.toInt()
            return runCatching { PartialDate(year, month, day) }
                .recoverCatching { PartialDate(year, month) }
                .getOrNull()
        }

        private val ISO = Regex("""(\d{4})(?:-(\d{2}))?(?:-(\d{2}))?""")
        /** 区切りのない形（openBD の `201908`・`20190802`） */
        private val COMPACT = Regex("""(\d{4})(\d{2})(\d{2})?""")
        private val LOOSE = Regex("""(?<!\d)(\d{4})(?:[.\-/年](\d{1,2}))?(?:[.\-/月](\d{1,2}))?""")
    }
}
