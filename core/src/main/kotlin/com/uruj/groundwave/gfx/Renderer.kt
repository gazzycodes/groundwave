package com.uruj.groundwave.gfx

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.GL30
import com.badlogic.gdx.graphics.Mesh
import com.badlogic.gdx.graphics.PerspectiveCamera
import com.badlogic.gdx.graphics.glutils.FrameBuffer
import com.badlogic.gdx.graphics.glutils.ShaderProgram
import com.badlogic.gdx.math.Matrix4
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.BufferUtils
import com.badlogic.gdx.utils.Disposable
import com.uruj.groundwave.sim.*
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Draws one frame in light: sky, skin, towers, fire. Then glow, bent air and film. */
class Renderer : Disposable {
    private val full = FullScreen(); private val noise = Noise.fields(); private val white = Noise.white(); private val bloom = Bloom(full)
    private val sSky = Gl.shader("sky", "sky"); private val sGround = Gl.shader("ground", "ground"); private val sBlock = Gl.shader("block", "block"); private val sSpark = Gl.shader("spark", "spark"); private val sOrb = Gl.shader("orb", "orb"); private val sTrail = Gl.shader("trail", "trail"); private val sFinal = Gl.shader("full", "final")
    private val corner = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
    private val quad = Mesh(true, 4, 0, Gl.attr(2, "a_corner")).apply { setVertices(corner) }
    private val sparkV = FloatArray((Fx.MOST + 80) * 12); private val sparks = Mesh(true, 4, 0, Gl.attr(2, "a_corner")).apply { setVertices(corner); enableInstancedRendering(false, Fx.MOST + 80, Gl.attr(4, "i_at"), Gl.attr(4, "i_color"), Gl.attr(4, "i_run")) }
    private val most = 1300; private val blockV = FloatArray(most * 16); private val blocks = box()
    private val trailV = FloatArray(Fx.TRAIL * 2 * 9); private val trail = Mesh(false, Fx.TRAIL * 2, 0, Gl.attr(3, "a_pos"), Gl.attr(4, "a_color"), Gl.attr(2, "a_uv"))
    private val skin = sheet(); private var cells = 0
    private val tex: Int; private val skinV = BufferUtils.newFloatBuffer(Tuning.CELLS * 2)
    private val cam = PerspectiveCamera(); private val back = Matrix4(); private val right = Vector3(); private val up = Vector3(); private val v = Vector3()
    private val pal = Array(7) { FloatArray(3) }
    private var scene: FrameBuffer? = null
    var outW = 0; private set; var outH = 0; private set; var scale = 1f; private set
    var drawn = 0; private set
    /** For the bench: called after each pass with its name. */
    var mark: ((String) -> Unit)? = null

