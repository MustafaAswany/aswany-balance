package com.aswany.balance.ui

import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.Terrain
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aswany.balance.core.Feedback
import com.aswany.balance.core.Prefs
import com.aswany.balance.core.Spectrum
import com.aswany.balance.core.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

@Composable
fun ToolsScreen(open: (Screen) -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())) {
        Heading(t("أدوات", "Tools"))
        Column(Modifier.padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Tool(
                Icons.Rounded.Terrain, t("خريطة السطح", "Surface map"),
                t("اعرف أوطى وأعلى حتة في البلاط أو الترابيزة، والمية هتتجمع فين.", "Find the low and high spots of a floor or table, and where water will pool."),
            ) { open(Screen.MAP) }
            Tool(
                Icons.Rounded.GraphicEq, t("مقياس الاهتزاز", "Vibration meter"),
                t("قيس رجّة الغسالة ولفّتها في الدقيقة، وقارن قبل وبعد.", "Measure how hard a washer shakes and its speed, then compare before and after."),
            ) { open(Screen.SHAKE) }
            Tool(
                Icons.Rounded.Straighten, t("مسطرة", "Ruler"),
                t("سم وبوصة على الشاشة، وتتظبط بكارت البنك.", "Centimetres and inches on the screen, calibrated with a bank card."),
            ) { open(Screen.RULER) }
            Tool(
                Icons.Rounded.Bookmarks, t("القراءات المتسجلة", "Saved readings"),
                if (Prefs.log.isEmpty()) t("لسه مفيش قراءات.", "Nothing saved yet.")
                else t("عندك ${ltr(Prefs.log.size.toString())} متسجلين.", "${Prefs.log.size} saved."),
            ) { open(Screen.LOG) }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun Tool(icon: ImageVector, title: String, about: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    Surface(onClick, Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = p.card, contentColor = p.text) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(Modifier.size(54.dp), RoundedCornerShape(16.dp), p.brand, Color.White) {
                Box(contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(28.dp)) }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(3.dp))
                Text(about, style = MaterialTheme.typography.bodyMedium, color = p.mute)
            }
        }
    }
}

// ---------------------------------------------------------------- saved readings

@Composable
fun LogScreen(onBack: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Heading(t("القراءات المتسجلة", "Saved readings"), onBack) {
            if (Prefs.log.isNotEmpty()) IconBtn(Icons.Rounded.Share, t("مشاركة", "Share")) {
                val text = Prefs.log.joinToString("\n") { "${it.name}: ${it.value}  (${it.detail})" }
                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
            }
        }
        if (Prefs.log.isEmpty()) {
            Text(
                t("دوس «سجّل» في شاشة الميزان، والقراية هتتحفظ هنا باسمها وتاريخها.", "Tap Save on the level screen and the reading is kept here with its name and date."),
                Modifier.padding(horizontal = 24.dp, vertical = 12.dp), color = p.mute,
            )
        } else LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(Prefs.log, key = { it.time }) { e ->
                Card(pad = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(e.name, style = MaterialTheme.typography.titleMedium)
                            Text(e.detail, style = MaterialTheme.typography.bodyMedium, color = p.mute)
                            Text(ltr(DateFormat.format("yyyy/MM/dd  hh:mm a", e.time).toString()), style = MaterialTheme.typography.labelSmall, color = p.mute)
                        }
                        Text(e.value, style = MaterialTheme.typography.titleLarge)
                        IconBtn(Icons.Rounded.Delete, t("امسح", "Delete"), tint = p.mute) { Prefs.removeEntry(e) }
                    }
                }
            }
            item { Spacer(Modifier.navigationBarsPadding().height(12.dp)) }
        }
    }
}

// ---------------------------------------------------------------- vibration meter

private class ShakeTap(ctx: Context) : SensorEventListener {
    private val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val size = 1536
    private val time = LongArray(size)
    private val x = FloatArray(size)
    private val y = FloatArray(size)
    private val z = FloatArray(size)
    private var n = 0L

