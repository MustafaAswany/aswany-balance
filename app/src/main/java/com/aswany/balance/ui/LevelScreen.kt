package com.aswany.balance.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Architecture
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExposureZero
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VoiceOverOff
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp as mix
import com.aswany.balance.core.Feedback
import com.aswany.balance.core.Guide
import com.aswany.balance.core.LevelEngine
import com.aswany.balance.core.LevelMath
import com.aswany.balance.core.Prefs
import com.aswany.balance.core.RADS
import com.aswany.balance.core.t
import com.aswany.balance.core.wrap180
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

@Composable
fun LevelScreen(engine: LevelEngine, feedback: Feedback, onSettings: () -> Unit, onCalibrate: () -> Unit, onFlood: (Boolean) -> Unit) {
    val p = LocalPalette.current
    val isLevel by remember {
        derivedStateOf { engine.held?.let { it.error <= Prefs.tolerance } ?: engine.level }
    }
    val flat by remember { derivedStateOf { engine.shown.flat } }
    val side by remember { derivedStateOf { if (engine.shown.flat) 0 else engine.shown.quadrant } }

    val floodTarget = isLevel && Prefs.flood
    val flood by animateFloatAsState(if (floodTarget) 1f else 0f, tween(if (floodTarget) 460 else 260, easing = FastOutSlowInEasing), label = "flood")
    val asFlat by animateFloatAsState(if (flat) 1f else 0f, tween(340), label = "mode")
    val turn = remember { Animatable(side * 90f) }
    LaunchedEffect(side) {
        turn.animateTo(turn.value + wrap180(side * 90f - turn.value), spring(0.82f, Spring.StiffnessMediumLow))
    }
    LaunchedEffect(floodTarget) { onFlood(floodTarget) }

    var center by remember { mutableStateOf(Offset.Zero) }
    val onBg = lerp(p.text, p.ink, flood)
    var pickTarget by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            if (flood > 0f) drawCircle(p.vial, hypot(size.width, size.height) * flood, center)
        }
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            TopBar(engine, feedback, flat, onBg, onSettings)
            Box(
                Modifier.weight(1f).fillMaxWidth().onGloballyPositioned {
                    val o = it.positionInRoot()
                    center = Offset(o.x + it.size.width / 2f, o.y + it.size.height * if (engine.shown.flat) 0.35f else 0.5f)
                },
            ) {
                Vials(engine, asFlat, turn.value, onBg, lerp(p.mute, p.ink, flood), isLevel)
            }
            if (Prefs.calibratedAt == 0L && !Prefs.hintClosed) CalibrationHint(onCalibrate)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val held = engine.held != null
                Action(
                    if (held) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                    if (held) t("كمّل", "Resume") else t("ثبّت", "Hold"), held, turn.value, Modifier.weight(1f),
                ) { feedback.tap(); engine.toggleHold() }
                Action(
                    Icons.Rounded.ExposureZero, if (engine.relative) t("ألغي الصفر", "Clear zero") else t("صفّر هنا", "Zero here"),
                    engine.relative, turn.value, Modifier.weight(1f),
                ) { feedback.tap(); if (engine.relative) engine.clearZero() else engine.zeroHere() }
                Action(
                    Icons.Rounded.Architecture, if (engine.target > 0f) t("هدف ", "Goal ") + withUnit(engine.target) else t("زاوية هدف", "Goal angle"),
                    engine.target > 0f, turn.value, Modifier.weight(1f),
                ) { pickTarget = true }
                Action(Icons.Rounded.BookmarkAdd, t("سجّل", "Save"), false, turn.value, Modifier.weight(1f)) { saving = true }
            }
        }
    }

    if (pickTarget) TargetSheet(engine) { pickTarget = false }
    if (saving) SaveDialog(engine, feedback) { saving = false }
}