    init {
        tex = Gdx.gl.glGenTexture(); Gdx.gl.glBindTexture(GL20.GL_TEXTURE_2D, tex)
        for (p in intArrayOf(GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_TEXTURE_MAG_FILTER)) Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, p, GL20.GL_NEAREST)
        for (p in intArrayOf(GL20.GL_TEXTURE_WRAP_S, GL20.GL_TEXTURE_WRAP_T)) Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, p, GL20.GL_CLAMP_TO_EDGE)
        Gdx.gl.glTexImage2D(GL20.GL_TEXTURE_2D, 0, GL30.GL_RG32F, Tuning.CELLS, 1, 0, GL30.GL_RG, GL20.GL_FLOAT, null)
    }

    private fun box(): Mesh {
        val f = ArrayList<Float>(); val ix = ArrayList<Short>()
        fun face(nx: Float, ny: Float, nz: Float, p: Array<FloatArray>) { val b = (f.size / 6).toShort(); for (q in p) { f += q[0]; f += q[1]; f += q[2]; f += nx; f += ny; f += nz }; for (k in intArrayOf(0, 1, 2, 2, 3, 0)) ix += (b + k).toShort() }
        val a = -0.5f; val b = 0.5f
        face(0f, 0f, -1f, arrayOf(floatArrayOf(a, 0f, a), floatArrayOf(b, 0f, a), floatArrayOf(b, 1f, a), floatArrayOf(a, 1f, a))); face(0f, 0f, 1f, arrayOf(floatArrayOf(b, 0f, b), floatArrayOf(a, 0f, b), floatArrayOf(a, 1f, b), floatArrayOf(b, 1f, b)))
        face(-1f, 0f, 0f, arrayOf(floatArrayOf(a, 0f, b), floatArrayOf(a, 0f, a), floatArrayOf(a, 1f, a), floatArrayOf(a, 1f, b))); face(1f, 0f, 0f, arrayOf(floatArrayOf(b, 0f, a), floatArrayOf(b, 0f, b), floatArrayOf(b, 1f, b), floatArrayOf(b, 1f, a)))
        face(0f, 1f, 0f, arrayOf(floatArrayOf(a, 1f, a), floatArrayOf(b, 1f, a), floatArrayOf(b, 1f, b), floatArrayOf(a, 1f, b))); face(0f, -1f, 0f, arrayOf(floatArrayOf(a, 0f, b), floatArrayOf(b, 0f, b), floatArrayOf(b, 0f, a), floatArrayOf(a, 0f, a)))
        return Mesh(true, f.size / 6, ix.size, Gl.attr(3, "a_pos"), Gl.attr(3, "a_nor")).apply { setVertices(f.toFloatArray()); setIndices(ix.toShortArray()); enableInstancedRendering(false, most, Gl.attr(4, "i_at"), Gl.attr(4, "i_size"), Gl.attr(4, "i_turn"), Gl.attr(4, "i_look")) }
    }

    /** The grid of the skin: fine near your lane and near you, coarse where it is far away. */
    private fun sheet(): Mesh {
        val xs = ArrayList<Float>(); var x = -30f; while (x < 128f) { xs += x; x += if (x < 46f) 0.4f else if (x < 80f) 0.8f else 2f }
        val zs = ArrayList<Float>(); var z = -15f; while (z < 118f) { zs += z; z += if (z < -5f) 1.4f else if (z < 9f) 0.7f else if (z < 26f) 1.2f else if (z < 60f) 2.6f else 6f }
        val f = FloatArray(xs.size * zs.size * 2); var k = 0; for (b in zs) for (a in xs) { f[k++] = a; f[k++] = b }
        val ix = ShortArray((xs.size - 1) * (zs.size - 1) * 6); k = 0; val w = xs.size
        for (j in 0 until zs.size - 1) for (i in 0 until w - 1) { val q = j * w + i; for (m in intArrayOf(q, q + 1, q + w + 1, q + w + 1, q + w, q)) ix[k++] = m.toShort() }
        cells = ix.size; require(f.size / 2 < 65535)
        return Mesh(true, f.size / 2, ix.size, Gl.attr(2, "a_cell")).apply { setVertices(f); setIndices(ix) }
    }

    fun resize(w: Int, h: Int, s: Float = scale) {
        outW = w; outH = h; scale = s; scene?.dispose(); val sw = (w * s).toInt(); val sh = (h * s).toInt()
        scene = Gl.target(sw, sh, true); bloom.resize(sw, sh, if (min(sw, sh) > 500) 6 else 5)
    }

    private fun set3(p: ShaderProgram, n: String, c: FloatArray) = p.setUniformf(n, c[0], c[1], c[2])
    private val prev = FloatArray(Tuning.CELLS)

    /** Where something in the world stands on the screen, 0 to 1. */
    fun spot(x: Float, y: Float, z: Float, out: Vector3): Vector3 { v.set(x - ox, y, -z).prj(cam.combined); return out.set(v.x * 0.5f + 0.5f, v.y * 0.5f + 0.5f, v.z) }
    private var ox = 0f

    fun draw(s: Sim, fx: Fx, alpha: Float, dim: Float = 1f) {
        val scene = scene!!; val t = fx.time
        val bx = s.px + (s.x - s.px) * alpha; val by = s.py + (s.y - s.py) * alpha
        fx.camera(s, Gdx.graphics.deltaTime.coerceAtMost(0.05f).let { if (step > 0f) step else it }, outH.toFloat() / outW, bx, by)
        ox = floor(fx.ex / 64f) * 64f          // big numbers lose their fine part on a phone, so everything is drawn near zero
        cam.fieldOfView = fx.fov; cam.viewportWidth = outW.toFloat(); cam.viewportHeight = outH.toFloat(); cam.near = 0.8f; cam.far = 260f
        cam.position.set(fx.ex - ox, fx.ey, -fx.ez); cam.up.set(0f, 1f, 0f); cam.direction.set(fx.tx - fx.ex, fx.ty - fx.ey, -(fx.tz - fx.ez)).nor(); if (fx.roll != 0f) cam.up.rotate(cam.direction, fx.roll); cam.update()
        back.set(cam.combined).inv(); right.set(cam.direction).crs(cam.up).nor(); up.set(right).crs(cam.direction).nor()
        Looks.mix(s.distance, pal); val (top, mid, rim) = pal; val sun = pal[3]; val low = pal[4]; val high = pal[5]; val city = pal[6]
        // the skin as it is between two steps
        val g = s.ground; skinV.clear(); val late = (1f - alpha) * Tuning.DT
        for (i in 0 until Tuning.CELLS) { val k = g.at(g.first + i); val sp = g.v(k); skinV.put(g.u[k] - sp * late); skinV.put(sp) }
        skinV.flip(); Gdx.gl.glActiveTexture(GL20.GL_TEXTURE0); Gdx.gl.glBindTexture(GL20.GL_TEXTURE_2D, tex); Gdx.gl.glTexSubImage2D(GL20.GL_TEXTURE_2D, 0, 0, 0, Tuning.CELLS, 1, GL30.GL_RG, GL20.GL_FLOAT, skinV)

        Gl.opaque(); scene.begin(); Gdx.gl.glDepthMask(true); Gdx.gl.glClearColor(0f, 0f, 0f, 1f); Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT or GL20.GL_DEPTH_BUFFER_BIT)
        val sx = 0.80f; val sy = 0.150f; val sz = -0.55f; val sl = sqrt(sx * sx + sy * sy + sz * sz)
        // solid things first, so nothing is painted twice
        Gdx.gl.glEnable(GL20.GL_DEPTH_TEST); Gdx.gl.glDepthFunc(GL20.GL_LEQUAL); Gdx.gl.glEnable(GL20.GL_CULL_FACE); Gdx.gl.glCullFace(GL20.GL_BACK)
        val n = gather(s, fx, alpha)
        val bright = if (fx.ball > 0f) (when (s.mode) { Sim.Mode.SLAM -> 2.6f; Sim.Mode.CONTACT -> 2.4f; else -> 1.15f }) else 0.8f * fx.flash
        if (n > 0) {
            blocks.setInstanceData(blockV, 0, n * 16); sBlock.bind(); sBlock.setUniformMatrix("u_vp", cam.combined); sBlock.setUniformf("u_eye", fx.ex - ox, fx.ey, fx.ez); set3(sBlock, "u_city", city); set3(sBlock, "u_rim", rim); set3(sBlock, "u_mid", mid); set3(sBlock, "u_sun", sun); set3(sBlock, "u_low", low); set3(sBlock, "u_high", high)
            sBlock.setUniformf("u_sunDir", sx / sl, sy / sl, sz / sl); sBlock.setUniformf("u_ball", bx - ox, by, 0f, bright); set3(sBlock, "u_ballColor", fx.ballColor); sBlock.setUniformf("u_time", t)
            Gdx.gl.glDisable(GL20.GL_CULL_FACE); blocks.render(sBlock, GL20.GL_TRIANGLES, 0, 36)
        }
        drawn = n; mark?.invoke("towers")
        Gdx.gl.glDisable(GL20.GL_CULL_FACE)
        noise.bind(1); Gdx.gl.glActiveTexture(GL20.GL_TEXTURE0); Gdx.gl.glBindTexture(GL20.GL_TEXTURE_2D, tex)
        val p = sGround; p.bind(); p.setUniformi("u_skin", 0); p.setUniformi("u_noise", 1); p.setUniformMatrix("u_vp", cam.combined)
        val base = floor(bx / 0.4f) * 0.4f; p.setUniformf("u_base", base - ox); p.setUniformf("u_first", g.first.toFloat() - 0f); p.setUniformf("u_ox", ox); p.setUniformf("u_time", t); p.setUniformf("u_eye", fx.ex - ox, fx.ey, fx.ez)
        for (i in 0..3) { val q = fx.rings[i]; p.setUniformf(ringN[i], q.x - ox, q.r, q.k, q.z); val b = fx.burns[i]; p.setUniformf(burnN[i], b.x - ox, b.z, max(0.1f, b.r), b.k) }
        set3(p, "u_low", low); set3(p, "u_high", high); set3(p, "u_rim", rim); set3(p, "u_mid", mid); set3(p, "u_top", top); set3(p, "u_sun", sun); p.setUniformf("u_sunDir", sx / sl, sy / sl, sz / sl); p.setUniformf("u_heat", fx.heat); p.setUniformf("u_tall", s.waveH)
        p.setUniformf("u_ball", bx - ox, by, 0f, bright); set3(p, "u_ballColor", fx.ballColor)
        val has = s.hasWave; p.setUniformf("u_pocket", (if (has) s.pocket else 0f) - ox, s.landX - ox, if (has) fx.show else 0f, fx.show); p.setUniformf("u_zone", Tuning.PERFECT, Tuning.GOOD, fx.match, fx.novaGlow)
        skin.render(p, GL20.GL_TRIANGLES, 0, cells); mark?.invoke("ground")

        Gdx.gl.glDepthMask(false)
        val k = sSky; k.bind(); noise.bind(0); k.setUniformi("u_noise", 0); k.setUniformMatrix("u_back", back); k.setUniformf("u_eye", cam.position); k.setUniformf("u_time", t); k.setUniformf("u_heat", fx.heat); k.setUniformf("u_sunDir", sx / sl, sy / sl, sz / sl)
        set3(k, "u_top", top); set3(k, "u_mid", mid); set3(k, "u_rim", rim); set3(k, "u_sun", sun); set3(k, "u_high", high)
        full.draw(k); mark?.invoke("sky")          // it sits at the very back, so only the free pixels are painted

        // fire: seen through nothing, adds light
        Gl.premultiplied(); orbs(s, fx, bx, by, t); Gl.additive(); tail(fx, bx, by, t); light(s, fx, bx, by, t); mark?.invoke("fire")
        Gdx.gl.glDisable(GL20.GL_DEPTH_TEST); Gdx.gl.glDepthMask(true); scene.end()
        bloom.run(scene.colorBufferTexture); mark?.invoke("glow")
        Gdx.gl.glViewport(0, 0, Gdx.graphics.backBufferWidth, Gdx.graphics.backBufferHeight); Gl.opaque(); Gl.fresh()
        val q = sFinal; q.bind(); white.bind(2); bloom.result.bind(1); scene.colorBufferTexture.bind(0); q.setUniformi("u_tex", 0); q.setUniformi("u_bloom", 1); q.setUniformi("u_white", 2)
        q.setUniformf("u_bloomAmt", 0.085f); q.setUniformf("u_time", t % 64f); q.setUniformf("u_fringe", fx.fringe); q.setUniformf("u_flash", fx.flash); set3(q, "u_flashColor", fx.flashColor); q.setUniformf("u_grey", fx.grey); q.setUniformf("u_danger", fx.danger); q.setUniformf("u_aspect", outW.toFloat() / outH); q.setUniformf("u_dim", dim)
        for (i in 0..2) { val w = fx.shocks[i]; if (w.k > 0f) { spot(w.x, w.y, w.z, tmp); q.setUniformf(shockN[i], tmp.x, tmp.y, w.r, if (tmp.z < 1f) w.k else 0f) } else q.setUniformf(shockN[i], 0f, 0f, 9f, 0f) }
        full.draw(q); Gdx.gl.glActiveTexture(GL20.GL_TEXTURE0); mark?.invoke("film")
    }
    /** Set by the bench, which has a clock of its own. */
    var step = 0f
    private val tmp = Vector3(); private val ringN = Array(4) { "u_ring[$it]" }; private val burnN = Array(4) { "u_burn[$it]" }; private val shockN = Array(3) { "u_shock[$it]" }

    private fun put(i: Int, x: Float, y: Float, z: Float, kind: Float, w: Float, h: Float, d: Float, taper: Float, ax: Float, az: Float, turn: Float, seed: Float, line: Float, ok: Float, heat: Float, flash: Float) {
        val k = i * 16; val b = blockV; b[k] = x - ox; b[k + 1] = y; b[k + 2] = z; b[k + 3] = kind; b[k + 4] = w; b[k + 5] = h; b[k + 6] = d; b[k + 7] = taper; b[k + 8] = ax; b[k + 9] = az; b[k + 10] = turn; b[k + 11] = seed; b[k + 12] = line; b[k + 13] = ok; b[k + 14] = heat; b[k + 15] = flash
    }

    private var gx = 0f; private var gy = 0f; private var gz = 0f; private var gl = 0f; private var gk = 0f
    /** Rubble never hides the place you aim at: what drifts into the line from your eye to it shrinks away. 1 is in full view. */
    private fun clear(fx: Fx, x: Float, y: Float, z: Float, size: Float): Float {
        if (gl <= 0f) return 1f
        val dx = x - fx.ex; val dy = y - fx.ey; val dz = z - fx.ez; val t = dx * gx + dy * gy + dz * gz; if (t > gl + 1f || t < 0f) return 1f
        val px = dx - gx * t; val py = dy - gy * t; val pz = dz - gz * t; val d = sqrt(px * px + py * py + pz * pz) - size - (if (gk == 1f) 2.6f else 1.9f) * t / gl
        return 1f + (((d / 1.6f).coerceIn(0f, 1f)) - 1f) * gk
    }

    private fun gather(s: Sim, fx: Fx, alpha: Float): Int {
        // the place you aim at while you play, and what ended the run once it is over
        gl = 0f; gk = if (s.dead) 1f else fx.show
        if (s.dead || s.hasWave && fx.show > 0.02f) { gx = (if (s.dead) s.x else s.pocket) - fx.ex; gy = (if (s.dead) s.y else s.ground.height(s.pocket)) - fx.ey; gz = -fx.ez; gl = sqrt(gx * gx + gy * gy + gz * gz); gx /= gl; gy /= gl; gz /= gl }
        var n = 0; val far = s.x + 118f; val late = (1f - alpha) * Tuning.DT
        for (t in s.things) {
            if (t.state == Thing.State.GONE || t.x > far || n >= most || t.kind == Thing.Kind.EYE) continue
            // a circle round it against the edges of the picture: what nobody sees costs nothing
            v.set(t.x - ox, t.y + t.h * 0.5f, -t.zz); if (!cam.frustum.sphereInFrustum(v, t.h * 0.7f + t.w)) continue
            val air = t.state == Thing.State.AIR; val x = if (air) t.x - t.vx * late else t.x; val y = if (air) t.y - t.vy * late else t.y; val turn = if (air) t.turn - t.spin * late else 0f
            when (t.kind) {
                Thing.Kind.TOWER -> put(n++, x, y - 0.3f, t.zz, 1f, t.w, t.h, t.w, 0.62f, t.ax, t.az, turn, t.seed, t.need + 0.3f, if (air || fx.enough(s, t)) 1f else 0f, 0f, if (air) max(0f, 0.5f - t.air * 2f) else 0f)
                Thing.Kind.CITY -> { val q = clear(fx, x, y + t.h * 0.5f, t.zz, max(t.w, t.h * 0.5f) * 0.6f); if (q > 0.03f) put(n++, x, y - 0.2f + t.h * 0.5f * (1f - q), t.zz, 0f, t.w * q, t.h * q, t.w * q * (0.7f + 0.6f * t.seed), if (t.seed > 0.62f) 0.35f else 1f, t.ax, t.az, turn, t.seed, 0f, 0f, if (air) max(0f, 0.6f - t.air) else 0f, 0f) }
                Thing.Kind.BUG -> { val hop = if (air) 0f else abs(kotlin.math.sin(fx.time * 9f + t.seed * 20f)) * 0.35f; put(n++, x, y + hop, t.zz, 3f, 0.8f, 0.75f, 0.9f, 0.3f, if (air) t.ax else 0f, if (air) t.az else 1f, if (air) turn else kotlin.math.sin(fx.time * 9f + t.seed * 20f) * 0.35f, t.seed, 0f, 0f, 0f, 0f) }
                else -> {}
            }
        }
        for (i in 0 until fx.pieces) { if (n >= most) break; val k = i * 17; val p = fx.pc; val z = min(1f, p[k + 14] * 2.5f) * clear(fx, p[k], p[k + 1], p[k + 2], p[k + 6] * 0.6f); if (z > 0.03f) put(n++, p[k], p[k + 1] - p[k + 7] * 0.5f, p[k + 2], 2f, p[k + 6] * z, p[k + 7] * z, p[k + 8] * z, 0.8f, p[k + 9], p[k + 10], p[k + 11], p[k + 15], 0f, 0f, p[k + 13], 0f) }
        return n
    }

    private fun orbs(s: Sim, fx: Fx, bx: Float, by: Float, t: Float) {
        val o = sOrb; o.bind(); noise.bind(0); o.setUniformi("u_noise", 0); o.setUniformMatrix("u_vp", cam.combined); o.setUniformf("u_right", right); o.setUniformf("u_up", up); o.setUniformf("u_time", t); o.setUniformf("u_heat", fx.heat)
        for (e in s.things) {
            if (e.kind != Thing.Kind.EYE || e.state != Thing.State.STAND || e.x > s.x + 110f) continue
            v.set(bx - e.x, by - e.y, 0f); val dx = v.dot(right); val dy = v.dot(up); val l = sqrt(dx * dx + dy * dy) + 0.01f
            o.setUniformf("u_kind", 1f); o.setUniformf("u_at", e.x - ox, e.y, 0f); o.setUniformf("u_size", e.w * 2.8f); o.setUniformf("u_run", dx / l, dy / l, 0f); quad.render(o, GL20.GL_TRIANGLE_STRIP)
        }
        if (fx.ball <= 0f) return
        o.setUniformf("u_kind", 0f); o.setUniformf("u_at", bx - ox, by, 0f); o.setUniformf("u_size", Tuning.R * 2.8f * (1.12f + 0.25f * fx.novaGlow)); o.setUniformf("u_run", 0f, 0f, 0f)
        val g = fx.novaGlow; o.setUniformf("u_color", 2.6f - 1.8f * g, 0.85f + 0.4f * fx.heat + 1.0f * g, 0.25f + 0.6f * fx.heat * fx.heat + 2.2f * g); quad.render(o, GL20.GL_TRIANGLE_STRIP)
    }

    private fun tail(fx: Fx, bx: Float, by: Float, t: Float) {
        val n = min(fx.trailN, Fx.TRAIL); if (n < 4 || fx.ball <= 0f) return
        var c = 0; var along = 0f; var lx = bx; var ly = by
        for (i in 0 until n) {
            val k = ((fx.trailAt - 1 - i + Fx.TRAIL * 2) % Fx.TRAIL) * 7; val a = ((fx.trailAt - 1 - max(0, i - 1) + Fx.TRAIL * 2) % Fx.TRAIL) * 7; val b = ((fx.trailAt - 1 - min(n - 1, i + 1) + Fx.TRAIL * 2) % Fx.TRAIL) * 7
            val x = if (i == 0) bx else fx.trail[k]; val y = if (i == 0) by else fx.trail[k + 1]; along += sqrt((x - lx) * (x - lx) + (y - ly) * (y - ly)); lx = x; ly = y
            v.set(fx.trail[a] - fx.trail[b], fx.trail[a + 1] - fx.trail[b + 1], 0f).crs(cam.direction).nor(); val age = i / (n - 1f); val w = Tuning.R * (0.95f + 0.5f * fx.trail[k + 3]) * (1f - age * 0.55f) * 1.25f; val m = (1f - age) * (1f - age) * fx.trail[k + 3] * 0.9f
            for (side in -1..1 step 2) { trailV[c++] = x - ox + v.x * w * side; trailV[c++] = y + v.y * w * side; trailV[c++] = -v.z * w * side; trailV[c++] = fx.trail[k + 4]; trailV[c++] = fx.trail[k + 5]; trailV[c++] = fx.trail[k + 6]; trailV[c++] = min(1f, m); trailV[c++] = side.toFloat(); trailV[c++] = along }
        }
        trail.setVertices(trailV, 0, c); val p = sTrail; p.bind(); noise.bind(0); p.setUniformi("u_noise", 0); p.setUniformMatrix("u_vp", cam.combined); p.setUniformf("u_time", t); trail.render(p, GL20.GL_TRIANGLE_STRIP, 0, n * 2)
    }

    private fun one(n: Int, x: Float, y: Float, z: Float, size: Float, r: Float, g: Float, b: Float, shape: Float, rx: Float, ry: Float, rz: Float, seed: Float): Int {
        val k = n * 12; val w = sparkV; w[k] = x - ox; w[k + 1] = y; w[k + 2] = z; w[k + 3] = size; w[k + 4] = r; w[k + 5] = g; w[k + 6] = b; w[k + 7] = shape; w[k + 8] = rx; w[k + 9] = ry; w[k + 10] = rz; w[k + 11] = seed; return n + 1
    }
    private fun light(s: Sim, fx: Fx, bx: Float, by: Float, t: Float) {
        var n = 0; val p = fx.sp
        for (i in 0 until fx.sparks) { val k = i * 14; val q = p[k + 7] / p[k + 8]; val shape = p[k + 12]; val m = if (shape == 1f) q * q else min(1f, q * 2f); val st = if (shape == 0f) 0.028f else 0f
            n = if (shape == 3f) one(n, p[k], p[k + 1], p[k + 2], p[k + 6] * q, p[k + 9] * m, p[k + 10] * m, p[k + 11] * m, 3f, -0.001f, 16f, 0f, 0f).also { sparkV[(it - 1) * 12 + 8] = 0f } else one(n, p[k], p[k + 1], p[k + 2], p[k + 6], p[k + 9] * m, p[k + 10] * m, p[k + 11] * m, shape, p[k + 3] * st, p[k + 4] * st, p[k + 5] * st, i * 0.137f) }
        // the thread of light from you to the place you would hit
        if (fx.show > 0.02f && s.mode == Sim.Mode.FALL) { val floor = s.ground.height(s.landX); val long = by - floor - 0.4f; if (long > 0.3f) for (i in 0..7) { val q = (i + 0.5f) / 8f; val x = bx + (s.landX - bx) * q; val y = by - 0.4f - long * q; val m = fx.show * (0.30f + 1.3f * fx.match); n = one(n, x, y, 0f, 0.13f + 0.16f * fx.match, m * (0.9f + 1.4f * fx.match), m * 1.1f, m * (1.5f - 0.9f * fx.match), 0f, 0f, -long / 16f, 0f, 0f) } }
        if (n == 0) return
        sparks.setInstanceData(sparkV, 0, n * 12); val q = sSpark; q.bind(); noise.bind(0); q.setUniformi("u_noise", 0); q.setUniformMatrix("u_vp", cam.combined); q.setUniformf("u_right", right); q.setUniformf("u_up", up); q.setUniformf("u_time", t)
        sparks.render(q, GL20.GL_TRIANGLE_STRIP, 0, 4)
    }

    override fun dispose() { listOf(sSky, sGround, sBlock, sSpark, sOrb, sTrail, sFinal, full, bloom, noise, white, quad, sparks, blocks, trail, skin).forEach { it.dispose() }; scene?.dispose(); Gdx.gl.glDeleteTexture(tex) }
}
