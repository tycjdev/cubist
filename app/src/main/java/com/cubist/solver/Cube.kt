package com.cubist.solver

/** Face indices, used for both positions and colours. Facelet index = face * 9 + row * 3 + column. */
const val U = 0
const val R = 1
const val F = 2
const val D = 3
const val L = 4
const val B = 5

const val UNKNOWN = -1

/** A move is face * 3 + (turns - 1), turns being clockwise quarter turns: 1, 2 or 3. */
val MOVE_NAMES = Array(18) { "URFDLB"[it / 3].toString() + arrayOf("", "2", "'")[it % 3] }

private val CORNER_FACELETS = arrayOf(
    intArrayOf(8, 9, 20), intArrayOf(6, 18, 38), intArrayOf(0, 36, 47), intArrayOf(2, 45, 11),
    intArrayOf(29, 26, 15), intArrayOf(27, 44, 24), intArrayOf(33, 53, 42), intArrayOf(35, 17, 51),
)
private val EDGE_FACELETS = arrayOf(
    intArrayOf(5, 10), intArrayOf(7, 19), intArrayOf(3, 37), intArrayOf(1, 46),
    intArrayOf(32, 16), intArrayOf(28, 25), intArrayOf(30, 43), intArrayOf(34, 52),
    intArrayOf(23, 12), intArrayOf(21, 41), intArrayOf(50, 39), intArrayOf(48, 14),
)

class CubieCube(
    val cp: IntArray = IntArray(8) { it },
    val co: IntArray = IntArray(8),
    val ep: IntArray = IntArray(12) { it },
    val eo: IntArray = IntArray(12),
) {
    /** This cube, then the permutation [b] applied to it. */
    operator fun times(b: CubieCube) = CubieCube(
        IntArray(8) { cp[b.cp[it]] },
        IntArray(8) { (co[b.cp[it]] + b.co[it]) % 3 },
        IntArray(12) { ep[b.ep[it]] },
        IntArray(12) { (eo[b.ep[it]] + b.eo[it]) % 2 },
    )

    fun move(m: Int) = this * MOVES[m]

    fun toFacelets(): IntArray {
        val f = IntArray(54) { it / 9 }
        for (i in 0 until 8) for (n in 0 until 3)
            f[CORNER_FACELETS[i][(n + co[i]) % 3]] = CORNER_FACELETS[cp[i]][n] / 9
        for (i in 0 until 12) for (n in 0 until 2)
            f[EDGE_FACELETS[i][(n + eo[i]) % 2]] = EDGE_FACELETS[ep[i]][n] / 9
        return f
    }

    companion object {
        private val BASIC = arrayOf(
            CubieCube(intArrayOf(3, 0, 1, 2, 4, 5, 6, 7), IntArray(8), intArrayOf(3, 0, 1, 2, 4, 5, 6, 7, 8, 9, 10, 11), IntArray(12)),
            CubieCube(intArrayOf(4, 1, 2, 0, 7, 5, 6, 3), intArrayOf(2, 0, 0, 1, 1, 0, 0, 2), intArrayOf(8, 1, 2, 3, 11, 5, 6, 7, 4, 9, 10, 0), IntArray(12)),
            CubieCube(intArrayOf(1, 5, 2, 3, 0, 4, 6, 7), intArrayOf(1, 2, 0, 0, 2, 1, 0, 0), intArrayOf(0, 9, 2, 3, 4, 8, 6, 7, 1, 5, 10, 11), intArrayOf(0, 1, 0, 0, 0, 1, 0, 0, 1, 1, 0, 0)),
            CubieCube(intArrayOf(0, 1, 2, 3, 5, 6, 7, 4), IntArray(8), intArrayOf(0, 1, 2, 3, 5, 6, 7, 4, 8, 9, 10, 11), IntArray(12)),
            CubieCube(intArrayOf(0, 2, 6, 3, 4, 1, 5, 7), intArrayOf(0, 1, 2, 0, 0, 2, 1, 0), intArrayOf(0, 1, 10, 3, 4, 5, 9, 7, 8, 2, 6, 11), IntArray(12)),
            CubieCube(intArrayOf(0, 1, 3, 7, 4, 5, 2, 6), intArrayOf(0, 0, 1, 2, 0, 0, 2, 1), intArrayOf(0, 1, 2, 11, 4, 5, 6, 10, 8, 9, 3, 7), intArrayOf(0, 0, 0, 1, 0, 0, 0, 1, 0, 0, 1, 1)),
        )
        val MOVES = Array(18) { m ->
            var c = BASIC[m / 3]
            repeat(m % 3) { c = c * BASIC[m / 3] }
            c
        }

        /** Returns null when a piece that does not exist shows up. */
        fun fromFacelets(f: IntArray): CubieCube? {
            val c = CubieCube(IntArray(8) { -1 }, IntArray(8), IntArray(12) { -1 }, IntArray(12))
            for (i in 0 until 8) {
                val s = CORNER_FACELETS[i]
                for (j in 0 until 8) for (o in 0 until 3)
                    if ((0 until 3).all { f[s[(it + o) % 3]] == CORNER_FACELETS[j][it] / 9 }) { c.cp[i] = j; c.co[i] = o }
                if (c.cp[i] < 0) return null
            }
            for (i in 0 until 12) {
                val a = f[EDGE_FACELETS[i][0]]
                val b = f[EDGE_FACELETS[i][1]]
                for (j in 0 until 12) {
                    val x = EDGE_FACELETS[j][0] / 9
                    val y = EDGE_FACELETS[j][1] / 9
                    if (a == x && b == y) { c.ep[i] = j; c.eo[i] = 0 }
                    if (a == y && b == x) { c.ep[i] = j; c.eo[i] = 1 }
                }
                if (c.ep[i] < 0) return null
            }
            return c
        }
    }
}

enum class CubeProblem { INCOMPLETE, COUNTS, PIECES, TWISTED }

/** Null when the stickers form a cube that can really be solved. */
fun findProblem(f: IntArray): CubeProblem? {
    if (f.any { it !in 0..5 }) return CubeProblem.INCOMPLETE
    val n = IntArray(6)
    for (x in f) n[x]++
    if (n.any { it != 9 }) return CubeProblem.COUNTS
    val c = CubieCube.fromFacelets(f) ?: return CubeProblem.PIECES
    if (c.cp.toSet().size != 8 || c.ep.toSet().size != 12) return CubeProblem.PIECES
    if (c.co.sum() % 3 != 0 || c.eo.sum() % 2 != 0 || parity(c.cp) != parity(c.ep)) return CubeProblem.TWISTED
    return null
}

private fun parity(p: IntArray): Int {
    var n = 0
    for (i in p.indices) for (j in 0 until i) if (p[j] > p[i]) n++
    return n % 2
}

val SOLVED: IntArray get() = IntArray(54) { it / 9 }

fun applyMove(f: IntArray, m: Int): IntArray = CubieCube.fromFacelets(f)!!.move(m).toFacelets()

fun randomCube(): IntArray {
    var c = CubieCube()
    var last = -1
    repeat(30) {
        var m: Int
        do m = (0 until 18).random() while (m / 3 == last)
        last = m / 3
        c = c.move(m)
    }
    return c.toFacelets()
}
