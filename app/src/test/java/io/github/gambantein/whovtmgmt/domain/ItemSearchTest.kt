package io.github.gambantein.whovtmgmt.domain

import com.google.common.truth.Truth.assertThat
import io.github.gambantein.whovtmgmt.domain.model.Item
import io.github.gambantein.whovtmgmt.domain.model.ItemKind
import org.junit.Test
import java.time.LocalDate

class ItemSearchTest {
    private fun item(
        id: Long,
        name: String,
        short: String = "",
        tagId: Long? = null,
        inbound: LocalDate? = null,
        outbound: LocalDate? = null,
    ) = Item(id, name, short, "", inbound, outbound, 1, "", "", null, "", "", 0, 0, tagId = tagId)

    private val d = { m: Int, day: Int -> LocalDate.of(2026, m, day) }

    private val items = listOf(
        item(1, "ナイロンナット M6", "ナイロンN", tagId = 10, inbound = d(11, 20)),
        item(2, "ステンレスボルト M6", "SUSボルト", tagId = 11, inbound = d(12, 1), outbound = d(12, 8)),
        item(3, "結束バンド", "結束200", inbound = d(10, 12)),
        item(4, "ナイロンナット M8", "ナイロンN", tagId = 10, inbound = null, outbound = d(12, 9)),
    )

    private fun ids(c: SearchCriteria) = ItemSearch.filter(items, c).map { it.id }

    @Test fun kindConditionCombinesWithOthers() {
        val book = Item(5, "ナイロンの本", "", "", null, null, 1, "", "", null, "", "", 0, 0, kind = ItemKind.BOOK)
        val all = items + book
        assertThat(ItemSearch.filter(all, SearchCriteria(kind = ItemKind.BOOK)).map { it.id }).containsExactly(5L)
        assertThat(ItemSearch.filter(all, SearchCriteria(kind = ItemKind.OTHER)).map { it.id }).containsExactly(1L, 2L, 3L, 4L)
        assertThat(ItemSearch.filter(all, SearchCriteria(officialName = "ナイロン", kind = ItemKind.BOOK)).map { it.id }).containsExactly(5L)
        assertThat(SearchCriteria(kind = ItemKind.OTHER).isActive).isTrue()
    }

    @Test fun noConditionReturnsEverything() {
        assertThat(ids(SearchCriteria())).containsExactly(1L, 2L, 3L, 4L).inOrder()
        assertThat(SearchCriteria().isActive).isFalse()
    }

    @Test fun officialNameContainsIgnoresWidthCaseAndKana() {
        assertThat(ids(SearchCriteria(officialName = "ナット"))).containsExactly(1L, 4L)
        assertThat(ids(SearchCriteria(officialName = "ｍ６"))).containsExactly(1L, 2L) // 全角・小文字
        assertThat(ids(SearchCriteria(officialName = "けっそく"))).isEmpty() // 漢字は読みでは探せない
        assertThat(ids(SearchCriteria(shortName = "ないろん"))).containsExactly(1L, 4L) // ひらがな → カタカナ
    }

    @Test fun exactMatchNeedsTheWholeValue() {
        assertThat(ids(SearchCriteria(officialName = "ナイロンナット", officialNameMatch = TextMatch.EXACT))).isEmpty()
        assertThat(ids(SearchCriteria(officialName = "ナイロンナット m6", officialNameMatch = TextMatch.EXACT))).containsExactly(1L)
        assertThat(ids(SearchCriteria(shortName = "ナイロンN", shortNameMatch = TextMatch.EXACT))).containsExactly(1L, 4L)
    }

    @Test fun tagConditions() {
        assertThat(ids(SearchCriteria(tag = TagCondition.Is(10)))).containsExactly(1L, 4L)
        assertThat(ids(SearchCriteria(tag = TagCondition.Untagged))).containsExactly(3L)
    }

    @Test fun dateRangesIncludeBothEndsAndSkipMissingDates() {
        assertThat(ids(SearchCriteria(inbound = DateRange(d(11, 20), d(12, 1))))).containsExactly(1L, 2L)
        assertThat(ids(SearchCriteria(inbound = DateRange(from = d(11, 21))))).containsExactly(2L)
        assertThat(ids(SearchCriteria(inbound = DateRange(to = d(11, 19))))).containsExactly(3L)
        // 出庫日がない品物は、出庫日の条件があると出ない
        assertThat(ids(SearchCriteria(outbound = DateRange(from = d(12, 1))))).containsExactly(2L, 4L)
    }

    @Test fun conditionsAreCombinedWithAnd() {
        val c = SearchCriteria(officialName = "ナット", tag = TagCondition.Is(10), outbound = DateRange(to = d(12, 31)))
        assertThat(ids(c)).containsExactly(4L)
    }

    @Test fun invertedRangeIsInvalid() {
        val c = SearchCriteria(inbound = DateRange(d(12, 10), d(12, 1)))
        assertThat(c.isValid).isFalse()
        assertThat(SearchCriteria(inbound = DateRange(d(12, 1), d(12, 1))).isValid).isTrue()
    }
}
