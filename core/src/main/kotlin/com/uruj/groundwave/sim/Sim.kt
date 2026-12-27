package com.uruj.groundwave.sim

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/** The same dice everywhere, so a run can be played again. */
class Dice(seed: Long) {
    private var s = seed * 6364136223846793005L + 1442695040888963407L
    fun next(): Float { s = s xor (s shl 13); s = s xor (s ushr 7); s = s xor (s shl 17); return ((s ushr 40).toInt() and 0xFFFFFF) / 16777216f }
    fun of(a: Float, b: Float) = a + (b - a) * next()
    init { repeat(4) { next() } }
}

/** How close to the wall a slam landed. [times] is what each thing it throws is worth. */
enum class Grade(val times: Int, val extra: Int) { FREE(1, 0), SOON(0, 0), OK(1, 0), GREAT(2, 1), PERFECT(3, 2), CLUTCH(5, 4) }
enum class Ev { DIVE, SLAM, THROW, JOIN, ROCK, KICK, BOUNCE, LOST, WALL, GIANT, BURST, CASH, DIE }
enum class Death { SOON, LATE, NOTHING }
class Event(val type: Ev, val x: Float, val y: Float, val z: Float, val k: Float = 0f, val thing: Thing? = null, val grade: Grade? = null, val n: Int = 0)

/** Something that stands on the ground until the ground throws it. [heavy] is 0 to 1: heavy ones only fly when the slam is close. */
class Thing(val kind: Kind, var x: Float, var z: Float, val h: Float, val w: Float, val seed: Float, val heavy: Float = 0f) {
    enum class Kind { TOWER, CITY }
    enum class State { STAND, HIT, AIR, GONE }
    var state = State.STAND
    var y = 0f; var vx = 0f; var vy = 0f; var vz = 0f
    var px = x; var py = 0f; var pz = z; var pturn = 0f
    /** Turning: an axis in the ground plane and an angle. */
    var ax = 0f; var az = 1f; var turn = 0f; var spin = 0f; var air = 0f
    /** Where it likes to fly, seen from you, how often it touched the ground since the last kick, and how small it has become. */
    var ox = 0f; var oz = 0f; var touched = 0; var size = 1f
    /** Squash and stretch: over 0 is taller. A spring, for the eye only. */
    var sq = 0f; var vsq = 0f; var rock = 0f
    /** When the wave gets here, and how good the slam was that sent it. */
    var at = 0f; var by = Grade.OK
    /** What the pictures remember about it. The rules never look. */
    var look: Any? = null; var lookOf = 0
    var failed = false; var walks = 0f
    val lane get() = kind == Kind.TOWER
}

/**
 * The rules, with no graphics and no sound. One input: a tap.
 * You fly at the city. A tap slams you down, and the ground throws what is just ahead: the closer, the higher and the more of it.
 * What you threw stays in the air as long as your slams keep it there. Fill the sky and you turn into a giant.
 */
class Sim(val seed: Long = 1L) {
    enum class Mode { FLY, SLAM, CONTACT, WALL, DEAD }
    private val dice = Dice(seed); private val scenery = Dice(seed xor 0x5DEECE66DL)
    val ground = Ground()
    val things = ArrayList<Thing>(700)
    /** What is in the air because of you. */
    val sky = ArrayList<Thing>(80)
    val events = ArrayList<Event>()

    var x = 0f; var y = Tuning.GLIDE; var vx = Tuning.RUN; var vy = 0f; var r = Tuning.R; private set
    var px = 0f; var py = y; var pr = r
    var mode = Mode.FLY; private set
    var time = 0f; private set
    val dead get() = mode == Mode.DEAD
    var death: Death? = null; private set
    var killer: Thing? = null; private set

    var score = 0L; private set
    var slams = 0; private set; var thrown = 0; private set; var most = 0; private set; var skies = 0; private set
    /** Perfect or better, in a row and in all. */
    var streak = 0; private set; var perfects = 0; private set; var bestStreak = 0; private set
    var last: Grade? = null; private set; var gained = 0; private set
    /** Seconds of being a giant that are left. */
    var giant = 0f; private set
    val big get() = giant > 0f
    val goal get() = min(Tuning.MOST_SKY, Tuning.FIRST_SKY + skies * Tuning.MORE_SKY)
    val distance get() = max(0f, x)
    val pace get() = 1f + Tuning.FASTER * (1f - exp(-distance / Tuning.RAMP))
    fun speedAt(at: Float) = Tuning.RUN * (1f + Tuning.FASTER * (1f - exp(-max(0f, at) / Tuning.RAMP)))
    fun beatAt(at: Float) = Tuning.FAST_BEAT + (Tuning.BEAT - Tuning.FAST_BEAT) * exp(-max(0f, at) / 1300f)
    val beat get() = beatAt(x)
    /** How long you have been touching the wall. */
    val wall get() = if (mode == Mode.WALL) clock else 0f

