package com.aswany.balance.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aswany.balance.core.LevelMath
import com.aswany.balance.core.Reading
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/* The two vials, drawn from scratch every frame. */

fun DrawScope.label(
    tm: TextMeasurer, s: String, px: Float, center: Offset, color: Color,
    weight: FontWeight = FontWeight.SemiBold, maxWidth: Float = Float.MAX_VALUE,
): Size {
    fun lay(size: Float) = tm.measure(
        s, TextStyle(fontFamily = Alexandria, fontWeight = weight, fontSize = size.toSp()),
        softWrap = false, maxLines = 1,
    )
    var l = lay(px)
    if (l.size.width > maxWidth) l = lay(px * maxWidth / l.size.width)
    drawText(l, color, Offset(center.x - l.size.width / 2f, center.y - l.size.height / 2f))
    return Size(l.size.width.toFloat(), l.size.height.toFloat())
}

/** A big reading. The digits stay centred; the unit hangs beside them. */
fun DrawScope.bigNumber(tm: TextMeasurer, value: String, unit: String, px: Float, center: Offset, color: Color) {
    val v = tm.measure(
        value,
        TextStyle(
            fontFamily = Alexandria, fontWeight = FontWeight.ExtraBold, fontSize = px.toSp(),
            fontFeatureSettings = "tnum",
        ),
        softWrap = false, maxLines = 1,
    )
    val short = unit.length == 1 // °, % hang outside; words count towards the centring
    val u = tm.measure(
        unit,
        TextStyle(fontFamily = Alexandria, fontWeight = FontWeight.SemiBold, fontSize = (px * if (short) 0.62f else 0.28f).toSp()),
        softWrap = false, maxLines = 1,
    )
    val left = center.x - v.size.width / 2f - if (short) 0f else (u.size.width + px * 0.1f) / 2f
    val top = center.y - v.size.height / 2f
    drawText(v, color, Offset(left, top))
    // A degree sign sits level with the tops of the digits; other units share their baseline.
    val rise = if (unit == "°") px * 0.74f - px * 0.62f * 0.74f else 0f
    drawText(u, color, Offset(left + v.size.width + px * if (short) 0.06f else 0.1f, top + v.firstBaseline - u.firstBaseline - rise))
}

