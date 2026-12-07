package app.safekeys.detection

/** Israeli help lines. Buttons only open the dialer (ACTION_DIAL); they never place a call. */
enum class Helpline(val number: String, val title: String, val description: String) {
    CHILD_ONLINE("105", "קו 105",
        "המוקד הלאומי להגנה על ילדים ונוער ברשת: איומים, סחיטה, הטרדה ופגיעה ברשת."),
    ERAN("1201", "ער\"ן 1201",
        "עזרה ראשונה נפשית. אפשר פשוט לדבר עם מישהו שמקשיב."),
    POLICE("100", "משטרה 100",
        "כשיש סכנה מיידית."),
    MDA("101", "מד\"א 101",
        "כשמישהו נפגע פיזית."),
}

/** What the full-screen help shows. [helplines] is ordered: the first one is the main button. */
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

    fun forCategories(categories: Set<Category>, outgoing: Boolean = false): DangerContent = when {
        outgoing && Category.SELF_HARM in categories -> DangerContent(
            title = "אתה לא לבד",
            message = "נראה שעובר עליך משהו קשה. מגיע לך לקבל תמיכה, ואפשר לדבר עם מישהו עכשיו.",
            steps = listOf(
                "אפשר להתקשר לער\"ן 1201 ולדבר עם מישהו שמקשיב, בלי לשפוט.",
                "אפשר לספר למבוגר שאתה סומך עליו מה עובר עליך.",
                "אם אתה בסכנה מיידית, התקשר ל-100 או ל-101.",
            ),
            helplines = listOf(Helpline.ERAN, Helpline.POLICE, Helpline.MDA),
        )

        Category.EXTORTION in categories -> DangerContent(
            title = "מנסים לסחוט אותך",
            message = "סחיטה היא עבירה, וזו לא אשמתך, גם אם שלחת משהו בעבר. " +
                "יש מי שיודע לעזור ולעצור את זה.",
            steps = listOf(
                "לא לשלם ולא לשלוח עוד כלום, גם אם מאיימים.",
                "לא למחוק את השיחה. לצלם מסך ולשמור את פרטי השולח.",
                "להתקשר ל-105. הם מטפלים בדיוק במקרים כאלה.",
            ),
            helplines = listOf(Helpline.CHILD_ONLINE, Helpline.POLICE),
        )

        Category.SEXUAL in categories -> DangerContent(
            title = "בקשה שלא בסדר",
            message = "מישהו מבקש ממך תמונות או מפגש בצורה שלא בסדר. " +
                "זו לא אשמתך, ולא צריך להתמודד עם זה לבד.",
            steps = listOf(
                "לא לשלוח תמונות ולא להיפגש, גם אם מבקשים לשמור את זה בסוד.",
                "לא למחוק את השיחה. לצלם מסך ולשמור את פרטי השולח.",
                "לספר למבוגר שאתה סומך עליו או להתקשר ל-105.",
            ),
            helplines = listOf(Helpline.CHILD_ONLINE, Helpline.POLICE),
        )

        Category.SELF_HARM in categories -> DangerContent(
            title = "הודעה על פגיעה עצמית",
            message = "אם חבר כותב שהוא רוצה לפגוע בעצמו, זה רציני, וחשוב לספר למבוגר כבר עכשיו. " +
                "אם כותבים לך לפגוע בעצמך, זו פגיעה בך, וזו לא אשמתך.",
            steps = listOf(
                "לספר למבוגר שאתה סומך עליו, עכשיו.",
                "ער\"ן 1201 יכולים לעזור גם לך וגם לחבר.",
                "אם מישהו בסכנה מיידית: 100 או 101.",
            ),
            helplines = listOf(Helpline.ERAN, Helpline.CHILD_ONLINE, Helpline.POLICE, Helpline.MDA),
        )

        else -> DangerContent(
            title = "קיבלת איום",
            message = "מגיע לך להרגיש בטוח. איום הוא דבר רציני, ואפשר לקבל עזרה.",
            steps = listOf(
                "אם אתה בסכנה עכשיו, התקשר ל-100.",
                "לא לענות לאיומים. לצלם מסך ולשמור את פרטי השולח.",
                "לספר למבוגר שאתה סומך עליו או להתקשר ל-105.",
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
    fun effectiveThreshold(detection: Detection, userThreshold: Float): Float =
        if (detection.severity == Severity.HIGH) minOf(userThreshold, RuleClassifier.DEFAULT_THRESHOLD)
        else userThreshold
}
