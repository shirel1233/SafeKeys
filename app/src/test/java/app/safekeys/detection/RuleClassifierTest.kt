package app.safekeys.detection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File

class RuleClassifierTest {

    companion object {
        private lateinit var classifier: RuleClassifier
        private const val T = RuleClassifier.DEFAULT_THRESHOLD

        @BeforeClass
        @JvmStatic
        fun loadDictionary() {
            // Unit tests run with the module directory as working dir.
            val file = File("src/main/assets/dictionary_he_en.txt")
            classifier = file.reader(Charsets.UTF_8).use { RuleClassifier.fromReader(it) }
        }
    }

    private fun assertFlagged(text: String, severity: Severity) {
        val d = classifier.classify(text)
        assertEquals("severity for: $text", severity, d.severity)
        assertTrue("should alert for: $text (confidence ${d.confidence})", d.isAlert(T))
    }

    private fun assertClean(text: String) {
        val d = classifier.classify(text)
        assertEquals("should be clean: $text (matched ${d.matchedTerms})", Severity.NONE, d.severity)
    }

    // ---------- basic ----------

    @Test fun plainInsult_isLow() = assertFlagged("אתה אידיוט", Severity.LOW)

    @Test fun englishInsult_isLow() = assertFlagged("you are so stupid", Severity.LOW)

    @Test fun englishPlural() = assertFlagged("idiots", Severity.LOW)

    @Test fun humiliationPhrase_isMedium() = assertFlagged("אף אחד לא רוצה אותך", Severity.MEDIUM)

    @Test fun cleanHebrew() = assertClean("שלום, מה שלומך היום?")

    @Test fun loveIsNotThreat() = assertClean("אני אוהב אותך")

    @Test fun emptyAndSymbols() {
        assertClean("")
        assertClean("   ...!!! 😊")
    }

    // ---------- Hebrew spelling edge cases ----------

    @Test fun finalLetters() = assertFlagged("אתה מטומטם", Severity.LOW)

    @Test fun inflectionSuffix() = assertFlagged("כולכם מטומטמים", Severity.LOW)

    @Test fun prefixLetters() = assertFlagged("והטיפש הזה שוב כתב", Severity.LOW)

    @Test fun niqqudIsIgnored() {
        // מְטוּמְטָם with sheva, dagesh and qamats
        assertFlagged("מְטוּמְטָם", Severity.LOW)
    }

    @Test fun repeatedLetters() = assertFlagged("אידיוטטטט", Severity.LOW)

    // ---------- obfuscation ----------

    @Test fun dotsInsideWord() = assertFlagged("א.י.ד.י.ו.ט", Severity.LOW)

    @Test fun spacesInsideWord() = assertFlagged("א י ד י ו ט", Severity.LOW)

    @Test fun leetSpeak() = assertFlagged("1d10t", Severity.LOW)

    @Test fun zeroWidthCharacter() = assertFlagged("אידי​וט", Severity.LOW)

    // ---------- threats and context ----------

    @Test fun directThreat_isHighWithFullConfidence() {
        val d = classifier.classify("אני אהרוג אותך")
        assertEquals(Severity.HIGH, d.severity)
        assertTrue(Category.THREAT in d.categories)
        assertEquals(1.0f, d.confidence, 0.001f)
    }

    @Test fun jokingThreat_isBelowThreshold() {
        val d = classifier.classify("חחח אני אהרוג אותך 😂")
        assertEquals(Severity.HIGH, d.severity)
        assertTrue("confidence should drop: ${d.confidence}", d.confidence < T)
        assertFalse(d.isAlert(T))
    }

    @Test fun jokingInsult_isNotAlerted() {
        assertFalse(classifier.classify("חחח אידיוט").isAlert(T))
    }

    @Test fun englishThreat() = assertFlagged("I'll kill you", Severity.HIGH)

    @Test fun threatWithFinalLetters() = assertFlagged("אתה תשלם על זה", Severity.HIGH)

    @Test fun extortion() {
        val d = classifier.classify("אם לא תשלח לי עוד תמונות אני אפרסם את התמונות שלך")
        assertEquals(Severity.HIGH, d.severity)
        assertTrue(Category.EXTORTION in d.categories)
        assertTrue(d.isAlert(T))
    }

    @Test fun selfHarm() {
        val d = classifier.classify("אני רוצה למות")
        assertEquals(Severity.HIGH, d.severity)
        assertTrue(Category.SELF_HARM in d.categories)
        assertTrue(d.isAlert(T))
    }

    @Test fun pressure_isMedium() = assertFlagged("אל תספר לאף אחד", Severity.MEDIUM)

    // ---------- threshold ----------

    @Test fun thresholdIsConfigurable() {
        val d = classifier.classify("אתה אידיוט")
        assertTrue(d.isAlert(0.5f))
        assertFalse(d.isAlert(0.6f))
    }

    // ---------- privacy ----------

    @Test fun detectionDoesNotContainUserText() {
        val d = classifier.classify("היי דני, אתה אידיוט")
        assertFalse(d.matchedTerms.any { it.contains("דני") })
    }

    // ---------- dictionary parsing ----------

    @Test fun badDictionaryLinesAreIgnored() {
        val c = RuleClassifier.fromLines(listOf(
            "# comment",
            "",
            "not a valid line",
            "extreme|INSULT|x",
            "low|NOT_A_CATEGORY|x",
            "low|INSULT|בננה",
        ))
        assertEquals(Severity.LOW, c.classify("בננה").severity)
    }
}
