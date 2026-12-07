package app.safekeys.alerts

/** Short, app-specific instructions for blocking and reporting a sender. */
object BlockReportGuide {
    fun forPackage(packageName: String): String = when {
        packageName.startsWith("com.whatsapp") ->
            "בשיחה: לחץ על השם למעלה, גלול למטה ובחר \"חסימה\" או \"דיווח\"."
        packageName.startsWith("org.telegram") ->
            "בשיחה: לחץ על ⋮ למעלה ובחר \"חסימת משתמש\" או \"דיווח\"."
        packageName == "com.instagram.android" ->
            "בפרופיל של השולח: לחץ על ⋯ למעלה ובחר \"חסימה\" או \"דיווח\"."
        else ->
            "בשיחה: לחץ על ⋮ ← \"פרטים\" ← \"חסימה ודיווח על ספאם\"."
    }

    /** Pre-written message for a trusted adult. The user picks who gets it. */
    fun trustedAdultMessage(sender: String, appLabel: String): String =
        "היי, אני מקבל הודעות פוגעניות מ-$sender ב$appLabel ואני רוצה לדבר איתך על זה."
}
