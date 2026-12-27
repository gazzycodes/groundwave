package com.uruj.groundwave.gfx

import com.uruj.groundwave.sim.*
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Everything that is only for the eye: camera, slow motion, splashes, confetti. It never changes the rules. */
class Fx {
    var time = 0f; private set
    /** How fast the world runs. Hit-stop and slow motion live here. */
    var speed = 1f; private set
    private var stop = 0f; private var slow = 0f; private var slowTo = 1f; private var ease = 1f
    var shakeOn = true
    private val r = java.util.Random(5)
    private fun rnd(a: Float, b: Float) = a + (b - a) * r.nextFloat()

    var world: World = Toy
    /** Which hour it is in this world, and the one it is turning into. */
    var mood = 0f; private var moodTo = 0f
    val pal = Array(9) { FloatArray(3) }; var night = 0f

    // camera
    var ex = 0f; var ey = 0f; var ez = 0f; var tx = 0f; var ty = 0f; var tz = 0f; var fov = 50f; var roll = 0f
    private var cy = 5f; private var far = 1f; private var shake = 0f; private var ready = false; private var lx = 0f; private var tower = 0f
    /** 0 while playing, 1 in the menu: the camera drifts round you. */
    var menu = 0f
    /** A camera set by hand, seen from the ball: where it stands, where it looks, how wide. For the icon. */
    var stage: FloatArray? = null
    var zoom = 0f; private var zoomTo = 0f

    var flash = 0f; val flashColor = floatArrayOf(1f, 1f, 1f); var fringe = 0f; var grey = 0f; var ball = 1f
    /** The ball's own squash, a spring: over 0 is long, under 0 is flat. */
    var sq = 0f; private var vsq = 0f; var blink = 0f; var fear = 0f
    /** The bright column a slam leaves behind: where, from what height, and how fresh. */
    var beamX = 0f; var beamY = 0f; var beamTo = 0f; var beam = 0f

    class Ring { var x = 0f; var z = 0f; var y = 0f; var r = 0f; var k = 0f; var v = 0f }
    val rings = Array(4) { Ring() }; private var ringAt = 0
    val burns = Array(4) { Ring() }; private var burnAt = 0
    val shocks = Array(3) { Ring() }; private var shockAt = 0

    companion object { const val MOST = 700; const val PIECES = 460; const val TRAIL = 54 }
    val sp = FloatArray(MOST * 14); var sparks = 0; private set      // x y z  vx vy vz  size life max  r g b  shape pull
    val pc = FloatArray(PIECES * 19); var pieces = 0; private set    // x y z vx vy vz  w h d  ax az turn spin  r g b  life max mesh
    val trail = FloatArray(TRAIL * 4); var trailAt = 0; var trailN = 0

    private fun spark(x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, size: Float, life: Float, c: FloatArray, k: Float = 1f, shape: Float = 8f, pull: Float = 1f) {
        val i = (if (sparks < MOST) sparks++ else r.nextInt(MOST)) * 14
        sp[i] = x; sp[i + 1] = y; sp[i + 2] = z; sp[i + 3] = vx; sp[i + 4] = vy; sp[i + 5] = vz; sp[i + 6] = size; sp[i + 7] = life; sp[i + 8] = life; sp[i + 9] = c[0] * k; sp[i + 10] = c[1] * k; sp[i + 11] = c[2] * k; sp[i + 12] = shape; sp[i + 13] = pull
    }
    private fun piece(x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, w: Float, h: Float, d: Float, c: FloatArray, life: Float, mesh: Int = 0) {
        val i = (if (pieces < PIECES) pieces++ else r.nextInt(PIECES)) * 19; val a = rnd(0f, 6.28f)
        pc[i] = x; pc[i + 1] = y; pc[i + 2] = z; pc[i + 3] = vx; pc[i + 4] = vy; pc[i + 5] = vz; pc[i + 6] = w; pc[i + 7] = h; pc[i + 8] = d; pc[i + 9] = cos(a); pc[i + 10] = sin(a); pc[i + 11] = rnd(0f, 6f); pc[i + 12] = rnd(-11f, 11f); pc[i + 13] = c[0]; pc[i + 14] = c[1]; pc[i + 15] = c[2]; pc[i + 16] = life; pc[i + 17] = life; pc[i + 18] = mesh.toFloat()
    }

