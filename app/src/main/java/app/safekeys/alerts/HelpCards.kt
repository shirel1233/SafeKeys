package app.safekeys.alerts

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.safekeys.data.TrustedAdult
import app.safekeys.detection.Helpline
import app.safekeys.settings.TrustedAdultsActivity
import app.safekeys.ui.BigButton
import app.safekeys.ui.BrandText
import app.safekeys.ui.InfoCard

// Soft pink used for emergency and danger elements (design: ורוד עדין).
private val PinkSoft = Color(0xFFF8E1EA)
private val PinkText = Color(0xFF7A1542)
private val PinkBorder = Color(0xFFE3B3C6)

/**
 * One call button per adult chosen in advance.
 * On a locked phone only the first is offered, without the name, because anyone can see the screen.
 * The first [mainCount] adults get the filled primary style; the rest are outlined.
 */
@Composable
fun TrustedAdultCallButtons(
    adults: List<TrustedAdult>,
    locked: Boolean,
    mainCount: Int = 2,
    onDial: (String) -> Unit,
) {
    if (locked) {
        adults.firstOrNull()?.let { BigButton("להתקשר למבוגר שבחרת", main = true) { onDial(it.phone) } }
    } else {
        adults.forEachIndexed { index, adult ->
            BigButton("להתקשר אל ${adult.name}", main = index < mainCount) { onDial(adult.phone) }
        }
    }
}

/** The 100 button: always soft pink, so the emergency line is recognisable without relying on colour alone (label says it). */
@Composable
fun EmergencyButton(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(containerColor = PinkSoft, contentColor = PinkText),
        border = BorderStroke(1.dp, PinkBorder),
    ) {
        BrandText(label, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
}

/** A help line button. 100 is drawn in the soft pink; the others use the standard button. */
@Composable
fun HelplineButton(line: Helpline, main: Boolean = false, onDial: (String) -> Unit) {
    if (line == Helpline.POLICE) {
        EmergencyButton(line.callLabel) { onDial(line.number) }
    } else {
        BigButton(line.callLabel, main = main) { onDial(line.number) }
    }
}

/** The opening card of the danger screen: soft pink, with the message in the danger colour. */
@Composable
fun DangerHeroCard(title: String, content: @Composable ColumnScope.() -> Unit = {}) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = PinkSoft, contentColor = MaterialTheme.colorScheme.onSurface),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BrandText(
                title,
                style = MaterialTheme.typography.titleLarge,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = PinkText,
            )
            content()
        }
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