@Composable
private fun TopBar(engine: LevelEngine, feedback: Feedback, flat: Boolean, ink: Color, onSettings: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        val ceiling by remember { derivedStateOf { engine.live.ceiling } }
        val kind = when {
            engine.held != null && engine.heldByItself -> t("اتثبتت لوحدها", "Held by itself")
            engine.held != null -> t("القراية متثبتة", "Reading held")
            flat && ceiling -> t("سقف", "Ceiling")
            flat -> t("سطح", "Surface")
            else -> t("حافة", "Edge")
        }
        val how = if (Prefs.mode == 0) t("تلقائي", "Auto") else t("ثابت", "Fixed")
        Row(
            Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClickLabel = t("غيّر وضع القياس", "Change measuring mode")) {
                feedback.tap(); Prefs.mode = (Prefs.mode + 1) % 3
            }.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.SwapHoriz, null, Modifier.size(20.dp), tint = ink)
            Text(
                if (engine.held != null) "  $kind" else "  $kind · $how",
                style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1,
            )
        }
        Spacer(Modifier.weight(1f))
        IconBtn(
            if (Prefs.sound) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
            t("الصوت", "Sound"), tint = ink.copy(alpha = if (Prefs.sound) 1f else 0.45f),
        ) { Prefs.sound = !Prefs.sound; if (Prefs.sound) feedback.previewSound(Prefs.soundKind) }
        IconBtn(
            if (Prefs.vibrate) Icons.Rounded.Vibration else Icons.Rounded.Smartphone,
            t("الاهتزاز", "Vibration"), tint = ink.copy(alpha = if (Prefs.vibrate) 1f else 0.45f),
        ) { Prefs.vibrate = !Prefs.vibrate; if (Prefs.vibrate) feedback.previewVibration() }
        IconBtn(
            if (Prefs.voice) Icons.Rounded.RecordVoiceOver else Icons.Rounded.VoiceOverOff,
            t("التوجيه بالكلام", "Spoken directions"), tint = ink.copy(alpha = if (Prefs.voice) 1f else 0.45f),
        ) {
            Prefs.voice = !Prefs.voice
            if (Prefs.voice) { feedback.prepareVoice(); feedback.say(t("هقولك ترفع أنهي ناحية", "I'll tell you which side to raise"), true) }
        }
        IconBtn(Icons.Rounded.Settings, t("الإعدادات", "Settings"), tint = ink, onClick = onSettings)
    }
}

@Composable
private fun Vials(engine: LevelEngine, asFlat: Float, turn: Float, ink: Color, soft: Color, isLevel: Boolean) {
    val p = LocalPalette.current
    val tm = rememberTextMeasurer(48)
    val density = LocalContext.current.resources.displayMetrics
    val pxPerMm = density.xdpi / 25.4f * Prefs.rulerScale
    val spoken by remember { derivedStateOf { if (engine.held != null || !engine.level) "" else t("مظبوط", "Level") } }

    Box(Modifier.fillMaxSize().semantics { liveRegion = LiveRegionMode.Polite; contentDescription = spoken }) {
        if (asFlat > 0.01f) Canvas(Modifier.fillMaxSize().graphicsLayer {
            alpha = asFlat; scaleX = mix(0.86f, 1f, asFlat); scaleY = scaleX
        }) {
            val r = engine.shown
            val held = engine.held != null
            val radius = min(size.width * 0.365f, size.height * 0.27f)
            bullseye(p, r, engine.target, Offset(size.width / 2, size.height * 0.35f), radius)
            val (v, u) = inUnit(if (held) r.incline else engine.number)
            val px = min(size.width * 0.21f, size.height * 0.135f)
            bigNumber(tm, v, u, px, Offset(size.width / 2, size.height * 0.755f), ink)
            label(
                tm, if (isLevel) t("مظبوط", "Level") else Guide.text(r, engine.target), px * 0.27f,
                Offset(size.width / 2, size.height * 0.865f), ink, FontWeight.SemiBold, size.width * 0.9f,
            )
            val x = withUnit(abs(if (held) r.tx else engine.numberX))
            val y = withUnit(abs(if (held) r.ty else engine.numberY))
            label(
                tm, t("يمين وشمال $x   ·   قريب وبعيد $y", "Side to side $x   ·   Near to far $y"), 12.5.dp.toPx(),
                Offset(size.width / 2, size.height * 0.94f), soft, FontWeight.Normal, size.width * 0.92f,
            )
        }
        if (asFlat < 0.99f) Canvas(Modifier.fillMaxSize().clipToBounds().graphicsLayer {
            alpha = 1f - asFlat; scaleX = mix(1f, 0.86f, asFlat); scaleY = scaleX
        }) {
            val r = engine.shown
            val held = engine.held != null
            val c = Offset(size.width / 2, size.height / 2)
            val across = abs(sin(turn * RADS))
            val aw = mix(size.width, size.height, across)
            val ah = mix(size.height, size.width, across)
            rotate(turn, c) {
                val w = min(aw * 0.87f, 600.dp.toPx())
                val h = min(ah * 0.29f, 132.dp.toPx())
                beam(tm, p, r, engine.target, c, w, h, pxPerMm, soft.copy(alpha = 0.7f))
                val (v, u) = inUnit(if (held) abs(r.edge) else engine.number)
                val px = min(ah * 0.20f, 96.dp.toPx())
                bigNumber(tm, v, u, px, Offset(c.x, c.y - h / 2 - px * 0.95f), ink)
                label(
                    tm, if (isLevel) t("مظبوط", "Level") else Guide.text(r, engine.target), px * 0.27f,
                    Offset(c.x, c.y + h / 2 + px * 0.5f), ink, FontWeight.SemiBold, aw * 0.9f,
                )
                val a = if (held) abs(r.edge) else engine.number
                val under = if (a >= 10f) t("ومن الناحية التانية ", "Other side ") + ltr(fixed(90f - a) + "°")
                else t("ميل الحيطة ورا الموبايل ", "Wall behind the phone ") + withUnit(abs(if (held) r.lean else engine.numberLean))
                label(tm, under, 12.5.dp.toPx(), Offset(c.x, c.y + h / 2 + px * 0.92f), soft, FontWeight.Normal, aw * 0.9f)
            }
        }
    }
}

