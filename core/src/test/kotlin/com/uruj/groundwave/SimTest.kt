package com.uruj.groundwave

import com.uruj.groundwave.sim.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class SimTest {
    private fun wave(): Ground { val g = Ground(); g.slam(0f, 3f); repeat(60) { g.step(0f) }; return g }
    private fun peak(g: Ground): Float { val t = g.top(-5f, 60f, 0.1f); return if (t.isNaN()) 0f else g.height(t) }

    @Test fun aWaveTravelsAtItsSpeed() { val g = wave(); val a = g.top(-5f, 60f, 0.1f); repeat(120) { g.step(0f) }; val b = g.top(-5f, 60f, 0.1f); assertEquals(Tuning.WAVE, b - a, 0.8f) }
    @Test fun aLoneWaveFades() { val g = wave(); val a = peak(g); repeat(240) { g.step(0f) }; assertTrue(peak(g) in a * 0.3f..a * 0.8f) }
    @Test fun theBackFeedsTheWaveAndTheFrontEatsIt() {
        fun after(off: Float): Float { val g = wave(); val c = g.top(-5f, 60f, 0.1f); g.slam(c - Tuning.POCKET + off, 2f); repeat(30) { g.step(0f) }; val t = g.top(c, c + 9f, 0.1f); return g.height(t) }
        val alone = wave().let { g -> repeat(30) { g.step(0f) }; peak(g) }
        assertTrue("right on the spot", after(0f) > alone + 1.5f); assertTrue("off the spot gives less", after(2f) < after(0f) - 0.3f && after(-2f) < after(0f) - 0.3f)
    }
    @Test fun theGroundNeverBlowsUp() { val g = Ground(); val r = java.util.Random(4); var x = 0f; repeat(120 * 60) { i -> x += 0.2f; g.c = Tuning.WAVE * 1.42f; if (i % 40 == 0) g.slam(x + r.nextFloat() * 6, 4f); g.step(x); assertTrue(g.u.all { !it.isNaN() && abs(it) < 25f }) } }
    @Test fun theSameTapsGiveTheSameRun() {
        fun run(): String { val s = Sim(42L); val b = Bot(9L, 0.08f); while (!s.dead && s.time < 60f) { if (b.press(s)) s.tap(); s.step(); s.events.clear() }; return "${s.score} ${s.x.toRawBits()} ${s.y.toRawBits()}" }
        assertEquals(run(), run())
    }
    @Test fun nobodyAtTheScreenDiesSoon() { for (i in 1L..10L) { val s = Sim(i); while (!s.dead && s.time < 30f) { s.step(); s.events.clear() }; assertTrue(s.dead) } }
    @Test fun aGoodThumbLivesLongerThanABadOne() {
        fun life(slop: Float): Float { var t = 0f; for (i in 1L..8L) { val s = Sim(i * 5); val b = Bot(i, slop); while (!s.dead && s.time < 200f) { if (b.press(s)) s.tap(); s.step(); s.events.clear() }; t += s.time }; return t / 8 }
        assertTrue(life(0.02f) > life(0.17f) * 1.8f)
    }
    @Test fun youNeverFallThroughTheGround() { for (i in 1L..6L) { val s = Sim(i); val r = java.util.Random(i); while (!s.dead && s.time < 60f) { if (r.nextInt(60) == 0) s.tap(); s.step(); s.events.clear(); assertTrue("y ${s.y} ground ${s.ground.height(s.x)}", s.y > s.ground.height(s.x) - 1.3f) } } }
}