    fun reset(s: Sim) {
        sparks = 0; pieces = 0; trailN = 0; rings.forEach { it.k = 0f }; burns.forEach { it.k = 0f }; shocks.forEach { it.k = 0f }
        stop = 0f; slow = 0f; ease = 1f; speed = 1f; flash = 0f; grey = 0f; ball = 1f; zoom = 0f; zoomTo = 0f; shake = 0f; fringe = 0f; ready = false; tower = 0f; beam = 0f; sq = 0f; vsq = 0f; fear = 0f; mood = 0f; moodTo = 0f; paint(); camera(s, 0f, 1f)
    }
    private fun paint() {
        val m = world.moods; val a = m[mood.toInt() % m.size]; val b = m[(mood.toInt() + 1) % m.size]; val k = (mood - mood.toInt()).let { it * it * (3 - 2 * it) }
        for (i in pal.indices) for (j in 0..2) pal[i][j] = a.all[i][j] + (b.all[i][j] - a.all[i][j]) * k; night = a.night + (b.night - a.night) * k
    }

    fun stomp(s: Sim) { shake = max(shake, 0.32f); vsq -= 7f; ring(s.x + 2f, 0f, 0.20f, 24f) }
    fun slowmo(to: Float, secs: Float) { slowTo = to; slow = secs }
    private fun ring(x: Float, z: Float, k: Float, v: Float) { val q = rings[ringAt++ and 3]; q.x = x; q.z = z; q.r = 0.4f; q.k = k; q.v = v }
    private fun burn(x: Float, z: Float, k: Float, v: Float) { val q = burns[burnAt++ and 3]; q.x = x; q.z = z; q.r = 0.3f; q.k = k; q.v = v }
    private fun shock(x: Float, y: Float, z: Float, k: Float, v: Float) { val q = shocks[shockAt++ % 3]; q.x = x; q.y = y; q.z = z; q.r = 0.01f; q.k = k; q.v = v }
    private fun light(k: Float, c: FloatArray) { if (k > flash) { flash = k; c.copyInto(flashColor) } }

    /** The colours of a thing, for the crumbs it leaves. */
    private fun colour(t: Thing?): FloatArray { val m = t?.look as? List<*> ?: return world.paints[r.nextInt(world.paints.size)]; val p = m[r.nextInt(m.size)] as Part; return p.c }