    private var rise = 0f; private var from = 0f; private var clock = 0f; private var kept = -1f; private var laneAt = 12f; private var cityAt = -30f
    private var phrase: FloatArray = OPEN; private var step = 0; private var slot = 0; private var joined = 0

    init { build() }

    /** The next thing standing in your way. */
    fun next(): Thing? { var b: Thing? = null; for (t in things) if (t.lane && t.state == Thing.State.STAND && t.x + t.w * 0.5f > x && (b == null || t.x < b.x)) b = t; return b }
    /** Metres between you and its wall. */
    fun gap(t: Thing) = t.x - t.w * 0.5f - x - r
    /** From how far away this one still flies, in metres. */
    fun reach(t: Thing) = (Tuning.LIGHT + (Tuning.HEAVY - Tuning.LIGHT) * t.heavy) * Tuning.RUN * pace

    fun tap() {
        if (dead) return
        // the wall forgives one honest tap that came a hair late, not a thumb that never stops
        if (mode == Mode.WALL && time - tapped < 0.30f) { tapped = time; return }
        tapped = time; if (canSlam()) { kept = -1f; dive() } else kept = Tuning.KEEP
    }
    private var tapped = -9f

    private fun canSlam() = mode == Mode.WALL || mode == Mode.FLY && (slams == 0 || clock > ready)

    fun step() {
        val dt = Tuning.DT; px = x; py = y; pr = r
        for (t in things) { t.px = t.x; t.py = t.y; t.pz = t.z; t.pturn = t.turn }
        if (mode == Mode.DEAD) { ground.step(x); stand(dt); fly(dt); return }
        time += dt
        if (kept > 0f) { if (canSlam()) { kept = -1f; dive() } else kept -= dt }
        ground.step(x)
        val v = Tuning.RUN * pace * (if (big) 1.42f else 1f)
        when (mode) {
            Mode.FLY -> {
                vx = v * (1f + 0.55f * exp(-clock * 9f)); clock += dt; x += vx * dt
                rise = min(1f, rise + dt / Tuning.RISE); val e = 1f - (1f - rise) * (1f - rise) * (1f - rise)
                val top = Tuning.GLIDE + (r - Tuning.R) + 0.28f * Exact.sin(clock * 5.2f) * rise
                val was = y; y = from + (top - from) * e; vy = (y - was) / dt
            }
            Mode.SLAM -> { y -= Tuning.SLAM * dt; vy = -Tuning.SLAM; vx = 0f; if (y <= ground.height(x) + r) hit() }
            Mode.CONTACT -> { clock += dt; y = ground.height(x) + r * 0.8f; vx = 0f; if (clock >= Tuning.CONTACT) { mode = Mode.FLY; clock = 0f; rise = 0f; from = y } }
            Mode.WALL -> { clock += dt; if (clock >= Tuning.CLUTCH) { val t = killer!!; die(t) } }
            Mode.DEAD -> {}
        }
        if (big) { giant -= dt; if (giant <= 0f) shrink() }
        val want = if (big) 2.3f else Tuning.R; r += (want - r) * (1f - exp(-dt * 9f))
        build(); stand(dt); fly(dt); if (mode == Mode.FLY) touch()
        if (sky.size > most) most = sky.size
        if (!big && sky.size >= goal && mode == Mode.FLY) grow()
    }

    private fun dive() { grade = Grade.FREE; if (mode == Mode.WALL) { grade = Grade.CLUTCH }; mode = Mode.SLAM; events += Event(Ev.DIVE, x, y, 0f, 0f) }
    private var grade = Grade.FREE
    /** A slam that threw something bounces you right back. One that hit nothing takes your breath, so drumming on the screen gets you nowhere. */
    private val ready get() = if (big) 0.10f else if (grade.times == 0 || grade == Grade.FREE) Tuning.TIRED else Tuning.READY

