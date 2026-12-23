package app.safekeys.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import app.safekeys.BuildConfig
import app.safekeys.alerts.DangerActivity
import app.safekeys.data.AppSettings
import app.safekeys.data.AppState
import app.safekeys.data.MonitoredAppKeys
import app.safekeys.data.SensitivityLevel
import app.safekeys.detection.Category
import app.safekeys.detection.ClassifierProvider
import app.safekeys.detection.Severity
import app.safekeys.network.ServerConfig
import app.safekeys.network.ServerStatus
import app.safekeys.notifications.AlertNotifier
import app.safekeys.notifications.ConversationIds
import app.safekeys.notifications.ConversationInfo
import app.safekeys.notifications.ConversationRegistry
import app.safekeys.ui.BigButton
import app.safekeys.ui.BrandText
import app.safekeys.ui.ChoiceRow
import app.safekeys.ui.InfoCard
import app.safekeys.ui.NavRow
import app.safekeys.ui.SafeKeysTheme
import app.safekeys.ui.SafeScreen
import app.safekeys.ui.ToggleRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SafeKeysTheme { SettingsScreen(onExit = { finish() }) } }
    }
}

/** Screens inside settings. Navigation stays in this Activity. */
private enum class SettingsPage { Main, Alerts, Sensitivity, FullHelp, Muted, Examples, Checked, Privacy, Advanced }

/** The page a back press returns to; null on the main page. */
private fun SettingsPage.parent(): SettingsPage? = when (this) {
    SettingsPage.Main -> null
    SettingsPage.Alerts, SettingsPage.Checked, SettingsPage.Privacy, SettingsPage.Advanced -> SettingsPage.Main
    else -> SettingsPage.Alerts
}

