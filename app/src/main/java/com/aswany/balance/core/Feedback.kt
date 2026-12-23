package com.aswany.balance.core

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.aswany.balance.R
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sqrt

/** Sound, vibration and spoken directions, so the phone can be used without looking at it. */
class Feedback(private val ctx: Context, private val engine: LevelEngine) {
    private val pool = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
    ).build()
    private val chime = pool.load(ctx, R.raw.level_chime, 1)
    private val tick = pool.load(ctx, R.raw.tick, 1)
    private val solid = pool.load(ctx, R.raw.solid, 1)
    private val whistle = pool.load(ctx, R.raw.whistle, 1)
    private val captured = pool.load(ctx, R.raw.captured, 1)
    private val lost = pool.load(ctx, R.raw.lost, 1)

    private val vibrator: Vibrator =
        if (Build.VERSION.SDK_INT >= 31) (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        else @Suppress("DEPRECATION") (ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator)

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var ttsArabic = false

    /** False when the phone has no voice for the chosen language. */
    var voiceAvailable by mutableStateOf(true); private set

    /** Screens that measure something else (map, shake, ruler) switch the level alerts off. */
    var enabled = true

    /** A screen can put its own words in place of "raise the left". */
    var script: (() -> String)? = null

    private var quietSince = 0L
    private var lastError = 99f
    private var spokenAt = 0L
    private var levelAt = 0L

    init {
        engine.onLevel = { on -> if (enabled && engine.held == null) { if (on) levelReached() else levelLost() } }
        engine.onAutoHold = { capture() }
    }

    private fun play(id: Int, gain: Float = 1f) {
        val v = Prefs.volume * gain
        pool.play(id, v, v, 1, 0, 1f)
    }

    private fun playLevel(kind: Int) = play(when (kind) { 1 -> solid; 2 -> whistle; else -> chime })

    fun levelReached() {
        levelAt = SystemClock.elapsedRealtime()
        if (Prefs.sound) playLevel(Prefs.soundKind)
        if (Prefs.vibrate) buzzLevel()
        if (Prefs.voice) say(t("كده مظبوط", "Level"), force = true)
    }

    private fun levelLost() {
        if (Prefs.sound && Prefs.soundKind != 1) play(lost, 0.5f)
    }

    fun capture() {
        if (Prefs.sound) play(captured)
        if (Prefs.vibrate) buzz(longArrayOf(0, 45), 1f)
    }

    fun tap() { if (Prefs.vibrate) buzz(longArrayOf(0, 14), 0.5f) }

    fun previewSound(kind: Int) = playLevel(kind)
    fun previewVibration() = buzzLevel()

    /** Two firm pulses: easy to tell apart from any notification. */
    private fun buzzLevel() = buzz(longArrayOf(0, 90, 70, 190), 1f)

    private fun buzz(pattern: LongArray, gain: Float) {
        if (!vibrator.hasVibrator()) return
        val power = when (Prefs.vibratePower) { 0 -> 80; 1 -> 165; else -> 255 }
        val amp = (power * gain).toInt().coerceIn(1, 255)
        val stretch = if (vibrator.hasAmplitudeControl()) 1f else when (Prefs.vibratePower) { 0 -> 0.5f; 1 -> 1f; else -> 1.7f }
        val times = LongArray(pattern.size) { if (it % 2 == 1) (pattern[it] * stretch).toLong().coerceAtLeast(8) else pattern[it] }
        val effect = VibrationEffect.createWaveform(times, IntArray(times.size) { if (it % 2 == 1) amp else 0 }, -1)
        engine.ignoreFor(times.sum() + 120)
        // Marked as an alarm so it still works when the phone's touch feedback is switched off.
        if (Build.VERSION.SDK_INT >= 33) vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        else @Suppress("DEPRECATION") vibrator.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
    }

    /** Runs while the app is in front. */
    suspend fun run() {
        while (true) {
            val r = engine.live
            val busy = enabled && engine.held == null
            if (!busy) { delay(120); continue }
            val now = SystemClock.elapsedRealtime()

            if (engine.level) {
                if (Prefs.repeatAlert && now - levelAt > 2200) {
                    levelAt = now
                    if (Prefs.sound) playLevel(Prefs.soundKind)
                    if (Prefs.vibrate) buzzLevel()
                }
                delay(60)
                continue
            }

            // Nobody is turning the phone any more: stop nagging until it moves again.
            if (abs(r.error - lastError) > 0.25f) { quietSince = now; lastError = r.error }
            val idle = now - quietSince > 9000
            val near = r.error < 20f

            val words = script
            if (Prefs.voice && !idle && near && now - spokenAt > (if (words == null) 2600 else 6500) && now - engine.movedAt > 250) {
                spokenAt = now
                say(words?.invoke() ?: Guide.text(r, engine.target), force = false)
            }

            val parking = Prefs.sound && Prefs.soundKind == 1
            val taps = Prefs.vibrate && Prefs.vibrateGuide
            if (!idle && near && (parking || taps)) {
                if (parking) play(tick, 0.8f)
                if (taps) buzz(longArrayOf(0, 12), 0.45f)
                delay((95 + 640 * sqrt((r.error / 20f).coerceIn(0f, 1f))).toLong())
            } else delay(80)
        }
    }

    // ---- voice ----

    fun prepareVoice() {
        if (tts != null) { pickLanguage(); return }
        tts = TextToSpeech(ctx) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) pickLanguage() else voiceAvailable = false
        }
    }

    private fun pickLanguage() {
        val engineTts = tts ?: return
        if (!ttsReady) return
        val wanted = if (Prefs.english) listOf(Locale.US) else listOf(Locale("ar", "EG"), Locale("ar"))
        val found = wanted.firstOrNull { engineTts.isLanguageAvailable(it) >= TextToSpeech.LANG_AVAILABLE }
        voiceAvailable = found != null
        if (found != null) engineTts.language = found
        ttsArabic = !Prefs.english
        engineTts.setSpeechRate(1.1f)
    }

    fun say(text: String, force: Boolean) {
        val e = tts ?: run { prepareVoice(); return }
        if (!ttsReady || !voiceAvailable) return
        if (ttsArabic == Prefs.english) pickLanguage()
        if (!force && (e.isSpeaking || text.isEmpty())) return
        val params = android.os.Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, Prefs.volume) }
        e.speak(text, TextToSpeech.QUEUE_FLUSH, params, "guide")
    }

    fun close() {
        pool.release()
        tts?.shutdown()
        engine.onLevel = null
        engine.onAutoHold = null
    }
}

/** Turns a reading into the instruction a helper would call out. */
object Guide {
    fun text(r: Reading, target: Float): String {
        if (target > 0f) {
            return if (r.angle < target) t("زوّد الميل", "Tilt it more") + amount(target - r.angle)
            else t("قلّل الميل", "Tilt it less") + amount(r.angle - target)
        }
        val side = if (!r.flat) {
            if (r.edge > 0) t("ارفع الشمال", "Raise the left") else t("ارفع اليمين", "Raise the right")
        } else if (abs(r.tx) >= abs(r.ty)) {
            if (r.tx > 0) t("ارفع الشمال", "Raise the left") else t("ارفع اليمين", "Raise the right")
        } else {
            if (r.ty > 0) t("ارفع الناحية القريبة", "Raise the near side") else t("ارفع الناحية البعيدة", "Raise the far side")
        }
        return side + amount(r.error)
    }

    private fun amount(deg: Float) = when {
        deg < 0.8f -> t(" سنّة", " a hair")
        deg < 3f -> t(" شوية", " a little")
        deg > 12f -> t(" كتير", " a lot")
        else -> ""
    }
}
