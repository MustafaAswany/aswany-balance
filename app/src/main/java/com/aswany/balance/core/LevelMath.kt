package com.aswany.balance.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.math.tanh

/*
 * Everything here is plain Kotlin with no Android in it, so the unit tests can check the numbers.
 *
 * Device axes: x to the right of the screen, y to its top, z out of the glass.
 * "up" is the unit vector pointing to the sky, written in device axes.
 */

const val DEG = (180.0 / PI).toFloat()
const val RADS = (PI / 180.0).toFloat()

data class Vec3(val x: Float, val y: Float, val z: Float) {
    fun len() = sqrt(x * x + y * y + z * z)
    fun unit(): Vec3 {
        val l = len()
        return if (l < 1e-6f) Vec3(0f, 0f, 1f) else Vec3(x / l, y / l, z / l)
    }
    infix fun dot(o: Vec3) = x * o.x + y * o.y + z * o.z
    fun cross(o: Vec3) = Vec3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Float) = Vec3(x * k, y * k, z * k)
}

fun angleBetween(a: Vec3, b: Vec3): Float = acos((a dot b).coerceIn(-1f, 1f)) * DEG

fun wrap180(a: Float): Float {
    var r = a % 360f
    if (r > 180f) r -= 360f
    if (r <= -180f) r += 360f
    return r
}

object LevelMath {
    /** Tilt of the phone's x axis; positive when the right side is the higher one. */
    fun tiltX(up: Vec3) = asin(up.x.coerceIn(-1f, 1f)) * DEG

    /** Tilt of the phone's y axis; positive when the top of the phone is the higher end. */
    fun tiltY(up: Vec3) = asin(up.y.coerceIn(-1f, 1f)) * DEG

    /** Slope of the whole plane from its two axis tilts. */
    fun incline(tx: Float, ty: Float): Float =
        asin(min(1f, hypot(sin(tx * RADS), sin(ty * RADS)))) * DEG

    /** Rotation of the phone inside the plane of its screen. 0 = upright portrait. */
    fun roll(up: Vec3) = atan2(up.x, up.y) * DEG

    /** Which side the phone stands on (0..3), with a little stickiness so it doesn't flip at 45 degrees. */
    fun quadrant(roll: Float, previous: Int): Int {
        if (abs(wrap180(roll - previous * 90f)) < 52f) return previous
        return ((roll / 90f).roundToInt() + 4) % 4
    }

    /** Edge deviation; positive when the side on the viewer's right is higher. */
    fun edgeDeviation(roll: Float, quadrant: Int) = wrap180(roll - quadrant * 90f)

    fun isFlat(up: Vec3, wasFlat: Boolean): Boolean {
        val z = abs(up.z)
        return if (wasFlat) z > 0.60f else z > 0.80f
    }

    /** Bubble travel 0..1 for an angle: lively near zero, and it never leaves the glass. */
    fun travel(deg: Float) = tanh(deg / 8f)

    fun percent(deg: Float) = tan(deg * RADS) * 100f
    fun mmPerMeter(deg: Float) = tan(deg * RADS) * 1000f
    fun degFromPercent(p: Float) = kotlin.math.atan(p / 100f) * DEG
}

/**
 * Follows gravity by trusting the gyroscope while the phone moves and the accelerometer once it rests.
 * Without a gyroscope it falls back to a filter that opens up when the angle changes quickly.
 */
class Fusion {
    var up = Vec3(0f, 0f, 1f); private set
    var ready = false; private set
    /** Rotation around the vertical since [resetYaw], in degrees. */
    var yaw = 0f; private set
    /** Gyro speed after removing its resting offset, in rad/s. */
    var spin = 0f; private set
    /** How far the last accelerometer sample was from pure gravity, in m/s². */
    var jolt = 0f; private set

    private var bias = Vec3(0f, 0f, 0f)
    private var mismatch = 0f
    private var age = 0f

    fun resetYaw() { yaw = 0f }

    fun gyro(w: Vec3, dt: Float) {
        if (!ready || dt <= 0f || dt > 0.2f) return
        val rate = w - bias
        spin = rate.len()
        if (spin < 0.04f && jolt < 0.15f) bias += rate * min(1f, dt / 1.5f)
        yaw += (rate dot up) * dt * DEG
        up = (up + up.cross(rate) * dt).unit()
    }

