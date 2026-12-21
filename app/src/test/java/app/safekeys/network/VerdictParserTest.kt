package app.safekeys.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VerdictParserTest {

    private fun body(
        severity: String = "\"MEDIUM\"",
        score: String = "0.6",
        extra: String = "",
    ) = """{"severity":$severity,"risk_score":$score,"escalation":true,"threat_category":"Bullying",
        "suggested_responses":[" a ","","b","b","c","d"],"emergency":false,"hotlines":["105","999"," 100 "]$extra}"""

    @Test fun validBody() {
        val v = VerdictParser.parseAnalyze(body())!!
        assertEquals(ServerSeverity.MEDIUM, v.severity)
        assertEquals(0.6f, v.riskScore, 0.0001f)
        assertTrue(v.escalation)
        assertEquals("bullying", v.threatCategory)
        assertEquals(listOf("a", "b", "c"), v.suggestedResponses)
        assertEquals(listOf("105", "100"), v.hotlines)
    }

    @Test fun severityIsCaseInsensitive() {
        assertEquals(ServerSeverity.HIGH, VerdictParser.parseAnalyze(body(severity = "\"high\""))!!.severity)
    }

    @Test fun unknownSeverityRejected() {
        assertNull(VerdictParser.parseAnalyze(body(severity = "\"CRITICAL\"")))
        assertNull(VerdictParser.parseAnalyze(body(severity = "null")))
    }

    @Test fun outOfRangeOrMissingScoreRejected() {
        assertNull(VerdictParser.parseAnalyze(body(score = "1.5")))
        assertNull(VerdictParser.parseAnalyze(body(score = "-0.1")))
        assertNull(VerdictParser.parseAnalyze("""{"severity":"LOW"}"""))
    }

    @Test fun garbageRejected() {
        assertNull(VerdictParser.parseAnalyze("not json"))
        assertNull(VerdictParser.parseAnalyze(""))
        assertNull(VerdictParser.parseAnalyze("[]"))
    }

    @Test fun unknownFieldsIgnoredAndMissingOptionalsDefault() {
        val v = VerdictParser.parseAnalyze("""{"severity":"LOW","risk_score":0.1,"future":{"x":1}}""")!!
        assertEquals(emptyList<String>(), v.suggestedResponses)
        assertEquals(false, v.emergency)
        assertNull(v.threatCategory)
    }

    @Test fun overlongSuggestionDropped() {
        val long = "x".repeat(400)
        val v = VerdictParser.parseAnalyze("""{"severity":"MEDIUM","risk_score":0.5,"suggested_responses":["$long","ok"]}""")!!
        assertEquals(listOf("ok"), v.suggestedResponses)
    }

    @Test fun resetParsing() {
        assertEquals(3, VerdictParser.parseReset("""{"cleared":3}"""))
        assertNull(VerdictParser.parseReset("""{"cleared":-1}"""))
        assertNull(VerdictParser.parseReset("""{}"""))
        assertNull(VerdictParser.parseReset("nope"))
        assertNotNull(VerdictParser.parseReset("""{"cleared":0}"""))
    }
}
