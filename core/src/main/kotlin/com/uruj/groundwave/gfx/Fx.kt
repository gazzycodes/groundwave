package com.uruj.groundwave.gfx

import com.uruj.groundwave.sim.*
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Everything that is only for the eye: camera, slow motion, sparks, broken pieces. It never changes the rules. */
class Fx {
    var time = 0f; private set
    /** How fast the world runs. Hit-stop and slow motion live here. */
    var speed = 1f; private set
    private var stop = 0f; private var slow = 0f; private var slowTo = 1f; private var ease = 1f
    var shakeOn = true
    private val r = java.util.Random(5)
    private fun rnd(a: Float, b: Float) = a + (b - a) * r.nextFloat()

    // camera
    var ex = 0f; var ey = 0f; var ez = 0f; var tx = 0f; var ty = 0f; var tz = 0f; var fov = 62f; var roll = 0f
    private var cy = 5f; private var far = 1f; private var shake = 0f; private var lead = 0f; private var ready = false
    /** 0 while playing, 1 in the menu: the camera drifts round you. */
    var menu = 0f
    /** Under 1 looks closer. For the icon. */
    var lens = 1f
    var zoom = 0f; private var zoomTo = 0f

    var heat = 0f; var flash = 0f; val flashColor = floatArrayOf(1f, 1f, 1f); var fringe = 0f; var danger = 0f; var grey = 0f; var ball = 1f; var match = 0f; var show = 0f
    val ballColor = floatArrayOf(2.6f, 0.95f, 0.30f)
    var novaGlow = 0f

    class Ring { var x = 0f; var z = 0f; var y = 0f; var r = 0f; var k = 0f; var v = 0f; var fade = 1f }
    val rings = Array(4) { Ring() }; private var ringAt = 0
    val burns = Array(4) { Ring() }; private var burnAt = 0
    val shocks = Array(3) { Ring() }; private var shockAt = 0

    // sparks
    companion object { const val MOST = 1400; const val PIECES = 420; const val TRAIL = 90 }
    val sp = FloatArray(MOST * 14); var sparks = 0; private set      // x y z  vx vy vz  size life max  r g b  shape pull
    val pc = FloatArray(PIECES * 17); var pieces = 0; private set   // x y z vx vy vz  w h d  ax az turn spin  heat life seed kind
    val trail = FloatArray(TRAIL * 7); var trailAt = 0; var trailN = 0

    private fun spark(x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, size: Float, life: Float, cr: Float, cg: Float, cb: Float, shape: Float = 0f, pull: Float = 1f) {
        val i = (if (sparks < MOST) sparks++ else r.nextInt(MOST)) * 14
        sp[i] = x; sp[i + 1] = y; sp[i + 2] = z; sp[i + 3] = vx; sp[i + 4] = vy; sp[i + 5] = vz; sp[i + 6] = size; sp[i + 7] = life; sp[i + 8] = life; sp[i + 9] = cr; sp[i + 10] = cg; sp[i + 11] = cb; sp[i + 12] = shape; sp[i + 13] = pull
    }
    private fun piece(x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, w: Float, h: Float, heat: Float, life: Float) {
        val i = (if (pieces < PIECES) pieces++ else r.nextInt(PIECES)) * 17; val a = rnd(0f, 6.28f)
        pc[i] = x; pc[i + 1] = y; pc[i + 2] = z; pc[i + 3] = vx; pc[i + 4] = vy; pc[i + 5] = vz; pc[i + 6] = w; pc[i + 7] = h; pc[i + 8] = w * rnd(0.6f, 1.2f); pc[i + 9] = cos(a); pc[i + 10] = sin(a); pc[i + 11] = rnd(0f, 6f); pc[i + 12] = rnd(-9f, 9f); pc[i + 13] = heat; pc[i + 14] = life; pc[i + 15] = r.nextFloat(); pc[i + 16] = 2f
    }

