package com.uruj.groundwave.sim

/** A thumb with a brain: aims for the sweet spot, but taps early or late by [slop] seconds like a person does. */
class Bot(seed: Long, val slop: Float, val asleep: Float = 0f) {
    private val r = java.util.Random(seed)
    private var err = 0f; private var skip = false; private var was = Sim.Mode.DEAD
    fun press(s: Sim): Boolean {
        if (s.mode == Sim.Mode.FALL && was != Sim.Mode.FALL) { err = (r.nextGaussian() * slop).toFloat(); skip = r.nextFloat() < asleep }
        was = s.mode
        if (s.mode != Sim.Mode.FALL || skip) return false
        // a mine on the way: go through it, if this thumb is quick enough to see it
        if (s.things.any { it.kind == Thing.Kind.EYE && it.state == Thing.State.STAND && hitsSoon(s, it, 0.10f + slop) }) return true
        // a tower in the way that will not go: slam now rather than fly into it
        if (!s.hasWave) return s.vy < 0f || danger(s)
        val rel = (s.vx - s.ground.speedAt(s.waveX)).coerceAtLeast(2f)
        return s.time > 0.1f && s.aim >= err * rel
    }
    private fun hitsSoon(s: Sim, t: Thing, secs: Float): Boolean { val x = s.x + s.vx * secs; val y = s.y + s.vy * secs - 13f * secs * secs; val dx = t.x - x; val dy = t.y - y; return dx * dx + dy * dy < 4f }
    private fun danger(s: Sim) = s.things.any { it.kind == Thing.Kind.TOWER && it.state == Thing.State.STAND && it.x - s.x in 0f..9f }
}
