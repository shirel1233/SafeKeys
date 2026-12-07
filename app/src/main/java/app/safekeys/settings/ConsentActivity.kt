package app.safekeys.settings

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.safekeys.data.AppState
import app.safekeys.data.MonitoringRules

/**
 * First-run consent: what is read, what is stored, what never leaves the device.
 * Until it is accepted, no layer analyses anything (see MonitoringRules.hasConsent).
 */
class ConsentActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val alreadyAccepted = MonitoringRules.hasConsent(AppState.settings.value)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ConsentScreen(
                        alreadyAccepted = alreadyAccepted,
                        onAccept = {
                            AppState.update { it.copy(consentVersion = MonitoringRules.CONSENT_VERSION) }
                            setResult(RESULT_OK)
                            finish()
                        },
                        onDecline = {
                            setResult(RESULT_CANCELED)
                            finish()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ConsentScreen(alreadyAccepted: Boolean, onAccept: () -> Unit, onDecline: () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("לפני שמתחילים", style = MaterialTheme.typography.headlineMedium)
            Text("SafeKeys נועד לעזור לך מול פגיעות ברשת. כך הוא עובד, בלי אותיות קטנות:")

            Block(
                "מה SafeKeys קורא",
                "• מה שאתה מקליד במקלדת SafeKeys, כדי להציע ניסוח רך יותר לפני שליחה.\n" +
                    "• התראות והשיחה הפתוחה, רק באפליקציות שתבחר: וואטסאפ, טלגרם, אינסטגרם ו-SMS.\n" +
                    "• לא נקראים: סיסמאות, שדות מספרים וטלפון, שדה ההקלדה בצ'אט, ואף אפליקציה אחרת (כמו בנק או תשלומים).",
            )
            Block(
                "מה נשמר בטלפון",
                "• ההגדרות שלך.\n" +
                    "• שיחות שהשתקת, כקוד חד-כיווני (hash), בלי שמות.\n" +
                    "• סטטיסטיקה אנונימית: כמה התראות היו בכל יום ובאיזו רמה. נמחקת אוטומטית אחרי 90 יום.\n" +
                    "• לא נשמר טקסט של הודעות, לא שמות ולא מספרי טלפון.",
            )
            Block(
                "מה יוצא מהטלפון",
                "כלום. לאפליקציה אין הרשאת אינטרנט, וכל הניתוח מתבצע על הטלפון עצמו. " +
                    "גם גיבוי לענן כבוי.",
            )
            Block(
                "ההחלטה שלך",
                "SafeKeys לא חוסם, לא שולח הודעות ולא מתקשר לאף אחד. הוא רק מציע. " +
                    "במצבי סכנה הוא מציג מסך עם מספרי עזרה, וגם אז אתה מחליט אם לחייג. " +
                    "אפשר להשהות את הניטור במצב Incognito, לשנות הכול בהגדרות, או למחוק את האפליקציה בכל רגע.",
            )

            Button(onClick = onAccept, modifier = Modifier.fillMaxWidth()) {
                Text(if (alreadyAccepted) "הבנתי" else "הבנתי, אפשר להתחיל")
            }
            if (!alreadyAccepted) {
                TextButton(onClick = onDecline, modifier = Modifier.fillMaxWidth()) {
                    Text("לא עכשיו")
                }
            }
        }
    }
}

@Composable
private fun Block(title: String, body: String) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, fontWeight = FontWeight.Bold)
            Text(body)
        }
    }
}
