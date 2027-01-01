package com.cubist.solver

import kotlin.math.cbrt
import kotlin.math.pow

/**
 * Turns measured sticker colours (0xRRGGBB) into faces. Nothing here relies on fixed colour
 * thresholds: every sticker is compared with the six centres of the same cube in the same light.
 */
object ColorSorter {
    /** What each colour tends to look like on camera. Only used until the real centre is scanned. */
    val TYPICAL = intArrayOf(0xD4D8DC, 0xB41E2A, 0x1E9650, 0xD8D23C, 0xEB6E23, 0x1E55B4)

    fun lab(rgb: Int): DoubleArray {
        fun lin(v: Int): Double { val c = v / 255.0; return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4) }
        val r = lin(rgb shr 16 and 255)
        val g = lin(rgb shr 8 and 255)
        val b = lin(rgb and 255)
        fun f(t: Double) = if (t > 0.008856) cbrt(t) else 7.787 * t + 16.0 / 116
        val x = f((0.4124 * r + 0.3576 * g + 0.1805 * b) / 0.95047)
        val y = f(0.2126 * r + 0.7152 * g + 0.0722 * b)
        val z = f((0.0193 * r + 0.1192 * g + 0.9505 * b) / 1.08883)
        return doubleArrayOf(116 * y - 16, 500 * (x - y), 200 * (y - z))
    }

    /** Shade moves with the angle to the light, so colours are compared as if equally lit. */
    private fun feature(rgb: Int): DoubleArray {
        val ch = IntArray(3) { rgb shr (16 - 8 * it) and 255 }
        val top = ch.max().coerceAtLeast(25)
        val even = lab(ch.fold(0) { out, v -> out shl 8 or v * 230 / top })
        return doubleArrayOf(even[0] * 0.4, even[1], even[2], lab(rgb)[0] * 0.1)
    }

    private fun cost(a: DoubleArray, b: DoubleArray): Double {
        var sum = 0.0
        for (i in a.indices) sum += (a[i] - b[i]) * (a[i] - b[i])
        return sum
    }

    fun distance(a: Int, b: Int) = kotlin.math.sqrt(cost(feature(a), feature(b)))

    /** Best guess for a single sticker. [seen] holds real centres found so far, by colour. */
    fun guess(rgb: Int, seen: Map<Int, Int>): Int {
        val white = seen[U]
        val c = feature(untint(rgb, white))
        return (0 until 6).minBy { f -> cost(c, feature(seen[f]?.let { untint(it, white) } ?: TYPICAL[f])) }
    }

    private fun paleness(rgb: Int): Double {
        val ch = IntArray(3) { rgb shr (16 - 8 * it) and 255 }
        return ch.min() / ch.max().coerceAtLeast(1).toDouble()
    }

    /** The sticker that is most likely white, which shows how the light tints everything. */
    fun whitest(rgb: List<Int>): Int? = rgb.maxByOrNull(::paleness)?.takeIf { paleness(it) >= 0.5 }

    /** Names some centres, never using a colour twice. */
    fun nameCentres(centres: List<Int>, white: Int?): IntArray {
        val costs = centres.map { c -> val x = feature(untint(c, white)); DoubleArray(6) { cost(x, feature(TYPICAL[it])) } }
        var best = IntArray(centres.size)
        var bestCost = Double.MAX_VALUE
        val now = IntArray(centres.size)
        fun go(i: Int, used: Int, sum: Double) {
            if (sum >= bestCost) return
            if (i == now.size) { best = now.copyOf(); bestCost = sum; return }
            for (c in 0 until 6) if (used shr c and 1 == 0) { now[i] = c; go(i + 1, used or (1 shl c), sum + costs[i][c]) }
        }
        go(0, 0, 0.0)
        return best
    }

    /** The 24 ways to hold a standard cube, as the colour found at each position. */
    val HOLDS: List<IntArray> = buildList {
        for (front in 0 until 6) for (top in 0 until 6) {
            if (front % 3 == top % 3) continue
            val right = NORMAL[top] cross NORMAL[front]
            val r = NORMAL.indices.first { (NORMAL[it] dot right) > 0.5f }
            add(intArrayOf(top, r, front, (top + 3) % 6, (r + 3) % 6, (front + 3) % 6))
        }
    }

    /** Colour of each position. Prefers a way a standard cube can be held, unless the colours clearly disagree. */
    private fun schemeOf(centres: List<Int>, white: Int?): IntArray {
        val costs = centres.map { c -> val x = feature(untint(c, white)); DoubleArray(6) { cost(x, feature(TYPICAL[it])) } }
        fun total(s: IntArray) = s.indices.sumOf { costs[it][s[it]] }
        val free = nameCentres(centres, white)
        val held = HOLDS.minBy(::total)
        return if (total(held) <= total(free) + 2500) held else free
    }

    /** [facelets] are positions; [scheme] gives the colour that belongs to each position. */
    class Result(val facelets: IntArray, val scheme: IntArray, val adjusted: Set<Int>, val problem: CubeProblem?)

    /** Removes the tint of the light, judged by a white sticker. */
    private fun untint(rgb: Int, white: Int?): Int {
        if (white == null) return rgb
        val w = IntArray(3) { white shr (16 - 8 * it) and 255 }
        val top = w.max()
        if (top < 60 || w.min() * 2 < top) return rgb // not a white centre after all
        return (0 until 3).fold(0) { out, k ->
            out shl 8 or ((rgb shr (16 - 8 * k) and 255) * top / w[k]).coerceAtMost(255)
        }
    }

    /** Labels all 54 stickers and, when the outcome is impossible, looks for the likeliest slip. */
    fun read(rgb: IntArray): Result {
        val first = sort(rgb)
        if (first.problem == null && first.adjusted.isEmpty()) return first
        // Turned left instead of right: the two sides simply trade places.
        val swapped = IntArray(54) { rgb[when (it / 9) { R -> it + 27; L -> it - 27; else -> it }] }
        val second = sort(swapped)
        return if (second.problem == null && second.adjusted.isEmpty()) second else first
    }

    private fun sort(rgb: IntArray): Result {
        val middles = List(6) { rgb[it * 9 + 4] }
        val white = whitest(middles)
        val scheme = schemeOf(middles, white)
        val labs = Array(54) { feature(untint(rgb[it], white)) }
        val refs = Array(6) { labs[it * 9 + 4] }
        var out = assign(labs, refs)
        repeat(3) {
            for (c in 0 until 6) {
                val own = (0 until 54).filter { out[it] == c }
                refs[c] = DoubleArray(4) { k -> own.map { i -> labs[i][k] }.sorted().let { v -> (v[3] + v[4] + v[5]) / 3 } }
            }
            out = assign(labs, refs)
        }
        val problem = findProblem(out) ?: return Result(out, scheme, emptySet(), null)

        // A side held the wrong way round. Few turned sides are likelier than many.
        rotationFix(out, scheme, 2)?.let { return it }

        // Two stickers mixed up, typically red and orange.
        var best: IntArray? = null
        var bestCost = Double.MAX_VALUE
        var pair = emptySet<Int>()
        for (i in 0 until 54) for (j in 0 until i) {
            if (i % 9 == 4 || j % 9 == 4 || out[i] == out[j]) continue
            val extra = cost(labs[i], refs[out[j]]) + cost(labs[j], refs[out[i]]) -
                cost(labs[i], refs[out[i]]) - cost(labs[j], refs[out[j]])
            if (extra >= bestCost) continue
            val t = out.copyOf()
            t[i] = out[j]
            t[j] = out[i]
            if (findProblem(t) == null) { best = t; bestCost = extra; pair = setOf(i, j) }
        }
        best?.let { return Result(it, scheme, pair, null) }
        return rotationFix(out, scheme, 6) ?: Result(out, scheme, emptySet(), problem)
    }

    /** Only trusts a correction when it is the single one with that few turned sides. */
    private fun rotationFix(f: IntArray, scheme: IntArray, maxTurned: Int): Result? {
        val turned = Array(6) { face -> Array(4) { k -> var v = f.copyOfRange(face * 9, face * 9 + 9); repeat(k) { v = quarter(v) }; v } }
        var found: Result? = null
        var fewest = maxTurned + 1
        var tie = false
        for (code in 1 until 4096) {
            val n = (0 until 6).count { (code shr (2 * it)) and 3 != 0 }
            if (n > fewest || n > maxTurned) continue
            val t = IntArray(54)
            for (face in 0 until 6) turned[face][(code shr (2 * face)) and 3].copyInto(t, face * 9)
            if (findProblem(t) != null) continue
            // Turning a side that looks the same both ways is not a different answer.
            if (found != null && n == fewest) { if (!t.contentEquals(found.facelets)) tie = true; continue }
            fewest = n
            tie = false
            found = Result(t, scheme, (0 until 54).filter { it % 9 != 4 && (code shr (2 * (it / 9))) and 3 != 0 }.toSet(), null)
        }
        return if (tie) null else found
    }

    private fun quarter(v: IntArray) = IntArray(9) { v[(2 - it % 3) * 3 + it / 3] }

    /** Cheapest labelling with exactly nine stickers per colour and the centres fixed (Hungarian method). */
    private fun assign(labs: Array<DoubleArray>, refs: Array<DoubleArray>): IntArray {
        val items = (0 until 54).filter { it % 9 != 4 }
        val n = items.size
        val costs = Array(n) { i -> DoubleArray(6) { cost(labs[items[i]], refs[it]) } }
        val u = DoubleArray(n + 1)
        val v = DoubleArray(n + 1)
        val match = IntArray(n + 1)
        val way = IntArray(n + 1)
        for (i in 1..n) {
            match[0] = i
            var j0 = 0
            val min = DoubleArray(n + 1) { Double.MAX_VALUE }
            val used = BooleanArray(n + 1)
            do {
                used[j0] = true
                val i0 = match[j0]
                var delta = Double.MAX_VALUE
                var j1 = 0
                for (j in 1..n) if (!used[j]) {
                    val c = costs[i0 - 1][(j - 1) / 8] - u[i0] - v[j]
                    if (c < min[j]) { min[j] = c; way[j] = j0 }
                    if (min[j] < delta) { delta = min[j]; j1 = j }
                }
                for (j in 0..n) if (used[j]) { u[match[j]] += delta; v[j] -= delta } else min[j] -= delta
                j0 = j1
            } while (match[j0] != 0)
            do { val j1 = way[j0]; match[j0] = match[j1]; j0 = j1 } while (j0 != 0)
        }
        val out = IntArray(54) { it / 9 }
        for (j in 1..n) out[items[match[j] - 1]] = (j - 1) / 8
        return out
    }
}
