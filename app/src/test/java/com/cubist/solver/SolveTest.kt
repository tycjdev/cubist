package com.cubist.solver

import org.junit.Assert.*
import org.junit.Test

/** 300 random cubes in two halves, so they can run side by side. */
abstract class RandomCubes {
    @Test fun solvesRandomCubes() {
        Solver.solve(SOLVED)
        var longest = 0
        var total = 0
        var slowest = 0L
        repeat(150) {
            val cube = randomCube()
            assertNull(findProblem(cube))
            val t = System.nanoTime()
            val moves = Solver.solve(cube, 100)
            slowest = maxOf(slowest, (System.nanoTime() - t) / 1_000_000)
            assertArrayEquals(SOLVED, moves.fold(cube) { c, m -> applyMove(c, m) })
            longest = maxOf(longest, moves.size)
            total += moves.size
        }
        println("RESULT longest=$longest average=${total / 150.0} slowest=${slowest}ms")
        assertTrue("longest $longest", longest <= 23)
    }
}

class SolveTestA : RandomCubes()
class SolveTestB : RandomCubes()
