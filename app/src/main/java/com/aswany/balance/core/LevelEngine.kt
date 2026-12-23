package com.aswany.balance.core

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.tan

/** One complete measurement. Angles are in degrees. */
data class Reading(
    val flat: Boolean = true,
    /** Surface mode: right side higher / far side higher. */
    val tx: Float = 0f,
    val ty: Float = 0f,
    val incline: Float = 0f,
    /** Edge mode: the side the phone stands on and how much the right end is higher. */
    val quadrant: Int = 0,
    val edge: Float = 0f,
    /** Edge mode: lean of the screen's plane, i.e. how far the wall behind the phone is from plumb. */
    val lean: Float = 0f,
    val ceiling: Boolean = false,
    /** Distance from what the person is after: zero, or the target angle. */
    val error: Float = 99f,
) {
    /** The angle a person would quote. */
    val angle get() = if (flat) incline else abs(edge)
}

class LevelEngine(ctx: Context) : SensorEventListener {
    private val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accel: Sensor? = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val gyro: Sensor? = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    val hasSensor get() = accel != null
    val hasGyro get() = gyro != null

    private var fusion = Fusion()
    private val steadiness = Steadiness()

    var live by mutableStateOf(Reading()); private set
    var held by mutableStateOf<Reading?>(null); private set
    var heldByItself by mutableStateOf(false); private set
    val shown get() = held ?: live

    /** The printed numbers: same angles, but calm enough to read. */
    var number by mutableFloatStateOf(0f); private set
    var numberX by mutableFloatStateOf(0f); private set
    var numberY by mutableFloatStateOf(0f); private set
    var numberLean by mutableFloatStateOf(0f); private set

    var level by mutableStateOf(false); private set
    var steady by mutableStateOf(false); private set
    /** Largest wobble in the last moments, in degrees. */
    var wobble by mutableFloatStateOf(99f); private set

    /** 0 = looking for level, otherwise the slope being looked for. */
    var target by mutableFloatStateOf(0f)

    private var refX by mutableFloatStateOf(0f)
    private var refY by mutableFloatStateOf(0f)
    private var refEdge by mutableFloatStateOf(0f)
    val relative get() = refX != 0f || refY != 0f || refEdge != 0f

    /** Set by a screen that needs its own way of reading: 0 = the person's choice, 1 surface, 2 edge, or [AUTOMATIC]. */
    var forced = 0

    var onLevel: ((Boolean) -> Unit)? = null
    var onAutoHold: (() -> Unit)? = null

    /** When the phone last moved and since when it has been resting (elapsedRealtime). */
    var movedAt = 0L; private set
    var steadySince = 0L; private set
    val yaw get() = fusion.yaw
    fun resetYaw() = fusion.resetYaw()

    /** Uncorrected tilts, for the calibration screen. */
    var rawX = 0f; private set
    var rawY = 0f; private set
    var rawEdge = 0f; private set

    private var lastAccel = 0L
    private var lastGyro = 0L
    private var flat = true
    private var quadrant = 0
    private var inSince = 0L
    private var mutedUntil = 0L
    private var numberAt = 0L
    private var settledAt = 0L
    private var smooth = 0f
    private var smoothX = 0f
    private var smoothY = 0f
    private var smoothLean = 0f
    private var lastFlat = true
    private var lastUp = Vec3(0f, 0f, 1f)
    private var armed = false