/** Bullseye vial for a phone lying on a surface. */
fun DrawScope.bullseye(p: Palette, r: Reading, target: Float, c: Offset, radius: Float) {
    val rim = radius * 1.17f
    drawCircle(Color.Black.copy(alpha = 0.10f), rim * 1.03f, c + Offset(0f, radius * 0.05f))
    drawCircle(Color.Black.copy(alpha = 0.20f), rim * 1.005f, c + Offset(0f, radius * 0.03f))
    drawCircle(
        Brush.linearGradient(
            listOf(p.brandHi, p.brand, p.brandLo),
            c + Offset(-rim * 0.7f, -rim * 0.7f), c + Offset(rim * 0.7f, rim * 0.75f),
        ), rim, c,
    )
    drawCircle(
        Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.55f), Color.Transparent, Color.Transparent),
            c + Offset(-rim * 0.6f, -rim * 0.8f), c + Offset(rim * 0.4f, rim * 0.6f),
        ), rim - 1.dp.toPx(), c, style = Stroke(1.6.dp.toPx()),
    )
    for (i in 0 until 72) {
        val a = i * 5 * PI / 180
        val big = i % 6 == 0
        val d = Offset(sin(a).toFloat(), -cos(a).toFloat())
        drawLine(
            Color.White.copy(alpha = if (big) 0.9f else 0.42f),
            c + d * (radius * if (big) 1.065f else 1.09f), c + d * (radius * 1.125f),
            (if (big) 2.2f else 1.1f).dp.toPx(), StrokeCap.Round,
        )
    }
    drawCircle(Color(0xFF3B1210), radius * 1.035f, c)

    drawCircle(
        Brush.radialGradient(
            0f to p.vialHi, 0.5f to p.vial, 1f to p.vialLo,
            center = c + Offset(-radius * 0.22f, -radius * 0.28f), radius = radius * 1.42f,
        ), radius, c,
    )
    drawCircle(
        Brush.radialGradient(0.8f to Color.Transparent, 1f to Color(0xFF223000).copy(alpha = 0.55f), center = c, radius = radius),
        radius, c,
    )

    val bubble = radius * 0.205f
    val reach = radius - bubble * 1.1f
    val ink = p.ink
    val hair = 1.3.dp.toPx()
    drawLine(ink.copy(alpha = 0.30f), c - Offset(radius * 0.93f, 0f), c + Offset(radius * 0.93f, 0f), hair)
    drawLine(ink.copy(alpha = 0.30f), c - Offset(0f, radius * 0.93f), c + Offset(0f, radius * 0.93f), hair)
    for (deg in intArrayOf(2, 5, 10)) {
        drawCircle(ink.copy(alpha = 0.22f), LevelMath.travel(deg.toFloat()) * reach + bubble * 0.2f, c, style = Stroke(hair))
    }
    if (target > 0f) drawCircle(p.brandLo, LevelMath.travel(target) * reach, c, style = Stroke(3.4.dp.toPx()))
    else drawCircle(ink.copy(alpha = 0.92f), bubble * 1.2f, c, style = Stroke(3.dp.toPx()))

    val size = hypot(r.tx, r.ty)
    val far = LevelMath.travel(r.incline) * reach
    val at = if (size < 1e-4f) c else c + Offset(r.tx / size * far, -r.ty / size * far)
    drawCircle(Color(0xFF2C3A00).copy(alpha = 0.30f), bubble * 1.05f, at + Offset(bubble * 0.05f, bubble * 0.16f))
    drawCircle(
        Brush.radialGradient(
            0f to Color.White, 0.45f to p.vialHi, 0.86f to p.vial.copy(alpha = 0.9f), 1f to p.vialLo,
            center = at + Offset(bubble * 0.18f, bubble * 0.26f), radius = bubble * 1.25f,
        ), bubble, at,
    )
    drawCircle(ink.copy(alpha = 0.62f), bubble, at, style = Stroke(1.6.dp.toPx()))
    drawOval(
        Color.White.copy(alpha = 0.95f),
        at + Offset(-bubble * 0.62f, -bubble * 0.66f), Size(bubble * 0.5f, bubble * 0.3f),
    )
    // With a goal angle, the dot in the bubble has to land on the red ring.
    if (target > 0f) drawCircle(p.brandLo, bubble * 0.17f, at)

    // Light on the glass.
    val g = radius * 0.88f
    drawArc(
        Color.White.copy(alpha = 0.34f), 205f, 58f, false, c - Offset(g, g), Size(g * 2, g * 2),
        style = Stroke(radius * 0.055f, cap = StrokeCap.Round),
    )
    drawArc(
        Color.White.copy(alpha = 0.22f), 270f, 9f, false, c - Offset(g, g), Size(g * 2, g * 2),
        style = Stroke(radius * 0.055f, cap = StrokeCap.Round),
    )
}

