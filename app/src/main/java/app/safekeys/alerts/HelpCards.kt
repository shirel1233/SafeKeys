package app.safekeys.alerts

import android.content.Context
import android.content.Intent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import app.safekeys.data.TrustedAdult
import app.safekeys.settings.TrustedAdultsActivity
import app.safekeys.ui.BigButton
import app.safekeys.ui.InfoCard

/**
 * One call button per adult chosen in advance.
 * On a locked phone only the first is offered, without the name, because anyone can see the screen.
 */
@Composable
fun TrustedAdultCallButtons(adults: List<TrustedAdult>, locked: Boolean, onDial: (String) -> Unit) {
    if (locked) {
        adults.firstOrNull()?.let { BigButton("להתקשר למבוגר שבחרת", main = true) { onDial(it.phone) } }
    } else {
        adults.forEach { adult -> BigButton("להתקשר אל ${adult.name}", main = true) { onDial(adult.phone) } }
    }
}

/** Explains the 105 hotline. Facts are from the hotline's page on gov.il. */
@Composable
fun About105Card() {
    InfoCard("מה זה מוקד 105?") {
        Text("המוקד הלאומי להגנה על ילדים ונוער ברשת.")
        Text("• מתי פונים: כשמישהו מאיים, סוחט, מטריד, מחרים או מפיץ עלייך תמונות ברשת.")
        Text("• מי עונה: שוטרות ושוטרים שהוכשרו לזה, יחד עם אנשי מקצוע מתחומי החינוך, הרווחה והבריאות.")
        Text("• מתי פתוח: בכל שעות היממה, כל יום.")
        Text("• מה אומרים: \"קרה לי משהו ברשת ואני צריכה עזרה\". הם ישאלו וידריכו אותך.")
        Text("בסכנה מיידית מתקשרים ל-100.", fontWeight = FontWeight.Bold)
    }
}

@Composable
fun DialerNote() = Text(
    "הכפתור פותח את החייגן. השיחה מתחילה רק כשאת לוחצת על חיוג.",
    style = MaterialTheme.typography.bodySmall,
)

fun openTrustedAdults(context: Context) =
    context.startActivity(Intent(context, TrustedAdultsActivity::class.java))
