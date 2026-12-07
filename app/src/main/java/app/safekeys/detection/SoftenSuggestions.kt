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
                "אני מאוד כועס עכשיו, אני צריך זמן להירגע ואחזור לזה",
                "זה מעבר לגבול שלי, אני רוצה להפסיק את השיחה הזו",
                "אני רוצה שנדבר על זה כשנהיה רגועים יותר",
            )

            else -> listOf(
                "אני לא מסכים איתך, בוא ננסה להבין מה קרה",
                "זה פגע בי, אשמח שנדבר על זה בנחת",
                "אפשר לנסח את זה אחרת? אני רוצה שנדבר יפה",
            )
        }
    }
}
