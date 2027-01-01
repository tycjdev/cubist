package com.cubist.solver

/**
 * Kociemba's two-phase algorithm. Phase 1 brings the cube into the group reachable with
 * U, D, R2, L2, F2, B2; phase 2 finishes inside that group. The tables are built once.
 */
object Solver {
    private const val N_TWIST = 2187
    private const val N_FLIP = 2048
    private const val N_SLICE = 495
    private const val N_PERM = 40320
    private val PHASE2 = intArrayOf(0, 1, 2, 9, 10, 11, 4, 7, 13, 16)

    private val sliceRank = IntArray(4096) { -1 }
    private val sliceMask = IntArray(N_SLICE)
    private val perm4 = ArrayList<IntArray>()
    private val twistMove: Array<IntArray>
    private val flipMove: Array<IntArray>
    private val sliceMove: Array<IntArray>
    private val cornerMove: Array<IntArray>
    private val edgeMove: Array<IntArray>
    private val slicePermMove: Array<IntArray>
    private val pruneTwist: ByteArray
    private val pruneFlip: ByteArray
    private val pruneCorner: ByteArray
    private val pruneEdge: ByteArray
    private val goalSlice: Int

    init {
        var r = 0
        for (m in 0 until 4096) if (Integer.bitCount(m) == 4) { sliceRank[m] = r; sliceMask[r++] = m }
        goalSlice = sliceRank[0xF00]
        for (i in 0 until 24) perm4 += unrank(i, 4)

        twistMove = Array(N_TWIST) { t ->
            val co = IntArray(8)
            var x = t
            for (i in 6 downTo 0) { co[i] = x % 3; x /= 3 }
            co[7] = (15 - co.sum()) % 3
            IntArray(18) { m -> val b = CubieCube.MOVES[m]; twist(IntArray(8) { (co[b.cp[it]] + b.co[it]) % 3 }) }
        }
        flipMove = Array(N_FLIP) { f ->
            val eo = IntArray(12) { if (it < 11) (f shr (10 - it)) and 1 else 0 }
            eo[11] = eo.sum() % 2
            IntArray(18) { m -> val b = CubieCube.MOVES[m]; flip(IntArray(12) { (eo[b.ep[it]] + b.eo[it]) % 2 }) }
        }
        sliceMove = Array(N_SLICE) { s ->
            IntArray(18) { m ->
                val b = CubieCube.MOVES[m]
                var mask = 0
                for (i in 0 until 12) if ((sliceMask[s] shr b.ep[i]) and 1 == 1) mask = mask or (1 shl i)
                sliceRank[mask]
            }
        }
        cornerMove = Array(N_PERM) { c ->
            val p = unrank(c, 8)
            IntArray(10) { k -> val b = CubieCube.MOVES[PHASE2[k]].cp; rank(IntArray(8) { p[b[it]] }) }
        }
        edgeMove = Array(N_PERM) { c ->
            val p = unrank(c, 8)
            IntArray(10) { k -> val b = CubieCube.MOVES[PHASE2[k]].ep; rank(IntArray(8) { p[b[it]] }) }
        }
        slicePermMove = Array(24) { c ->
            val p = perm4[c]
            IntArray(10) { k -> val b = CubieCube.MOVES[PHASE2[k]].ep; rank(IntArray(4) { p[b[it + 8] - 8] }) }
        }
        pruneTwist = prune(twistMove, sliceMove, goalSlice, 18)
        pruneFlip = prune(flipMove, sliceMove, goalSlice, 18)
        pruneCorner = prune(cornerMove, slicePermMove, 0, 10)
        pruneEdge = prune(edgeMove, slicePermMove, 0, 10)
    }

    private fun twist(co: IntArray): Int { var t = 0; for (i in 0 until 7) t = t * 3 + co[i]; return t }
    private fun flip(eo: IntArray): Int { var t = 0; for (i in 0 until 11) t = t * 2 + eo[i]; return t }

    private fun rank(p: IntArray): Int {
        var r = 0
        for (i in p.indices) {
            var n = 0
            for (j in i + 1 until p.size) if (p[j] < p[i]) n++
            r = r * (p.size - i) + n
        }
        return r
    }