    fun reset(s: Sim) {
        sparks = 0; pieces = 0; trailN = 0; rings.forEach { it.k = 0f }; burns.forEach { it.k = 0f }; shocks.forEach { it.k = 0f }
        stop = 0f; slow = 0f; ease = 1f; speed = 1f; flash = 0f; danger = 0f; grey = 0f; ball = 1f; zoom = 0f; zoomTo = 0f; shake = 0f; fringe = 0f; ready = false; show = 0f; novaGlow = 0f; camera(s, 0f, 1f)
    }

    fun slowmo(to: Float, secs: Float) { slowTo = to; slow = secs }
    private fun ring(x: Float, z: Float, k: Float, v: Float) { val q = rings[ringAt++ and 3]; q.x = x; q.z = z; q.r = 0.4f; q.k = k; q.v = v }
    private fun burn(x: Float, z: Float, size: Float, k: Float) { val q = burns[burnAt++ and 3]; q.x = x; q.z = z; q.r = size; q.k = k }
    private fun shock(x: Float, y: Float, z: Float, k: Float, v: Float) { val q = shocks[shockAt++ % 3]; q.x = x; q.y = y; q.z = z; q.r = 0.01f; q.k = k; q.v = v }
    private fun light(k: Float, a: Float, b: Float, c: Float) { if (k > flash) { flash = k; flashColor[0] = a; flashColor[1] = b; flashColor[2] = c } }

