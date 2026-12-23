package com.aswany.balance.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Kitchen
import androidx.compose.material.icons.rounded.LocalLaundryService
import androidx.compose.material.icons.rounded.OutdoorGrill
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.TableRestaurant
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.aswany.balance.core.Feedback
import com.aswany.balance.core.LevelEngine
import com.aswany.balance.core.LevelMath
import com.aswany.balance.core.Legs
import com.aswany.balance.core.Prefs
import com.aswany.balance.core.t
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private class Thing(val ar: String, val en: String, val icon: ImageVector, val w: Int, val d: Int)

private val things = listOf(
    Thing("غسالة", "Washer", Icons.Rounded.LocalLaundryService, 60, 55),
    Thing("تلاجة", "Fridge", Icons.Rounded.Kitchen, 70, 70),
    Thing("بوتاجاز", "Stove", Icons.Rounded.OutdoorGrill, 60, 60),
    Thing("ترابيزة", "Table", Icons.Rounded.TableRestaurant, 120, 80),
    Thing("حاجة تانية", "Other", Icons.Rounded.Tune, 100, 60),
    Thing("رف أو برواز", "Shelf or frame", Icons.Rounded.Image, 80, 25),
)
private const val SHELF = 5

private fun legName(i: Int) = when (i) {
    0 -> t("اللي قدام شمال", "Front left")
    1 -> t("اللي قدام يمين", "Front right")
    2 -> t("اللي ورا شمال", "Back left")
    else -> t("اللي ورا يمين", "Back right")
}

/** "لفة وربع" reads faster than 1.25 when you are on the floor with a spanner. */
fun turns(mm: Float, pitch: Float): String {
    val q = (mm / pitch * 4).roundToInt()
    if (q <= 0) return t("أقل من ربع لفة", "under a quarter turn")
    val whole = q / 4
    val rest = q % 4
    if (Prefs.english) {
        val part = listOf("", "¼", "½", "¾")[rest]
        return if (whole == 0) "$part turn" else "$whole$part turn" + if (q > 4) "s" else ""
    }
    fun n(k: Int) = when (k) { 1 -> "لفة"; 2 -> "لفتين"; in 3..10 -> "$k لفات"; else -> "$k لفة" }
    return when (rest) {
        0 -> n(whole)
        1 -> if (whole == 0) "ربع لفة" else n(whole) + " وربع"
        2 -> if (whole == 0) "نص لفة" else n(whole) + " ونص"
        else -> n(whole + 1) + " إلا ربع"
    }
}