    fun on(e: Event, s: Sim) {
        val hot = world.hot; val jelly = pal[6]
        when (e.type) {
            Ev.DIVE -> { beamX = e.x; beamY = e.y; beamTo = 0f; beam = 1f; vsq += 14f }
            Ev.SLAM -> {
                val g = e.grade!!; val top = g == Grade.PERFECT || g == Grade.CLUTCH; val k = if (s.big) 1.9f else when (g) { Grade.CLUTCH -> 1.7f; Grade.PERFECT -> 1.35f; Grade.GREAT -> 1f; Grade.OK -> 0.8f; else -> 0.6f }
                stop = when { s.big -> 0.03f; g == Grade.CLUTCH -> 0.12f; g == Grade.PERFECT -> 0.065f; g == Grade.GREAT -> 0.035f; else -> 0.015f }
                shake = max(shake, 0.42f * k); fringe = max(fringe, 0.012f * k); shock(e.x, e.y, 0f, 0.42f * k, 1.0f); vsq = -22f; sq = -0.42f
                ring(e.x, 0f, 0.26f * k, 22f); burn(e.x, 0f, min(1.6f, 0.85f * k), 26f); beamTo = e.y - s.r; beam = 1f; if (top) light(0.045f * k, hot)
                spark(e.x, e.y - 0.2f, 0f, 0f, 0f, 0f, 1.5f + 1.0f * k, 0.11f, hot, 1f, 12f, 0f)
                // a crown of jelly: solid drops, not sparks
                for (i in 0 until (15 * k).toInt()) { val a = rnd(0f, 6.283f); val v = rnd(4f, 13f) * (0.6f + 0.4f * k); val q = rnd(0.18f, 0.62f); piece(e.x + cos(a) * 0.7f, e.y, sin(a) * 0.7f, cos(a) * v, rnd(7f, 19f) * (0.6f + 0.4f * k), sin(a) * v, q, q, q, jelly, rnd(0.6f, 1.2f), 2) }
                if (g == Grade.CLUTCH) { slowmo(0.16f, 0.42f); zoomTo = -0.22f } else if (g == Grade.PERFECT && !s.big) zoomTo = -0.06f
            }
            Ev.THROW, Ev.JOIN -> { val t = e.thing!!; val lane = e.type == Ev.THROW; if (lane) { shake = max(shake, 0.20f); ring(e.x, e.z, 0.14f, 16f) }
                for (i in 0 until (if (lane) 11 else 4)) { val q = rnd(0.16f, 0.42f); piece(e.x + rnd(-1f, 1f), e.y + 0.3f, e.z + rnd(-1f, 1f), rnd(-3f, 10f), rnd(6f, 17f), rnd(-7f, 7f), q, q * rnd(0.5f, 1.4f), q, colour(t), rnd(0.8f, 1.5f)) }
                for (i in 0 until (if (lane) 4 else 2)) spark(e.x + rnd(-1.2f, 1.2f), e.y + 0.4f, e.z + rnd(1.8f, 3.6f), rnd(-3f, 3f), rnd(0f, 3f), rnd(0f, 5f), rnd(0.5f, 1.0f), rnd(0.25f, 0.5f), World.WHITE, 1.5f, 9f, 0.04f) }
            Ev.KICK -> { ring(e.x, e.z, 0.12f, 14f); for (i in 0..3) { val q = rnd(0.12f, 0.34f); piece(e.x + rnd(-1f, 1f), e.y + 0.2f, e.z + rnd(-1f, 1f), rnd(-3f, 9f), rnd(6f, 14f), rnd(-5f, 5f), q, q, q, jelly, 0.7f, 2) } }
            Ev.CHAIN -> { val t = e.thing!!; val k = min(8, e.n); val road = t.lane; stop = max(stop, if (road) 0.045f else 0.012f); shake = max(shake, (if (road) 0.45f else 0.16f) + 0.03f * k); if (road) { shock(e.x, e.y, e.z, 0.5f, 1.0f); fringe = max(fringe, 0.012f); light(0.07f, hot); ring(e.x, e.z, 0.24f, 20f) }
                spark(e.x, e.y, e.z - 1f, 0f, 0f, 0f, if (road) 3.4f else 2.0f, 0.13f, hot, 1.2f, 12f, 0f)
                for (i in 0 until (if (road) 20 else 8)) { val a = rnd(0f, 6.283f); val b = rnd(-0.6f, 1.4f); val v = rnd(5f, if (road) 24f else 15f); val q = rnd(0.16f, if (road) 0.7f else 0.45f); piece(e.x, e.y, e.z, cos(a) * cos(b) * v + 6f, sin(b) * v + 5f, sin(a) * cos(b) * v, q, q * rnd(0.3f, 1.4f), q, colour(t), rnd(0.8f, 1.7f)) } }
            Ev.BONK -> if (e.k > 2f) { for (i in 0..3) { val q = rnd(0.12f, 0.3f); piece(e.x, e.y, e.z, rnd(-6f, 9f), rnd(3f, 10f), rnd(-6f, 6f), q, q, q, colour(e.thing), rnd(0.6f, 1.1f)) } }
            Ev.BOSS -> { shake = max(shake, 0.6f) }
            Ev.RIP -> { val k = 1f + 0.5f * e.grade!!.times; light(0.16f * k, hot); shock(e.x, 6f, 0f, 1.2f, 0.9f); shake = 1.3f; fringe = 0.03f; stop = 0.11f; slowmo(0.22f, 0.55f); burn(e.x, 0f, 1.6f, 44f); zoomTo = 0.06f
                for (i in 0 until 70) { val a = rnd(0f, 6.283f); val v = rnd(5f, 24f); val q = rnd(0.3f, 1.3f); piece(e.x + cos(a) * 4f, rnd(0f, 3f), sin(a) * 4f, cos(a) * v, rnd(8f, 30f), sin(a) * v, q, q, q, if (i % 3 == 0) colour(e.thing) else jelly, rnd(1.0f, 2.0f), if (i % 3 == 0) 0 else 2) } }
            Ev.ROCK -> {}
            Ev.BOUNCE -> { ring(e.x, e.z, 0.10f, 12f); for (i in 0..4) { val q = rnd(0.12f, 0.32f); piece(e.x + rnd(-1f, 1f), e.y + 0.2f, e.z + rnd(-1f, 1f), rnd(-4f, 8f), rnd(4f, 10f), rnd(-5f, 5f), q, q, q, jelly, 0.7f, 2) } }
            Ev.LOST -> { if (abs(e.x - s.x) < 45f) { ring(e.x, e.z, 0.12f, 12f); val c = e.thing; for (i in 0 until 9) { val q = rnd(0.25f, 0.75f); piece(e.x + rnd(-1.2f, 1.2f), e.y + rnd(0.3f, 2f), e.z + rnd(-1.2f, 1.2f), rnd(-7f, 9f), rnd(4f, 13f), rnd(-7f, 7f), q, q * rnd(0.5f, 1.5f), q, colour(c), rnd(1.0f, 1.9f)) }; for (i in 0..2) spark(e.x + rnd(-1f, 1f), e.y + 0.6f, e.z, rnd(-2f, 2f), rnd(1f, 3f), 0f, rnd(1.0f, 1.9f), 0.6f, World.WHITE, 1.5f, 9f, 0.03f) } }
            Ev.WALL -> { vsq = -8f; stop = 0f; slowmo(0.22f, 0.10f); fear = 1f }
            Ev.GIANT -> { light(0.35f, hot); shock(e.x, e.y, 0f, 0.9f, 0.9f); shake = max(shake, 0.8f); slowmo(0.25f, 0.45f); zoomTo = 0.30f; vsq = 16f; moodTo += 1f; for (i in 0 until 60) { val a = rnd(0f, 6.283f); val v = rnd(5f, 26f); val q = rnd(0.15f, 0.4f); piece(e.x, e.y, 0f, cos(a) * v, rnd(-2f, 22f), sin(a) * v, q, 0.06f, q * 0.7f, colour(null), rnd(1.2f, 2.2f)) }; spark(e.x, e.y, 0f, 0f, 0f, 0f, 4.2f, 0.18f, hot, 1f, 12f, 0f) }
            Ev.BURST -> { val t = e.thing; val sky = e.k > 0.5f; if (e.k > 1.5f) { shock(e.x, e.y, e.z, 1.4f, 0.8f); spark(e.x, e.y, e.z, 0f, 0f, 0f, 11f, 0.30f, hot, 1.5f, 12f, 0f); for (i in 0 until 90) { val a = rnd(0f, 6.283f); val b = rnd(-1.4f, 1.5f); val v = rnd(8f, 40f); val q = rnd(0.5f, 2.0f); piece(e.x, e.y, e.z, cos(a) * cos(b) * v + 12f, sin(b) * v + 4f, sin(a) * cos(b) * v, q, q * rnd(0.4f, 1.4f), q, colour(t), rnd(1.2f, 2.4f)) } }; if (!sky) { shake = max(shake, 0.4f); stop = max(stop, 0.02f) }; spark(e.x, e.y, e.z, 0f, 0f, 0f, if (sky) 2.1f else 2.2f, if (sky) rnd(0.14f, 0.30f) else 0.16f, if (sky) colour(t) else hot, if (sky) 2.4f else 1f, 12f, 0f)
                for (i in 0 until (if (sky) 9 else 14)) { val a = rnd(0f, 6.283f); val b = rnd(-1.2f, 1.5f); val v = rnd(5f, 19f); val q = rnd(0.16f, 0.5f); piece(e.x, e.y, e.z, cos(a) * cos(b) * v + 5f, sin(b) * v + 4f, sin(a) * cos(b) * v, q, q * rnd(0.2f, 1.2f), q, colour(t), rnd(0.9f, 1.8f)) } }
            Ev.CASH -> { light(0.30f, hot); shock(e.x, e.y + 4f, 0f, 1.0f, 0.8f); shake = max(shake, 0.9f); slowmo(0.30f, 0.35f); zoomTo = -0.10f; burn(e.x, 0f, 1.6f, 40f) }
            Ev.DIE -> { shake = 1.2f; stop = 0.09f; slowmo(0.22f, 0.7f); light(0.16f, hot); fringe = 0.03f; shock(e.x, e.y, 0f, 0.9f, 0.8f); zoomTo = -0.30f; ball = 0f; spark(e.x, e.y, 0f, 0f, 0f, 0f, 2.4f, 0.13f, hot, 1f, 12f, 0f)
                for (i in 0 until 34) { val a = rnd(0f, 6.283f); val v = rnd(3f, 17f); val q = rnd(0.12f, 0.46f); piece(e.x - 0.3f, e.y, 0f, -abs(cos(a)) * v, sin(a) * v + 4f, rnd(-9f, 9f), q, q, q, world.ball, rnd(1.0f, 2.0f), 2) } }
        }
    }

