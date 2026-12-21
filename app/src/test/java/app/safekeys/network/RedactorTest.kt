package app.safekeys.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RedactorTest {

    private fun r(s: String) = Redactor.redact(s)

    @Test fun phoneNumbersHebrewAndEnglish() {
        assertEquals("תתקשרי ל-[PHONE] עכשיו", r("תתקשרי ל-050-1234567 עכשיו"))
        assertEquals("call [PHONE]", r("call 0501234567"))
        assertEquals("call [PHONE]", r("call +972 50 123 4567"))
    }

    @Test fun obfuscatedPhoneWithSpacesAndDots() {
        assertFalse(r("0 5 0 . 1 2 3 . 4 5 6 7").any { it.isDigit() })
        assertFalse(r("٠٥٠١٢٣٤٥٦٧").any { it.isDigit() })
    }

    @Test fun emails() {
        assertEquals("mail [EMAIL] now", r("mail dana.k+x@gmail.com now"))
        val o = r("שלחי ל-dana (at) gmail (dot) com")
        assertTrue(o.contains("[EMAIL]"))
        assertFalse(o.contains("dana") || o.contains("gmail"))
        assertFalse(r("dana@example.com").contains("dana"))
    }

    @Test fun links() {
        assertEquals("[LINK]", r("https://evil.example/x?y=1"))
        assertEquals("ראי [LINK]", r("ראי www.site.co.il/page"))
        assertEquals("[LINK]", r("t.me/somechannel"))
    }

    @Test fun handles() {
        assertEquals("[HANDLE] אמרה", r("@dana_k אמרה"))
    }

    @Test fun streetAddresses() {
        assertTrue(r("אני גרה ברחוב הרצל 12").contains("[LOCATION]"))
        assertFalse(r("אני גרה ברחוב הרצל 12").contains("הרצל"))
        assertTrue(r("I live at 12 Main street").contains("[LOCATION]"))
    }

    @Test fun idAndCardRuns() {
        assertEquals("[ID]", r("123456789"))
        assertEquals("[ID]", r("4580 1234 5678 9012"))
        assertEquals("[ID]", r("1-2-3-4-5-6-7"))
    }

    @Test fun shortNumbersAndPlainTextUntouched() {
        assertEquals("נפגשים בשעה 5 ב-12", r("נפגשים בשעה 5 ב-12"))
        assertEquals("אני שונאת אותך", r("אני שונאת אותך"))
    }

    @Test fun mixedRtlAndInvisibleMarks() {
        val input = "\u200Fהיי\u200E 050\u200F-1234567 hello"
        val out = r(input)
        assertTrue(out.contains("[PHONE]"))
        assertFalse(out.any { it.isDigit() })
        assertFalse(out.contains('\u200F'))
    }

    @Test fun fullWidthDigitsNormalised() {
        assertFalse(r("０５０１２３４５６７").any { it.isDigit() })
    }

    @Test fun namesAreNotRemoved_knownLimitation() {
        assertTrue(r("דנה היא מכוערת").contains("דנה"))
    }

    @Test fun longTextDoesNotThrowOrHang() {
        val big = "שלום 0501234567 ".repeat(5_000)
        val out = Redactor.redactOrNull(big)
        assertNotNull(out)
        assertFalse(out!!.any { it.isDigit() })
    }

    @Test fun redactOrNullNeverThrows() {
        assertEquals("", Redactor.redactOrNull(""))
    }

    // TextLimits

    @Test fun prepareSkipsEmptyShortEmojiAndTokenOnly() {
        assertNull(TextLimits.prepare("   "))
        assertNull(TextLimits.prepare("a"))
        assertNull(TextLimits.prepare("😂😂"))
        assertNull(TextLimits.prepare("!!!"))
        assertNull(TextLimits.prepare("[PHONE]"))
        assertNull(TextLimits.prepare("[LINK] [EMAIL]"))
        assertEquals("היי", TextLimits.prepare("  היי "))
    }

    @Test fun prepareKeepsTheEndOfLongText() {
        val text = "a".repeat(2_000) + " THE_END"
        val out = TextLimits.prepare(text)!!
        assertTrue(out.length <= TextLimits.MAX_CHARS)
        assertTrue(out.endsWith("THE_END"))
    }

    @Test fun truncateNeverSplitsSurrogatePair() {
        val text = "😀".repeat(800)
        val out = TextLimits.truncateKeepingEnd(text, 1_001)
        assertFalse(Character.isLowSurrogate(out.first()))
    }
}
