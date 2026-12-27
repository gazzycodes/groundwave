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

enum class Grade { START, PERFECT, EARLY, LATE, MISS, NOVA }
enum class Ev { SLAM, LAUNCH, THROW, SMASH, LAND, KILL, NEAR, DIE, SWARM, BOUNCE, NOVA_READY, REGION }
enum class Death(val word: String) { TOWER("HIT A TOWER"), EYE("HIT A MINE"), BUG("CAUGHT BY THE SWARM") }
class Event(val type: Ev, val x: Float, val y: Float, val z: Float, val k: Float = 0f, val thing: Thing? = null, val grade: Grade? = null)

/** A tower, a mine or a creature. [need] is how tall a wave must be to throw it. */
class Thing(val kind: Kind, val x0: Float, val z: Float, val need: Float, val h: Float, val w: Float, val seed: Float) {
    enum class Kind { TOWER, CITY, EYE, BUG }
    enum class State { STAND, AIR, GONE }
    var state = State.STAND
    var x = x0; var y = 0f; var vx = 0f; var vy = 0f; var vz = 0f; var zz = z
    /** Turning: an axis in the ground plane and an angle. */
    var ax = 0f; var az = 1f; var turn = 0f; var spin = 0f; var air = 0f
    /** The tallest the ground has been under it. */
    var felt = 0f; var passed = false
    val lane get() = kind != Kind.CITY
}

/** The rules, with no graphics and no sound. One input: a tap. */
class Sim(val seed: Long = 1L) {
    enum class Mode { FALL, SLAM, CONTACT, DEAD }
    private val dice = Dice(seed); private val scenery = Dice(seed xor 0x5DEECE66DL)
    val ground = Ground()
    val things = ArrayList<Thing>(700)
    val events = ArrayList<Event>()

    var x = 0f; var y = 9f; var vx = Tuning.WAVE; var vy = 0f
    var px = 0f; var py = 9f
    var mode = Mode.FALL; private set
    var time = 0f; private set
    val dead get() = mode == Mode.DEAD
    var death: Death? = null; private set
    var killer: Thing? = null; private set
    /** What the wave measured when you died, for the words on the result. */
    var lastWave = 0f; private set

    var score = 0L; private set
    var streak = 0; private set          // slams in a row that fed the wave
    var perfects = 0; private set        // perfect ones in a row
    var bestStreak = 0; private set
    var slams = 0; private set; var perfectSlams = 0; private set; var thrown = 0; private set; var smashed = 0; private set; var tallest = 0f; private set; var kills = 0; private set
    val multiplier get() = 1 + min(9, streak)
    val distance get() = max(0f, x)
    /** How hard it is, from 0 upwards. 1 is where most runs have ended. */
    val danger get() = distance / 1500f

    // the wave you ride
    var waveX = Float.NaN; private set; var waveH = 0f; private set
    val hasWave get() = !waveX.isNaN()
    /** Where the next slam should land. */
    val pocket get() = waveX - Tuning.POCKET
    /** Where you would land if you tapped right now, and how long it would take. */
    var landX = 0f; private set; var landT = 0f; private set
    /** How far that is from the sweet spot: negative is behind it, so still too early. */
    val aim get() = if (hasWave) landX - pocket else Float.NaN
    val novaReady get() = perfects >= Tuning.STREAK

    private var contact = 0f; private var pace = 1f; private var grade = Grade.START; private var hitX = 0f; private var laneAt = 74f; private var cityAt = -30f; private var began = false; private var wallsSince = 0
    var last: Grade? = null; private set
    var slowIn = 0f

    private fun lerp(a: Float, b: Float, k: Float) = a + (b - a) * k.coerceIn(0f, 1f)
    private val faster get() = 1f + Tuning.FASTER * (1f - exp(-distance / Tuning.RAMP))
    val cruise get() = (Tuning.WAVE + Tuning.CHASE) * faster

    init { ground.c = Tuning.WAVE; build(); land() }

    /** The first tap of a run drops you, every later one slams you. Returns false when it did nothing. */
    fun tap(): Boolean {
        if (mode != Mode.FALL) return false
        if (y - ground.height(x) < Tuning.R + 0.25f) return false
        mode = Mode.SLAM; vy = min(vy, 0f) - Tuning.SLAM * 0.55f; began = true
        return true
    }

