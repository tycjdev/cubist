package com.cubist.solver

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Plain words for a move, as seen by someone looking at the front. */
fun describe(m: Int): String {
    val side = arrayOf("top layer", "right side", "front", "bottom layer", "left side", "back side")[m / 3]
    return "Turn the $side " + when (m % 3) {
        1 -> "halfway around"
        0 -> arrayOf("to the left", "up", "clockwise", "to the right", "down", "so its top goes left")[m / 3]
        else -> arrayOf("to the right", "down", "counterclockwise", "to the left", "up", "so its top goes right")[m / 3]
    }
}

/** [step] 0 shows how to hold the cube, 1..n are the turns, n + 1 is the finish. */
@Composable
fun SolveScreen(
    cube: IntArray, scheme: IntArray, moves: IntArray?, step: Int, onStep: (Int) -> Unit,
    onEdit: () -> Unit, onScan: () -> Unit, onClose: () -> Unit,
) {
    val view = LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }

    val states = remember(cube, moves) { (moves ?: IntArray(0)).toList().runningFold(cube) { c, m -> applyMove(c, m) } }
    val total = moves?.size ?: 0
    val move = if (moves != null && step in 1..total) moves[step - 1] else null
    val done = moves != null && (step > total || total == 0)
    var auto by remember { mutableStateOf(false) }
    var leaving by remember(step) { mutableStateOf(false) }
    var replays by remember(step) { mutableStateOf(0) }
    val turn = remember(step) { Animatable(0f) }
    val turned by remember(step) { derivedStateOf { turn.value >= 1f } }
    val go by rememberUpdatedState(onStep)

    LaunchedEffect(step, leaving, move, replays) {
        if (move == null) return@LaunchedEffect
        val time = if (move % 3 == 1) 1100 else 750
        if (leaving) {
            if (turn.value < 1f) turn.animateTo(1f, tween(240))
            go(step + 1)
        } else {
            // Plays once, then rests on the result so there is something still to compare with.
            turn.snapTo(0f)
            delay(650)
            turn.animateTo(1f, tween(time, easing = FastOutSlowInEasing))
        }
    }
    LaunchedEffect(auto, step, move, replays) { if (auto && move != null) { delay(4200); leaving = true } }

    // Tilt towards the layer that turns, without changing how the cube is held.
    val yaw by animateFloatAsState(if (move?.div(3) == L) 32f else HOME_YAW, tween(450), label = "yaw")
    val pitch by animateFloatAsState(when (move?.div(3)) { D -> -28f; B -> 44f; else -> HOME_PITCH }, tween(450), label = "pitch")
    val peekX = remember { Animatable(0f) }
    val peekY = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().height(56.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            TextButton(onClose) { Text("Close", fontSize = 16.sp, color = Ink) }
            if (move != null) Text("$step of $total", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Ink)
            if (!done) TextButton(onScan) { Text("Rescan", fontSize = 16.sp, color = Ink) } else Spacer(Modifier.width(72.dp))
        }
        if (total > 0) Row(Modifier.fillMaxWidth().height(8.dp), Arrangement.spacedBy(3.dp)) {
            for (i in 1..total) Box(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(2.dp))
                    .background(if (i <= step) Ink else Ink.copy(alpha = 0.16f)),
            )
        }
        Box(Modifier.fillMaxWidth().weight(1f), Alignment.Center) {
            CubeView(
                (if (done) SOLVED else states[step.coerceIn(0, total).let { if (it > 0) it - 1 else 0 }]).colored(scheme),
                Modifier.fillMaxSize().padding(8.dp)
                    .pointerInput(Unit) {
                        fun settle() { scope.launch { peekX.animateTo(0f, spring(stiffness = 120f)) }; scope.launch { peekY.animateTo(0f, spring(stiffness = 120f)) } }
                        detectDragGestures(onDragEnd = ::settle, onDragCancel = ::settle) { change, d ->
                            change.consume()
                            scope.launch { peekX.snapTo(peekX.value + d.x * 0.3f) }
                            scope.launch { peekY.snapTo((peekY.value + d.y * 0.3f).coerceIn(-70f, 70f)) }
                        }
                    }
                    .semantics { contentDescription = move?.let { "Cube showing: " + describe(it) } ?: "Your cube" },
                move, arrow = !turned, turn = { turn.value },
                yaw = { yaw + peekX.value }, pitch = { pitch + peekY.value },
            )
        }
        if (move != null) SideButton("Repeat", Modifier.align(Alignment.CenterHorizontally), enabled = turned && !leaving) { replays++ }
        Spacer(Modifier.height(18.dp))

        Column(Modifier.fillMaxWidth().heightIn(min = 104.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
            when {
                moves == null -> Text("Working out the shortest way…", style = Headline)
                done -> {
                    Text("Solved", style = Headline.copy(fontSize = 38.sp, lineHeight = 42.sp))
                    Spacer(Modifier.height(6.dp))
                    Text(if (total == 0) "This cube needs no turns." else "That took $total turns.", style = Body)
                }
                move == null -> {
                    Text("Hold it the way you started", style = Headline)
                    Spacer(Modifier.height(6.dp))
                    Text("${COLOR_NAMES[scheme[F]].replaceFirstChar(Char::uppercase)} center facing you, ${COLOR_NAMES[scheme[U]]} center on top. Keep it that way for all $total turns.", style = Body)
                }
                else -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)).background(paint(scheme[move / 3])), Alignment.Center) {
                        Text(MOVE_NAMES[move], fontSize = 26.sp, fontWeight = FontWeight.Bold, color = onPaint(scheme[move / 3]))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(describe(move), style = Headline.copy(fontSize = 23.sp, lineHeight = 28.sp))
                        Text("The side with the ${COLOR_NAMES[scheme[move / 3]]} center", style = Body)
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            when {
                moves == null -> Spacer(Modifier.height(56.dp))
                done -> {
                    if (total > 0) SideButton("Back") { onStep(total) }
                    MainButton("Scan another", Modifier.weight(1f), onClick = onScan)
                }
                move == null -> {
                    SideButton("Fix colors", Modifier.weight(1f), onClick = onEdit)
                    MainButton("Start", Modifier.weight(1f)) { onStep(1) }
                }
                else -> {
                    SideButton("Back") { auto = false; onStep(step - 1) }
                    SideButton(if (auto) "Pause" else "Auto") { auto = !auto }
                    MainButton(if (step == total) "Finish" else "Next", Modifier.weight(1f)) { if (leaving) onStep(step + 1) else leaving = true }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
