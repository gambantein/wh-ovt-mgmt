package io.github.gambantein.whovtmgmt.data.book

import com.google.common.truth.Truth.assertThat
import io.github.gambantein.whovtmgmt.domain.model.PartialDate
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.IOException

/** 書籍DBを引く順番・やり直し・足りない項目の補い（設計書 3.13） */
@RunWith(RobolectricTestRunner::class)
class OnlineBookLookupTest {
    private val isbn = "9784088820194"
    private fun resource(name: String) = javaClass.classLoader!!.getResource("book/$name")!!.readText()

    private val noItems = """<rss version="2.0"><channel><title>x</title></channel></rss>"""
    private val ndlWithoutDate = """<rss version="2.0" xmlns:dc="http://purl.org/dc/elements/1.1/"><channel><item>
        <dc:title>テスト書籍</dc:title><dc:creator>山田, 太郎</dc:creator><dc:publisher>テスト出版</dc:publisher>
        </item></channel></rss>"""
    private val google = """{"items":[{"volumeInfo":{"title":"Test Book","authors":["Taro Yamada"],
        "publisher":"Test Press","publishedDate":"2020-03-15"}}]}"""

    /** URL の先頭で答えを決める偽の HTTP。呼ばれた URL を記録する */
    private class FakeHttp(val answers: Map<String, ArrayDeque<() -> HttpResult>>) : HttpGetter {
        val calls = mutableListOf<String>()
        override fun get(url: String): HttpResult {
            calls += url
            val key = answers.keys.first { url.startsWith(it) }
            return answers.getValue(key).removeFirst().invoke()
        }
    }

    private fun http(ndl: List<() -> HttpResult>, google: List<() -> HttpResult> = emptyList()) = FakeHttp(
        mapOf(
            "https://ndlsearch.ndl.go.jp/" to ArrayDeque(ndl),
            "https://www.googleapis.com/" to ArrayDeque(google),
        ),
    )

    private fun lookup(http: HttpGetter, key: String = "") = OnlineBookLookup(http, key, retryDelayMillis = 0)

    @Test fun ndlCompleteDoesNotAskGoogle() = runBlocking {
        val fake = http(ndl = listOf({ HttpResult(200, resource("9784088820194.xml")) }))
        val result = lookup(fake, key = "KEY").lookup(isbn)
        assertThat((result as BookLookupResult.Found).info.title).isEqualTo("ゆらぎ荘の幽奈さん 17")
        assertThat(fake.calls).hasSize(1)
        assertThat(fake.calls.single()).isEqualTo("https://ndlsearch.ndl.go.jp/api/opensearch?isbn=$isbn")
    }

    @Test fun retriesOnceWhenNdlIsBusy() = runBlocking {
        val fake = http(ndl = listOf({ HttpResult(429, resource("ndl_429.xml")) }, { HttpResult(200, resource("9784088820194.xml")) }))
        val result = lookup(fake).lookup(isbn)
        assertThat(result).isInstanceOf(BookLookupResult.Found::class.java)
        assertThat(fake.calls).hasSize(2)
    }

    @Test fun busyTwiceWithoutKeyFails() = runBlocking {
        val fake = http(ndl = listOf({ HttpResult(429, "") }, { HttpResult(429, "") }))
        assertThat(lookup(fake).lookup(isbn)).isEqualTo(BookLookupResult.Failed)
    }

    @Test fun notFoundAndNetworkErrorWithoutKey() = runBlocking {
        assertThat(lookup(http(ndl = listOf({ HttpResult(200, noItems) }))).lookup(isbn)).isEqualTo(BookLookupResult.NotFound)
        assertThat(lookup(http(ndl = listOf({ throw IOException("offline") }))).lookup(isbn)).isEqualTo(BookLookupResult.Failed)
    }

    @Test fun googleFillsMissingFieldsButNdlStaysTheSource() = runBlocking {
        val fake = http(ndl = listOf({ HttpResult(200, ndlWithoutDate) }), google = listOf({ HttpResult(200, google) }))
        val info = (lookup(fake, key = "KEY").lookup(isbn) as BookLookupResult.Found).info
        assertThat(info.title).isEqualTo("テスト書籍")
        assertThat(info.authors).isEqualTo("山田太郎")
        assertThat(info.published).isEqualTo(PartialDate(2020, 3, 15))
        assertThat(info.source).isEqualTo(BookSource.NDL)
        assertThat(fake.calls.last()).contains("key=KEY")
    }

    @Test fun googleUsedWhenNdlHasNothing() = runBlocking {
        val fake = http(ndl = listOf({ HttpResult(200, noItems) }), google = listOf({ HttpResult(200, google) }))
        val info = (lookup(fake, key = "KEY").lookup(isbn) as BookLookupResult.Found).info
        assertThat(info.title).isEqualTo("Test Book")
        assertThat(info.source).isEqualTo(BookSource.GOOGLE_BOOKS)
    }

    @Test fun bothFailingIsFailedAndNdlErrorWithGoogleEmptyIsNotFound() = runBlocking {
        val bothDown = http(ndl = listOf({ throw IOException("x") }), google = listOf({ throw IOException("y") }))
        assertThat(lookup(bothDown, key = "KEY").lookup(isbn)).isEqualTo(BookLookupResult.Failed)
        val googleEmpty = http(ndl = listOf({ throw IOException("x") }), google = listOf({ HttpResult(200, """{"totalItems":0}""") }))
        assertThat(lookup(googleEmpty, key = "KEY").lookup(isbn)).isEqualTo(BookLookupResult.NotFound)
    }
}
