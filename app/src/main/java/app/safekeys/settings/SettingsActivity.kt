package app.safekeys.settings

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.CardDefaults
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.safekeys.data.AppSettings
import app.safekeys.data.AppState
import app.safekeys.data.DailyStat
import app.safekeys.data.MonitoredAppKeys
import app.safekeys.data.StatSource
import app.safekeys.detection.ClassifierProvider
import app.safekeys.detection.Severity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(
                primary = Color(0xFF642B87),
                background = Color(0xFFFBF7FF),
                onBackground = Color(0xFF302139),
                surface = Color.White,
                surfaceContainerHighest = Color.White,
                surfaceVariant = Color.White,
                primaryContainer = Color(0xFFF0E5FC),
                onPrimaryContainer = Color(0xFF302139),
            )) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) { SettingsScreen() }
            }
        }
    }
}

@Composable
private fun SettingsScreen() {
    val context = LocalContext.current
    val s by AppState.settings.collectAsState()
    val mutedCount by AppState.mutedCount.collectAsState()

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("הגדרות", style = MaterialTheme.typography.headlineMedium)

            IncognitoCard()

            Section("רגישות") {
                SensitivitySlider(s.threshold)
                Text(
                    "רגישות והשתקה לא מסתירות מצבי סכנה (איום, סחיטה, בקשה מינית, פגיעה עצמית).",
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Section("מה מנוטר") {
                SwitchRow("מקלדת: אזהרה לפני שליחה", s.keyboardEnabled) { v ->
                    AppState.update { it.copy(keyboardEnabled = v) }
                }
                SwitchRow("הודעות נכנסות מהתראות", s.notificationLayerEnabled) { v ->
                    AppState.update { it.copy(notificationLayerEnabled = v) }
                }
                SwitchRow("הודעות נכנסות בשיחה הפתוחה", s.screenLayerEnabled) { v ->
                    AppState.update { it.copy(screenLayerEnabled = v) }
                }
                SwitchRow("באנר קטן מעל השיחה", s.overlayEnabled, enabled = s.screenLayerEnabled) { v ->
                    AppState.update { it.copy(overlayEnabled = v) }
                }
                SwitchRow("האפליקציות שלי בשפה אחרת מהטלפון", s.flipChatSides, enabled = s.screenLayerEnabled) { v ->
                    AppState.update { it.copy(flipChatSides = v) }
                }
                Text(
                    "הפעל אם, למשל, הטלפון בעברית אבל וואטסאפ באנגלית, ו-SafeKeys מתבלבל בין הודעות שלך להודעות שקיבלת.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Section("אפליקציות") {
                for (key in MonitoredAppKeys.ALL) {
                    CheckRow(MonitoredAppKeys.LABELS.getValue(key), key in s.monitoredAppSet) { checked ->
                        AppState.update { cur -> cur.copy(monitoredApps = toggledApps(cur, key, checked)) }
                    }
                }
                Text("SafeKeys לא קורא אף אפליקציה אחרת.", style = MaterialTheme.typography.bodySmall)
            }

            Section("שיחות מושתקות") {
                Text(if (mutedCount == 0) "אין שיחות מושתקות." else "$mutedCount שיחות מושתקות.")
                if (mutedCount > 0) {
                    OutlinedButton(onClick = { AppState.clearMuted() }) { Text("בטל את כל ההשתקות") }
                }
            }

            StatsSection()

            DictionarySection(context)

            Section("פרטיות") {
                Text(
                    "אין הרשאת אינטרנט. לא נשמר טקסט של הודעות. גיבוי לענן כבוי.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedButton(onClick = {
                    context.startActivity(Intent(context, ConsentActivity::class.java))
                }) { Text("מה SafeKeys קורא ושומר") }
            }
        }
    }
}

private fun toggledApps(s: AppSettings, key: String, checked: Boolean): String {
    val set = s.monitoredAppSet.toMutableSet()
    if (checked) set.add(key) else set.remove(key)
    return MonitoredAppKeys.ALL.filter { it in set }.joinToString(",")
}

@Composable
private fun SensitivitySlider(current: Float) {
    var value by remember(current) { mutableFloatStateOf(current) }
    Text(
        when {
            value <= 0.4f -> "רגיש מאוד: יותר התראות, גם על דברים קלים"
            value >= 0.7f -> "רגיש פחות: רק דברים ברורים"
            else -> "רגיל"
        },
    )
    Slider(
        value = value,
        onValueChange = { value = it },
        onValueChangeFinished = { AppState.update { s -> s.copy(threshold = value) } },
        valueRange = 0.3f..0.9f,
        steps = 5,
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("יותר התראות", style = MaterialTheme.typography.bodySmall)
        Text("פחות התראות", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun StatsSection() {
    var stats by remember { mutableStateOf<List<DailyStat>?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        stats = withContext(Dispatchers.IO) { AppState.statsForLastDays(7) }
    }

    Section("סטטיסטיקה (7 ימים אחרונים)") {
        val list = stats
        if (list == null) {
            Text("טוען…")
        } else {
            val incoming = list.filter { it.source != StatSource.KEYBOARD }
            fun count(sev: Severity) = incoming.filter { it.severity == sev.rank }.sumOf { it.count }
            val outgoing = list.filter { it.source == StatSource.KEYBOARD }.sumOf { it.count }
            Text("הודעות נכנסות שזוהו: נמוכה ${count(Severity.LOW)} · בינונית ${count(Severity.MEDIUM)} · גבוהה ${count(Severity.HIGH)}")
            Text("אזהרות לפני שליחה: $outgoing")
            Text(
                "נשמרים רק מספרים לפי יום ורמה. בלי טקסט, בלי שמות.",
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedButton(onClick = {
                AppState.clearStats()
                scope.launch { stats = emptyList() }
            }) { Text("מחק סטטיסטיקה") }
        }
    }
}

@Composable
private fun DictionarySection(context: Context) {
    var count by remember { mutableIntStateOf(-1) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        count = withContext(Dispatchers.IO) { ClassifierProvider.entryCount(context) }
    }

    Section("מילון") {
        Text(if (count < 0) "טוען…" else "$count מילים וביטויים במילון, בנוסף לדפוסים מובנים.")
        Text(
            "אפשר להוסיף מילים בלי לבנות את האפליקציה מחדש: קובץ ${ClassifierProvider.EXTRA_FILE_NAME} " +
                    "בתיקייה:\n${ClassifierProvider.extraFile(context)?.absolutePath ?: "(לא זמין)"}\n" +
                    "באותו פורמט של המילון הראשי (רמה|קטגוריה|מילה).",
            style = MaterialTheme.typography.bodySmall,
        )
        OutlinedButton(onClick = {
            scope.launch {
                val n = withContext(Dispatchers.IO) { ClassifierProvider.reload(context) }
                count = n
                Toast.makeText(context, "המילון נטען מחדש ($n)", Toast.LENGTH_SHORT).show()
            }
        }) { Text("טען מילון מחדש") }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    val expanded = rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable { expanded.value = !expanded.value }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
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
private fun SwitchRow(label: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Text(label)
    }
}