/** Box-beam level for a phone standing on its side. Everything is drawn around [c], already upright. */
fun DrawScope.beam(tm: TextMeasurer, p: Palette, r: Reading, target: Float, c: Offset, w: Float, h: Float, pxPerMm: Float, horizon: Color) {
    val reachOut = w * 0.56f
    rotate(r.edge, c) {
        drawLine(
            horizon, c - Offset(reachOut, 0f), c + Offset(reachOut, 0f), 2.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(9.dp.toPx(), 7.dp.toPx())),
        )
    }
    val left = c.x - w / 2
    val top = c.y - h / 2
    val round = CornerRadius(h * 0.09f)
    drawRoundRect(Color.Black.copy(alpha = 0.22f), Offset(left, top + h * 0.05f), Size(w, h), round)
    drawRoundRect(
        Brush.verticalGradient(
            0f to p.brandHi, 0.13f to p.brand, 0.17f to p.brandLo, 0.20f to p.brand,
            0.80f to p.brand, 0.83f to p.brandLo, 0.87f to p.brandHi, 1f to p.brandLo,
            startY = top, endY = top + h,
        ), Offset(left, top), Size(w, h), round,
    )
    drawLine(Color.White.copy(alpha = 0.45f), Offset(left + h * 0.1f, top + 1.5f), Offset(left + w - h * 0.1f, top + 1.5f), 1.4.dp.toPx())

    // A true millimetre scale on the upper edge.
    val cap = h * 0.13f
    var i = 0
    while (true) {
        val x = left + cap + h * 0.06f + i * pxPerMm
        if (x > left + w - cap - h * 0.06f) break
        val len = when { i % 10 == 0 -> 0.125f; i % 5 == 0 -> 0.095f; else -> 0.06f }
        drawLine(Color.White.copy(alpha = if (i % 5 == 0) 0.85f else 0.5f), Offset(x, top + 2.dp.toPx()), Offset(x, top + h * len + 2.dp.toPx()), 1.dp.toPx())
        i++
    }

    val rubber = Color(0xFF1D1918)
    drawRoundRect(rubber, Offset(left - 2, top - 2), Size(cap, h + 4), round)
    drawRoundRect(rubber, Offset(left + w - cap + 2, top - 2), Size(cap, h + 4), round)

    // Main tube.
    val tw = w * 0.44f
    val th = h * 0.40f
    val tube = Offset(c.x - tw / 2, c.y - th / 2)
    val m = h * 0.055f
    drawRoundRect(Color(0xFF2B0D0B), tube - Offset(m, m), Size(tw + 2 * m, th + 2 * m), CornerRadius((th + 2 * m) / 2))
    vial(p, tube, Size(tw, th))
    val bw = th * 1.25f
    val reach = tw / 2 - bw / 2 - th * 0.08f
    if (target > 0f) for (s in intArrayOf(-1, 1)) {
        val x = c.x + s * LevelMath.travel(target) * reach
        drawRoundRect(p.brand.copy(alpha = 0.35f), Offset(x - bw / 2, tube.y), Size(bw, th), CornerRadius(th / 2))
        drawLine(p.brandLo, Offset(x, tube.y), Offset(x, tube.y + th), 2.5.dp.toPx())
    }
    bubble(p, Offset(c.x + LevelMath.travel(r.edge) * reach, c.y), Size(bw, th * 0.80f))
    if (target == 0f) for (s in intArrayOf(-1, 1)) {
        val x = c.x + s * (bw / 2 + 3.dp.toPx())
        drawLine(p.ink, Offset(x, tube.y + 1), Offset(x, tube.y + th - 1), 2.6.dp.toPx())
    }

    // Name on one side; on the other a round window whose bubble follows the lean of the wall.
    label(tm, "ASWANY", h * 0.135f, Offset(left + (cap + (w - tw) / 2 - m) / 2, c.y), Color.White.copy(alpha = 0.92f), FontWeight.ExtraBold, (w - tw) / 2 - cap - 3 * m)
    val o = Offset(left + w - (cap + (w - tw) / 2 - m) / 2, c.y)
    val or = min(h * 0.25f, ((w - tw) / 2 - cap) * 0.36f)
    drawCircle(Color(0xFF2B0D0B), or * 1.16f, o)
    drawCircle(Color.Black.copy(alpha = 0.55f), or, o)
    val v = Size(or * 0.72f, or * 1.72f)
    vial(p, o - Offset(v.width / 2, v.height / 2), v, upright = true)
    bubble(p, o - Offset(0f, LevelMath.travel(r.lean) * or * 0.52f), Size(v.width * 0.78f, v.width * 0.72f))
    for (s in intArrayOf(-1, 1)) drawLine(p.ink, o + Offset(-v.width / 2, s * v.width * 0.46f), o + Offset(v.width / 2, s * v.width * 0.46f), 1.4.dp.toPx())
}

private fun DrawScope.vial(p: Palette, at: Offset, size: Size, upright: Boolean = false) {
    val r = CornerRadius(min(size.width, size.height) / 2)
    val stops = arrayOf(0f to p.vialLo, 0.22f to p.vial, 0.46f to p.vialHi, 0.72f to p.vial, 1f to p.vialLo)
    drawRoundRect(
        if (upright) Brush.horizontalGradient(*stops, startX = at.x, endX = at.x + size.width)
        else Brush.verticalGradient(*stops, startY = at.y, endY = at.y + size.height),
        at, size, r,
    )
    if (!upright) drawRoundRect(
        Color.White.copy(alpha = 0.5f), at + Offset(size.height * 0.45f, size.height * 0.11f),
        Size(size.width - size.height * 0.9f, size.height * 0.07f), CornerRadius(size.height),
    )
}

private fun DrawScope.bubble(p: Palette, c: Offset, size: Size) {
    val at = Offset(c.x - size.width / 2, c.y - size.height / 2)
    val r = CornerRadius(size.height / 2)
    drawRoundRect(Color(0xFF2C3A00).copy(alpha = 0.28f), at + Offset(0f, size.height * 0.09f), size, r)
    drawRoundRect(
        Brush.verticalGradient(0f to p.vial, 0.35f to p.vialHi, 0.8f to Color.White, 1f to p.vialHi, startY = at.y, endY = at.y + size.height),
        at, size, r,
    )
    drawRoundRect(p.ink.copy(alpha = 0.55f), at, size, r, style = Stroke(1.4.dp.toPx()))
    drawRoundRect(
        Color.White, at + Offset(size.width * 0.2f, size.height * 0.15f), Size(size.width * 0.34f, size.height * 0.12f), CornerRadius(size.height),
    )
}
