package io.github.gambantein.whovtmgmt.data.book

import com.google.common.truth.Truth.assertThat
import io.github.gambantein.whovtmgmt.domain.model.PartialDate
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 書籍DBの応答の読み取り（設計書 3.13）。
 * openBD・国立国会図書館サーチの応答は、2026-12-11 に実際に取得したもの（test/resources/book）。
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

    @Test fun openBdComic() {
        val info = OpenBdParser.parse(resource("openbd_9784088820194.json"))!!
        assertThat(info.title).isEqualTo("ゆらぎ荘の幽奈さん 17")
        assertThat(info.authors).isEqualTo("ミウラタダヒロ")
        assertThat(info.publisher).isEqualTo("集英社")
        assertThat(info.published).isEqualTo(PartialDate(2019, 8))
        assertThat(info.source).isEqualTo(BookSource.OPENBD)
        assertThat(info.coverUrl).isNull()
    }

    @Test fun openBdPutsVolumeThenSubtitleAndIgnoresBunkoNumber() {
        // 書籍名「1Q84 : [a novel]. BOOK2前編 (7月-9月)」、summary.volume は文庫の番号「む-5-29」
        val info = OpenBdParser.parse(resource("openbd_9784101001616.json"))!!
        assertThat(info.title).isEqualTo("1Q84 BOOK2前編 (7月-9月) a novel")
        assertThat(info.authors).isEqualTo("村上春樹")
        assertThat(info.published).isEqualTo(PartialDate(2012, 5))
    }

    @Test fun openBdSubtitleAndTwoAuthors() {
        val info = OpenBdParser.parse(resource("openbd_9784478025819.json"))!!
        assertThat(info.title).isEqualTo("嫌われる勇気 自己啓発の源流「アドラー」の教え")
        assertThat(info.authors).isEqualTo("岸見一郎、古賀史健")
        assertThat(info.publisher).isEqualTo("ダイヤモンド社")
    }

    @Test fun openBdSlashNameAndMissingDate() {
        val info = OpenBdParser.parse(resource("openbd_9784087700046.json"))!!
        assertThat(info.title).isEqualTo("ティータイム")
        assertThat(info.authors).isEqualTo("石井遊佳")
        assertThat(info.published).isNull()
    }

    @Test fun openBdPublisherFormatWithSubtitlePartNumberAndCover() {
        // 出版社が登録した形（Subtitle・PartNumber・cover がある）
        val json = """[{"summary":{"isbn":"9784088824956","title":"鬼滅の刃","volume":"23","publisher":"集英社",
            "pubdate":"20201204","cover":"https://cover.openbd.jp/9784088824956.jpg","author":"吾峠呼世晴／著"},
            "onix":{"DescriptiveDetail":{"TitleDetail":{"TitleType":"01","TitleElement":{"TitleElementLevel":"01",
            "TitleText":{"content":"鬼滅の刃"},"PartNumber":"23","Subtitle":{"content":"幸せの花"}}},
            "Contributor":[{"PersonName":{"content":"吾峠呼世晴"}}]}}}]"""
        val info = OpenBdParser.parse(json)!!
        assertThat(info.title).isEqualTo("鬼滅の刃 23 幸せの花")
        assertThat(info.authors).isEqualTo("吾峠呼世晴")
        assertThat(info.published).isEqualTo(PartialDate(2020, 12, 4))
        assertThat(info.coverUrl).isEqualTo("https://cover.openbd.jp/9784088824956.jpg")
    }

    @Test fun openBdNotFound() {
        assertThat(OpenBdParser.parse("[null]")).isNull()
        assertThat(OpenBdParser.parse("[]")).isNull()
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
        assertThat(info.coverUrl).isNull()
        assertThat(GoogleBooksParser.parse("""{"totalItems":0}""")).isNull()
    }

    @Test fun googleBooksSubtitleAndCover() {
        val json = """{"items":[{"volumeInfo":{"title":"Clean Code","subtitle":"A Handbook of Agile Software Craftsmanship",
            "authors":["Robert C. Martin"],"publisher":"Pearson","publishedDate":"2008",
            "imageLinks":{"smallThumbnail":"http://books.google.com/books/content?id=a&zoom=5&edge=curl",
            "thumbnail":"http://books.google.com/books/content?id=a&zoom=1&edge=curl"}}}]}"""
        val info = GoogleBooksParser.parse(json)!!
        assertThat(info.title).isEqualTo("Clean Code A Handbook of Agile Software Craftsmanship")
        assertThat(info.coverUrl).isEqualTo("https://books.google.com/books/content?id=a&zoom=1")
    }

    @Test fun authorNamesAreTidied() {
        assertThat(BookText.authors(listOf("村上, 春樹, 1949-"))).isEqualTo("村上春樹")
        assertThat(BookText.authors(listOf("夏目, 漱石, 1867-1916", "芥川, 竜之介"))).isEqualTo("夏目漱石、芥川竜之介")
        assertThat(BookText.authors(listOf("A", "B", "C", "D"))).isEqualTo("A、B、C ほか")
        assertThat(BookText.authors(emptyList())).isEmpty()
        assertThat(BookText.title("ゆらぎ荘の幽奈さん", ": hardcover")).isEqualTo("ゆらぎ荘の幽奈さん")
        assertThat(BookText.title("鬼滅の刃", "23")).isEqualTo("鬼滅の刃 23")
        assertThat(BookText.title("ゆらぎ荘の幽奈さん 17", "17")).isEqualTo("ゆらぎ荘の幽奈さん 17")
        assertThat(BookText.title("新潮文庫の本", "む-5-29")).isEqualTo("新潮文庫の本")
        assertThat(BookText.title("書名 : 副題", null)).isEqualTo("書名 副題")
        assertThat(BookText.title("書名", "上", "副題")).isEqualTo("書名 上 副題")
    }
}