    private fun unrank(rank: Int, n: Int): IntArray {
        val digits = IntArray(n)
        var x = rank
        for (i in n - 1 downTo 0) { digits[i] = x % (n - i); x /= (n - i) }
        val left = (0 until n).toMutableList()
        return IntArray(n) { left.removeAt(digits[it]) }
    }

    /** Breadth-first distances for every pair of coordinates. */
    private fun prune(a: Array<IntArray>, b: Array<IntArray>, goalB: Int, moves: Int): ByteArray {
        val nb = b.size
        val dist = ByteArray(a.size * nb) { -1 }
        val queue = IntArray(dist.size)
        var head = 0
        var tail = 0
        dist[goalB] = 0
        queue[tail++] = goalB
        while (head < tail) {
            val s = queue[head++]
            val ra = a[s / nb]
            val rb = b[s % nb]
            val d = (dist[s] + 1).toByte()
            for (m in 0 until moves) {
                val t = ra[m] * nb + rb[m]
                if (dist[t] < 0) { dist[t] = d; queue[tail++] = t }
            }
        }
        return dist
    }

    /** Solves a valid cube. Keeps looking for a shorter answer until [budgetMs] is used up. */
    fun solve(facelets: IntArray, budgetMs: Long = 900): IntArray = Search(CubieCube.fromFacelets(facelets)!!, budgetMs).run()

    private class Search(val start: CubieCube, budgetMs: Long) {
        val deadline = System.nanoTime() + budgetMs * 1_000_000
        val path = IntArray(40)
        var best: IntArray? = null
        var limit = 30
        var nodes = 0
        var stop = false

        fun run(): IntArray {
            var mask = 0
            for (i in 0 until 12) if (start.ep[i] >= 8) mask = mask or (1 shl i)
            val t = twist(start.co)
            val f = flip(start.eo)
            val s = sliceRank[mask]
            var d = 0
            while (d < limit && !stop) { phase1(t, f, s, 0, d); d++ }
            return best!!
        }

        fun blocked(n: Int, face: Int): Boolean {
            if (n == 0) return false
            val last = path[n - 1] / 3
            return last == face || last == face + 3 // opposite faces commute: keep one order
        }

        fun phase1(t: Int, f: Int, s: Int, n: Int, togo: Int) {
            if (stop) return
            if (nodes++ and 1023 == 0 && best != null && System.nanoTime() > deadline) { stop = true; return }
            if (togo == 0) {
                if (t == 0 && f == 0 && s == goalSlice) startPhase2(n)
                return
            }
            for (m in 0 until 18) {
                if (blocked(n, m / 3)) continue
                // Ending on a phase 2 move only repeats a shorter phase 1.
                if (togo == 1 && (m / 3 == U || m / 3 == D || m % 3 == 1)) continue
                val t2 = twistMove[t][m]
                val f2 = flipMove[f][m]
                val s2 = sliceMove[s][m]
                if (pruneTwist[t2 * N_SLICE + s2] >= togo || pruneFlip[f2 * N_SLICE + s2] >= togo) continue
                path[n] = m
                phase1(t2, f2, s2, n + 1, togo - 1)
                if (stop) return
            }
        }

        fun startPhase2(n: Int) {
            var c = start
            for (i in 0 until n) c = c.move(path[i])
            val cp = rank(c.cp)
            val ep = rank(c.ep.copyOf(8))
            val sp = rank(IntArray(4) { c.ep[it + 8] - 8 })
            val low = maxOf(pruneCorner[cp * 24 + sp].toInt(), pruneEdge[ep * 24 + sp].toInt())
            for (d in low..minOf(11, limit - 1 - n)) if (phase2(cp, ep, sp, n, d)) return
        }

        fun phase2(c: Int, e: Int, s: Int, n: Int, togo: Int): Boolean {
            if (togo == 0) {
                if (c != 0 || e != 0 || s != 0) return false
                best = path.copyOf(n)
                limit = n
                return true
            }
            for (k in 0 until 10) {
                val m = PHASE2[k]
                if (blocked(n, m / 3)) continue
                val c2 = cornerMove[c][k]
                val e2 = edgeMove[e][k]
                val s2 = slicePermMove[s][k]
                if (pruneCorner[c2 * 24 + s2] >= togo || pruneEdge[e2 * 24 + s2] >= togo) continue
                path[n] = m
                if (phase2(c2, e2, s2, n + 1, togo - 1)) return true
            }
            return false
        }
    }
}