    fun start() { sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_FASTEST) } }
    fun stop() = sm.unregisterListener(this)
    override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit

    @Synchronized override fun onSensorChanged(e: SensorEvent) {
        val i = (n % size).toInt()
        time[i] = e.timestamp; x[i] = e.values[0]; y[i] = e.values[1]; z[i] = e.values[2]
        n++
    }

    class Window(val axes: List<FloatArray>, val realRate: Float)

    /** The last [count] / [rate] seconds, evenly spaced. */
    @Synchronized fun window(count: Int, rate: Float): Window? {
        val have = min(n, size.toLong()).toInt()
        if (have < 32) return null
        val end = n - 1
        val newest = time[(end % size).toInt()]
        val step = (1e9 / rate).toLong()
        val start = newest - step * (count - 1)
        if (time[((n - have) % size).toInt()] > start) return null
        val out = List(3) { FloatArray(count) }
        var k = end
        var used = 0
        for (i in count - 1 downTo 0) {
            val at = start + step * i
            while (k > n - have && time[((k - 1) % size).toInt()] >= at) { k--; used++ }
            val b = (k % size).toInt()
            val a = (max(k - 1, n - have) % size).toInt()
            val f = if (time[b] == time[a]) 0f else ((at - time[a]).toFloat() / (time[b] - time[a])).coerceIn(0f, 1f)
            out[0][i] = x[a] + (x[b] - x[a]) * f
            out[1][i] = y[a] + (y[b] - y[a]) * f
            out[2][i] = z[a] + (z[b] - z[a]) * f
        }
        return Window(out, used / (count / rate))
    }
}

