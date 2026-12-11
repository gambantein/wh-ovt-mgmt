package io.github.gambantein.whovtmgmt.data.book

import io.github.gambantein.whovtmgmt.domain.model.PartialDate
import org.json.JSONArray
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
     * 書籍名を「書籍名 巻数 サブタイトル」の順に組み立てる（設計書 3.13）。
     * - 図書館の書き方「書籍名 : サブタイトル. 巻」（例：「1Q84 : [a novel]. BOOK2前編」）は分けて並べ直す。
     * - 巻数のうち、「: hardcover」（装丁の説明）や「む-5-29」（文庫の番号）は付けない。
     * - 書籍名がすでに巻数で終わっていれば、巻数は重ねない。
     */
    fun title(rawTitle: String, volume: String?, subtitle: String? = null): String {
        val isbd = splitIsbd(rawTitle.trim())
        val vol = cleanVolume(volume) ?: isbd.part
        val sub = subtitle?.trim()?.takeIf { it.isNotEmpty() } ?: isbd.subtitle
        val parts = buildList {
            add(isbd.main)
            if (vol != null && !isbd.main.endsWith(vol)) add(vol)
            if (sub != null && sub != isbd.main) add(sub)
        }
        return parts.joinToString(" ").take(MAX_TITLE)
    }

    private data class Isbd(val main: String, val subtitle: String?, val part: String?)

    private fun splitIsbd(raw: String): Isbd {
        val colon = raw.indexOf(" : ")
        if (colon < 0) return Isbd(raw, null, null)
        val main = raw.substring(0, colon).trim()
        val rest = raw.substring(colon + 3)
        val dot = rest.indexOf(". ")
        val sub = (if (dot >= 0) rest.substring(0, dot) else rest).trim().removeSurrounding("[", "]").trim()
        val part = if (dot >= 0) rest.substring(dot + 2).trim().ifEmpty { null } else null
        return Isbd(main, sub.ifEmpty { null }, part)
    }

    private fun cleanVolume(volume: String?): String? {
        val v = volume?.trim().orEmpty()
        if (v.isEmpty() || v.startsWith(":") || BUNKO_NUMBER.matches(v)) return null
        return v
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
        val parts = raw.split(NAME_SEPARATOR).map { it.trim() }
            .filter { it.isNotEmpty() && !LIFE_DATES.matches(it) }
        if (parts.isEmpty()) return ""
        if (parts.size == 1) return parts[0]
        val (family, given) = parts[0] to parts[1]
        return if (CJK.containsMatchIn(family + given)) family + given else "$given $family"
    }

    /** 「姓, 名」「姓／名」の区切り */
    private val NAME_SEPARATOR = Regex("""[,，／]""")

    /** 文庫の番号（例：「む-5-29」「A-12」） */
    private val BUNKO_NUMBER = Regex("""^[\p{InHiragana}\p{InKatakana}A-Za-z]{1,3}-\d+(-\d+)*$""")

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
                title = BookText.title(title, null, info.optString("subtitle")),
                authors = BookText.authors(authors),
                publisher = BookText.publisher(info.optString("publisher")),
                published = PartialDate.parseLoose(info.optString("publishedDate")),
                source = BookSource.GOOGLE_BOOKS,
                coverUrl = coverUrl(info.optJSONObject("imageLinks")),
            )
        }
        return null
    }

    /** いちばん大きい画像を使う。http は https に直し、ページのめくれ（edge=curl）は外す */
    private fun coverUrl(links: JSONObject?): String? {
        links ?: return null
        val url = listOf("extraLarge", "large", "medium", "small", "thumbnail", "smallThumbnail")
            .firstNotNullOfOrNull { key -> links.optString(key).takeIf { it.isNotBlank() } } ?: return null
        return url.replaceFirst("http://", "https://").replace("&edge=curl", "")
            .takeIf { it.startsWith("https://") }
    }
}

/**
 * openBD（`https://api.openbd.jp/v1/get?isbn=…`）の結果を読む。
 * 答えは配列で、見つからないときは `[null]`。
 * 書籍名・サブタイトル・巻数・著者は ONIX（詳しい書誌）から、なければ summary（要約）から取る。
 * summary.volume は文庫の番号が入ることがあるので使わない。
 */
object OpenBdParser {
    fun parse(json: String): BookInfo? {
        val array = JSONArray(json)
        val o = (if (array.length() > 0) array.optJSONObject(0) else null) ?: return null
        val summary = o.optJSONObject("summary") ?: JSONObject()
        val onix = o.optJSONObject("onix")
        val detail = onix?.optJSONObject("DescriptiveDetail")
        val element = detail?.optJSONObject("TitleDetail")?.let { td ->
            td.optJSONObject("TitleElement") ?: td.optJSONArray("TitleElement")?.optJSONObject(0)
        }
        val rawTitle = element?.optJSONObject("TitleText")?.optString("content").orEmpty().ifBlank { summary.optString("title") }
        if (rawTitle.isBlank()) return null
        val names = detail?.optJSONArray("Contributor")?.let { list ->
            (0 until list.length()).mapNotNull { list.optJSONObject(it)?.optJSONObject("PersonName")?.optString("content") }
        }.orEmpty().ifEmpty { summary.optString("author").split(Regex("""\s+""")).filter { it.isNotBlank() && it != "ほか" } }
        val publishing = onix?.optJSONObject("PublishingDetail")
        val publisher = summary.optString("publisher").ifBlank { publishing?.optJSONObject("Imprint")?.optString("ImprintName").orEmpty() }
        val pubdate = summary.optString("pubdate").ifBlank {
            publishing?.optJSONArray("PublishingDate")?.optJSONObject(0)?.optString("Date").orEmpty()
        }
        return BookInfo(
            title = BookText.title(rawTitle, element?.optString("PartNumber"), element?.optJSONObject("Subtitle")?.optString("content")),
            authors = BookText.authors(names),
            publisher = BookText.publisher(publisher),
            published = PartialDate.parseLoose(pubdate),
            source = BookSource.OPENBD,
            coverUrl = summary.optString("cover").takeIf { it.startsWith("https://") },
        )
    }
}
