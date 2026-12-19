package app.safekeys.detection

/** Suggested rewrites for a draft, based on the categories detected in it. */
object SoftenSuggestions {

    fun forDetection(detection: Detection): List<String> {
        val categories = detection.categories

        return when {
            // These categories use the keyboard's existing warning or help UI.
            Category.SELF_HARM in categories || Category.SEXUAL in categories -> emptyList()

            Category.THREAT in categories || Category.EXTORTION in categories -> listOf(
                "אני ממש כועסת עכשיו. אני צריכה רגע להירגע.",
                "זה חוצה גבול מבחינתי. אני מעדיפה לעצור את השיחה כאן.",
                "אני מעדיפה שנמשיך לדבר על זה מאוחר יותר.",
            )

            Category.PRESSURE in categories -> listOf(
                "זה חשוב לי, אבל אני יכולה לחכות לתשובה.",
                "אני מעדיפה שנדבר על זה כשיהיה זמן לדבר בנחת.",
                "אפשר לחשוב על זה ולחזור אליי כשנוח?",
            )

            Category.HUMILIATION in categories -> listOf(
                "אני מעדיפה לדבר על מה שקרה בפרטי.",
                "הפריע לי מה שקרה. אני רוצה להסביר את זה בלי להביך אף אחד.",
                "יש לי קושי עם מה שקרה בקבוצה. אפשר לדבר על זה בנחת?",
            )

            Category.INSULT in categories -> listOf(
                "אני לא מסכימה איתך. אפשר לנסות להבין מה קרה?",
                "אני כועסת על מה שקרה ורוצה להסביר למה.",
                "זה פגע בי. אני מעדיפה שנדבר על מה שקרה בלי להעליב.",
            )

            else -> listOf(
                "אני רוצה להסביר מה הפריע לי.",
                "נראה לי שיש פה אי־הבנה. אפשר לדבר על זה?",
                "אני צריכה רגע לחשוב לפני שאני עונה.",
            )
        }
    }
}
