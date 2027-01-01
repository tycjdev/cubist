package com.cubist.solver

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.roundToInt
import kotlin.random.Random

class ColorTest {
    /** Sticker colours seen through a tinted light, with each side lit differently, plus noise and a shadow gradient. */
    private fun photograph(cube: IntArray, rnd: Random, tint: DoubleArray, noise: Int, hold: IntArray): IntArray {
        val paint = intArrayOf(0xE6E6E6, 0xB71C2B, 0x0F9D58, 0xF2D016, 0xF0641E, 0x1450B0)
        val light = DoubleArray(6) { 0.6 + rnd.nextDouble() * 0.4 }
        return IntArray(54) { i ->
            val k = light[i / 9] * (0.88 + 0.12 * (i % 3) / 2)
            var out = 0
            for (c in 0 until 3) {
                val v = (paint[hold[cube[i]]] shr (16 - 8 * c)) and 255
                out = out shl 8 or (v * k * tint[c] + rnd.nextInt(-noise, noise + 1)).roundToInt().coerceIn(0, 255)
            }
            out
        }
    }

    @Test fun readsColoursInDifferentLight() {
        val rnd = Random(7)
        val lights = listOf(doubleArrayOf(1.0, 1.0, 1.0), doubleArrayOf(1.0, 0.85, 0.6), doubleArrayOf(0.8, 0.95, 1.0))
        for (tint in lights) {
            var right = 0
            repeat(200) {
                val cube = randomCube()
                val hold = ColorSorter.HOLDS.random(rnd)
                val seen = photograph(cube, rnd, tint, 10, hold)
                val read = ColorSorter.read(seen)
                if (read.facelets.contentEquals(cube) && read.scheme.contentEquals(hold)) right++
                else println("RESULT miss ${read.problem} adjusted=${read.adjusted.size} " + (0 until 54).filter { read.facelets[it] != cube[it] }
                    .joinToString { "${"URFDLB"[cube[it]]}>${"URFDLB"[read.facelets[it]]} ${Integer.toHexString(seen[it])}" })
            }
            println("RESULT light ${tint.toList()} $right/200")
            assertTrue("$right of 200", right >= 196)
        }
    }

    @Test fun fixesASideHeldTheWrongWay() {
        val rnd = Random(3)
        var right = 0
        repeat(100) {
            val cube = randomCube()
            val seen = photograph(cube, rnd, doubleArrayOf(1.0, 1.0, 1.0), 6, ColorSorter.HOLDS.random(rnd))
            val face = rnd.nextInt(6)
            val side = seen.copyOfRange(face * 9, face * 9 + 9)
            for (i in 0 until 9) seen[face * 9 + i] = side[(2 - i % 3) * 3 + i / 3]
            if (ColorSorter.read(seen).facelets.contentEquals(cube)) right++
        }
        println("RESULT rotated side $right/100")
        assertTrue("$right of 100", right >= 95)
    }

    @Test fun thereAre24WaysToHoldACube() {
        assertEquals(24, ColorSorter.HOLDS.map { it.toList() }.toSet().size)
        assertTrue(ColorSorter.HOLDS.any { it.contentEquals(IntArray(6) { c -> c }) })
    }

    @Test fun turningLeftInsteadOfRightStillWorks() {
        val rnd = Random(5)
        var right = 0
        repeat(100) {
            val cube = randomCube()
            val hold = ColorSorter.HOLDS.random(rnd)
            val seen = photograph(cube, rnd, doubleArrayOf(1.0, 0.9, 0.75), 6, hold)
            val mixed = IntArray(54) { i -> seen[when (i / 9) { R -> i + 27; L -> i - 27; else -> i }] }
            val read = ColorSorter.read(mixed)
            if (read.facelets.contentEquals(cube) && read.scheme.contentEquals(hold)) right++
        }
        println("RESULT turned left $right/100")
        assertTrue("$right of 100", right >= 98)
    }
}
