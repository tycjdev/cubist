package com.cubist.solver

import kotlin.math.cos
import kotlin.math.sin

/** x points right, y up, z towards the viewer. Cubies sit at -1, 0 and 1 on each axis. */
data class V3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: V3) = V3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: V3) = V3(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Float) = V3(x * k, y * k, z * k)
    infix fun dot(o: V3) = x * o.x + y * o.y + z * o.z
    infix fun cross(o: V3) = V3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)

    /** Rotates around a unit [axis], counterclockwise when the axis points at you. */
    fun rotate(axis: V3, a: Float): V3 {
        val c = cos(a)
        val s = sin(a)
        return this * c + (axis cross this) * s + axis * ((axis dot this) * (1 - c))
    }
}

val NORMAL = arrayOf(V3(0f, 1f, 0f), V3(1f, 0f, 0f), V3(0f, 0f, 1f), V3(0f, -1f, 0f), V3(-1f, 0f, 0f), V3(0f, 0f, -1f))

/** Directions in which columns and rows grow, seen from outside each face. */
val RIGHTWARD = arrayOf(V3(1f, 0f, 0f), V3(0f, 0f, -1f), V3(1f, 0f, 0f), V3(1f, 0f, 0f), V3(0f, 0f, 1f), V3(-1f, 0f, 0f))
val DOWNWARD = arrayOf(V3(0f, 0f, 1f), V3(0f, -1f, 0f), V3(0f, -1f, 0f), V3(0f, 0f, -1f), V3(0f, -1f, 0f), V3(0f, -1f, 0f))

/** Centre of the cubie that carries sticker [i]. */
fun cubieOf(i: Int): V3 {
    val f = i / 9
    return NORMAL[f] + RIGHTWARD[f] * (i % 3 - 1f) + DOWNWARD[f] * (i % 9 / 3 - 1f)
}

/** Angle that [move] turns its layer around the face normal. Clockwise from outside is negative. */
fun turnAngle(move: Int): Float = (Math.PI / 2).toFloat() * when (move % 3) { 0 -> -1f; 1 -> -2f; else -> 1f }