    /** [real] is time on the wall, [dt] time in the world. */
    fun update(s: Sim, real: Float, dt: Float) {
        time += dt; if (time > 3600f) time -= 3600f
        if (stop > 0f) stop -= real
        if (slow > 0f) slow -= real
        ease += ((if (slow > 0f) slowTo else 1f) - ease) * (1f - exp(-real * (if (slow > 0f) 26f else 7f)))
        speed = if (stop > 0f) 0.03f else ease
        zoom += (zoomTo - zoom) * (1f - exp(-real * 7f)); if (!s.dead) { if (s.big) zoomTo += (0.10f - zoomTo) * (1f - exp(-real * 3f)) else zoomTo *= exp(-real * 2.4f) }
        shake *= exp(-real * 7f); flash *= exp(-real * 8f); fringe *= exp(-real * 6f); if (flash < 0.002f) flash = 0f; if (fringe < 0.0004f) fringe = 0f
        for (q in rings) if (q.k > 0f) { q.r += q.v * dt; q.k *= exp(-dt * 2.3f); if (q.k < 0.004f) q.k = 0f }
        for (q in burns) if (q.k > 0f) { q.r += q.v * dt; q.k *= exp(-dt * 3.0f); if (q.k < 0.02f) q.k = 0f }
        for (q in shocks) if (q.k > 0f) { q.r += q.v * real; q.k *= exp(-real * 3.6f); if (q.k < 0.01f || q.r > 2.2f) q.k = 0f }
        if (beam > 0f && s.mode != Sim.Mode.SLAM) beam -= dt * 5.5f; if (beam < 0f) beam = 0f
        vsq += (-260f * sq - 13f * vsq) * dt; sq = (sq + vsq * dt).coerceIn(-0.5f, 0.7f)
        blink -= dt; if (blink < -2.6f - 2f * sin(time * 1.3f)) blink = 0.13f
        // it sees the wall coming
        val t = s.next(); val f = if (s.dead || s.big || t == null || s.mode != Sim.Mode.FLY) 0f else 1f - (s.gap(t) / (s.vx + 0.1f) / 0.30f).coerceIn(0f, 1f); fear += (f - fear) * (1f - exp(-real * 18f))
        grey += ((if (s.dead) 0.12f else 0f) - grey) * (1f - exp(-real * 3f)); mood = min(moodTo, mood + real * 0.7f); paint()
        move(dt, s)
    }