    fun on(e: Event, s: Sim) {
        val f = Looks.all[Looks.at(s.distance) % Looks.all.size]
        when (e.type) {
            Ev.SLAM -> {
                val big = e.grade == Grade.NOVA; val good = e.grade == Grade.PERFECT || big || e.grade == Grade.START; val k = if (big) 2f else if (good) 1.25f else if (e.grade == Grade.MISS) 0.55f else 0.8f
                stop = if (big) 0.16f else if (good) 0.075f else 0.03f
                shake = max(shake, 0.55f * k); fringe = max(fringe, 0.030f * k); shock(e.x, e.y, 0f, 0.55f * k, 1.05f)
                ring(e.x, 0f, 0.30f * k, 24f); burn(e.x, 0f, 2.2f + 1.6f * k, min(1.5f, 0.75f * k))
                val gold = floatArrayOf(3.0f, 1.55f, 0.45f); val col = if (big) floatArrayOf(1.2f, 2.6f, 3.4f) else if (good) gold else floatArrayOf(1.1f, 0.8f, 1.4f)
                light(if (big) 0.42f else if (good) 0.14f else 0.04f, col[0] * 0.4f, col[1] * 0.4f, col[2] * 0.4f)
                val n = (70 * k).toInt(); for (i in 0 until n) { val a = rnd(0f, 6.283f); val v = rnd(5f, 24f) * (0.6f + 0.5f * k); val up = rnd(3f, 20f) * (0.6f + 0.4f * k); spark(e.x + cos(a) * 0.6f, e.y - 0.3f, sin(a) * 0.6f, cos(a) * v + s.ground.c * 0.4f, up, sin(a) * v, rnd(0.10f, 0.26f), rnd(0.35f, 1.0f), col[0], col[1], col[2]) }
                for (i in 0 until (16 * k).toInt()) { val a = rnd(0f, 6.283f); val v = rnd(4f, 13f); spark(e.x, e.y, 0f, cos(a) * v + 6f, rnd(1f, 6f), sin(a) * v, rnd(1.0f, 2.6f), rnd(0.5f, 1.1f), f.high[0] * 0.35f, f.high[1] * 0.35f, f.high[2] * 0.35f, 1f, 0.05f) }
                if (good) spark(e.x, e.y + 14f, 0f, 0f, 0f, 0f, if (big) 1.5f else 0.9f, 0.34f, col[0] * 0.7f, col[1] * 0.7f, col[2] * 0.7f, 3f, 0f)
                if (big) { slowmo(0.22f, 0.55f); for (i in 0..2) shock(e.x, e.y, 0f, 0.7f - i * 0.15f, 0.7f + i * 0.5f); zoomTo = -0.18f } else if (good && e.grade != Grade.START) zoomTo = -0.07f
            }
            Ev.LAUNCH -> { for (i in 0..22) spark(e.x + rnd(-1f, 1f), e.y, rnd(-1f, 1f), rnd(2f, 14f), rnd(6f, 20f), rnd(-4f, 4f), rnd(0.07f, 0.16f), rnd(0.3f, 0.7f), 2.4f, 1.3f, 0.5f) }
            Ev.THROW -> { val t = e.thing!!; val lane = t.kind == Thing.Kind.TOWER
                val n = if (lane) 26 else 3; for (i in 0 until n) spark(e.x + rnd(-1f, 1f), e.y + rnd(0f, 1f), e.z + rnd(-1f, 1f), rnd(4f, 18f), rnd(6f, 22f), rnd(-7f, 7f), rnd(0.08f, 0.2f), rnd(0.4f, 0.9f), f.city[0] * 1.6f, f.city[1] * 1.6f, f.city[2] * 1.6f)
                if (lane) { shake = max(shake, 0.22f); burn(e.x, 0f, 2f, 0.5f); for (i in 0..4) piece(e.x + rnd(-1f, 1f), e.y + 0.5f, rnd(-1f, 1f), rnd(6f, 20f), rnd(8f, 20f), rnd(-6f, 6f), rnd(0.2f, 0.5f), rnd(0.2f, 0.6f), 1f, 2.2f) } }
            Ev.SMASH -> { val t = e.thing!!; shake = max(shake, 0.34f); fringe = max(fringe, 0.018f); light(0.05f, 1.2f, 0.9f, 0.6f); stop = max(stop, 0.022f)
                for (i in 0 until 22) piece(t.x + rnd(-0.8f, 0.8f), t.y + rnd(0f, t.h), rnd(-0.6f, 0.6f), rnd(4f, 30f), rnd(-4f, 18f), rnd(-12f, 10f), rnd(0.25f, 0.75f), rnd(0.25f, 1.0f), 1f, rnd(1.4f, 2.6f))
                for (i in 0 until 46) spark(e.x, e.y + t.h * 0.4f, 0f, rnd(-4f, 28f), rnd(-8f, 20f), rnd(-14f, 12f), rnd(0.08f, 0.24f), rnd(0.3f, 0.9f), 3.0f, 1.6f, 0.6f); spark(e.x, e.y + t.h * 0.4f, 0f, 0f, 0f, 0f, 4.5f, 0.28f, 1.4f, 0.8f, 0.35f, 2f, -1f) }
            Ev.LAND -> { val t = e.thing!!; if (abs(e.x - s.x) < 60f) { val lane = t.kind == Thing.Kind.TOWER; if (t.h > 3.5f || lane) ring(e.x, e.z, 0.12f, 14f)
                val n = if (lane) 9 else if (e.z < 26f) 3 else 1; for (i in 0 until n) piece(e.x + rnd(-1f, 1f), e.y + 0.4f, e.z + rnd(-1f, 1f), rnd(-3f, 14f), rnd(4f, 14f), rnd(-6f, 6f), rnd(0.2f, 0.6f), rnd(0.2f, 0.8f), 0.8f, rnd(1.0f, 1.9f))
                spark(e.x, e.y + 0.6f, e.z, 0f, 1f, 0f, rnd(1.4f, 2.6f), 0.7f, f.high[0] * 0.3f, f.high[1] * 0.3f, f.high[2] * 0.3f, 1f, 0f); for (i in 0..3) spark(e.x, e.y + 0.3f, e.z, rnd(-7f, 12f), rnd(4f, 14f), rnd(-7f, 7f), rnd(0.07f, 0.17f), rnd(0.3f, 0.8f), f.city[0] * 1.8f, f.city[1] * 1.8f, f.city[2] * 1.8f) } }
            Ev.SWARM -> for (i in 0..7) spark(e.x, e.y + 0.5f, e.z, rnd(0f, 14f), rnd(5f, 17f), rnd(-5f, 5f), rnd(0.08f, 0.16f), rnd(0.3f, 0.7f), 3f, 0.2f, 0.2f)
            Ev.KILL -> { shake = max(shake, 0.5f); stop = max(stop, 0.06f); light(0.25f, 1.6f, 0.3f, 0.3f); shock(e.x, e.y, 0f, 0.6f, 1f); for (i in 0..70) { val a = rnd(0f, 6.283f); val b = rnd(-1.5f, 1.5f); val v = rnd(6f, 26f); spark(e.x, e.y, 0f, cos(a) * cos(b) * v + 8f, sin(b) * v, sin(a) * cos(b) * v, rnd(0.1f, 0.26f), rnd(0.4f, 1.0f), 3.4f, 0.35f, 0.25f) }; for (i in 0..12) piece(e.x, e.y, 0f, rnd(-4f, 24f), rnd(-6f, 14f), rnd(-9f, 9f), rnd(0.15f, 0.4f), rnd(0.2f, 0.7f), 1f, 1.8f) }
            Ev.BOUNCE -> { shake = max(shake, 0.12f); ring(e.x, 0f, 0.10f, 12f); for (i in 0..10) spark(e.x, e.y - 0.4f, 0f, rnd(-5f, 12f), rnd(2f, 8f), rnd(-5f, 5f), rnd(0.07f, 0.14f), rnd(0.3f, 0.5f), 0.7f, 0.7f, 1.2f) }
            Ev.NOVA_READY -> { light(0.12f, 0.3f, 1.2f, 1.6f); spark(e.x, e.y, 0f, 0f, 0f, 0f, 2f, 0.32f, 0.4f, 1.3f, 1.8f, 2f, -1f) }
            Ev.NEAR -> for (i in 0..14) spark(e.x, e.y - 0.6f, 0f, rnd(-2f, 12f), rnd(-2f, 9f), rnd(-6f, 6f), rnd(0.06f, 0.13f), rnd(0.3f, 0.6f), 0.6f, 2.2f, 2.8f)
            Ev.DIE -> { shake = 1.5f; stop = 0.10f; slowmo(0.16f, 0.9f); light(0.22f, 2.2f, 0.5f, 0.3f); fringe = 0.08f; shock(e.x, e.y, 0f, 1.1f, 0.8f); zoomTo = -0.40f; ball = 0f; val eye = e.thing?.takeIf { it.kind == Thing.Kind.EYE }; val m = if (eye != null) 0.45f else 1f          // a mine must stay in view inside its own blast
                if (eye != null) spark(eye.x, eye.y, 0f, 0f, 0f, 0f, 2.6f, 1.5f, 2.2f, 0.12f, 0.12f, 2f, 0f)
                for (i in 0 until (if (eye != null) 55 else 151)) { val a = rnd(0f, 6.283f); val b = rnd(-1.5f, 1.5f); val v = rnd(4f, 30f); spark(e.x, e.y, 0f, cos(a) * cos(b) * v - 3f, sin(b) * v + 5f, sin(a) * cos(b) * v, rnd(0.1f, 0.34f), rnd(0.5f, 1.5f), 3.6f * m, 1.4f * m, 0.4f * m) }; for (i in 0..7) spark(e.x, e.y, 0f, rnd(-4f, 4f), rnd(-2f, 6f), rnd(-4f, 4f), rnd(1.5f, 3.5f), rnd(0.7f, 1.4f), 1.1f * m, 0.35f * m, 0.15f * m, 1f, 0f) }
            Ev.REGION -> {}
        }
    }

