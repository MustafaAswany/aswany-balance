package com.aswany.balance.ui

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CropRotate
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aswany.balance.R
import com.aswany.balance.core.Feedback
import com.aswany.balance.core.LevelEngine
import com.aswany.balance.core.LevelMath
import com.aswany.balance.core.Prefs
import com.aswany.balance.core.RADS
import com.aswany.balance.core.Reading
import com.aswany.balance.core.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private val Laser = Color(0xFFFF3B30)

@Composable
fun CameraScreen(engine: LevelEngine, feedback: Feedback, shutter: MutableShutter) {
    val ctx = LocalContext.current
    val p = LocalPalette.current
    var allowed by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var refused by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> allowed = ok; refused = !ok }
    LaunchedEffect(Unit) { if (!allowed) ask.launch(Manifest.permission.CAMERA) }

    if (!allowed) {
        Column(
            Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Rounded.PhotoCamera, null, Modifier.size(52.dp), tint = p.mute)
            Spacer(Modifier.height(14.dp))
            Text(
                t("محتاج إذن الكاميرا عشان يرسم خط الليزر على اللي قدامك.", "Camera access is needed to draw the laser line over what you see."),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(18.dp))
            BigButton(if (refused) t("افتح إعدادات التطبيق", "Open app settings") else t("اسمح بالكاميرا", "Allow camera")) {
                if (refused) ctx.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null)),
                ) else ask.launch(Manifest.permission.CAMERA)
            }
        }
        return
    }
    Finder(engine, feedback, shutter)
}

/** Lets the volume keys press the shutter while the camera is open. */
class MutableShutter { var press: (() -> Unit)? = null }