@Composable
fun ShakeScreen(feedback: Feedback, onBack: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    var strength by remember { mutableFloatStateOf(0f) }
    var peak by remember { mutableFloatStateOf(0f) }
    var rpm by remember { mutableStateOf<Int?>(null) }
    var wave by remember { mutableStateOf(FloatArray(0)) }

    DisposableEffect(Unit) {
        feedback.enabled = false
        onDispose { feedback.enabled = true }
    }
    LaunchedEffect(Unit) {
        val tap = ShakeTap(ctx)
        tap.start()
        try {
            while (true) {
                delay(140)
                withContext(Dispatchers.Default) {
                    val w = tap.window(512, 200f) ?: return@withContext
                    var sum = 0f
                    var strongest = 0
                    var most = 0f
                    for ((i, a) in w.axes.withIndex()) {
                        val mean = a.average().toFloat()
                        for (j in a.indices) a[j] -= mean
                        val e = a.fold(0f) { s, v -> s + v * v }
                        if (e > most) { most = e; strongest = i }
                        sum += e
                    }
                    strength = sqrt(sum / 512)
                    peak = max(peak, strength)
                    wave = w.axes[strongest].copyOf()
                    val f = Spectrum.dominant(w.axes, 200f, maxHz = min(80f, w.realRate * 0.45f))
                    rpm = if (f.clear && strength > 0.06f) (f.hz * 60).roundToInt() else null
                }
            }
        } finally { tap.stop() }
    }

    val word = when {
        strength < 0.06f -> t("ساكن", "Still")
        strength < 0.5f -> t("هادي", "Calm")
        strength < 2f -> t("متوسط", "Moderate")
        strength < 5f -> t("قوي", "Strong")
        else -> t("عنيف", "Violent")
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState())) {
        Heading(t("مقياس الاهتزاز", "Vibration meter"), onBack)
        Text(
            t("حط الموبايل فوق الغسالة وهي بتعصر، وخليه على حاجة ما بتتزحلقش.", "Put the phone on the washer while it spins, on something that won't slide."),
            Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.bodyMedium, color = p.mute,
        )
        Spacer(Modifier.height(14.dp))
        Column(Modifier.padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Card {
                Text(word, style = MaterialTheme.typography.titleLarge, color = if (strength > 2f) p.brandHi else p.good)
                Text(
                    ltr(fixed(strength, 2)) + " " + t("م/ث²", "m/s²"),
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = MaterialTheme.typography.titleLarge.fontSize * 1.9f, lineHeight = MaterialTheme.typography.titleLarge.lineHeight * 1.8f),
                )
                Canvas(Modifier.fillMaxWidth().height(120.dp)) {
                    val mid = size.height / 2
                    drawLine(p.line, Offset(0f, mid), Offset(size.width, mid), 1.dp.toPx())
                    val w = wave
                    if (w.size > 2) {
                        val scale = mid * 0.92f / max(0.4f, w.maxOf { abs(it) })
                        val path = Path()
                        for (i in w.indices) {
                            val px = i * size.width / (w.size - 1)
                            val py = mid - w[i] * scale
                            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                        }
                        drawPath(path, p.good, style = Stroke(1.8.dp.toPx(), join = StrokeJoin.Round))
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) {
                    Card {
                        Text(t("سرعة اللف", "Spin speed"), style = MaterialTheme.typography.labelMedium, color = p.mute)
                        Text(rpm?.let { ltr(it.toString()) } ?: "—", style = MaterialTheme.typography.titleLarge)
                        Text(t("لفة في الدقيقة", "turns per minute"), style = MaterialTheme.typography.labelSmall, color = p.mute)
                    }
                }
                Box(Modifier.weight(1f)) {
                    Card {
                        Text(t("أعلى رجّة", "Strongest"), style = MaterialTheme.typography.labelMedium, color = p.mute)
                        Text(ltr(fixed(peak, 2)), style = MaterialTheme.typography.titleLarge)
                        Text(t("م/ث²", "m/s²"), style = MaterialTheme.typography.labelSmall, color = p.mute)
                    }
                }
            }
            Card {
                val before = Prefs.shakeBefore
                if (before <= 0f) Text(
                    t("سجّل القراية دي «قبل»، ظبّط الرجول، وارجع قيس تاني وشوف الفرق.", "Save this as Before, level the legs, then measure again to see the change."),
                    style = MaterialTheme.typography.bodyMedium, color = p.mute,
                ) else {
                    val change = ((strength - before) / before * 100).roundToInt()
                    Text(t("قبل: ", "Before: ") + ltr(fixed(before, 2)) + "   " + t("دلوقتي: ", "Now: ") + ltr(fixed(strength, 2)))
                    Text(
                        if (change <= 0) t("أقل بنسبة ", "Down ") + ltr("${-change}%") else t("أعلى بنسبة ", "Up ") + ltr("$change%"),
                        style = MaterialTheme.typography.titleMedium, color = if (change <= 0) p.good else p.brandHi,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BigButton(t("سجّل كـ «قبل»", "Save as Before"), Modifier.weight(1f)) { Prefs.shakeBefore = strength; peak = 0f; feedback.capture() }
                    if (before > 0f) BigButton(t("امسح", "Clear"), quiet = true) { Prefs.shakeBefore = 0f; peak = 0f }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

// ---------------------------------------------------------------- ruler

@Composable
fun RulerScreen(onBack: () -> Unit) {
    val p = LocalPalette.current
    val tm = rememberTextMeasurer(64)
    val dm = LocalContext.current.resources.displayMetrics
    val pxPerMm = dm.ydpi / 25.4f * Prefs.rulerScale
    var a by remember { mutableFloatStateOf(20f) } // millimetres from the top edge of the scale
    var b by remember { mutableFloatStateOf(70f) }
    var card by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Heading(t("مسطرة", "Ruler"), onBack) {
            IconBtn(Icons.Rounded.CreditCard, t("ظبط بكارت البنك", "Calibrate with a bank card"), tint = if (card) p.good else p.text) { card = !card }
        }
        Canvas(
            Modifier.fillMaxWidth().weight(1f).pointerInput(pxPerMm) {
                var first = true
                detectDragGestures(onDragStart = { o -> first = abs(o.y / pxPerMm - a) < abs(o.y / pxPerMm - b) }) { change, _ ->
                    val v = (change.position.y / pxPerMm).coerceIn(0f, size.height / pxPerMm)
                    if (first) a = v else b = v
                }
            },
        ) {
            if (card) {
                // ISO bank card: 85.60 x 53.98 mm, long side along the phone.
                val w = 53.98f * pxPerMm
                val h = 85.6f * pxPerMm
                val at = Offset((size.width - w) / 2, 10.dp.toPx())
                drawRoundRect(p.brand, at, Size(w, h), CornerRadius(3.18f * pxPerMm))
                drawRoundRect(Color.White.copy(alpha = 0.7f), at, Size(w, h), CornerRadius(3.18f * pxPerMm), style = Stroke(1.5.dp.toPx()))
                label(tm, t("حط الكارت هنا", "Lay the card here"), 15.dp.toPx(), at + Offset(w / 2, h / 2), Color.White, maxWidth = w * 0.86f)
                return@Canvas
            }
            val top = min(a, b) * pxPerMm
            val bottom = max(a, b) * pxPerMm
            drawRect(p.brand.copy(alpha = 0.16f), Offset(0f, top), Size(size.width, bottom - top))
            var mm = 0
            while (mm * pxPerMm < size.height) {
                val y = mm * pxPerMm
                val len = when { mm % 10 == 0 -> 40; mm % 5 == 0 -> 28; else -> 17 }
                drawLine(p.text.copy(alpha = if (mm % 5 == 0) 1f else 0.6f), Offset(0f, y), Offset(len.dp.toPx(), y), (if (mm % 10 == 0) 1.8f else 1f).dp.toPx())
                if (mm % 10 == 0 && mm > 0) label(tm, "${mm / 10}", 15.dp.toPx(), Offset(56.dp.toPx(), y), p.text)
                mm++
            }
            var s = 0
            while (s * pxPerMm * 25.4f / 16 < size.height) {
                val y = s * pxPerMm * 25.4f / 16
                val len = when { s % 16 == 0 -> 40; s % 8 == 0 -> 30; s % 4 == 0 -> 22; else -> 13 }
                drawLine(p.mute, Offset(size.width - len.dp.toPx(), y), Offset(size.width, y), 1.dp.toPx())
                if (s % 16 == 0 && s > 0) label(tm, "${s / 16}″", 13.dp.toPx(), Offset(size.width - 58.dp.toPx(), y), p.mute)
                s++
            }
            for (y in floatArrayOf(top, bottom)) {
                drawLine(p.brandHi, Offset(0f, y), Offset(size.width, y), 2.5.dp.toPx())
                drawCircle(p.brandHi, 13.dp.toPx(), Offset(size.width / 2, y))
                for (k in -1..1) drawLine(Color.White, Offset(size.width / 2 - 5.dp.toPx(), y + k * 3.5.dp.toPx()), Offset(size.width / 2 + 5.dp.toPx(), y + k * 3.5.dp.toPx()), 1.4.dp.toPx())
            }
            val d = abs(b - a)
            val mid = Offset(size.width / 2, (top + bottom) / 2)
            if (bottom - top > 96.dp.toPx()) {
                label(tm, ltr(fixed(d / 10f, 2)) + " " + t("سم", "cm"), 30.dp.toPx(), mid - Offset(0f, 9.dp.toPx()), p.text, FontWeight.ExtraBold)
                label(tm, ltr(fixed(d / 25.4f, 2) + "″"), 14.dp.toPx(), mid + Offset(0f, 21.dp.toPx()), p.mute)
            } else label(tm, ltr(fixed(d / 10f, 2)) + " " + t("سم", "cm"), 26.dp.toPx(), Offset(size.width / 2, min(bottom + 44.dp.toPx(), size.height - 24.dp.toPx())), p.text, FontWeight.ExtraBold)
        }
        if (card) Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
            Text(
                t("حرّك لحد ما الرسمة تبقى قد الكارت بالظبط.", "Slide until the drawing is exactly the size of the card."),
                style = MaterialTheme.typography.bodyMedium, color = p.mute, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
            Slider(Prefs.rulerScale, { Prefs.rulerScale = it }, valueRange = 0.8f..1.25f)
            BigButton(t("تمام، اتظبطت", "Done"), Modifier.fillMaxWidth()) { card = false }
        }
    }
}
