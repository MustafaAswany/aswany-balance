package com.aswany.balance.core

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** Saved settings. Each one is Compose state, so the screens follow a change by themselves. */
object Prefs {
    private lateinit var sp: SharedPreferences

    fun init(ctx: Context) {
        if (!::sp.isInitialized) sp = ctx.applicationContext.getSharedPreferences("level", Context.MODE_PRIVATE)
    }

    private class Saved<T : Any>(private val key: String, private val def: T) : ReadWriteProperty<Any?, T> {
        private var state by mutableStateOf<T?>(null)

        @Suppress("UNCHECKED_CAST")
        private fun load(): T = when (def) {
            is Boolean -> sp.getBoolean(key, def) as T
            is Int -> sp.getInt(key, def) as T
            is Float -> sp.getFloat(key, def) as T
            is Long -> sp.getLong(key, def) as T
            else -> (sp.getString(key, def as String) ?: def) as T
        }

        override fun getValue(thisRef: Any?, property: KProperty<*>): T = state ?: load()

        override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
            state = value
            sp.edit().apply {
                when (value) {
                    is Boolean -> putBoolean(key, value)
                    is Int -> putInt(key, value)
                    is Float -> putFloat(key, value)
                    is Long -> putLong(key, value)
                    else -> putString(key, value as String)
                }
            }.apply()
        }
    }

    // Alerts
    var sound by Saved("sound", true)
    /** 0 chime when level, 1 parking sensor, 2 whistle */
    var soundKind by Saved("soundKind", 0)
    var volume by Saved("volume", 0.8f)
    var vibrate by Saved("vibrate", true)
    /** 0 light, 1 medium, 2 strong */
    var vibratePower by Saved("vibratePower", 1)
    /** Small taps that speed up as the phone gets closer to level. */
    var vibrateGuide by Saved("vibrateGuide", false)
    var voice by Saved("voice", false)
    var flood by Saved("flood", true)
    var repeatAlert by Saved("repeatAlert", false)

    // Measuring
    var tolerance by Saved("tolerance", 0.3f)
    /** 0 degrees, 1 percent, 2 mm per metre */
    var unit by Saved("unit", 0)
    /** 0 automatic, 1 surface, 2 edge */
    var mode by Saved("mode", 0)
    var autoHold by Saved("autoHold", false)
    var volumeKeyHold by Saved("volumeKeyHold", false)
    var hintClosed by Saved("hintClosed", false)

    // Calibration, in degrees
    var biasX by Saved("biasX", 0f)
    var biasY by Saved("biasY", 0f)
    var edge0 by Saved("edge0", 0f)
    var edge1 by Saved("edge1", 0f)
    var edge2 by Saved("edge2", 0f)
    var edge3 by Saved("edge3", 0f)
    var calibratedAt by Saved("calibratedAt", 0L)
    var rulerScale by Saved("rulerScale", 1f)

    // App
    var english by Saved("english", false)
    /** 0 dark, 1 light, 2 follow the phone */
    var theme by Saved("theme", 0)
    var autoUpdate by Saved("autoUpdate", true)
    var lastUpdateCheck by Saved("lastUpdateCheck", 0L)

    // Camera
    var straighten by Saved("straighten", true)
    var autoShot by Saved("autoShot", false)
    var stamp by Saved("stamp", true)

    // Levelling assistant
    var assistKind by Saved("assistKind", 0)
    var assistWidth by Saved("assistWidth", 60)
    var assistDepth by Saved("assistDepth", 60)
    /** Millimetres the foot rises per turn. */
    var pitch by Saved("pitch", 1.5f)

    // Surface map
    var mapWidth by Saved("mapWidth", 120)
    var mapDepth by Saved("mapDepth", 80)

    var shakeBefore by Saved("shakeBefore", 0f)

    private var logText by Saved("log", "[]")

    fun edgeBias(q: Int) = when (q) { 0 -> edge0; 1 -> edge1; 2 -> edge2; else -> edge3 }
    fun setEdgeBias(q: Int, v: Float) {
        when (q) { 0 -> edge0 = v; 1 -> edge1 = v; 2 -> edge2 = v; else -> edge3 = v }
    }

    data class Entry(val name: String, val value: String, val detail: String, val time: Long)

    val log by lazy {
        mutableStateListOf<Entry>().apply {
            val a = JSONArray(logText)
            for (i in 0 until a.length()) a.getJSONObject(i).let {
                add(Entry(it.getString("n"), it.getString("v"), it.optString("d"), it.getLong("t")))
            }
        }
    }

    fun addEntry(e: Entry) { log.add(0, e); saveLog() }
    fun removeEntry(e: Entry) { log.remove(e); saveLog() }

    private fun saveLog() {
        val a = JSONArray()
        for (e in log) a.put(JSONObject().put("n", e.name).put("v", e.value).put("d", e.detail).put("t", e.time))
        logText = a.toString()
    }
}

/** Arabic first; the English text is used when the person switches the language. */
fun t(ar: String, en: String) = if (Prefs.english) en else ar
