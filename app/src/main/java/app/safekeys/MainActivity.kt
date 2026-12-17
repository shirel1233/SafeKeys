package app.safekeys

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import app.safekeys.accessibility.ChatScreenMonitorService
import app.safekeys.alerts.DangerActivity
import app.safekeys.data.AppState
import app.safekeys.data.MonitoringRules
import app.safekeys.settings.ConsentActivity
import app.safekeys.settings.IncognitoCard
import app.safekeys.settings.SettingsActivity
import app.safekeys.detection.Category
import app.safekeys.detection.Severity
import app.safekeys.notifications.AlertNotifier
import app.safekeys.notifications.ConversationIds
import app.safekeys.notifications.ConversationInfo
import app.safekeys.notifications.ConversationRegistry
import app.safekeys.notifications.MutedConversations
import app.safekeys.notifications.NotificationMonitorService

private val SetupColors = lightColorScheme(
    primary = Color(0xFF642B87),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF0E5FC),
    onPrimaryContainer = Color(0xFF302139),
    secondaryContainer = Color(0xFFFCE4EF),
    onSecondaryContainer = Color(0xFF532340),
    background = Color(0xFFFBF7FF),
    onBackground = Color(0xFF302139),
    surface = Color.White,
    onSurface = Color(0xFF302139),
    surfaceVariant = Color.White,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color.White,
    onSurfaceVariant = Color(0xFF59465F),
    outline = Color(0xFF806986),
)

class MainActivity : ComponentActivity() {

    /** Bumped on every resume so the checklist re-reads the system state. */
    private val resumeTick = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!MonitoringRules.hasConsent(AppState.settings.value)) {
            // First run: explain what is read and stored before anything else.
            startActivity(Intent(this, ConsentActivity::class.java))
        }
        setContent {
            MaterialTheme(
                colorScheme = SetupColors,
                shapes = MaterialTheme.shapes.copy(medium = RoundedCornerShape(18.dp)),
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    SetupScreen(resumeTick.intValue)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTick.intValue++
    }
}

