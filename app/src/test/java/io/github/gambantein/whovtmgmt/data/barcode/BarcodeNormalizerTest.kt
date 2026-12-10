package io.github.gambantein.whovtmgmt.data.barcode

import com.google.common.truth.Truth.assertThat
import io.github.gambantein.whovtmgmt.domain.model.BarcodeFormat
import io.github.gambantein.whovtmgmt.domain.model.ScannedCode
import org.junit.Test

class BarcodeNormalizerTest {

    @Test fun validJan13IsKept() {
        assertThat(BarcodeNormalizer.normalizeJan("4901234567894")).isEqualTo("4901234567894")
    }

    @Test fun wrongCheckDigitIsRejected() {
        assertThat(BarcodeNormalizer.normalizeJan("4901234567890")).isNull()
    }

    @Test fun upcAIsPaddedTo13Digits() {
        // UPC-A 036000291452 -> EAN-13 0036000291452
        assertThat(BarcodeNormalizer.normalizeJan("036000291452")).isEqualTo("0036000291452")
    }

    @Test fun validJan8IsKept() {
        assertThat(BarcodeNormalizer.normalizeJan("49123456")).isEqualTo("49123456")
    }

    @Test fun nonDigitsAndOddLengthsAreRejected() {
        assertThat(BarcodeNormalizer.normalizeJan("49012345678A4")).isNull()
        assertThat(BarcodeNormalizer.normalizeJan("1234567")).isNull()
        assertThat(BarcodeNormalizer.normalizeJan("")).isNull()
    }

    @Test fun qrIsTrimmedAndLimited() {
        assertThat(BarcodeNormalizer.normalizeQr("  ABC-123 \n")).isEqualTo("ABC-123")
        assertThat(BarcodeNormalizer.normalizeQr("   ")).isNull()
        assertThat(BarcodeNormalizer.normalizeQr("x".repeat(501))).isNull()
        assertThat(BarcodeNormalizer.normalizeQr("x".repeat(500))).hasLength(500)
    }

    @Test fun manualInputDetectsFormat() {
        assertThat(BarcodeNormalizer.fromManualInput(" 4512345678906 "))
            .isEqualTo(ScannedCode("4512345678906", BarcodeFormat.JAN))
        assertThat(BarcodeNormalizer.fromManualInput("4512345678900")).isNull()
        assertThat(BarcodeNormalizer.fromManualInput("PART-77"))
            .isEqualTo(ScannedCode("PART-77", BarcodeFormat.QR))
    }
}
