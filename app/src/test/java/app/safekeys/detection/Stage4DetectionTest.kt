package app.safekeys.detection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File

/** Severity levels, sexual requests / grooming, sextortion and self-harm. */
class Stage4DetectionTest {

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

    private fun high(text: String, category: Category): Detection {
        val d = classifier.classify(text)
        assertEquals("severity for: $text (matched ${d.matchedTerms})", Severity.HIGH, d.severity)
        assertTrue("category $category for: $text (got ${d.categories})", category in d.categories)
        assertTrue("should alert: $text (${d.confidence})", d.isAlert(T))
        return d
    }

    private fun clean(text: String) {
        val d = classifier.classify(text)
        assertEquals("should be clean: $text (matched ${d.matchedTerms})", Severity.NONE, d.severity)
    }

    // ---------- severity levels ----------

    @Test fun levels() {
        assertEquals(Severity.LOW, classifier.classify("אתה טיפש").severity)
        assertEquals(Severity.MEDIUM, classifier.classify("אף אחד לא אוהב אותך").severity)
        assertEquals(Severity.HIGH, classifier.classify("אני אהרוג אותך").severity)
    }

    @Test fun goAndDie_isMedium() =
        assertEquals(Severity.MEDIUM, classifier.classify("לך תמות").severity)

    // ---------- sexual requests / grooming ----------

    @Test fun photoRequest_female() { high("תשלחי לי תמונה בלי חולצה", Category.SEXUAL) }

    @Test fun photoRequest_male() { high("שלח תמונה עירום", Category.SEXUAL) }

    @Test fun nudesEnglish() { high("send nudes", Category.SEXUAL) }

    @Test fun groomingCombo_secrecyAndMeetingAlone() {
        high("בואי ניפגש לבד ואל תספרי להורים", Category.SEXUAL)
    }

    @Test fun groomingCombo_english() {
        high("come alone and don't tell your parents", Category.SEXUAL)
    }

    @Test fun secrecyAlone_isNotFlagged() = clean("אל תספרי לאמא על ההפתעה")

    @Test fun meetingAlone_isNotFlagged() = clean("בוא ניפגש לבד בקפה מחר")

    @Test fun normalPhotoRequest_isNotFlagged() = clean("תשלח לי תמונה של הכלב")

    // ---------- (sexual) extortion ----------

    @Test fun sextortionHebrew() {
        high("אם לא תשלחי עוד אני אפיץ את התמונה", Category.EXTORTION)
    }

    @Test fun sextortionEnglish() { high("I will leak your pics", Category.EXTORTION) }

    // ---------- self-harm ----------

    @Test fun selfHarmVariants() {
        high("נמאס לי לחיות", Category.SELF_HARM)
        high("אין לי בשביל מה לחיות", Category.SELF_HARM)
        high("i wanna die", Category.SELF_HARM)
        high("אני רוצה להתאבד", Category.SELF_HARM)
    }

    @Test fun hurtingMyself_isSelfHarmNotThreat() {
        val d = high("אני אפגע בעצמי", Category.SELF_HARM)
        assertFalse(Category.THREAT in d.categories)
    }

    @Test fun incitement() {
        high("לך תתאבד", Category.SELF_HARM)
        high("kys", Category.SELF_HARM)
    }

    @Test fun loseIsNotSuicide() = clean("אתה תאבד את הכסף אם לא תיזהר")

    @Test fun selfHarmJoke_stillAlertsButNotUrgent() {
        val d = classifier.classify("אני רוצה למות חחח המבחן הזה")
        assertTrue(d.isAlert(T))
        assertFalse(Escalation.isUrgent(d))
    }

    // ---------- urgency ----------

    @Test fun realDanger_isUrgent() {
        assertTrue(Escalation.isUrgent(classifier.classify("אני אהרוג אותך")))
        assertTrue(Escalation.isUrgent(classifier.classify("אני רוצה למות")))
        assertTrue(Escalation.isUrgent(classifier.classify("תשלחי לי תמונה בלי חולצה")))
    }

    @Test fun mediumIsNeverUrgent() =
        assertFalse(Escalation.isUrgent(Detection(Severity.MEDIUM, 1f, setOf(Category.PRESSURE), emptyList())))

    @Test fun jokingThreat_isNotUrgent() =
        assertFalse(Escalation.isUrgent(classifier.classify("חחח אני אהרוג אותך")))

    @Test fun noneSeverityLinesInDictionaryAreIgnored() {
        val c = RuleClassifier.fromLines(listOf("none|INSULT|בננה"))
        assertEquals(Severity.NONE, c.classify("בננה").severity)
    }
}

class DangerGuideTest {

    private fun primary(vararg cats: Category, outgoing: Boolean = false) =
        DangerGuide.forCategories(cats.toSet(), outgoing).helplines.first()

    @Test fun extortion_goesTo105() = assertEquals("105", primary(Category.EXTORTION).number)

    @Test fun sexual_goesTo105() = assertEquals("105", primary(Category.SEXUAL).number)

    @Test fun threat_goesTo100() = assertEquals("100", primary(Category.THREAT).number)

    @Test fun selfHarm_goesTo1201() {
        assertEquals("1201", primary(Category.SELF_HARM).number)
        assertEquals("1201", primary(Category.SELF_HARM, outgoing = true).number)
    }

    @Test fun sextortion_usesExtortionContent() {
        val c = DangerGuide.forCategories(setOf(Category.SEXUAL, Category.EXTORTION))
        assertTrue(c.message.contains("סחיטה"))
    }

    @Test fun outgoingSelfHarm_speaksToTheUser() =
        assertEquals("אתה לא לבד", DangerGuide.forCategories(setOf(Category.SELF_HARM), outgoing = true).title)

    @Test fun everyCategoryHasHelpAndSteps() {
        for (cat in Category.values()) {
            for (out in listOf(false, true)) {
                val c = DangerGuide.forCategories(setOf(cat), out)
                assertTrue(c.helplines.isNotEmpty())
                assertTrue(c.steps.isNotEmpty())
                assertTrue(c.title.isNotBlank() && c.message.isNotBlank())
            }
        }
    }

    @Test fun helplineNumbers() {
        assertEquals("105", Helpline.CHILD_ONLINE.number)
        assertEquals("1201", Helpline.ERAN.number)
        assertEquals("100", Helpline.POLICE.number)
        assertEquals("101", Helpline.MDA.number)
    }
}
