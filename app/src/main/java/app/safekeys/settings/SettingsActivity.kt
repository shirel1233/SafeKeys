package app.safekeys.settings

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.safekeys.BuildConfig
import app.safekeys.alerts.openTrustedAdults
import app.safekeys.data.AppSettings
import app.safekeys.data.AppState
import app.safekeys.data.DailyStat
import app.safekeys.data.MonitoredAppKeys
import app.safekeys.data.SensitivityLevel
import app.safekeys.data.StatSource
import app.safekeys.detection.ClassifierProvider
import app.safekeys.detection.Severity
import app.safekeys.network.ServerConfig
import app.safekeys.network.ServerStatus
import app.safekeys.ui.InfoCard
import app.safekeys.ui.SafeKeysTheme
import app.safekeys.ui.SafeScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SafeKeysTheme { SettingsScreen() } }
    }
}

/** Ordered by how often the user needs it: people first, technical options last. */
@Composable
private fun SettingsScreen() {
    val context = LocalContext.current
    val s by AppState.settings.collectAsState()
    val mutedCount by AppState.mutedCount.collectAsState()
    val adults by AppState.trustedAdults.collectAsState()

    SafeScreen("הגדרות") {
        InfoCard("המבוגרים שלי") {
            Text(
                if (adults.isEmpty()) "עוד לא בחרת מבוגר שאת סומכת עליו."
                else adults.joinToString { it.name },
            )
            Hint("אם יקרה משהו מדאיג, יופיע מיד כפתור להתקשר אליהם.")
            OutlinedButton(onClick = { openTrustedAdults(context) }) {
                Text(if (adults.isEmpty()) "לבחור מבוגר" else "לשנות")
            }
        }

        Section("כמה התראות לקבל", SensitivityLevel.of(s.threshold).title) {
            SensitivityLevel.entries.forEach { level ->
                LevelRow(level, selected = level == SensitivityLevel.of(s.threshold)) {
                    AppState.update { it.copy(threshold = level.threshold) }
                }
            }
            Hint("בכל בחירה תקבלי התראה על איום, סחיטה, בקשה מינית או פגיעה עצמית.")
        }

        Section("איפה SafeKeys בודקת", "המקלדת, ההודעות והאפליקציות") {
            SwitchRow("לפני שאני שולחת", "הצעה לניסוח אחר כשאת כותבת במקלדת SafeKeys.", s.keyboardEnabled) { v ->
                AppState.update { it.copy(keyboardEnabled = v) }
            }
            SwitchRow("הודעות שמגיעות אליי", "בדיקה של הודעות מתוך ההתראות, כשהשיחה סגורה.", s.notificationLayerEnabled) { v ->
                AppState.update { it.copy(notificationLayerEnabled = v) }
            }
            SwitchRow("כשהשיחה פתוחה", "בדיקה של הודעות חדשות בזמן שאת בתוך השיחה.", s.screenLayerEnabled) { v ->
                AppState.update { it.copy(screenLayerEnabled = v) }
            }
            SwitchRow(
                "הודעה קטנה מעל השיחה",
                "כבוי: תקבלי התראה רגילה במקום.",
                s.overlayEnabled,
                enabled = s.screenLayerEnabled,
            ) { v -> AppState.update { it.copy(overlayEnabled = v) } }

            Text("באילו אפליקציות?", fontWeight = FontWeight.Bold)
            for (key in MonitoredAppKeys.ALL) {
                CheckRow(MonitoredAppKeys.LABELS.getValue(key), key in s.monitoredAppSet) { checked ->
                    AppState.update { cur -> cur.copy(monitoredApps = toggledApps(cur, key, checked)) }
                }
            }
            Hint("SafeKeys לא קוראת הודעות באף אפליקציה אחרת.")
        }

        IncognitoCard()

        Section("שיחות שהשתקתי", if (mutedCount == 0) "אין" else "$mutedCount") {
            Text("משיחה מושתקת לא תקבלי התראות, חוץ ממצבי סכנה.")
            if (mutedCount > 0) {
                OutlinedButton(onClick = { AppState.clearMuted() }) { Text("לבטל את כל ההשתקות") }
            }
        }

        StatsSection()

        Section("שליחה לשרת לניתוח", if (s.serverAnalysisEnabled) "פעיל" else "כבוי") {
            SwitchRow(
                "לשלוח הודעות נכנסות לניתוח בשרת",
                "רק הודעות נכנסות, אחרי הסרת פרטים מזהים. הטקסט לא נשמר בדיסק. אפשר לכבות בכל זמן.",
                s.serverAnalysisEnabled,
            ) { v ->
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
        }

        Section("פרטיות", "מה נשמר ומה לא") {
            Text("הבדיקה הבסיסית נעשית במכשיר. הטקסט של ההודעות לא נשמר במכשיר בתוך SafeKeys. ההרשאה לאינטרנט משמשת רק לשליחה לשרת הניתוח, ובלי הפעלת השליחה לא נשלח כלום.")
            OutlinedButton(onClick = {
                context.startActivity(Intent(context, ConsentActivity::class.java))
            }) { Text("מה SafeKeys קוראת ושומרת") }
        }

        Section("מתקדם", "רק אם משהו לא עובד כמו שצריך") {
            SwitchRow(
                "SafeKeys מתבלבלת בין ההודעות שלי לשל אחרים",
                "הפעילי אם הטלפון בעברית והאפליקציה באנגלית, או להפך.",
                s.flipChatSides,
                enabled = s.screenLayerEnabled,
            ) { v -> AppState.update { it.copy(flipChatSides = v) } }
            DictionaryOptions(context)
        }
    }
}

private fun toggledApps(s: AppSettings, key: String, checked: Boolean): String {
    val set = s.monitoredAppSet.toMutableSet()
    if (checked) set.add(key) else set.remove(key)
    return MonitoredAppKeys.ALL.filter { it in set }.joinToString(",")
}

@Composable
private fun LevelRow(level: SensitivityLevel, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(12.dp))
        Column(Modifier.weight(1f)) {
            Text(level.title, fontWeight = FontWeight.Bold)
            Hint(level.description)
        }
    }
}