    private fun move(dt: Float, s: Sim) {
        var i = 0
        while (i < sparks) { val k = i * 14; sp[k + 7] -= dt; if (sp[k + 7] <= 0f) { sparks--; System.arraycopy(sp, sparks * 14, sp, k, 14); continue }
            val pull = sp[k + 13]; sp[k + 4] -= 22f * pull * dt; val drag = exp(-dt * 2f); sp[k + 3] *= drag; sp[k + 5] *= drag; if (sp[k + 12] == 9f) sp[k + 6] += dt * 1.5f
            sp[k] += sp[k + 3] * dt; sp[k + 1] += sp[k + 4] * dt; sp[k + 2] += sp[k + 5] * dt; i++ }
        i = 0
        while (i < pieces) { val k = i * 19; pc[k + 16] -= dt; if (pc[k + 16] <= 0f || pc[k] < s.x - 26f) { pieces--; System.arraycopy(pc, pieces * 19, pc, k, 19); continue }
            val thin = pc[k + 7] < 0.1f; pc[k + 4] -= (if (thin) 9f else 24f) * dt; if (thin) { val d = exp(-dt * 1.6f); pc[k + 3] *= d; pc[k + 4] *= d; pc[k + 5] *= d }
            pc[k] += pc[k + 3] * dt; pc[k + 1] += pc[k + 4] * dt; pc[k + 2] += pc[k + 5] * dt; pc[k + 11] += pc[k + 12] * dt
            val g = s.floor(pc[k], pc[k + 2]) + pc[k + 7] * 0.4f; if (pc[k + 1] < g && pc[k + 4] < 0f) { if (pc[k + 18] == 2f) pc[k + 16] = min(pc[k + 16], 0.08f); pc[k + 1] = g; pc[k + 4] = abs(pc[k + 4]) * 0.52f; pc[k + 3] *= 0.7f; pc[k + 5] *= 0.7f; pc[k + 12] *= 0.6f }
            i++ }
    }

