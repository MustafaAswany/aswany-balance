package com.aswany.balance.core

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import com.aswany.balance.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** New versions come from the project's GitHub releases; Android asks before installing. */
object Updater {
    private const val REPO = "MustafaAswany/aswany-balance"

    sealed interface State {
        data object Idle : State
        data object Checking : State
        data object Current : State
        data object Failed : State
        data class Loading(val percent: Int) : State
        data class Ready(val version: String, val file: File) : State
    }

    var state by mutableStateOf<State>(State.Idle); private set

    suspend fun check(ctx: Context, asked: Boolean) {
        if (state is State.Loading || state == State.Checking || state is State.Ready) return
        val now = System.currentTimeMillis()
        if (!asked && (!Prefs.autoUpdate || now - Prefs.lastUpdateCheck < 8 * 3600_000L)) return
        if (asked) state = State.Checking
        withContext(Dispatchers.IO) {
            try {
                val c = URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection
                c.connectTimeout = 10_000; c.readTimeout = 10_000
                c.setRequestProperty("Accept", "application/vnd.github+json")
                val json = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                Prefs.lastUpdateCheck = now
                val version = json.getString("tag_name").removePrefix("v")
                val assets = json.getJSONArray("assets")
                var url: String? = null
                for (i in 0 until assets.length()) assets.getJSONObject(i).let {
                    if (it.getString("name").endsWith(".apk")) url = it.getString("browser_download_url")
                }
                val link = url
                if (link == null || !newer(version, BuildConfig.VERSION_NAME)) {
                    state = if (asked) State.Current else State.Idle
                    return@withContext
                }
                val dir = File(ctx.cacheDir, "update").apply { mkdirs() }
                val out = File(dir, "AswanyBalance-$version.apk")
                dir.listFiles()?.forEach { if (it != out) it.delete() }
                download(link, out)
                state = State.Ready(version, out)
            } catch (_: Exception) {
                state = if (asked) State.Failed else State.Idle
            }
        }
    }

    private fun download(link: String, out: File) {
        val part = File(out.path + ".part")
        state = State.Loading(0)
        val c = URL(link).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000; c.readTimeout = 20_000
        val size = c.contentLength.toLong()
        if (size > 0 && out.length() == size) { c.disconnect(); return }
        c.inputStream.use { i ->
            part.outputStream().use { o ->
                val buf = ByteArray(64 * 1024)
                var got = 0L
                while (true) {
                    val n = i.read(buf)
                    if (n < 0) break
                    o.write(buf, 0, n)
                    got += n
                    if (size > 0) state = State.Loading((got * 100 / size).toInt())
                }
            }
        }
        if (size > 0 && part.length() != size) error("incomplete")
        out.delete()
        if (!part.renameTo(out)) error("rename")
    }

    fun newer(a: String, b: String): Boolean {
        fun parts(s: String) = s.split('.').map { it.toIntOrNull() ?: 0 }
        val x = parts(a)
        val y = parts(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = (x.getOrElse(i) { 0 }).compareTo(y.getOrElse(i) { 0 })
            if (d != 0) return d > 0
        }
        return false
    }

    fun install(ctx: Context, ready: State.Ready) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", ready.file)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
