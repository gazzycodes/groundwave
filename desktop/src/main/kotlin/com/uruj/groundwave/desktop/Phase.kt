package com.uruj.groundwave.desktop

import com.uruj.groundwave.sim.*

/** What the same blow does to a passing wave, depending on where it lands. */
object Phase {
    @JvmStatic fun main(a: Array<String>) {
        for (k in listOf(3f, 5f)) for (off in listOf(-6f, -4f, -2.3f, -1.2f, -0.58f, 0f, 0.58f, 1.2f, 2.3f, 3.4f, 5f, 7f, 99f)) {
            val g = Ground(); g.slam(0f, k); repeat(60) { g.step(0f) }; val c = g.top(-5f, 60f, 0.1f); val h = g.height(c)
            if (off < 50f) g.slam(c - Tuning.POCKET + off, 2f); repeat(36) { g.step(0f) }; val t = g.top(c - 6f, c + 14f, 0.1f); println("wave %.1f hit at %+.1f: %.2f -> %.2f".format(k, off, h, g.height(t)))
        }
    }
}
