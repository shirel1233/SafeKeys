package app.safekeys.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.safekeys.data.AppState
import app.safekeys.data.MonitoringRules
import app.safekeys.incognito.Incognito
import kotlinx.coroutines.delay

/** Incognito status and controls, shown on the main screen and in settings. */
@OptIn(ExperimentalLayoutApi::class)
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

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = if (on) CardDefaults.cardColors(containerColor = Color(0xFF2B2B33), contentColor = Color.White)
        else CardDefaults.cardColors(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("מצב Incognito", fontWeight = FontWeight.Bold)
            if (on) {
                Text("הניטור מושהה ${Incognito.untilText(s.incognitoUntil)}. המקלדת וההתראות לא מנתחות כלום.")
                Button(onClick = { Incognito.stop(context) }) { Text("חזור לניטור") }
            } else {
                Text("משהה את כל הניטור לזמן קצר. אפשר גם מהלחצן בהגדרות המהירות (Quick Settings).")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((label, duration) in Incognito.DURATIONS) {
                        OutlinedButton(onClick = { Incognito.start(context, duration) }) { Text(label) }
                    }
                }
            }
            Text(
                "במצב Incognito גם מצבי סכנה לא יזוהו.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
