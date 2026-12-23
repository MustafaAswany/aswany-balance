package com.aswany.balance.ui

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.aswany.balance.core.Feedback
import com.aswany.balance.core.LevelEngine
import com.aswany.balance.core.Prefs
import com.aswany.balance.core.SurfaceMap
import com.aswany.balance.core.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.pow

private val Low = Color(0xFF1F6E8C)
private val Middle = Color(0xFFE8E2D0)
private val High = Color(0xFFB4453E)

private enum class Phase { SETUP, WALK, RESULT }

/**
 * The person moves the phone over a 3x3 grid; every stop is taken by itself once the phone rests.
 * The slopes at the nine points are then turned back into a height map.
 */
@Composable
fun MapScreen(engine: LevelEngine, feedback: Feedback, onBack: () -> Unit) {
    val p = LocalPalette.current
    val cols = 3
    val rows = 3
    val total = cols * rows
    var phase by remember { mutableStateOf(Phase.SETUP) }
    var step by remember { mutableIntStateOf(0) }
    var wait by remember { mutableFloatStateOf(0f) }
    val sx = remember { FloatArray(total) }
    val sy = remember { FloatArray(total) }
    var map by remember { mutableStateOf<SurfaceMap?>(null) }
    var picture by remember { mutableStateOf<ImageBitmap?>(null) }
    var bandMm by remember { mutableFloatStateOf(1f) }

    DisposableEffect(Unit) {
        engine.release(); engine.forced = 1; feedback.enabled = false
        onDispose { engine.forced = 0; feedback.enabled = true }
    }

    // Near row first, back and forth, so the hand never has to jump.
    fun cell(i: Int): Int { val r = i / cols; val c = i % cols; return r * cols + if (r % 2 == 0) c else cols - 1 - c }

    LaunchedEffect(phase) {
        if (phase != Phase.WALK) return@LaunchedEffect
        var since = SystemClock.elapsedRealtime()
        var moved = false
        while (step < total) {
            delay(30)
            val now = SystemClock.elapsedRealtime()
            if (engine.movedAt > since) moved = true
            val need = 1100f
            wait = if (moved && engine.steady) ((now - engine.steadySince) / need).coerceIn(0f, 1f) else 0f
            if (wait >= 1f) {
                var ax = 0f; var ay = 0f
                repeat(12) { ax += engine.slopeX(); ay += engine.slopeY(); delay(16) }
                if (!engine.steady) continue
                val k = cell(step)
                sx[k] = ax / 12; sy[k] = ay / 12
                feedback.capture()
                if (Prefs.voice && step + 1 < total) feedback.say(t("اللي بعدها", "Next one"), true)
                step++
                wait = 0f; moved = false
                delay(350)
                since = SystemClock.elapsedRealtime()
            }
        }
        val m = SurfaceMap(cols, rows, Prefs.mapWidth * 10f, Prefs.mapDepth * 10f, sx.copyOf(), sy.copyOf())
        val (img, band) = withContext(Dispatchers.Default) { paint(m) }
        map = m; picture = img; bandMm = band
        phase = Phase.RESULT
        feedback.levelReached()
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState())) {
        Heading(t("خريطة السطح", "Surface map"), onBack)
        when (phase) {
            Phase.SETUP -> Column(Modifier.padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Card {
                    Text(
                        t(
                            "هتنقل الموبايل على 9 نقط، وكل نقطة بتتاخد لوحدها أول ما يسكن وتسمع الرنّة. خلي راسه دايمًا لنفس الناحية.",
                            "Move the phone over 9 points. Each is taken by itself once it rests and you hear the sound. Keep its head pointing the same way.",
                        ),
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Stepper(t("عرض السطح", "Width"), Prefs.mapWidth, t("سم", "cm"), 30..600, 10, Modifier.weight(1f)) { Prefs.mapWidth = it }
                        Stepper(t("عمق السطح", "Depth"), Prefs.mapDepth, t("سم", "cm"), 30..600, 10, Modifier.weight(1f)) { Prefs.mapDepth = it }
                    }
                }
                GridPicture(cols, rows, emptySet(), -1, 0f, 0)
                BigButton(t("ابدأ", "Start"), Modifier.fillMaxWidth()) { step = 0; phase = Phase.WALK }
            }
            Phase.WALK -> Column(Modifier.padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    t("حط الموبايل على النقطة ${ltr((step + 1).coerceAtMost(total).toString())} وسيبه", "Put the phone on point ${(step + 1).coerceAtMost(total)} and let go"),
                    Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
                )
                GridPicture(cols, rows, (0 until step).map(::cell).toSet(), if (step < total) cell(step) else -1, wait, step)
                BigButton(t("ابدأ من الأول", "Start over"), Modifier.fillMaxWidth(), quiet = true) { step = 0; phase = Phase.SETUP }
            }
            Phase.RESULT -> map?.let { m ->
                val (lo, hi) = remember(m) { m.extremes() }
                Column(Modifier.padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    HeatPicture(m, picture, lo, hi)
                    Card {
                        Text(t("الفرق بين أعلى وأوطى حتة ", "Highest to lowest: ") + mm(hi.mm - lo.mm), style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (hi.mm - lo.mm < 1.5f) t("السطح مستوي تقريبًا.", "The surface is practically level.")
                            else t("المية هتمشي ناحية ${place(lo)}.", "Water will run to the ${place(lo)}."),
                            color = p.mute,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(t("كل لون فرقه ", "Each colour band is ") + mm(bandMm) + ".", style = MaterialTheme.typography.bodyMedium, color = p.mute)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BigButton(t("سجّل", "Save"), Modifier.weight(1f)) {
                            Prefs.addEntry(
                                Prefs.Entry(
                                    t("خريطة سطح ", "Surface map ") + ltr("${Prefs.mapWidth}×${Prefs.mapDepth}"), mm(hi.mm - lo.mm),
                                    t("أوطى حتة ", "Lowest: ") + place(lo), System.currentTimeMillis(),
                                ),
                            )
                            feedback.capture()
                        }
                        BigButton(t("قيس تاني", "Measure again"), Modifier.weight(1f), quiet = true) { phase = Phase.SETUP }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

private fun place(s: SurfaceMap.Spot): String {
    val deep = when { s.v < 0.34f -> t("قدام", "front"); s.v > 0.66f -> t("ورا", "back"); else -> "" }
    val side = when { s.u < 0.34f -> t("شمال", "left"); s.u > 0.66f -> t("يمين", "right"); else -> "" }
    return listOf(deep, side).filter { it.isNotEmpty() }.joinToString(" ").ifEmpty { t("النص", "middle") }
}

/** Colour bands like a relief map, with a thin line where one band meets the next. */
private fun paint(m: SurfaceMap): Pair<ImageBitmap, Float> {
    val w = 640
    val h = (w * m.depthMm / m.widthMm).toInt().coerceIn(260, 1060)
    val z = FloatArray(w * h)
    for (y in 0 until h) for (x in 0 until w) z[y * w + x] = m.height((x + 0.5f) / w, 1f - (y + 0.5f) / h)
    val lo = z.min()
    val hi = z.max()
    val span = (hi - lo).coerceAtLeast(0.6f)
    val raw = span / 8
    val ten = 10f.pow(floor(kotlin.math.log10(raw)))
    val band = listOf(1f, 2f, 5f, 10f).first { it * ten >= raw * 0.99f } * ten
    val px = IntArray(w * h)
    fun step(v: Float) = floor((v - lo) / band)
    for (y in 0 until h) for (x in 0 until w) {
        val i = y * w + x
        val s = step(z[i])
        val f = ((s + 0.5f) * band / span).coerceIn(0f, 1f)
        val c = if (f < 0.5f) lerp(Low, Middle, f * 2) else lerp(Middle, High, f * 2 - 1)
        val seam = (x + 1 < w && step(z[i + 1]) != s) || (y + 1 < h && step(z[i + w]) != s)
        px[i] = (if (seam) lerp(c, Color.Black, 0.35f) else c).toArgb()
    }
    return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888).asImageBitmap() to band
}

private fun frame(size: Size, ratio: Float): Rect {
    val w = min(size.width, size.height * ratio)
    val h = w / ratio
    return Rect(Offset((size.width - w) / 2, (size.height - h) / 2), Size(w, h))
}

private fun ratio() = (Prefs.mapWidth / Prefs.mapDepth.toFloat()).coerceIn(0.6f, 2.4f)

@Composable
private fun GridPicture(cols: Int, rows: Int, done: Set<Int>, current: Int, progress: Float, step: Int) {
    val p = LocalPalette.current
    val tm = rememberTextMeasurer(16)
    Canvas(Modifier.fillMaxWidth().aspectRatio(ratio().coerceAtLeast(1f))) {
        val f = frame(size, ratio())
        drawRoundRect(p.card, f.topLeft, f.size, CornerRadius(18.dp.toPx()))
        drawRoundRect(p.line, f.topLeft, f.size, CornerRadius(18.dp.toPx()), style = Stroke(1.5.dp.toPx()))
        val r = min(22.dp.toPx(), min(f.width / cols, f.height / rows) * 0.32f)
        var previous: Offset? = null
        for (i in 0 until cols * rows) {
            val row = i / cols
            val c = if (row % 2 == 0) i % cols else cols - 1 - i % cols
            val o = Offset(f.left + (c + 0.5f) * f.width / cols, f.bottom - (row + 0.5f) * f.height / rows)
            previous?.let { drawLine(p.line, it, o, 2.dp.toPx()) }
            previous = o
        }
        for (i in 0 until cols * rows) {
            val row = i / cols
            val c = if (row % 2 == 0) i % cols else cols - 1 - i % cols
            val k = row * cols + c
            val o = Offset(f.left + (c + 0.5f) * f.width / cols, f.bottom - (row + 0.5f) * f.height / rows)
            val fill = when { k in done -> p.vial; k == current -> p.brand; else -> p.raised }
            drawCircle(p.card, r + 4.dp.toPx(), o)
            drawCircle(fill, r, o)
            if (k == current) drawArc(
                p.good, -90f, 360f * progress, false, o - Offset(r * 1.35f, r * 1.35f), Size(r * 2.7f, r * 2.7f),
                style = Stroke(4.dp.toPx(), cap = StrokeCap.Round),
            )
            label(tm, if (k in done) "✓" else "${i + 1}", r * 0.85f, o, when { k in done -> p.ink; k == current -> Color.White; else -> p.mute }, FontWeight.ExtraBold)
        }
    }
}

@Composable
private fun HeatPicture(m: SurfaceMap, picture: ImageBitmap?, lo: SurfaceMap.Spot, hi: SurfaceMap.Spot) {
    val p = LocalPalette.current
    val tm = rememberTextMeasurer(16)
    Canvas(Modifier.fillMaxWidth().aspectRatio(ratio().coerceAtLeast(1f))) {
        val f = frame(size, ratio())
        val round = CornerRadius(18.dp.toPx())
        val shape = Path().apply { addRoundRect(RoundRect(f, round)) }
        picture?.let {
            clipPath(shape) {
                drawImage(it, dstOffset = IntOffset(f.left.toInt(), f.top.toInt()), dstSize = IntSize(f.width.toInt() + 1, f.height.toInt() + 1))
            }
        }
        fun tag(s: SurfaceMap.Spot, text: String, fill: Color) {
            val o = Offset(f.left + s.u * f.width, f.bottom - s.v * f.height)
            val dot = 7.dp.toPx()
            val spot = Offset(o.x.coerceIn(f.left + dot * 1.6f, f.right - dot * 1.6f), o.y.coerceIn(f.top + dot * 1.6f, f.bottom - dot * 1.6f))
            drawCircle(Color.White, dot * 1.35f, spot)
            drawCircle(fill, dot, spot)
            val w = 112.dp.toPx()
            val h = 30.dp.toPx()
            val below = spot.y < f.center.y
            val c = Offset(
                spot.x.coerceIn(f.left + w / 2 + 6.dp.toPx(), f.right - w / 2 - 6.dp.toPx()),
                spot.y + (if (below) 1 else -1) * (h / 2 + dot * 2f),
            )
            drawRoundRect(Color(0xE6131110), c - Offset(w / 2, h / 2), Size(w, h), CornerRadius(h / 2))
            label(tm, text, 12.5.dp.toPx(), c, Color.White, maxWidth = w * 0.88f)
        }
        tag(hi, t("أعلى ", "High ") + mm(hi.mm - lo.mm), High)
        tag(lo, t("أوطى حتة", "Lowest"), Low)
    }
}
