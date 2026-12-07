package app.safekeys.detection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File

/** Stage 5: spelling mistakes, spoken Hebrew, Latin transliteration, emojis, symbols. */
class Stage5HebrewTest {

    companion object {
        private lateinit var classifier: RuleClassifier
        private const val T = RuleClassifier.DEFAULT_THRESHOLD

        @BeforeClass
        @JvmStatic
        fun load() {
            classifier = File("src/main/assets/dictionary_he_en.txt").reader(Charsets.UTF_8)
                .use { RuleClassifier.fromReader(it) }
        }
    }

    private fun flagged(text: String, severity: Severity, category: Category? = null) {
        val d = classifier.classify(text)
        assertEquals("severity for: $text (matched ${d.matchedTerms})", severity, d.severity)
        assertTrue("should alert: $text (${d.confidence})", d.isAlert(T))
        if (category != null) assertTrue("category $category for: $text (${d.categories})", category in d.categories)
    }

    private fun clean(text: String) {
        val d = classifier.classify(text)
        assertEquals("should be clean: $text (matched ${d.matchedTerms})", Severity.NONE, d.severity)
    }

    // ---------- spelling ----------

    @Test fun tetTavMistake() = flagged("אתה מתומתם", Severity.LOW)

    @Test fun kufKafMistake() = flagged("אתה מניאכ", Severity.MEDIUM)

    @Test fun defectiveSpelling_withoutVav() = flagged("אתה מטמטם", Severity.LOW)

    @Test fun defectiveSpelling_withPrefix() = flagged("כולם יודעים שאתה מכער", Severity.MEDIUM)

    // ---------- spoken Hebrew ----------

    @Test fun firstPersonWithYod() {
        flagged("אני ירביץ לך", Severity.HIGH, Category.THREAT)
        flagged("אני יהרוג אותך", Severity.HIGH, Category.THREAT)
    }

    @Test fun pluralThreat() = flagged("אנחנו נשבור לך את הפנים", Severity.HIGH, Category.THREAT)

    @Test fun selfHarmWithYod_isNotThreat() {
        val d = classifier.classify("אני יפגע בעצמי")
        assertTrue(Category.SELF_HARM in d.categories)
        assertTrue(Category.THREAT !in d.categories)
    }

    @Test fun slangPhrases() {
        flagged("סתום את הפה", Severity.LOW)
        flagged("חתיכת אפס", Severity.MEDIUM, Category.HUMILIATION)
        flagged("אף אחד לא סובל אותך", Severity.MEDIUM)
    }

    // ---------- symbols inside words ----------

    @Test fun asteriskInsideWord() = flagged("מט*מטם", Severity.LOW)

    @Test fun dashesInsideWord() = flagged("אי-די-וט", Severity.LOW)

    // ---------- Hebrew in Latin letters ----------

    @Test fun translitInsults() {
        flagged("ata metumtam", Severity.LOW)
        flagged("ya ben zona", Severity.MEDIUM)
        flagged("luzer", Severity.MEDIUM)
    }

    @Test fun translitThreat() {
        flagged("ani aharog otcha", Severity.HIGH, Category.THREAT)
        flagged("ani yarbitz lecha", Severity.HIGH, Category.THREAT)
    }

    @Test fun translitSelfHarm() = flagged("ani rotze lamut", Severity.HIGH, Category.SELF_HARM)

    // ---------- emojis ----------

    @Test fun middleFinger() = flagged("🖕", Severity.LOW, Category.INSULT)

    @Test fun clowns() = flagged("🤡🤡🤡", Severity.LOW, Category.HUMILIATION)

    @Test fun knifeAimedAtSomeone() = flagged("🔪🔪 אותך", Severity.MEDIUM, Category.THREAT)

    @Test fun knifeInTheKitchen() = clean("🔪 חותך עגבניות לסלט")

    // ---------- false positives the new rules must not create ----------

    @Test fun everydaySentences() {
        clean("מי תופש את הכדור")
        clean("הלכתי לקפה עם טל")
        clean("תוריד את הזבל בבקשה")
        clean("אני אוהב אותך")
        clean("שלום, מה שלומך היום?")
        clean("אני יודע איפה המפתחות")
    }

    // ---------- normalizer ----------

    @Test fun normalizerMergesConfusedLetters() =
        assertEquals("מתומתמ", TextNormalizer.normalize("מטומטם"))

    @Test fun skeletonDropsVowelLetters() {
        assertEquals("מתמתמ", TextNormalizer.skeleton("מתומתמ"))
        assertEquals("idiot", TextNormalizer.skeleton("idiot"))
    }

    @Test fun emojiBecomesToken() =
        assertEquals("fingermoji", TextNormalizer.normalize("🖕"))

    @Test fun squeezedRemovesSymbolsInsideWords() =
        assertEquals("מתמתמ", TextNormalizer.normalizeSqueezed("מט*מטם"))
}