@Composable
fun AssistantScreen(engine: LevelEngine, feedback: Feedback) {
    val p = LocalPalette.current
    val shelf = Prefs.assistKind == SHELF
    // Refreshed a few times a second: these are instructions, not a gauge.
    var tx by remember { mutableStateOf(0f) }
    var ty by remember { mutableStateOf(0f) }
    var edge by remember { mutableStateOf(0f) }

    DisposableEffect(shelf) {
        engine.release()
        engine.forced = if (shelf) 2 else 1
        onDispose { engine.forced = 0 }
    }
    LaunchedEffect(Unit) {
        while (true) {
            val r = engine.live
            tx += (r.tx - tx) * 0.45f; ty += (r.ty - ty) * 0.45f; edge += (r.edge - edge) * 0.45f
            delay(130)
        }
    }
    val w = Prefs.assistWidth * 10f
    val d = Prefs.assistDepth * 10f
    val raise = Legs.raise(tx, ty, w, d)
    val done = engine.level
    val wild = if (shelf) abs(edge) > 20f else LevelMath.incline(tx, ty) > 12f

    DisposableEffect(Unit) {
        feedback.script = {
            val r = engine.live
            if (Prefs.assistKind == SHELF) {
                val s = Legs.shelf(r.edge, Prefs.assistWidth * 10f)
                (if (s > 0) t("ارفع الطرف الشمال ", "Raise the left end ") else t("ارفع الطرف اليمين ", "Raise the right end ")) + mm(abs(s))
            } else {
                val h = Legs.raise(r.tx, r.ty, Prefs.assistWidth * 10f, Prefs.assistDepth * 10f)
                val i = h.indices.maxBy { h[it] }
                t("علّي الرجل ", "Raise the leg at the ") + legName(i) + "، " + turns(h[i], Prefs.pitch)
            }
        }
        onDispose { feedback.script = null }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())) {
        Heading(t("ظبّطلي الجهاز", "Level my appliance")) {
            IconBtn(
                Icons.Rounded.RecordVoiceOver, t("قولّي بالكلام", "Speak to me"),
                tint = if (Prefs.voice) p.good else p.mute,
            ) { Prefs.voice = !Prefs.voice; if (Prefs.voice) { feedback.prepareVoice(); feedback.say(t("هقولك تعلّي أنهي رجل", "I'll tell you which leg to raise"), true) } }
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            things.forEachIndexed { i, x ->
                Chip(t(x.ar, x.en), Prefs.assistKind == i, icon = x.icon) {
                    Prefs.assistKind = i; Prefs.assistWidth = x.w; Prefs.assistDepth = x.d
                }
            }
        }
        Text(
            if (shelf) t("وقّف الموبايل على جنبه فوق الرف في النص.", "Stand the phone on its side in the middle of the shelf.")
            else t("حط الموبايل على ضهره في نص الجهاز من فوق، وراسه ناحية الحيطة.", "Lay the phone in the middle of the top, its head towards the wall."),
            Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            style = MaterialTheme.typography.bodyMedium, color = p.mute,
        )
        if (shelf) ShelfPicture(edge, w, done) else LegsPicture(engine, raise, w / d, done)

        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Card {
                when {
                    done -> {
                        Text(t("مظبوط", "Level"), style = MaterialTheme.typography.titleLarge, color = p.good)
                        Text(
                            if (shelf) t("علّم على الحيطة دلوقتي.", "Mark the wall now.")
                            else t("اربط صامولة الزنق في كل رجل عشان ما تتحركش مع الاهتزاز.", "Tighten the lock nut on every leg so vibration can't move them."),
                            style = MaterialTheme.typography.bodyMedium, color = p.mute,
                        )
                    }
                    wild -> {
                        Text(t("الميل كبير أوي", "That's a big tilt"), style = MaterialTheme.typography.titleMedium)
                        Text(
                            t("اتأكد إن الموبايل محطوط زي الشرح فوق.", "Check the phone is placed as described above."),
                            style = MaterialTheme.typography.bodyMedium, color = p.mute,
                        )
                    }
                    shelf -> {
                        val s = Legs.shelf(edge, w)
                        Text(
                            (if (s > 0) t("ارفع الطرف الشمال ", "Raise the left end ") else t("ارفع الطرف اليمين ", "Raise the right end ")) + mm(abs(s)),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    else -> {
                        val order = raise.indices.sortedByDescending { raise[it] }.filter { raise[it] > Prefs.pitch / 8 }
                        order.forEachIndexed { n, i ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    t("الرجل ", "") + legName(i), Modifier.weight(1f),
                                    style = if (n == 0) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                                )
                                Text(
                                    t("علّيها ", "up ") + turns(raise[i], Prefs.pitch),
                                    style = if (n == 0) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                                    color = if (n == 0) p.good else p.text,
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        val keep = raise.indices.minBy { raise[it] }
                        Text(
                            t("سيب الرجل ${legName(keep)} زي ما هي، دي أعلى واحدة.", "Leave the ${legName(keep).lowercase()} leg alone, it's the highest."),
                            style = MaterialTheme.typography.bodyMedium, color = p.mute,
                        )
                    }
                }
            }
            Card {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Stepper(if (shelf) t("الطول", "Length") else t("العرض", "Width"), Prefs.assistWidth, t("سم", "cm"), 10..400, 5, Modifier.weight(1f)) { Prefs.assistWidth = it }
                    if (!shelf) Stepper(t("العمق", "Depth"), Prefs.assistDepth, t("سم", "cm"), 10..400, 5, Modifier.weight(1f)) { Prefs.assistDepth = it }
                }
                if (!shelf) {
                    Spacer(Modifier.height(14.dp))
                    Text(t("تخانة مسمار الرجل", "Leg bolt size"), style = MaterialTheme.typography.labelMedium, color = p.mute)
                    Spacer(Modifier.height(6.dp))
                    val pitches = listOf(1.25f, 1.5f, 1.75f)
                    Choices(listOf("M8", "M10", "M12"), pitches.indexOfFirst { abs(it - Prefs.pitch) < 0.01f }) { Prefs.pitch = pitches[it] }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        t("اللفة الواحدة بترفع ${ltr(Prefs.pitch.toString())} مم. أغلب الغسالات M10.", "One turn lifts ${Prefs.pitch} mm. Most washers use M10."),
                        style = MaterialTheme.typography.bodyMedium, color = p.mute,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

/** Seen from above, the way the person stands in front of it. */
@Composable
private fun LegsPicture(engine: LevelEngine, raise: FloatArray, ratio: Float, done: Boolean) {
    val p = LocalPalette.current
    val tm = rememberTextMeasurer(24)
    Canvas(Modifier.fillMaxWidth().height(310.dp).padding(horizontal = 20.dp)) {
        val wall = 26.dp.toPx()
        drawRect(p.raised, size = Size(size.width, wall))
        var x = -wall
        while (x < size.width) {
            drawLine(p.line, Offset(max(0f, x), if (x < 0) wall + x else wall), Offset(min(size.width, x + wall), if (x + wall > size.width) x + wall - size.width else 0f), 1.5.dp.toPx())
            x += 9.dp.toPx()
        }
        val sign = Size(74.dp.toPx(), wall)
        drawRect(p.raised, Offset(size.width / 2 - sign.width / 2, 0f), sign)
        label(tm, t("الحيطة", "Wall"), 13.dp.toPx(), Offset(size.width / 2, wall / 2), p.mute)
        val foot = 36.dp.toPx()
        val roomW = size.width - foot * 2
        val roomH = size.height - wall - foot * 2 - 8.dp.toPx()
        val shape = ratio.coerceIn(0.7f, 2.4f)
        val w = min(roomW, roomH * shape)
        val h = min(roomH, w / shape)
        val c = Offset(size.width / 2, wall + 8.dp.toPx() + foot + roomH / 2)
        val at = c - Offset(w / 2, h / 2)
        drawRoundRect(p.card, at, Size(w, h), CornerRadius(12.dp.toPx()))
        drawRoundRect(p.line, at, Size(w, h), CornerRadius(12.dp.toPx()), style = Stroke(2.dp.toPx()))

        // The phone on top, with its own live bubble.
        val ph = min(h * 0.62f, 104.dp.toPx())
        val pw = ph * 0.5f
        drawRoundRect(p.bg, c - Offset(pw / 2, ph / 2), Size(pw, ph), CornerRadius(8.dp.toPx()))
        drawRoundRect(p.mute, c - Offset(pw / 2, ph / 2), Size(pw, ph), CornerRadius(8.dp.toPx()), style = Stroke(2.dp.toPx()))
        drawLine(p.mute, c + Offset(-pw * 0.12f, -ph * 0.43f), c + Offset(pw * 0.12f, -ph * 0.43f), 2.dp.toPx())
        val r = engine.live
        val vr = pw * 0.36f
        drawCircle(p.vial, vr, c)
        val n = hypot(r.tx, r.ty)
        val far = LevelMath.travel(r.incline) * vr * 0.68f
        val b = if (n < 1e-4f) c else c + Offset(r.tx / n * far, -r.ty / n * far)
        drawCircle(p.ink, vr * 0.38f, c, style = Stroke(1.4.dp.toPx()))
        drawCircle(Color.White, vr * 0.3f, b)
        drawCircle(p.ink, vr * 0.3f, b, style = Stroke(1.dp.toPx()))

        val top = raise.max()
        for (i in 0..3) {
            val o = c + Offset(if (i % 2 == 0) -w / 2 else w / 2, if (i < 2) h / 2 else -h / 2)
            val idle = done || raise[i] <= Prefs.pitch / 8
            val fill = when { done -> p.vial; idle -> p.raised; raise[i] >= top - 0.01f -> p.brandHi; else -> p.brand }
            drawCircle(p.bg, foot + 3.dp.toPx(), o)
            drawCircle(fill, foot, o)
            val ink = when { done -> p.ink; idle -> p.text; else -> Color.White }
            if (idle) label(tm, if (done) "✓" else t("سيبها", "Leave"), (if (done) 24 else 12).dp.toPx(), o, ink)
            else {
                val far10 = raise[i] >= 99.5f
                label(tm, ltr("+" + fixed(if (far10) raise[i] / 10 else raise[i], if (raise[i] >= 9.95f && !far10) 0 else 1)), 18.dp.toPx(), o - Offset(0f, 7.dp.toPx()), ink, FontWeight.ExtraBold)
                label(tm, if (far10) t("سم", "cm") else t("مم", "mm"), 11.dp.toPx(), o + Offset(0f, 13.dp.toPx()), ink, FontWeight.Normal)
            }
        }
    }
}

@Composable
private fun ShelfPicture(edge: Float, width: Float, done: Boolean) {
    val p = LocalPalette.current
    val tm = rememberTextMeasurer(8)
    Canvas(Modifier.fillMaxWidth().height(210.dp).padding(horizontal = 20.dp)) {
        val c = Offset(size.width / 2, size.height * 0.56f)
        val w = size.width * 0.86f
        drawLine(p.good.copy(alpha = 0.8f), c - Offset(size.width / 2, 0f), c + Offset(size.width / 2, 0f), 2.dp.toPx())
        // Exaggerated so that a millimetre is visible.
        val lean = -(LevelMath.travel(edge) * 16f)
        rotate(lean, c) {
            val th = 16.dp.toPx()
            drawRoundRect(if (done) p.vial else p.brand, c - Offset(w / 2, th / 2), Size(w, th), CornerRadius(5.dp.toPx()))
            val ph = 34.dp.toPx()
            drawRoundRect(p.card, c - Offset(ph, th / 2 + ph), Size(ph * 2, ph), CornerRadius(6.dp.toPx()))
            drawRoundRect(p.mute, c - Offset(ph, th / 2 + ph), Size(ph * 2, ph), CornerRadius(6.dp.toPx()), style = Stroke(2.dp.toPx()))
        }
        if (!done) {
            val s = Legs.shelf(edge, width)
            val x = if (s > 0) c.x - w * 0.36f else c.x + w * 0.36f
            label(tm, "↑ " + mm(abs(s)), 20.dp.toPx(), Offset(x, c.y + 56.dp.toPx()), p.text, FontWeight.ExtraBold)
        }
    }
}