    /** You hit the ground. How close the wall is decides everything. */
    private fun hit() {
        y = ground.height(x) + r * 0.8f; slams++; mode = Mode.CONTACT; clock = 0f
        val v = Tuning.RUN * pace; var g = grade; val row = things.filter { it.lane && it.state == Thing.State.STAND && it.x > x - 1f && gap(it) < Tuning.LIGHT * v * 1.6f }.sortedBy { it.x }
        val first = row.firstOrNull()
        if (first != null && g != Grade.CLUTCH) { val s = gap(first) / v; g = when { big || s < Tuning.PERFECT -> Grade.PERFECT; s < Tuning.GREAT -> if (gap(first) < reach(first)) Grade.GREAT else Grade.SOON; gap(first) < reach(first) -> Grade.OK; else -> if (s < Tuning.LIGHT * 1.15f) Grade.SOON else Grade.FREE } }
        grade = g; last = g; gained = 0; val power = when (g) { Grade.CLUTCH -> 1.5f; Grade.PERFECT -> 1.25f; Grade.GREAT -> 1f; Grade.OK -> 0.78f; else -> 0.6f } * (if (big) 1.5f else 1f)
        if (g == Grade.PERFECT || g == Grade.CLUTCH) { streak++; perfects++; bestStreak = max(bestStreak, streak) } else if (g != Grade.FREE) streak = 0
        ground.slam(x, 4.6f * power)
        for (t in row) { val d = max(0f, gap(t)); if (d < reach(t) || t === first && g == Grade.CLUTCH || big) { t.state = Thing.State.HIT; t.at = time + d / Tuning.WAVE * 0.8f; t.by = g } else { t.failed = true; t.rock = 1f; t.at = time + d / Tuning.WAVE; events += Event(Ev.ROCK, t.x, 0f, 0f, 0f, t) } }
        // everything already flying jumps again; a good slam reaches higher and further
        val reach = 5f + 5f * power; var n = 0
        for (t in sky) if (t.y < reach) { kick(t, g, n++); }
        score += n.toLong() * max(1, g.times); gained += n * max(1, g.times)
        // a close one also takes some of the city beside the road with it
        if (g.extra > 0) { val near = things.filter { it.kind == Thing.Kind.CITY && it.state == Thing.State.STAND && it.z > 0f && it.z < 22f && it.x - x > 0f && it.x - x < 16f }.sortedBy { (it.x - x) + it.z * 0.6f }; for (t in near.take(g.extra)) { t.state = Thing.State.HIT; t.at = time + (t.x - x) / Tuning.WAVE; t.by = g } }
        events += Event(Ev.SLAM, x, y, 0f, power, first, g, n)
    }

    private fun kick(t: Thing, g: Grade, n: Int) {
        t.vy = when (g) { Grade.CLUTCH -> 25f; Grade.PERFECT -> 22.5f; Grade.GREAT -> 19.5f; Grade.OK -> 16f; else -> 14f } + 3.5f * t.seed + (if (big) 5f else 0f); t.touched = 0; t.air = 0f; t.spin = (1.2f + 3f * t.seed) * (if (n % 2 == 0) 1 else -1); t.vsq = 9f
        events += Event(Ev.KICK, t.x, t.y, t.z, 0f, t, g, n)
    }

    private fun throwUp(t: Thing) {
        t.state = Thing.State.AIR; t.touched = 0; t.air = 0f; slot++
        t.ox = 3.5f + ((slot * 0.618034f) % 1f) * (8f + min(8f, sky.size * 0.3f)); t.oz = 5f + ((slot * 0.7548777f) % 1f) * (7f + min(12f, sky.size * 0.4f))
        kick(t, t.by, joined++); val q = dice.of(0f, 6.28f); t.ax = Exact.sin(q + 1.5708f); t.az = Exact.sin(q)
        t.vx = Tuning.RUN * pace * 0.7f; t.vz = 5f; sky += t; thrown++
        if (t.lane) { score += t.by.times; gained += t.by.times; events += Event(Ev.THROW, t.x, t.y, t.z, t.heavy, t, t.by, sky.size) } else { score += t.by.times; gained += t.by.times; events += Event(Ev.JOIN, t.x, t.y, t.z, 0f, t, t.by, sky.size) }
    }

    // ---------------------------------------------------------------- the giant

