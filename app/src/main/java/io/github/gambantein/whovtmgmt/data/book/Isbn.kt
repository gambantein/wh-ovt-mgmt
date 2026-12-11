package io.github.gambantein.whovtmgmt.data.book

import io.github.gambantein.whovtmgmt.data.barcode.BarcodeNormalizer

/** ISBN の判定と変換（設計書 3.13） */
object Isbn {

    /**
     * 13桁の ISBN か。書籍の JAN（上段）は 978・979 で始まる。
     * ただし 9790 は楽譜（ISMN）なので除く。チェックデジットも確かめる。
     */
    fun isIsbn13(code: String): Boolean =
        code.length == 13 && code.all { it in '0'..'9' } &&
            (code.startsWith("978") || (code.startsWith("979") && !code.startsWith("9790"))) &&
            BarcodeNormalizer.isValidCheckDigit(code)

    /**
     * 書籍の2段目のバーコード（書籍JANコードの下段。分類と価格を表す）か。
     * 191・192 で始まる13桁。ISBN ではないので書籍DBは引けない。
     */
    fun isBookSecondCode(code: String): Boolean =
        code.length == 13 && code.all { it in '0'..'9' } && (code.startsWith("191") || code.startsWith("192"))

    /**
     * 手入力の ISBN を13桁にそろえる。ハイフン・空白は除く。
     * 10桁（最後は X も可）は 978 を付けて13桁に直す。ISBN でなければ null。
     */
    fun normalizeInput(text: String): String? {
        val compact = text.trim().replace("-", "").replace(" ", "").uppercase()
        return when {
            compact.length == 13 && isIsbn13(compact) -> compact
            compact.length == 10 && ISBN10.matches(compact) && isValidIsbn10(compact) -> toIsbn13(compact)
            else -> null
        }
    }

    private fun isValidIsbn10(code: String): Boolean {
        val sum = code.mapIndexed { i, c -> (10 - i) * (if (c == 'X') 10 else c - '0') }.sum()
        return sum % 11 == 0
    }

    private fun toIsbn13(isbn10: String): String {
        val body = "978" + isbn10.dropLast(1)
        var sum = 0
        body.forEachIndexed { i, c -> sum += (c - '0') * (if (i % 2 == 0) 1 else 3) }
        return body + ((10 - sum % 10) % 10)
    }

    private val ISBN10 = Regex("""\d{9}[\dX]""")
}
