package com.cubist.solver

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val SIDE_NAMES = arrayOf("Top", "Right", "Front", "Bottom", "Left", "Back")

/** What should be on top while looking straight at each side. */
val TOP_OF = intArrayOf(B, U, U, F, U, U)

/** The flat cube: the top above the front, then left, front, right, back in a row, and the bottom below. */
private val NET = arrayOf(intArrayOf(-1, U, -1, -1), intArrayOf(L, F, R, B), intArrayOf(-1, D, -1, -1))

@Composable
fun EditScreen(cube: IntArray, scheme: IntArray, adjusted: Set<Int>, onChange: (IntArray) -> Unit, onClose: () -> Unit, onSolve: () -> Unit) {
    var side by rememberSaveable { mutableStateOf(adjusted.firstOrNull()?.div(9) ?: F) }
    var brush by rememberSaveable { mutableStateOf(scheme.indexOf(U)) }
    val marked = remember { adjusted }
    val problem = remember(cube) { findProblem(cube) }
    val counts = IntArray(6) { c -> cube.count { it == c } }
    val started = cube.count { it >= 0 } > 6

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().height(56.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            TextButton(onClose) { Text("Close", fontSize = 16.sp, color = Ink) }
            if (started) TextButton({ onChange(blankCube()) }) { Text("Clear all", fontSize = 16.sp, color = Ink) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text("Check the colors", style = Headline)
            Spacer(Modifier.height(4.dp))
            val message = when {
                problem == null && marked.isNotEmpty() -> "The scan needed a correction. Compare the ringed stickers with your cube."
                problem == null -> "This cube can be solved."
                problem == CubeProblem.INCOMPLETE -> "Pick a color, then tap the squares that have it. ${cube.count { it < 0 }} left to fill."
                problem == CubeProblem.COUNTS -> "Every color needs 9 stickers. " + (0 until 6).filter { counts[it] > 9 }
                    .joinToString(" ") { "There are ${counts[it]} ${COLOR_NAMES[scheme[it]]}." }
                problem == CubeProblem.PIECES -> "Two stickers on the same piece don't belong together. Compare each side with your cube."
                else -> "These colors can't be solved. Recheck each side. If they all match, a piece of the cube was twisted or put in wrong."
            }
            Text(message, style = Body.copy(color = if (problem == null || problem == CubeProblem.INCOMPLETE) Muted else Alert))
            Spacer(Modifier.height(16.dp))

            Column(Modifier.widthIn(max = 260.dp).fillMaxWidth().align(Alignment.CenterHorizontally), Arrangement.spacedBy(5.dp)) {
                for (row in NET) Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    for (f in row) Box(Modifier.weight(1f).aspectRatio(1f)) {
                        if (f >= 0) Face(
                            cube.colored(scheme), f, marked, 1.5.dp, 2.dp,
                            Modifier.clickable(onClickLabel = "Show ${SIDE_NAMES[f]}") { side = f }
                                .border(3.dp, if (f == side) PAINT[B] else Ink, RoundedCornerShape(6.dp)).padding(1.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(SIDE_NAMES[side], fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Ink, modifier = Modifier.align(Alignment.CenterHorizontally))
            Text("Look at the ${COLOR_NAMES[scheme[side]]} center with ${COLOR_NAMES[scheme[TOP_OF[side]]]} above it", style = Body.copy(fontSize = 14.sp), modifier = Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(8.dp))
            Face(
                cube.colored(scheme), side, marked, 4.dp, 8.dp,
                Modifier.widthIn(max = 216.dp).fillMaxWidth().aspectRatio(1f).align(Alignment.CenterHorizontally),
            ) { i -> onChange(cube.copyOf().also { it[i] = if (it[i] == brush) UNKNOWN else brush }) }
            Spacer(Modifier.height(12.dp))
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            for (c in intArrayOf(U, D, F, B, R, L).map { scheme.indexOf(it) }) Column(
                Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { brush = c }
                    .semantics { contentDescription = "${COLOR_NAMES[scheme[c]]}, ${counts[c]} of 9" + if (brush == c) ", selected" else "" },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(1f).border(3.dp, if (brush == c) Ink else Ground, RoundedCornerShape(12.dp))
                        .padding(6.dp).clip(RoundedCornerShape(7.dp)).background(PAINT[scheme[c]]),
                )
                Text("${counts[c]}/9", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (counts[c] > 9) Alert else Muted)
            }
        }
        Spacer(Modifier.height(12.dp))
        MainButton("Solve it", Modifier.fillMaxWidth(), enabled = problem == null, onClick = onSolve)
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun Face(
    cube: IntArray, f: Int, marked: Set<Int>, gap: Dp, corner: Dp, modifier: Modifier = Modifier, onTap: ((Int) -> Unit)? = null,
) = Column(
    modifier.clip(RoundedCornerShape(corner + gap)).background(Ink).padding(gap * 1.5f), Arrangement.spacedBy(gap),
) {
    for (r in 0 until 3) Row(Modifier.weight(1f), Arrangement.spacedBy(gap)) {
        for (c in 0 until 3) {
            val i = f * 9 + r * 3 + c
            val shape = RoundedCornerShape(corner)
            var m = Modifier.weight(1f).fillMaxSize().clip(shape).background(paint(cube[i]))
            if (i in marked && marked.size <= 2) m = m.border(gap, if (onPaint(cube[i]) == Ink) Ink else Ground, shape)
            if (onTap != null && i % 9 != 4) m = m.clickable { onTap(i) }
                .semantics { contentDescription = "Row ${r + 1}, column ${c + 1}: ${COLOR_NAMES.getOrElse(cube[i]) { "empty" }}" }
            Box(m)
        }
    }
}
