package com.uruj.groundwave.sim

import kotlin.math.abs
import kotlin.math.cosh
import kotlin.math.exp
import kotlin.math.floor

/**
 * The ground as a stretched skin: a real wave equation, solved 240 times a second on a strip that travels with you.
 * Nothing here knows what a "good" slam is. A push that fits the back of a passing wave makes it taller, and one on its front eats it.
 */
class Ground {
    private val n = Tuning.CELLS
    /** Height and speed. Cell i lies at (first + i) * DX, kept in a ring so moving on costs nothing. */
    val u = FloatArray(n); private val v = FloatArray(n); private val a = FloatArray(n)
    /** How tight the skin is, cell by cell: waves run faster where it is tight and pile up where it is loose. */
    private val tight = FloatArray(n) { 1f }
    var first = floor(-Tuning.BEHIND / Tuning.DX).toInt(); private set
    var c = Tuning.WAVE
    private class Push(var x: Float, var left: Float, val time: Float, val size: Float)
    private val pushes = ArrayList<Push>()

    fun at(cell: Int): Int { val k = cell % n; return if (k < 0) k + n else k }
    val from get() = first * Tuning.DX
    val to get() = (first + n - 1) * Tuning.DX

    fun v(k: Int) = v[k]
    fun tight(k: Int) = tight[k]
    fun speedAt(x: Float): Float { val i = Math.round(x / Tuning.DX); return c * (if (i < first || i >= first + n) 1f else tight[at(i)]) }
    private fun weave(x: Float): Float { val k = ((x - 40f) / 260f).coerceIn(0f, 1f); return 1f + Tuning.UNEVEN * k * Exact.sin(x * 0.043f) * (0.55f + 0.45f * Exact.sin(x * 0.0171f + 1f)) }
    fun height(x: Float): Float {
        val q = x / Tuning.DX; val i = floor(q).toInt(); if (i < first || i >= first + n - 1) return 0f
        val f = q - i; return u[at(i)] * (1 - f) + u[at(i + 1)] * f
    }
    fun speed(x: Float): Float { val i = Math.round(x / Tuning.DX); return if (i < first || i >= first + n) 0f else v[at(i)] }
    fun slope(x: Float) = (height(x + Tuning.DX) - height(x - Tuning.DX)) / (2 * Tuning.DX)

    /**
     * A meteor lands at [x] with force [size]: the skin caves in under it, and the skin pushed out of the way piles up in front.
     * The push lasts a moment and runs along with the wave it makes.
     */
    fun slam(x: Float, size: Float) { pushes += Push(x, 0.10f, 0.10f, size) }

    private fun bump(s: Float): Float { val q = abs(s); if (q > 6f) return 0f; val h = 1f / cosh(q); return h * h }

    fun step(you: Float) {
        // move on: what falls off at the back comes in fresh at the front
        val want = floor((you - Tuning.BEHIND) / Tuning.DX).toInt()
        while (first < want) { val k = at(first); u[k] = 0f; v[k] = 0f; first++; tight[k] = weave((first + n - 1) * Tuning.DX) }
        val h = Tuning.DT / 2
        repeat(2) { half(h) }
    }

    private fun half(h: Float) {
        for (p in pushes) {
            if (p.left <= 0f) continue
            val part = h / p.time; val c = speedAt(p.x); p.left -= h; p.x += c * h
            val w = Tuning.WIDTH
            val i0 = ((p.x - 16f) / Tuning.DX).toInt(); val i1 = ((p.x + 18f) / Tuning.DX).toInt()
            for (i in maxOf(i0, first)..minOf(i1, first + n - 1)) {
                val s = i * Tuning.DX - p.x; val k = at(i)
                // forward: a wall ahead of the pit
                val f = s - Tuning.POCKET; val up = bump(f / w); val down = bump((s + 0.9f) / 2.1f)
                val g = p.size * part * (up - 0.46f * down)
                val dg = p.size * part * (-2f * up * kotlin.math.tanh(f / w) / w + 0.46f * 2f * down * kotlin.math.tanh((s + 0.9f) / 2.1f) / 2.1f)
                // and a pit that springs back, sending a smaller wave the other way
                val pit = bump(s / 1.7f)
                u[k] += g - p.size * part * 0.42f * pit
                v[k] += -c * dg
            }
        }
        pushes.removeAll { it.left <= 0f }
        val r = (c / Tuning.DX).let { it * it }
        val last = first + n - 1
        for (i in first..last) {
            val k = at(i); val l = if (i == first) u[k] else u[at(i - 1)]; val q = if (i == last) u[k] else u[at(i + 1)]
            a[k] = r * tight[k] * tight[k] * (l - 2 * u[k] + q)
        }
        val fade = exp(-2f * h / Tuning.FADE)
        for (i in 0 until n) {
            v[i] = (v[i] + a[i] * h) * fade
            u[i] += v[i] * h
            val m = u[i]
            if (m > Tuning.TALL) { u[i] -= (m - Tuning.TALL) * 2.2f * h; v[i] *= 1f - 1.2f * h * (m - Tuning.TALL).coerceAtMost(4f) }
            // an even sag or swell of the whole skin settles quickly, so the ground always comes back to level
            u[i] *= 1f - 0.10f * h
        }
    }

    /** The tallest top between two places. Returns its x, or NaN when nothing there stands above [least]. */
    fun top(a: Float, b: Float, least: Float): Float {
        var best = least; var at = Float.NaN
        var i = maxOf(first + 1, (a / Tuning.DX).toInt()); val e = minOf(first + n - 2, (b / Tuning.DX).toInt())
        while (i <= e) {
            val m = u[at(i)]
            if (m > best) { best = m; val l = u[at(i - 1)]; val r = u[at(i + 1)]; val d = l - 2 * m + r; at = (i + (if (d < -1e-6f) (0.5f * (l - r) / d) else 0f).coerceIn(-0.5f, 0.5f)) * Tuning.DX }
            i++
        }
        return at
    }
}
