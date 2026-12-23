package app.safekeys.alerts

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import app.safekeys.data.AppState
import app.safekeys.detection.Detection
import app.safekeys.detection.Helpline
import app.safekeys.detection.IncomingAdvice
import app.safekeys.detection.IncomingAdvisor
import app.safekeys.detection.ReplyKind
import app.safekeys.detection.Severity
import app.safekeys.notifications.Alerts
import app.safekeys.notifications.ConversationInfo
import app.safekeys.notifications.ConversationRegistry
import app.safekeys.ui.BigButton
import app.safekeys.ui.BrandText
import app.safekeys.ui.HeroCard
import app.safekeys.ui.InfoCard
import app.safekeys.ui.QuietButton
import app.safekeys.ui.SafeKeysTheme
import app.safekeys.ui.SafeScreen
import java.text.DateFormat
import java.util.Date

/**
 * Opened from a SafeKeys alert. The first page says what happened and offers four choices;
 * each choice is a short page of its own: reply, save evidence, block / report, talk to someone.
 */
class AlertActivity : ComponentActivity() {

    private val request = mutableStateOf(Request(null, SECTION_OVERVIEW))

    private data class Request(val conversationId: String?, val section: Int)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        request.value = readRequest(intent)
        setContent {
            SafeKeysTheme {
                val req = request.value
                key(req) {
                    AlertScreen(
                        info = req.conversationId?.let { ConversationRegistry.get(it) },
                        section = req.section,
                        onMute = { id ->
                            Alerts.mute(this, id)
                            finish()
                        },
                        onClose = { finish() },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        request.value = readRequest(intent)
    }

    private fun readRequest(intent: Intent?) = Request(
        intent?.getStringExtra(EXTRA_CONVERSATION_ID),
        intent?.getIntExtra(EXTRA_SECTION, SECTION_OVERVIEW) ?: SECTION_OVERVIEW,
    )

    companion object {
        const val EXTRA_CONVERSATION_ID = "conversation_id"
        const val EXTRA_SECTION = "section"

        // Each section is its own short page.
        const val SECTION_OVERVIEW = 0
        const val SECTION_REPLIES = 1
        const val SECTION_EVIDENCE = 2
        const val SECTION_HELP = 3
        const val SECTION_BLOCK = 4
    }
}

@Composable
private fun AlertScreen(info: ConversationInfo?, section: Int, onMute: (String) -> Unit, onClose: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(section) }
    val advice = IncomingAdvisor.forDetection(
        Detection(info?.severity ?: Severity.LOW, 1f, info?.categories ?: emptySet(), emptyList()),
    )
    val toOverview = { page = AlertActivity.SECTION_OVERVIEW }

    BackHandler(enabled = page != AlertActivity.SECTION_OVERVIEW, onBack = toOverview)

    // key: every page starts scrolled to its top.
    key(page) {
        when (page) {
            AlertActivity.SECTION_REPLIES -> RepliesPage(info, advice, onMute, toOverview)
            AlertActivity.SECTION_EVIDENCE -> EvidencePage(info, toOverview)
            AlertActivity.SECTION_HELP -> HelpPage(info, toOverview)
            AlertActivity.SECTION_BLOCK -> BlockPage(info, toOverview)
            else -> OverviewPage(info, advice, onOpen = { page = it }, onClose = onClose)
        }
    }
}

@Composable
private fun OverviewPage(info: ConversationInfo?, advice: IncomingAdvice, onOpen: (Int) -> Unit, onClose: () -> Unit) {
    val serious = info != null && info.severity >= Severity.MEDIUM

     SafeScreen("מה קרה?") {
        if (info == null) {
            HeroCard("הפרטים כבר לא זמינים") { Text("אפשר עדיין לקבל כאן עזרה.") }
        } else {
            HeroCard(advice.headline) {
                Text("מ-${info.sender} ב${info.appLabel}")
                if (info.count > 1) Text("${info.count} הודעות כאלה ב-10 הדקות האחרונות")
                if (info.escalated) Text("זה ממשיך לקרות כבר כמה פעמים. זו לא סכנה מיידית, ואפשר לספר על זה למבוגר שאת סומכת עליו.")
            }
            advice.tips.firstOrNull()?.let { Text(it) }
        }
        Text("מה תרצי לעשות?", style = MaterialTheme.typography.titleMedium)
        BigButton("לדבר עם מישהו", main = serious) { onOpen(AlertActivity.SECTION_HELP) }
        BigButton("לראות מה אפשר לענות", main = !serious) { onOpen(AlertActivity.SECTION_REPLIES) }
        BigButton("לשמור הוכחה") { onOpen(AlertActivity.SECTION_EVIDENCE) }
        BigButton("לחסום או לדווח") { onOpen(AlertActivity.SECTION_BLOCK) }
        QuietButton("לא עכשיו", onClose)
    }
}

@Composable
private fun RepliesPage(
    info: ConversationInfo?,
    advice: IncomingAdvice,
    onMute: (String) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    SafeScreen("מה אפשר לענות?", "בחרי תשובה. היא תועתק, ואת מחליטה אם לשלוח.") {
        // Server suggestions come first, exactly as returned. They are shown only in the reply list.
        info?.suggestions.orEmpty().forEachIndexed { index, text ->
            InfoCard("ניסוח ${index + 1}") {
                Text("\"$text\"")
                BigButton(if (info != null) "להעתיק ולפתוח את השיחה" else "להעתיק") {
                    HelpActions.copy(context, text)
                    if (info != null) HelpActions.openConversation(context, info)
                }
            }
        }
        advice.replies.forEach { reply ->
            InfoCard(reply.title) {
                if (reply.kind == ReplyKind.IGNORE) {
                    Text("מותר לא לענות. זו בחירה טובה.")
                    if (info != null && info.severity != Severity.HIGH) {
                        BigButton("להשתיק את השיחה הזו") { onMute(info.conversationId) }
                    }
                } else {
                    val text = reply.text.orEmpty()
                    Text("\"$text\"")
                    BigButton(if (info != null) "להעתיק ולפתוח את השיחה" else "להעתיק") {
                        HelpActions.copy(context, text)
                        if (info != null) HelpActions.openConversation(context, info)
                    }
                }
            }
        }
        QuietButton("חזרה", onBack)
    }
}

@Composable
private fun EvidencePage(info: ConversationInfo?, onBack: () -> Unit) {
    val context = LocalContext.current
    SafeScreen("לשמור הוכחה") {
        InfoCard {
            Text("1. פתחי את השיחה.")
            Text("2. צלמי מסך: לחצי יחד על כפתור ההפעלה ועל הנמכת עוצמה.")
            Text("3. אל תמחקי את ההודעות.")
        }
        if (info != null) {
            BigButton("לפתוח את השיחה", main = true) { HelpActions.openConversation(context, info) }
            BigButton("להעתיק שם, אפליקציה ושעה") { HelpActions.copy(context, evidenceDetails(info)) }
        }
        BrandText(
            "SafeKeys לא שומרת את ההודעות, ולכן צילום המסך הוא ההוכחה.",
            style = MaterialTheme.typography.bodySmall,
        )
        QuietButton("חזרה", onBack)
    }
}

@Composable
private fun BlockPage(info: ConversationInfo?, onBack: () -> Unit) {
    val context = LocalContext.current
    SafeScreen("לחסום או לדווח") {
        InfoCard {
            Text("לפני שחוסמים, כדאי לצלם מסך.")
            Text(BlockReportGuide.forPackage(info?.packageName.orEmpty()))
        }
        if (info != null) {
            BigButton("לפתוח את השיחה", main = true) { HelpActions.openConversation(context, info) }
        }
        QuietButton("חזרה", onBack)
    }
}

@Composable
private fun HelpPage(info: ConversationInfo?, onBack: () -> Unit) {
    val context = LocalContext.current
    val adults by AppState.trustedAdults.collectAsState()
    SafeScreen("לדבר עם מישהו", "את לא צריכה להתמודד עם זה לבד.") {
        TrustedAdultCallButtons(adults, locked = false) { HelpActions.dial(context, it) }
        BigButton("לשלוח הודעה למבוגר", main = adults.isEmpty()) {
            HelpActions.shareText(
                context,
                BlockReportGuide.trustedAdultMessage(info?.sender ?: "מישהו", info?.appLabel ?: "הטלפון"),
            )
        }
        if (adults.isEmpty()) {
            QuietButton("לבחור מראש מבוגר שאת סומכת עליו") { openTrustedAdults(context) }
        }
        for (line in listOf(Helpline.CHILD_ONLINE, Helpline.ERAN, Helpline.POLICE)) {
            BigButton(line.callLabel) { HelpActions.dial(context, line.number) }
        }
        DialerNote()
        About105Card()
        QuietButton("חזרה", onBack)
    }
}

private fun evidenceDetails(info: ConversationInfo): String {
    val time = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(info.lastFlaggedAt))
    return "שולח: ${info.sender}\nאפליקציה: ${info.appLabel}\nזמן: $time"
}
