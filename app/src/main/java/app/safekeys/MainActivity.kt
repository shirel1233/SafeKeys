package app.safekeys

import android.Manifest
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import app.safekeys.accessibility.ChatScreenMonitorService
import app.safekeys.alerts.DangerActivity
import app.safekeys.alerts.openTrustedAdults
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
import app.safekeys.ui.HeroCard
import app.safekeys.ui.InfoCard
import app.safekeys.ui.SafeKeysTheme
import app.safekeys.ui.SafeScreen

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.sp
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.foundation.layout.offset
class MainActivity : ComponentActivity() {

    /** Bumped on every resume so the checklist re-reads the system state. */
    private val resumeTick = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        setContent {
            var showSplash by rememberSaveable { mutableStateOf(true) }

            SafeKeysTheme {
                if (showSplash) {
                    SplashScreenView(
                        onDismiss = {
                            showSplash = false
                            if (!MonitoringRules.hasConsent(AppState.settings.value)) {
                                startActivity(Intent(this, ConsentActivity::class.java))
                            }
                        },
                    )
                } else {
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
private fun SetupScreen(tick: Int) {
    val context = LocalContext.current
    val keyboardOn = isKeyboardEnabled(context)
    val keyboardSelected = observeKeyboardSelection(context, tick)
    val listenerOn = isListenerEnabled(context)
    val accessibilityOn = isAccessibilityEnabled(context)
    val fullScreenOn = AlertNotifier.canUseFullScreenIntent(context)
    val notificationsOn = AlertNotifier.canPost(context)
    val muted = MutedConversations.count(context)

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* state refreshes on resume */ }

    val settings by AppState.settings.collectAsState()
    val adults by AppState.trustedAdults.collectAsState()

    val hasConsent = MonitoringRules.hasConsent(settings)
    val requiredSteps = listOf(keyboardSelected, notificationsOn, listenerOn, accessibilityOn)
    val nextStep = requiredSteps.indexOfFirst { !it } + 1
    var setupPage by rememberSaveable { mutableIntStateOf(nextStep) }
    val page = if (setupPage == 0) nextStep else setupPage
    val showHome = hasConsent && page == 0
    val inSetup = hasConsent && page in 1..requiredSteps.size
    var showDetails by rememberSaveable { mutableStateOf(false) }

    SafeScreen("SafeKeys", "מקלדת שעוזרת לך לחשוב רגע לפני שליחה") {
        HeroCard(
            when {
                showHome -> "ההגדרה הושלמה"
                !hasConsent -> "נתחיל בפרטיות"
                else -> "בואי נגדיר את SafeKeys"
            },
        ) {
            if (showHome) {
                Text("כשתקלידי עם SafeKeys, תוכלי לקבל הצעת ניסוח לפני השליחה.")
            } else if (inSetup) {
                Text("שלב $page מתוך ${requiredSteps.size}")
            }
        }
        if (!hasConsent) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("SafeKeys לא בודקת כלום עד שתאשרי את מסך הפרטיות.", fontWeight = FontWeight.Bold)
                    Button(onClick = {
                        context.startActivity(Intent(context, ConsentActivity::class.java))
                    }) { Text("מה SafeKeys קוראת ושומרת") }
                }
            }
        }
        if (showHome) {
            if (adults.isEmpty()) {
                InfoCard("על מי את סומכת?") {
                    Text("בחרי מראש מבוגר, ואם יקרה משהו מדאיג יופיע מיד כפתור להתקשר אליו.")
                    Button(onClick = { openTrustedAdults(context) }) { Text("לבחור מבוגר") }
                }
            } else {
                OutlinedButton(
                    onClick = { openTrustedAdults(context) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("המבוגרים שלי: ${adults.joinToString { it.name }}") }
            }
            IncognitoCard()
            OutlinedButton(
                onClick = { context.startActivity(Intent(context, SettingsActivity::class.java)) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("הגדרות") }
        }
        if (showHome) {
            OutlinedButton(
                onClick = { showDetails = !showDetails },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (showDetails) "הסתירי אפשרויות נוספות" else "אפשרויות נוספות")
            }
        }

        Step(
            visible = inSetup && page == 1,
            title = "בחרי את המקלדת שלך",
            done = keyboardSelected,
            explanation = "כדי לקבל הצעות ניסוח בזמן ההקלדה, הפעילי את SafeKeys ובחרי בה כמקלדת שלך.",
        ) {
            if (!keyboardOn) {
                Button(onClick = { context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }) {
                    Text("הפעילי את SafeKeys")
                }
            } else {
                Button(onClick = {
                    context.getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()
                }) { Text("בחרי את SafeKeys כמקלדת") }
            }
        }

        Step(
            visible = inSetup && page == 2,
            title = "קבלי התראות מ־SafeKeys",
            done = notificationsOn,
            explanation = "כדי ש-SafeKeys תוכל להתריע כשמגיעה הודעה פוגענית.",
        ) {
            Button(onClick = {
                if (Build.VERSION.SDK_INT >= 33) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    openAppNotificationSettings(context)
                }
            }) { Text("לאפשר התראות") }
        }

        Step(
            visible = inSetup && page == 3,
            title = "בדיקת הודעות שנכנסות",
            done = listenerOn,
            explanation = "SafeKeys קוראת רק התראות של וואטסאפ, טלגרם, אינסטגרם ו-SMS, " +
                    "בודקת את ההודעה האחרונה על המכשיר ולא שומרת אותה.",
        ) {
            Button(onClick = { openListenerSettings(context) }) { Text("לפתוח גישה להתראות") }
        }

        Step(
            visible = inSetup && page == 4,
            title = "בדיקה כשהשיחה פתוחה",
            done = accessibilityOn,
            explanation = "SafeKeys מזהה הודעות פוגעניות שמגיעות כשהשיחה פתוחה ומציגה התראה קטנה מעל השיחה. " +
                    "קוראת רק את אפליקציות הצ'אט, לא את שדה ההקלדה ולא סיסמאות, ולא שומרת טקסט.",
        ) {
            Text(
                "בהגדרות: נגישות ← אפליקציות שהורדו (או \"שירותים מותקנים\") ← SafeKeys ← הפעלה.",
                style = MaterialTheme.typography.bodySmall,
            )
            Button(onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
                Text("לפתוח הגדרות נגישות")
            }
        }

        Step(
            visible = showHome && showDetails,
            title = "מסך עזרה במצבי סכנה (אופציונלי)",
            done = fullScreenOn,
            explanation = "באיום, סחיטה, בקשה מינית או פגיעה עצמית יופיע מסך עזרה מלא עם 105, 100 וער\"ן 1201, " +
                    "גם כשהמסך נעול. הכפתורים רק פותחים את החייגן.",
        ) {
            Button(onClick = { openFullScreenIntentSettings(context) }) {
                Text("לאפשר התראות במסך מלא")
            }
        }

        if (inSetup) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (page > 1) {
                    OutlinedButton(onClick = { setupPage = page - 1 }) { Text("חזרה") }
                }
                Button(
                    onClick = {
                        setupPage = if (page < requiredSteps.size) page + 1 else nextStep
                    },
                    enabled = requiredSteps[page - 1],
                    modifier = Modifier.weight(1f),
                ) {
                    Text(if (page == requiredSteps.size && nextStep == 0) "למסך הבית" else "המשך")
                }
            }
            if ((page == 3 && !listenerOn) || (page == 4 && !accessibilityOn)) {
                var showHelp by rememberSaveable(page) { mutableStateOf(false) }
                OutlinedButton(onClick = { showHelp = !showHelp }) {
                    Text(if (showHelp) "הסתירי עזרה" else "המתג אפור? לחצי לעזרה")
                }
                if (showHelp) RestrictedSettingsHelp(context)
            }
        }

        if (showHome && showDetails) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("בדיקה", fontWeight = FontWeight.Bold)
                    Text("כאן אפשר להציג התראת דוגמה כדי לראות איך זה נראה. לא נשלח שום דבר.")
                    OutlinedButton(onClick = { showTestAlert(context) }, enabled = notificationsOn) {
                        Text("להציג התראה לדוגמה")
                    }
                    OutlinedButton(onClick = {
                        context.startActivity(DangerActivity.intent(context, setOf(Category.THREAT)))
                    }) {
                        Text("להציג מסך עזרה לדוגמה")
                    }
                    if (muted > 0) {
                        Text("$muted שיחות מושתקות")
                        OutlinedButton(onClick = { MutedConversations.clearAll(context) }) {
                            Text("לבטל את כל ההשתקות")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Step(
    visible: Boolean,
    title: String,
    done: Boolean,
    explanation: String,
    actions: @Composable () -> Unit,
) {
    if (!visible) return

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
            Text("1. נסי להפעיל את המתג פעם אחת. תופיע הודעה שההגדרה מוגבלת. סגרי אותה.")
            Text("2. לחצי על \"לפתוח את פרטי האפליקציה\" למטה.")
            Text("3. לחצי על ⋮ בפינה העליונה ובחרי \"אפשר הגדרות מוגבלות\" (Allow restricted settings).")
            Text("4. אשרי עם קוד הנעילה / טביעת אצבע.")
            Text("5. חזרי לכאן והפעילי שוב את הגישה להתראות ואת שירות הנגישות.")
            Text(
                "אם התקנת דרך adb מהמחשב, לרוב ההגבלה לא תופיע בכלל.",
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedButton(onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
                )
            }) { Text("לפתוח את פרטי האפליקציה") }
        }
    }
}

