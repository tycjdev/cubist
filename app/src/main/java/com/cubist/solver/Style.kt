package com.cubist.solver

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Ground = Color(0xFFDDE4EC)
val Panel = Color(0xFFF3F6FA)
val Ink = Color(0xFF14171F)
val Muted = Color(0xFF4D5869)
val Alert = Color(0xFFA81C27)
val Blank = Color(0xFF8D97A5)

/** Sticker colours by face: white, red, green, yellow, orange, blue. */
val PAINT = arrayOf(
    Color(0xFFF7F8FA), Color(0xFFC8202F), Color(0xFF0E9F5B), Color(0xFFFFD21F), Color(0xFFFF7A1A), Color(0xFF1559C7),
)
val COLOR_NAMES = arrayOf("white", "red", "green", "yellow", "orange", "blue")

/** Swaps positions for the colours that belong to them. */
fun IntArray.colored(scheme: IntArray) = IntArray(size) { if (this[it] in 0..5) scheme[this[it]] else UNKNOWN }

fun paint(c: Int) = if (c in 0..5) PAINT[c] else Blank
fun onPaint(c: Int) = if (c == U || c == D || c == L) Ink else Color.White

val Headline = TextStyle(fontSize = 26.sp, lineHeight = 31.sp, fontWeight = FontWeight.Bold, color = Ink)
val Body = TextStyle(fontSize = 16.sp, lineHeight = 23.sp, color = Muted)

@Composable
fun AppTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = lightColorScheme(primary = Ink, onPrimary = Color.White, background = Ground, surface = Ground, onSurface = Ink),
    content = content,
)

private val ButtonShape = RoundedCornerShape(14.dp)
private val ButtonPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp)

@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) =
    Button(onClick, modifier.heightIn(min = 56.dp), enabled, ButtonShape, contentPadding = ButtonPadding) {
        Text(text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    }

@Composable
fun SideButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, tint: Color = Ink, onClick: () -> Unit) =
    OutlinedButton(
        onClick, modifier.heightIn(min = 56.dp), enabled, ButtonShape,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = tint),
        border = BorderStroke(1.5.dp, tint.copy(alpha = if (enabled) 0.45f else 0.15f)), contentPadding = ButtonPadding,
    ) { Text(text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