@Composable
private fun SettingsScreen(onExit: () -> Unit) {
    val context = LocalContext.current
    val s by AppState.settings.collectAsState()
    val mutedCount by AppState.mutedCount.collectAsState()
    var page by rememberSaveable { mutableStateOf(SettingsPage.Main) }

    // Permission state can change in system settings, so re-read it each time this screen resumes.
    val resumeTick = rememberResumeTick()
    val notificationsOn = remember(resumeTick) { AlertNotifier.canPost(context) }
    val fullScreenOn = remember(resumeTick) { AlertNotifier.canUseFullScreenIntent(context) }

    val back: () -> Unit = {
        val parent = page.parent()
        if (parent == null) onExit() else page = parent
    }
    BackHandler(enabled = page != SettingsPage.Main, onBack = back)

    when (page) {
        SettingsPage.Main -> SafeScreen("הגדרות", onBack = back) {
            NavRow("התראות", "כמה, איך, שיחות מושתקות ודוגמה") { page = SettingsPage.Alerts }
            NavRow("מה נבדק", "מה שאני כותבת, מקבלת, ובאילו אפליקציות") { page = SettingsPage.Checked }
            NavRow("פרטיות", "שליחה לשרת, מה נקרא ומה נשמר") { page = SettingsPage.Privacy }
            NavRow("מתקדם", "רק אם משהו לא עובד") { page = SettingsPage.Advanced }
        }

        SettingsPage.Alerts -> SafeScreen("התראות", onBack = back) {
            NavRow("כמה התראות לקבל", "רגישות הזיהוי") { page = SettingsPage.Sensitivity }
            SwitchRow(
                "הודעה קטנה מעל השיחה",
                "כבוי: תקבלי התראה רגילה במקום.",
                s.overlayEnabled,
                enabled = s.screenLayerEnabled,
            ) { v -> AppState.update { it.copy(overlayEnabled = v) } }
            NavRow("מסך עזרה מלא", "במצבי סכנה, גם כשהמסך נעול") { page = SettingsPage.FullHelp }
            NavRow("שיחות שהשתקתי", if (mutedCount == 0) "אין" else "$mutedCount") { page = SettingsPage.Muted }
            NavRow("איך זה נראה?", "התראה ומסך עזרה לדוגמה") { page = SettingsPage.Examples }
        }

        SettingsPage.Sensitivity -> SafeScreen("כמה התראות לקבל", onBack = back) {
            val current = SensitivityLevel.of(s.threshold)
            SensitivityLevel.entries.forEach { level ->
                ChoiceRow(level.title, selected = level == current, subtitle = level.description) {
                    AppState.update { it.copy(threshold = level.threshold) }
                }
            }
            Hint("בכל בחירה תקבלי התראה על איום, סחיטה, בקשה מינית או פגיעה עצמית.")
        }

        SettingsPage.FullHelp -> SafeScreen("מסך עזרה מלא", "במצבי סכנה, גם כשהמסך נעול", onBack = back) {
            InfoCard("מסך עזרה במצבי סכנה") {
                Text(
                    "באיום, סחיטה, בקשה מינית או פגיעה עצמית יופיע מסך עזרה מלא עם 105, 100 וער\"ן 1201, " +
                        "גם כשהמסך נעול. הכפתורים רק פותחים את החייגן.",
                )
                Text(
                    if (fullScreenOn) "ההרשאה פעילה." else "ההרשאה עדיין לא פעילה.",
                    fontWeight = FontWeight.Bold,
                )
                BigButton("לאפשר התראות במסך מלא", main = !fullScreenOn) {
                    openFullScreenIntentSettings(context)
                }
            }
        }

        SettingsPage.Muted -> SafeScreen("שיחות שהשתקתי", onBack = back) {
            InfoCard {
                BrandText("משיחה מושתקת לא תקבלי התראות, חוץ ממצבי סכנה.")
                Text(
                    if (mutedCount == 0) "אין שיחות מושתקות" else "$mutedCount שיחות מושתקות",
                    fontWeight = FontWeight.Bold,
                )
                if (mutedCount > 0) {
                    BigButton("לבטל את כל ההשתקות") { AppState.clearMuted() }
                }
            }
        }

        SettingsPage.Examples -> SafeScreen("איך זה נראה?", "דוגמה בלבד. לא נשלח שום דבר.", onBack = back) {
            if (notificationsOn) {
                BigButton("להציג התראה לדוגמה") { showTestAlert(context) }
            } else {
                InfoCard {
                    BrandText("כדי לראות התראה לדוגמה, צריך לאשר התראות מ-SafeKeys.")
                    BigButton("לאשר התראות", main = true) { openAppNotificationSettings(context) }
                }
            }
            BigButton("להציג מסך עזרה לדוגמה") {
                context.startActivity(DangerActivity.intent(context, setOf(Category.THREAT)))
            }
        }

        SettingsPage.Checked -> SafeScreen("מה נבדק", onBack = back) {
            ToggleRow("לפני שאני שולחת", s.keyboardEnabled, "הצעה לניסוח אחר במקלדת SafeKeys") { v ->
                AppState.update { it.copy(keyboardEnabled = v) }
            }
            ToggleRow("הודעות שמגיעות אליי", s.notificationLayerEnabled, "מתוך ההתראות, כשהשיחה סגורה") { v ->
                AppState.update { it.copy(notificationLayerEnabled = v) }
            }
            ToggleRow("כשהשיחה פתוחה", s.screenLayerEnabled, "הודעות חדשות בזמן שאת בתוך השיחה") { v ->
                AppState.update { it.copy(screenLayerEnabled = v) }
            }

            Text("באילו אפליקציות?", fontWeight = FontWeight.Bold)
            for (key in MonitoredAppKeys.ALL) {
                CheckRow(MonitoredAppKeys.LABELS.getValue(key), key in s.monitoredAppSet) { checked ->
                    AppState.update { cur -> cur.copy(monitoredApps = toggledApps(cur, key, checked)) }
                }
            }
            Hint("SafeKeys לא קוראת הודעות באף אפליקציה אחרת.")
        }

        SettingsPage.Privacy -> SafeScreen("פרטיות", "מה נשמר ומה לא", onBack = back) {
            ToggleRow("לשלוח לניתוח בשרת", s.serverAnalysisEnabled, "הודעות שקיבלתי וטיוטות שלי") { v ->
                if (v) {
                    // Turning it on always goes through the explicit consent step.
                    context.startActivity(
                        Intent(context, ConsentActivity::class.java)
                            .putExtra(ConsentActivity.EXTRA_SERVER_PAGE, true),
                    )
                } else {
                    AppState.update { it.copy(serverAnalysisEnabled = false) }
                    ClassifierProvider.hybrid(context).resetAllKnown()
                }
            }
            ServerStatusLine(context, enabled = s.serverAnalysisEnabled)
            InfoCard {
                BrandText(PrivacyTexts.SETTINGS_PRIVACY)
            }
            BigButton("מה SafeKeys קוראת ושומרת") {
                context.startActivity(Intent(context, ConsentActivity::class.java))
            }
        }

        SettingsPage.Advanced -> SafeScreen("מתקדם", "רק אם משהו לא עובד כמו שצריך", onBack = back) {
            SwitchRow(
                "SafeKeys מתבלבלת בין ההודעות שלי לשל אחרים",
                "הפעילי אם הטלפון בעברית והאפליקציה באנגלית, או להפך.",
                s.flipChatSides,
                enabled = s.screenLayerEnabled,
            ) { v -> AppState.update { it.copy(flipChatSides = v) } }
            InfoCard {
                DictionaryOptions(context)
            }
        }
    }
}

