package io.github.gambantein.whovtmgmt.data.book

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.IOException

/**
 * 書籍DBを引く順番（設計書 3.13）：openBD → 国立国会図書館サーチ → Google Books（API キーがあるときだけ）。
 * 最初に見つかった書籍DBの値を使う。混んでいるときは1回だけやり直す。
 */
@RunWith(RobolectricTestRunner::class)
class OnlineBookLookupTest {
    private val isbn = "9784088820194"
    private fun resource(name: String) = javaClass.classLoader!!.getResource("book/$name")!!.readText()

    private val openBdNull = "[null]"
    private val ndlNoItems = """<rss version="2.0"><channel><title>x</title></channel></rss>"""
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

    private fun http(
        openBd: List<() -> HttpResult>,
        ndl: List<() -> HttpResult> = emptyList(),
        google: List<() -> HttpResult> = emptyList(),
    ) = FakeHttp(
        mapOf(
            "https://api.openbd.jp/" to ArrayDeque(openBd),
            "https://ndlsearch.ndl.go.jp/" to ArrayDeque(ndl),
            "https://www.googleapis.com/" to ArrayDeque(google),
        ),
    )

    private fun lookup(http: HttpGetter, key: String = "") = OnlineBookLookup(http, key, retryDelayMillis = 0)

    @Test fun openBdFoundStopsThere(): Unit = runBlocking {
        val fake = http(openBd = listOf({ HttpResult(200, resource("openbd_9784088820194.json")) }))
        val info = (lookup(fake, key = "KEY").lookup(isbn) as BookLookupResult.Found).info
        assertThat(info.source).isEqualTo(BookSource.OPENBD)
        assertThat(info.title).isEqualTo("ゆらぎ荘の幽奈さん 17")
        assertThat(fake.calls).containsExactly("https://api.openbd.jp/v1/get?isbn=$isbn")
    }

    @Test fun ndlWhenOpenBdHasNothing(): Unit = runBlocking {
        val fake = http(
            openBd = listOf({ HttpResult(200, openBdNull) }),
            ndl = listOf({ HttpResult(200, resource("9784088820194.xml")) }),
        )
        val info = (lookup(fake, key = "KEY").lookup(isbn) as BookLookupResult.Found).info
        assertThat(info.source).isEqualTo(BookSource.NDL)
        assertThat(fake.calls).hasSize(2)
        assertThat(fake.calls[1]).isEqualTo("https://ndlsearch.ndl.go.jp/api/opensearch?isbn=$isbn")
    }

    @Test fun googleOnlyWithKeyAndWhenOthersHaveNothing(): Unit = runBlocking {
        val withKey = http(
            openBd = listOf({ HttpResult(200, openBdNull) }),
            ndl = listOf({ HttpResult(200, ndlNoItems) }),
            google = listOf({ HttpResult(200, google) }),
        )
        val info = (lookup(withKey, key = "KEY").lookup(isbn) as BookLookupResult.Found).info
        assertThat(info.source).isEqualTo(BookSource.GOOGLE_BOOKS)
        assertThat(withKey.calls.last()).contains("key=KEY")

        val withoutKey = http(openBd = listOf({ HttpResult(200, openBdNull) }), ndl = listOf({ HttpResult(200, ndlNoItems) }))
        assertThat(lookup(withoutKey).lookup(isbn)).isEqualTo(BookLookupResult.NotFound)
        assertThat(withoutKey.calls).hasSize(2)
    }

    @Test fun openBdErrorFallsThroughToNdl(): Unit = runBlocking {
        val fake = http(
            openBd = listOf({ throw IOException("down") }),
            ndl = listOf({ HttpResult(200, resource("9784088820194.xml")) }),
        )
        assertThat((lookup(fake).lookup(isbn) as BookLookupResult.Found).info.source).isEqualTo(BookSource.NDL)
    }

    @Test fun retriesOnceWhenBusy(): Unit = runBlocking {
        val fake = http(
            openBd = listOf({ HttpResult(503, "") }, { HttpResult(200, resource("openbd_9784088820194.json")) }),
        )
        assertThat(lookup(fake).lookup(isbn)).isInstanceOf(BookLookupResult.Found::class.java)
        assertThat(fake.calls).hasSize(2)
    }

    @Test fun failedOnlyWhenEveryDatabaseIsUnreachable(): Unit = runBlocking {
        val allDown = http(
            openBd = listOf({ throw IOException("a") }),
            ndl = listOf({ HttpResult(429, "") }, { HttpResult(429, "") }),
            google = listOf({ throw IOException("c") }),
        )
        assertThat(lookup(allDown, key = "KEY").lookup(isbn)).isEqualTo(BookLookupResult.Failed)

        val oneAnswered = http(openBd = listOf({ throw IOException("a") }), ndl = listOf({ HttpResult(200, ndlNoItems) }))
        assertThat(lookup(oneAnswered).lookup(isbn)).isEqualTo(BookLookupResult.NotFound)
    }
}
