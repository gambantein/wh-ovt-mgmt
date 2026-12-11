package io.github.gambantein.whovtmgmt.data.book

import io.github.gambantein.whovtmgmt.domain.model.PartialDate
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader

/** 書籍情報の文字の整え方（設計書 3.13） */
object BookText {
    const val MAX_TITLE = 200
    const val MAX_AUTHORS = 50
    const val MAX_PUBLISHER = 100
    private const val MAX_AUTHOR_COUNT = 3

    /**
     * 書籍名に巻数を付ける（例：「ゆらぎ荘の幽奈さん」＋「17」→「ゆらぎ荘の幽奈さん 17」）。
     * 「: hardcover」のようにコロンで始まるものは装丁などの説明なので付けない。
     */
    fun title(title: String, volume: String?): String {
        val t = title.trim()
        val v = volume?.trim().orEmpty()
        val full = if (v.isEmpty() || v.startsWith(":") || t.endsWith(v)) t else "$t $v"
        return full.take(MAX_TITLE)
    }

    /**
     * 著者名を読みやすく並べる。
     * - 国立国会図書館の形「姓, 名, 生年-」は、日本語なら「姓名」、英字なら「名 姓」にする。
     * - 4人以上は3人までにして「ほか」を付ける。50文字を超えるときは人数を減らす。
     */
    fun authors(names: List<String>): String {
        val cleaned = names.map { formatName(it) }.filter { it.isNotEmpty() }.distinct()
        if (cleaned.isEmpty()) return ""
        // 50文字に入るまで人数を減らす（名前の途中で切らないため）
        for (count in minOf(MAX_AUTHOR_COUNT, cleaned.size) downTo 1) {
            val shown = cleaned.take(count).joinToString("、")
            val text = if (cleaned.size > count) "$shown ほか" else shown
            if (text.length <= MAX_AUTHORS) return text
        }
        return cleaned.first().take(MAX_AUTHORS)
    }

    fun publisher(name: String?): String = name?.trim().orEmpty().take(MAX_PUBLISHER)

    private fun formatName(raw: String): String {
        val parts = raw.split(",").map { it.trim() }
            .filter { it.isNotEmpty() && !LIFE_DATES.matches(it) }
        if (parts.isEmpty()) return ""
        if (parts.size == 1) return parts[0]
        val (family, given) = parts[0] to parts[1]
        return if (CJK.containsMatchIn(family + given)) family + given else "$given $family"
    }

    /** 「1949-」「1949-2010」「19th cent.」などの生没年 */
    private val LIFE_DATES = Regex("""\d{3,4}\??-?(\d{3,4})?\??|\d{1,2}(st|nd|rd|th) cent\.?""")
    private val CJK = Regex("""[぀-ヿ㐀-鿿豈-﫿]""")
}

/**
 * 国立国会図書館サーチ OpenSearch（RSS 2.0）の結果を読む。
 * 最初の、書籍名がある `item` を使う。
 */
object NdlBookParser {
    private const val NS_DC = "http://purl.org/dc/elements/1.1/"
    private const val NS_DCTERMS = "http://purl.org/dc/terms/"
    private const val NS_DCNDL = "http://ndl.go.jp/dcndl/terms/"

    fun parse(xml: String): BookInfo? {
        val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser()
        parser.setInput(StringReader(xml))
        var inItem = false
        var current = Fields()
        while (true) {
            when (parser.next()) {
                XmlPullParser.END_DOCUMENT -> return null
                XmlPullParser.START_TAG -> when {
                    parser.name == "item" && parser.namespace.isEmpty() -> {
                        inItem = true
                        current = Fields()
                    }
                    inItem -> {
                        val ns = parser.namespace
                        val name = parser.name
                        val text = parser.readTextOrSkip().trim()
                        if (text.isNotEmpty()) current.put(ns, name, text)
                    }
                }
                XmlPullParser.END_TAG -> if (parser.name == "item" && parser.namespace.isEmpty()) {
                    inItem = false
                    current.toInfo()?.let { return it }
                }
            }
        }
    }

    /** 要素の文字を読む。子要素があればその中身は読み飛ばす（nextText は子要素があると失敗するため） */
    private fun XmlPullParser.readTextOrSkip(): String {
        val sb = StringBuilder()
        var depth = 1
        while (depth > 0) {
            when (next()) {
                XmlPullParser.TEXT -> if (depth == 1) sb.append(text)
                XmlPullParser.START_TAG -> depth++
                XmlPullParser.END_TAG -> depth--
                XmlPullParser.END_DOCUMENT -> return sb.toString()
            }
        }
        return sb.toString()
    }

    private class Fields {
        var title = ""
        var volume: String? = null
        val creators = mutableListOf<String>()
        var authorText = ""
        var publisher = ""
        var issued: String? = null
        var date: String? = null

        fun put(ns: String, name: String, text: String) {
            when {
                ns == NS_DC && name == "title" -> if (title.isEmpty()) title = text
                ns == NS_DCNDL && name == "volume" -> if (volume == null) volume = text
                ns == NS_DC && name == "creator" -> creators += text
                ns.isEmpty() && name == "author" -> authorText = text
                ns == NS_DC && name == "publisher" -> if (publisher.isEmpty()) publisher = text
                ns == NS_DCTERMS && name == "issued" -> if (issued == null) issued = text
                ns == NS_DC && name == "date" -> if (date == null) date = text
            }
        }

        fun toInfo(): BookInfo? {
            if (title.isBlank()) return null
            // dc:creator がないときは author（責任表示を含む）を使う
            val authors = if (creators.isNotEmpty()) BookText.authors(creators) else BookText.authors(listOf(authorText))
            return BookInfo(
                title = BookText.title(title, volume),
                authors = authors,
                publisher = BookText.publisher(publisher),
                published = PartialDate.parseLoose(issued) ?: PartialDate.parseLoose(date),
                source = BookSource.NDL,
            )
        }
    }
}

/** Google Books API（volumes?q=isbn:…）の結果を読む */
object GoogleBooksParser {
    fun parse(json: String): BookInfo? {
        val root = JSONObject(json)
        val items = root.optJSONArray("items") ?: return null
        for (i in 0 until items.length()) {
            val info = items.optJSONObject(i)?.optJSONObject("volumeInfo") ?: continue
            val title = info.optString("title").trim()
            if (title.isEmpty()) continue
            val authors = info.optJSONArray("authors")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty()
            return BookInfo(
                title = BookText.title(title, null),
                authors = BookText.authors(authors),
                publisher = BookText.publisher(info.optString("publisher")),
                published = PartialDate.parseLoose(info.optString("publishedDate")),
                source = BookSource.GOOGLE_BOOKS,
            )
        }
        return null
    }
}
