package com.cubist.solver

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

const val HOME_YAW = -32f
const val HOME_PITCH = 26f

private const val EYE = 11f
private val X = V3(1f, 0f, 0f)
private val Y = V3(0f, 1f, 0f)
private val LIGHT = V3(0.28f, 0.72f, 0.63f)
private val BODY = Color(0xFF14171F)

/**
 * The cube in perspective. [turn] runs from 0 to 1 while [move] is carried out. Angles are degrees:
 * a positive [pitch] shows the top, a negative [yaw] shows the right side. Values that animate are
 * read while drawing, so a frame costs no recomposition.
 */
@Composable
fun CubeView(
    facelets: IntArray,
    modifier: Modifier = Modifier,
    move: Int? = null,
    arrow: Boolean = false,
    turn: () -> Float = { 0f },
    yaw: () -> Float = { HOME_YAW },
    pitch: () -> Float = { HOME_PITCH },
) = Canvas(modifier) { drawCube(facelets, move, turn(), yaw(), pitch(), arrow) }

private fun DrawScope.drawCube(facelets: IntArray, move: Int?, turn: Float, yaw: Float, pitch: Float, arrow: Boolean) {
    val ry = Math.toRadians(yaw.toDouble()).toFloat()
    val rx = Math.toRadians(pitch.toDouble()).toFloat()
    val focal = size.minDimension / 2 * 4.1f
    val eye = V3(0f, 0f, EYE)
    fun view(p: V3) = p.rotate(Y, ry).rotate(X, rx)
    fun flat(v: V3) = Offset(center.x + v.x * focal / (EYE - v.z), center.y - v.y * focal / (EYE - v.z))

    val axis = move?.let { NORMAL[it / 3] }
    val angle = if (move == null) 0f else turnAngle(move) * turn

    /** A rounded rectangle lying on a side of the cube. */
    fun tile(c: V3, right: V3, down: V3, normal: V3, w: Float, h: Float, radius: Float, color: Color, spin: Boolean) {
        fun place(p: V3) = view(if (spin) p.rotate(axis!!, angle) else p)
        val n = place(normal)
        if ((n dot (eye - place(c))) <= 0f) return
        val corners = listOf(-w to -h, w to -h, w to h, -w to h)
        val path = Path()
        for (i in 0 until 4) {
            val (x, y) = corners[i]
            val (px, py) = corners[(i + 3) % 4]
            val (qx, qy) = corners[(i + 1) % 4]
            fun at(a: Float, b: Float) = flat(place(c + right * a + down * b))
            val from = at(x + sign(px - x) * radius, y + sign(py - y) * radius)
            val tip = at(x, y)
            val to = at(x + sign(qx - x) * radius, y + sign(qy - y) * radius)
            if (i == 0) path.moveTo(from.x, from.y) else path.lineTo(from.x, from.y)
            path.quadraticTo(tip.x, tip.y, to.x, to.y)
        }
        path.close()
        drawPath(path, lerp(Color.Black, color, 0.88f + 0.12f * (n dot LIGHT).coerceIn(0f, 1f)))
    }

    /** One block of cubies. Each block is convex, so hiding faces that look away is enough. */
    fun block(layer: Boolean) {
        val mid = if (axis == null) 0f else if (layer) 1f else -0.5f
        val half = if (axis == null) 1.5f else if (layer) 0.5f else 1f
        val middle = (axis ?: X) * mid
        fun reach(d: V3) = if (axis != null && abs(d dot axis) > 0.5f) half else 1.5f
        for (f in 0 until 6) tile(
            middle + NORMAL[f] * reach(NORMAL[f]), RIGHTWARD[f], DOWNWARD[f], NORMAL[f],
            reach(RIGHTWARD[f]), reach(DOWNWARD[f]), 0.04f, BODY, layer,
        )
        for (i in 0 until 54) {
            val cubie = cubieOf(i)
            if (axis != null && ((cubie dot axis) > 0.5f) != layer) continue
            val f = i / 9
            tile(cubie + NORMAL[f] * 0.5f, RIGHTWARD[f], DOWNWARD[f], NORMAL[f], 0.44f, 0.44f, 0.11f, paint(facelets[i]), layer)
        }
    }

    if (axis == null) { block(false); return }
    val layerInFront = (view(axis) dot eye) > 0.5f
    block(!layerInFront)
    block(layerInFront)

    if (arrow) {
        val n = view(axis)
        val side = eye - n * (n dot eye)
        val u = side * (1f / sqrt(side dot side))
        val w = n cross u
        val spin = sign(turnAngle(move))
        val span = if (move % 3 == 1) 2.5f else 1.5f
        val pts = (0..28).map { k ->
            val a = spin * span * (k / 28f - 0.5f)
            flat(n + (u * cos(a) + w * sin(a)) * 2.1f)
        }
        val line = Path().apply { moveTo(pts[0].x, pts[0].y); for (k in 1..26) lineTo(pts[k].x, pts[k].y) }
        val unit = size.minDimension / 100
        val tip = pts[28]
        val back = pts[28] - pts[24]
        val len = hypot(back.x, back.y).coerceAtLeast(0.01f)
        val dir = Offset(back.x / len, back.y / len)
        val across = Offset(-dir.y, dir.x)
        val root = tip - dir * (unit * 4f)
        val head = Path().apply {
            val a = root + across * (unit * 4.4f)
            val b = root - across * (unit * 4.4f)
            val t = tip + dir * (unit * 3f)
            moveTo(a.x, a.y); lineTo(t.x, t.y); lineTo(b.x, b.y); close()
        }
        drawPath(line, Color.White, style = Stroke(unit * 5f, cap = StrokeCap.Round))
        drawPath(head, Color.White, style = Stroke(unit * 2.6f, join = StrokeJoin.Round))
        drawPath(line, BODY, style = Stroke(unit * 2.6f, cap = StrokeCap.Round))
        drawPath(head, BODY)
    }
}
