package app.safekeys.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import app.safekeys.R

/** English app name as shown on every screen. */
const val APP_BRAND_NAME = "SafeKeys"

/** Same typeface as the splash-screen title. */
val BrandFontFamily = FontFamily(Font(R.font.fredoka_semibold))

/** Marks every [APP_BRAND_NAME] occurrence with the splash font; surrounding text is unchanged. */
fun brandAnnotated(text: String): AnnotatedString = buildAnnotatedString {
    var start = 0
    while (true) {
        val index = text.indexOf(APP_BRAND_NAME, start)
        if (index < 0) {
            append(text.substring(start))
            break
        }
        append(text.substring(start, index))
        withStyle(SpanStyle(fontFamily = BrandFontFamily, fontWeight = FontWeight.SemiBold)) {
            append(APP_BRAND_NAME)
        }
        start = index + APP_BRAND_NAME.length
    }
}

/** [Text] that draws the English app name in the splash-screen font. */
@Composable
fun BrandText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    overflow: TextOverflow = TextOverflow.Clip,
    maxLines: Int = Int.MAX_VALUE,
    style: TextStyle = LocalTextStyle.current,
) {
    Text(
        text = brandAnnotated(text),
        modifier = modifier,
        color = color,
        fontSize = fontSize,
        fontWeight = fontWeight,
        textAlign = textAlign,
        overflow = overflow,
        maxLines = maxLines,
        style = style,
    )
}

/** The one palette of the app, taken from the home screen. Every screen uses it through [SafeKeysTheme]. */
private val SafeKeysColors = lightColorScheme(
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

/** Colors, fonts, right-to-left layout and background shared by all screens. */
@Composable
fun SafeKeysTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SafeKeysColors,
        shapes = MaterialTheme.shapes.copy(medium = RoundedCornerShape(18.dp)),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, content = content)
        }
    }
}

/** Page frame: title, optional subtitle, then the content, scrolling when it does not fit. */
@Composable
fun SafeScreen(title: String, subtitle: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            BrandText(
                title,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            if (subtitle != null) BrandText(subtitle, style = MaterialTheme.typography.bodyLarge)
        }
        content()
    }
}

/** The lilac card that opens a page. */
@Composable
fun HeroCard(title: String, content: @Composable ColumnScope.() -> Unit = {}) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            BrandText(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

/** A white card with an optional title. */
@Composable
fun InfoCard(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (title != null) {
                BrandText(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            content()
        }
    }
}

/** Full-width action. [main] marks the one recommended choice on a page. */
@Composable
fun BigButton(label: String, main: Boolean = false, onClick: () -> Unit) {
    val modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
    if (main) {
        Button(onClick = onClick, modifier = modifier) { BigLabel(label) }
    } else {
        OutlinedButton(onClick = onClick, modifier = modifier) { BigLabel(label) }
    }
}

@Composable
private fun BigLabel(label: String) =
    BrandText(label, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)

@Composable
fun QuietButton(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) { BrandText(label) }
}
