package io.github.gambantein.whovtmgmt.data.book

import com.google.common.truth.Truth.assertThat
import io.github.gambantein.whovtmgmt.domain.model.PartialDate
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 書籍DBの応答の読み取り（設計書 3.13）。
 * 国立国会図書館サーチの応答は、2026-12-11 に実際に取得したもの（test/resources/book）。
 */
@RunWith(RobolectricTestRunner::class)
class BookParsersTest {
    private fun resource(name: String) = javaClass.classLoader!!.getResource("book/$name")!!.readText()

    @Test fun ndlJapaneseComicAddsVolumeAndJoinsAuthorName() {
        val info = NdlBookParser.parse(resource("9784088820194.xml"))!!
        assertThat(info.title).isEqualTo("ゆらぎ荘の幽奈さん 17")
        assertThat(info.authors).isEqualTo("ミウラタダヒロ")
        assertThat(info.publisher).isEqualTo("集英社")
        assertThat(info.published).isEqualTo(PartialDate(2019, 8))
        assertThat(info.source).isEqualTo(BookSource.NDL)
        assertThat(info.isComplete).isTrue()
    }

    @Test fun ndlEnglishBookDropsBindingNoteAndShortensAuthors() {
        val info = NdlBookParser.parse(resource("9780262033848.xml"))!!
        assertThat(info.title).isEqualTo("Introduction to algorithms")
        assertThat(info.authors).isEqualTo("Thomas H. Cormen、Charles Eric Leiserson ほか")
        assertThat(info.publisher).isEqualTo("MIT Press")
        assertThat(info.published).isEqualTo(PartialDate(2009))
    }

    @Test fun ndlWithoutItemsOrErrorBodyIsNull() {
        val empty = """<rss version="2.0" xmlns:openSearch="http://a9.com/-/spec/opensearchrss/1.0/"><channel>
            <title>x</title><openSearch:totalResults>0</openSearch:totalResults></channel></rss>"""
        assertThat(NdlBookParser.parse(empty)).isNull()
        assertThat(NdlBookParser.parse(resource("ndl_429.xml"))).isNull()
    }

    @Test fun googleBooksVolume() {
        val json = """{"totalItems":1,"items":[{"volumeInfo":{"title":"Introduction to Algorithms",
            "authors":["Thomas H Cormen","Charles E Leiserson","Ronald L Rivest","Clifford Stein"],
            "publisher":"MIT Press","publishedDate":"2009-07-31"}}]}"""
        val info = GoogleBooksParser.parse(json)!!
        assertThat(info.title).isEqualTo("Introduction to Algorithms")
        assertThat(info.authors).isEqualTo("Thomas H Cormen、Charles E Leiserson ほか")
        assertThat(info.publisher).isEqualTo("MIT Press")
        assertThat(info.published).isEqualTo(PartialDate(2009, 7, 31))
        assertThat(info.source).isEqualTo(BookSource.GOOGLE_BOOKS)
        assertThat(GoogleBooksParser.parse("""{"totalItems":0}""")).isNull()
    }

    @Test fun authorNamesAreTidied() {
        assertThat(BookText.authors(listOf("村上, 春樹, 1949-"))).isEqualTo("村上春樹")
        assertThat(BookText.authors(listOf("夏目, 漱石, 1867-1916", "芥川, 竜之介"))).isEqualTo("夏目漱石、芥川竜之介")
        assertThat(BookText.authors(listOf("A", "B", "C", "D"))).isEqualTo("A、B、C ほか")
        assertThat(BookText.authors(emptyList())).isEmpty()
        assertThat(BookText.title("ゆらぎ荘の幽奈さん", ": hardcover")).isEqualTo("ゆらぎ荘の幽奈さん")
        assertThat(BookText.title("鬼滅の刃", "23")).isEqualTo("鬼滅の刃 23")
    }
}
