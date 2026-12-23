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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.core.app.NotificationManagerCompat
import app.safekeys.accessibility.ChatScreenMonitorService
import app.safekeys.alerts.HelpActions
import app.safekeys.alerts.openTrustedAdults
import app.safekeys.data.AppState
import app.safekeys.data.MonitoringRules
import app.safekeys.data.TrustedAdult
import app.safekeys.settings.ConsentActivity
import app.safekeys.settings.IncognitoCard
import app.safekeys.settings.SettingsActivity
import app.safekeys.notifications.AlertNotifier
import app.safekeys.notifications.NotificationMonitorService
import app.safekeys.ui.BigButton
import app.safekeys.ui.BottomPanel
import app.safekeys.ui.BrandFontFamily
import app.safekeys.ui.BrandText
import app.safekeys.ui.InfoCard
import app.safekeys.ui.PinkButton
import app.safekeys.ui.QuietButton
import app.safekeys.ui.SafeKeysTheme
import app.safekeys.ui.SafeScreen
import app.safekeys.ui.SkCardBorder
import app.safekeys.ui.SkOk
import app.safekeys.ui.SkOkText
import app.safekeys.ui.SkOff
import app.safekeys.ui.SkOffText
import app.safekeys.ui.SkPinkBorder
import app.safekeys.ui.SkPinkText
import app.safekeys.ui.SkTextSecondary
import app.safekeys.ui.SkTonal
import app.safekeys.ui.SkTonalText
import kotlinx.coroutines.delay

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
    val notificationsOn = AlertNotifier.canPost(context)

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* state refreshes on resume */ }

    val settings by AppState.settings.collectAsState()
    val adults by AppState.trustedAdults.collectAsState()

    // Re-check every 30 s so an expired Incognito period shows as off.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(settings.incognitoUntil) {
        while (true) {
            now = System.currentTimeMillis()
            delay(30_000)
        }
    }

    val hasConsent = MonitoringRules.hasConsent(settings)
    val incognitoOn = MonitoringRules.isIncognito(settings, now)
    val requiredSteps = listOf(keyboardSelected, notificationsOn, listenerOn, accessibilityOn)
    // 0 when every check is on; otherwise the first check that is off (1..4).
    val nextStep = requiredSteps.indexOfFirst { !it } + 1
    var setupPage by rememberSaveable { mutableIntStateOf(nextStep) }
    val inSetup = hasConsent && setupPage in 1..requiredSteps.size
    val showHome = hasConsent && !inSetup
    var showHelp by rememberSaveable(setupPage) { mutableStateOf(false) }
    var showEmergency by rememberSaveable { mutableStateOf(false) }

    SafeScreen(if (inSetup) "בואי נגדיר את SafeKeys" else "SafeKeys") {
        if (!hasConsent) {
            InfoCard("נתחיל בפרטיות") {
                BrandText("SafeKeys לא בודקת כלום עד שתאשרי את מסך הפרטיות.")
                BigButton("מה SafeKeys קוראת ושומרת", main = true) {
                    context.startActivity(Intent(context, ConsentActivity::class.java))
                }
            }
        }

        if (showHome) {
            if (!incognitoOn) {
                HomeStatus(missing = nextStep, onFix = { setupPage = nextStep })
            }
            PinkButton("אני צריכה עזרה עכשיו") { showEmergency = true }
            InfoCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    BrandText("המבוגרים שלי", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (adults.isNotEmpty()) {
                        TextButton(
                            onClick = { openTrustedAdults(context) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) { Text("עריכה") }
                    }
                }
                if (adults.isEmpty()) {
                    BrandText("עוד לא בחרת. מבוגר שתבחרי יופיע כאן עם כפתור להתקשר.", fontSize = 16.sp, color = SkTextSecondary)
                    BigButton("לבחור מבוגר", main = false) { openTrustedAdults(context) }
                } else {
                    adults.forEach { adult ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            BrandText(adult.name, fontSize = 17.sp)
                            Button(
                                onClick = { HelpActions.dial(context, adult.phone) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .semantics { contentDescription = "להתקשר ל${adult.name}" },
                                shape = RoundedCornerShape(24.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = SkTonal, contentColor = SkTonalText),
                            ) { Text("להתקשר", fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }
            IncognitoCard()
            BigButton("הגדרות ואפשרויות נוספות", main = false) {
                context.startActivity(Intent(context, SettingsActivity::class.java))
            }
        }

        if (inSetup) {
            BrandText("שלב $setupPage מתוך ${requiredSteps.size}", fontSize = 15.sp, color = SkTextSecondary)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                requiredSteps.indices.forEach { i ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (i < setupPage) MaterialTheme.colorScheme.primary else SkCardBorder),
                    )
                }
            }

            Step(
                visible = setupPage == 1,
                title = "בחרי את המקלדת שלך",
                done = keyboardSelected,
                explanation = "כדי לקבל הצעות ניסוח בזמן ההקלדה, הפעילי את SafeKeys ובחרי בה כמקלדת שלך.",
            ) {
                if (!keyboardOn) {
                    BigButton("הפעילי את SafeKeys", main = true) {
                        context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
                    }
                } else {
                    BigButton("בחרי את SafeKeys כמקלדת", main = true) {
                        context.getSystemService(InputMethodManager::class.java)?.showInputMethodPicker()
                    }
                }
            }

            Step(
                visible = setupPage == 2,
                title = "קבלי התראות מ־SafeKeys",
                done = notificationsOn,
                explanation = "כדי ש-SafeKeys תוכל להתריע כשמגיעה הודעה פוגענית.",
            ) {
                BigButton("לאפשר התראות", main = true) {
                    if (Build.VERSION.SDK_INT >= 33) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        openAppNotificationSettings(context)
                    }
                }
            }

            Step(
                visible = setupPage == 3,
                title = "בדיקת הודעות שנכנסות",
                done = listenerOn,
                explanation = "SafeKeys קוראת רק התראות של וואטסאפ, טלגרם, אינסטגרם ו-SMS, " +
                        "בודקת את ההודעה האחרונה על המכשיר ולא שומרת אותה.",
            ) {
                BigButton("לפתוח גישה להתראות", main = true) { openListenerSettings(context) }
            }

            Step(
                visible = setupPage == 4,
                title = "בדיקה כשהשיחה פתוחה",
                done = accessibilityOn,
                explanation = "SafeKeys מזהה הודעות פוגעניות שמגיעות כשהשיחה פתוחה ומציגה התראה קטנה מעל השיחה. " +
                        "קוראת רק את אפליקציות הצ'אט, לא את שדה ההקלדה ולא סיסמאות, ולא שומרת טקסט.",
            ) {
                BrandText(
                    "בהגדרות: נגישות ← אפליקציות שהורדו (או \"שירותים מותקנים\") ← SafeKeys ← הפעלה.",
                    fontSize = 14.sp,
                )
                BigButton("לפתוח הגדרות נגישות", main = true) {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
            }

            if ((setupPage == 3 && !listenerOn) || (setupPage == 4 && !accessibilityOn)) {
                QuietButton(if (showHelp) "הסתירי עזרה" else "המתג אפור? לחצי לעזרה") { showHelp = !showHelp }
                if (showHelp) RestrictedSettingsHelp(context)
            }

            OutlinedButton(
                onClick = {
                    setupPage = if (setupPage < requiredSteps.size) setupPage + 1 else nextStep
                },
                enabled = requiredSteps[setupPage - 1],
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Color.White,
                    contentColor = MaterialTheme.colorScheme.primary,
                ),
            ) {
                BrandText(
                    if (setupPage == requiredSteps.size && nextStep == 0) "למסך הבית" else "המשך",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
            }
            if (setupPage > 1) {
                QuietButton("חזרה") { setupPage = setupPage - 1 }
            }
        }
    }

    if (showEmergency) {
        EmergencyDialog(adults = adults, onDismiss = { showEmergency = false })
    }
}

/** Live status at the top of home: working, or the first check that is off with a fix button. */
@Composable
private fun HomeStatus(missing: Int, onFix: () -> Unit) {
    if (missing == 0) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = SkOk,
            contentColor = SkOkText,
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ShieldIcon(color = SkOkText)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    BrandText("SafeKeys פועלת", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    BrandText("בודקת מה שאת כותבת\nומה ששולחים לך", fontSize = 16.sp)
                }
            }
        }
    } else {
        val (hint, action) = missingHint(missing)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = SkOff,
            contentColor = SkOffText,
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    BrandText("חלק מהבדיקה כבוי", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    BrandText(hint, fontSize = 16.sp)
                }
                Button(
                    onClick = onFix,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    shape = RoundedCornerShape(26.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SkOffText, contentColor = Color.White),
                ) {
                    BrandText(action, fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** What is off and the button that fixes it, for check 1..4 (same order as the setup steps). */
private fun missingHint(step: Int): Pair<String, String> = when (step) {
    1 -> "המקלדת לא נבחרה, לכן מה שאת כותבת לא נבדק" to "לבחור את מקלדת SafeKeys"
    2 -> "ההתראות כבויות, לכן לא תקבלי התראה על הודעה פוגענית" to "לאפשר התראות"
    3 -> "לא נבדקות הודעות שנכנסות" to "לפתוח גישה להתראות"
    else -> "לא נבדקת השיחה כשהיא פתוחה" to "לפתוח הגדרות נגישות"
}

@Composable
private fun ShieldIcon(color: Color) {
    Canvas(modifier = Modifier.size(48.dp)) {
        val w = size.width
        val h = size.height
        val shield = Path().apply {
            moveTo(w * 0.5f, h * 0.125f)
            lineTo(w * 0.833f, h * 0.25f)
            lineTo(w * 0.833f, h * 0.5f)
            lineTo(w * 0.5f, h * 0.958f)
            lineTo(w * 0.167f, h * 0.5f)
            lineTo(w * 0.167f, h * 0.25f)
            close()
        }
        val check = Path().apply {
            moveTo(w * 0.354f, h * 0.5f)
            lineTo(w * 0.458f, h * 0.604f)
            lineTo(w * 0.646f, h * 0.396f)
        }
        val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawPath(path = shield, color = color, style = stroke)
        drawPath(path = check, color = color, style = stroke)
    }
}

/** Dialer panel for "אני צריכה עזרה עכשיו". Each button only opens the dialer. */
@Composable
private fun EmergencyDialog(adults: List<TrustedAdult>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            modifier = Modifier.fillMaxSize().background(Color(0xFF6E6277)),
            contentAlignment = Alignment.BottomCenter,
        ) {
            BottomPanel(title = "את לא לבד. למי להתקשר?") {
                adults.forEach { adult ->
                    BigButton("להתקשר ל${adult.name}", main = true) { HelpActions.dial(context, adult.phone) }
                }
                NumberButton("105", "פגיעה ברשת: איום, סחיטה, הפצת תמונות") { HelpActions.dial(context, "105") }
                NumberButton("ער״ן 1201", "לדבר עם מישהו כשקשה") { HelpActions.dial(context, "1201") }
                NumberButton("100 משטרה", "כשיש סכנה מיידית", pink = true) { HelpActions.dial(context, "100") }
                BrandText(
                    "הכפתור פותח את החייגן. את מחליטה אם לחייג.",
                    fontSize = 14.sp,
                    color = SkTextSecondary,
                    textAlign = TextAlign.Center,
                )
                QuietButton("סגירה", onDismiss)
            }
        }
    }
}

@Composable
private fun NumberButton(label: String, hint: String, pink: Boolean = false, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(2.dp, if (pink) SkPinkBorder else MaterialTheme.colorScheme.primary),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Color.White,
            contentColor = if (pink) SkPinkText else MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            BrandText(label, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            BrandText(hint, fontSize = 14.sp, textAlign = TextAlign.Center)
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

    InfoCard {
        BrandText(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        BrandText(
            if (done) "פעיל" else "נדרשת הפעלה",
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = if (done) SkOkText else SkPinkText,
        )
        BrandText(explanation, fontSize = 16.sp)
        if (!done) actions()
    }
}

@Composable
private fun RestrictedSettingsHelp(context: Context) {
    InfoCard("המתג אפור? \"הגדרה מוגבלת\"") {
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

private fun openAppNotificationSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
    )
}

@Composable
private fun SplashScreenView(onDismiss: () -> Unit) {
    var textVisible by remember { mutableStateOf(false) }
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
                    fontFamily = BrandFontFamily,
                )
            }
        }
    }
}
