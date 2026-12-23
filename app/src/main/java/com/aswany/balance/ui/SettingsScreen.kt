package com.aswany.balance.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.aswany.balance.BuildConfig
import com.aswany.balance.core.Feedback
import com.aswany.balance.core.Prefs
import com.aswany.balance.core.Updater
import com.aswany.balance.core.t
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun SettingsScreen(feedback: Feedback, onBack: () -> Unit, onCalibrate: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    DisposableEffect(Unit) { feedback.enabled = false; onDispose { feedback.enabled = true } }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Heading(t("الإعدادات", "Settings"), onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Group(t("لما يبقى مستوي", "When it's level")) {
                Line(t("صوت", "Sound"), null, Prefs.sound) { Prefs.sound = it }
                if (Prefs.sound) {
                    Choices(listOf(t("رنّة", "Chime"), t("حساس ركن", "Parking"), t("صفارة", "Whistle")), Prefs.soundKind) {
                        Prefs.soundKind = it; feedback.previewSound(it)
                    }
                    Hint(
                        when (Prefs.soundKind) {
                            1 -> t("بيزمّر أسرع كل ما تقرّب، وصوت متواصل لما تظبط.", "Beeps faster as you get closer, then one long tone when level.")
                            2 -> t("صفارة عالية تتسمع في الدوشة.", "A loud whistle you can hear over noise.")
                            else -> t("رنّة واحدة أول ما يتظبط.", "One chime as soon as it's level.")
                        },
                    )
                    SliderLine(t("علو الصوت", "Loudness"), Prefs.volume, { Prefs.volume = it }) { feedback.previewSound(Prefs.soundKind) }
                }
                Line(t("اهتزاز", "Vibration"), null, Prefs.vibrate) { Prefs.vibrate = it; if (it) feedback.previewVibration() }
                if (Prefs.vibrate) {
                    Choices(listOf(t("خفيف", "Light"), t("متوسط", "Medium"), t("قوي", "Strong")), Prefs.vibratePower) {
                        Prefs.vibratePower = it; feedback.previewVibration()
                    }
                    Line(
                        t("نبضات وانت بتقرّب", "Pulses as you get closer"),
                        t("نقرات بتسرّع لحد ما يتظبط.", "Taps that speed up until it's level."), Prefs.vibrateGuide,
                    ) { Prefs.vibrateGuide = it }
                }
                Line(
                    t("كرّر التنبيه", "Repeat the alert"),
                    t("كل ثانيتين طول ما هو مظبوط.", "Every two seconds while it stays level."), Prefs.repeatAlert,
                ) { Prefs.repeatAlert = it }
                Line(
                    t("الشاشة تنوّر", "Light up the screen"),
                    t("عشان تشوفها من بعيد.", "So you can see it from across the room."), Prefs.flood,
                ) { Prefs.flood = it }
                Line(
                    t("توجيه بالكلام", "Spoken directions"),
                    t("يقولك «ارفع الشمال شوية» من غير ما تبص.", "Says “raise the left a little” so you don't have to look."), Prefs.voice,
                ) {
                    Prefs.voice = it
                    if (it) { feedback.prepareVoice(); feedback.say(t("هقولك ترفع أنهي ناحية", "I'll tell you which side to raise"), true) }
                }
                if (Prefs.voice && !feedback.voiceAvailable) {
                    Hint(t("صوت العربي مش متثبت على الموبايل ده.", "This phone has no voice for this language."))
                    Spacer(Modifier.height(8.dp))
                    BigButton(t("ثبّت الصوت", "Install the voice"), Modifier.fillMaxWidth(), quiet = true) {
                        try { ctx.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)) } catch (_: ActivityNotFoundException) { }
                    }
                }
            }

            Group(t("القياس", "Measuring")) {
                Label(t("يعتبره مستوي لو الفرق أقل من", "Counts as level within"))
                val tolerances = listOf(0.1f, 0.3f, 0.5f, 1f)
                Choices(tolerances.map { ltr(it.toString().removeSuffix(".0") + "°") }, tolerances.indexOfFirst { abs(it - Prefs.tolerance) < 0.01f }) {
                    Prefs.tolerance = tolerances[it]
                }
                Spacer(Modifier.height(14.dp))
                Label(t("وحدة الميل", "Slope unit"))
                Choices(listOf(t("درجة", "Degrees"), "%", t("مم في المتر", "mm per m")), Prefs.unit) { Prefs.unit = it }
                Spacer(Modifier.height(6.dp))
                Line(
                    t("ثبّت القراية لوحدك", "Hold the reading by itself"),
                    t("للأماكن اللي مش شايف فيها الشاشة: يسكن، ترن، وترفعه تقرا.", "For places where you can't see the screen: it rests, rings, and you lift it to read."), Prefs.autoHold,
                ) { Prefs.autoHold = it }
                Line(
                    t("زرار الصوت يثبّت القراية", "Volume key holds the reading"),
                    t("من غير ما تلمس الشاشة وتحرّك الموبايل.", "Without touching the screen and nudging the phone."), Prefs.volumeKeyHold,
                ) { Prefs.volumeKeyHold = it }
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onCalibrate).padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.GpsFixed, null, Modifier.size(24.dp), tint = p.brandHi)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(t("معايرة", "Calibrate"))
                        Text(
                            if (Prefs.calibratedAt == 0L) t("لسه ما اتعملتش", "Not done yet") else t("اتعملت، وتقدر تعيدها", "Done. You can repeat it"),
                            Modifier.padding(top = 3.dp),
                            style = MaterialTheme.typography.bodyMedium, color = p.mute,
                        )
                    }
                }
            }

            Group(t("التطبيق", "App")) {
                Label(t("اللغة", "Language"))
                Choices(listOf("العربية", "English"), if (Prefs.english) 1 else 0) { Prefs.english = it == 1 }
                Spacer(Modifier.height(14.dp))
                Label(t("الشكل", "Theme"))
                Choices(listOf(t("غامق", "Dark"), t("فاتح للشمس", "Light"), t("زي الموبايل", "System")), Prefs.theme) { Prefs.theme = it }
                Spacer(Modifier.height(6.dp))
                Line(
                    t("شوف التحديثات لوحدك", "Check for updates"),
                    t("بيستخدم النت للتحديث بس.", "The only thing the app uses the internet for."), Prefs.autoUpdate,
                ) { Prefs.autoUpdate = it }
                val u = Updater.state
                BigButton(
                    when (u) {
                        is Updater.State.Ready -> t("ثبّت الإصدار ", "Install version ") + ltr(u.version)
                        is Updater.State.Loading -> t("بينزّل… ", "Downloading… ") + ltr("${u.percent}%")
                        Updater.State.Checking -> t("بيشوف…", "Checking…")
                        Updater.State.Current -> t("عندك آخر إصدار", "You have the latest version")
                        Updater.State.Failed -> t("معرفش يوصل. جرّب تاني", "Couldn't reach it. Try again")
                        Updater.State.Idle -> t("شوف لو فيه تحديث", "Check for an update")
                    },
                    Modifier.fillMaxWidth(), quiet = u !is Updater.State.Ready,
                    enabled = u !is Updater.State.Loading && u != Updater.State.Checking,
                ) { scope.launch { if (u is Updater.State.Ready) Updater.install(ctx, u) else Updater.check(ctx, true) } }
            }

            Column(
                Modifier.fillMaxWidth().clickable {
                    try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://mustafaalaswany.com"))) } catch (_: ActivityNotFoundException) { }
                }.padding(vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(t("ميزان الاسواني", "Aswany Balance") + "  " + ltr(BuildConfig.VERSION_NAME), style = MaterialTheme.typography.labelLarge)
                Text("Mustafa Alaswany · mustafaalaswany.com", style = MaterialTheme.typography.labelSmall, color = p.mute)
            }
            Spacer(Modifier.navigationBarsPadding().height(8.dp))
        }
    }
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Card {
        Text(title, style = MaterialTheme.typography.titleMedium, color = if (LocalPalette.current.dark) LocalPalette.current.brandHi else LocalPalette.current.brand)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun Label(s: String) {
    Text(s, style = MaterialTheme.typography.bodyLarge)
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun Hint(s: String) {
    Text(s, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium, color = LocalPalette.current.mute)
}

@Composable
private fun Line(title: String, about: String?, on: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Switch) { onChange(!on) }.padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title)
            if (about != null) Text(about, Modifier.padding(top = 3.dp), style = MaterialTheme.typography.bodyMedium, color = p.mute)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            on, onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White, checkedTrackColor = p.brand, uncheckedThumbColor = p.mute,
                uncheckedTrackColor = p.raised, uncheckedBorderColor = p.line,
            ),
        )
    }
}

@Composable
private fun SliderLine(title: String, value: Float, onChange: (Float) -> Unit, onDone: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title)
        Spacer(Modifier.width(14.dp))
        Slide(value, onChange, 0f..1f, Modifier.weight(1f), onDone)
    }
}
