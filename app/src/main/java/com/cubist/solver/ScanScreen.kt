package com.cubist.solver

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CaptureRequest
import android.net.Uri
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.max

/** Front, three turns to the right, back to the front, then top and bottom. */
private val ORDER = intArrayOf(F, L, B, R, U, D)
private const val HOLD_MS = 800L

/** The camera may still be looking around the room before the first side. */
private const val FIRST_HOLD_MS = 1500L
private val Night = Color(0xFF0B0D12)

/** How the cube is turned to face the camera for each side, in degrees. */
private fun yawFor(f: Int) = when (f) { L -> 90f; B -> 180f; R -> 270f; U, D -> 360f; else -> 0f }
private fun pitchFor(f: Int) = when (f) { U -> 90f; D -> -90f; else -> 0f }

/** The top comes after two movements, one after the other: back to the front, then the tip. */
private fun tipDelay(f: Int) = if (f == U) 1700 else 350
private fun turnTime(f: Int) = tipDelay(f) + 1950L

private fun title(f: Int) = when (f) {
    F -> "Show the front"
    L -> "Turn it right"
    B, R -> "Turn it right again"
    U -> "Now the top"
    else -> "Now the bottom"
}

private fun howTo(f: Int) = when (f) {
    F -> "Any side can be the front. Line it up with the squares"
    L, B, R -> "Keep the same side on top"
    U -> "Turn right once more, back to the front. Then tip the top toward the camera"
    else -> "Tip it the other way, past the front, until you see the bottom"
}

/** Where the square guide sits on the preview, in preview pixels. */
private class Guide(val width: Float, val height: Float, val cx: Float, val cy: Float, val side: Float)

/** Real colors seen so far, by color. The whitest sticker stands in until a white center is scanned. */
private fun references(scans: Map<Int, IntArray>): Map<Int, Int> {
    val middles = scans.values.map { it[4] }
    val white = ColorSorter.whitest(scans.values.flatMap { it.toList() })
    val names = ColorSorter.nameCentres(middles, white)
    val seen = middles.indices.associate { names[it] to middles[it] }
    return if (U !in seen && white != null) seen + (U to white) else seen
}

private class Sample(val rgb: IntArray, val rough: Int)

@Composable
fun ScanScreen(onDone: (ColorSorter.Result) -> Unit, onByHand: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    fun allowed() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    var granted by remember { mutableStateOf(allowed()) }
    var asked by remember { mutableStateOf(false) }
    var broken by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it; asked = true }
    val settings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { granted = allowed() }
    LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.CAMERA) }

    Box(Modifier.fillMaxSize().background(Night)) {
        if (granted && !broken) Scanner(onDone, onClose) { broken = true }
        else if (broken || asked) Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), Arrangement.Bottom) {
            Text(if (broken) "The camera won't open" else "Cubist needs the camera to see your cube", style = Headline.copy(color = Color.White))
            Spacer(Modifier.height(8.dp))
            Text(
                if (broken) "Another app may be using it. Close that app and try again, or enter the colors by hand."
                else "Pictures stay on this phone. You can also enter the colors by hand.",
                style = Body.copy(color = Color.White.copy(alpha = 0.8f)),
            )
            Spacer(Modifier.height(24.dp))
            SideButton(if (broken) "Try again" else "Open settings", Modifier.fillMaxWidth(), tint = Color.White) {
                if (broken) broken = false
                else settings.launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
            }
            Spacer(Modifier.height(10.dp))
            SideButton("Enter colors by hand", Modifier.fillMaxWidth(), tint = Color.White, onClick = onByHand)
            Spacer(Modifier.height(10.dp))
            SideButton("Close", Modifier.fillMaxWidth(), tint = Color.White, onClick = onClose)
        }
    }
}

