package com.aswany.balance

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.quicksettings.TileService
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material.icons.rounded.LocalLaundryService
import androidx.compose.material.icons.rounded.SensorsOff
import androidx.compose.material.icons.rounded.TripOrigin
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.aswany.balance.core.Feedback
import com.aswany.balance.core.LevelEngine
import com.aswany.balance.core.Prefs
import com.aswany.balance.core.Updater
import com.aswany.balance.core.t
import com.aswany.balance.ui.AssistantScreen
import com.aswany.balance.ui.CalibrateScreen
import com.aswany.balance.ui.CameraScreen
import com.aswany.balance.ui.LevelScreen
import com.aswany.balance.ui.LevelTheme
import com.aswany.balance.ui.LocalPalette
import com.aswany.balance.ui.LogScreen
import com.aswany.balance.ui.MapScreen
import com.aswany.balance.ui.MutableShutter
import com.aswany.balance.ui.RulerScreen
import com.aswany.balance.ui.Screen
import com.aswany.balance.ui.SettingsScreen
import com.aswany.balance.ui.ShakeScreen
import com.aswany.balance.ui.ToolsScreen
import com.aswany.balance.ui.ltr
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var engine: LevelEngine
    private lateinit var feedback: Feedback
    private val shutter = MutableShutter()
    private var screen by mutableStateOf(Screen.LEVEL)
    private var before = Screen.LEVEL
    private var bright by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        engine = LevelEngine(this)
        feedback = Feedback(this, engine)
        if (Prefs.voice) feedback.prepareVoice()
        screen = savedInstanceState?.getString("screen")?.let(Screen::valueOf) ?: from(intent)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                engine.start()
                try { feedback.run() } finally { engine.stop() }
            }
        }
        lifecycleScope.launch { Updater.check(applicationContext, false) }
        setContent { LevelTheme { Root() } }
    }

    private fun from(i: Intent?) = when (i?.getStringExtra("open")) {
        "camera" -> Screen.CAMERA
        "assistant" -> Screen.ASSISTANT
        "map" -> Screen.MAP
        "tools" -> Screen.TOOLS
        "shake" -> Screen.SHAKE
        "ruler" -> Screen.RULER
        "settings" -> Screen.SETTINGS
        "calibrate" -> Screen.CALIBRATE
        "log" -> Screen.LOG
        else -> Screen.LEVEL
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        screen = from(intent)
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        out.putString("screen", screen.name)
    }

    override fun onDestroy() {
        feedback.close()
        super.onDestroy()
    }

    override fun onKeyDown(code: Int, e: KeyEvent): Boolean {
        if (code == KeyEvent.KEYCODE_VOLUME_DOWN || code == KeyEvent.KEYCODE_VOLUME_UP) {
            if (screen == Screen.CAMERA) { if (e.repeatCount == 0) shutter.press?.invoke(); return true }
            if (screen == Screen.LEVEL && Prefs.volumeKeyHold) {
                if (e.repeatCount == 0) { feedback.capture(); engine.toggleHold() }
                return true
            }
        }
        return super.onKeyDown(code, e)
    }

    private fun go(s: Screen) { before = screen; screen = s }

    @Composable
    private fun Root() {
        val p = LocalPalette.current
        val s = screen
        val back: () -> Unit = {
            screen = when (s) {
                Screen.SETTINGS -> Screen.LEVEL
                Screen.CALIBRATE -> if (before == Screen.SETTINGS) Screen.SETTINGS else Screen.LEVEL
                Screen.MAP, Screen.SHAKE, Screen.RULER, Screen.LOG -> Screen.TOOLS
                else -> Screen.LEVEL
            }
            before = s
        }
        BackHandler(s != Screen.LEVEL, back)
        val lightBars = when { s == Screen.CAMERA -> false; s == Screen.LEVEL && bright -> true; else -> !p.dark }
        LaunchedEffect(lightBars, p.dark) {
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = lightBars
                isAppearanceLightNavigationBars = !p.dark
            }
        }

        Column(Modifier.fillMaxSize().background(p.bg)) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (!engine.hasSensor) NoSensor()
                else when (s) {
                    Screen.LEVEL -> LevelScreen(engine, feedback, { go(Screen.SETTINGS) }, { go(Screen.CALIBRATE) }, { bright = it })
                    Screen.CAMERA -> CameraScreen(engine, feedback, shutter)
                    Screen.ASSISTANT -> AssistantScreen(engine, feedback)
                    Screen.TOOLS -> ToolsScreen(::go)
                    Screen.SETTINGS -> SettingsScreen(feedback, back) { go(Screen.CALIBRATE) }
                    Screen.CALIBRATE -> CalibrateScreen(engine, feedback, back)
                    Screen.MAP -> MapScreen(engine, feedback, back)
                    Screen.SHAKE -> ShakeScreen(feedback, back)
                    Screen.RULER -> RulerScreen(back)
                    Screen.LOG -> LogScreen(back)
                }
                val u = Updater.state
                if (u is Updater.State.Ready && s == Screen.LEVEL) UpdateBar(u)
            }
            if (s.tab) Row(Modifier.fillMaxWidth().background(p.card).navigationBarsPadding().height(70.dp).padding(horizontal = 8.dp)) {
                Tab(Screen.LEVEL, Icons.Rounded.TripOrigin, t("الميزان", "Level"), Modifier.weight(1f))
                Tab(Screen.CAMERA, Icons.Rounded.CameraAlt, t("ليزر", "Laser"), Modifier.weight(1f))
                Tab(Screen.ASSISTANT, Icons.Rounded.LocalLaundryService, t("ظبّطلي", "Appliance"), Modifier.weight(1f))
                Tab(Screen.TOOLS, Icons.Rounded.Construction, t("أدوات", "Tools"), Modifier.weight(1f))
            }
        }
    }

    @Composable
    private fun Tab(to: Screen, icon: ImageVector, label: String, modifier: Modifier) {
        val p = LocalPalette.current
        val on = screen == to
        Column(
            modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).clickable(role = Role.Tab) { go(to) },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(9.dp))
            Box(
                Modifier.clip(RoundedCornerShape(12.dp)).background(if (on) p.brand else Color.Transparent).padding(horizontal = 18.dp, vertical = 4.dp),
            ) { Icon(icon, null, Modifier.size(22.dp), tint = if (on) Color.White else p.mute) }
            Spacer(Modifier.height(3.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = if (on) p.text else p.mute, maxLines = 1)
        }
    }

    @Composable
    private fun UpdateBar(u: Updater.State.Ready) {
        val p = LocalPalette.current
        Surface(
            { Updater.install(this, u) }, Modifier.statusBarsPadding().padding(start = 14.dp, end = 14.dp, top = 58.dp).fillMaxWidth(),
            shape = RoundedCornerShape(16.dp), color = p.brand, contentColor = Color.White,
        ) {
            Text(
                t("فيه إصدار جديد ", "Version ") + ltr(u.version) + t(". دوس للتثبيت", " is ready. Tap to install"),
                Modifier.padding(horizontal = 16.dp, vertical = 12.dp), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
            )
        }
    }

    @Composable
    private fun NoSensor() {
        Column(Modifier.fillMaxSize().padding(36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.weight(1f))
            Icon(Icons.Rounded.SensorsOff, null, Modifier.size(52.dp), tint = LocalPalette.current.mute)
            Spacer(Modifier.height(12.dp))
            Text(t("الموبايل ده مفيهوش حساس حركة، فالميزان مش هيشتغل عليه.", "This phone has no motion sensor, so the level can't work on it."), textAlign = TextAlign.Center)
            Spacer(Modifier.weight(1f))
        }
    }
}

/** Opens the level from the quick-settings panel. */
class LevelTile : TileService() {
    override fun onClick() {
        val i = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(
            android.app.PendingIntent.getActivity(this, 0, i, android.app.PendingIntent.FLAG_IMMUTABLE),
        ) else @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated") startActivityAndCollapse(i)
    }
}
