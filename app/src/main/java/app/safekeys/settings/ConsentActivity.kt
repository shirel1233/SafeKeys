package app.safekeys.settings

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import app.safekeys.data.AppState
import app.safekeys.data.MonitoringRules
import app.safekeys.detection.ClassifierProvider
import app.safekeys.ui.BigButton
import app.safekeys.ui.BrandText
import app.safekeys.ui.HeroCard
import app.safekeys.ui.QuietButton
import app.safekeys.ui.SafeKeysTheme
import app.safekeys.ui.SafeScreen
import app.safekeys.ui.ToggleRow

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
        PrivacyTexts.SERVER_SENDING,
        PrivacyTexts.SERVER_RETENTION,
        "ההגדרות ושיחות שהשתקת (כקוד חד־כיווני) נשמרות בטלפון. ספירת ההתראות לפי יום ורמת חומרה נמחקת אחרי 90 יום.",
    )),
    PrivacyPage("השליטה בידיים שלך", listOf(
        "את בוחרת אם להשתמש בהצעת ניסוח, לשלוח הודעה או לחייג למספר עזרה. SafeKeys יכולה להציג הצעה או התראה, כולל מסך עזרה במצבי סכנה.",
        "אפשר להשהות את הבדיקה במצב פרטי, לכבות את השליחה לשרת, ולשנות את הבחירות שלך בהגדרות בכל זמן.",
    )),
)

private val serverPageParagraphs = PrivacyTexts.SERVER_PAGE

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

    // Back arrow sits in the header (48dp), as in the mockups; the first page has none.
    val onBack: (() -> Unit)? = if (pageIndex > 0) ({ pageIndex-- }) else null

    SafeScreen("פרטיות", "שלב ${pageIndex + 1} מתוך $totalPages", onBack = onBack) {
        if (isServerPage) {
            HeroCard("לשלוח לניתוח בשרת (רשות)") {
                serverPageParagraphs.forEach { BrandText(it, style = MaterialTheme.typography.bodyLarge) }
            }
            // The whole row is the switch. Off by default; the text says what is sent.
            ToggleRow(
                title = "לשלוח לניתוח בשרת",
                checked = sendToServer,
                subtitle = "הודעות שקיבלתי וטיוטות שלי",
                onCheckedChange = { sendToServer = it },
            )
        } else {
            val page = privacyPages[pageIndex]
            HeroCard(page.title) {
                page.paragraphs.forEach { BrandText(it, style = MaterialTheme.typography.bodyLarge) }
            }
        }

        BigButton(
            label = when {
                !isServerPage -> "המשך"
                alreadyAccepted -> "שמירה"
                else -> "אני מסכימה"
            },
            main = true,
            onClick = {
                if (!isServerPage) pageIndex++ else onFinish(sendToServer)
            },
        )
        if (!alreadyAccepted) {
            QuietButton("לא עכשיו", onClick = onDecline)
        }
    }
}