    /** [real] is time on the wall, [dt] time in the world. */
    fun update(s: Sim, real: Float, dt: Float) {
        time += dt; if (time > 3600f) time -= 3600f
        if (stop > 0f) stop -= real
        if (slow > 0f) slow -= real else zoomTo *= exp(-real * 3f)
        ease += ((if (slow > 0f) slowTo else 1f) - ease) * (1f - exp(-real * (if (slow > 0f) 22f else 5f)))
        speed = if (stop > 0f) 0.02f else ease
        zoom += (zoomTo - zoom) * (1f - exp(-real * 7f)); if (!s.dead) zoomTo *= exp(-real * 2.2f)
        shake *= exp(-real * 6.0f); flash *= exp(-real * 7f); fringe *= exp(-real * 5f); if (flash < 0.002f) flash = 0f; if (fringe < 0.0004f) fringe = 0f
        for (q in rings) if (q.k > 0f) { q.r += q.v * dt; q.k *= exp(-dt * 2.3f); if (q.k < 0.004f) q.k = 0f }
        for (q in burns) if (q.k > 0f) { q.k *= exp(-dt * 1.5f); if (q.k < 0.01f) q.k = 0f }
        for (q in shocks) if (q.k > 0f) { q.r += q.v * real; q.k *= exp(-real * 3.6f); if (q.k < 0.01f || q.r > 2.2f) q.k = 0f }
        heat += ((min(1f, s.streak / 8f)) - heat) * (1f - exp(-real * 2f))
        // danger: something ahead that will not move, and little time left
        var d = 0f; if (!s.dead) for (t in s.things) if (t.kind == Thing.Kind.TOWER && t.state == Thing.State.STAND && t.x > s.x && t.x - s.x < 20f && s.waveX < t.x && !enough(s, t)) d = max(d, 1f - (t.x - s.x) / 20f); danger += (d * 0.30f - danger) * (1f - exp(-real * 6f))
        grey += ((if (s.dead) 0.55f else 0f) - grey) * (1f - exp(-real * 3f))
        val on = !s.dead && s.hasWave && s.mode == Sim.Mode.FALL && s.slams > 0; show += ((if (on) 1f else 0f) - show) * (1f - exp(-real * 14f))
        match += ((if (on && abs(s.aim) < Tuning.PERFECT) 1f else 0f) - match) * (1f - exp(-real * 30f)); novaGlow += ((if (s.novaReady) 1f else 0f) - novaGlow) * (1f - exp(-real * 6f))
        move(dt, s)
    }

