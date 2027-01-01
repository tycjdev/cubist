package com.cubist.solver

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Thread { Solver.solve(SOLVED) }.start() // builds the tables while the home screen shows
        setContent {
            AppTheme {
                var screen by rememberSaveable { mutableStateOf("home") }
                var cube by rememberSaveable { mutableStateOf(SOLVED) }
                var scheme by rememberSaveable { mutableStateOf(STANDARD) }
                var adjusted by rememberSaveable { mutableStateOf(IntArray(0)) }
                var moves by rememberSaveable { mutableStateOf<IntArray?>(null) }
                var step by rememberSaveable { mutableStateOf(0) }

                fun solve(f: IntArray) { cube = f; moves = null; step = 0; screen = "solve" }

                LaunchedEffect(screen) {
                    val clear = android.graphics.Color.TRANSPARENT
                    val bar = if (screen == "scan") SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
                    enableEdgeToEdge(bar, bar)
                }
                LaunchedEffect(screen, cube) {
                    if (screen == "solve" && moves == null) moves = withContext(Dispatchers.Default) { Solver.solve(cube) }
                }
                BackHandler(screen != "home") { screen = "home" }

                Box(Modifier.fillMaxSize().background(Ground)) {
                    when (screen) {
                        "scan" -> ScanScreen(
                            onDone = { r ->
                                scheme = r.scheme
                                if (r.problem == null && r.adjusted.isEmpty()) solve(r.facelets)
                                else { cube = r.facelets; adjusted = r.adjusted.toIntArray(); screen = "edit" }
                            },
                            onByHand = { cube = blankCube(); scheme = STANDARD; adjusted = IntArray(0); screen = "edit" },
                            onClose = { screen = "home" },
                        )
                        "edit" -> EditScreen(cube, scheme, adjusted.toSet(), { cube = it }, { screen = "home" }, { solve(cube) })
                        "solve" -> SolveScreen(
                            cube, scheme, moves, step, { step = it },
                            onEdit = { adjusted = IntArray(0); screen = "edit" },
                            onScan = { screen = "scan" },
                            onClose = { screen = "home" },
                        )
                        else -> HomeScreen(
                            onScan = { screen = "scan" },
                            onByHand = { cube = blankCube(); scheme = STANDARD; adjusted = IntArray(0); screen = "edit" },
                            onRandom = { scheme = STANDARD; solve(randomCube()) },
                        )
                    }
                }
            }
        }
    }
}

private val STANDARD get() = IntArray(6) { it }

fun blankCube() = IntArray(54) { if (it % 9 == 4) it / 9 else UNKNOWN }

@Composable
private fun HomeScreen(onScan: () -> Unit, onByHand: () -> Unit, onRandom: () -> Unit) {
    val cube = remember { randomCube() }
    val spin = rememberInfiniteTransition(label = "spin")
    val yaw by spin.animateFloat(HOME_YAW, HOME_YAW - 360f, infiniteRepeatable(tween(24000, easing = LinearEasing)), label = "yaw")
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), Arrangement.Bottom) {
        CubeView(cube, Modifier.fillMaxWidth().weight(1f).padding(12.dp), yaw = { yaw })
        Spacer(Modifier.height(20.dp))
        Text("Cubist", style = Headline.copy(fontSize = 44.sp, lineHeight = 48.sp))
        Spacer(Modifier.height(6.dp))
        Text("Show your cube to the camera, then follow along, one turn at a time.", style = Body.copy(fontSize = 18.sp, lineHeight = 26.sp))
        Spacer(Modifier.height(28.dp))
        MainButton("Scan my cube", Modifier.fillMaxWidth(), onClick = onScan)
        Spacer(Modifier.height(10.dp))
        SideButton("Enter colors by hand", Modifier.fillMaxWidth(), onClick = onByHand)
        Spacer(Modifier.height(10.dp))
        SideButton("Try a random cube", Modifier.fillMaxWidth(), onClick = onRandom)
    }
}
