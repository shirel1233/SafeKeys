package app.safekeys.settings

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.safekeys.data.AppState
import app.safekeys.data.MonitoringRules

class ConsentActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val alreadyAccepted = MonitoringRules.hasConsent(AppState.settings.value)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(
                primary = Color(0xFF642B87),
                background = Color(0xFFFBF7FF),
                onBackground = Color(0xFF302139),
                primaryContainer = Color(0xFFF0E5FC),
                onPrimaryContainer = Color(0xFF302139),
            )) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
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

private data class PrivacyPage(val title: String, val paragraphs: List<String>)

private val privacyPages = listOf(
    PrivacyPage("מה SafeKeys בודקת", listOf(
        "SafeKeys בודקת טקסט שהקלדת במקלדת שלה כדי להציע ניסוח לפני שליחה.",
        "אם תאפשרי גישה, היא תבדוק גם הודעות מתוך התראות ומתוך השיחה הפתוחה, רק באפליקציות שתבחרי: וואטסאפ, טלגרם, אינסטגרם או SMS.",
        "הבדיקה לא כוללת סיסמאות או שדות מספר וטלפון. מעקב אחר שיחה פתוחה לא קורא את שדה ההקלדה.",
    )),
    PrivacyPage("מה נשאר בטלפון", listOf(
        "הבדיקה מתבצעת בטלפון. לאפליקציה אין הרשאת אינטרנט וגיבוי לענן כבוי.",
        "נשמרות ההגדרות שלך ושיחות שהשתקת נשמרות כקוד חד־כיווני. טקסט של הודעות, שמות ומספרי טלפון לא נשמרים.",
        "ספירת ההתראות לפי יום ורמת חומרה נמחקת אחרי 90 יום.",
    )),
    PrivacyPage("השליטה בידיים שלך", listOf(
        "את בוחרת אם להשתמש בהצעת ניסוח, לשלוח הודעה או לחייג למספר עזרה. SafeKeys יכולה להציג הצעה או התראה, כולל מסך עזרה במצבי סכנה.",
        "אפשר להשהות את הבדיקה במצב Incognito ולשנות את הבחירות שלך בהגדרות.",
    )),
)

@Composable
private fun ConsentScreen(alreadyAccepted: Boolean, onAccept: () -> Unit, onDecline: () -> Unit) {
    var pageIndex by rememberSaveable { mutableIntStateOf(0) }
    val page = privacyPages[pageIndex]
    val lastPage = pageIndex == privacyPages.lastIndex
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("פרטיות", style = MaterialTheme.typography.headlineLarge)
            Text("שלב ${pageIndex + 1} מתוך ${privacyPages.size}", color = MaterialTheme.colorScheme.primary)
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(page.title, style = MaterialTheme.typography.titleLarge)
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
}
