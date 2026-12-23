package app.safekeys.alerts

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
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
import app.safekeys.data.AppState
import app.safekeys.detection.Category
import app.safekeys.detection.DangerContent
import app.safekeys.detection.DangerGuide
import app.safekeys.detection.Helpline
import app.safekeys.notifications.ConversationInfo
import app.safekeys.notifications.ConversationRegistry
import app.safekeys.ui.BigButton
import app.safekeys.ui.HeroCard
import app.safekeys.ui.InfoCard
import app.safekeys.ui.QuietButton
import app.safekeys.ui.SafeKeysTheme
import app.safekeys.ui.SafeScreen

/** Full-screen help. The first page is only: what happened, and who to call right now. */
class DangerActivity : ComponentActivity() {
    private data class Request(
        val conversationId: String?,
        val categories: Set<Category>,
        val outgoing: Boolean,
    )

    private val request = mutableStateOf(Request(null, emptySet(), false))

    /** Starts as locked, so nothing personal shows before the real state is known. */
    private val locked = mutableStateOf(true)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()
        request.value = readRequest(intent)
        setContent {
            SafeKeysTheme {
                val req = request.value
                val isLocked = locked.value
                key(req) {
                    DangerScreen(
                        categories = req.categories,
                        outgoing = req.outgoing,
                        // Names are hidden while the phone is locked.
                        info = if (isLocked) null else req.conversationId?.let { ConversationRegistry.get(it) },
                        locked = isLocked,
                        onDial = { number -> afterUnlock { HelpActions.dial(this, number) } },
                        onEvidence = ::openAlertScreen,
                        onShare = { text -> afterUnlock { HelpActions.shareText(this, text) } },
                        onClose = { finish() },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        locked.value = isLocked()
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

    /** Runs [action] now, or after the user unlocks the phone. Cancelling the unlock does nothing. */
    private fun afterUnlock(action: () -> Unit) {
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (keyguard.isKeyguardLocked) {
            keyguard.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() {
                    locked.value = false
                    action()
                }
            })
        } else {
            action()
        }
    }

    private fun openAlertScreen(conversationId: String) {
        startActivity(
            Intent(this, AlertActivity::class.java)
                .putExtra(AlertActivity.EXTRA_CONVERSATION_ID, conversationId)
                .putExtra(AlertActivity.EXTRA_SECTION, AlertActivity.SECTION_OVERVIEW),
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

private const val PAGE_MAIN = 0
private const val PAGE_STEPS = 1
private const val PAGE_MORE = 2

@Composable
private fun DangerScreen(
    categories: Set<Category>,
    outgoing: Boolean,
    info: ConversationInfo?,
    locked: Boolean,
    onDial: (String) -> Unit,
    onEvidence: (String) -> Unit,
    onShare: (String) -> Unit,
    onClose: () -> Unit,
) {
    val content = DangerGuide.forCategories(categories, outgoing)
    var page by rememberSaveable { mutableIntStateOf(PAGE_MAIN) }
    val toMain = { page = PAGE_MAIN }
    BackHandler(enabled = page != PAGE_MAIN, onBack = toMain)

    // key: every page starts scrolled to its top.
    key(page) {
        when (page) {
            PAGE_STEPS -> StepsPage(content.steps, onDone = toMain)
            PAGE_MORE -> MorePage(
                content = content,
                conversationId = info?.conversationId.takeIf { !outgoing },
                onDial = onDial,
                onEvidence = onEvidence,
                onBack = toMain,
            )
            else -> MainPage(content, outgoing, info, locked, onDial, onShare, onOpen = { page = it }, onClose)
        }
    }
}

@Composable
private fun MainPage(
    content: DangerContent,
    outgoing: Boolean,
    info: ConversationInfo?,
    locked: Boolean,
    onDial: (String) -> Unit,
    onShare: (String) -> Unit,
    onOpen: (Int) -> Unit,
    onClose: () -> Unit,
) {
    val adults by AppState.trustedAdults.collectAsState()
    SafeScreen(content.title) {
        DangerHeroCard(content.message) {
            if (info != null && !outgoing) Text("הודעה מ-${info.sender} ב${info.appLabel}")
        }

        TrustedAdultCallButtons(adults, locked, mainCount = 1, onDial = onDial)
        content.helplines.firstOrNull()?.let { line ->
            HelplineButton(line, main = true, onDial = onDial)
            Text(line.description, style = MaterialTheme.typography.bodySmall)
        }
        if (adults.isEmpty()) {
            BigButton("לשלוח הודעה למבוגר") {
                onShare(
                    if (outgoing) "היי, עובר עליי משהו קשה ואני צריכה לדבר עם מישהו. אפשר לדבר?"
                    else BlockReportGuide.trustedAdultMessage(info?.sender ?: "מישהו", info?.appLabel ?: "הטלפון"),
                )
            }
        }
        BigButton("מה לעשות עכשיו?") { onOpen(PAGE_STEPS) }
        QuietButton(if (Helpline.CHILD_ONLINE in content.helplines) "מה זה 105? ועוד עזרה" else "עוד עזרה") {
            onOpen(PAGE_MORE)
        }
        QuietButton("סגירה", onClose)
    }
}

/** One instruction at a time. */
@Composable
private fun StepsPage(steps: List<String>, onDone: () -> Unit) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    SafeScreen("מה לעשות עכשיו?", "צעד ${index + 1} מתוך ${steps.size}", onBack = onDone) {
        HeroCard(steps[index])
        if (index < steps.lastIndex) BigButton("הבא", main = true) { index++ }
        else BigButton("למי להתקשר?", main = true, onClick = onDone)
        if (index > 0) QuietButton("הקודם") { index-- }
        else QuietButton("חזרה", onDone)
    }
}

@Composable
private fun MorePage(
    content: DangerContent,
    conversationId: String?,
    onDial: (String) -> Unit,
    onEvidence: (String) -> Unit,
    onBack: () -> Unit,
) {
    SafeScreen("עוד עזרה", onBack = onBack) {
        if (conversationId != null) {
            BigButton("לשמור הוכחה, לחסום או לדווח") { onEvidence(conversationId) }
        }
        content.helplines.drop(1).forEach { line ->
            InfoCard {
                Text(line.description)
                HelplineButton(line, onDial = onDial)
            }
        }
        if (Helpline.CHILD_ONLINE in content.helplines) About105Card()
        DialerNote()
    }
}
