package app.safekeys.alerts

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.safekeys.detection.Category
import app.safekeys.detection.DangerGuide
import app.safekeys.notifications.ConversationInfo
import app.safekeys.notifications.ConversationRegistry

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
            MaterialTheme(colorScheme = lightColorScheme(
                primary = Color(0xFF642B87),
                background = Color(0xFFFBF7FF),
                onBackground = Color(0xFF302139),
                primaryContainer = Color(0xFFFAE4F0),
                onPrimaryContainer = Color(0xFF302139),
            )) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    val req = request.value
                    key(req) {
                        DangerScreen(
                            categories = req.categories,
                            outgoing = req.outgoing,
                            info = if (isLocked()) null else req.conversationId?.let { ConversationRegistry.get(it) },
                            onDial = ::dialFromHere,
                            onEvidence = ::openAlertScreen,
                            onShare = { HelpActions.shareText(this, it) },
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
        val categories = intent?.getStringArrayExtra(EXTRA_CATEGORIES).orEmpty()
            .mapNotNull { name -> Category.values().firstOrNull { it.name == name } }
            .toSet()
        return Request(
            conversationId = intent?.getStringExtra(EXTRA_CONVERSATION_ID),
            categories = categories,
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

    private fun dialFromHere(number: String) {
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (keyguard.isKeyguardLocked) {
            keyguard.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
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
    val primary = content.helplines.firstOrNull()
    var showSteps by rememberSaveable { mutableStateOf(false) }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(content.title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text(content.message, style = MaterialTheme.typography.bodyLarge)
                    if (info != null && !outgoing) {
                        Text("הודעה מ־${info.sender} ב־${info.appLabel}", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            if (primary != null) {
                Button(onClick = { onDial(primary.number) }, modifier = Modifier.fillMaxWidth()) {
                    Text("${primary.title} · ${primary.number}")
                }
                Text(primary.description, style = MaterialTheme.typography.bodySmall)
                Text("לחיצה פותחת את החייגן", style = MaterialTheme.typography.bodySmall)
            }

            OutlinedButton(
                onClick = {
                    val message = if (outgoing) {
                        "היי, עובר עליי משהו קשה ואני צריכה לדבר עם מישהו. אפשר לדבר?"
                    } else {
                        BlockReportGuide.trustedAdultMessage(info?.sender ?: "מישהו", info?.appLabel ?: "הטלפון")
                    }
                    onShare(message)
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("שתפי מבוגר שאת סומכת עליו") }

            for (line in content.helplines.drop(1)) {
                OutlinedButton(onClick = { onDial(line.number) }, modifier = Modifier.fillMaxWidth()) {
                    Column {
                        Text("${line.title} · ${line.number}", fontWeight = FontWeight.Bold)
                        Text(line.description, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            if (info != null && !outgoing) {
                OutlinedButton(onClick = { onEvidence(info.conversationId) }, modifier = Modifier.fillMaxWidth()) {
                    Text("שמירת ראיה, חסימה ודיווח")
                }
            }
            if (content.steps.isNotEmpty()) {
                TextButton(onClick = { showSteps = !showSteps }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (showSteps) "הסתירי הנחיות" else "מה עוד אפשר לעשות?")
                }
                if (showSteps) content.steps.forEachIndexed { index, step -> Text("${index + 1}. $step") }
            }
            TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("סגירה") }
        }
    }
}