@Composable
private fun Scanner(onDone: (ColorSorter.Result) -> Unit, onClose: () -> Unit, onBroken: () -> Unit) {
    val view = LocalView.current
    val scans = remember { mutableStateMapOf<Int, IntArray>() }
    var face by remember { mutableStateOf(ORDER[0]) }
    var showTurn by remember { mutableStateOf(true) }
    var seen by remember { mutableStateOf<Sample?>(null) }
    var steady by remember { mutableStateOf<IntArray?>(null) }
    var since by remember { mutableStateOf(0L) }
    var progress by remember { mutableStateOf(0f) }
    var hint by remember { mutableStateOf<String?>(null) }
    var guide by remember { mutableStateOf<Guide?>(null) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var light by remember { mutableStateOf(false) }

    val centres = references(scans)
    val labels = seen?.rgb?.map { ColorSorter.guess(it, centres) }
    val finished = scans.size == 6

    fun capture(rgb: IntArray) {
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        scans[face] = rgb
        steady = null
        progress = 0f
        hint = null
        camera?.let { holdWhiteBalance(it) }
        ORDER.firstOrNull { it !in scans }?.let { face = it; showTurn = true }
    }

    fun onSample(s: Sample) {
        if (showTurn || scans.size == 6) return
        seen = s
        val now = System.currentTimeMillis()
        val ref = steady
        val moved = ref == null || (0 until 9).any { c -> (0..16 step 8).any { b -> abs((ref[c] shr b and 255) - (s.rgb[c] shr b and 255)) > 22 } }
        if (moved || s.rough > 34) { steady = s.rgb; since = now; progress = 0f; hint = null; return }
        val known = references(scans)
        // Tables and walls come in one or two colors. A side of a mixed-up cube nearly always has more.
        val busy = s.rgb.map { ColorSorter.guess(it, known) }.toSet().size >= 3
        val again = scans.any { (f, rgb) -> f != face && ColorSorter.distance(rgb[4], s.rgb[4]) < 14 }
        if (!busy || again) {
            progress = 0f
            if (now - since > 1500) hint =
                if (again) "You already scanned this side. Keep turning." else "Line the cube up with the squares, then press the button."
            return
        }
        hint = null
        val hold = if (scans.isEmpty()) FIRST_HOLD_MS else HOLD_MS
        progress = ((now - since).toFloat() / hold).coerceIn(0f, 1f)
        if (now - since >= hold) capture(s.rgb)
    }
    val sink by rememberUpdatedState<(Sample) -> Unit>(::onSample)

    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    LaunchedEffect(face, showTurn) { if (showTurn) { delay(turnTime(face)); showTurn = false } }
    LaunchedEffect(finished) {
        if (finished) onDone(withContext(Dispatchers.Default) { ColorSorter.read(IntArray(54) { scans.getValue(it / 9)[it % 9] }) })
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val spot = remember(w, h) { Guide(w, h, w / 2, h * 0.47f, minOf(w * 0.76f, h * 0.42f)).also { guide = it } }
        CameraPreview({ guide }, { sink(it) }, { camera = it }, onBroken)

        val yaw by animateFloatAsState(yawFor(face), tween(1300, 350, FastOutSlowInEasing), label = "yaw")
        val pitch by animateFloatAsState(pitchFor(face), tween(1300, tipDelay(face), FastOutSlowInEasing), label = "pitch")
        val model = IntArray(54) { i -> scans[i / 9]?.let { ColorSorter.guess(it[i % 9], centres) } ?: UNKNOWN }

        Canvas(Modifier.fillMaxSize()) {
            val box = Rect(Offset(spot.cx - spot.side / 2, spot.cy - spot.side / 2), Size(spot.side, spot.side))
            val round = RoundRect(box, CornerRadius(18.dp.toPx()))
            drawPath(
                Path().apply { fillType = PathFillType.EvenOdd; addRect(Rect(Offset.Zero, size)); addRoundRect(round) },
                Night.copy(alpha = if (showTurn) 0.86f else 0.66f),
            )
            if (showTurn) { drawRect(Night.copy(alpha = 0.86f), box.topLeft, box.size); return@Canvas }
            val cell = spot.side / 3
            for (i in 1..2) {
                drawLine(Color.White.copy(alpha = 0.55f), Offset(box.left + cell * i, box.top), Offset(box.left + cell * i, box.bottom), 1.5.dp.toPx())
                drawLine(Color.White.copy(alpha = 0.55f), Offset(box.left, box.top + cell * i), Offset(box.right, box.top + cell * i), 1.5.dp.toPx())
            }
            val outline = Path().apply { addRoundRect(round) }
            drawPath(outline, Color.White.copy(alpha = 0.75f), style = Stroke(3.dp.toPx()))
            if (progress > 0f) {
                val measure = PathMeasure().apply { setPath(outline, true) }
                val part = Path()
                measure.getSegment(0f, measure.length * progress, part, true)
                drawPath(part, paint(labels?.get(4) ?: U), style = Stroke(8.dp.toPx()))
            }
            labels?.forEachIndexed { i, c ->
                val at = Offset(box.left + cell * (i % 3 + 0.5f), box.top + cell * (i / 3 + 0.5f))
                drawCircle(Night, 11.dp.toPx(), at)
                drawCircle(paint(c), 8.dp.toPx(), at)
            }
        }

        if (showTurn) Box(Modifier.fillMaxSize().clickable(onClickLabel = "Skip the picture") { showTurn = false }) {
            val side = with(androidx.compose.ui.platform.LocalDensity.current) { (spot.side * 1.1f).toDp() }
            val top = with(androidx.compose.ui.platform.LocalDensity.current) { (spot.cy - spot.side * 0.55f).toDp() }
            // A slight tilt keeps the neighbouring sides in view, so it is clear which way up it goes.
            CubeView(model, Modifier.align(Alignment.TopCenter).padding(top = top).size(side), yaw = { yaw }, pitch = { if (pitch > 0) 24f + pitch * 42 / 90 else 24f + pitch })
        }

        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth().height(56.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                TextButton(onClose) { Text("Close", fontSize = 16.sp, color = Color.White) }
                if (camera?.cameraInfo?.hasFlashUnit() == true) TextButton({ light = !light; camera?.cameraControl?.enableTorch(light) }) {
                    Text(if (light) "Light off" else "Light on", fontSize = 16.sp, color = Color.White)
                }
            }
            Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                Text(title(face), style = Headline.copy(color = Color.White))
                Spacer(Modifier.height(4.dp))
                Text(hint ?: howTo(face), style = Body.copy(color = if (hint != null) PAINT[D] else Color.White.copy(alpha = 0.85f)))
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                for (f in ORDER) Thumb(ORDER.indexOf(f) + 1, scans[f]?.map { ColorSorter.guess(it, centres) }, f == face) {
                    if (!finished) { face = f; steady = null; progress = 0f; hint = null; showTurn = true }
                }
            }
            Spacer(Modifier.height(18.dp))
            Box(
                Modifier.align(Alignment.CenterHorizontally).size(76.dp).border(4.dp, Color.White, CircleShape).padding(8.dp).clip(CircleShape)
                    .background(Color.White).clickable(enabled = !finished) { if (showTurn) showTurn = false else seen?.let { capture(it.rgb) } }
                    .semantics { contentDescription = "Take the picture" },
            )
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun Thumb(number: Int, colors: List<Int>?, current: Boolean, onTap: () -> Unit) = Column(
    Modifier.size(48.dp).border(3.dp, if (current) Color.White else Color.Transparent, RoundedCornerShape(10.dp)).padding(5.dp)
        .clip(RoundedCornerShape(5.dp)).clickable(onClick = onTap)
        .semantics { contentDescription = "Side $number, " + if (colors == null) "not scanned" else "scanned, tap to redo" },
    Arrangement.spacedBy(2.dp),
) {
    for (r in 0 until 3) Row(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        for (c in 0 until 3) {
            val color = colors?.let { paint(it[r * 3 + c]) } ?: Color.White.copy(alpha = 0.22f)
            Box(Modifier.weight(1f).fillMaxSize().background(color, RoundedCornerShape(2.dp)))
        }
    }
}

@OptIn(ExperimentalCamera2Interop::class)
private fun holdWhiteBalance(camera: Camera) {
    // Otherwise the camera re-tints the picture for every new side.
    runCatching {
        Camera2CameraControl.from(camera.cameraControl).setCaptureRequestOptions(
            CaptureRequestOptions.Builder().setCaptureRequestOption(CaptureRequest.CONTROL_AWB_LOCK, true).build(),
        )
    }
}

@Composable
private fun CameraPreview(guide: () -> Guide?, onSample: (Sample) -> Unit, onCamera: (Camera) -> Unit, onBroken: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val preview = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    DisposableEffect(owner) {
        val main = ContextCompat.getMainExecutor(context)
        val worker = Executors.newSingleThreadExecutor()
        var active = true
        var provider: ProcessCameraProvider? = null
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (!active) return@addListener
            runCatching {
                // Both streams need the same shape, so the guide covers the same area in each.
                val shape = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy(AspectRatio.RATIO_4_3, AspectRatioStrategy.FALLBACK_RULE_AUTO)).build()
                val show = Preview.Builder().setResolutionSelector(shape).build().also { it.surfaceProvider = preview.surfaceProvider }
                val look = ImageAnalysis.Builder().setResolutionSelector(shape)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                look.setAnalyzer(worker) { image ->
                    val s = image.use { i -> guide()?.let { measure(i, it) } }
                    if (s != null) main.execute { if (active) onSample(s) }
                }
                val p = future.get()
                provider = p
                p.unbindAll()
                onCamera(p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, show, look))
            }.onFailure { onBroken() }
        }, main)
        onDispose { active = false; provider?.unbindAll(); worker.shutdown() }
    }
    AndroidView({ preview }, Modifier.fillMaxSize())
}