    fun accel(a: Vec3, dt: Float, hasGyro: Boolean, muted: Boolean = false) {
        val g = a.len()
        if (g < 1f) return
        val m = a.unit()
        if (!ready) {
            up = m
            ready = true
            return
        }
        if (muted) return
        jolt = abs(g - GRAVITY)
        age += dt
        val delta = angleBetween(up, m)
        val tau: Float
        if (hasGyro) {
            // A large, lasting disagreement at rest means the gyro track is wrong: catch up quickly.
            mismatch = if (delta > 2.5f && spin < 0.08f && jolt < 0.6f) mismatch + dt else 0f
            tau = when {
                age < 0.6f -> 0.08f
                mismatch > 0.25f -> 0.10f
                jolt > 0.5f -> 4f
                else -> 0.7f
            }
        } else {
            tau = max(0.05f, 0.45f / (1f + delta * 1.6f))
        }
        up = (up + (m - up) * (dt / (tau + dt))).unit()
    }

    companion object { const val GRAVITY = 9.80665f }
}

/** Spread of the last readings, used to tell "resting" from "in the hand". */
class Steadiness(private val span: Float = 0.7f) {
    private val t = ArrayDeque<Float>()
    private val v = ArrayDeque<Vec3>()

    fun add(time: Float, up: Vec3): Float {
        t.addLast(time); v.addLast(up)
        while (t.size > 2 && time - t.first() > span) { t.removeFirst(); v.removeFirst() }
        if (time - t.first() < span * 0.6f) return 99f
        var mean = Vec3(0f, 0f, 0f)
        for (q in v) mean += q
        mean = mean.unit()
        var worst = 0f
        for (q in v) worst = max(worst, angleBetween(mean, q))
        return worst
    }

    fun clear() { t.clear(); v.clear() }
}

/**
 * Two readings of the same surface, half a turn apart: the surface's slope flips sign, the phone's own
 * error doesn't, so the average is the error.
 */
fun flipBias(first: Float, second: Float) = (first + second) / 2f

/** Heights that four feet need so the top becomes level. All lengths in millimetres. */
object Legs {
    /** Order: front-left, front-right, back-left, back-right. "Front" is the near side of the phone. */
    fun raise(tx: Float, ty: Float, width: Float, depth: Float): FloatArray {
        val sx = tan(tx.coerceIn(-45f, 45f) * RADS) * width / 2f
        val sy = tan(ty.coerceIn(-45f, 45f) * RADS) * depth / 2f
        val h = floatArrayOf(-sx - sy, sx - sy, -sx + sy, sx + sy)
        val top = h.max()
        return FloatArray(4) { top - h[it] }
    }

    /** A shelf or a frame has two ends only: positive = raise the left end by this much. */
    fun shelf(d: Float, width: Float) = sin(d * RADS) * width
}

