package io.github.gambantein.whovtmgmt.data.book

import io.github.gambantein.whovtmgmt.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject

/** 書籍DBの表紙の画像を取る（設計書 3.13。テストでは差し替える） */
fun interface CoverDownloader {
    /** 画像のバイト列。取れない・画像でない・大きすぎるときは null */
    suspend fun download(url: String): ByteArray?
}

/** https の画像だけを、5MB まで取る */
class UrlCoverDownloader @Inject constructor() : CoverDownloader {
    override suspend fun download(url: String): ByteArray? = withContext(Dispatchers.IO) {
        if (!url.startsWith("https://")) return@withContext null
        runCatching {
            val conn = URL(url).openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 5_000
                conn.readTimeout = 10_000
                conn.setRequestProperty("User-Agent", "WarehouseApp/${BuildConfig.VERSION_NAME} (Android)")
                if (conn.responseCode !in 200..299) return@runCatching null
                if (conn.contentType?.startsWith("image/") != true) return@runCatching null
                conn.inputStream.use { input ->
                    val out = ByteArrayOutputStream()
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        if (out.size() > MAX_BYTES) return@runCatching null
                    }
                    out.toByteArray()
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private companion object {
        const val MAX_BYTES = 5 * 1024 * 1024
    }
}