    /** Once for every step of the rules. */
    fun afterStep(s: Sim) { val k = trailAt * 4; trail[k] = s.x; trail[k + 1] = s.y; trail[k + 2] = 0f; trail[k + 3] = s.r; trailAt = (trailAt + 1) % TRAIL; if (trailN < TRAIL) trailN++ }

    /** [bx] is where the ball is drawn. */
    fun camera(s: Sim, real: Float, tall: Float, bx: Float = s.x, by: Float = s.y) {
        stage?.let { c -> ex = bx + c[0]; ey = by + c[1]; ez = c[2]; tx = bx + c[3]; ty = by + c[4]; tz = c[5]; fov = c[6]; roll = 0f; return }
        if (!ready) { cy = by; far = 1f; lx = bx; ready = true }
        // the picture runs on smoothly while a slam stops you for a moment
        lx += (bx - lx) * (1f - exp(-real * 11f)); if (abs(bx - lx) > 6f) lx = bx - 6f * (if (bx > lx) 1 else -1)
        cy += (by * 0.30f + 3.6f - cy) * (1f - exp(-real * 5f)); val want = 1f + 0.010f * min(26f, s.sky.size.toFloat()) + (if (s.big) 0.10f else 0f); far += (want - far) * (1f - exp(-real * 1.6f))
        // the boss is as high as the clouds, so the picture steps back and looks up at it
        val b = s.boss; val high = if (b != null && b.x - bx < 34f) 1f else 0f; tower += (high - tower) * (1f - exp(-real * (if (high > tower) 3.2f else 2.2f)))
        val yaw = 0.62f + menu * (0.35f * sin(time * 0.17f) + 0.10f); val pitch = 0.24f + 0.06f * menu; val d = (45f - 9f * menu + 17f * tower) * far * (1f + zoom) * (1f - 0.10f * menu); val near = 1f + 1.6f * min(0f, zoom)
        tx = lx + (8.2f - 6.2f * menu) * near; ty = cy + (5.2f - 6.4f * menu + 5.5f * tower) * near; tz = 1.6f * near
        ex = tx - sin(yaw) * cos(pitch) * d; ey = ty + sin(pitch) * d; ez = tz - cos(yaw) * cos(pitch) * d
        roll = 0f; fov = (if (tall > 1.9f) 52f else 46f)
        if (shakeOn && shake > 0.002f) { val t = time * 47f + (1f - speed) * 9f; val k = shake * 0.55f; val a = sin(t * 1.3f) * k; val b = sin(t * 1.9f + 1f) * k; ex += a; ey += b; tx += a * 0.6f; ty += b * 0.6f; roll = sin(t) * k * 1.2f }
        val g = s.floor(ex, ez) + 1.6f; if (ey < g) ey = g
    }
}
