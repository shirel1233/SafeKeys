package app.safekeys.settings

/**
 * The Hebrew privacy wording about the server, in one place so a unit test can guard it.
 * Rules: say that the text goes to the SafeKeys server AND to OpenAI, and that the server holds it in temporary
 * memory. Never claim "anonymous" or "not stored".
 */
object PrivacyTexts {
    /** Consent page "what stays and what is sent", server paragraph. */
    const val SERVER_SENDING =
        "אם הפעלת שליחה לשרת (בעמוד האחרון), הודעות נכנסות והטיוטות שאת כותבת במקלדת SafeKeys מאפליקציות שבחרת " +
            "נשלחות לשרת SafeKeys לניתוח מדויק יותר. " +
            "השרת מעביר את הטקסט ל-OpenAI, שירות בינה מלאכותית חיצוני, שמנתח אותו. " +
            "לפני השליחה מוסרים מהטקסט מספרי טלפון, כתובות דוא״ל, קישורים, כתובות רחוב, מספרי זהות ומזהים (@). " +
            "שמות של אנשים לא מוסרים, ולכן הטקסט שנשלח עלול עדיין לכלול פרטים אישיים."

    const val SERVER_RETENTION =
        "השרת מחזיק את הטקסט בזיכרון זמני: עד 10 הודעות אחרונות לכל שיחה, ועד 15 דקות. " +
            "הוא לא נכתב לדיסק או למסד נתונים בשרת שלנו. " +
            "ל-OpenAI יש מדיניות פרטיות ושמירה משלה, שאנחנו לא שולטים בה."

    /** Last consent page. */
    val SERVER_PAGE = listOf(
        "ברירת המחדל: לא נשלח שום דבר לשרת, והכל נבדק במכשיר.",
        "אם תאשרי, הודעות נכנסות וטיוטות מהמקלדת מאפליקציות שבחרת ישלחו לשרת SafeKeys ומשם ל-OpenAI לניתוח, אחרי הסרת פרטים מזהים. " +
            "השרת מחזיק אותן בזיכרון זמני (עד 10 הודעות לשיחה, עד 15 דקות). שיחה מדויקת יותר כששכבת המסך פעילה.",
        "לא נשלחים: שיחות מושתקות, הודעות בזמן מצב פרטי, והודעות מאפליקציות שלא בחרת.",
        "אפשר לכבות בכל זמן בהגדרות. כיבוי עוצר את השליחה מיד ומבקש מהשרת למחוק את השיחות מהזיכרון.",
    )

    /** Settings switch subtitle. */
    const val SETTINGS_SWITCH =
        "הודעות נכנסות וטיוטות מהמקלדת (אחרי הסרת פרטים מזהים). הטקסט נשלח לשרת SafeKeys ול-OpenAI, " +
            "והשרת מחזיק אותו בזיכרון זמני. אפשר לכבות בכל זמן."

    /** Settings privacy section. */
    const val SETTINGS_PRIVACY =
        "הבדיקה הבסיסית נעשית במכשיר ולא שומרת את הטקסט בו. אם הפעלת שליחה לשרת, הודעות נכנסות וטיוטות מהמקלדת נשלחות " +
            "לשרת SafeKeys ול-OpenAI, והשרת מחזיק אותן בזיכרון זמני. בלי הפעלת השליחה לא נשלח כלום."

    /** Accessibility service description. */
    const val ACCESSIBILITY_SERVER =
        "שליחה לשרת לניתוח כבויה עד שתאשרי אותה. כשהיא פעילה, הודעות נכנסות וטיוטות מהמקלדת נשלחות לשרת SafeKeys ול-OpenAI " +
            "אחרי הסרת פרטים מזהים, והשרת מחזיק אותן בזיכרון זמני."

    val ALL: List<String> =
        listOf(SERVER_SENDING, SERVER_RETENTION, SETTINGS_SWITCH, SETTINGS_PRIVACY, ACCESSIBILITY_SERVER) + SERVER_PAGE
}