    private fun grow() { giant = Tuning.GIANT; skies++; events += Event(Ev.GIANT, x, y, 0f, 0f, null, null, skies); for (t in sky) { t.touched = 0; t.vy = max(t.vy, 12f) } }

    /** The sky full of buildings is paid out, and the road ahead is free for a moment. */
    private fun shrink() {
        giant = 0f; val n = sky.size; val pay = n * 5L * skies; score += pay; gained = pay.toInt()
        for (t in sky) { t.state = Thing.State.GONE; events += Event(Ev.BURST, t.x, t.y, t.z, 1f, t) }; sky.clear()
        for (t in things) if (t.lane && t.state == Thing.State.STAND && t.x > x - 1f && t.x - x < Tuning.RUN * pace * 1.15f) { t.state = Thing.State.HIT; t.at = time + (t.x - x) / 60f; t.by = Grade.OK }
        events += Event(Ev.CASH, x, y, 0f, 0f, null, null, pay.toInt())
    }

    // ---------------------------------------------------------------- the world

    private fun build() {
        val far = x + 96f
        while (laneAt < far) {
            if (step >= phrase.size) { step = 0; phrase = pick(laneAt) }
            val d = laneAt / 1500f; val v = speedAt(laneAt); val beats = phrase[step++]
            val gap = max(0.60f, beats * beatAt(laneAt)) - Tuning.CONTACT - 0.06f; laneAt += gap * v
            val most = 1f - exp(-d * 2.4f); val heavy = if (beats < 1.5f) dice.of(0f, 0.55f) * most else if (dice.next() < 0.35f) most else dice.of(0.1f, 0.8f) * most
            val w = 2.6f + 2.6f * heavy + dice.of(0f, 0.5f); val t = Thing(Thing.Kind.TOWER, laneAt + w * 0.5f, 0f, 8.6f + 8.5f * heavy + dice.of(0f, 2.4f), w, dice.next(), heavy); laneAt += w
            // later some houses have legs and come to meet you
            if (laneAt > 420f && beats >= 2f && dice.next() < 0.22f) t.walks = 1f
            things += t
        }
        while (cityAt < far + 22f) {
            for (k in 0..2) { val q = scenery.next(); val z = 6.5f + q * q * 46f; val s = scenery.next(); val tall = 1.1f + s * s * 8.5f * (0.30f + 0.70f * min(1f, z / 26f)); val w = scenery.of(1.3f, 2.7f); if (scenery.next() < 0.80f) things += Thing(Thing.Kind.CITY, cityAt + scenery.of(-0.9f, 0.9f), z, tall, w, scenery.next()) }
            if (scenery.next() < 0.30f) things += Thing(Thing.Kind.CITY, cityAt, -scenery.of(4.5f, 8f), scenery.of(0.7f, 1.3f), scenery.of(0.8f, 1.3f), scenery.next())
            cityAt += 2.9f
        }
        if ((time * 120).toInt() % 30 == 0) things.removeAll { it.x < x - 26f && it.state != Thing.State.AIR || it.state == Thing.State.GONE }
    }

    private fun pick(at: Float): FloatArray { val lvl = min(PHRASES.size - 1, (at / 170f).toInt()); return PHRASES[min(lvl, (dice.next() * (lvl + 1.6f)).toInt())] }

    /** The front is an arc: away from the road the wave comes later and lower. */
    fun lag(z: Float) = kotlin.math.sqrt(z * z + 210f) - 14.49f
    fun part(z: Float) = 1f / (1f + z * z / 1300f)
    fun floor(x: Float, z: Float) = ground.height(x + lag(z)) * part(z)

    /** What stands rides on the ground, and hops when it drops away under it. */
    private fun stand(dt: Float) {
        for (t in things) {
            if (t.state == Thing.State.GONE || t.state == Thing.State.AIR) continue
            if (t.state == Thing.State.HIT && time >= t.at) { throwUp(t); continue }
            val f = floor(t.x, t.z)
            if (t.walks > 0f && t.state == Thing.State.STAND && !dead && t.x - x < 60f) { t.x -= 3.2f * dt; val hop = Exact.sin(time * 9f + t.seed * 6f); t.rock = max(t.rock, 0.25f); t.y = max(f, f + 0.6f * max(0f, hop)); continue }
            if (t.y <= f + 0.001f) { val up = ground.speed(t.x + lag(t.z)) * part(t.z); if (t.vy < -3f) t.vsq -= 0.5f * min(14f, -t.vy); t.y = f; t.vy = max(0f, up) * 0.62f } else { t.vy -= 26f * dt; t.y += t.vy * dt; if (t.y < f) t.y = f }
            spring(t, dt); t.rock *= exp(-dt * 2.6f)
        }
    }
    private fun spring(t: Thing, dt: Float) { t.vsq += (-190f * t.sq - 9f * t.vsq) * dt; t.sq = (t.sq + t.vsq * dt).coerceIn(-0.45f, 0.5f) }