@Composable
private fun Action(icon: ImageVector, label: String, on: Boolean, turn: Float, modifier: Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    Surface(onClick, modifier.height(72.dp), shape = RoundedCornerShape(18.dp), color = if (on) p.brand else p.card, contentColor = if (on) Color.White else p.text) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(icon, null, Modifier.size(24.dp).rotate(turn))
            Spacer(Modifier.height(5.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun CalibrationHint(onCalibrate: () -> Unit) {
    val p = LocalPalette.current
    Surface(
        onCalibrate, Modifier.fillMaxWidth().padding(horizontal = 14.dp), shape = RoundedCornerShape(16.dp),
        color = p.raised, contentColor = p.text,
    ) {
        Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                t("عايره مرة واحدة عشان الأرقام تبقى دقيقة", "Calibrate it once for exact numbers"),
                Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
            )
            IconBtn(Icons.Rounded.Close, t("إخفاء", "Hide"), tint = p.mute) { Prefs.hintClosed = true }
        }
    }
}

private class Goal(val ar: String, val en: String, val deg: Float)

private val goals = listOf(
    Goal("مستوي", "Level", 0f),
    Goal("صرف حمام 1%", "Drain 1%", LevelMath.degFromPercent(1f)),
    Goal("صرف 2%", "Drain 2%", LevelMath.degFromPercent(2f)),
    Goal("منحدر كرسي متحرك 8.3%", "Wheelchair ramp 8.3%", LevelMath.degFromPercent(8.33f)),
    Goal("15°", "15°", 15f), Goal("30°", "30°", 30f), Goal("45°", "45°", 45f),
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun TargetSheet(engine: LevelEngine, onClose: () -> Unit) {
    val p = LocalPalette.current
    ModalBottomSheet(onDismissRequest = onClose, containerColor = p.card, contentColor = p.text) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding()) {
            Text(t("عايز توصل لميل كام؟", "Which slope are you after?"), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(6.dp))
            Text(
                t("الصوت والاهتزاز هيشتغلوا لما توصل للميل ده بدل الصفر.", "Sound and vibration will fire at this slope instead of zero."),
                style = MaterialTheme.typography.bodyMedium, color = p.mute,
            )
            Spacer(Modifier.height(16.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                goals.forEach { g ->
                    Chip(t(g.ar, g.en), abs(engine.target - g.deg) < 0.01f) { engine.target = g.deg }
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(
                ltr(fixed(engine.target) + "°  =  " + fixed(LevelMath.percent(engine.target)) + "%"),
                Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
            )
            Slide(engine.target, { engine.target = (it * 2).toInt() / 2f }, 0f..45f)
            Spacer(Modifier.height(8.dp))
            BigButton(t("تمام", "Done"), Modifier.fillMaxWidth(), onClick = onClose)
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun SaveDialog(engine: LevelEngine, feedback: Feedback, onClose: () -> Unit) {
    val r = remember { engine.shown }
    var name by remember { mutableStateOf("") }
    val p = LocalPalette.current
    val value = withUnit(r.angle)
    AlertDialog(
        onDismissRequest = onClose, containerColor = p.card, titleContentColor = p.text, textContentColor = p.text,
        title = { Text(t("سجّل القراية", "Save the reading") + "  " + value, style = MaterialTheme.typography.titleMedium) },
        text = {
            OutlinedTextField(
                name, { name = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                label = { Text(t("اسم المكان، مثلاً: رف المطبخ", "Name, e.g. kitchen shelf")) },
            )
        },
        confirmButton = {
            TextButton({
                val what = if (r.flat) t("سطح", "Surface") else t("حافة", "Edge")
                Prefs.addEntry(
                    Prefs.Entry(
                        name.trim().ifEmpty { what }, value,
                        if (r.flat) t("يمين وشمال ", "Side ") + withUnit(abs(r.tx)) + " · " + t("قريب وبعيد ", "Depth ") + withUnit(abs(r.ty)) else what,
                        System.currentTimeMillis(),
                    ),
                )
                feedback.capture(); onClose()
            }) { Text(t("سجّل", "Save"), style = MaterialTheme.typography.labelLarge) }
        },
        dismissButton = { TextButton(onClose) { Text(t("إلغاء", "Cancel"), style = MaterialTheme.typography.labelLarge) } },
    )
}