@Composable
private fun Finder(engine: LevelEngine, feedback: Feedback, shutter: MutableShutter) {
    val ctx = LocalContext.current
    val p = LocalPalette.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val tm = rememberTextMeasurer(32)
    val capture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build() }
    val view = remember { PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    var broken by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var last by remember { mutableStateOf<Uri?>(null) }

    DisposableEffect(owner) {
        engine.release()
        engine.forced = LevelEngine.AUTOMATIC
        val future = ProcessCameraProvider.getInstance(ctx)
        future.addListener({
            try {
                val provider = future.get()
                val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
                provider.unbindAll()
                provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture)
            } catch (_: Exception) { broken = true }
        }, ContextCompat.getMainExecutor(ctx))
        onDispose {
            engine.forced = 0
            if (future.isDone) runCatching { future.get().unbindAll() }
        }
    }

    fun shoot() {
        if (busy || broken) return
        busy = true
        val r = engine.live
        capture.takePicture(ContextCompat.getMainExecutor(ctx), object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                feedback.capture()
                scope.launch {
                    val uri = withContext(Dispatchers.Default) { runCatching { develop(ctx, image, r) }.getOrNull() }
                    last = uri
                    note = if (uri != null) t("الصورة اتحفظت في المعرض", "Saved to your gallery") else t("الصورة ما اتحفظتش. جرّب تاني.", "The photo wasn't saved. Try again.")
                    busy = false
                    delay(2600); note = null
                }
            }
            override fun onError(e: ImageCaptureException) {
                busy = false
                note = t("الكاميرا ما صورتش. جرّب تاني.", "The camera didn't respond. Try again.")
            }
        })
    }
    DisposableEffect(Unit) { shutter.press = { shoot() }; onDispose { shutter.press = null } }

    // Hands-free: takes the picture once, when the phone settles on level.
    LaunchedEffect(Prefs.autoShot) {
        if (!Prefs.autoShot) return@LaunchedEffect
        var ready = false
        while (true) {
            if (!engine.level) ready = true
            else if (ready && !busy) { delay(450); if (engine.level) { ready = false; shoot() } }
            delay(80)
        }
    }

    val side by remember { derivedStateOf { if (engine.live.flat) 0 else engine.live.quadrant } }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView({ view }, Modifier.fillMaxSize())
        Canvas(Modifier.fillMaxSize()) {
            val r = engine.live
            val c = Offset(size.width / 2, size.height * 0.44f)
            val good = engine.level
            val line = if (good) p.vial else Laser
            val reach = hypot(size.width, size.height)
            if (r.flat) {
                // Looking straight down (flat lays, floor plans): bring the two crosses together.
                val arm = 26.dp.toPx()
                fun cross(at: Offset, color: Color) {
                    drawLine(color, at - Offset(arm, 0f), at + Offset(arm, 0f), 2.5.dp.toPx(), StrokeCap.Round)
                    drawLine(color, at - Offset(0f, arm), at + Offset(0f, arm), 2.5.dp.toPx(), StrokeCap.Round)
                }
                cross(c, Color.White.copy(alpha = 0.8f))
                val d = size.width * 0.42f
                val n = max(1e-3f, hypot(r.tx, r.ty))
                val far = LevelMath.travel(r.incline) * d
                cross(c + Offset(r.tx / n * far, -r.ty / n * far), line)
                plate(tm, p, engine.number, c + Offset(0f, 104.dp.toPx()), good)
            } else {
                rotate(r.quadrant * 90f, c) {
                    rotate(r.edge, c) {
                        for ((wide, a) in listOf(13f to 0.10f, 7f to 0.20f, 3f to 1f)) {
                            drawLine(line.copy(alpha = a), c - Offset(reach, 0f), c + Offset(reach, 0f), wide.dp.toPx())
                        }
                        for ((wide, a) in listOf(8f to 0.10f, 1.6f to 0.75f)) {
                            drawLine(line.copy(alpha = a), c - Offset(0f, reach), c + Offset(0f, reach), wide.dp.toPx())
                        }
                    }
                    // What the frame itself is doing.
                    val gap = 34.dp.toPx()
                    val arm = 30.dp.toPx()
                    for (s in intArrayOf(-1, 1)) drawLine(
                        Color.White, c + Offset(s * gap, 0f), c + Offset(s * (gap + arm), 0f), 3.dp.toPx(), StrokeCap.Round,
                    )
                    drawCircle(Color.White, gap, c, style = Stroke(1.6.dp.toPx()))
                    plate(tm, p, engine.number, c + Offset(0f, 82.dp.toPx()), good)
                }
            }
        }

        Row(
            Modifier.statusBarsPadding().padding(12.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            Toggle(Icons.Rounded.CropRotate, t("عدل الصورة", "Straighten"), Prefs.straighten) { Prefs.straighten = !Prefs.straighten }
            Toggle(Icons.Rounded.Timer, t("صوّر لوحدك", "Auto shot"), Prefs.autoShot) { Prefs.autoShot = !Prefs.autoShot }
            Toggle(Icons.Rounded.TextFields, t("اكتب الزاوية", "Stamp angle"), Prefs.stamp) { Prefs.stamp = !Prefs.stamp }
        }

        Column(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp), horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val message = if (broken) t("مفيش كاميرا متاحة على الموبايل ده.", "No camera is available on this phone.") else note
            if (message != null) {
                Surface(
                    { last?.let { ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(it, "image/jpeg").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) } },
                    shape = RoundedCornerShape(14.dp), color = Color.Black.copy(alpha = 0.72f), contentColor = Color.White,
                ) { Text(message, Modifier.padding(horizontal = 16.dp, vertical = 10.dp), style = MaterialTheme.typography.bodyMedium) }
                Spacer(Modifier.height(14.dp))
            }
            Box(
                Modifier.size(78.dp).border(4.dp, Color.White, CircleShape).padding(8.dp).clip(CircleShape)
                    .background(if (busy) Color.White.copy(alpha = 0.4f) else Color.White)
                    .clickable(role = Role.Button, onClickLabel = t("صوّر", "Take photo")) { shoot() },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.PhotoCamera, t("صوّر", "Take photo"), Modifier.rotate(side * 90f), tint = Color.Black) }
        }
    }
}

