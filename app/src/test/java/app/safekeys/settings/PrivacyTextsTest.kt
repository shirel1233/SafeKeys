package app.safekeys.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PrivacyTextsTest {
    private val all = PrivacyTexts.ALL.joinToString("\n")

    @Test fun saysTextGoesToOurServerAndToOpenAi() {
        assertTrue(all.contains("שרת SafeKeys"))
        assertTrue(all.contains("OpenAI"))
    }

    @Test fun saysServerHoldsItInTemporaryMemory() {
        assertTrue(all.contains("זיכרון זמני"))
        assertTrue(PrivacyTexts.SERVER_RETENTION.contains("15 דקות"))
    }

    @Test fun neverClaimsAnonymousOrNotStored() {
        val forbidden = listOf("אנונימ", "לא נשמר", "לא נשמרת", "לא נשמרים", "anonymous", "not stored")
        for (p in forbidden) assertFalse("claims '$p'", all.contains(p, ignoreCase = true))
    }

    @Test fun neverClaimsNothingLeavesTheDevice() {
        assertFalse(all.contains("שום דבר לא יוצא"))
        assertFalse(all.contains("nothing leaves"))
    }

    @Test fun inAppStringsMentionOpenAiToo() {
        val strings = File("src/main/res/values/strings.xml").readText()
        assertTrue(strings.contains("OpenAI"))
        assertFalse(strings.contains("אנונימ"))
    }
}
