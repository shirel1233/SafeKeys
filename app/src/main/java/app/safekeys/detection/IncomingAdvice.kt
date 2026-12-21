package app.safekeys.detection

/** Kind of suggested reply to an incoming message. */
enum class ReplyKind { POLITE, FIRM, SUPPORTIVE, IGNORE }

/** [text] is null for IGNORE: not answering is a legitimate choice. */
data class ReplyOption(val kind: ReplyKind, val title: String, val text: String?)

data class IncomingAdvice(
    val headline: String,
    val replies: List<ReplyOption>,
    val tips: List<String>,
)

/**
 * Supportive, non-preachy advice for an incoming message that was flagged.
 * Replies are short, respectful and do not escalate. The user always decides.
 */
object IncomingAdvisor {

    private val IGNORE = ReplyOption(
        ReplyKind.IGNORE,
        "להתעלם",
        null,
    )

    fun forDetection(detection: Detection): IncomingAdvice {
        val cats = detection.categories
        return when {
            Category.EXTORTION in cats -> IncomingAdvice(
                headline = "מישהו מנסה ללחוץ עלייך או לסחוט אותך. זו לא אשמתך, ויש מי שיכולה לעזור.",
                replies = listOf(
                    IGNORE,
                    ReplyOption(ReplyKind.FIRM, "תשובה תחומה",
                        "אני לא אשלח כלום ולא אמשיך את השיחה הזו."),
                ),
                tips = listOf(
                    "לא לשלוח תמונות, כסף או קודים, גם אם מאיימים.",
                    "לא למחוק את השיחה. לצלם מסך ולשמור את פרטי השולח.",
                    "לספר למבוגר שאת סומכת עליו או להתקשר ל-105.",
                ),
            )

            Category.SEXUAL in cats -> IncomingAdvice(
                headline = "מישהו מבקש ממך תמונות או מפגש בצורה שלא בסדר. זו לא אשמתך.",
                replies = listOf(
                    IGNORE,
                    ReplyOption(ReplyKind.FIRM, "תשובה תחומה",
                        "אני לא שולחת תמונות ולא נפגשת. אל תפנה אליי יותר."),
                ),
                tips = listOf(
                    "לא לשלוח תמונות ולא להיפגש, גם אם מבטיחים שזה סוד.",
                    "לא למחוק את השיחה. לצלם מסך ולשמור את פרטי השולח.",
                    "לספר למבוגר שאת סומכת עליו או להתקשר ל-105.",
                ),
            )

            Category.THREAT in cats -> IncomingAdvice(
                headline = "ההודעה הזו כוללת איום. מגיע לך להרגיש בטוחה.",
                replies = listOf(
                    IGNORE,
                    ReplyOption(ReplyKind.FIRM, "תשובה תחומה",
                        "אני לא מוכנה לקבל איומים. אני מפסיקה את השיחה."),
                ),
                tips = listOf(
                    "עדיף לא להתווכח עם מי שמאיים.",
                    "לצלם מסך ולשמור את פרטי השולח.",
                    "לספר למבוגר. בסכנה מיידית: 100.",
                ),
            )

            Category.SELF_HARM in cats -> IncomingAdvice(
                headline = "ההודעה מדברת על פגיעה עצמית. אם מישהו בסכנה, אפשר לקבל עזרה עכשיו.",
                replies = listOf(
                    ReplyOption(ReplyKind.SUPPORTIVE, "תשובה תומכת",
                        "אני פה בשבילך. רוצה לדבר? אפשר גם להתקשר לער\"ן 1201, הם זמינים תמיד."),
                    ReplyOption(ReplyKind.FIRM, "אם כותבים לך לפגוע בעצמך",
                        "זה לא בסדר להגיד לי דבר כזה. אני מפסיקה את השיחה."),
                    IGNORE,
                ),
                tips = listOf(
                    "אם חברה או חבר כותבים שהם רוצים לפגוע בעצמם, ספרי למבוגר כבר עכשיו.",
                    "ער\"ן 1201 למצוקה רגשית. בסכנה מיידית: 100.",
                ),
            )

            detection.severity == Severity.MEDIUM -> IncomingAdvice(
                headline = "נראה שפוגעים בך. את לא לבד, ומגיע לך שידברו אלייך בכבוד.",
                replies = standardReplies(),
                tips = listOf(
                    "אם זה חוזר על עצמו, כדאי לשמור ראיות ולספר למבוגר.",
                    "אפשר לחסום את השולח בכל רגע.",
                ),
            )

            else -> IncomingAdvice(
                headline = "קיבלת הודעה לא נעימה. זה לא בסדר שמדברים אלייך ככה.",
                replies = standardReplies(),
                tips = listOf("אפשר לענות, להתעלם או לחסום. ההחלטה שלך."),
            )
        }
    }

    private fun standardReplies() = listOf(
        ReplyOption(ReplyKind.POLITE, "תשובה נימוסית",
            "לא נעים לי ממה שכתבת. אשמח שנדבר בכבוד."),
        ReplyOption(ReplyKind.FIRM, "תשובה תחומה",
            "אני לא מוכנה שידברו אליי ככה. אם זה ימשיך, אחסום."),
        IGNORE,
    )
}
