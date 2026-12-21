package app.safekeys.detection

import app.safekeys.network.ServerSeverity
import app.safekeys.network.ServerVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerMergeTest {

    private fun verdict(
        severity: ServerSeverity,
        score: Float = 0.5f,
        category: String? = null,
        suggestions: List<String> = emptyList(),
        escalation: Boolean = false,
        emergency: Boolean = false,
        hotlines: List<String> = emptyList(),
    ) = ServerVerdict(severity, score, escalation, category, suggestions, emergency, hotlines)

    private fun local(sev: Severity, vararg cats: Category, conf: Float = 0.6f) =
        Detection(sev, conf, cats.toSet(), listOf("term"))

    @Test fun severityMapping_serverLowIsBenign() {
        assertEquals(Severity.NONE, ServerMerge.serverSeverityToApp(ServerSeverity.LOW))
        assertEquals(Severity.MEDIUM, ServerMerge.serverSeverityToApp(ServerSeverity.MEDIUM))
        assertEquals(Severity.HIGH, ServerMerge.serverSeverityToApp(ServerSeverity.HIGH))
    }

    @Test fun categoryMapping() {
        assertEquals(setOf(Category.INSULT), ServerMerge.categoriesFrom("bullying"))
        assertEquals(setOf(Category.HUMILIATION), ServerMerge.categoriesFrom("shaming"))
        assertEquals(setOf(Category.SEXUAL), ServerMerge.categoriesFrom("grooming"))
        assertEquals(setOf(Category.SEXUAL), ServerMerge.categoriesFrom("Photo_Request"))
        assertEquals(setOf(Category.SELF_HARM), ServerMerge.categoriesFrom("self_harm"))
        assertEquals(setOf(Category.THREAT), ServerMerge.categoriesFrom(" threat "))
        assertEquals(setOf(Category.EXTORTION), ServerMerge.categoriesFrom("extortion"))
    }

    @Test fun unknownCategoriesGiveNothing() {
        for (c in listOf(null, "", "none", "humor", "other", "brand_new_value")) {
            assertTrue("$c", ServerMerge.categoriesFrom(c).isEmpty())
        }
    }

    @Test fun unknownServerCategoryKeepsLocalCategories() {
        val d = ServerMerge.merge(local(Severity.LOW, Category.INSULT), verdict(ServerSeverity.MEDIUM, 0.6f, "weird"))
        assertEquals(setOf(Category.INSULT), d.categories)
    }

    @Test fun localHighIsNeverDowngraded() {
        val high = local(Severity.HIGH, Category.THREAT, conf = 0.95f)
        for (s in ServerSeverity.values()) {
            assertSame(high, ServerMerge.merge(high, verdict(s, 0.1f, "bullying")))
        }
    }

    @Test fun serverLowOnLocalMediumNonSafetyCategory_isNone() {
        val d = ServerMerge.merge(local(Severity.MEDIUM, Category.INSULT), verdict(ServerSeverity.LOW, 0.1f))
        assertEquals(Severity.NONE, d.severity)
        assertTrue(d.fromServer)
        assertFalse(d.isAlert(0.5f))
    }

    @Test fun safetyCategoryKeepsStrongerLocalSeverity() {
        // local MEDIUM with a safety category beats a server LOW
        val d = ServerMerge.merge(local(Severity.MEDIUM, Category.SEXUAL), verdict(ServerSeverity.LOW, 0.1f))
        assertEquals(Severity.MEDIUM, d.severity)
        assertEquals(0.6f, d.confidence, 0.0001f)
    }

    @Test fun serverMediumUsesServerScoreAndSuggestions() {
        val d = ServerMerge.merge(
            local(Severity.LOW, Category.INSULT),
            verdict(ServerSeverity.MEDIUM, 0.55f, "bullying", listOf("א", "ב", "ג"), escalation = true),
        )
        assertEquals(Severity.MEDIUM, d.severity)
        assertEquals(0.55f, d.confidence, 0.0001f)
        assertEquals(listOf("א", "ב", "ג"), d.suggestions)
        assertTrue(d.escalation)
    }

    @Test fun serverHighGetsMinimumScoreAndDefaultHotlines() {
        val d = ServerMerge.merge(local(Severity.LOW), verdict(ServerSeverity.HIGH, 0.5f, "threat", emergency = true))
        assertEquals(Severity.HIGH, d.severity)
        assertTrue(d.confidence >= ServerMerge.HIGH_MIN_SCORE)
        assertEquals(ServerMerge.DEFAULT_HOTLINES, d.hotlines)
        assertTrue(d.emergency)
        assertTrue(d.suggestions.isEmpty())
    }

    @Test fun serverHotlinesKeptWhenPresent() {
        val d = ServerMerge.merge(local(Severity.NONE), verdict(ServerSeverity.HIGH, 0.9f, hotlines = listOf("105")))
        assertEquals(listOf("105"), d.hotlines)
    }

    @Test fun suggestionsAreFilledToThreeAndNeverBlank() {
        val s = ServerMerge.suggestionsFor(listOf("  ", "רק אחת"), setOf(Category.INSULT))
        assertEquals(3, s.size)
        assertEquals("רק אחת", s[0])
        assertTrue(s.all { it.isNotBlank() })
        assertEquals(s.size, s.toSet().size)
    }

    @Test fun suggestionsCappedAtThree() {
        val s = ServerMerge.suggestionsFor(listOf("1", "2", "3", "4"), emptySet())
        assertEquals(listOf("1", "2", "3"), s)
    }
}
