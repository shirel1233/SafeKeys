package app.safekeys.detection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextNormalizerTest {

    @Test fun finalLettersBecomeRegular() =
        assertEquals("כמנפצ", TextNormalizer.normalize("ךםןףץ"))

    @Test fun niqqudAndShinDotRemoved() =
        // שָׁלוֹם
        assertEquals("שלומ", TextNormalizer.normalize("שָׁלוֹם"))

    @Test fun separatorsBecomeSpaces() =
        assertEquals("a b c", TextNormalizer.normalize("a.b-c"))

    @Test fun repeatsCollapsed() =
        assertEquals("זינ", TextNormalizer.normalize("זייייין"))

    @Test fun leetMapped() =
        assertEquals("idiot", TextNormalizer.normalize("1D10T"))

    @Test fun emojisRemoved() =
        // "היי" also has a doubled yod, which collapses to "הי"
        assertEquals("הי", TextNormalizer.normalize("😂היי🤣"))

    @Test fun blankInput() =
        assertTrue(TextNormalizer.normalize("  ...  ").isEmpty())
}

class SoftenSuggestionsTest {

    private fun detection(vararg cats: Category) =
        Detection(Severity.MEDIUM, 0.8f, cats.toSet(), emptyList())

    @Test fun insultGetsThreeSuggestions() =
        assertEquals(3, SoftenSuggestions.forDetection(detection(Category.INSULT)).size)

    @Test fun threatGetsThreeSuggestions() =
        assertEquals(3, SoftenSuggestions.forDetection(detection(Category.THREAT)).size)

    @Test fun selfHarmGetsNoRewrite() =
        assertTrue(SoftenSuggestions.forDetection(detection(Category.SELF_HARM)).isEmpty())
}
