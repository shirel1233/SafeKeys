package app.safekeys.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import androidx.compose.ui.unit.sp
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

// Colors beyond the Material scheme, from docs/design/RULES.md. Declared before the scheme that uses them.
/** White card border. */
val SkCardBorder = Color(0xFFE4D8EE)
/** Secondary text. */
val SkTextSecondary = Color(0xFF59465F)
/** Tonal button and highlighted card. */
val SkTonal = Color(0xFFF0E5FC)
val SkTonalText = Color(0xFF4A1D66)
/** Soft pink for the help / danger button. */
val SkPink = Color(0xFFF8E1EA)
val SkPinkText = Color(0xFF7A1542)
val SkPinkBorder = Color(0xFFE3B3C6)
/** "Working" status. */
val SkOk = Color(0xFFE3F4EA)
val SkOkText = Color(0xFF174C30)
/** "Something is off" status. */
val SkOff = Color(0xFFFFF1D6)
val SkOffText = Color(0xFF5C3D00)
/** Private mode. */
val SkPrivate = Color(0xFF3B2450)

/** The one palette of the app, taken from the home screen. Every screen uses it through [SafeKeysTheme]. */
private val SafeKeysColors = lightColorScheme(
    primary = Color(0xFF642B87),
    onPrimary = Color.White,
    primaryContainer = SkTonal,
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
    onSurfaceVariant = SkTextSecondary,
    outline = Color(0xFF806986),
    outlineVariant = SkCardBorder,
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

/**
 * Arrow drawn by hand so it does not depend on extended icons.
 * [pointsRight] = back arrow (">" shape); otherwise the forward chevron ("<" shape, points to the start in RTL).
 */
@Composable
private fun Chevron(pointsRight: Boolean, color: Color, modifier: Modifier = Modifier.size(24.dp)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val path = Path().apply {
            if (pointsRight) {
                moveTo(w * 0.375f, h * 0.208f)
                lineTo(w * 0.667f, h * 0.5f)
                lineTo(w * 0.375f, h * 0.792f)
            } else {
                moveTo(w * 0.625f, h * 0.208f)
                lineTo(w * 0.333f, h * 0.5f)
                lineTo(w * 0.625f, h * 0.792f)
            }
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/**
 * Page frame: optional back arrow (48dp) with the title, optional subtitle, then the content,
 * scrolling when it does not fit.
 */
@Composable
fun SafeScreen(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(48.dp).semantics { contentDescription = "חזרה" },
                    ) {
                        Chevron(pointsRight = true, color = MaterialTheme.colorScheme.primary)
                    }
                }
                BrandText(
                    title,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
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
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, SkCardBorder),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (title != null) {
                BrandText(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            content()
        }
    }
}

/** Full-width action. [main] marks the one recommended choice on a page (filled); otherwise an outlined button. */
@Composable
fun BigButton(label: String, main: Boolean = false, onClick: () -> Unit) {
    val modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
    val shape = RoundedCornerShape(18.dp)
    val primary = MaterialTheme.colorScheme.primary
    if (main) {
        Button(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            colors = ButtonDefaults.buttonColors(containerColor = primary, contentColor = Color.White),
        ) { BigLabel(label) }
    } else {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier,
            shape = shape,
            border = BorderStroke(2.dp, primary),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = primary),
        ) { BigLabel(label) }
    }
}

@Composable
private fun BigLabel(label: String) =
    BrandText(
        label,
        fontSize = 17.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
    )

/** Soft pink action for help and danger, at least 64dp tall. */
@Composable
fun PinkButton(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
        shape = RoundedCornerShape(20.dp),
        colors = ButtonDefaults.buttonColors(containerColor = SkPink, contentColor = SkPinkText),
        border = BorderStroke(1.dp, SkPinkBorder),
    ) {
        BrandText(
            label,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
    }
}

/** Plain text action, for the less important choice on a page. */
@Composable
fun QuietButton(label: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary),
    ) {
        BrandText(label, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
}

/** Shared frame for the tappable white rows below: rounded, bordered, at least 76dp for navigation rows. */
private fun Modifier.rowFrame(minHeight: androidx.compose.ui.unit.Dp): Modifier = this
    .fillMaxWidth()
    .heightIn(min = minHeight)
    .clip(RoundedCornerShape(18.dp))
    .background(Color.White)
    .border(1.dp, SkCardBorder, RoundedCornerShape(18.dp))

/** Navigation row: title, optional subtitle, optional leading [icon], and a forward chevron. */
@Composable
fun NavRow(
    title: String,
    subtitle: String? = null,
    icon: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .rowFrame(minHeight = 76.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (icon != null) icon()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BrandText(title, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            if (subtitle != null) BrandText(subtitle, fontSize = 14.sp, color = SkTextSecondary)
        }
        Chevron(pointsRight = false, color = MaterialTheme.colorScheme.primary)
    }
}

/** Setting with a switch. The whole row toggles; the state is also written as text, not color alone. */
@Composable
fun ToggleRow(
    title: String,
    checked: Boolean,
    subtitle: String? = null,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .rowFrame(minHeight = 64.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BrandText(title, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            if (subtitle != null) BrandText(subtitle, fontSize = 14.sp, color = SkTextSecondary)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Switch(checked = checked, onCheckedChange = null)
            BrandText(if (checked) "פועל" else "כבוי", fontSize = 14.sp, color = SkTextSecondary)
        }
    }
}

/** One option in a list of choices. The whole row is selectable; the radio dot shows the state. */
@Composable
fun ChoiceRow(
    title: String,
    selected: Boolean,
    subtitle: String? = null,
    onSelect: () -> Unit,
) {
    Row(
        modifier = Modifier
            .rowFrame(minHeight = 64.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BrandText(title, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            if (subtitle != null) BrandText(subtitle, fontSize = 14.sp, color = SkTextSecondary)
        }
        RadioButton(selected = selected, onClick = null)
    }
}

/**
 * Bottom panel: white, rounded at the top, with an optional title. Place it at the bottom of a
 * full-screen box.
 */
@Composable
fun BottomPanel(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = Color.White,
        border = BorderStroke(1.dp, SkCardBorder),
        shadowElevation = 8.dp,
    ) {
        Column(
            modifier = Modifier.navigationBarsPadding().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (title != null) {
                BrandText(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
            content()
        }
    }
}