/** Rebuilds the shape of a surface from the slope measured at each point of a grid. */
class SurfaceMap(
    val cols: Int,
    val rows: Int,
    val widthMm: Float,
    val depthMm: Float,
    private val slopeX: FloatArray,
    private val slopeY: FloatArray,
) {
    private val dx = widthMm / cols
    private val dy = depthMm / rows
    val nodes: FloatArray = solve()

    private fun solve(): FloatArray {
        val n = cols * rows
        val a = Array(n) { DoubleArray(n + 1) }
        fun link(i: Int, j: Int, rise: Double) {
            // height[j] - height[i] = rise
            a[i][i] += 1.0; a[j][j] += 1.0; a[i][j] -= 1.0; a[j][i] -= 1.0
            a[i][n] -= rise; a[j][n] += rise
        }
        for (r in 0 until rows) for (c in 0 until cols) {
            val i = r * cols + c
            if (c + 1 < cols) link(i, i + 1, (slopeX[i] + slopeX[i + 1]) / 2.0 * dx)
            if (r + 1 < rows) link(i, i + cols, (slopeY[i] + slopeY[i + cols]) / 2.0 * dy)
        }
        // Only differences are known; pin the average to zero.
        for (i in 0 until n) for (j in 0 until n) a[i][j] += 1.0 / n
        for (p in 0 until n) {
            var best = p
            for (q in p + 1 until n) if (abs(a[q][p]) > abs(a[best][p])) best = q
            val swap = a[p]; a[p] = a[best]; a[best] = swap
            for (q in 0 until n) if (q != p) {
                val k = a[q][p] / a[p][p]
                if (k != 0.0) for (z in p..n) a[q][z] -= k * a[p][z]
            }
        }
        return FloatArray(n) { (a[it][n] / a[it][it]).toFloat() }
    }

    /**
     * Height at u,v in 0..1 (left to right, near to far). Between the measured points it is a smooth
     * patch that honours both the heights and the slopes; outside them it carries on along the slope.
     */
    fun height(u: Float, v: Float): Float {
        val gx = u * cols - 0.5f
        val gy = v * rows - 0.5f
        val cx = gx.coerceIn(0f, cols - 1f)
        val cy = gy.coerceIn(0f, rows - 1f)
        val c = min(cx.toInt(), cols - 2)
        val r = min(cy.toInt(), rows - 2)
        val s = cx - c
        val t = cy - r
        fun at(rr: Int, cc: Int) = rr * cols + cc
        fun alongX(rr: Int) = hermite(
            nodes[at(rr, c)], nodes[at(rr, c + 1)], slopeX[at(rr, c)] * dx, slopeX[at(rr, c + 1)] * dx, s,
        )
        fun mix(f: FloatArray, rr: Int) = f[at(rr, c)] * (1 - s) + f[at(rr, c + 1)] * s
        val inside = hermite(alongX(r), alongX(r + 1), mix(slopeY, r) * dy, mix(slopeY, r + 1) * dy, t)
        val sx = mix(slopeX, r) * (1 - t) + mix(slopeX, r + 1) * t
        val sy = mix(slopeY, r) * (1 - t) + mix(slopeY, r + 1) * t
        return inside + sx * (gx - cx) * dx + sy * (gy - cy) * dy
    }

    private fun hermite(a: Float, b: Float, da: Float, db: Float, t: Float): Float {
        val t2 = t * t
        val t3 = t2 * t
        return a * (2 * t3 - 3 * t2 + 1) + da * (t3 - 2 * t2 + t) + b * (3 * t2 - 2 * t3) + db * (t3 - t2)
    }

    data class Spot(val u: Float, val v: Float, val mm: Float)

    /** Lowest and highest places on the surface. */
    fun extremes(steps: Int = 40): Pair<Spot, Spot> {
        var lo = Spot(0f, 0f, Float.MAX_VALUE)
        var hi = Spot(0f, 0f, -Float.MAX_VALUE)
        for (r in 0..steps) for (c in 0..steps) {
            val u = c / steps.toFloat()
            val v = r / steps.toFloat()
            val h = height(u, v)
            if (h < lo.mm) lo = Spot(u, v, h)
            if (h > hi.mm) hi = Spot(u, v, h)
        }
        return lo to hi
    }
}

/** Finds the strongest shaking frequency in a stretch of accelerometer samples. */
object Spectrum {
    data class Result(val hz: Float, val clear: Boolean)

    /** [axes] are equally spaced samples (power-of-two length) per axis. */
    fun dominant(axes: List<FloatArray>, rate: Float, minHz: Float = 2.5f, maxHz: Float = 80f): Result {
        val n = axes[0].size
        val power = FloatArray(n / 2)
        for (axis in axes) {
            val mean = axis.average().toFloat()
            val re = FloatArray(n) { (axis[it] - mean) * (0.5f - 0.5f * cos(2.0 * PI * it / n).toFloat()) }
            val im = FloatArray(n)
            fft(re, im)
            for (i in power.indices) power[i] += re[i] * re[i] + im[i] * im[i]
        }
        val lo = max(1, (minHz * n / rate).toInt())
        val hi = min(n / 2 - 2, (maxHz * n / rate).toInt())
        if (hi <= lo) return Result(0f, false)
        var best = lo
        var total = 0f
        for (i in lo..hi) { total += power[i]; if (power[i] > power[best]) best = i }
        val average = total / (hi - lo + 1)
        val y0 = ln(power[best - 1] + 1e-12f)
        val y1 = ln(power[best] + 1e-12f)
        val y2 = ln(power[best + 1] + 1e-12f)
        val bend = y0 - 2 * y1 + y2
        val shift = if (abs(bend) < 1e-6f) 0f else (0.5f * (y0 - y2) / bend).coerceIn(-0.5f, 0.5f)
        return Result((best + shift) * rate / n, power[best] > average * 9f)
    }

    private fun fft(re: FloatArray, im: FloatArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j or bit
            if (i < j) {
                val a = re[i]; re[i] = re[j]; re[j] = a
                val b = im[i]; im[i] = im[j]; im[j] = b
            }
        }
        var len = 2
        while (len <= n) {
            val ang = -2.0 * PI / len
            for (i in 0 until n step len) for (k in 0 until len / 2) {
                val wr = cos(ang * k).toFloat()
                val wi = sin(ang * k).toFloat()
                val p = i + k
                val q = p + len / 2
                val xr = re[q] * wr - im[q] * wi
                val xi = re[q] * wi + im[q] * wr
                re[q] = re[p] - xr; im[q] = im[p] - xi
                re[p] += xr; im[p] += xi
            }
            len = len shl 1
        }
    }
}