    /** Whether the wave you ride is tall enough for a tower, counting what it loses on the way. */
    fun enough(s: Sim, t: Thing): Boolean { if (!s.hasWave || t.x < s.waveX - 1f) return false; val secs = (t.x - s.waveX) / s.ground.c; return s.waveH * exp(-secs / 4.4f) > t.need }

    private fun move(dt: Float, s: Sim) {
        var i = 0
        while (i < sparks) { val k = i * 14; sp[k + 7] -= dt; if (sp[k + 7] <= 0f) { sparks--; System.arraycopy(sp, sparks * 14, sp, k, 14); continue }
            val pull = sp[k + 13]; if (pull < 0f) { sp[k + 6] += dt * 22f } else { sp[k + 4] -= 22f * pull * dt; val drag = exp(-dt * 0.9f); sp[k + 3] *= drag; sp[k + 5] *= drag; if (sp[k + 12] == 1f) sp[k + 6] += dt * 1.8f }
            sp[k] += sp[k + 3] * dt; sp[k + 1] += sp[k + 4] * dt; sp[k + 2] += sp[k + 5] * dt
            if (pull > 0.5f && sp[k + 4] < 0f) { val g = s.floor(sp[k], sp[k + 2]); if (sp[k + 1] < g + 0.05f) { sp[k + 1] = g + 0.05f; sp[k + 4] *= -0.45f; sp[k + 7] -= 0.08f } }
            i++ }
        i = 0
        while (i < pieces) { val k = i * 17; pc[k + 14] -= dt; if (pc[k + 14] <= 0f || pc[k] < s.x - 26f) { pieces--; System.arraycopy(pc, pieces * 17, pc, k, 17); continue }
            pc[k + 4] -= 24f * dt; pc[k] += pc[k + 3] * dt; pc[k + 1] += pc[k + 4] * dt; pc[k + 2] += pc[k + 5] * dt; pc[k + 11] += pc[k + 12] * dt; pc[k + 13] *= exp(-dt * 0.9f)
            val g = s.floor(pc[k], pc[k + 2]); if (pc[k + 1] < g + pc[k + 6] * 0.3f) { pc[k + 1] = g + pc[k + 6] * 0.3f; pc[k + 4] = abs(pc[k + 4]) * 0.42f; pc[k + 3] *= 0.7f; pc[k + 5] *= 0.7f; pc[k + 12] *= 0.6f }
            i++ }
    }

