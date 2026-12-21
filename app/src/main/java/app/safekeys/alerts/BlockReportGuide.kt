package app.safekeys.alerts

/** Short, app-specific instructions for blocking and reporting a sender. */
object BlockReportGuide {
    fun forPackage(packageName: String): String = when {
        packageName.startsWith("com.whatsapp") ->
            "בשיחה: לחצי על השם למעלה, גללי למטה ובחרי \"חסימה\" או \"דיווח\"."
        packageName.startsWith("org.telegram") ->
            "בשיחה: לחצי על ⋮ למעלה ובחרי \"חסימת משתמש\" או \"דיווח\"."
        packageName == "com.instagram.android" ->
            "בפרופיל של השולח: לחצי על ⋯ למעלה ובחרי \"חסימה\" או \"דיווח\"."
        else ->
            "בשיחה: לחצי על ⋮ ← \"פרטים\" ← \"חסימה ודיווח על ספאם\"."
    }

    /** Pre-written message for a trusted adult. The user picks who gets it. */
    fun trustedAdultMessage(sender: String, appLabel: String): String =
        "היי, אני מקבלת הודעות פוגעניות מ-$sender ב$appLabel ואני רוצה לדבר איתך על זה."
}