    /** The city in the air: it keeps up with you, falls, bounces once, and breaks when no slam comes in time. */
    private fun fly(dt: Float) {
        var i = 0
        while (i < sky.size) {
            val t = sky[i]; t.air += dt; spring(t, dt); t.size += (0.62f - t.size) * (1f - exp(-dt * 1.6f)); t.turn += t.spin * dt
            if (big) {          // no weight: everything circles the giant
                val a = time * 1.9f + t.seed * 6.283f + i * 0.7f; val rr = 6.5f + 6f * t.seed; val wx = x + 3f + rr * Exact.sin(a); val wy = y + 6f + 6.5f * Exact.sin(a * 0.7f + t.seed * 9f) + rr * 0.4f; val wz = 6f + rr * 0.6f * Exact.sin(a + 1.57f)
                t.vx += ((wx - t.x) * 26f - (t.vx - vx) * 8f) * dt; t.vy += ((wy - t.y) * 26f - t.vy * 8f) * dt; t.vz += ((wz - t.z) * 26f - t.vz * 8f) * dt
            } else {
                t.vy -= Tuning.FALL * dt; if (!dead) { val cruise = Tuning.RUN * pace; t.vx += ((x + t.ox - t.x) * 9f - (t.vx - cruise * 0.86f) * 5f).coerceIn(-90f, 90f) * dt } else t.vx *= exp(-dt * 1.2f); t.vz += ((t.oz - t.z) * 8f - t.vz * 5f) * dt
            }
            t.x += t.vx * dt; t.y += t.vy * dt; t.z += t.vz * dt
            val f = floor(t.x, t.z)
            if (t.y < f && t.vy < 0f) {
                if (t.touched == 0 && !dead) { t.touched = 1; t.vy = max(6.5f, -t.vy * 0.46f); t.y = f; t.vsq = -10f; events += Event(Ev.BOUNCE, t.x, t.y, t.z, t.h, t) }
                else { t.state = Thing.State.GONE; events += Event(Ev.LOST, t.x, f, t.z, t.h, t); sky.removeAt(i); continue }
            }
            i++
        }
    }

    private fun touch() {
        for (t in things) {
            if (!t.lane || t.state != Thing.State.STAND || abs(t.x - x) > 12f) continue
            if (gap(t) > 0f || t.x + t.w * 0.5f < x) continue
            if (big) { t.by = Grade.PERFECT; throwUp(t); events += Event(Ev.BURST, t.x, y, 0f, 0f, t); continue }
            mode = Mode.WALL; clock = 0f; kept = -1f; killer = t; x = t.x - t.w * 0.5f - r; events += Event(Ev.WALL, x + r, y, 0f, 0f, t); return
        }
    }

    private fun die(t: Thing) { mode = Mode.DEAD; death = if (t.failed) Death.SOON else if (slams == 0) Death.NOTHING else Death.LATE; for (s in sky) s.touched = 1; events += Event(Ev.DIE, x + r, y, 0f, 0f, t) }

    companion object {
        /** Gaps between buildings, in beats. A run is a string of these, so your slams play drums. */
        private val OPEN = floatArrayOf(2f, 2f, 2f, 2f, 2f)
        private val PHRASES = arrayOf(floatArrayOf(2f, 2f, 2f, 3f), floatArrayOf(2f, 2f, 1.5f, 1.5f, 3f), floatArrayOf(2f, 1f, 2f, 1f, 3f), floatArrayOf(1.5f, 1.5f, 1f, 2f, 2f), floatArrayOf(3f, 1f, 1f, 3f, 1f), floatArrayOf(1f, 1f, 2f, 1f, 1f, 3f), floatArrayOf(1.5f, 1.5f, 1f, 1.5f, 1.5f, 1f, 2.5f), floatArrayOf(1f, 1f, 1f, 1f, 3f), floatArrayOf(4f, 1f, 1f, 1f, 1.5f, 1.5f, 1f))
    }
}
