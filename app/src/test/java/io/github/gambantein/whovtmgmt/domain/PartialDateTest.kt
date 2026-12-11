package io.github.gambantein.whovtmgmt.domain

import com.google.common.truth.Truth.assertThat
import io.github.gambantein.whovtmgmt.domain.model.PartialDate
import org.junit.Test
import java.time.LocalDate

/** 年だけ・年月だけでもよい日付（設計書 3.12） */
class PartialDateTest {
    @Test fun parsesBookDatabaseDates() {
        assertThat(PartialDate.parseLoose("2019.8")).isEqualTo(PartialDate(2019, 8))
        assertThat(PartialDate.parseLoose("c2009")).isEqualTo(PartialDate(2009))
        assertThat(PartialDate.parseLoose("2009-07-31")).isEqualTo(PartialDate(2009, 7, 31))
        assertThat(PartialDate.parseLoose("2019年8月15日")).isEqualTo(PartialDate(2019, 8, 15))
        assertThat(PartialDate.parseLoose("2019.13")).isEqualTo(PartialDate(2019)) // ありえない月は捨てる
        assertThat(PartialDate.parseLoose("2019-02-30")).isEqualTo(PartialDate(2019, 2)) // ありえない日は捨てる
        assertThat(PartialDate.parseLoose("201908")).isEqualTo(PartialDate(2019, 8)) // openBD
        assertThat(PartialDate.parseLoose("20201204")).isEqualTo(PartialDate(2020, 12, 4))
        assertThat(PartialDate.parseLoose("")).isNull()
        assertThat(PartialDate.parseLoose("不明")).isNull()
        assertThat(PartialDate.parseLoose(null)).isNull()
    }

    @Test fun storesAndShowsOnlyKnownParts() {
        assertThat(PartialDate(2019).toIso()).isEqualTo("2019")
        assertThat(PartialDate(2019, 8).toIso()).isEqualTo("2019-08")
        assertThat(PartialDate(2019, 8, 5).toIso()).isEqualTo("2019-08-05")
        assertThat(PartialDate(2019, 8).display()).isEqualTo("2019/08")
        assertThat(PartialDate(2019, 8, 5).display()).isEqualTo("2019/08/05")
        for (d in listOf(PartialDate(2019), PartialDate(2019, 8), PartialDate(2019, 8, 5))) {
            assertThat(PartialDate.parseIso(d.toIso())).isEqualTo(d)
        }
        assertThat(PartialDate.parseIso("2019-13")).isNull()
        assertThat(PartialDate.parseIso("")).isNull()
    }

    @Test fun pickerStartsAtFirstDayWhenUnknown() {
        assertThat(PartialDate(2019, 8).toLocalDate()).isEqualTo(LocalDate.of(2019, 8, 1))
        assertThat(PartialDate(2019).toLocalDate()).isEqualTo(LocalDate.of(2019, 1, 1))
        assertThat(PartialDate.of(LocalDate.of(2026, 12, 10))).isEqualTo(PartialDate(2026, 12, 10))
    }
}
