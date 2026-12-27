package com.uruj.groundwave.sim

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** The same dice everywhere, so a run can be played again. */
class Dice(seed: Long) {
    private var s = seed * 6364136223846793005L + 1442695040888963407L
    fun next(): Float { s = s xor (s shl 13); s = s xor (s ushr 7); s = s xor (s shl 17); return ((s ushr 40).toInt() and 0xFFFFFF) / 16777216f }
    fun of(a: Float, b: Float) = a + (b - a) * next()
    init { repeat(4) { next() } }
}

/** How close to the wall a slam landed. [times] is what each thing it throws is worth. */
enum class Grade(val times: Int, val extra: Int) { FREE(1, 0), SOON(0, 0), OK(1, 0), GREAT(2, 1), PERFECT(3, 2), CLUTCH(5, 4) }
enum class Ev { DIVE, SLAM, THROW, JOIN, ROCK, KICK, BOUNCE, LOST, WALL, GIANT, BURST, CASH, DIE, CHAIN, BONK, BOSS, RIP }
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
    /** The slam that will throw it again when it comes down. Nothing happens to it before the ground has it. */
    var next: Grade? = null; var until = 0f; var hops = 0
    /** Squash and stretch: over 0 is taller. A spring, for the eye only. */
    var sq = 0f; var vsq = 0f; var rock = 0f
    /** When the wave gets here, and how good the slam was that sent it. */
    var at = 0f; var by = Grade.OK
    /** What the pictures remember about it. The rules never look. */
    var look: Any? = null; var lookOf = 0
    /** Fired flat down the street, and still at it. [boss] is the one only a giant can rip out. */
    var shot = false; var boss = false
    val mass get() = sqrt(w * w * h) * (1f + 0.8f * heavy)
    var failed = false; var walks = 0f; var down = true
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
    /** Which city this is: one more after every boss. */
    val city get() = cities + 1
    private var cities = 0
    private val tight get() = max(Tuning.CLOSEST, 1f - Tuning.CLOSER * cities)
    private val quick get() = Tuning.CITY * min(8, cities)
    val pace get() = 1f + quick + Tuning.FASTER * (1f - exp(-distance / Tuning.RAMP))
    fun speedAt(at: Float) = Tuning.RUN * (1f + quick + Tuning.FASTER * (1f - exp(-max(0f, at) / Tuning.RAMP)))
    /** Buildings knocked out by buildings, one after the other. */
    var chain = 0; private set; var bestChain = 0; private set; private var link = 0f
    /** The most in the air since the last giant, and how much of the way to the next one that is. */
    var near = 0; private set
    var boss: Thing? = null; private set
    /** The street is empty, so you race to its next house. */
    var rush = 0f; private set; private var cleared = false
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
    /** How ripe it is: 0 while a slam would still fall short, then up to 1 at its wall. For the picture, so you can see it before you tap. */
    fun ripe(t: Thing) = (1f - gap(t) / reach(t)).coerceIn(0f, 1f)
    fun reach(t: Thing) = tight * (Tuning.LIGHT + (Tuning.HEAVY - Tuning.LIGHT) * t.heavy) * Tuning.RUN * pace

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
        if (link > 0f) { link -= dt; if (link <= 0f) chain = 0 }
        val ahead = next(); val free = if (ahead == null) 9f else gap(ahead) / (Tuning.RUN * pace); if (free < 1.3f) cleared = false
        rush += ((if (cleared && !big && free > 1.5f) 1f else 0f) - rush) * (1f - exp(-dt * 7f))
        val v = Tuning.RUN * pace * (if (big) Tuning.STOMP else 1f) * (1f + 0.8f * rush)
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
        if (big) { boss?.let { b -> if (b.state == Thing.State.AIR) rip(b, dt) else giant = Tuning.GIANT * ((b.x - x) / bossFrom).coerceIn(0.02f, 1f) } ?: shrink() }
        val want = if (big) 3.1f else Tuning.R; r += (want - r) * (1f - exp(-dt * 9f))
        build(); stand(dt); fly(dt); if (!big) clash(); if (mode == Mode.FLY) touch()
        if (sky.size > most) most = sky.size
        if (!big && sky.size > near) near = sky.size
        if (!big && sky.size >= goal && mode == Mode.FLY) grow()
    }

    private fun dive() { grade = Grade.FREE; if (mode == Mode.WALL) { grade = Grade.CLUTCH }; mode = Mode.SLAM; events += Event(Ev.DIVE, x, y, 0f, 0f) }
    private var grade = Grade.FREE; private var empty = 0
    /** A slam that threw something bounces you right back. One that hit nothing takes a breath, and every further one in a row a longer breath, so one mistake can be mended and drumming on the screen gets you nowhere. */
    private val ready get() = if (big) 0.10f else if (grade.times == 0 || grade == Grade.FREE) Tuning.TIRED + 0.22f * (empty - 1).coerceIn(0, 4) else Tuning.READY

    /** You hit the ground. How close the wall is decides everything. */
    private fun hit() {
        y = ground.height(x) + r * 0.8f; slams++; mode = Mode.CONTACT; clock = 0f
        val v = Tuning.RUN * pace; var g = grade; val row = things.filter { it.lane && !it.boss && it.state == Thing.State.STAND && it.x > x - 1f && gap(it) < Tuning.LIGHT * v * 1.6f }.sortedBy { it.x }
        val b = boss; if (big && b != null && b.state == Thing.State.STAND && gap(b) < v * Tuning.STOMP * 0.9f) { val s = max(0f, gap(b)) / (v * Tuning.STOMP); take(b, if (s < 0.17f) Grade.PERFECT else if (s < 0.38f) Grade.GREAT else Grade.OK); return }
        val first = row.firstOrNull()
        if (first != null && g != Grade.CLUTCH) { val s = gap(first) / v; g = when { big || s < Tuning.PERFECT * (0.4f + 0.6f * tight) -> Grade.PERFECT; s < Tuning.GREAT * tight -> if (gap(first) < reach(first)) Grade.GREAT else Grade.SOON; gap(first) < reach(first) -> Grade.OK; else -> if (s < Tuning.LIGHT * 1.15f) Grade.SOON else Grade.FREE } }
        grade = g; last = g; gained = 0; if (g == Grade.SOON || g == Grade.FREE) empty++ else empty = 0
        val power = when (g) { Grade.CLUTCH -> 1.5f; Grade.PERFECT -> 1.25f; Grade.GREAT -> 1f; Grade.OK -> 0.78f; else -> 0.6f } * (if (big) 1.5f else 1f)
        if (g == Grade.PERFECT || g == Grade.CLUTCH) { streak++; perfects++; bestStreak = max(bestStreak, streak) } else if (g != Grade.FREE) streak = 0
        ground.slam(x, 4.6f * power)
        for (t in row) { val d = max(0f, gap(t)); if (d < reach(t) || t === first && g == Grade.CLUTCH || big) { t.state = Thing.State.HIT; t.at = time + d / Tuning.WAVE * 0.8f; t.by = g } else { t.failed = true; t.rock = 1f; t.at = time + d / Tuning.WAVE; events += Event(Ev.ROCK, t.x, 0f, 0f, 0f, t) } }
        // the ground is awake now: whatever comes down on it is thrown again. A slam that fell short, or was wasted on an empty street, wakes nothing
        var n = 0; if (g != Grade.SOON && g != Grade.FREE) for (t in sky) { t.next = if (t.next != null && t.until > time && t.next!!.ordinal > g.ordinal) t.next else g; t.until = max(t.until, time + Tuning.AWAKE); n++ }
        score += n.toLong() * max(1, g.times); gained += n * max(1, g.times)
        // a close one also takes some of the city beside the road with it
        if (g.extra > 0) { val near = things.filter { it.kind == Thing.Kind.CITY && it.state == Thing.State.STAND && it.z > 0f && it.z < 22f && it.x - x > 0f && it.x - x < 16f }.sortedBy { (it.x - x) + it.z * 0.6f }; for (t in near.take(g.extra)) { t.state = Thing.State.HIT; t.at = time + (t.x - x) / Tuning.WAVE; t.by = g } }
        events += Event(Ev.SLAM, x, y, 0f, power, first, g, n)
    }

    /** How far its lowest corner is below its middle, the way it is turned now. */
    private fun under(t: Thing) = t.size * 0.5f * (abs(Exact.sin(t.turn + 1.5707964f)) * t.h + abs(Exact.sin(t.turn)) * t.w)

    /**
     * The ground lets go of it. From here to the next touch it is a plain throw: nothing pulls at it in the air.
     * It turns over exactly once or twice, so it comes down on its feet, near the place it likes in front of you.
     */
    private fun toss(t: Thing, g: Grade?, f: Float) {
        val up = when (g) { Grade.CLUTCH -> 25f; Grade.PERFECT -> 22.5f; Grade.GREAT -> 20f; Grade.OK -> 17.5f; Grade.FREE -> 15f; else -> 8.5f } + (if (g == null) 0f else 3.5f * t.seed)
        t.vy = up; t.air = 0f; t.next = null; t.hops++; val y0 = max(0f, t.y - f); val secs = (up + sqrt(up * up + 2f * Tuning.FALL * y0)) / Tuning.FALL
        val cruise = if (dead) 3f else Tuning.RUN * pace * 0.80f; t.vx = ((if (dead) t.x else x + t.ox) + cruise * secs - t.x) / secs; t.vz = (t.oz - t.z) / secs
        val turns = if (g == null) 0 else if (t.h < 4f) 2 else 1; val way = if (t.seed < 0.5f) 1f else -1f; val rest = t.turn - TURN * Math.round(t.turn / TURN); t.turn = rest; t.spin = (way * turns * TURN - rest) / secs; t.vsq = 7f
    }

    /** Low and flat down the street, so that it meets the next one. */
    private fun fire(t: Thing) {
        val k = if (t.by == Grade.GREAT) 0.84f else if (t.by == Grade.CLUTCH) 1.2f else 1f
        t.vx = Tuning.SHOT * k * (0.75f + 0.25f * pace) + 3f * t.seed; t.vy = 8.5f + 2.5f * t.seed; t.vz = 0f; t.ax = 0f; t.az = 1f; t.spin = -6.5f - 3f * t.seed; t.shot = true; t.next = t.by; t.until = time + 2.5f; t.air = 0f; t.vsq = 7f
    }

    /** Anything that flies really hits what stands in its way, and hands over its push. What gets enough of it flies too, and can hit the next. */
    private fun clash() {
        val n = sky.size
        for (i in 0 until n) {
            val a = sky[i]; if (a.air < 0.05f) continue
            val c = abs(Exact.sin(a.turn + 1.5707964f)); val q = abs(Exact.sin(a.turn)); val k = a.size * 0.5f; val high = k * (c * a.h + q * a.w); val side = k * (c * a.w + q * a.h); val ex = k * a.w + (side - k * a.w) * abs(a.az); val ez = k * a.w + (side - k * a.w) * abs(a.ax); val cy = a.y + a.h * k
            for (t in things) {
                val dx = a.x - t.x; if (dx > 9f || dx < -9f || t.state != Thing.State.STAND || t.boss) continue
                val px = ex + t.w * 0.5f - abs(dx); if (px <= 0f) continue; val dz = a.z - t.z; val pz = ez + t.w * 0.5f - abs(dz); if (pz <= 0f) continue; val py = t.y + t.h - (cy - high); if (py <= 0f) continue
                // the way out is the shortest one: over the roof, or off one of the walls
                var nx = 0f; var ny = 0f; var nz = 0f; if (py < px && py < pz) ny = 1f else if (px < pz) nx = if (dx > 0f) 1f else -1f else nz = if (dz > 0f) 1f else -1f
                val vn = a.vx * nx + (a.vy - t.vy) * ny + a.vz * nz; if (vn >= 0f) continue
                val ma = a.mass; val mt = t.mass; val j = -(1f + Tuning.SPRINGY) * vn * ma * mt / (ma + mt); val s = min(j / mt, 44f)
                a.vx += nx * j / ma; a.vy += ny * j / ma; a.vz += nz * j / ma; a.x += nx * px; a.y += ny * py; a.z += nz * pz; a.vsq = -6f; val first = a.shot; a.shot = false
                if (nx != 0f) { a.vy = max(a.vy, 7f); a.vz += 5f; if (first) { a.next = a.by; a.until = time + 2.5f } }
                // a roof is ground like any other: it is thrown again, bounces once, or breaks
                var broken = false; if (ny > 0f) { val g = if (a.until > time) a.next else null; val foot = a.y + a.h * k - high; if (g != null) { toss(a, g, foot); a.touched = 0; events += Event(Ev.KICK, a.x, foot, a.z, a.h, a, g) } else if (a.touched == 0) { a.touched = 1; toss(a, null, foot); events += Event(Ev.BOUNCE, a.x, foot, a.z, a.h, a) } else broken = true }
                if (s > Tuning.LOOSE * (1f + 0.5f * t.heavy)) knock(t, a, -nx * s, -nz * s, if (ny > 0f) 0.72f * s + 3f else if ((t.seed * 7f) % 1f < 0.45f) 0.20f * s + 4.5f else 0.35f * s + 10f, nx != 0f) else { if (s > 2f) { t.rock = 1f; t.vsq -= 0.5f * s }; if (ny == 0f) events += Event(Ev.BONK, (a.x + t.x) * 0.5f, cy, (a.z + t.z) * 0.5f, s, t) }
                if (broken) { a.state = Thing.State.GONE; events += Event(Ev.LOST, a.x, cy - high, a.z, a.h, a) }
                break
            }
        }
        sky.removeAll { it.state == Thing.State.GONE }
    }

    private fun knock(t: Thing, by: Thing, vx: Float, vz: Float, vy: Float, flat: Boolean) {
        chain++; link = Tuning.LINK; bestChain = max(bestChain, chain); thrown++; val g = if (by.by == Grade.CLUTCH) Grade.PERFECT else by.by; val pay = max(1, g.times) * min(10, chain); score += pay; gained = pay; t.by = g
        val hx = t.x; val hy = min(by.y + by.h * by.size * 0.5f, t.y + t.h); if (t.lane) cleared = true
        if (sky.size >= Tuning.FULL) { t.state = Thing.State.GONE; events += Event(Ev.BURST, t.x, t.y + t.h * 0.5f, t.z, 1f, t) }
        else {
            t.state = Thing.State.AIR; t.touched = 0; t.turn = 0f; t.air = 0f; slot++; joined++; t.ox = 3.5f + ((slot * 0.618034f) % 1f) * 14f; t.oz = 5f + ((slot * 0.7548777f) % 1f) * 16f
            t.vx = vx; t.vy = min(24f, vy); t.vz = vz; t.vsq = 7f; t.next = g; t.until = time + 2.5f; t.shot = flat; sky += t
            // it turns the way it was pushed
            val l = sqrt(vx * vx + vz * vz); if (l > 2f) { t.ax = -vz / l; t.az = vx / l; t.spin = -min(8f, 2.5f + l * 0.2f) } else { t.ax = 0f; t.az = 1f; t.spin = if (t.seed < 0.5f) 2.6f else -2.6f }
        }
        events += Event(Ev.CHAIN, hx, hy, (t.z + by.z) * 0.5f, pay.toFloat(), t, g, chain)
    }

    private fun throwUp(t: Thing) {
        t.state = Thing.State.AIR; t.touched = 0; t.turn = 0f; slot++; joined++
        t.ox = 3.5f + ((slot * 0.618034f) % 1f) * (8f + min(8f, sky.size * 0.3f)); t.oz = 5f + ((slot * 0.7548777f) % 1f) * (7f + min(12f, sky.size * 0.4f))
        val q = dice.of(0f, 6.28f); t.ax = Exact.sin(q + 1.5708f); t.az = Exact.sin(q); if (t.lane && !big && (t.by == Grade.CLUTCH || t.by == Grade.PERFECT && t.seed > 0.40f || t.by == Grade.GREAT && t.seed > 0.75f)) fire(t) else toss(t, t.by, floor(t.x, t.z)); sky += t; thrown++
        score += t.by.times; gained += t.by.times; events += Event(if (t.lane) Ev.THROW else Ev.JOIN, t.x, t.y, t.z, t.heavy, t, t.by, sky.size)
    }

    // ---------------------------------------------------------------- the giant

    private var bossFrom = 1f
    private fun grow() {
        giant = Tuning.GIANT; skies++; cleared = false; events += Event(Ev.GIANT, x, y, 0f, 0f, null, null, skies); for (t in sky) { t.touched = 0; t.next = null; t.shot = false }
        val v = Tuning.RUN * pace * Tuning.STOMP; val w = 8.5f; val at = x + min(108f, v * Tuning.GIANT); val b = Thing(Thing.Kind.TOWER, at, 0f, 31f + 1.5f * min(6, skies), w, dice.next(), 1f); b.boss = true; boss = b; bossFrom = at - x
        // nothing stands in its shadow, and behind it the road is free for a while
        for (t in things) if (t.lane && t.state == Thing.State.STAND && t.x > at - w * 0.5f - 15f && t.x < at + w + after()) t.state = Thing.State.GONE
        things += b; events += Event(Ev.BOSS, at, 0f, 0f, 0f, b)
    }
    private fun after() = Tuning.RUN * pace * 1.9f

    /** The giant has it by the roots. */
    private fun take(b: Thing, g: Grade) {
        last = g; grade = g; b.by = g; b.state = Thing.State.AIR; b.air = 0f; b.vy = 25f; b.vx = Tuning.RUN * pace * 1.15f; b.vz = 13f; b.ax = 0.35f; b.az = 0.94f; b.spin = -1.7f; b.vsq = 9f; thrown++
        ground.slam(x, 13f); events += Event(Ev.SLAM, x, y, 0f, 2.2f, b, g, sky.size); events += Event(Ev.RIP, b.x, b.y, 0f, 0f, b, g)
    }
    private fun rip(b: Thing, dt: Float) {
        spring(b, dt); b.air += dt; b.vy -= Tuning.FALL * dt; b.x += b.vx * dt; b.y += b.vy * dt; b.z += b.vz * dt; b.turn += b.spin * dt
        if (b.air > 1.35f) shrink()
    }

    /** The sky full of buildings is paid out, and the road ahead is free for a moment. How well you took the boss decides what it is worth. */
    private fun shrink() {
        val b = boss; giant = 0f; val n = sky.size + 10; val pay = n * 5L * skies * (b?.by?.times ?: 1); score += pay; gained = pay.toInt()
        for (t in sky) { t.state = Thing.State.GONE; events += Event(Ev.BURST, t.x, t.y, t.z, 1f, t) }; sky.clear()
        if (b != null) { b.state = Thing.State.GONE; events += Event(Ev.BURST, b.x, b.y + b.h * 0.5f, b.z, 2f, b) }; boss = null; near = 0; chain = 0; cities++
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
            val most = 1f - exp(-max(0f, laneAt - 140f) / 1000f); val heavy = if (beats < 1.5f) dice.of(0f, 0.55f) * most else if (dice.next() < 0.35f) most else dice.of(0.1f, 0.8f) * most
            val w = 2.6f + 2.6f * heavy + dice.of(0f, 0.5f); val t = Thing(Thing.Kind.TOWER, laneAt + w * 0.5f, 0f, 8.6f + 8.5f * heavy + dice.of(0f, 2.4f), w, dice.next(), heavy); laneAt += w
            // later some houses have legs and come to meet you
            if (laneAt > 520f && beats >= 2f && dice.next() < 0.22f) t.walks = 1f
            if (boss.let { it == null || laneAt < it.x - it.w * 0.5f - 15f || laneAt - w > it.x + it.w + after() }) things += t
        }
        while (cityAt < far + 22f) {
            for (k in 0..2) { val q = scenery.next(); val z = 6.5f + q * q * 46f; val s = scenery.next(); val tall = 1.1f + s * s * 8.5f * (0.30f + 0.70f * min(1f, z / 26f)); val w = scenery.of(1.3f, 2.7f); if (scenery.next() < 0.80f) things += Thing(Thing.Kind.CITY, cityAt + scenery.of(-0.9f, 0.9f), z, tall, w, scenery.next()) }
            if (scenery.next() < 0.30f) things += Thing(Thing.Kind.CITY, cityAt, -scenery.of(4.5f, 8f), scenery.of(0.7f, 1.3f), scenery.of(0.8f, 1.3f), scenery.next())
            cityAt += 2.9f
        }
        if ((time * 120).toInt() % 30 == 0) things.removeAll { it.x < x - 26f && it.state != Thing.State.AIR || it.state == Thing.State.GONE }
    }

    private fun pick(at: Float): FloatArray { val lvl = min(PHRASES.size - 1, (at / 230f).toInt()); return PHRASES[min(lvl, (dice.next() * (lvl + 1.6f)).toInt())] }

    /** The front is an arc: away from the road the wave comes later and lower. */
    fun lag(z: Float) = kotlin.math.sqrt(z * z + 210f) - 14.49f
    fun part(z: Float) = 1f / (1f + z * z / 1300f)
    fun floor(x: Float, z: Float) = ground.height(x + lag(z)) * part(z)

    /** What stands rides on the ground, and hops when it drops away under it. */
    private fun stand(dt: Float) {
        for (t in things) {
            if (t.state == Thing.State.GONE || t.state == Thing.State.AIR) continue
            if (t.boss) { t.air += dt; t.y = floor(t.x, t.z) * 0.3f - t.h * max(0f, 1f - t.air / 0.9f); spring(t, dt); continue }          // it comes up out of the ground
            if (t.state == Thing.State.HIT && time >= t.at) { throwUp(t); continue }
            val f = floor(t.x, t.z)
            // the jelly gives way under it for a moment and then carries it, so nothing is ever moved without a push from below
            val deep = f - t.y
            if (deep >= 0f) {
                if (!t.down && t.vy < -4f) t.vsq -= 0.5f * min(14f, -t.vy); t.down = true
                val want = (deep * 420f - (t.vy - ground.speed(t.x + lag(t.z)) * part(t.z)) * 26f).coerceIn(-60f, 520f); t.vy += want * dt - (if (deep < 0.02f) 0f else 0f); if (t.vy > 13f) t.vy = 13f
                if (abs(deep) < 0.05f && abs(t.vy) < 0.6f) { t.y = f; t.vy = 0f }
                if (t.walks > 0f && t.state == Thing.State.STAND && !dead && t.x - x < 60f && deep < 0.3f) { t.vy = 6.2f; t.vsq = 5f; t.down = false }
            } else { t.down = false; t.vy -= 26f * dt }
            if (t.walks > 0f && t.state == Thing.State.STAND && !dead && t.x - x < 60f) t.x -= 3.2f * dt
            t.y += t.vy * dt; if (t.y < f - 1.6f) t.y = f - 1.6f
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
            } else t.vy -= Tuning.FALL * dt
            t.x += t.vx * dt; t.y += t.vy * dt; t.z += t.vz * dt
            // y is where its foot would be if it stood; what touches first is its lowest corner
            val f = floor(t.x, t.z); val low = t.y + t.h * t.size * 0.5f - under(t)
            if (!big && low < f && t.vy < 0f) {
                t.y += f - low; t.vsq = -9f; t.shot = false
                if (t.next != null && t.until > time && !dead) { val g = t.next!!; toss(t, g, f); events += Event(Ev.KICK, t.x, f, t.z, t.h, t, g) }
                else if (t.touched == 0 && !dead) { t.touched = 1; toss(t, null, f); events += Event(Ev.BOUNCE, t.x, f, t.z, t.h, t); i++; continue }
                else { t.state = Thing.State.GONE; events += Event(Ev.LOST, t.x, f, t.z, t.h, t); sky.removeAt(i); continue }
                t.touched = 0
            }
            i++
        }
    }

    private fun touch() {
        for (t in things) {
            if (!t.lane || t.state != Thing.State.STAND || abs(t.x - x) > 12f) continue
            if (gap(t) > 0f || t.x + t.w * 0.5f < x) continue
            if (t.boss) { take(t, Grade.OK); mode = Mode.CONTACT; clock = 0f; return }
            if (big) { t.by = Grade.PERFECT; throwUp(t); events += Event(Ev.BURST, t.x, y, 0f, 0f, t); continue }
            mode = Mode.WALL; clock = 0f; kept = -1f; killer = t; x = t.x - t.w * 0.5f - r; events += Event(Ev.WALL, x + r, y, 0f, 0f, t); return
        }
    }

    private fun die(t: Thing) { mode = Mode.DEAD; death = if (t.failed) Death.SOON else if (slams == 0) Death.NOTHING else Death.LATE; for (s in sky) { s.touched = 1; s.next = null }; events += Event(Ev.DIE, x + r, y, 0f, 0f, t) }

    companion object {
        private const val TURN = 6.2831855f
        /** Gaps between buildings, in beats. A run is a string of these, so your slams play drums. */
        private val OPEN = floatArrayOf(2f, 2f, 2f, 2f, 2f)
        private val PHRASES = arrayOf(floatArrayOf(2f, 2f, 2f, 3f), floatArrayOf(2f, 2f, 1.5f, 1.5f, 3f), floatArrayOf(2f, 1f, 2f, 1f, 3f), floatArrayOf(1.5f, 1.5f, 1f, 2f, 2f), floatArrayOf(3f, 1f, 1f, 3f, 1f), floatArrayOf(1f, 1f, 2f, 1f, 1f, 3f), floatArrayOf(1.5f, 1.5f, 1f, 1.5f, 1.5f, 1f, 2.5f), floatArrayOf(1f, 1f, 1f, 1f, 3f), floatArrayOf(4f, 1f, 1f, 1f, 1.5f, 1.5f, 1f))
    }
}
