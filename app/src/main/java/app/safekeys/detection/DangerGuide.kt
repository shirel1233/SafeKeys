package app.safekeys.detection

/** Israeli help lines. Buttons only open the dialer (ACTION_DIAL); they never place a call. */
enum class Helpline(val number: String, val callLabel: String, val description: String) {
    CHILD_ONLINE("105", "להתקשר למוקד 105",
        "המוקד הלאומי להגנה על ילדים ונוער ברשת. פתוח בכל שעה."),
    ERAN("1201", "להתקשר לער\"ן 1201",
        "עזרה ראשונה נפשית. אפשר פשוט לדבר עם מישהו שמקשיב."),
    POLICE("100", "להתקשר למשטרה 100",
        "כשיש סכנה מיידית."),
    MDA("101", "להתקשר למד\"א 101",
        "כשמישהו נפגע פיזית."),
}

/**
 * What the full-screen help shows. [helplines] is ordered: the first one is the main button.
 * [message] and every step are one short idea each: they are read under stress.
 */
data class DangerContent(
    val title: String,
    val message: String,
    val steps: List<String>,
    val helplines: List<Helpline>,
)

/**
 * Supportive, non-judgmental content for HIGH severity situations.
 * Priority when several categories match: extortion, sexual, self-harm, threat.
 */
object DangerGuide {

    private const val SAVE_CHAT = "אל תמחקי את השיחה. צלמי מסך."

    fun forCategories(categories: Set<Category>, outgoing: Boolean = false): DangerContent = when {
        outgoing && Category.SELF_HARM in categories -> DangerContent(
            title = "את לא לבד",
            message = "נראה שעובר עלייך משהו קשה. אפשר לדבר עם מישהו עכשיו.",
            steps = listOf(
                "התקשרי לער\"ן 1201. יש שם מי שמקשיב, בלי לשפוט.",
                "ספרי למבוגר שאת סומכת עליו מה עובר עלייך.",
                "אם את בסכנה מיידית, התקשרי ל-100 או ל-101.",
            ),
            helplines = listOf(Helpline.ERAN, Helpline.POLICE, Helpline.MDA),
        )

        Category.EXTORTION in categories -> DangerContent(
            title = "מנסים לסחוט אותך",
            message = "סחיטה היא עבירה, וזו לא אשמתך. יש מי שיעזור לך לעצור את זה.",
            steps = listOf(
                "אל תשלמי ואל תשלחי כלום, גם אם מאיימים.",
                SAVE_CHAT,
                "ספרי למבוגר או התקשרי ל-105.",
            ),
            helplines = listOf(Helpline.CHILD_ONLINE, Helpline.POLICE),
        )

        Category.SEXUAL in categories -> DangerContent(
            title = "ביקשו ממך משהו לא בסדר",
            message = "זו לא אשמתך, ואת לא צריכה להתמודד עם זה לבד.",
            steps = listOf(
                "אל תשלחי תמונות ואל תיפגשי, גם אם אומרים שזה סוד.",
                SAVE_CHAT,
                "ספרי למבוגר או התקשרי ל-105.",
            ),
            helplines = listOf(Helpline.CHILD_ONLINE, Helpline.POLICE),
        )

        Category.SELF_HARM in categories -> DangerContent(
            title = "הודעה על פגיעה עצמית",
            message = "זה רציני, וחשוב לספר למבוגר עכשיו. זו לא אשמתך.",
            steps = listOf(
                "חברה או חבר בסכנה? ספרי למבוגר שאת סומכת עליו, עכשיו.",
                "כתבו לך לפגוע בעצמך? אל תעני. זו פגיעה בך, ומגיעה לך עזרה.",
                "ער\"ן 1201 יכולים לעזור גם לך וגם להם. בסכנה מיידית: 100 או 101.",
            ),
            helplines = listOf(Helpline.ERAN, Helpline.CHILD_ONLINE, Helpline.POLICE, Helpline.MDA),
        )

        else -> DangerContent(
            title = "קיבלת איום",
            message = "מגיע לך להרגיש בטוחה. אפשר לקבל עזרה עכשיו.",
            steps = listOf(
                "אם את בסכנה עכשיו, התקשרי ל-100.",
                "אל תעני למי שמאיים. צלמי מסך ואל תמחקי את השיחה.",
                "ספרי למבוגר או התקשרי ל-105.",
            ),
            helplines = listOf(Helpline.POLICE, Helpline.CHILD_ONLINE),
        )
    }
}

/** When a HIGH alert takes over the screen instead of being a notification / banner. */
object Escalation {
    const val URGENT_CONFIDENCE = 0.8f

    fun isUrgent(detection: Detection): Boolean =
        detection.severity == Severity.HIGH && detection.confidence >= URGENT_CONFIDENCE

    /**
     * The user may raise the threshold to get fewer alerts, but danger (HIGH) is never
     * hidden by it: HIGH always uses at most the default threshold.
     */
    fun effectiveThreshold(detection: Detection, userThreshold: Float): Float = when {
        detection.severity == Severity.HIGH -> minOf(userThreshold, RuleClassifier.DEFAULT_THRESHOLD)
        // The server already decided MEDIUM for scores 0.4 to 0.79. The sensitivity setting only raises the bar.
        detection.fromServer && detection.severity == Severity.MEDIUM ->
            minOf(userThreshold, ServerMerge.MEDIUM_MIN_SCORE)
        else -> userThreshold
    }
}