    fun step() {
        val dt = Tuning.DT
        if (mode == Mode.DEAD) { ground.step(x); fly(dt); return }
        time += dt; px = x; py = y
        ground.c = Tuning.WAVE * faster
        ground.step(x)
        val g = ground.height(x)
        when (mode) {
            Mode.FALL -> {
                pace += (1f - pace) * (1f - exp(-dt / 0.24f)); vx = cruise * pace
                vy -= Tuning.GRAVITY * dt; x += vx * dt; y += vy * dt
                if (y < ground.height(x) + Tuning.R) bounce()
            }
            Mode.SLAM -> {
                vy = max(vy - 420f * dt, -Tuning.SLAM); x += vx * dt; y += vy * dt
                if (y < ground.height(x) + Tuning.R) hit()
            }
            Mode.CONTACT -> {
                contact += dt; val k = (contact / Tuning.CONTACT).coerceAtMost(1f)
                pace = 0.10f + 0.42f * k * k; vx = cruise * pace; x += vx * dt
                y = ground.height(x) + Tuning.R - 0.5f * kotlin.math.sin(3.1416f * k)
                if (contact >= Tuning.CONTACT) launch()
            }
            Mode.DEAD -> {}
        }
        wave(); land(); build(); throwing(g); fly(dt); touch()
        for (t in things) if (!t.passed && t.lane && t.x0 < x - 1f) { t.passed = true }
        if (tallest < waveH) tallest = waveH
        val d = (distance / 10f).toInt(); if (d > walked) { score += (d - walked) * multiplier.toLong(); walked = d }
    }
    private var walked = 0

    /** Falls without a slam: a weak, lazy bounce. The wave gets nothing. Coming up its back too fast throws you off it like a ramp. */
    private fun bounce() {
        val up = ground.speed(x) + vx * ground.slope(x); y = ground.height(x) + Tuning.R
        val rel = up - vy; vy = max(up * 0.92f, up + rel * 0.48f).coerceIn(5f, 19f)
        if (time - bounced > 0.25f) { streak = 0; perfects = 0; last = Grade.MISS; events += Event(Ev.BOUNCE, x, y, 0f, rel) }
        bounced = time
    }
    private var bounced = -1f

    private fun hit() {
        y = ground.height(x) + Tuning.R; hitX = x; slams++
        val e = if (hasWave) x - pocket else Float.NaN; val off = abs(e)
        val nova = novaReady
        grade = when { !hasWave -> if (slams == 1) Grade.START else Grade.MISS; off < Tuning.PERFECT -> if (nova) Grade.NOVA else Grade.PERFECT; off < Tuning.GOOD -> if (e < 0) Grade.EARLY else Grade.LATE; else -> Grade.MISS }
        val from = (top - y).coerceIn(0f, 14f)
        val force = Tuning.STRENGTH * (0.62f + 0.38f * min(1.6f, from / 6f)) * when (grade) { Grade.START -> 1.55f; Grade.PERFECT -> 1.32f; Grade.NOVA -> 2.3f; Grade.EARLY, Grade.LATE -> 0.86f; Grade.MISS -> 0.8f }
        ground.slam(x, force)
        when (grade) {
            Grade.PERFECT, Grade.NOVA -> { streak++; perfects++; perfectSlams++ }
            Grade.EARLY, Grade.LATE -> { streak++; perfects = 0 }
            Grade.START -> {}
            Grade.MISS -> { streak = 0; perfects = 0 }
        }
        if (grade == Grade.NOVA) perfects = 0
        if (perfects == Tuning.STREAK) events += Event(Ev.NOVA_READY, x, y, 0f)
        bestStreak = max(bestStreak, streak); last = grade; force0 = force
        val pts = when (grade) { Grade.NOVA -> 250; Grade.PERFECT -> 50; Grade.EARLY, Grade.LATE -> 15; else -> 0 }
        score += pts.toLong() * multiplier
        mode = Mode.CONTACT; contact = 0f
        events += Event(Ev.SLAM, x, y, 0f, force, null, grade)
        // whatever crawls where a meteor lands is gone
        for (t in things) if (t.state == Thing.State.STAND && t.kind == Thing.Kind.BUG && abs(t.x - x) < 3.2f) uproot(t, 9f)
    }
    private var force0 = 0f; private var top = 9f

    private fun launch() {
        val g = when (grade) { Grade.NOVA -> 6f; Grade.PERFECT -> 2.6f; Grade.START -> 2f; Grade.MISS -> -1.4f; else -> 0.8f }
        val near = if (hasWave && waveX - x < 16f) waveH else force0
        vy = Tuning.LAUNCH + Tuning.LIFT * near.coerceIn(0f, 7.5f) + g
        mode = Mode.FALL; top = y; events += Event(Ev.LAUNCH, x, y, 0f, vy)
    }

