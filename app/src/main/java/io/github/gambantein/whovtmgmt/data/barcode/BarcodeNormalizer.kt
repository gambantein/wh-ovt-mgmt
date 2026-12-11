package io.github.gambantein.whovtmgmt.data.barcode

import io.github.gambantein.whovtmgmt.data.book.Isbn
import io.github.gambantein.whovtmgmt.domain.model.BarcodeFormat
import io.github.gambantein.whovtmgmt.domain.model.ScannedCode

/**
 * バーコードの正規化（設計書 3.6）。
 * - JAN: 数字のみ。UPC-A（12桁）は先頭に 0 を付けて13桁にそろえる。チェックデジットが合わないものは捨てる。
 * - QR: 前後の空白を除いた文字列。最大500文字。
 */
object BarcodeNormalizer {
    const val QR_MAX_LENGTH = 500

    fun normalizeJan(raw: String): String? {
        val digits = raw.trim()
        if (digits.isEmpty() || !digits.all { it in '0'..'9' }) return null
        val code = when (digits.length) {
            8, 13 -> digits
            12 -> "0$digits" // UPC-A
            else -> return null
        }
        return if (isValidCheckDigit(code)) code else null
    }

    fun normalizeQr(raw: String): String? {
        val value = raw.trim()
        return if (value.isEmpty() || value.length > QR_MAX_LENGTH) null else value
    }

    fun normalize(raw: String, format: BarcodeFormat): ScannedCode? = when (format) {
        BarcodeFormat.JAN -> normalizeJan(raw)?.let { ScannedCode(it, BarcodeFormat.JAN) }
        BarcodeFormat.QR -> normalizeQr(raw)?.let { ScannedCode(it, BarcodeFormat.QR) }
    }

    /**
     * 手入力：ISBN（ハイフン付き・10桁も可）は13桁の JAN に直す。
     * 数字だけなら JAN として確認し、それ以外は QR の値として扱う。
     */
    fun fromManualInput(text: String): ScannedCode? {
        val value = text.trim()
        if (value.isEmpty()) return null
        Isbn.normalizeInput(value)?.let { return ScannedCode(it, BarcodeFormat.JAN) }
        return if (value.all { it in '0'..'9' }) {
            normalize(value, BarcodeFormat.JAN)
        } else {
            normalize(value, BarcodeFormat.QR)
        }
    }

    /** EAN-8 / EAN-13 のチェックデジット */
    fun isValidCheckDigit(code: String): Boolean {
        if (code.length < 2 || !code.all { it in '0'..'9' }) return false
        val data = code.dropLast(1)
        var sum = 0
        data.reversed().forEachIndexed { i, c ->
            val d = c - '0'
            sum += if (i % 2 == 0) d * 3 else d
        }
        val check = (10 - sum % 10) % 10
        return check == code.last() - '0'
    }
}