/** The angle on its own dark plate, so it reads over any scene. */
private fun DrawScope.plate(tm: TextMeasurer, p: Palette, angle: Float, c: Offset, good: Boolean) {
    val s = Size((if (Prefs.unit == 2) 168 else 124).dp.toPx(), 52.dp.toPx())
    drawRoundRect(if (good) p.vial else Color(0xD9131110), c - Offset(s.width / 2, s.height / 2), s, CornerRadius(s.height / 2))
    val (v, u) = inUnit(angle)
    bigNumber(tm, v, u, 31.dp.toPx(), c, if (good) p.ink else Color.White)
}

@Composable
private fun Toggle(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    Surface(
        onClick, Modifier.height(44.dp), shape = RoundedCornerShape(14.dp),
        color = if (on) p.brand else Color.Black.copy(alpha = 0.55f), contentColor = Color.White,
    ) {
        Row(Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(18.dp))
            Text(" $label", style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

/** Turns the shot upright, levels the horizon, stamps the angle and saves it. */
private fun develop(ctx: Context, image: ImageProxy, r: Reading): Uri? {
    val rotation = image.imageInfo.rotationDegrees
    val buffer = image.planes[0].buffer
    val bytes = ByteArray(buffer.remaining()).also { buffer.get(it) }
    image.close()
    val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inMutable = true }) ?: return null

    val quarter = if (r.flat) 0 else r.quadrant * 90
    val upright = turn(raw, (rotation - quarter).toFloat())
    val lean = if (r.flat || !Prefs.straighten) 0f else r.edge
    var out = if (abs(lean) in 0.05f..25f) level(upright, -lean) else upright
    if (!out.isMutable) out = out.copy(Bitmap.Config.ARGB_8888, true)
    if (Prefs.stamp) stamp(ctx, out, withUnit(r.angle))
    return save(ctx, out)
}

private fun turn(b: Bitmap, deg: Float): Bitmap {
    val d = ((deg % 360) + 360) % 360
    if (d == 0f) return b
    return Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(d) }, true)
}

/** Rotates by a small angle and keeps the largest same-shaped frame with no empty corners. */
private fun level(b: Bitmap, deg: Float): Bitmap {
    val w = b.width.toFloat()
    val h = b.height.toFloat()
    val a = abs(deg) * RADS
    val zoom = max(cos(a) + h / w * sin(a), cos(a) + w / h * sin(a))
    val out = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888)
    val m = Matrix().apply {
        postTranslate(-w / 2, -h / 2); postRotate(deg); postScale(zoom, zoom); postTranslate(w / 2, h / 2)
    }
    android.graphics.Canvas(out).drawBitmap(b, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
    return out
}

private fun stamp(ctx: Context, b: Bitmap, text: String) {
    val c = android.graphics.Canvas(b)
    val u = min(b.width, b.height) / 100f
    val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF1A2004.toInt(); textSize = u * 4.6f
        typeface = ResourcesCompat.getFont(ctx, R.font.alexandria_extrabold) ?: Typeface.DEFAULT_BOLD
    }
    val w = ink.measureText(text)
    val box = RectF(u * 3, b.height - u * 11.5f, u * 3 + w + u * 6, b.height - u * 3)
    c.drawRoundRect(box, u * 4.25f, u * 4.25f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFD3F03A.toInt() })
    c.drawText(text, box.left + u * 3, box.centerY() - (ink.ascent() + ink.descent()) / 2, ink)
}

private fun save(ctx: Context, b: Bitmap): Uri? {
    val name = "balance_${System.currentTimeMillis()}.jpg"
    if (Build.VERSION.SDK_INT < 29) {
        val dir = File(ctx.getExternalFilesDir(null), "photos").apply { mkdirs() }
        val f = File(dir, name)
        f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 93, it) }
        return androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
    }
    val cr = ctx.contentResolver
    val v = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, name)
        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Aswany Balance")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val uri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v) ?: return null
    cr.openOutputStream(uri)?.use { b.compress(Bitmap.CompressFormat.JPEG, 93, it) } ?: return null
    cr.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
    return uri
}
