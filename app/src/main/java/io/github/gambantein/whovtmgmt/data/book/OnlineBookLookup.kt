package io.github.gambantein.whovtmgmt.data.book

import io.github.gambantein.whovtmgmt.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

/** HTTP の GET（テストでは差し替える） */
fun interface HttpGetter {
    /** 応答コードと本文を返す。通信できなければ IOException */
    @Throws(IOException::class)
    fun get(url: String): HttpResult
}

data class HttpResult(val code: Int, val body: String)

/** HttpURLConnection による GET。送るのは URL（ISBN）だけで、利用者の情報は送らない */
class UrlConnectionGetter @Inject constructor() : HttpGetter {
    override fun get(url: String): HttpResult {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 5_000
            conn.readTimeout = 10_000
            conn.setRequestProperty("User-Agent", "WarehouseApp/${BuildConfig.VERSION_NAME} (Android)")
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
            return HttpResult(code, body)
        } finally {
            conn.disconnect()
        }
    }
}

/**
 * ISBN から書籍情報を引く（設計書 3.13）。次の順に引き、最初に見つかった書籍DBの値を使う。
 * 1. openBD
 * 2. 国立国会図書館サーチ（OpenSearch）
 * 3. Google Books（API キーを設定したときだけ）
 * どれも、混んでいる（429・503）ときは1秒待って1回だけやり直す。
 * 通信できなかった書籍DBは飛ばして次を引く。すべて通信できなかったときだけ「取り出せない」にする。
 */
@Singleton
class OnlineBookLookup(
    private val http: HttpGetter,
    private val googleBooksApiKey: String,
    private val retryDelayMillis: Long = 1_000,
) : BookLookup {

    @Inject
    constructor(http: UrlConnectionGetter) : this(http, BuildConfig.GOOGLE_BOOKS_API_KEY)

    override suspend fun lookup(isbn13: String): BookLookupResult = withContext(Dispatchers.IO) {
        val sources = buildList<Pair<String, (String) -> BookInfo?>> {
            add(openBdUrl(isbn13) to OpenBdParser::parse)
            add(ndlUrl(isbn13) to NdlBookParser::parse)
            if (googleBooksApiKey.isNotEmpty()) add(googleUrl(isbn13) to GoogleBooksParser::parse)
        }
        var answered = false
        for ((url, parse) in sources) {
            when (val fetched = fetch(url, parse)) {
                is Fetched.Ok -> {
                    fetched.info?.let { return@withContext BookLookupResult.Found(it) }
                    answered = true
                }
                Fetched.Error -> Unit
            }
        }
        if (answered) BookLookupResult.NotFound else BookLookupResult.Failed
    }

    private sealed interface Fetched {
        /** 応答は読めた（info が null なら見つからなかった） */
        data class Ok(val info: BookInfo?) : Fetched
        data object Error : Fetched
    }

    private suspend fun fetch(url: String, parse: (String) -> BookInfo?): Fetched {
        repeat(2) { attempt ->
            val result = try {
                http.get(url)
            } catch (e: IOException) {
                return Fetched.Error
            }
            when (result.code) {
                in 200..299 -> return runCatching { Fetched.Ok(parse(result.body)) }.getOrDefault(Fetched.Error)
                404 -> return Fetched.Ok(null)
                429, 503 -> if (attempt == 0) delay(retryDelayMillis) else return Fetched.Error
                else -> return Fetched.Error
            }
        }
        return Fetched.Error
    }

    private fun openBdUrl(isbn: String) = "https://api.openbd.jp/v1/get?isbn=${enc(isbn)}"

    private fun ndlUrl(isbn: String) = "https://ndlsearch.ndl.go.jp/api/opensearch?isbn=${enc(isbn)}"

    private fun googleUrl(isbn: String) =
        "https://www.googleapis.com/books/v1/volumes?q=isbn:${enc(isbn)}&maxResults=1&key=${enc(googleBooksApiKey)}"

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
}