@Composable
private fun Hint(text: String) = Text(text, style = MaterialTheme.typography.bodySmall)

@Composable
private fun StatsSection() {
    var stats by remember { mutableStateOf<List<DailyStat>?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        stats = withContext(Dispatchers.IO) { AppState.statsForLastDays(7) }
    }

    Section("הסיכום שלי", "7 הימים האחרונים") {
        val list = stats
        if (list == null) {
            Text("טוען…")
        } else {
            val incoming = list.filter { it.source != StatSource.KEYBOARD }
            fun count(sev: Severity) = incoming.filter { it.severity == sev.rank }.sumOf { it.count }
            val outgoing = list.filter { it.source == StatSource.KEYBOARD }.sumOf { it.count }
            Text("הודעות שקיבלת: ${count(Severity.LOW)} לא נעימות · ${count(Severity.MEDIUM)} פוגעות · ${count(Severity.HIGH)} מדאיגות")
            Text("הצעות ניסוח לפני שליחה: $outgoing")
            Text(
                "נשמרים רק מספרים, בלי הודעות ובלי שמות.",
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedButton(onClick = {
                AppState.clearStats()
                scope.launch { stats = emptyList() }
            }) { Text("למחוק את הסיכום") }
        }
    }
}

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
    OutlinedButton(onClick = {
        scope.launch {
            val n = withContext(Dispatchers.IO) { ClassifierProvider.reload(context) }
            count = n
            Toast.makeText(context, "המילון נטען מחדש ($n)", Toast.LENGTH_SHORT).show()
        }
    }) { Text("לטעון את המילון מחדש") }
}

@Composable
private fun Section(title: String, summary: String, content: @Composable () -> Unit) {
    val expanded = rememberSaveable { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable { expanded.value = !expanded.value }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Hint(summary)
            }
            Text(
                if (expanded.value) "סגירה" else "פתיחה",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelLarge,
            )
        }
        if (expanded.value) {
            Column(
                Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) { content() }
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
            Text(label, fontWeight = FontWeight.Bold)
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
