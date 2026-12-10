package io.github.gambantein.whovtmgmt.domain

import com.google.common.truth.Truth.assertThat
import io.github.gambantein.whovtmgmt.domain.model.Item
import io.github.gambantein.whovtmgmt.domain.model.SortKey
import org.junit.Test
import java.time.LocalDate

class ItemSorterTest {

    private fun item(
        id: Long,
        name: String,
        short: String = "",
        maker: String = "",
        inbound: LocalDate? = null,
        outbound: LocalDate? = null,
    ) = Item(id, name, short, maker, inbound, outbound, 1, "", "", null, "", "", 0, 0)

    @Test fun kanaSortsNaturally() {
        val items = listOf(item(1, "ナイロンナット"), item(2, "あいうえお"), item(3, "カッター"))
        val sorted = ItemSorter.sort(items, SortKey.OFFICIAL_NAME, ascending = true)
        assertThat(sorted.map { it.id }).containsExactly(2L, 3L, 1L).inOrder()
    }

    @Test fun descendingReversesOrder() {
        val items = listOf(item(1, "あ"), item(2, "い"), item(3, "う"))
        val sorted = ItemSorter.sort(items, SortKey.OFFICIAL_NAME, ascending = false)
        assertThat(sorted.map { it.id }).containsExactly(3L, 2L, 1L).inOrder()
    }

    @Test fun missingDatesStayLastInBothDirections() {
        val items = listOf(
            item(1, "a", outbound = null),
            item(2, "b", outbound = LocalDate.of(2026, 12, 1)),
            item(3, "c", outbound = LocalDate.of(2026, 12, 8)),
        )
        assertThat(ItemSorter.sort(items, SortKey.OUTBOUND_DATE, true).map { it.id })
            .containsExactly(2L, 3L, 1L).inOrder()
        assertThat(ItemSorter.sort(items, SortKey.OUTBOUND_DATE, false).map { it.id })
            .containsExactly(3L, 2L, 1L).inOrder()
    }

    @Test fun emptyTextStaysLast() {
        val items = listOf(item(1, "x", maker = ""), item(2, "y", maker = "佐藤工業"))
        assertThat(ItemSorter.sort(items, SortKey.MAKER, true).map { it.id }).containsExactly(2L, 1L).inOrder()
        assertThat(ItemSorter.sort(items, SortKey.MAKER, false).map { it.id }).containsExactly(2L, 1L).inOrder()
    }

    @Test fun tiesUseOfficialNameThenId() {
        val day = LocalDate.of(2026, 11, 20)
        val items = listOf(item(5, "b", inbound = day), item(4, "a", inbound = day), item(3, "a", inbound = day))
        val sorted = ItemSorter.sort(items, SortKey.INBOUND_DATE, ascending = false)
        assertThat(sorted.map { it.id }).containsExactly(3L, 4L, 5L).inOrder()
    }
}
