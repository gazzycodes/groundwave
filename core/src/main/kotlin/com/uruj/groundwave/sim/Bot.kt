package com.uruj.groundwave.sim

/** A thumb with a brain: taps when the wall is close, but early or late by [slop] seconds like a person does. [asleep] is how often it doesn't react at all. */
class Bot(seed: Long, val slop: Float, val asleep: Float = 0f, val aim: Float = 0.06f) {
    private val r = java.util.Random(seed); private var on: Thing? = null; private var at = 0f; private var skip = false; private var done = false
    fun press(s: Sim): Boolean {
        if (s.mode == Sim.Mode.WALL) { val late = on === s.killer && !done && !skip && at < 0f && s.wall >= -at; if (late) done = true; return late }
        if (s.mode != Sim.Mode.FLY) return false
        val t = s.next() ?: return false
        if (t !== on) { on = t; done = false; at = aim + (r.nextGaussian() * slop).toFloat(); skip = r.nextFloat() < asleep; again = 0f }
        if (skip) return false
        val left = s.gap(t) / s.vx.coerceAtLeast(1f)
        // the first one came too early: try once more, in a hurry
        if (done) { if (!t.failed || again < 0f) return false; if (again == 0f) again = 0.05f + Math.abs(r.nextGaussian() * slop).toFloat(); if (left < again) { again = -1f; return true }; return false }
        if (left <= at) { done = true; return true }
        return false
    }
    private var again = 0f
}
