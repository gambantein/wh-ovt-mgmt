package io.github.gambantein.whovtmgmt.domain

import io.github.gambantein.whovtmgmt.domain.model.Item
import io.github.gambantein.whovtmgmt.domain.model.SortKey
import java.text.Collator
import java.time.LocalDate
import java.util.Locale

/**
 * 一覧のソート（設計書 5.2）。
 * - 文字列は日本語の Collator で比較する。
 * - 日付が未設定・文字列が空の行は、昇順・降順とも末尾に置く。
 * - 同値は商品名正式名称 → ID の順で並べる（並びを安定させる）。
 */
object ItemSorter {
    fun sort(
        items: List<Item>,
        key: SortKey,
        ascending: Boolean,
        collator: Collator = Collator.getInstance(Locale.JAPANESE),
    ): List<Item> {
        val tieBreak = Comparator<Item> { a, b -> collator.compare(a.officialName, b.officialName) }
            .thenBy { it.id }

        val primary: Comparator<Item> = when (key) {
            SortKey.OFFICIAL_NAME -> textComparator(collator, ascending) { it.officialName }
            SortKey.SHORT_NAME -> textComparator(collator, ascending) { it.shortName }
            SortKey.MAKER -> textComparator(collator, ascending) { it.maker }
            // タグはタグの並び順（最初から用意したもの → 追加した順）で並べる。タグなしは末尾
            SortKey.TAG -> orderComparator(ascending) { it.tagOrder }
            SortKey.OUTBOUND_DATE -> dateComparator(ascending) { it.outboundDate }
            SortKey.INBOUND_DATE -> dateComparator(ascending) { it.inboundDate }
        }
        return items.sortedWith(primary.then(tieBreak))
    }

    private fun textComparator(collator: Collator, ascending: Boolean, selector: (Item) -> String) =
        Comparator<Item> { a, b ->
            val x = selector(a)
            val y = selector(b)
            when {
                x.isEmpty() && y.isEmpty() -> 0
                x.isEmpty() -> 1
                y.isEmpty() -> -1
                ascending -> collator.compare(x, y)
                else -> collator.compare(y, x)
            }
        }

    private fun orderComparator(ascending: Boolean, selector: (Item) -> Int?) =
        Comparator<Item> { a, b ->
            val x = selector(a)
            val y = selector(b)
            when {
                x == null && y == null -> 0
                x == null -> 1
                y == null -> -1
                ascending -> x.compareTo(y)
                else -> y.compareTo(x)
            }
        }

    private fun dateComparator(ascending: Boolean, selector: (Item) -> LocalDate?) =
        Comparator<Item> { a, b ->
            val x = selector(a)
            val y = selector(b)
            when {
                x == null && y == null -> 0
                x == null -> 1
                y == null -> -1
                ascending -> x.compareTo(y)
                else -> y.compareTo(x)
            }
        }
}
