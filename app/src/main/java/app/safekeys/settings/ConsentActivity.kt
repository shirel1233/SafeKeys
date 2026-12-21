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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.safekeys.data.AppState
import app.safekeys.data.MonitoringRules
import app.safekeys.detection.ClassifierProvider
import app.safekeys.ui.HeroCard
import app.safekeys.ui.SafeKeysTheme
import app.safekeys.ui.SafeScreen

class ConsentActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val alreadyAccepted = MonitoringRules.hasConsent(AppState.settings.value)
        val startOnServerPage = intent.getBooleanExtra(EXTRA_SERVER_PAGE, false) == true
        setContent {
            SafeKeysTheme {
                ConsentScreen(
                    alreadyAccepted = alreadyAccepted,
                    startOnServerPage = startOnServerPage,
                    serverOn = AppState.settings.value.serverAnalysisEnabled,
                    onFinish = { sendToServer -> finishWith(sendToServer) },
                    onDecline = {
                        setResult(RESULT_CANCELED)
                        finish()
                    },
                )
            }
        }
    }

    private fun finishWith(sendToServer: Boolean) {
        val wasOn = AppState.settings.value.serverAnalysisEnabled
        AppState.update {
            it.copy(consentVersion = MonitoringRules.CONSENT_VERSION, serverAnalysisEnabled = sendToServer)
        }
        // Turning server analysis off stops sending at once and clears what the server has for this app.
        if (wasOn && !sendToServer) ClassifierProvider.hybrid(this).resetAllKnown()
        setResult(RESULT_OK)
        finish()
    }

    companion object {
        /** Opens the last page (the optional server step) directly, from the settings switch. */
        const val EXTRA_SERVER_PAGE = "server_page"
    }
}

private data class PrivacyPage(val title: String, val paragraphs: List<String>)

private val privacyPages = listOf(
    PrivacyPage("מה SafeKeys בודקת", listOf(
        "SafeKeys בודקת טקסט שהקלדת במקלדת שלה כדי להציע ניסוח לפני שליחה. הבדיקה הזו נשארת במכשיר.",
        "אם תאפשרי גישה, היא תבדוק גם הודעות מתוך התראות ומתוך השיחה הפתוחה, רק באפליקציות שתבחרי: וואטסאפ, טלגרם, אינסטגרם או SMS.",
        "הבדיקה לא כוללת סיסמאות או שדות מספר וטלפון. מעקב אחר שיחה פתוחה לא קורא את שדה ההקלדה.",
    )),
    PrivacyPage("מה נשאר ומה נשלח", listOf(
        "הבדיקה הבסיסית מתבצעת בטלפון, וגם בלי אינטרנט.",
        "אם הפעלת שליחה לשרת (בעמוד האחרון), הודעות נכנסות מהאפליקציות שבחרת נשלחות לשרת SafeKeys לניתוח מדויק יותר. לפני השליחה מוסרים מהן מספרי טלפון, כתובות דוא״ל, קישורים, כתובות רחוב, מספרי זהות ומזהים (@). שמות של אנשים לא מוסרים מהטקסט.",
        "הטקסט המנותח לא נשמר בדיסק ולא במסד נתונים. השרת מחזיק אותו בזיכרון זמני בלבד: עד 10 הודעות אחרונות לכל שיחה, ועד 15 דקות.",
        "ההגדרות ושיחות שהשתקת (כקוד חד־כיווני) נשמרות בטלפון. ספירת ההתראות לפי יום ורמת חומרה נמחקת אחרי 90 יום.",
    )),
    PrivacyPage("השליטה בידיים שלך", listOf(
        "את בוחרת אם להשתמש בהצעת ניסוח, לשלוח הודעה או לחייג למספר עזרה. SafeKeys יכולה להציג הצעה או התראה, כולל מסך עזרה במצבי סכנה.",
        "אפשר להשהות את הבדיקה במצב פרטי, לכבות את השליחה לשרת, ולשנות את הבחירות שלך בהגדרות בכל זמן.",
    )),
)

private val serverPageParagraphs = listOf(
    "ברירת המחדל: לא נשלח שום דבר לשרת, והכל נבדק במכשיר.",
    "אם תאשרי, הודעות נכנסות מהאפליקציות שבחרת ישלחו לשרת SafeKeys לניתוח, אחרי הסרת פרטים מזהים. הודעות שכתבת במקלדת לעולם לא נשלחות לשרת.",
    "לא נשלחים לשרת: שיחות מושתקות, הודעות בזמן מצב פרטי, והודעות מאפליקציות שלא בחרת.",
    "אפשר לכבות בכל זמן בהגדרות. כיבוי עוצר את השליחה מיד.",
)

@Composable
private fun ConsentScreen(
    alreadyAccepted: Boolean,
    startOnServerPage: Boolean,
    serverOn: Boolean,
    onFinish: (Boolean) -> Unit,
    onDecline: () -> Unit,
) {
    val serverPage = privacyPages.size
    val totalPages = privacyPages.size + 1
    var pageIndex by rememberSaveable { mutableIntStateOf(if (startOnServerPage) serverPage else 0) }
    var sendToServer by rememberSaveable { mutableStateOf(serverOn) }
    val isServerPage = pageIndex == serverPage

    SafeScreen("פרטיות", "שלב ${pageIndex + 1} מתוך $totalPages") {
        if (isServerPage) {
            HeroCard("שליחה לשרת לניתוח (רשות)") {
                serverPageParagraphs.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("לשלוח הודעות נכנסות לניתוח בשרת", style = MaterialTheme.typography.bodyLarge)
                Switch(checked = sendToServer, onCheckedChange = { sendToServer = it })
            }
        } else {
            val page = privacyPages[pageIndex]
            HeroCard(page.title) {
                page.paragraphs.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (pageIndex > 0) {
                OutlinedButton(onClick = { pageIndex-- }) { Text("חזרה") }
            }
            Button(
                modifier = Modifier.weight(1f),
                onClick = {
                    if (!isServerPage) {
                        pageIndex++
                    } else {
                        onFinish(sendToServer)
                    }
                },
            ) {
                Text(
                    when {
                        !isServerPage -> "המשך"
                        alreadyAccepted -> "שמירה"
                        else -> "אני מסכימה"
                    },
                )
            }
        }
        if (!alreadyAccepted) {
            TextButton(onClick = onDecline, modifier = Modifier.fillMaxWidth()) {
                Text("לא עכשיו")
            }
        }
    }
}
