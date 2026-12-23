package app.safekeys.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.safekeys.data.AppState
import app.safekeys.data.MonitoringRules
import app.safekeys.incognito.Incognito
import app.safekeys.ui.BigButton
import app.safekeys.ui.BottomPanel
import app.safekeys.ui.BrandText
import app.safekeys.ui.QuietButton
import app.safekeys.ui.SkCardBorder
import app.safekeys.ui.SkPrivate
import app.safekeys.ui.SkTextSecondary
import kotlinx.coroutines.delay

/** Incognito status and controls, shown on the main screen and in settings. */
@Composable
fun IncognitoCard() {
    val context = LocalContext.current
    val s by AppState.settings.collectAsState()

    // Re-check every 30 s so an expired Incognito period shows as off.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(s.incognitoUntil) {
        while (true) {
            now = System.currentTimeMillis()
            delay(30_000)
        }
    }
    val on = MonitoringRules.isIncognito(s, now)
    var choosing by rememberSaveable { mutableStateOf(false) }

    if (on) {
        // Active: a dark card with the end time and the one action to turn it off.
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = SkPrivate, contentColor = Color.White),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("מצב פרטי פועל", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                BrandText(
                    "הבדיקה מושהית ${Incognito.untilText(s.incognitoUntil)}. גם במצבי סכנה לא תקבלי התראה.",
                    fontSize = 16.sp,
                )
                Button(
                    onClick = { Incognito.stop(context) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    shape = RoundedCornerShape(26.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = SkPrivate),
                ) { Text("להפעיל את הבדיקה שוב", fontWeight = FontWeight.Bold) }
            }
        }
    } else {
        // Off: a white card with a time picker button.
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, SkCardBorder),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("מצב פרטי", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("הפסקה מהבדיקה לזמן קצר", fontSize = 14.sp, color = SkTextSecondary)
                }
                OutlinedButton(
                    onClick = { choosing = true },
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                ) { Text("בחירת זמן", fontWeight = FontWeight.Bold) }
            }
        }
    }

    if (choosing) {
        DurationDialog(
            onPick = { duration ->
                Incognito.start(context, duration)
                choosing = false
            },
            onDismiss = { choosing = false },
        )
    }
}

/** Bottom panel that asks how long to pause monitoring. */
@Composable
private fun DurationDialog(onPick: (Long?) -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            modifier = Modifier.fillMaxSize().background(Color(0xFF6E6277)),
            contentAlignment = Alignment.BottomCenter,
        ) {
            BottomPanel(title = "לכמה זמן להפסיק את הבדיקה?") {
                for ((label, duration) in Incognito.DURATIONS) {
                    BigButton(label, main = false) { onPick(duration) }
                }
                Text(
                    "שימי לב: במצב פרטי לא תקבלי התראה גם במצבי סכנה.",
                    style = MaterialTheme.typography.bodySmall,
                )
                QuietButton("ביטול", onDismiss)
            }
        }
    }
}
