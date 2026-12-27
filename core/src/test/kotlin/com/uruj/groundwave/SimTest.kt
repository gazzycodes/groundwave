package com.uruj.groundwave

import com.uruj.groundwave.gfx.World
import com.uruj.groundwave.sim.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class SimTest {
    private fun wave(): Ground { val g = Ground(); g.slam(0f, 4f); repeat(30) { g.step(0f) }; return g }
    private fun peak(g: Ground): Float { val t = g.top(-5f, 70f, 0.05f); return if (t.isNaN()) 0f else g.height(t) }
    private fun play(seed: Long, secs: Float, tap: (Sim, Int) -> Boolean): Sim { val s = Sim(seed); var n = 0; while (!s.dead && s.time < secs) { if (tap(s, n++)) s.tap(); s.step(); s.events.clear() }; return s }
    private fun near(s: Sim, secs: Float) = s.next()?.let { s.mode == Sim.Mode.FLY && s.gap(it) <= secs * s.vx } ?: false

    @Test fun aWaveRunsAheadAtItsSpeed() { val g = wave(); val a = g.top(-5f, 60f, 0.1f); repeat(60) { g.step(0f) }; val b = g.top(-5f, 90f, 0.02f); assertEquals(Tuning.WAVE * 0.5f, b - a, 1.0f) }
    @Test fun aWaveDiesOnItsWay() { val g = wave(); val a = peak(g); assertTrue("a slam makes a real wall", a > 1.5f); repeat(60) { g.step(0f) }; assertTrue(peak(g) < a * 0.75f) }
    @Test fun theGroundNeverBlowsUp() { val g = Ground(); val r = java.util.Random(4); var x = 0f; repeat(120 * 60) { i -> x += 0.2f; if (i % 20 == 0) g.slam(x + r.nextFloat() * 6, 9f); g.step(x); assertTrue(g.u.all { !it.isNaN() && abs(it) < 30f }) } }
    @Test fun theSameTapsGiveTheSameRun() {
        fun run(): String { val b = Bot(9L, 0.05f); val s = play(42L, 60f) { q, _ -> b.press(q) }; return "${s.score} ${s.x.toRawBits()} ${s.y.toRawBits()} ${s.most} ${s.thrown}" }
        assertEquals(run(), run())
    }
    @Test fun nobodyAtTheScreenCrashesIntoTheFirstWall() { for (i in 1L..10L) { val s = play(i, 30f) { _, _ -> false }; assertTrue(s.dead); assertEquals(Death.NOTHING, s.death); assertEquals(0, s.thrown) } }
    /** The promise of this build: a slam right in front of the wall is always the right thing to do. */
    @Test fun playingWellNeverKillsYou() { for (i in 1L..12L) { val s = play(i * 13, 90f) { q, _ -> near(q, 0.05f) }; assertFalse("seed $i died at ${s.time}: ${s.death}", s.dead); assertTrue(s.skies >= 3) } }
    @Test fun closerThrowsMoreAndPaysMore() {
        fun score(secs: Float) = (1L..8L).sumOf { i -> play(i, 12f) { q, _ -> near(q, secs) }.score }
        val far = score(0.30f); val close = score(0.05f); assertTrue("$close against $far", close > far * 1.5)
    }
    @Test fun fromTooFarAwayNothingFlies() { val s = play(3L, 20f) { q, n -> q.slams == 0 && near(q, 0.80f) }; assertEquals(0, s.thrown); assertEquals(Death.SOON, s.death) }
    @Test fun aTapThatComesAHairLateStillSavesYou() { val s = Sim(5L); while (s.mode != Sim.Mode.WALL) s.step(); repeat(4) { s.step() }; s.tap(); repeat(40) { s.step() }; assertFalse(s.dead); assertEquals(Grade.CLUTCH, s.last); assertTrue(s.thrown >= 1); val t = Sim(5L); while (t.mode != Sim.Mode.WALL) t.step(); repeat(12) { t.step() }; t.tap(); assertTrue(t.dead) }
    @Test fun drummingOnTheScreenGetsYouNowhere() { for (every in listOf(6, 13, 30, 60)) { val t = (1L..12L).map { i -> play(i, 120f) { _, n -> n % every == 0 }.time }.sorted(); assertTrue("a tap every $every steps lives ${t[6]} s", t[6] < 45f) } }
    @Test fun aGoodThumbLivesLongerThanABadOne() {
        fun life(slop: Float): Float { var t = 0f; for (i in 1L..12L) { val b = Bot(i, slop); t += play(i * 5, 120f) { q, _ -> b.press(q) }.time }; return t / 12 }
        val good = life(0.03f); val bad = life(0.10f); assertTrue("$good s against $bad s", good > bad * 1.6f)
    }
    @Test fun youNeverFallThroughTheGround() { for (i in 1L..6L) { val r = java.util.Random(i); play(i, 60f) { s, _ -> assertTrue("y ${s.y} ground ${s.ground.height(s.x)}", s.y > s.ground.height(s.x) - 1.5f && s.y < 40f); near(s, 0.05f) || r.nextInt(80) == 0 } } }
    @Test fun aFullSkyMakesYouAGiantAndIsPaidOut() { val s = Sim(7L); var big = false; var cash = 0; while (s.time < 60f && cash == 0) { if (near(s, 0.05f)) s.tap(); s.step(); if (s.big) big = true; for (e in s.events) if (e.type == Ev.CASH) cash = e.n; s.events.clear() }; assertTrue(big && cash > 50 && s.sky.size < 5 && !s.big) }
    /** Build 3: what is in the air changes its way only where something touches it. */
    @Test fun nothingInTheAirIsPushedByNothing() {
        for (seed in 1L..6L) { val s = Sim(seed); val b = Bot(seed, 0.05f, 0f, 0.2f); val was = HashMap<Thing, FloatArray>()
            while (!s.dead && s.time < 40f) {
                if (b.press(s)) s.tap(); was.clear(); if (!s.big) for (t in s.sky) was[t] = floatArrayOf(t.vx, t.vy, t.vz); val events = s.events; s.step()
                val felt = HashSet<Thing>(); for (e in events) if (e.type == Ev.KICK || e.type == Ev.BOUNCE) e.thing?.let { felt += it }; val hits = events.any { it.type == Ev.CHAIN || it.type == Ev.BONK }
                if (!s.big && !hits) for ((t, v) in was) if (t.state == Thing.State.AIR && t !in felt) assertTrue("seed $seed at ${s.time}", abs(t.vx - v[0]) < 0.001f && abs(t.vy - v[1] + Tuning.FALL * Tuning.DT) < 0.001f && abs(t.vz - v[2]) < 0.001f)
                events.clear()
            } }
    }
    @Test fun aHitHandsOverItsPushAndMakesNone() { var n = 0; for (seed in 1L..10L) { val s = Sim(seed); while (!s.dead && s.time < 30f) { if (near(s, 0.05f)) s.tap(); s.step(); for (e in s.events) if (e.type == Ev.CHAIN) { n++; val t = e.thing!!; if (t.state == Thing.State.AIR) assertTrue(abs(t.vx) < Tuning.SHOT * 2.2f && t.vy <= 24f) }; s.events.clear() } }; assertTrue("only $n hits", n > 60) }
    /** A thumb that taps a quarter of a second early, like the first player's, gets somewhere. */
    @Test fun anEarlyThumbHasAGoodRun() { val t = (1L..20L).map { i -> val b = Bot(i, 0.10f, 0.01f, 0.25f); val s = play(i * 91, 120f) { q, _ -> b.press(q) }; s.time to s.skies }; assertTrue(t.map { it.first }.sorted()[10] > 40f); assertTrue(t.count { it.second > 0 } >= 14) }
    @Test fun aBossIsAlwaysReachedAndTheCityGetsFaster() { for (seed in 1L..8L) { val s = Sim(seed); var rip = 0; while (!s.dead && s.time < 80f && s.city < 3) { if (near(s, 0.05f) && (seed % 2 == 0L || !s.big)) s.tap(); val c = s.city; val v = s.pace; s.step(); for (e in s.events) if (e.type == Ev.RIP) rip++; if (s.city > c) assertTrue(s.pace > v); s.events.clear() }; assertEquals("seed $seed", 3, s.city); assertEquals(2, rip) } }
    @Test fun everyWorldCanBuildEveryHouse() { for (w in World.all) for (i in 0..300) { val lane = i % 2 == 0; val t = Thing(if (lane) Thing.Kind.TOWER else Thing.Kind.CITY, 0f, if (i % 5 == 1) -5f else 9f, 1f + i % 17, 2f, i / 301f, (i % 10) / 10f); t.boss = i % 50 == 0; val m = w.model(t); assertTrue(m.isNotEmpty() && m.all { it.w > 0f && it.h > 0f && it.d > 0f && it.c.size == 3 }) } }
}