    fun start() {
        fusion = Fusion() // the phone may have been turned any way while the app was away
        movedAt = SystemClock.elapsedRealtime()
        accel?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        gyro?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    fun stop() {
        sm.unregisterListener(this)
        lastAccel = 0L; lastGyro = 0L
        steadiness.clear()
    }

    /** The motor shakes the accelerometer, so gravity isn't sampled while the phone vibrates. */
    fun ignoreFor(ms: Long) {
        mutedUntil = maxOf(mutedUntil, SystemClock.elapsedRealtime() + ms)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onSensorChanged(e: SensorEvent) {
        val v = Vec3(e.values[0], e.values[1], e.values[2])
        if (e.sensor.type == Sensor.TYPE_GYROSCOPE) {
            val dt = if (lastGyro == 0L) 0f else (e.timestamp - lastGyro) / 1e9f
            lastGyro = e.timestamp
            fusion.gyro(v, dt)
        } else {
            val dt = if (lastAccel == 0L) 0.02f else ((e.timestamp - lastAccel) / 1e9f).coerceIn(0.001f, 0.2f)
            lastAccel = e.timestamp
            fusion.accel(v, dt, gyro != null, SystemClock.elapsedRealtime() < mutedUntil)
            track(e.timestamp / 1e9f)
        }
        if (fusion.ready) publish()
    }

    private fun track(time: Float) {
        val now = SystemClock.elapsedRealtime()
        val up = fusion.up
        wobble = steadiness.add((time % 100000f), up)
        val muted = now < mutedUntil + 150
        val moving = !muted && (fusion.jolt > 0.35f || fusion.spin > 0.12f || angleBetween(up, lastUp) > 0.35f)
        lastUp = up
        if (moving) movedAt = now
        val calm = !moving && wobble < 0.12f && now - movedAt > 350
        if (calm && !steady) steadySince = now
        steady = calm

        if (Prefs.autoHold && held == null && forced == 0) {
            if (moving) armed = true
            if (armed && steady && now - steadySince > 1100) {
                armed = false
                heldByItself = true
                held = live
                onAutoHold?.invoke()
            }
        }
    }

    private fun publish() {
        val up = fusion.up
        val mode = if (forced != 0) forced else Prefs.mode
        flat = when (mode) { 1 -> true; 2 -> false; else -> LevelMath.isFlat(up, flat) }

        rawX = LevelMath.tiltX(up)
        rawY = LevelMath.tiltY(up)
        val roll = LevelMath.roll(up)
        quadrant = LevelMath.quadrant(roll, quadrant)
        rawEdge = LevelMath.edgeDeviation(roll, quadrant)

        val useRef = forced == 0
        val tx = rawX - Prefs.biasX - if (useRef) refX else 0f
        val ty = rawY - Prefs.biasY - if (useRef) refY else 0f
        val edge = rawEdge - Prefs.edgeBias(quadrant) - if (useRef) refEdge else 0f
        val incline = LevelMath.incline(tx, ty)
        val angle = if (flat) incline else abs(edge)
        val goal = if (useRef) target else 0f
        val r = Reading(
            flat = flat, tx = tx, ty = ty, incline = incline, quadrant = quadrant, edge = edge,
            lean = kotlin.math.asin(up.z.coerceIn(-1f, 1f)) * DEG,
            ceiling = flat && up.z < 0, error = abs(angle - goal),
        )
        live = r
        judge(r)
        print(r)
    }

    private fun judge(r: Reading) {
        val now = SystemClock.elapsedRealtime()
        val tol = Prefs.tolerance
        val inside = r.error <= if (level) tol * 1.4f + 0.05f else tol
        if (!inside) {
            inSince = 0L
            if (level) { level = false; onLevel?.invoke(false) }
        } else if (!level) {
            if (inSince == 0L) inSince = now
            if (now - inSince > 280) { level = true; onLevel?.invoke(true) }
        }
    }

    private fun print(r: Reading) {
        val now = SystemClock.elapsedRealtime()
        if (r.flat != lastFlat) {
            lastFlat = r.flat
            smooth = r.angle; smoothX = r.tx; smoothY = r.ty; smoothLean = r.lean
        }
        fun ease(a: Float, b: Float) = a + (b - a) * if (abs(b - a) > 1.5f) 0.5f else 0.12f
        smooth = ease(smooth, r.angle)
        smoothX = ease(smoothX, r.tx)
        smoothY = ease(smoothY, r.ty)
        smoothLean = ease(smoothLean, r.lean)
        if (now - numberAt < 90) return
        numberAt = now
        // At rest, settle on the exact value now and then; in between, ignore the last digit's flicker.
        val settle = steady && now - settledAt > 700
        if (settle) settledAt = now
        val slack = if (settle) 0f else 0.06f
        if (abs(smooth - number) > slack) number = smooth
        if (abs(smoothX - numberX) > slack) numberX = smoothX
        if (abs(smoothY - numberY) > slack) numberY = smoothY
        if (abs(smoothLean - numberLean) > slack) numberLean = smoothLean
    }

    fun toggleHold() {
        if (held != null) release() else { heldByItself = false; held = live }
    }

    fun release() { held = null; armed = false }

    fun zeroHere() {
        val r = live
        if (r.flat) { refX += r.tx; refY += r.ty } else refEdge += r.edge
    }

    fun clearZero() { refX = 0f; refY = 0f; refEdge = 0f }

    /** Slopes of the surface under the phone as ratios, for the surface map. */
    fun slopeX() = tan(live.tx * RADS)
    fun slopeY() = tan(live.ty * RADS)

    companion object {
        /** Pick surface or edge from the way the phone is held, ignoring saved mode, zero and target. */
        const val AUTOMATIC = 3
    }
}