@Composable
private fun SetupScreen(@Suppress("UNUSED_PARAMETER") tick: Int) {
    val context = LocalContext.current
    val keyboardOn = isKeyboardEnabled(context)
    val listenerOn = isListenerEnabled(context)
    val accessibilityOn = isAccessibilityEnabled(context)
    val fullScreenOn = AlertNotifier.canUseFullScreenIntent(context)
    val notificationsOn = AlertNotifier.canPost(context)
    val muted = MutedConversations.count(context)

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* state refreshes on resume */ }

    val settings by AppState.settings.collectAsState()

    val completedSteps = listOf(keyboardOn, notificationsOn, listenerOn, accessibilityOn, fullScreenOn)
        .count { it }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "SafeKeys",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    "מקלדת שעוזרת לך לחשוב רגע לפני שליחה",
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (keyboardOn) "המקלדת מופעלת במכשיר" else "בואי נפעיל את המקלדת",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text("$completedSteps מתוך 5 שלבי הגדרה הושלמו")
                }
            }
            if (!MonitoringRules.hasConsent(settings)) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("הניטור כבוי עד שתאשר את מסך הפרטיות.", fontWeight = FontWeight.Bold)
                        Button(onClick = {
                            context.startActivity(Intent(context, ConsentActivity::class.java))
                        }) { Text("מה SafeKeys קורא ושומר") }
                    }
                }
            }
            IncognitoCard()
            OutlinedButton(
                onClick = { context.startActivity(Intent(context, SettingsActivity::class.java)) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("הגדרות: רגישות, אפליקציות, סטטיסטיקה ומילון") }
            Text(
                "כל הניתוח מתבצע על המכשיר. לאפליקציה אין הרשאת אינטרנט, " +
                        "תוכן ההודעות לא נשמר, ובשדות סיסמה, מספרים וטלפון לא מתבצע ניתוח.",
            )

            Text(
                "שלבי ההגדרה",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Step(
                title = "1. מקלדת SafeKeys",
                done = keyboardOn,
                explanation = "מזהה ניסוחים פוגעניים לפני שאתה שולח ומציעה ניסוח רך יותר. לא חוסמת שליחה.",
            ) {
                Button(onClick = { context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }) {
                    Text("פתח הגדרות מקלדת")
                }
                OutlinedButton(onClick = {
                    context.getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()
                }) { Text("בחר מקלדת") }
            }

            Step(
                title = "2. הרשאה להציג התראות",
                done = notificationsOn,
                explanation = "כדי ש-SafeKeys יוכל להתריע כשמגיעה הודעה פוגענית.",
            ) {
                Button(onClick = {
                    if (Build.VERSION.SDK_INT >= 33) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        openAppNotificationSettings(context)
                    }
                }) { Text("אפשר התראות") }
            }

            Step(
                title = "3. גישה להתראות (הודעות נכנסות)",
                done = listenerOn,
                explanation = "SafeKeys קורא רק התראות של וואטסאפ, טלגרם, אינסטגרם ו-SMS, " +
                        "בודק את ההודעה האחרונה על המכשיר ולא שומר אותה.",
            ) {
                Button(onClick = { openListenerSettings(context) }) { Text("פתח גישה להתראות") }
            }

            Step(
                title = "4. שירות נגישות (השיחה הפתוחה)",
                done = accessibilityOn,
                explanation = "מזהה הודעות פוגעניות שמגיעות כשהשיחה פתוחה ומציג התראה קטנה מעל השיחה. " +
                        "קורא רק את 4 אפליקציות הצ'אט, לא את שדה ההקלדה ולא סיסמאות, ולא שומר טקסט.",
            ) {
                Text(
                    "בהגדרות: נגישות ← אפליקציות שהורדו (או \"שירותים מותקנים\") ← SafeKeys ← הפעל.",
                    style = MaterialTheme.typography.bodySmall,
                )
                Button(onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
                    Text("פתח הגדרות נגישות")
                }
            }

            Step(
                title = "5. מסך עזרה במצבי סכנה",
                done = fullScreenOn,
                explanation = "באיום, סחיטה, בקשה מינית או פגיעה עצמית יופיע מסך עזרה מלא עם 105, 100 וער\"ן 1201, " +
                        "גם כשהמסך נעול. הכפתורים רק פותחים את החייגן.",
            ) {
                Button(onClick = { openFullScreenIntentSettings(context) }) {
                    Text("אפשר התראות במסך מלא")
                }
            }

            if (!listenerOn || !accessibilityOn) {
                RestrictedSettingsHelp(context)
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("בדיקה", fontWeight = FontWeight.Bold)
                    Text("מציג התראת דוגמה כדי לראות איך זה נראה. לא נשלח שום דבר.")
                    OutlinedButton(onClick = { showTestAlert(context) }, enabled = notificationsOn) {
                        Text("הצג התראת בדיקה")
                    }
                    OutlinedButton(onClick = {
                        context.startActivity(DangerActivity.intent(context, setOf(Category.THREAT)))
                    }) {
                        Text("הצג מסך עזרה לדוגמה")
                    }
                    if (muted > 0) {
                        Text("$muted שיחות מושתקות")
                        OutlinedButton(onClick = { MutedConversations.clearAll(context) }) {
                            Text("בטל את כל ההשתקות")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Step(
    title: String,
    done: Boolean,
    explanation: String,
    actions: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    title,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (done) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = if (done) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSecondaryContainer,
                ) {
                    Text(
                        if (done) "פעיל" else "נדרשת הפעלה",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
            Text(explanation, style = MaterialTheme.typography.bodySmall)
            if (!done) actions()
        }
    }
}

@Composable
private fun RestrictedSettingsHelp(context: Context) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("המתג אפור? \"הגדרה מוגבלת\"", fontWeight = FontWeight.Bold)
            Text(
                "מאנדרואיד 13, אפליקציה שהותקנה מקובץ APK ולא מחנות לא יכולה לקבל גישה להתראות " +
                        "או לנגישות עד שמאשרים זאת ידנית. כך מאשרים:",
            )
            Text("1. נסה להפעיל את המתג פעם אחת. תופיע הודעה שההגדרה מוגבלת. סגור אותה.")
            Text("2. לחץ על \"פתח את פרטי האפליקציה\" למטה.")
            Text("3. לחץ על ⋮ בפינה העליונה ובחר \"אפשר הגדרות מוגבלות\" (Allow restricted settings).")
            Text("4. אשר עם קוד הנעילה / טביעת אצבע.")
            Text("5. חזור לכאן והפעל שוב את הגישה להתראות ואת שירות הנגישות.")
            Text(
                "אם התקנת דרך adb מהמחשב, לרוב ההגבלה לא תופיע בכלל.",
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedButton(onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
                )
            }) { Text("פתח את פרטי האפליקציה") }
        }
    }
}

private fun isKeyboardEnabled(context: Context): Boolean =
    context.getSystemService(InputMethodManager::class.java)
        ?.enabledInputMethodList
        ?.any { it.packageName == context.packageName } == true

private fun isListenerEnabled(context: Context): Boolean =
    NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

private fun isAccessibilityEnabled(context: Context): Boolean {
    val ours = ComponentName(context, ChatScreenMonitorService::class.java)
    val enabled = Settings.Secure.getString(
        context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
    ) ?: return false
    return enabled.split(':').any { ComponentName.unflattenFromString(it) == ours }
}

private fun openListenerSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= 30) {
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
            Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
            ComponentName(context, NotificationMonitorService::class.java).flattenToString(),
        )
    } else {
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    }
    try {
        context.startActivity(intent)
    } catch (e: Exception) {
        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }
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

private fun openAppNotificationSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
    )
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