    /** Finds the wave you are chasing: the tallest one near you, and it sticks to the one it had. */
    private fun wave() {
        if (mode == Mode.FALL || mode == Mode.CONTACT) top = max(top, y); if (mode == Mode.CONTACT) top = y
        val a = x - 1.5f; val b = x + 24f
        var w = Float.NaN
        if (hasWave) { val guess = waveX + ground.speedAt(waveX) * Tuning.DT; if (guess > a) { w = ground.top(guess - 1.6f, guess + 1.6f, 0.35f); if (w > b) w = Float.NaN } }
        val t = ground.top(a, b, 0.55f)
        if (!t.isNaN() && (w.isNaN() || ground.height(t) > ground.height(w) * 1.12f)) w = t
        waveX = w; waveH = if (w.isNaN()) 0f else ground.height(w)
    }

    private fun land() {
        // a few rounds are enough: the ground under you hardly moves in a tenth of a second
        var t = 0f; val v0 = min(vy, 0f) - Tuning.SLAM * 0.55f; val full = (Tuning.SLAM + v0) / 420f
        val h = y - Tuning.R
        repeat(3) {
            val fall = max(0f, h - ground.height(x + vx * t))
            val d1 = -v0 * full + 210f * full * full          // metres until full speed
            t = if (fall < d1) (v0 + sqrt(v0 * v0 + 840f * fall)) / 420f else full + (fall - d1) / Tuning.SLAM
        }
        landT = t; landX = x + vx * t + 0f; landX -= (if (hasWave) ground.speedAt(waveX) else ground.c) * t          // seen from the wave, which moves on while you fall
        landX += 0f
    }

    // ---------------------------------------------------------------- the world

    /** How tall a wave the towers ask for, at this distance. */
    private fun ask(at: Float): Float { val d = at / 1500f; return 0.75f + 5.3f * (1f - exp(-d * 1.05f)) + 0.35f * d }

    private fun build() {
        val far = x + 122f
        while (laneAt < far) {
            val d = laneAt / 1500f; val most = ask(laneAt)
            val need = (if (dice.next() < 0.30f) most else dice.of(0.45f, 0.86f) * most).coerceIn(0.6f, 6.9f)
            val row = if (d > 0.35f && dice.next() < 0.30f) 2 + (dice.next() * 1.6f).toInt() else 1
            for (i in 0 until row) things += Thing(Thing.Kind.TOWER, laneAt + i * 3.1f, 0f, need, 2.6f + need * 1.75f + dice.of(0f, 0.8f), 1.35f + need * 0.16f, dice.next())
            val gap = dice.of(27f, 47f) * lerp(1.05f, 0.82f, d)
            // creatures between the towers, and mines above them later on
            if (laneAt > 170f && dice.next() < 0.42f) { val at = laneAt + gap * 0.5f; for (i in 0..5) things += Thing(Thing.Kind.BUG, at + (i % 3 - 1) * 1.5f + dice.of(-0.3f, 0.3f), dice.of(-1.6f, 1.8f) + i / 3 * 1.4f, 0.5f, 0.9f, 0.9f, dice.next()) }
            if (laneAt > 520f && dice.next() < lerp(0.18f, 0.48f, d - 0.3f)) { val at = laneAt + gap * dice.of(0.3f, 0.7f); things += Thing(Thing.Kind.EYE, at, 0f, 99f, dice.of(6.5f, 11.5f), 1.1f, dice.next()) }
            laneAt += gap + (row - 1) * 3.1f
        }
        while (cityAt < far + 26f) {
            for (k in 0..2) { val q = scenery.next(); val z = 5.5f + q * q * 52f; val s = scenery.next(); val tall = 1.2f + s * s * s * 9f * (0.4f + 0.6f * min(1f, z / 20f)); if (scenery.next() < 0.82f) things += Thing(Thing.Kind.CITY, cityAt + scenery.of(-0.9f, 0.9f), z, 0.5f + tall * 0.30f, tall, scenery.of(0.7f, 1.7f), scenery.next()) }
            if (scenery.next() < 0.22f) things += Thing(Thing.Kind.CITY, cityAt, -scenery.of(4.5f, 9f), 0.5f, scenery.of(0.4f, 1.3f), scenery.of(0.6f, 1.3f), scenery.next())
            cityAt += 1.9f
        }
        if (things.isNotEmpty() && (time * 120).toInt() % 30 == 0) things.removeAll { it.x < x - 34f || it.state == Thing.State.GONE }
    }

    /** The front is an arc: away from your lane the wave comes later and lower. */
    fun lag(z: Float) = sqrt(z * z + 210f) - 14.49f
    fun part(z: Float) = 1f / (1f + z * z / 1700f)
    fun floor(x: Float, z: Float) = ground.height(x + lag(z)) * part(z)