/** Takes the median color in the middle of each of the nine squares. */
private fun measure(image: ImageProxy, g: Guide): Sample {
    val plane = image.planes[0]
    val buf = plane.buffer
    val turned = image.imageInfo.rotationDegrees
    val w = image.width
    val h = image.height
    val uw = if (turned % 180 == 0) w else h
    val uh = if (turned % 180 == 0) h else w
    val scale = max(g.width / uw, g.height / uh)
    val cell = g.side / 3
    val n = 13
    val values = Array(3) { IntArray(n * n) }
    val out = IntArray(9)
    var rough = 0
    for (i in 0 until 9) {
        for (k in 0 until n * n) {
            val vx = g.cx + cell * (i % 3 - 1 + ((k % n) / (n - 1f) - 0.5f) * 0.46f)
            val vy = g.cy + cell * (i / 3 - 1 + ((k / n) / (n - 1f) - 0.5f) * 0.46f)
            val ux = ((vx - g.width / 2) / scale + uw / 2f).toInt().coerceIn(0, uw - 1)
            val uy = ((vy - g.height / 2) / scale + uh / 2f).toInt().coerceIn(0, uh - 1)
            val x: Int
            val y: Int
            when (turned) {
                90 -> { x = uy; y = h - 1 - ux }
                180 -> { x = w - 1 - ux; y = h - 1 - uy }
                270 -> { x = w - 1 - uy; y = ux }
                else -> { x = ux; y = uy }
            }
            val at = y * plane.rowStride + x * plane.pixelStride
            for (c in 0 until 3) values[c][k] = buf.get(at + c).toInt() and 255
        }
        var rgb = 0
        for (c in 0 until 3) {
            values[c].sort()
            rgb = rgb shl 8 or values[c][n * n / 2]
            // The center may carry a logo, so it is allowed to be uneven.
            if (i != 4) rough = max(rough, values[c][n * n * 4 / 5] - values[c][n * n / 5])
        }
        out[i] = rgb
    }
    return Sample(out, rough)
}
