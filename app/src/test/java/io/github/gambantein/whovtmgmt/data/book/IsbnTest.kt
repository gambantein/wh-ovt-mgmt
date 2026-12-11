package io.github.gambantein.whovtmgmt.data.book

import com.google.common.truth.Truth.assertThat
import io.github.gambantein.whovtmgmt.data.barcode.BarcodeNormalizer
import io.github.gambantein.whovtmgmt.domain.model.BarcodeFormat
import io.github.gambantein.whovtmgmt.domain.model.ScannedCode
import org.junit.Test

/** ISBN の判定と変換（設計書 3.13） */
class IsbnTest {
    @Test fun isbn13StartsWith978Or979AndHasValidCheckDigit() {
        assertThat(Isbn.isIsbn13("9784088820194")).isTrue()
        assertThat(Isbn.isIsbn13("9780262033848")).isTrue()
        assertThat(Isbn.isIsbn13("9784088820195")).isFalse() // チェックデジット違い
        assertThat(Isbn.isIsbn13("4901234567894")).isFalse() // ふつうの JAN
        assertThat(Isbn.isIsbn13("9790060115615")).isFalse() // 9790 は楽譜（ISMN）
    }

    @Test fun bookSecondCodeStartsWith191Or192() {
        assertThat(Isbn.isBookSecondCode("1920979004005")).isTrue()
        assertThat(Isbn.isBookSecondCode("1910979004005")).isTrue()
        assertThat(Isbn.isBookSecondCode("9784088820194")).isFalse()
        assertThat(Isbn.isBookSecondCode("192097900400")).isFalse()
    }

    @Test fun manualInputAcceptsHyphensAndIsbn10() {
        assertThat(Isbn.normalizeInput("978-4-08-882019-4")).isEqualTo("9784088820194")
        assertThat(Isbn.normalizeInput("4-08-882019-3")).isEqualTo("9784088820194")
        assertThat(Isbn.normalizeInput("4088820193")).isEqualTo("9784088820194")
        val withX = Isbn.normalizeInput("080442957x")
        assertThat(withX).isNotNull()
        assertThat(Isbn.isIsbn13(withX!!)).isTrue()
        assertThat(Isbn.normalizeInput("4088820194")).isNull() // ISBN-10 のチェックデジット違い
        assertThat(Isbn.normalizeInput("ABC-123")).isNull()
    }

    @Test fun barcodeManualInputTurnsIsbnIntoJan() {
        assertThat(BarcodeNormalizer.fromManualInput("4-08-882019-3"))
            .isEqualTo(ScannedCode("9784088820194", BarcodeFormat.JAN))
        // ISBN でない英数字は、これまでどおり QR の値
        assertThat(BarcodeNormalizer.fromManualInput("A-01-04")).isEqualTo(ScannedCode("A-01-04", BarcodeFormat.QR))
    }
}