/** Changes each time this screen comes back to the foreground. */
@Composable
private fun rememberResumeTick(): Int {
    val tick = remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) tick.intValue++
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    return tick.intValue
}

private fun toggledApps(s: AppSettings, key: String, checked: Boolean): String {
    val set = s.monitoredAppSet.toMutableSet()
    if (checked) set.add(key) else set.remove(key)
    return MonitoredAppKeys.ALL.filter { it in set }.joinToString(",")
}

@Composable
private fun Hint(text: String) = BrandText(text, style = MaterialTheme.typography.bodySmall)

@Composable
private fun DictionaryOptions(context: Context) {
    var count by remember { mutableIntStateOf(-1) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        count = withContext(Dispatchers.IO) { ClassifierProvider.entryCount(context) }
    }

    Text("מילון המילים הפוגעות", fontWeight = FontWeight.Bold)
    Text(if (count < 0) "טוען…" else "$count מילים וביטויים")
    Hint("למי שמוסיפה מילים בקובץ ${ClassifierProvider.EXTRA_FILE_NAME}: טעינה מחדש מפעילה את השינוי.")
    BigButton("לטעון את המילון מחדש") {
        scope.launch {
            val n = withContext(Dispatchers.IO) { ClassifierProvider.reload(context) }
            count = n
            Toast.makeText(context, "המילון נטען מחדש ($n)", Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
private fun SwitchRow(
    label: String,
    description: String,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            BrandText(label, fontWeight = FontWeight.Bold)
            Hint(description)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

/** Honest status only: no message data. Long-press (debug builds only) opens the server address dialog. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ServerStatusLine(context: Context, enabled: Boolean) {
    val state by ServerStatus.state.collectAsState()
    var showDebug by remember { mutableStateOf(false) }
    val text = when {
        !enabled -> "שליחה לשרת כבויה: הכל נבדק במכשיר."
        state == ServerStatus.State.CONNECTED -> "השרת מחובר."
        else -> "מצב מקומי: השרת לא זמין, הבדיקה נעשית במכשיר."
    }
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.combinedClickable(
            onClick = {},
            onLongClick = { if (BuildConfig.DEBUG) showDebug = true },
        ),
    )
    if (showDebug) DebugServerDialog(context) { showDebug = false }
}

@Composable
private fun DebugServerDialog(context: Context, onDismiss: () -> Unit) {
    var url by remember { mutableStateOf(ServerConfig.debugOverride(context) ?: BuildConfig.SERVER_BASE_URL) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("כתובת השרת (לבדיקה בלבד)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("בטלפון דרך USB: http://localhost:8000 (עם adb reverse). באמולטור: http://10.0.2.2:8000")
                OutlinedTextField(value = url, onValueChange = { url = it }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (ServerConfig.validateBaseUrl(url, debugBuild = true) == null) {
                    Toast.makeText(context, "כתובת לא תקינה", Toast.LENGTH_SHORT).show()
                    return@TextButton
                }
                ServerConfig.setDebugOverride(context, url)
                ClassifierProvider.refreshServer()
                onDismiss()
            }) { Text("שמירה") }
        },
        dismissButton = {
            TextButton(onClick = {
                ServerConfig.setDebugOverride(context, null)
                ClassifierProvider.refreshServer()
                onDismiss()
            }) { Text("איפוס") }
        },
    )
}

@Composable
private fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Text(label)
    }
}

// Same intents as the setup screen in MainActivity, which is where these used to live.

private fun openAppNotificationSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
    )
}

private fun openFullScreenIntentSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= 34) {
        try {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${context.packageName}")),
            )
            return
        } catch (e: Exception) {
            // Fall through to the app's notification settings.
        }
    }
    openAppNotificationSettings(context)
}

private fun showTestAlert(context: Context) {
    val id = ConversationIds.of("test|SafeKeys")
    val info = ConversationInfo(
        conversationId = id,
        packageName = "com.whatsapp",
        appLabel = "וואטסאפ",
        sender = "בדיקה",
        severity = Severity.MEDIUM,
        categories = setOf(Category.HUMILIATION),
        count = 1,
        lastFlaggedAt = System.currentTimeMillis(),
        openConversation = null,
    )
    ConversationRegistry.put(info)
    AlertNotifier.show(context, info, loud = true)
}