@Composable
private fun observeKeyboardSelection(context: Context, resumeTick: Int): Boolean {
    fun isSelected(): Boolean {
        val id = Settings.Secure.getString(
            context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD,
        ) ?: return false
        return ComponentName.unflattenFromString(id)?.packageName == context.packageName
    }

    var selected by remember(context, resumeTick) { mutableStateOf(isSelected()) }
    DisposableEffect(context, resumeTick) {
        val resolver = context.contentResolver
        val uri = Settings.Secure.getUriFor(Settings.Secure.DEFAULT_INPUT_METHOD)
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                selected = isSelected()
            }
        }
        resolver.registerContentObserver(uri, false, observer)
        selected = isSelected()
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return selected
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
@Composable
private fun SplashScreenView(onDismiss: () -> Unit) {
    var textVisible by remember { mutableStateOf(false) }
    val changaFont = remember {
        FontFamily(Font(R.font.fredoka_semibold))
    }
    // מפעיל את האנימציה מיד כשהמסך עולה
    LaunchedEffect(Unit) {
        textVisible = true
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF968CE4))
            .clickable { onDismiss() },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                painter = painterResource(id = R.drawable.splash_logo),
                contentDescription = "SafeKeys Logo",
                modifier = Modifier
                    .size(200.dp)
                    .offset(y = 24.dp), // מוריד את הלוגו למטה לכיוון הטקסט
            )

            Spacer(modifier = Modifier.height(4.dp))

            AnimatedVisibility(
                visible = textVisible,
                enter = fadeIn(animationSpec = tween(durationMillis = 800)) +
                        slideInVertically(
                            initialOffsetY = { it / 2 },
                            animationSpec = tween(durationMillis = 800),
                        ),
            ) {
                Text(
                    text = "SafeKeys",
                    color = Color(0xFFF7B8D2),
                    fontSize = 52.sp,
                    fontWeight = FontWeight.SemiBold, // אפשר לשנות ל-Medium או Normal אם תרצו דק יותר
                    fontFamily = changaFont,
                )
            }
        }
    }
}