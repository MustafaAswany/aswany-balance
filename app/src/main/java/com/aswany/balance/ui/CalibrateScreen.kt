package com.aswany.balance.ui

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aswany.balance.core.Feedback
import com.aswany.balance.core.LevelEngine
import com.aswany.balance.core.Prefs
import com.aswany.balance.core.flipBias
import com.aswany.balance.core.t
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.hypot

/** 0 first reading, 1 turning, 2 done, 3 didn't work */
@Composable
fun CalibrateScreen(engine: LevelEngine, feedback: Feedback, onBack: () -> Unit) {
    val p = LocalPalette.current
    var kind by remember { mutableIntStateOf(0) } // 0 lying on its back, 1 standing on a side
    var step by remember { mutableIntStateOf(0) }
    var progress by remember { mutableFloatStateOf(0f) }
    var found by remember { mutableFloatStateOf(0f) }
    var run by remember { mutableIntStateOf(0) }
    var wrongWay by remember { mutableStateOf(false) }

    DisposableEffect(kind) {
        engine.release(); engine.forced = kind + 1; feedback.enabled = false
        onDispose { engine.forced = 0; feedback.enabled = true }
    }

    LaunchedEffect(kind, run) {
        step = 0; progress = 0f; wrongWay = false

        /** Waits for the phone to rest the right way up, then averages half a second of readings. */
        suspend fun rest(after: Long, ready: () -> Boolean): Triple<Float, Float, Int> {
            while (true) {
                delay(30)
                val now = SystemClock.elapsedRealtime()
                val z = abs(engine.live.lean)
                wrongWay = if (kind == 0) z < 45f else z > 35f
                val ok = !wrongWay && engine.steady && engine.movedAt >= after && ready()
                progress = if (ok) ((now - engine.steadySince) / 1500f).coerceIn(0f, 1f) else 0f
                if (progress < 1f) continue
                var a = 0f; var b = 0f; var n = 0
                repeat(25) { a += if (kind == 0) engine.rawX else engine.rawEdge; b += engine.rawY; n++; delay(20) }
                if (engine.steady) return Triple(a / n, b / n, engine.live.quadrant)
            }
        }

        val first = rest(0) { true }
        feedback.capture()
        feedback.say(t("لفه نص لفة وهو مكانه", "Now turn it half way round"), true)
        engine.resetYaw()
        step = 1; progress = 0f
        delay(400)
        val from = SystemClock.elapsedRealtime()
        val second = rest(from) { !engine.hasGyro || abs(engine.yaw) in 150f..210f }

        val x = flipBias(first.first, second.first)
        val y = flipBias(first.second, second.second)
        val size = if (kind == 0) hypot(x, y) else abs(x)
        if (size > 6f || (kind == 1 && first.third != second.third)) { step = 3; return@LaunchedEffect }
        if (kind == 0) { Prefs.biasX = x; Prefs.biasY = y } else Prefs.setEdgeBias(first.third, x)
        Prefs.calibratedAt = System.currentTimeMillis()
        found = size
        step = 2
        feedback.levelReached()
    }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()),
    ) {
        Heading(t("معايرة", "Calibrate"), onBack)
        Column(Modifier.padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Choices(listOf(t("على ضهره", "On its back"), t("على جنبه", "On its side")), kind) { kind = it }
            Card {
                Text(
                    when (step) {
                        0 -> if (kind == 0) t("1. حط الموبايل على ضهره وسيبه", "1. Lay the phone on its back and let go")
                        else t("1. وقّف الموبايل على جنبه وسنده", "1. Stand the phone on its side, resting on something")
                        1 -> t("2. لفه نص لفة وهو في نفس المكان", "2. Turn it half way round on the same spot")
                        2 -> t("اتعاير", "Calibrated")
                        else -> t("ما ظبطتش", "That didn't work")
                    },
                    style = MaterialTheme.typography.titleLarge,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    when (step) {
                        0 -> if (wrongWay) t("الموبايل مش في الوضع ده لسه.", "The phone isn't in that position yet.")
                        else t("أي سطح ثابت ينفع، حتى لو مايل. هترن لوحدها.", "Any firm surface works, even a sloping one. It rings by itself.")
                        1 -> if (kind == 0) t("خليه نايم زي ما هو، وخلي راسه مكان رجله.", "Keep it flat and swap its head and foot.")
                        else t("خلي ضهره مكان وشه، وواقف على نفس الجنب.", "Swap its front and back, still standing on the same side.")
                        2 -> t("الموبايل كان غلطان ", "The phone was off by ") + ltr(fixed(found, 2) + "°") + t("، واتصلحت.", ", now corrected.")
                        else -> t("القرايتين بعيد عن بعض. اتأكد إنه رجع لنفس المكان بعد ما اتلف.", "The two readings were too far apart. Make sure it goes back on the same spot after turning.")
                    },
                    color = p.mute,
                )
                TurnPicture(step, kind, progress, engine)
            }
            if (step >= 2) {
                BigButton(if (step == 2) t("تمام", "Done") else t("جرّب تاني", "Try again"), Modifier.fillMaxWidth()) { if (step == 2) onBack() else run++ }
                if (step == 2) BigButton(
                    if (kind == 0) t("عاير الجنب كمان", "Calibrate its side too") else t("عاير الضهر كمان", "Calibrate its back too"),
                    Modifier.fillMaxWidth(), quiet = true,
                ) { kind = 1 - kind }
            }
            if (Prefs.calibratedAt != 0L && step < 2) BigButton(t("ارجع لمعايرة المصنع", "Back to factory values"), Modifier.fillMaxWidth(), quiet = true) {
                Prefs.biasX = 0f; Prefs.biasY = 0f
                for (q in 0..3) Prefs.setEdgeBias(q, 0f)
                Prefs.calibratedAt = 0L
                run++
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun TurnPicture(step: Int, kind: Int, progress: Float, engine: LevelEngine) {
    val p = LocalPalette.current
    Canvas(Modifier.fillMaxWidth().height(270.dp)) {
        val c = center
        val ring = 112.dp.toPx()
        drawCircle(p.raised, ring, c)
        drawCircle(p.line, ring, c, style = Stroke(3.dp.toPx()))
        val box = Offset(c.x - ring, c.y - ring)
        val span = Size(ring * 2, ring * 2)
        val yaw = if (step == 1) engine.yaw.also { engine.live } else 0f
        if (step == 1 && engine.hasGyro) drawArc(p.brandHi, -90f, -yaw.coerceIn(-180f, 180f), false, box, span, style = Stroke(6.dp.toPx(), cap = StrokeCap.Round))
        if (progress > 0f) drawArc(p.good, -90f, 360f * progress, false, box, span, style = Stroke(8.dp.toPx(), cap = StrokeCap.Round))
        if (step == 2) drawCircle(p.good, ring, c, style = Stroke(8.dp.toPx()))

        run {
            if (kind == 0) {
                val h = 140.dp.toPx()
                val w = 70.dp.toPx()
                drawRoundRect(p.brand, c - Offset(w / 2, h / 2), Size(w, h), CornerRadius(13.dp.toPx()))
                drawRoundRect(p.bg, c - Offset(w / 2 - 5.dp.toPx(), h / 2 - 5.dp.toPx()), Size(w - 10.dp.toPx(), h - 10.dp.toPx()), CornerRadius(9.dp.toPx()))
                drawCircle(p.vial, 5.dp.toPx(), c - Offset(0f, h / 2 - 18.dp.toPx()))
            } else {
                // Seen from above: a phone standing on its side is a thin bar; the lit face is the screen.
                val w = 140.dp.toPx()
                val h = 20.dp.toPx()
                drawRoundRect(p.brand, c - Offset(w / 2, h / 2), Size(w, h), CornerRadius(6.dp.toPx()))
                drawRoundRect(p.vial, c + Offset(-w / 2 + 6.dp.toPx(), h / 2 - 6.dp.toPx()), Size(w - 12.dp.toPx(), 5.dp.toPx()), CornerRadius(3.dp.toPx()))
            }
        }
        if (step == 1) {
            // Which way to go, when nothing has turned yet.
            val r = ring * 0.8f
            if (abs(yaw) < 12f) {
                drawArc(p.good, -60f, 100f, false, c - Offset(r, r), Size(r * 2, r * 2), style = Stroke(5.dp.toPx(), cap = StrokeCap.Round))
                rotate(40f, c) {
                    val tip = c + Offset(r, 0f)
                    val a = 11.dp.toPx()
                    drawPath(Path().apply { moveTo(tip.x - a, tip.y - 2f); lineTo(tip.x + a, tip.y - 2f); lineTo(tip.x, tip.y + a * 1.4f); close() }, p.good)
                }
            }
        }
    }
}