    /** Once for every step of the rules. */
    fun afterStep(s: Sim) {
        val k = trailAt * 7; val hot = when (s.mode) { Sim.Mode.SLAM -> 1.6f; Sim.Mode.CONTACT -> 0.25f; else -> 0.62f }
        trail[k] = s.x; trail[k + 1] = s.y; trail[k + 2] = 0f; trail[k + 3] = hot
        val h = heat; trail[k + 4] = 2.3f - 1.6f * novaGlow; trail[k + 5] = 0.62f + 0.35f * h + 0.9f * novaGlow; trail[k + 6] = 0.22f + 0.9f * h * h + 2.0f * novaGlow
        trailAt = (trailAt + 1) % TRAIL; if (trailN < TRAIL) trailN++
        if (s.mode == Sim.Mode.SLAM) for (i in 0..1) spark(s.x + rnd(-0.4f, 0.4f), s.y + rnd(0f, 1.5f), rnd(-0.4f, 0.4f), s.vx * 0.4f + rnd(-3f, 3f), rnd(-12f, 6f), rnd(-3f, 3f), rnd(0.08f, 0.2f), rnd(0.2f, 0.5f), 3.2f, 1.5f, 0.5f)
        else if (r.nextInt(3) == 0 && s.mode == Sim.Mode.FALL) spark(s.x, s.y, 0f, s.vx * 0.5f + rnd(-2f, 2f), rnd(-3f, 3f), rnd(-2f, 2f), rnd(0.05f, 0.12f), rnd(0.3f, 0.7f), trail[k + 4], trail[k + 5], trail[k + 6], 0f, 0.3f)
    }

    /** [bx] is where the ball is drawn. */
    fun camera(s: Sim, real: Float, tall: Float, bx: Float = s.x, by: Float = s.y) {
        val ground = s.ground.height(bx); val top = max(by, max(s.waveH * 0.55f, 0f))
        if (!ready) { cy = by; far = 1f; ready = true }
        cy += (by * 0.42f + ground * 0.15f - cy) * (1f - exp(-real * 5.5f)); val want = 1f + 0.018f * top + 0.012f * s.waveH; far += (want - far) * (1f - exp(-real * 2.6f))
        val yaw = 0.95f + menu * (0.25f * sin(time * 0.21f) - 0.20f); val pitch = 0.37f + 0.05f * menu; val d = 27.5f * far * (1f + zoom) * (1f - 0.12f * menu)
        tx = bx + 7.2f * (1f - menu * 0.5f) * (1f + 1.6f * min(0f, zoom)); ty = cy + 2.3f * (1f + 1.5f * min(0f, zoom)); tz = 2.0f * (1f + min(0f, zoom) * 2f)
        ex = tx - sin(yaw) * cos(pitch) * d; ey = ty + sin(pitch) * d; ez = tz - cos(yaw) * cos(pitch) * d
        roll = 0f; fov = (if (tall > 1.9f) 58f else 54f) * (1f + 0.05f * heat) * lens
        if (shakeOn && shake > 0.002f) { val t = time * 47f + (1f - speed) * 9f; val k = shake * 0.55f; val a = sin(t * 1.3f) * k; val b = sin(t * 1.9f + 1f) * k; ex += a; ey += b; tx += a * 0.6f; ty += b * 0.6f; roll = sin(t) * k * 1.4f }
        val g = s.floor(ex, ez) + 1.6f; if (ey < g) ey = g
    }
}
