package com.aswany.balance.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aswany.balance.R
import com.aswany.balance.core.LevelMath
import com.aswany.balance.core.Prefs
import com.aswany.balance.core.t
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Red-painted aluminium, a glowing vial, and a dark workshop behind them. */
data class Palette(
    val dark: Boolean,
    val bg: Color,
    val card: Color,
    val raised: Color,
    val line: Color,
    val text: Color,
    val mute: Color,
    val brand: Color,
    val brandHi: Color,
    val brandLo: Color,
    val vial: Color,
    val vialHi: Color,
    val vialLo: Color,
    val ink: Color,
    /** Vial colour that is still readable as text on this background. */
    val good: Color,
)

val DarkPalette = Palette(
    dark = true,
    bg = Color(0xFF131110), card = Color(0xFF1E1A19), raised = Color(0xFF2A2523), line = Color(0xFF3A3330),
    text = Color(0xFFF4EEE9), mute = Color(0xFFA79C95),
    brand = Color(0xFF9E3E39), brandHi = Color(0xFFC9554E), brandLo = Color(0xFF64231F),
    vial = Color(0xFFD3F03A), vialHi = Color(0xFFF1FF9C), vialLo = Color(0xFF84A315),
    ink = Color(0xFF1A2004), good = Color(0xFFD3F03A),
)

val LightPalette = DarkPalette.copy(
    dark = false,
    bg = Color(0xFFECEEE9), card = Color(0xFFFBFCF9), raised = Color(0xFFDFE2DA), line = Color(0xFFCBD0C5),
    text = Color(0xFF1C1816), mute = Color(0xFF625C56), good = Color(0xFF55700A),
)

val LocalPalette = staticCompositionLocalOf { DarkPalette }

val Alexandria = FontFamily(
    Font(R.font.alexandria_regular, FontWeight.Normal),
    Font(R.font.alexandria_semibold, FontWeight.SemiBold),
    Font(R.font.alexandria_extrabold, FontWeight.ExtraBold),
)

@Composable
fun LevelTheme(content: @Composable () -> Unit) {
    val dark = when (Prefs.theme) { 0 -> true; 1 -> false; else -> isSystemInDarkTheme() }
    val p = if (dark) DarkPalette else LightPalette
    val scheme = if (dark) darkColorScheme(
        primary = p.brandHi, onPrimary = Color.White, background = p.bg, onBackground = p.text,
        surface = p.card, onSurface = p.text, surfaceVariant = p.raised, onSurfaceVariant = p.mute,
        surfaceContainerLow = p.card, surfaceContainerHigh = p.card, surfaceContainerHighest = p.raised,
        outline = p.line, secondaryContainer = p.brand, onSecondaryContainer = Color.White,
    ) else lightColorScheme(
        primary = p.brand, onPrimary = Color.White, background = p.bg, onBackground = p.text,
        surface = p.card, onSurface = p.text, surfaceVariant = p.raised, onSurfaceVariant = p.mute,
        surfaceContainerLow = p.card, surfaceContainerHigh = p.card, surfaceContainerHighest = p.raised,
        outline = p.line, secondaryContainer = p.brand, onSecondaryContainer = Color.White,
    )
    val base = TextStyle(fontFamily = Alexandria, fontWeight = FontWeight.Normal)
    val type = Typography(
        titleLarge = base.copy(fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 30.sp),
        titleMedium = base.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 24.sp),
        bodyLarge = base.copy(fontSize = 15.sp, lineHeight = 24.sp),
        bodyMedium = base.copy(fontSize = 13.5.sp, lineHeight = 21.sp),
        labelLarge = base.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp),
        labelMedium = base.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, lineHeight = 17.sp),
        labelSmall = base.copy(fontSize = 11.sp, lineHeight = 15.sp),
    )
    CompositionLocalProvider(
        LocalPalette provides p,
        LocalLayoutDirection provides if (Prefs.english) LayoutDirection.Ltr else LayoutDirection.Rtl,
    ) {
        MaterialTheme(colorScheme = scheme, typography = type) {
            CompositionLocalProvider(
                LocalContentColor provides p.text,
                LocalTextStyle provides type.bodyLarge,
                content = content,
            )
        }
    }
}

// ---- numbers ----

fun fixed(v: Float, digits: Int = 1): String {
    val s = String.format(Locale.US, "%.${digits}f", v)
    return if (s.trim('-', '0', '.').isEmpty()) s.removePrefix("-") else s
}

/** The value and its unit, separately, in the unit chosen in the settings. */
fun inUnit(deg: Float): Pair<String, String> = when (Prefs.unit) {
    1 -> fixed(LevelMath.percent(deg)) to "%"
    2 -> LevelMath.mmPerMeter(deg).let { if (abs(it) < 100) fixed(it) else it.roundToInt().toString() } to t("مم/م", "mm/m")
    else -> fixed(deg) to "°"
}

