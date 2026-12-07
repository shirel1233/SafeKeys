package app.safekeys.alerts

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.safekeys.detection.Detection
import app.safekeys.detection.Helpline
import app.safekeys.detection.IncomingAdvisor
import app.safekeys.detection.ReplyKind
import app.safekeys.detection.Severity
import app.safekeys.notifications.Alerts
import app.safekeys.notifications.ConversationInfo
import app.safekeys.notifications.ConversationRegistry
import java.text.DateFormat
import java.util.Date

/**
 * Opened from a SafeKeys alert. Sections: overview, suggested replies,
 * saving evidence, block / report, and reaching a trusted adult.
 */
class AlertActivity : ComponentActivity() {

    private val request = mutableStateOf(Request(null, SECTION_OVERVIEW))

    private data class Request(val conversationId: String?, val section: Int)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        request.value = readRequest(intent)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val req = request.value
                    key(req) {
                        AlertScreen(
                            info = req.conversationId?.let { ConversationRegistry.get(it) },
                            section = req.section,
                            onMute = { id ->
                                Alerts.mute(this, id)
                                finish()
                            },
                        )
                    }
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

        // Values are also the item index in the screen's list.
        const val SECTION_OVERVIEW = 0
        const val SECTION_REPLIES = 1
        const val SECTION_EVIDENCE = 2
        const val SECTION_HELP = 3
    }
}

@Composable
private fun AlertScreen(info: ConversationInfo?, section: Int, onMute: (String) -> Unit) {
    val context = LocalContext.current
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = section.coerceIn(0, 3))

    val advice = IncomingAdvisor.forDetection(
        Detection(info?.severity ?: Severity.LOW, 1f, info?.categories ?: emptySet(), emptyList()),
    )

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 0: overview
            item {
                Section("מה קרה") {
                    if (info == null) {
                        Text("פרטי ההתראה כבר לא זמינים (האפליקציה הופעלה מחדש). אפשר עדיין להיעזר במידע למטה.")
                    } else {
                        Text(advice.headline, fontWeight = FontWeight.Bold)
                        Text("מ-${info.sender} ב${info.appLabel}")
                        if (info.count > 1) Text("${info.count} הודעות כאלה בשיחה הזו ב-10 הדקות האחרונות.")
                    }
                    advice.tips.forEach { Text("• $it") }
                    Text("ההחלטה מה לעשות תמיד שלך.", style = MaterialTheme.typography.bodySmall)
                }
            }

            // 1: suggested replies
            item {
                Section("תגובות מוצעות") {
                    advice.replies.forEach { reply ->
                        Text(reply.title, fontWeight = FontWeight.Bold)
                        if (reply.kind == ReplyKind.IGNORE) {
                            Text("אפשר פשוט לא לענות. זו בחירה לגיטימית לגמרי.")
                            if (info != null && info.severity != Severity.HIGH) {
                                OutlinedButton(onClick = { onMute(info.conversationId) }) {
                                    Text("אל תציג התראות לשיחה הזו")
                                }
                            }
                        } else {
                            Text("\"${reply.text}\"")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { copy(context, reply.text.orEmpty()) }) {
                                    Text("העתק")
                                }
                                if (info != null) {
                                    Button(onClick = {
                                        copy(context, reply.text.orEmpty())
                                        openConversation(context, info)
                                    }) { Text("העתק ופתח את השיחה") }
                                }
                            }
                        }
                    }
                }
            }

            // 2: evidence
            item {
                Section("שמירת ראיה") {
                    Text("1. פתח את השיחה וצלם מסך (כפתור הפעלה + הנמכת עוצמה).")
                    Text("2. אל תמחק את ההודעות, גם אם הן לא נעימות.")
                    Text("3. שמור את שם השולח, שם המשתמש או מספר הטלפון שלו.")
                    Text(
                        "SafeKeys לא שומר את תוכן ההודעות, ולכן צילום המסך הוא הראיה.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (info != null) {
                        val details = evidenceDetails(info)
                        Text(details)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { copy(context, details) }) { Text("העתק פרטים") }
                            Button(onClick = { openConversation(context, info) }) { Text("פתח את השיחה") }
                        }
                    }
                }
            }

            // 3: block / report / trusted adult / hotlines
            item {
                Section("חסימה, דיווח ועזרה") {
                    Text("חסימה ודיווח", fontWeight = FontWeight.Bold)
                    Text(BlockReportGuide.forPackage(info?.packageName.orEmpty()))
                    if (info != null) {
                        OutlinedButton(onClick = { openConversation(context, info) }) { Text("פתח את השיחה") }
                    }

                    Text("פנייה למבוגר אמין", fontWeight = FontWeight.Bold)
                    Text("הורה, מורה, יועצת או כל מבוגר שאתה סומך עליו. לא צריך להתמודד עם זה לבד.")
                    Button(onClick = {
                        shareWithTrustedAdult(context, info?.sender ?: "מישהו", info?.appLabel ?: "הטלפון")
                    }) { Text("שלח הודעה למבוגר שאני בוחר") }

                    Text("קווי עזרה", fontWeight = FontWeight.Bold)
                    for (line in listOf(Helpline.CHILD_ONLINE, Helpline.ERAN, Helpline.POLICE)) {
                        OutlinedButton(
                            onClick = { HelpActions.dial(context, line.number) },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("${line.title} – ${line.description}") }
                    }
                    Text(
                        "הכפתורים פותחים את החייגן עם המספר. השיחה מתחילה רק כשאתה לוחץ חיוג.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

private fun evidenceDetails(info: ConversationInfo): String {
    val time = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(info.lastFlaggedAt))
    return "שולח: ${info.sender}\nאפליקציה: ${info.appLabel}\nזמן: $time"
}

private fun copy(context: Context, text: String) = HelpActions.copy(context, text)

private fun openConversation(context: Context, info: ConversationInfo) =
    HelpActions.openConversation(context, info)

private fun shareWithTrustedAdult(context: Context, sender: String, appLabel: String) =
    HelpActions.shareText(context, BlockReportGuide.trustedAdultMessage(sender, appLabel))
