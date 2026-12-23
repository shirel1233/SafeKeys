package app.safekeys.settings

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.sp
import app.safekeys.data.AppState
import app.safekeys.data.TrustedAdult
import app.safekeys.ui.BigButton
import app.safekeys.ui.BrandText
import app.safekeys.ui.HeroCard
import app.safekeys.ui.InfoCard
import app.safekeys.ui.QuietButton
import app.safekeys.ui.SafeKeysTheme
import app.safekeys.ui.SafeScreen
import app.safekeys.ui.SkTextSecondary

/** Choose in advance who the help screens offer to call. */
class TrustedAdultsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SafeKeysTheme { TrustedAdultsScreen(onDone = { finish() }) } }
    }
}

@Composable
private fun TrustedAdultsScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val adults by AppState.trustedAdults.collectAsState()
    var manual by rememberSaveable { mutableStateOf(false) }

    // The system contact picker gives access only to the number that was picked,
    // so the app does not need permission to read the whole contact list.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && uri != null) {
            val picked = readContact(context, uri)
            if (picked == null) toast(context, "לא מצאתי מספר טלפון תקין. אפשר להקליד אותו ידנית.")
            else save(context, picked)
        }
    }

    SafeScreen("המבוגרים שלי", onBack = onDone) {
        HeroCard("על מי את סומכת?") {
            Text("בחרי מבוגר שאת מרגישה בטוחה לדבר איתו: הורה, אחות גדולה, מורה או יועצת.")
            Text("אם יקרה משהו מדאיג, יופיע מיד כפתור להתקשר אליו.")
        }

        if (adults.isNotEmpty()) {
            InfoCard("מי שבחרת") {
                adults.forEach { adult ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(adult.name, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Text(adult.phone, fontSize = 14.sp, color = SkTextSecondary)
                        }
                        TextButton(onClick = { AppState.removeTrustedAdult(adult.phone) }) {
                            Text("הסרה", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        if (adults.size < TrustedAdult.MAX) {
            BigButton("לבחור מאנשי הקשר", main = adults.isEmpty()) {
                try {
                    picker.launch(Intent(Intent.ACTION_PICK, Phone.CONTENT_URI))
                } catch (_: ActivityNotFoundException) {
                    manual = true
                }
            }
            if (manual) ManualEntry(onSaved = { manual = false })
            else QuietButton("להקליד שם ומספר") { manual = true }
        } else {
            Text("אפשר לבחור עד ${TrustedAdult.MAX} מבוגרים. כדי להחליף, הסירי אחד מהם.")
        }

        BrandText(
            "השם והמספר נשמרים רק בטלפון שלך. SafeKeys לא מתקשרת ולא שולחת כלום בלעדייך.",
            fontSize = 13.sp,
            color = SkTextSecondary,
        )
        BigButton("סיום", main = adults.isNotEmpty(), onClick = onDone)
    }
}

@Composable
private fun ManualEntry(onSaved: () -> Unit) {
    val context = LocalContext.current
    var name by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    InfoCard("שם ומספר") {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("איך לקרוא לו? למשל: אמא") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            label = { Text("מספר טלפון") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth(),
        )
        BigButton("שמירה", main = true) {
            val adult = TrustedAdult.of(name, phone, System.currentTimeMillis())
            if (adult == null) toast(context, "צריך שם ומספר טלפון תקין")
            else if (save(context, adult)) onSaved()
        }
    }
}

private fun save(context: Context, adult: TrustedAdult): Boolean {
    val saved = AppState.saveTrustedAdult(adult)
    if (!saved) toast(context, "אפשר לבחור עד ${TrustedAdult.MAX} מבוגרים")
    return saved
}

private fun readContact(context: Context, uri: Uri): TrustedAdult? =
    context.contentResolver.query(uri, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER), null, null, null)?.use { c ->
        if (!c.moveToFirst()) return@use null
        TrustedAdult.of(c.getString(0).orEmpty(), c.getString(1).orEmpty(), System.currentTimeMillis())
    }

private fun toast(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()
