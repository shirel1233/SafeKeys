package app.safekeys.settings

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.safekeys.data.AppState
import app.safekeys.data.MonitoringRules
import app.safekeys.ui.HeroCard
import app.safekeys.ui.SafeKeysTheme
import app.safekeys.ui.SafeScreen

class ConsentActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val alreadyAccepted = MonitoringRules.hasConsent(AppState.settings.value)
        setContent {
            SafeKeysTheme {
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

private data class PrivacyPage(val title: String, val paragraphs: List<String>)

private val privacyPages = listOf(
    PrivacyPage("מה SafeKeys בודקת", listOf(
        "SafeKeys בודקת טקסט שהקלדת במקלדת שלה כדי להציע ניסוח לפני שליחה.",
        "אם תאפשרי גישה, היא תבדוק גם הודעות מתוך התראות ומתוך השיחה הפתוחה, רק באפליקציות שתבחרי: וואטסאפ, טלגרם, אינסטגרם או SMS.",
        "הבדיקה לא כוללת סיסמאות או שדות מספר וטלפון. מעקב אחר שיחה פתוחה לא קורא את שדה ההקלדה.",
    )),
    PrivacyPage("מה נשאר בטלפון", listOf(
        "הבדיקה מתבצעת בטלפון. לאפליקציה אין הרשאת אינטרנט וגיבוי לענן כבוי.",
        "נשמרות ההגדרות שלך ושיחות שהשתקת נשמרות כקוד חד־כיווני. הודעות, ושמות או מספרים של מי שכותב לך, לא נשמרים.",
        "אם תבחרי מבוגר שאת סומכת עליו, השם והמספר שלו יישמרו רק בטלפון שלך.",
        "ספירת ההתראות לפי יום ורמת חומרה נמחקת אחרי 90 יום.",
    )),
    PrivacyPage("השליטה בידיים שלך", listOf(
        "את בוחרת אם להשתמש בהצעת ניסוח, לשלוח הודעה או לחייג למספר עזרה. SafeKeys יכולה להציג הצעה או התראה, כולל מסך עזרה במצבי סכנה.",
        "אפשר להשהות את הבדיקה במצב פרטי ולשנות את הבחירות שלך בהגדרות.",
    )),
)

@Composable
private fun ConsentScreen(alreadyAccepted: Boolean, onAccept: () -> Unit, onDecline: () -> Unit) {
    var pageIndex by rememberSaveable { mutableIntStateOf(0) }
    val page = privacyPages[pageIndex]
    val lastPage = pageIndex == privacyPages.lastIndex
    SafeScreen("פרטיות", "שלב ${pageIndex + 1} מתוך ${privacyPages.size}") {
        HeroCard(page.title) {
            page.paragraphs.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (pageIndex > 0) {
                OutlinedButton(onClick = { pageIndex-- }) { Text("חזרה") }
            }
            Button(
                modifier = Modifier.weight(1f),
                onClick = {
                    when {
                        !lastPage -> pageIndex++
                        alreadyAccepted -> onDecline()
                        else -> onAccept()
                    }
                },
            ) {
                Text(if (!lastPage) "המשך" else if (alreadyAccepted) "סיום" else "אני מסכימה")
            }
        }
        if (!alreadyAccepted) {
            TextButton(onClick = onDecline, modifier = Modifier.fillMaxWidth()) {
                Text("לא עכשיו")
            }
        }
    }
}
