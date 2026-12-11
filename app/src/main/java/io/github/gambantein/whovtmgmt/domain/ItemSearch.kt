package io.github.gambantein.whovtmgmt.domain

import io.github.gambantein.whovtmgmt.domain.model.Item
import io.github.gambantein.whovtmgmt.domain.model.ItemKind
import java.time.LocalDate

/** 文字の一致のしかた */
enum class TextMatch { CONTAINS, EXACT }

/** タグの条件 */
sealed interface TagCondition {
    data object Any : TagCondition
    data object Untagged : TagCondition
    data class Is(val tagId: Long) : TagCondition
}

/** 期間（両端を含む）。片方だけでもよい */
data class DateRange(val from: LocalDate? = null, val to: LocalDate? = null) {
    val isEmpty: Boolean get() = from == null && to == null

    /** 開始日が終了日より後 */
    val isInverted: Boolean get() = from != null && to != null && from.isAfter(to)

    fun contains(date: LocalDate?): Boolean {
        if (isEmpty) return true
        if (date == null) return false
        if (from != null && date.isBefore(from)) return false
        if (to != null && date.isAfter(to)) return false
        return true
    }
}

/** 一覧の検索条件（設計書 3.11）。入力した条件はすべて満たすもの（AND）を出す */
data class SearchCriteria(
    val officialName: String = "",
    val officialNameMatch: TextMatch = TextMatch.CONTAINS,
    val shortName: String = "",
    val shortNameMatch: TextMatch = TextMatch.CONTAINS,
    val tag: TagCondition = TagCondition.Any,
    /** 種類（null は指定なし） */
    val kind: ItemKind? = null,
    val inbound: DateRange = DateRange(),
    val outbound: DateRange = DateRange(),
) {
    val isActive: Boolean
        get() = officialName.isNotBlank() || shortName.isNotBlank() || tag != TagCondition.Any || kind != null ||
            !inbound.isEmpty || !outbound.isEmpty

    val isValid: Boolean get() = !inbound.isInverted && !outbound.isInverted
}

object ItemSearch {
    fun filter(items: List<Item>, criteria: SearchCriteria): List<Item> =
        if (!criteria.isActive) items else items.filter { matches(it, criteria) }

    fun matches(item: Item, c: SearchCriteria): Boolean =
        text(item.officialName, c.officialName, c.officialNameMatch) &&
            text(item.shortName, c.shortName, c.shortNameMatch) &&
            tag(item, c.tag) &&
            (c.kind == null || item.kind == c.kind) &&
            c.inbound.contains(item.inboundDate) &&
            c.outbound.contains(item.outboundDate)

    /** 全角・半角、大文字・小文字、ひらがな・カタカナの違いは区別しない */
    private fun text(value: String, query: String, match: TextMatch): Boolean {
        val q = Suggestions.normalize(query)
        if (q.isEmpty()) return true
        val v = Suggestions.normalize(value)
        return when (match) {
            TextMatch.CONTAINS -> v.contains(q)
            TextMatch.EXACT -> v == q
        }
    }

    private fun tag(item: Item, condition: TagCondition): Boolean = when (condition) {
        TagCondition.Any -> true
        TagCondition.Untagged -> item.tagId == null
        is TagCondition.Is -> item.tagId == condition.tagId
    }
}
