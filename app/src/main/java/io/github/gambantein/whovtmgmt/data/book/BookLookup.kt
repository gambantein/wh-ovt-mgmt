package io.github.gambantein.whovtmgmt.data.book

import io.github.gambantein.whovtmgmt.domain.model.PartialDate

/** 書籍情報の取得元（画面のお知らせに出し、出典の表示にも使う） */
enum class BookSource { NDL, GOOGLE_BOOKS }

/** 書籍DBから取り出した情報（設計書 3.13）。わからない項目は空・null */
data class BookInfo(
    /** 書籍名（巻数があれば後ろに付ける）→ 商品名正式名称 */
    val title: String,
    /** 著者（複数は「、」でつなぐ）→ 商品名略称 */
    val authors: String,
    /** 出版社 → メーカー名 */
    val publisher: String,
    /** 出版年月日 → 製造年月日 */
    val published: PartialDate?,
    val source: BookSource,
) {
    val isComplete: Boolean get() = title.isNotBlank() && authors.isNotBlank() && publisher.isNotBlank() && published != null

    /** 足りない項目だけを [other] で埋める（自分の値を優先） */
    fun fillFrom(other: BookInfo?): BookInfo = if (other == null) this else copy(
        title = title.ifBlank { other.title },
        authors = authors.ifBlank { other.authors },
        publisher = publisher.ifBlank { other.publisher },
        published = published ?: other.published,
    )
}

sealed interface BookLookupResult {
    data class Found(val info: BookInfo) : BookLookupResult
    /** どの書籍DBにも見つからなかった */
    data object NotFound : BookLookupResult
    /** 通信できなかった・書籍DBが混んでいた */
    data object Failed : BookLookupResult
}

/** ISBN から書籍情報を引く（テストでは差し替える） */
interface BookLookup {
    suspend fun lookup(isbn13: String): BookLookupResult
}
