package app.safekeys.alerts

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.safekeys.detection.Category
import app.safekeys.detection.DangerGuide
import app.safekeys.detection.Helpline
import app.safekeys.notifications.ConversationInfo
import app.safekeys.notifications.ConversationRegistry

/**
 * Full-screen help for HIGH severity: threats, extortion, sexual requests, self-harm.
 * Can appear over the lock screen; then the sender's name is hidden.
 * Every number button only opens the dialer. Nothing is called or sent automatically.
 */
class DangerActivity : ComponentActivity() {

    private data class Request(
        val conversationId: String?,
        val categories: Set<Category>,
        val outgoing: Boolean,
    )

    private val request = mutableStateOf(Request(null, emptySet(), false))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()
        request.value = readRequest(intent)

        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = BACKGROUND, contentColor = Color.White) {
                    val req = request.value
                    key(req) {
                        DangerScreen(
                            categories = req.categories,
                            outgoing = req.outgoing,
                            info = if (isLocked()) null else req.conversationId?.let { ConversationRegistry.get(it) },
                            onDial = ::dialFromHere,
                            onEvidence = { id -> openAlertScreen(id) },
                            onShare = { text -> HelpActions.shareText(this, text) },
                            onClose = { finish() },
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

    private fun readRequest(intent: Intent?): Request {
        val cats = intent?.getStringArrayExtra(EXTRA_CATEGORIES).orEmpty()
            .mapNotNull { name -> Category.values().firstOrNull { it.name == name } }
            .toSet()
        return Request(
            conversationId = intent?.getStringExtra(EXTRA_CONVERSATION_ID),
            categories = cats,
            outgoing = intent?.getBooleanExtra(EXTRA_OUTGOING, false) == true,
        )
    }

    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
    }

    private fun isLocked(): Boolean = getSystemService(KeyguardManager::class.java).isKeyguardLocked

    /** On the lock screen, ask to unlock first, then open the dialer. */
    private fun dialFromHere(number: String) {
        val km = getSystemService(KeyguardManager::class.java)
        if (km.isKeyguardLocked) {
            km.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() {
                    HelpActions.dial(this@DangerActivity, number)
                }
            })
        } else {
            HelpActions.dial(this, number)
        }
    }

    private fun openAlertScreen(conversationId: String) {
        startActivity(
            Intent(this, AlertActivity::class.java)
                .putExtra(AlertActivity.EXTRA_CONVERSATION_ID, conversationId)
                .putExtra(AlertActivity.EXTRA_SECTION, AlertActivity.SECTION_EVIDENCE),
        )
    }

    companion object {
        const val EXTRA_CONVERSATION_ID = "conversation_id"
        const val EXTRA_CATEGORIES = "categories"
        const val EXTRA_OUTGOING = "outgoing"

        private val BACKGROUND = Color(0xFF14213D)

        fun intent(
            context: Context,
            categories: Set<Category>,
            conversationId: String? = null,
            outgoing: Boolean = false,
        ): Intent = Intent(context, DangerActivity::class.java)
            .putExtra(EXTRA_CONVERSATION_ID, conversationId)
            .putExtra(EXTRA_CATEGORIES, categories.map { it.name }.toTypedArray())
            .putExtra(EXTRA_OUTGOING, outgoing)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
}

@Composable
private fun DangerScreen(
    categories: Set<Category>,
    outgoing: Boolean,
    info: ConversationInfo?,
    onDial: (String) -> Unit,
    onEvidence: (String) -> Unit,
    onShare: (String) -> Unit,
    onClose: () -> Unit,
) {
    val content = DangerGuide.forCategories(categories, outgoing)
    val primary = content.helplines.first()
    val white = Color.White
    val navy = Color(0xFF14213D)

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(content.title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(content.message, style = MaterialTheme.typography.bodyLarge)
            if (info != null && !outgoing) {
                Text("ההודעה הגיעה מ-${info.sender} ב${info.appLabel}.", style = MaterialTheme.typography.bodyMedium)
            }

            Button(
                onClick = { onDial(primary.number) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
                colors = ButtonDefaults.buttonColors(containerColor = white, contentColor = navy),
            ) {
                Text("חייג ל-${primary.number} · ${primary.title}", fontWeight = FontWeight.Bold)
            }
            Text(primary.description, style = MaterialTheme.typography.bodySmall)

            for (line in content.helplines.drop(1)) {
                HelplineButton(line, onDial)
            }

            Text("מה אפשר לעשות עכשיו", fontWeight = FontWeight.Bold)
            content.steps.forEachIndexed { i, step -> Text("${i + 1}. $step") }

            if (info != null && !outgoing) {
                OutlinedButton(onClick = { onEvidence(info.conversationId) }, modifier = Modifier.fillMaxWidth()) {
                    Text("שמירת ראיה, חסימה ודיווח", color = white)
                }
            }
            OutlinedButton(
                onClick = {
                    onShare(
                        if (outgoing) {
                            "היי, עובר עליי משהו קשה ואני צריך לדבר עם מישהו. אתה יכול לדבר איתי?"
                        } else {
                            BlockReportGuide.trustedAdultMessage(info?.sender ?: "מישהו", info?.appLabel ?: "הטלפון")
                        },
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("לשלוח הודעה למבוגר שאני סומך עליו", color = white) }

            Text(
                "הכפתורים פותחים את החייגן עם המספר. השיחה מתחילה רק כשאתה לוחץ חיוג. " +
                    "SafeKeys לא שולח שום דבר לאף אחד בעצמו.",
                style = MaterialTheme.typography.bodySmall,
            )
            TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) {
                Text("סגור", color = white)
            }
        }
    }
}

@Composable
private fun HelplineButton(line: Helpline, onDial: (String) -> Unit) {
    OutlinedButton(onClick = { onDial(line.number) }, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            Text("${line.title}", color = Color.White, fontWeight = FontWeight.Bold)
            Text(line.description, color = Color.White, style = MaterialTheme.typography.bodySmall)
        }
    }
}