    private fun throwing(under: Float) {
        for (t in things) {
            if (t.state != Thing.State.STAND) continue
            if (t.kind == Thing.Kind.EYE) { t.y = ground.height(t.x) * 0.25f + t.h + 0.7f * kotlin.math.sin(time * 1.7f + t.seed * 6.28f); continue }
            if (t.kind == Thing.Kind.BUG && t.x < x + 60f) t.x -= 2.6f * Tuning.DT
            t.y = floor(t.x, t.zz); if (t.y > t.felt) t.felt = t.y
            if (t.y > t.need * part(t.zz)) uproot(t, ground.speed(t.x + lag(t.zz)) * part(t.zz))
        }
    }

    private fun uproot(t: Thing, up: Float) {
        t.state = Thing.State.AIR
        val r = if (t.kind == Thing.Kind.TOWER) dice else scenery
        t.vy = max(4f, up) * 1.05f + r.of(5f, 11f) + (if (t.kind == Thing.Kind.BUG) 5f else 0f); t.vx = ground.c * r.of(0.45f, 1.05f); t.vz = if (t.kind == Thing.Kind.TOWER) r.of(-1.5f, 3f) else r.of(-1f, 3.5f)
        val q = r.of(0f, 6.28f); t.ax = kotlin.math.cos(q); t.az = kotlin.math.sin(q); t.spin = r.of(1.5f, 5.5f) * (if (r.next() < 0.5f) -1 else 1)
        if (t.kind == Thing.Kind.TOWER) { thrown++; score += (10f + t.need * 8f).toLong() * multiplier; events += Event(Ev.THROW, t.x, t.y, t.zz, t.need, t) }
        else if (t.kind == Thing.Kind.BUG) { thrown++; score += 4L * multiplier; events += Event(Ev.SWARM, t.x, t.y, t.zz, 0f, t) }
        else { score += 1; events += Event(Ev.THROW, t.x, t.y, t.zz, t.need, t) }
    }

    private fun fly(dt: Float) {
        for (t in things) {
            if (t.state != Thing.State.AIR) continue
            t.air += dt; t.vy -= 17f * dt; t.x += t.vx * dt; t.y += t.vy * dt; t.zz += t.vz * dt; t.turn += t.spin * dt
            if (t.vy < 0f && t.y < floor(t.x, t.zz) + 0.2f) { t.state = Thing.State.GONE; events += Event(Ev.LAND, t.x, t.y, t.zz, t.h, t) }
        }
    }

    private fun touch() {
        for (t in things) {
            if (!t.lane || t.state == Thing.State.GONE || abs(t.x - x) > 7f) continue
            if (t.state == Thing.State.AIR) {
                if (abs(t.zz) < 2.2f && t.air > 0.06f) { val dx = t.x - x; val dy = t.y + t.h * 0.3f - y; val r = Tuning.R + 0.55f * max(t.w, t.h * 0.42f); if (dx * dx + dy * dy < r * r) { t.state = Thing.State.GONE; smashed++; score += 25L * multiplier; events += Event(Ev.SMASH, t.x, t.y, t.zz, t.h, t) } }
                continue
            }
            when (t.kind) {
                Thing.Kind.TOWER -> { val top = t.y + t.h; val dx = abs(t.x - x) - t.w * 0.5f; if (dx < Tuning.R * 0.75f && y - Tuning.R * 0.6f < top) die(Death.TOWER, t) else if (!t.passed && t.x < x && t.x > x - 1f) { events += Event(Ev.NEAR, x, y, 0f, y - top, t); score += 20L * multiplier } }
                Thing.Kind.EYE -> { val dx = t.x - x; val dy = t.y - y; val slam = mode == Mode.SLAM; val r = Tuning.R + t.w * (if (slam) 1.7f else 0.8f); if (dx * dx + dy * dy < r * r) { if (slam) { t.state = Thing.State.GONE; kills++; score += 100L * multiplier; events += Event(Ev.KILL, t.x, t.y, 0f, 1f, t) } else die(Death.EYE, t) } }
                Thing.Kind.BUG -> if (mode == Mode.FALL && abs(t.zz) < 1.3f && abs(t.x - x) < 0.9f && y - t.y < Tuning.R + 0.5f) die(Death.BUG, t)
                else -> {}
            }
            if (dead) return
        }
    }

    private fun die(d: Death, t: Thing) { mode = Mode.DEAD; death = d; killer = t; lastWave = max(waveH, t.felt); events += Event(Ev.DIE, x, y, 0f, 0f, t) }
}
