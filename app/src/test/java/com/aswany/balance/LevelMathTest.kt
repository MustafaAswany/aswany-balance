package com.aswany.balance

import com.aswany.balance.core.DEG
import com.aswany.balance.core.Fusion
import com.aswany.balance.core.Legs
import com.aswany.balance.core.LevelMath
import com.aswany.balance.core.RADS
import com.aswany.balance.core.Spectrum
import com.aswany.balance.core.SurfaceMap
import com.aswany.balance.core.Vec3
import com.aswany.balance.core.angleBetween
import com.aswany.balance.core.flipBias
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

class LevelMathTest {
    private val g = Fusion.GRAVITY

    @Test fun flatPhoneReadsZero() {
        val up = Vec3(0f, 0f, 1f)
        assertEquals(0f, LevelMath.incline(LevelMath.tiltX(up), LevelMath.tiltY(up)), 1e-4f)
    }

    @Test fun rightSideHigherIsPositive() {
        val up = Vec3(sin(5 * RADS), 0f, cos(5 * RADS))
        assertEquals(5f, LevelMath.tiltX(up), 1e-3f)
        assertEquals(5f, LevelMath.incline(LevelMath.tiltX(up), LevelMath.tiltY(up)), 1e-3f)
    }

    @Test fun edgeReadsTheSameOnEverySide() {
        for (side in 0..3) {
            val a = (side * 90f + 3f) * RADS
            val roll = LevelMath.roll(Vec3(sin(a), cos(a), 0f))
            val q = LevelMath.quadrant(roll, (side + 2) % 4)
            assertEquals(side, q)
            assertEquals(3f, LevelMath.edgeDeviation(roll, q), 1e-3f)
        }
    }

    @Test fun quadrantDoesNotFlickerAroundFortyFive() {
        assertEquals(0, LevelMath.quadrant(48f, 0))
        assertEquals(1, LevelMath.quadrant(43f, 1))
    }

    @Test fun fusionSettlesOnGravityThroughNoiseAndGyroOffset() {
        val rnd = Random(7)
        val f = Fusion()
        val truth = Vec3(sin(2f * RADS), 0f, cos(2f * RADS))
        fun n(s: Float) = (rnd.nextGaussian() * s).toFloat()
        f.accel(Vec3(0f, 0f, g), 0.02f, true)
        repeat(500) {
            f.gyro(Vec3(0.01f + n(0.002f), -0.012f + n(0.002f), n(0.002f)), 0.02f)
            f.accel(Vec3(truth.x * g + n(0.04f), truth.y * g + n(0.04f), truth.z * g + n(0.04f)), 0.02f, true)
        }
        assertTrue("error ${angleBetween(truth, f.up)}", angleBetween(truth, f.up) < 0.1f)
    }

    @Test fun fusionFollowsARealTurnWithoutLag() {
        // Raise the top of the phone at 40 deg/s for half a second.
        val f = Fusion()
        f.accel(Vec3(0f, 0f, g), 0.01f, true)
        var a = 0f
        repeat(50) {
            a += 40f * 0.01f
            f.gyro(Vec3(40f * RADS, 0f, 0f), 0.01f)
            f.accel(Vec3(0f, sin(a * RADS) * g, cos(a * RADS) * g), 0.01f, true)
        }
        assertEquals(20f, LevelMath.tiltY(f.up), 0.3f)
    }

    @Test fun fusionCountsHalfATurn() {
        val f = Fusion()
        f.accel(Vec3(0f, 0f, g), 0.01f, true)
        repeat(200) { f.gyro(Vec3(0f, 0f, (PI / 2).toFloat()), 0.01f) }
        assertEquals(180f, f.yaw, 1f)
    }

    @Test fun fusionWorksWithoutGyro() {
        val f = Fusion()
        f.accel(Vec3(0f, 0f, g), 0.02f, false)
        repeat(200) { f.accel(Vec3(sin(10 * RADS) * g, 0f, cos(10 * RADS) * g), 0.02f, false) }
        assertEquals(10f, LevelMath.tiltX(f.up), 0.05f)
    }

    @Test fun flipCalibrationSeparatesPhoneFromSurface() {
        val phone = 0.7f
        val surface = 1.3f
        assertEquals(phone, flipBias(surface + phone, -surface + phone), 1e-4f)
    }

    @Test fun legsMakeTheTopLevel() {
        // Right side 1 degree higher on a 600 mm wide machine: both left feet go up 10.47 mm.
        val r = Legs.raise(1f, 0f, 600f, 600f)
        val expected = tan(1 * RADS) * 600f
        assertEquals(expected, r[0], 0.01f)
        assertEquals(0f, r[1], 0.01f)
        assertEquals(expected, r[2], 0.01f)
        assertEquals(0f, r[3], 0.01f)
    }

    @Test fun legsPickTheLowestCorner() {
        val r = Legs.raise(-1f, 1f, 600f, 500f) // left and back are high, so front-right is the lowest
        assertEquals(r.max(), r[1], 1e-4f)
        assertEquals(0f, r[2], 1e-4f)
    }

    @Test fun mapRebuildsATiltedPlane() {
        val n = 9
        val s = tan(1 * RADS)
        val map = SurfaceMap(3, 3, 900f, 900f, FloatArray(n) { s }, FloatArray(n))
        val (lo, hi) = map.extremes()
        assertEquals(s * 900f, hi.mm - lo.mm, 0.05f)
        assertTrue(lo.u < 0.05f && hi.u > 0.95f)
    }

    @Test fun mapFindsAHollowInTheMiddle() {
        // z = k (x² + y²) around the centre of a 1.2 m square.
        val k = 0.00002f
        val sx = FloatArray(9)
        val sy = FloatArray(9)
        for (r in 0..2) for (c in 0..2) {
            sx[r * 3 + c] = 2 * k * ((c + 0.5f) * 400f - 600f)
            sy[r * 3 + c] = 2 * k * ((r + 0.5f) * 400f - 600f)
        }
        val (lo, hi) = SurfaceMap(3, 3, 1200f, 1200f, sx, sy).extremes()
        assertEquals(0.5f, lo.u, 0.08f)
        assertEquals(0.5f, lo.v, 0.08f)
        assertEquals(k * 2 * 600f * 600f, hi.mm - lo.mm, 2.5f)
    }

    @Test fun spectrumReadsAWashingMachine() {
        val rate = 200f
        val hz = 1200f / 60f // 1200 rpm
        val rnd = Random(3)
        val axis = FloatArray(512) { (0.8 * sin(2 * PI * hz * it / rate) + rnd.nextGaussian() * 0.1).toFloat() }
        val r = Spectrum.dominant(listOf(axis), rate)
        assertTrue(r.clear)
        assertEquals(1200f, r.hz * 60f, 12f)
    }

    @Test fun spectrumStaysQuietOnNoise() {
        val rnd = Random(5)
        val axis = FloatArray(512) { rnd.nextGaussian().toFloat() }
        assertTrue(!Spectrum.dominant(listOf(axis), 200f).clear)
    }

    @Test fun unitsAgree() {
        assertEquals(17.455f, LevelMath.mmPerMeter(1f), 0.01f)
        assertEquals(100f, LevelMath.percent(45f), 0.01f)
        assertEquals(1f, LevelMath.degFromPercent(LevelMath.percent(1f)), 1e-3f)
        assertEquals(57.29578f, DEG, 1e-4f)
    }
}