/** Keeps a number and its sign together inside Arabic text. */
fun ltr(s: String) = "\u2066$s\u2069"

fun withUnit(deg: Float): String = inUnit(deg).let { (v, u) ->
    if (Prefs.unit == 2) ltr(v) + " " + u else ltr(v + u)
}

fun mm(v: Float): String = when {
    v >= 100f -> "${ltr(fixed(v / 10f))} ${t("سم", "cm")}"
    else -> "${ltr(fixed(v))} ${t("مم", "mm")}"
}

// ---- pieces shared by the screens ----

@Composable
fun Heading(title: String, onBack: (() -> Unit)? = null, end: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) IconBtn(Icons.AutoMirrored.Rounded.ArrowBack, t("رجوع", "Back"), onClick = onBack)
        else Spacer(Modifier.width(8.dp))
        Text(title, Modifier.weight(1f).padding(horizontal = 6.dp), style = MaterialTheme.typography.titleLarge, maxLines = 1)
        end()
    }
}

@Composable
fun IconBtn(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    tint: Color = LocalPalette.current.text,
    onClick: () -> Unit,
) {
    Box(
        modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, Modifier.size(24.dp), tint = tint) }
}

@Composable
fun Card(modifier: Modifier = Modifier, pad: Dp = 16.dp, content: @Composable () -> Unit) {
    val p = LocalPalette.current
    Surface(modifier.fillMaxWidth(), RoundedCornerShape(22.dp), p.card, p.text) {
        Column(Modifier.padding(pad)) { content() }
    }
}

@Composable
fun BigButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    quiet: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val p = LocalPalette.current
    val fill = when { !enabled -> p.raised; quiet -> p.raised; else -> p.brand }
    val ink = when { !enabled -> p.mute; quiet -> p.text; else -> Color.White }
    Surface(onClick, modifier.defaultMinSize(minHeight = 52.dp), enabled, RoundedCornerShape(16.dp), fill, ink) {
        Row(
            Modifier.padding(horizontal = 18.dp, vertical = 13.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) { Icon(icon, null, Modifier.size(21.dp)); Spacer(Modifier.width(8.dp)) }
            Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun Chip(text: String, on: Boolean, modifier: Modifier = Modifier, icon: ImageVector? = null, onClick: () -> Unit) {
    val p = LocalPalette.current
    Surface(
        onClick, modifier.defaultMinSize(minHeight = 44.dp), shape = RoundedCornerShape(14.dp),
        color = if (on) p.brand else p.raised, contentColor = if (on) Color.White else p.text,
        border = if (on) null else BorderStroke(1.dp, p.line),
    ) {
        Row(
            Modifier.padding(PaddingValues(horizontal = 14.dp, vertical = 10.dp)),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) { Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)) }
            Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
fun Slide(value: Float, onChange: (Float) -> Unit, range: ClosedFloatingPointRange<Float>, modifier: Modifier = Modifier, onDone: (() -> Unit)? = null) {
    val p = LocalPalette.current
    Slider(
        value, onChange, modifier, valueRange = range, onValueChangeFinished = onDone,
        colors = SliderDefaults.colors(thumbColor = p.brandHi, activeTrackColor = p.brand, inactiveTrackColor = p.line),
    )
}

/** A few choices side by side, equal widths. */
@Composable
fun Choices(options: List<String>, selected: Int, modifier: Modifier = Modifier, onPick: (Int) -> Unit) {
    val p = LocalPalette.current
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.raised).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { i, s ->
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(11.dp))
                    .background(if (i == selected) p.brand else Color.Transparent)
                    .clickable(role = Role.RadioButton) { onPick(i) }
                    .padding(horizontal = 4.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    s, style = MaterialTheme.typography.labelLarge, maxLines = 1,
                    color = if (i == selected) Color.White else p.text,
                )
            }
        }
    }
}

@Composable
fun Stepper(label: String, value: Int, unit: String, range: IntRange, step: Int, modifier: Modifier = Modifier, onChange: (Int) -> Unit) {
    val p = LocalPalette.current
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = p.mute)
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.raised),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Round(Icons.Rounded.Remove, t("قلّل", "Less")) { onChange((value - step).coerceIn(range)) }
            Text(
                "${ltr(value.toString())} $unit", Modifier.weight(1f), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelLarge, maxLines = 1,
            )
            Round(Icons.Rounded.Add, t("زوّد", "More")) { onChange((value + step).coerceIn(range)) }
        }
    }
}

@Composable
private fun Round(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(46.dp).clip(RoundedCornerShape(14.dp))
            .clickable(remember { MutableInteractionSource() }, androidx.compose.material3.ripple(), onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, Modifier.size(20.dp)) }
}
