package com.uruj.groundwave.gfx

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.GL30
import com.badlogic.gdx.graphics.Mesh
import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.graphics.PerspectiveCamera
import com.badlogic.gdx.graphics.glutils.FrameBuffer
import com.badlogic.gdx.graphics.glutils.ShaderProgram
import com.badlogic.gdx.math.Matrix4
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.BufferUtils
import com.badlogic.gdx.utils.Disposable
import com.uruj.groundwave.sim.*
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Draws one frame: shadows, the toys, the jelly, the sky, then what flies about, then glow and film. */
class Renderer : Disposable {
    private val full = FullScreen(); private val noise = Noise.fields(); private val white = Noise.white(); private val bloom = Bloom(full)
    private val sSky = Gl.shader("sky", "sky"); private val sGround = Gl.shader("ground", "ground"); private val sToy = Gl.shader("toy", "toy"); private val sDepth = Gl.shader("toy", "depth"); private val sSpark = Gl.shader("spark", "spark"); private val sTrail = Gl.shader("trail", "trail"); private val sFinal = Gl.shader("full", "final")
    private val corner = floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)
    private val sparkV = FloatArray((Fx.MOST + 8) * 12); private val sparks = Mesh(true, 4, 0, Gl.attr(2, "a_corner")).apply { setVertices(corner); enableInstancedRendering(false, Fx.MOST + 8, Gl.attr(4, "i_at"), Gl.attr(4, "i_color"), Gl.attr(4, "i_run")) }
    private val most = intArrayOf(1500, 900, 1100); private val solidV = Array(3) { FloatArray(most[it] * N) }; private val solidN = IntArray(3); private val solids = arrayOf(box(), tube(18), ball(16, 11))
    private val trailV = FloatArray(Fx.TRAIL * 2 * 9); private val trail = Mesh(false, Fx.TRAIL * 2, 0, Gl.attr(3, "a_pos"), Gl.attr(4, "a_color"), Gl.attr(2, "a_uv"))
    private val skin = sheet(); private var cells = 0
    private val tex: Int; private val skinV = BufferUtils.newFloatBuffer(Tuning.CELLS * 2)
    private val cam = PerspectiveCamera(); private val sunCam = OrthographicCamera(); private val back = Matrix4(); private val right = Vector3(); private val up = Vector3(); private val v = Vector3()
    private var scene: FrameBuffer? = null; private var shadowFb = 0; private var shadowTex = 0
    var outW = 0; private set; var outH = 0; private set; var scale = 1f; private set
    var drawn = 0; private set
    /** For the bench: called after each pass with its name. */
    var mark: ((String) -> Unit)? = null

    init {
        val gl = Gdx.gl; tex = gl.glGenTexture(); gl.glBindTexture(GL20.GL_TEXTURE_2D, tex)
        for (p in intArrayOf(GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_TEXTURE_MAG_FILTER)) gl.glTexParameteri(GL20.GL_TEXTURE_2D, p, GL20.GL_NEAREST)
        for (p in intArrayOf(GL20.GL_TEXTURE_WRAP_S, GL20.GL_TEXTURE_WRAP_T)) gl.glTexParameteri(GL20.GL_TEXTURE_2D, p, GL20.GL_CLAMP_TO_EDGE)
        gl.glTexImage2D(GL20.GL_TEXTURE_2D, 0, GL30.GL_RG32F, Tuning.CELLS, 1, 0, GL30.GL_RG, GL20.GL_FLOAT, null)
        // the sun's own picture: only depths, compared by the sampler itself
        shadowTex = gl.glGenTexture(); gl.glBindTexture(GL20.GL_TEXTURE_2D, shadowTex)
        gl.glTexImage2D(GL20.GL_TEXTURE_2D, 0, GL30.GL_DEPTH_COMPONENT24, SHADOW, SHADOW, 0, GL20.GL_DEPTH_COMPONENT, GL20.GL_UNSIGNED_INT, null)
        for (p in intArrayOf(GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_TEXTURE_MAG_FILTER)) gl.glTexParameteri(GL20.GL_TEXTURE_2D, p, GL20.GL_LINEAR)
        for (p in intArrayOf(GL20.GL_TEXTURE_WRAP_S, GL20.GL_TEXTURE_WRAP_T)) gl.glTexParameteri(GL20.GL_TEXTURE_2D, p, GL20.GL_CLAMP_TO_EDGE)
        gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL30.GL_TEXTURE_COMPARE_MODE, GL30.GL_COMPARE_REF_TO_TEXTURE); gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL30.GL_TEXTURE_COMPARE_FUNC, GL20.GL_LEQUAL)
        val was = BufferUtils.newIntBuffer(16); gl.glGetIntegerv(GL20.GL_FRAMEBUFFER_BINDING, was)
        shadowFb = gl.glGenFramebuffer(); gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, shadowFb); gl.glFramebufferTexture2D(GL20.GL_FRAMEBUFFER, GL20.GL_DEPTH_ATTACHMENT, GL20.GL_TEXTURE_2D, shadowTex, 0)
        val none = BufferUtils.newIntBuffer(1); none.put(0, GL20.GL_NONE); Gdx.gl30.glDrawBuffers(1, none); Gdx.gl30.glReadBuffer(GL20.GL_NONE)
        val st = gl.glCheckFramebufferStatus(GL20.GL_FRAMEBUFFER); gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, was.get(0)); if (st != GL20.GL_FRAMEBUFFER_COMPLETE) Gdx.app.error("Groundwave", "GW no shadows: $st")
    }

    private fun solid(f: List<Float>, ix: List<Int>, n: Int) = Mesh(true, f.size / 7, ix.size, Gl.attr(4, "a_corner"), Gl.attr(3, "a_nor")).apply { setVertices(f.toFloatArray()); setIndices(ShortArray(ix.size) { ix[it].toShort() }); enableInstancedRendering(false, most[n], Gl.attr(4, "i_at"), Gl.attr(4, "i_size"), Gl.attr(4, "i_turn"), Gl.attr(4, "i_col"), Gl.attr(2, "i_rest")) }
    /** A box with soft edges: every corner three times, once for each side it belongs to, so the edges between them catch the light. */
    private fun box(): Mesh {
        val f = ArrayList<Float>(); val ix = ArrayList<Int>()
        fun id(sx: Int, sy: Int, sz: Int, a: Int) = ((sx + 1) / 2 + (sy + 1) + (sz + 1) * 2) * 3 + a
        for (sz in intArrayOf(-1, 1)) for (sy in intArrayOf(-1, 1)) for (sx in intArrayOf(-1, 1)) for (a in 0..2) { f += sx.toFloat(); f += sy.toFloat(); f += sz.toFloat(); f += 0f; f += if (a == 0) sx.toFloat() else 0f; f += if (a == 1) sy.toFloat() else 0f; f += if (a == 2) sz.toFloat() else 0f }
        fun quad(a: Int, b: Int, c: Int, d: Int) { ix += a; ix += b; ix += c; ix += c; ix += d; ix += a }
        for (s in intArrayOf(-1, 1)) { quad(id(s, -1, -1, 0), id(s, 1, -1, 0), id(s, 1, 1, 0), id(s, -1, 1, 0)); quad(id(-1, s, -1, 1), id(1, s, -1, 1), id(1, s, 1, 1), id(-1, s, 1, 1)); quad(id(-1, -1, s, 2), id(1, -1, s, 2), id(1, 1, s, 2), id(-1, 1, s, 2)) }
        for (a in intArrayOf(-1, 1)) for (b in intArrayOf(-1, 1)) { quad(id(a, b, -1, 0), id(a, b, 1, 0), id(a, b, 1, 1), id(a, b, -1, 1)); quad(id(a, -1, b, 0), id(a, 1, b, 0), id(a, 1, b, 2), id(a, -1, b, 2)); quad(id(-1, a, b, 1), id(1, a, b, 1), id(1, a, b, 2), id(-1, a, b, 2)) }
        for (x in intArrayOf(-1, 1)) for (y in intArrayOf(-1, 1)) for (z in intArrayOf(-1, 1)) { ix += id(x, y, z, 0); ix += id(x, y, z, 1); ix += id(x, y, z, 2) }
        return solid(f, ix, 0)
    }
    private fun tube(n: Int): Mesh {
        val f = ArrayList<Float>(); val ix = ArrayList<Int>()
        for (r in 0..3) for (i in 0 until n) { val a = 6.2831853f * i / n; val y = if (r < 2) -1f else 1f; val flat = r == 0 || r == 3; f += cos(a); f += y; f += sin(a); f += 0f; f += if (flat) 0f else cos(a); f += if (flat) y else 0f; f += if (flat) 0f else sin(a) }
        for (r in 0..2) for (i in 0 until n) { val a = r * n + i; val b = r * n + (i + 1) % n; ix += a; ix += b; ix += b + n; ix += b + n; ix += a + n; ix += a }
        for (i in 1 until n - 1) { ix += 0; ix += i; ix += i + 1; ix += 3 * n; ix += 3 * n + i; ix += 3 * n + i + 1 }
        return solid(f, ix, 1)
    }
    private fun ball(n: Int, m: Int): Mesh {
        val f = ArrayList<Float>(); val ix = ArrayList<Int>()
        for (j in 0..m) for (i in 0..n) { val b = 3.1415927f * j / m; val a = 6.2831853f * i / n; val x = sin(b) * cos(a); val y = -cos(b); val z = sin(b) * sin(a); f += x; f += y; f += z; f += 1f; f += x; f += y; f += z }
        for (j in 0 until m) for (i in 0 until n) { val a = j * (n + 1) + i; ix += a; ix += a + 1; ix += a + n + 2; ix += a + n + 2; ix += a + n + 1; ix += a }
        return solid(f, ix, 2)
    }

    /** The grid of the skin: fine near your road and near you, coarse where it is far away. */
    private fun sheet(): Mesh {
        val xs = ArrayList<Float>(); var x = -34f; while (x < 118f) { xs += x; x += if (x < 34f) 0.4f else if (x < 60f) 0.8f else 2.4f }
        val zs = ArrayList<Float>(); var z = -62f; while (z < 100f) { zs += z; z += if (z < -44f) 5f else if (z < -26f) 2.2f else if (z < -5f) 1.4f else if (z < 10f) 0.5f else if (z < 26f) 0.8f else if (z < 60f) 2.2f else 8f }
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

    /** Where something in the world stands on the screen, 0 to 1. */
    fun spot(x: Float, y: Float, z: Float, out: Vector3): Vector3 { v.set(x - ox, y, -z).prj(cam.combined); return out.set(v.x * 0.5f + 0.5f, v.y * 0.5f + 0.5f, v.z) }
    private var ox = 0f; private var wx = 0f; private var eyeX = 0f

    fun draw(s: Sim, fx: Fx, alpha: Float, dim: Float = 1f) {
        val scene = scene!!; val t = fx.time; val gl = Gdx.gl; val w = fx.world
        val bx = s.px + (s.x - s.px) * alpha; val by = s.py + (s.y - s.py) * alpha; val br = s.pr + (s.r - s.pr) * alpha
        fx.camera(s, if (step > 0f) step else gl().coerceAtMost(0.05f), outH.toFloat() / outW, bx, by)
        ox = floor(fx.ex / 64f) * 64f          // big numbers lose their fine part on a phone, so everything is drawn near zero
        cam.fieldOfView = fx.fov; cam.viewportWidth = outW.toFloat(); cam.viewportHeight = outH.toFloat(); cam.near = 1f; cam.far = 240f
        cam.position.set(fx.ex - ox, fx.ey, -fx.ez); cam.up.set(0f, 1f, 0f); cam.direction.set(fx.tx - fx.ex, fx.ty - fx.ey, -(fx.tz - fx.ez)).nor(); if (fx.roll != 0f) cam.up.rotate(cam.direction, fx.roll); cam.update()
        back.set(cam.combined).inv(); right.set(cam.direction).crs(cam.up).nor(); up.set(right).crs(cam.direction).nor()
        // the skin as it is between two steps
        val g = s.ground; skinV.clear(); val late = (1f - alpha) * Tuning.DT
        for (i in 0 until Tuning.CELLS) { val k = g.at(g.first + i); val sp = g.v(k); skinV.put(g.u[k] - sp * late); skinV.put(sp) }
        skinV.flip(); gl.glActiveTexture(GL20.GL_TEXTURE0); gl.glBindTexture(GL20.GL_TEXTURE_2D, tex); gl.glTexSubImage2D(GL20.GL_TEXTURE_2D, 0, 0, 0, Tuning.CELLS, 1, GL30.GL_RG, GL20.GL_FLOAT, skinV)

        gather(s, fx, alpha, bx, by, br); drawn = solidN.sum()
        // the sun looks first. It stands high and behind you, so shadows fall away from the road ahead
        val lx = -0.42f; val ly = 0.86f; val lz = -0.30f; val ll = sqrt(lx * lx + ly * ly + lz * lz); sunCam.viewportWidth = 74f; sunCam.viewportHeight = 74f; sunCam.near = 1f; sunCam.far = 150f
        val cx = floor((bx - ox + 17f) / 0.5f) * 0.5f; sunCam.position.set(cx + lx / ll * 70f, 4f + ly / ll * 70f, -(9f + lz / ll * 70f)); sunCam.direction.set(-lx, -ly, lz).nor(); sunCam.up.set(0f, 0f, -1f); sunCam.update()
        Gl.opaque(); gl.glEnable(GL20.GL_DEPTH_TEST); gl.glDepthFunc(GL20.GL_LEQUAL); gl.glDepthMask(true); gl.glDisable(GL20.GL_CULL_FACE)
        val was = binding(); gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, shadowFb); gl.glViewport(0, 0, SHADOW, SHADOW); gl.glClear(GL20.GL_DEPTH_BUFFER_BIT)
        gl.glEnable(GL20.GL_POLYGON_OFFSET_FILL); gl.glPolygonOffset(1.5f, 3f); sDepth.bind(); sDepth.setUniformMatrix("u_vp", sunCam.combined); for (i in 0..2) if (solidN[i] > 0) { solids[i].setInstanceData(solidV[i], 0, solidN[i] * N); solids[i].render(sDepth, GL20.GL_TRIANGLES) }; gl.glDisable(GL20.GL_POLYGON_OFFSET_FILL)
        gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, was); mark?.invoke("shadow")

        scene.begin(); gl.glClearColor(0f, 0f, 0f, 1f); gl.glClear(GL20.GL_COLOR_BUFFER_BIT or GL20.GL_DEPTH_BUFFER_BIT)
        gl.glActiveTexture(GL20.GL_TEXTURE2); gl.glBindTexture(GL20.GL_TEXTURE_2D, shadowTex)
        fun lit(p: ShaderProgram) {
            p.bind(); p.setUniformMatrix("u_vp", cam.combined); p.setUniformf("u_eye", fx.ex - ox, fx.ey, fx.ez); p.setUniformf("u_sunDir", lx / ll, ly / ll, lz / ll); p.setUniformi("u_shadow", 2); p.setUniformMatrix("u_shadowM", sunCam.combined); p.setUniformf("u_time", t); p.setUniformf("u_night", fx.night); p.setUniformf("u_world", w.kind.toFloat())
            set3(p, "u_top", fx.pal[0]); set3(p, "u_low", fx.pal[1]); set3(p, "u_haze", fx.pal[2]); set3(p, "u_sun", fx.pal[3]); set3(p, "u_amb", fx.pal[4]); set3(p, "u_jelly", fx.pal[5]); set3(p, "u_jelly2", fx.pal[6])
        }
        lit(sToy); set3(sToy, "u_paint", w.second); for (i in 0..2) if (solidN[i] > 0) solids[i].render(sToy, GL20.GL_TRIANGLES)
        mark?.invoke("toys")
        noise.bind(1); gl.glActiveTexture(GL20.GL_TEXTURE0); gl.glBindTexture(GL20.GL_TEXTURE_2D, tex)
        val p = sGround; lit(p); p.setUniformi("u_skin", 0); p.setUniformi("u_noise", 1); val base = floor(bx / 0.4f) * 0.4f; p.setUniformf("u_base", base - ox); p.setUniformf("u_first", g.first.toFloat()); p.setUniformf("u_ox", ox); set3(p, "u_deep", fx.pal[7]); set3(p, "u_line", fx.pal[8]); set3(p, "u_hot", w.hot)
        for (i in 0..3) { val q = fx.rings[i]; p.setUniformf(ringN[i], q.x - ox, q.r, q.k, q.z); val b = fx.burns[i]; p.setUniformf(burnN[i], b.x - ox, b.z, b.r, b.k) }
        var pads = 0; for (o in s.things) { if (pads == 3) break; if (!o.lane || o.state != Thing.State.STAND || o.x < bx) continue; val far = o.x - bx; if (far > 62f) continue; val e = o.px + (o.x - o.px) * alpha - o.w * 0.5f; val a = e - (if (o.boss) Tuning.RUN * s.pace * Tuning.STOMP * 0.9f else s.reach(o)) - br; p.setUniformf(padN[pads++], a - ox, e - ox, min(1f, (62f - far) / 14f) * (if (s.big && !o.boss) 0f else 1f), if (bx > a) 1f else 0f) }
        while (pads < 3) p.setUniformf(padN[pads++], 0f, 1f, 0f, 0f)
        skin.render(p, GL20.GL_TRIANGLES, 0, cells); mark?.invoke("ground")

        gl.glDepthMask(false)
        val k = sSky; k.bind(); noise.bind(0); k.setUniformi("u_noise", 0); k.setUniformMatrix("u_back", back); k.setUniformf("u_from", cam.position); k.setUniformf("u_time", t); k.setUniformf("u_night", fx.night); k.setUniformf("u_world", w.kind.toFloat()); val dl = sqrt(0.86f * 0.86f + 0.13f * 0.13f + 0.56f * 0.56f); k.setUniformf("u_discDir", 0.86f / dl, 0.13f / dl, -0.56f / dl)
        set3(k, "u_top", fx.pal[0]); set3(k, "u_low", fx.pal[1]); set3(k, "u_haze", fx.pal[2]); set3(k, "u_sun", fx.pal[3]); set3(k, "u_line", fx.pal[8]); set3(k, "u_jelly2", fx.pal[6])
        full.draw(k); mark?.invoke("sky")          // it sits at the very back, so only the free pixels are painted

        Gl.premultiplied(); tail(fx, w, bx, by, br); light(fx, t); mark?.invoke("splash")
        gl.glDisable(GL20.GL_DEPTH_TEST); gl.glDepthMask(true); scene.end()
        bloom.run(scene.colorBufferTexture); mark?.invoke("glow")
        gl.glViewport(0, 0, Gdx.graphics.backBufferWidth, Gdx.graphics.backBufferHeight); Gl.opaque(); Gl.fresh()
        val q = sFinal; q.bind(); white.bind(2); bloom.result.bind(1); scene.colorBufferTexture.bind(0); q.setUniformi("u_tex", 0); q.setUniformi("u_bloom", 1); q.setUniformi("u_white", 2)
        q.setUniformf("u_bloomAmt", if (w === Reef) 0.26f else 0.09f); q.setUniformf("u_time", t % 64f); q.setUniformf("u_fringe", fx.fringe); q.setUniformf("u_flash", fx.flash); set3(q, "u_flashColor", fx.flashColor); q.setUniformf("u_grey", fx.grey); q.setUniformf("u_fever", w.fever); q.setUniformf("u_aspect", outW.toFloat() / outH); q.setUniformf("u_dim", dim)
        for (i in 0..2) { val z = fx.shocks[i]; if (z.k > 0f) { spot(z.x, z.y, z.z, tmp); q.setUniformf(shockN[i], tmp.x, tmp.y, z.r, if (tmp.z < 1f) z.k else 0f) } else q.setUniformf(shockN[i], 0f, 0f, 9f, 0f) }
        full.draw(q); gl.glActiveTexture(GL20.GL_TEXTURE0); mark?.invoke("film")
    }
    private val bind = BufferUtils.newIntBuffer(16)
    private fun binding(): Int { bind.clear(); Gdx.gl.glGetIntegerv(GL20.GL_FRAMEBUFFER_BINDING, bind); return bind.get(0) }
    private fun gl() = Gdx.graphics.deltaTime
    /** Set by the bench, which has a clock of its own. */
    var step = 0f
    private val tmp = Vector3(); private val ringN = Array(4) { "u_ring[$it]" }; private val padN = Array(3) { "u_pad[$it]" }; private val burnN = Array(4) { "u_burn[$it]" }; private val shockN = Array(3) { "u_shock[$it]" }

    private fun put(mesh: Int, x: Float, y: Float, z: Float, mat: Float, w: Float, h: Float, d: Float, taper: Float, qx: Float, qy: Float, qz: Float, qw: Float, r: Float, g: Float, b: Float, white: Float = 0f, wide: Float = 1f, tall: Float = 1f) {
        if (solidN[mesh] >= most[mesh]) return; val k = solidN[mesh]++ * N; val a = solidV[mesh]
        a[k] = x - ox; a[k + 1] = y; a[k + 2] = z; a[k + 3] = mat; a[k + 4] = w; a[k + 5] = h; a[k + 6] = d; a[k + 7] = taper; a[k + 8] = qx; a[k + 9] = qy; a[k + 10] = qz; a[k + 11] = qw; a[k + 12] = r; a[k + 13] = g; a[k + 14] = b; a[k + 15] = white; a[k + 16] = wide; a[k + 17] = tall
    }

    /** Every solid thing of this frame as a list of boxes, tubes and balls. */
    private fun gather(s: Sim, fx: Fx, alpha: Float, bx: Float, by: Float, br: Float) {
        solidN.fill(0); val w = fx.world; val t = fx.time
        fun thing(q: Thing) {
            val x = q.px + (q.x - q.px) * alpha; val z = q.pz + (q.z - q.pz) * alpha; val y = q.py + (q.y - q.py) * alpha; if (x < bx - 26f || x > bx + (if (q.boss) 130f else 100f)) return
            if (q.look == null || q.lookOf != w.kind + 1) { q.look = w.model(q); q.lookOf = w.kind + 1 }
            @Suppress("UNCHECKED_CAST") val m = q.look as List<Part>; val sy = 1f + q.sq; val sx = 1f - 0.45f * q.sq; val air = q.state == Thing.State.AIR; val size = if (q.boss) 1f else q.size; val ripe = if (q.lane && !q.boss && q.state == Thing.State.STAND && !s.dead && x > bx && !s.big) s.ripe(q) else 0f
            // standing things lean and rock about their foot, flying ones turn about their middle
            var ax = q.ax; var az = q.az; var a = q.pturn + (q.turn - q.pturn) * alpha; val pivot = if (air) q.h * 0.5f * size else 0f
            if (!air) { ax = 0f; az = 1f; a = 0.16f * q.rock * sin(t * 21f + q.seed * 6f); if (q.lane && q.failed) a -= 0.05f; if (ripe > 0f) a += 0.022f * sin(t * 55f) * ripe }
            val c = cos(a * 0.5f); val n = sin(a * 0.5f); val qx = ax * n; val qz = az * n; val far = !q.boss && (x - bx > 45f || z > 34f); val white = if (q.lane && q.state == Thing.State.HIT) 0.12f else if (air && q.air < 0.10f) 0.8f * (1f - q.air / 0.10f) else if (ripe > 0f) 0.05f + 0.15f * ripe else 0f
            for (i in m.indices) { val o = m[i]; if (far && i > 3) break
                val lx = o.x * size * sx; val ly = o.y * size * sy - pivot; val lz = o.z * size * sx
                // turn the offset: v + 2 q x (q x v + w v)
                val cx = -qz * ly + c * lx; val cy = qz * lx - qx * lz + c * ly; val cz = qx * ly + c * lz
                val rx = lx + 2f * (-qz * cy); val ry = ly + 2f * (qz * cx - qx * cz); val rz = lz + 2f * (qx * cy)
                put(o.mesh, x + rx, y + pivot + ry, z + rz, o.mat, o.w * size * sx, o.h * size * sy, o.d * size * sx, o.taper, qx, 0f, qz, c, o.c[0], o.c[1], o.c[2], white, size * sx, size * sy) }
        }
        for (q in s.things) if (q.state == Thing.State.STAND || q.state == Thing.State.HIT) thing(q)
        for (q in s.sky) thing(q); s.boss?.let { if (it.state == Thing.State.AIR) thing(it) }
        // crumbs, drops and confetti
        val pc = fx.pc; for (i in 0 until fx.pieces) { val k = i * 19; val a = pc[k + 11]; val n = sin(a * 0.5f); val f = min(1f, pc[k + 16] * 5f); put(pc[k + 18].toInt(), pc[k], pc[k + 1], pc[k + 2], 0f, pc[k + 6] * f, pc[k + 7] * f, pc[k + 8] * f, 1f, pc[k + 9] * n, 0f, pc[k + 10] * n, cos(a * 0.5f), pc[k + 13], pc[k + 14], pc[k + 15]) }
        if (fx.ball > 0f) you(s, fx, w, bx, by, br)
        clouds(fx, w, bx, t)
        // the column of a slam: solid and bright, so nobody can miss it
        if (fx.beam > 0f) { val lo = if (s.mode == Sim.Mode.SLAM) by else fx.beamTo; val h = max(0.3f, fx.beamY + 1.5f - lo); val q = fx.beam * fx.beam; val b = w.hot; put(1, fx.beamX, lo + h * 0.5f, 0f, 6f, br * 2.3f * q, h, br * 2.3f * q, 0.25f, 0f, 0f, 0f, 1f, b[0], b[1], b[2]) }
    }

    /** You: a glossy ball with two big eyes that sees everything coming. */
    private fun you(s: Sim, fx: Fx, w: World, x: Float, y: Float, r: Float) {
        val long = if (s.mode == Sim.Mode.SLAM) 0.55f else fx.sq; val h = r * 2f * (1f + long); val d = r * 2f * (1f - 0.40f * long); val c = w.ball; val low = if (long < 0f) -r * -long * 0.8f else 0f
        put(2, x, y + low, 0f, 0f, d, h, d, 1f, 0f, 0f, 0f, 1f, c[0], c[1], c[2])
        // the face looks half ahead and half at you
        val f = 1.18f; val fx1 = cos(f); val fz = -sin(f); val shut = fx.blink > 0f || s.mode == Sim.Mode.CONTACT; val wide = 1f + 0.35f * fx.fear; val e = d * 0.40f * wide; val lookY = if (s.mode == Sim.Mode.SLAM) -0.5f else 0.10f - 0.1f * fx.fear
        for (k in intArrayOf(-1, 1)) { val sx = -fz * k * d * 0.20f; val sz = fx1 * k * d * 0.20f; val ex = x + fx1 * d * 0.36f + sx; val ez = fz * d * 0.36f + sz; val ey = y + low + h * 0.11f; val eh = if (shut) e * 0.16f else e * (1f + 0.25f * long); val yaw = -f * 0.5f
            put(2, ex, ey, ez, 0f, e, eh, e, 1f, 0f, sin(-yaw), 0f, cos(yaw), 1.0f, 1.0f, 1.0f)
            if (!shut) { val p = e * (0.52f - 0.14f * fx.fear); put(2, ex + fx1 * e * 0.33f, ey + lookY * e * 0.3f, ez + fz * e * 0.33f, 0f, p, p, p, 1f, 0f, 0f, 0f, 1f, 0.004f, 0.004f, 0.01f) } }
    }

    /** What floats far behind: fat clouds, jellyfish, or worse. */
    private fun clouds(fx: Fx, w: World, bx: Float, t: Float) {
        val a = floor((bx - 30f) / 15f).toInt()
        for (i in a..a + 9) {
            val r = hash(i); val q = hash(i * 7 + 3); if (r < 0.25f) continue; val x = i * 15f + 6f * q + bx * 0f; val z = 34f + 34f * hash(i * 3 + 1); val y = 17f + 19f * q + 0.7f * sin(t * 0.5f + r * 6f); val k = 1.5f + 2.2f * hash(i * 5 + 2)
            when (w.kind) {
                0 -> { val c = if (fx.night > 0.8f) 0.55f else 0.95f; for (j in 0..3) put(2, x + (j - 1.5f) * k * 1.25f, y + (if (j == 1 || j == 2) k * 0.45f else 0f), z, 8f, k * (if (j == 1) 2.7f else 2.1f), k * (if (j == 1) 2.2f else 1.5f), k * 1.9f, 1f, 0f, 0f, 0f, 1f, c, c, c * 1.03f)
                    if (r > 0.80f) { val b = w.paints[i.and(7) % w.paints.size]; val hx = x + 8f; val hy = y - 3f; val hz = z - 16f; put(2, hx, hy, hz, 0f, 4.4f, 5.0f, 4.4f, 1f, 0f, 0f, 0f, 1f, b[0], b[1], b[2]); put(1, hx, hy - 2.7f, hz, 0f, 1.5f, 1.4f, 1.5f, 1.6f, 0f, 0f, 0f, 1f, b[0], b[1], b[2]); put(0, hx, hy - 4.2f, hz, 0f, 1.1f, 0.9f, 1.1f, 1f, 0f, 0f, 0f, 1f, 0.32f, 0.12f, 0.03f) } }
                1 -> { val beat = sin(t * 2.2f + r * 20f); val b = w.paints[(i and 7) % w.paints.size]; val s = k * 1.5f; val yy = y + beat * 0.5f; put(2, x, yy, z - 14f, 7f, s * (1.7f - 0.16f * beat), s * (1.1f + 0.14f * beat), s * (1.7f - 0.16f * beat), 1f, 0f, 0f, 0f, 1f, b[0], b[1], b[2]); for (j in 0..4) { val an = j * 1.2566f; val sw = 0.16f * sin(t * 1.6f + j); put(1, x + cos(an) * s * 0.45f, yy - s * 1.0f, z - 14f + sin(an) * s * 0.45f, 7f, 0.20f * s * 0.6f, s * 1.9f, 0.2f, 1f, 0f, 0f, sin(sw), cos(sw), b[0], b[1], b[2]) } }
                else -> { val b = w.paints[(i and 7) % w.paints.size]; if (r < 0.62f) { val sp = t * (0.5f + r); put(0, x, y, z - 12f, 3f, k * 1.5f, k * 1.5f, k * 1.5f, 1f, 0.6f * sin(sp), 0.6f * sin(sp), 0.52f * sin(sp), cos(sp), w.paints[4][0], w.paints[4][1], w.paints[4][2]) } else { val an = 0.22f * sin(t * 0.8f + r * 9f); put(2, x, y, z - 12f, 5f, k * 1.9f, k * 1.9f, k * 1.9f, 1f, 0f, sin(an), 0f, cos(an), b[0], b[1], b[2]) } }
            }
        }
    }
    private fun hash(i: Int): Float { var h = i * 374761393 + 668265263; h = (h xor (h ushr 13)) * 1274126177; return ((h xor (h ushr 16)) and 0xFFFF) / 65536f }

    /** The ribbon behind you. */
    private fun tail(fx: Fx, w: World, bx: Float, by: Float, br: Float) {
        val n = fx.trailN; if (n < 4 || fx.ball <= 0f) return
        var k = 0; var px = bx; var py = by
        for (i in 0 until n) {
            val j = ((fx.trailAt - 1 - i + Fx.TRAIL) % Fx.TRAIL) * 4; val x = if (i == 0) bx else fx.trail[j]; val y = if (i == 0) by else fx.trail[j + 1]
            var dx = x - px; var dy = y - py; val l = sqrt(dx * dx + dy * dy); if (l > 0.001f) { dx /= l; dy /= l } else { dx = -1f; dy = 0f }; px = x; py = y
            // across the way it went, seen from the camera
            v.set(dx, dy, 0f).crs(cam.direction).nor(); val f = 1f - i / (n - 1f); val r = br * 0.82f * f
            for (e in intArrayOf(-1, 1)) { trailV[k] = x + v.x * r * e - ox; trailV[k + 1] = y + v.y * r * e; trailV[k + 2] = -(v.z * r * e); val c = fx.pal[8]; trailV[k + 3] = c[0]; trailV[k + 4] = c[1]; trailV[k + 5] = c[2]; trailV[k + 6] = min(1f, f * 2.2f) * 0.92f; trailV[k + 7] = e.toFloat(); trailV[k + 8] = f; k += 9 }
        }
        trail.setVertices(trailV, 0, k); sTrail.bind(); sTrail.setUniformMatrix("u_vp", cam.combined); set3(sTrail, "u_hot", w.hot); trail.render(sTrail, GL20.GL_TRIANGLE_STRIP, 0, k / 9)
    }

    private fun light(fx: Fx, t: Float) {
        val sp = fx.sp; var n = 0
        for (i in 0 until fx.sparks) { val k = i * 14; val o = n++ * 12; val f = (sp[k + 7] / sp[k + 8]).coerceIn(0f, 1f); val shape = sp[k + 12]; val s = if (shape == 12f) sp[k + 6] * (0.55f + 0.45f * min(1f, (1f - f) * 4f)) * min(1f, f * 3f) else sp[k + 6] * min(1f, f * 2.2f)
            sparkV[o] = sp[k] - ox; sparkV[o + 1] = sp[k + 1]; sparkV[o + 2] = sp[k + 2]; sparkV[o + 3] = s; sparkV[o + 4] = sp[k + 9]; sparkV[o + 5] = sp[k + 10]; sparkV[o + 6] = sp[k + 11]; sparkV[o + 7] = shape; sparkV[o + 8] = 0f; sparkV[o + 9] = 0f; sparkV[o + 10] = 0f; sparkV[o + 11] = (i * 0.37f) % 1f }
        if (n == 0) return
        sparks.setInstanceData(sparkV, 0, n * 12); sSpark.bind(); noise.bind(0); sSpark.setUniformi("u_noise", 0); sSpark.setUniformMatrix("u_vp", cam.combined); sSpark.setUniformf("u_right", right); sSpark.setUniformf("u_up", up); sSpark.setUniformf("u_time", t); sparks.render(sSpark, GL20.GL_TRIANGLE_STRIP, 0, 4)
    }

    override fun dispose() { scene?.dispose(); bloom.dispose(); full.dispose(); noise.dispose(); white.dispose(); listOf(sSky, sGround, sToy, sDepth, sSpark, sTrail, sFinal).forEach { it.dispose() }; solids.forEach { it.dispose() }; sparks.dispose(); trail.dispose(); skin.dispose(); Gdx.gl.glDeleteTexture(tex); Gdx.gl.glDeleteTexture(shadowTex); Gdx.gl.glDeleteFramebuffer(shadowFb) }
    private companion object { const val SHADOW = 1024; const val N = 18 }
}
