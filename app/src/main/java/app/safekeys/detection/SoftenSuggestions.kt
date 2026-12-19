
package app.safekeys.detection

/**
 * Softer phrasings offered before sending a message the engine flagged.
 * The user always decides: these are only suggestions, sending is never blocked.
 */
object SoftenSuggestions {

    fun forDetection(detection: Detection): List<String> {
        val cats = detection.categories

        return when {
            // Self-harm: no rewrite is offered; the UI shows help lines instead.
            // Sexual content: there is no "softer" version to suggest.
            Category.SELF_HARM in cats || Category.SEXUAL in cats -> emptyList()

            Category.THREAT in cats || Category.EXTORTION in cats -> listOf(
                "אני ממש כועסת עכשיו. אני צריכה רגע להירגע ואחזור לזה אחר כך.",
                "זה חוצה גבול מבחינתי. אני מעדיפה לעצור את השיחה כאן.",
                "אני מעדיפה שנדבר על זה כשיהיה לנו קל יותר לדבר בנחת.",
            )

            else -> listOf(
                "אני לא מסכימה איתך. אפשר לנסות להבין מה קרה?",
                "זה פגע בי. אשמח שנדבר על זה בנחת.",
                "אני מעדיפה שנדבר על מה שמפריע לנו בלי להעליב.",
            )
        }
    }
}
