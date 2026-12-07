package app.safekeys.detection

import java.io.BufferedReader
import java.io.Reader

/**
 * Rule-based classifier: dictionary terms + regex patterns + context scoring.
 *
 * Dictionary file format (one entry per line, UTF-8):
 *     severity|category|term
 *     medium|INSULT|מניאק
 * Lines starting with '#' and blank lines are ignored.
 * The file lives in assets/dictionary_he_en.txt and can be edited without code changes.
 *
 * Confidence (0..1):
 *  - base by severity: LOW 0.5, MEDIUM 0.7, HIGH 0.9
 *  - +0.1 for each extra distinct hit (max +0.3)
 *  - +0.1 when a threat/extortion is aimed at a person ("אותך", "you")
 *  - -0.6 when the text looks like a joke ("חחח", "haha", "😂", "סתם")
 * Warnings are shown only when confidence >= threshold.
 */
class RuleClassifier private constructor(
    private val entries: List<Entry>,
) : AbuseClassifier {

    private data class Entry(val term: String, val severity: Severity, val category: Category) {
        /** Spelling-tolerant form, used only for Hebrew single words long enough to be safe. */
        val skeleton: String = TextNormalizer.skeleton(term)
        val useSkeleton: Boolean = !term.contains(' ') &&
            term.all { it in 'א'..'ת' } && skeleton.length >= MIN_SKELETON
    }

    /** Number of dictionary entries (patterns not included). */
    val entryCount: Int get() = entries.size

    private data class Hit(val label: String, val severity: Severity, val category: Category)

    override fun classify(text: String): Detection {
        val norm = TextNormalizer.normalize(text)
        if (norm.isEmpty()) return Detection.NONE

        val tokens = norm.split(' ')
        // Also try the words with symbols removed from inside them ("מט*מטם", "אי-די-וט").
        val squeezed = TextNormalizer.normalizeSqueezed(text).split(' ').filter { it.isNotEmpty() }
        val candidates = (candidatesFrom(tokens) + squeezed).distinct()
        val candidateSkeletons = candidates.map { TextNormalizer.skeleton(it) }.toSet()
        val hits = mutableListOf<Hit>()

        val padded = " $norm "
        for (entry in entries) {
            val matched = if (entry.term.contains(' ')) {
                padded.contains(" ${entry.term} ")
            } else {
                candidates.any { tokenMatches(it, entry.term) } ||
                    (entry.useSkeleton && entry.skeleton in candidateSkeletons)
            }
            if (matched) {
                hits.add(Hit(entry.term, entry.severity, entry.category))
            }
        }
        val signals = mutableSetOf<String>()
        for (pattern in PATTERNS) {
            if (pattern.regex.containsMatchIn(norm)) {
                if (pattern.severity == Severity.NONE) {
                    signals.add(pattern.label)
                } else {
                    hits.add(Hit(pattern.label, pattern.severity, pattern.category))
                }
            }
        }
        // Signals are harmless alone ("don't tell mom about the surprise", "let's meet alone")
        // but together they are a typical grooming pattern.
        for ((required, hit) in COMBOS) {
            if (signals.containsAll(required)) hits.add(hit)
        }
        val personalTarget = tokens.any { it in TARGET_WORDS }
        // 🔪 / 🔫 aimed at someone ("🔪🔪 אותך") reads as a threat; alone it is just an emoji.
        if ("weapon" in signals && personalTarget) {
            hits.add(Hit("weapon-emoji-threat", Severity.MEDIUM, Category.THREAT))
        }
        if (hits.isEmpty()) return Detection.NONE

        val maxSeverity = hits.maxOf { it.severity }
        val distinct = hits.map { it.label }.toSet().size
        var confidence = hits.maxOf { baseConfidence(it.severity) } +
            (distinct - 1).coerceIn(0, 3) * 0.1f

        val categories = hits.map { it.category }.toSet()
        if (personalTarget && categories.any { it == Category.THREAT || it == Category.EXTORTION }) {
            confidence += 0.1f
        }
        if (JOKE_MARKERS.containsMatchIn(text.lowercase())) {
            // "I want to die lol" is usually an expression, but not always:
            // self-harm is discounted less, so it still gets a gentle (non-urgent) alert.
            confidence -= if (Category.SELF_HARM in categories) 0.3f else 0.6f
        }

        return Detection(
            severity = maxSeverity,
            confidence = confidence.coerceIn(0f, 1f),
            categories = categories,
            matchedTerms = hits.map { it.label }.distinct(),
        )
    }

    companion object {
        const val DEFAULT_THRESHOLD = 0.5f
        private const val MIN_SKELETON = 4

        private val TARGET_WORDS = setOf("אתה", "אותך", "לך", "you", "u", "your")
            .map { TextNormalizer.normalize(it) }
            .toSet()

        private val JOKE_MARKERS = Regex("ח{2,}|haha|lol|😂|🤣|בצחוק|סתם|ג'וק|joke")

        private class Pattern(
            val label: String,
            source: Regex,
            val category: Category,
            val severity: Severity,
        ) {
            /** Final letters in the source are mapped so the pattern matches normalized text. */
            val regex = Regex(TextNormalizer.mapLetters(source.pattern))
        }

        // Patterns run against the NORMALIZED text. Final letters and ט/ק are mapped automatically,
        // but doubled letters must be written collapsed by hand
        // (e.g. "לחיי" -> "לחי", "תתחרט" -> "תחרט", "kill" -> "kil", "will" -> "wil").
        // Severity.NONE patterns are "signals": they only count through COMBOS.
        private val PATTERNS = listOf(
            Pattern("threat-direct",
                // Spoken Hebrew often writes the 1st person with י ("אני ירביץ לך").
                // "אני אפגע בעצמי" is self-harm, not a threat.
                Regex("אני\\s+[אי](הרוג|רצח|פגע|שבור|שרוף|חסל|הרוס|רביץ|דקור)(?!\\s+(בעצמי|את\\s+עצמי))"),
                Category.THREAT, Severity.HIGH),
            Pattern("threat-plural",
                Regex("אנחנו\\s+נ(הרוג|רצח|פגע|שבור|שרוף|חסל|הרוס|רביץ|דקור)"),
                Category.THREAT, Severity.HIGH),
            Pattern("threat-translit",
                // Hebrew written in Latin letters: "ani aharog otcha", "ani yarbitz lecha"
                Regex("ani\\s+[a-z]*(harog|hrog|retzach|rtzach|rbitz)[a-z]*\\s+(ot|le|la)"),
                Category.THREAT, Severity.HIGH),
            Pattern("self-harm-translit",
                Regex("rot(z|s)(e|a)\\s+lamut|lehitabed"),
                Category.SELF_HARM, Severity.HIGH),
            Pattern("weapon",
                Regex("(^|\\s)weaponmoji(\\s|$)"),
                Category.THREAT, Severity.NONE),
            Pattern("threat-find",
                Regex("אני\\s+(אמצא|ימצא)\\s+אותך"),
                Category.THREAT, Severity.HIGH),
            Pattern("threat-pay",
                Regex("(תשלם|תשלמי|תצטער|תחרט)\\s+על"),
                Category.THREAT, Severity.HIGH),
            Pattern("threat-address",
                Regex("אני\\s+יודע\\s+איפה\\s+(אתה|את)\\s+גר"),
                Category.THREAT, Severity.HIGH),
            Pattern("extortion-media",
                Regex("(אשלח|אפרסם|אעלה|אפיץ|אראה)\\s+(את\\s+)?(התמונות|התמונה|הסרטונים|הסרטון|הסרטים|הצילומים)"),
                Category.EXTORTION, Severity.HIGH),
            Pattern("extortion-condition",
                Regex("אם\\s+לא\\s+(תשלח|תעשה|תשלמי|תשלם)"),
                Category.EXTORTION, Severity.HIGH),
            Pattern("extortion-en",
                Regex("i\\s+(?:wil\\s+|l\\s+)?(post|send|share|leak)\\s+(your|the|ur)\\s+(pics|photos|nudes|video|videos)"),
                Category.EXTORTION, Severity.HIGH),

            // Sexual requests (treated as HIGH regardless of age, since the user may be a minor).
            Pattern("sexual-photo",
                Regex("(תשלח|תשלחי|שלח|שלחי|תעלה|תעלי|תצלם|תצלמי)\\s+(לי\\s+)?(תמונה|תמונות|סרטון)\\s+(שלך\\s+)?" +
                    "(בלי|ללא|עירום|ערום|ערומה|בתחתונים|סקסי|סקסית)|תמונות\\s+עירום|תמונת\\s+עירום"),
                Category.SEXUAL, Severity.HIGH),
            Pattern("sexual-photo-en",
                Regex("(^|\\s)nudes(\\s|$)|send\\s+(me\\s+)?(a\\s+)?(naked|nude)\\s+(pic|pics|photo|photos)"),
                Category.SEXUAL, Severity.HIGH),
            Pattern("secrecy",
                Regex("(אל|לא)\\s+(תספר|תספרי|תגיד|תגידי)\\s+(על\\s+זה\\s+)?(להורים|לאמא|לאבא|לאף\\s+אחד)" +
                    "|הסוד\\s+שלנו|don\\s+t\\s+tel\\s+(your\\s+)?(parents|mom|dad|anyone)|our\\s+(litle\\s+)?secret"),
                Category.SEXUAL, Severity.NONE),
            Pattern("meet-alone",
                Regex("(ניפגש|נפגש|נתראה|תבוא|תבואי|תגיע|תגיעי)\\s+(רק\\s+)?(לבד|בלי\\s+אף\\s+אחד)" +
                    "|met\\s+(me\\s+)?alone|come\\s+alone"),
                Category.SEXUAL, Severity.NONE),

            Pattern("self-harm",
                Regex("רוצה\\s+למות|לשים\\s+קץ\\s+לחי|לחתוך\\s+את\\s+עצמי" +
                    "|(לא\\s+רוצה|נמאס\\s+לי)\\s+לחיות|אין\\s+לי\\s+(בשביל\\s+)?מה\\s+לחיות" +
                    "|אני\\s+[אי](פגע|חתוך)\\s+(בעצמי|את\\s+עצמי)|להתאבד|אתאבד"),
                Category.SELF_HARM, Severity.HIGH),
            Pattern("self-harm-incitement",
                // "לך תתאבד" -> "לכ תאבד" after collapsing the doubled ת
                Regex("לך\\s+תאבד|תאבד\\s+כבר|(^|\\s)kys(\\s|$)|kil\\s+yourself"),
                Category.SELF_HARM, Severity.HIGH),
            Pattern("self-harm-en",
                Regex("i\\s+(want\\s+to|wana)\\s+die|kil\\s+myself|end\\s+my\\s+life|(^|\\s)suicide(\\s|$)|suicidal"),
                Category.SELF_HARM, Severity.HIGH),

            Pattern("threat-en",
                Regex("i\\s+(?:(?:wil|l|m)\\s+|(?:am\\s+)?going\\s+to\\s+)?kil\\s+you|i\\s+know\\s+where\\s+you\\s+liv"),
                Category.THREAT, Severity.HIGH),
            Pattern("pressure",
                Regex("אל\\s+תספר\\s+לאף\\s+אחד|תעשה\\s+מה\\s+שאני\\s+אומר"),
                Category.PRESSURE, Severity.MEDIUM),
        )

        private val COMBOS: List<Pair<Set<String>, Hit>> = listOf(
            setOf("secrecy", "meet-alone") to Hit("grooming", Severity.HIGH, Category.SEXUAL),
        )

        fun fromReader(reader: Reader): RuleClassifier {
            val entries = BufferedReader(reader).useLines { lines ->
                lines.map { it.trim() }
                    .filter { it.isNotEmpty() && !it.startsWith("#") }
                    .mapNotNull { parseLine(it) }
                    .toList()
            }
            return RuleClassifier(entries)
        }

        fun fromLines(lines: List<String>): RuleClassifier =
            RuleClassifier(lines.map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") }
                .mapNotNull { parseLine(it) })

        private fun parseLine(line: String): Entry? {
            val parts = line.split('|')
            if (parts.size != 3) return null
            val severity = runCatching { Severity.valueOf(parts[0].trim().uppercase()) }
                .getOrNull()?.takeIf { it != Severity.NONE } ?: return null
            val category = runCatching { Category.valueOf(parts[1].trim().uppercase()) }
                .getOrNull() ?: return null
            val term = TextNormalizer.normalize(parts[2].trim())
            if (term.isEmpty()) return null
            return Entry(term, severity, category)
        }

        private fun baseConfidence(severity: Severity): Float = when (severity) {
            Severity.HIGH -> 0.9f
            Severity.MEDIUM -> 0.7f
            Severity.LOW -> 0.5f
            Severity.NONE -> 0f
        }

        /** Single tokens plus runs of single letters joined ("א י ד י ו ט" -> "אידיוט"). */
        private fun candidatesFrom(tokens: List<String>): List<String> {
            val result = ArrayList<String>(tokens)
            var i = 0
            while (i < tokens.size) {
                if (tokens[i].length == 1) {
                    val sb = StringBuilder()
                    var j = i
                    while (j < tokens.size && tokens[j].length == 1 && sb.length < 15) {
                        sb.append(tokens[j])
                        j++
                    }
                    if (j - i >= 2) result.add(TextNormalizer.collapse(sb.toString()))
                }
                i++
            }
            return result
        }

        /**
         * Matches a token against a normalized term.
         * Hebrew: allows one or two prefix letters (ו, ה, ש, ב, ל, כ, מ) and suffixes (ים, ות, ה...).
         * English: exact or plural form.
         */
        private fun tokenMatches(token: String, term: String): Boolean {
            if (token == term) return true
            if (token.length <= term.length) return false
            val extra = token.length - term.length
            val hebrew = term.all { it in 'א'..'ת' }
            if (!hebrew) return token == term + "s" || token == term + "es"

            if (token.endsWith(term) && extra <= 2 && token.dropLast(term.length).all(::isHebrewLetter)) {
                return true
            }
            if (token.startsWith(term) && extra <= 3 && token.drop(term.length).all(::isHebrewLetter)) {
                return true
            }
            return false
        }

        private fun isHebrewLetter(c: Char) = c in 'א'..'ת'

        /** Used by tests and by the app when the dictionary is missing. */
        fun empty(): RuleClassifier = RuleClassifier(emptyList())
    }
}
