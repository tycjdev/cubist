package com.cubist.solver

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.roundToInt

class CubeTest {
    private fun V3.key() = Triple(x.roundToInt(), y.roundToInt(), z.roundToInt())

    /** The drawn cube and the solver must agree on what every move does. */
    @Test fun geometryMatchesMoves() {
        val start = randomCube()
        for (m in 0 until 18) {
            val n = NORMAL[m / 3]
            val out = start.copyOf()
            for (i in 0 until 54) {
                if ((cubieOf(i) dot n) < 0.5f) continue
                val p = cubieOf(i).rotate(n, turnAngle(m)).key()
                val q = NORMAL[i / 9].rotate(n, turnAngle(m)).key()
                val j = (0 until 54).single { cubieOf(it).key() == p && NORMAL[it / 9].key() == q }
                out[j] = start[i]
            }
            assertArrayEquals(MOVE_NAMES[m], out, applyMove(start, m))
        }
    }

    @Test fun easyCubesGetShortAnswers() {
        assertEquals(0, Solver.solve(SOLVED).size)
        for (m in 0 until 18) assertEquals(1, Solver.solve(applyMove(SOLVED, m)).size)
        assertTrue(Solver.solve(listOf(0, 3, 7).fold(SOLVED) { c, m -> applyMove(c, m) }).size <= 3)
    }

    @Test fun rejectsImpossibleCubes() {
        val corner = SOLVED.also { it[8] = R; it[9] = F; it[20] = U }
        assertEquals(CubeProblem.TWISTED, findProblem(corner))
        val edge = SOLVED.also { it[7] = F; it[19] = U }
        assertEquals(CubeProblem.TWISTED, findProblem(edge))
        assertEquals(CubeProblem.COUNTS, findProblem(SOLVED.also { it[0] = F }))
        assertEquals(CubeProblem.INCOMPLETE, findProblem(SOLVED.also { it[0] = UNKNOWN }))
        assertEquals(CubeProblem.PIECES, findProblem(SOLVED.also { it[0] = D; it[27] = U }))
    }
}
