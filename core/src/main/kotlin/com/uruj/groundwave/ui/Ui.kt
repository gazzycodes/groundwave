package com.uruj.groundwave.ui

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Mesh
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator
import com.badlogic.gdx.utils.Align
import com.badlogic.gdx.utils.Disposable
import com.uruj.groundwave.gfx.Gl
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Text, panels and buttons. Every button is a thick piece of plastic with a foot you can see, and it goes down when you press it. */
class Ui : Disposable {
    var w = 1f; var h = 1f; var u = 1f; var top = 0f; var bottom = 0f
    lateinit var title: BitmapFont; lateinit var huge: BitmapFont; lateinit var big: BitmapFont; lateinit var mid: BitmapFont; lateinit var small: BitmapFont
    /** For dark words on bright buttons: no edge, or it looks smudged. */
    lateinit var ink: BitmapFont; lateinit var note: BitmapFont
    private val shader = Gl.shader("sprite", "sprite")
    val batch = SpriteBatch(600, shader)
    private val panels = Gl.shader("panel", "panel")
    private val F = 18; private val MAX = 420
    private val v = FloatArray(MAX * 4 * F); private var n = 0
    private val mesh = Mesh(false, MAX * 4, MAX * 6, Gl.attr(2, "a_pos"), Gl.attr(4, "a_box"), Gl.attr(4, "a_fill"), Gl.attr(4, "a_line"), Gl.attr(4, "a_style")).apply {
        val ix = ShortArray(MAX * 6); for (i in 0 until MAX) { val q = i * 4; intArrayOf(q, q + 1, q + 2, q + 2, q + 3, q).forEachIndexed { k, j -> ix[i * 6 + k] = j.toShort() } }; setIndices(ix)
    }
    private class Label(var text: String, var font: BitmapFont, var x: Float, var y: Float, var width: Float, var align: Int, val c: Color, var scale: Float) { var wrap = false }
    private val labels = ArrayList<Label>(); private var used = 0
    private val layout = GlyphLayout()

    // touches this frame
    var downX = -1f; var downY = -1f; var tapX = -1f; var tapY = -1f; private var pressX = -1f; private var pressY = -1f
    private class Hit(val x: Float, val y: Float, val w: Float, val h: Float, val name: String)
    private val hits = ArrayList<Hit>(); private var lastHits = ArrayList<Hit>()

    fun resize(width: Int, height: Int, insetTop: Int, insetBottom: Int) {
        w = width.toFloat(); h = height.toFloat(); u = min(w / 1080f, h / 1900f)
        top = h - insetTop - 34f * u; bottom = insetBottom + 34f * u
        if (this::title.isInitialized) listOf(title, huge, big, mid, small, ink, note).forEach { it.dispose() }
        val g = FreeTypeFontGenerator(Gdx.files.internal("fonts/toy.ttf"))
        fun f(size: Float, edge: Float) = g.generateFont(FreeTypeFontGenerator.FreeTypeFontParameter().apply {
            this.size = (size * u).toInt().coerceAtLeast(8); characters = " !\"#%&'()*+,-./0123456789:;<=>?ABCDEFGHIJKLMNOPQRSTUVWXYZ[]abcdefghijklmnopqrstuvwxyz"
            minFilter = Texture.TextureFilter.Linear; magFilter = Texture.TextureFilter.Linear
            borderWidth = edge * u; borderColor = Color(0.13f, 0.04f, 0.22f, 1f); spaceX = (-edge * u * 0.9f).toInt()
        }).apply { setUseIntegerPositions(false); data.getGlyph(' ')?.let { it.xadvance = (size * u * 0.27f + edge * u * 0.9f).toInt() } }
        title = f(250f, 15f); huge = f(150f, 10f); big = f(84f, 7f); mid = f(52f, 5f); small = f(40f, 4f); ink = f(72f, 0f); note = f(42f, 0f)
        g.dispose()
    }

    fun begin() { n = 0; used = 0; lastHits = ArrayList(hits); hits.clear() }

    /** True if a finger landing here belongs to a button and not to the game. */
    /** The button under a finger, if there is one. */
    fun nameAt(x: Float, y: Float): String? = hits.lastOrNull { x in it.x..(it.x + it.w) && y in it.y..(it.y + it.h) }?.name
    /** Hears the name of every button that was pressed. */
    var heard: ((String) -> Unit)? = null
    fun covers(x: Float, y: Float) = hits.any { x in it.x..(it.x + it.w) && y in it.y..(it.y + it.h) }
    /** Middle of the button whose name starts with [word], if it is on screen. For tests. */
    fun find(word: String): Pair<Float, Float>? = hits.lastOrNull { it.name.startsWith(word) }?.let { it.x + it.w / 2 to it.y + it.h / 2 }
    private var mapped = 0
    /** Where every button is, once after each change. Lets a test on a phone press them by name. */
    fun map(): String? {
        var k = hits.size; for (i in hits.indices) k = k * 31 + hits[i].name.hashCode() + hits[i].y.toInt()
        if (k == mapped) return null
        mapped = k; return hits.joinToString(";") { "${it.name.replace(' ', '_')}=${(it.x + it.w / 2).toInt()},${(h - it.y - it.h / 2).toInt()}" }
    }
    fun touchDown(x: Float, y: Float) { pressX = x; pressY = y; downX = x; downY = y }
    fun touchUp(x: Float, y: Float) { tapX = x; tapY = y; downX = -1f }
    fun endTouches() { tapX = -1f; tapY = -1f }

    fun panel(x: Float, y: Float, pw: Float, ph: Float, corner: Float, fr: Float, fg: Float, fb: Float, fa: Float,
              lr: Float = 0f, lg: Float = 0f, lb: Float = 0f, la: Float = 0f, line: Float = 0f, glow: Float = 0f, shine: Float = 0f, rot: Float = 0f) {
        if (n + 4 * F > v.size) return
        val hw = pw / 2; val hh = ph / 2; val cx = x + hw; val cy = y + hh; val m = 2f + glow
        val c = cos(rot); val s = sin(rot)
        for (k in 0 until 4) {
            val lx = (hw + m) * (if (k == 0 || k == 3) -1 else 1); val ly = (hh + m) * (if (k < 2) -1 else 1)
            v[n] = cx + lx * c - ly * s; v[n + 1] = cy + lx * s + ly * c; v[n + 2] = lx; v[n + 3] = ly; v[n + 4] = hw; v[n + 5] = hh
            v[n + 6] = fr; v[n + 7] = fg; v[n + 8] = fb; v[n + 9] = fa; v[n + 10] = lr; v[n + 11] = lg; v[n + 12] = lb; v[n + 13] = la
            v[n + 14] = min(corner, min(hw, hh)); v[n + 15] = line; v[n + 16] = glow; v[n + 17] = shine; n += F
        }
    }

    fun text(t: String, f: BitmapFont, x: Float, y: Float, width: Float, align: Int, r: Float, g: Float, b: Float, a: Float = 1f, scale: Float = 1f, wrap: Boolean = false) {
        if (a <= 0.01f) return
        val l = if (used < labels.size) labels[used] else Label("", f, 0f, 0f, 0f, 0, Color(), 1f).also { labels += it }
        used++
        l.text = t; l.font = f; l.x = x; l.y = y; l.width = width; l.align = align; l.c.set(r, g, b, a.coerceAtMost(1f)); l.scale = scale; l.wrap = wrap
    }
    fun center(t: String, f: BitmapFont, y: Float, r: Float = 1f, g: Float = 1f, b: Float = 1f, a: Float = 1f, scale: Float = 1f) = text(t, f, 0f, y, w, Align.center, r, g, b, a, scale)
    fun width(t: String, f: BitmapFont): Float { layout.setText(f, t); return layout.width }
    /** How tall a text gets when it is folded into [bw]. */
    fun tall(t: String, f: BitmapFont, bw: Float, scale: Float): Float { f.data.setScale(scale); layout.setText(f, t, Color.WHITE, bw, Align.left, true); f.data.setScale(1f); return layout.height }
    /** Folded text, a little smaller when it would not fit into [bh]. */
    fun para(t: String, f: BitmapFont, x: Float, y: Float, bw: Float, bh: Float, r: Float, g: Float, b: Float, a: Float = 1f, scale: Float = 1f, align: Int = Align.left) {
        var k = scale; while (k > scale * 0.68f && tall(t, f, bw, k) > bh) k *= 0.95f
        text(t, f, x, y, bw, align, r, g, b, a, k, true)
    }
    /** A piece of a texture, drawn at once, over what was queued before. */
    fun picture(t: Texture, x: Float, y: Float, pw: Float, ph: Float, u0: Float, v0: Float, u1: Float, v1: Float, k: Float = 1f) {
        flush(); Gl.premultiplied()
        batch.projectionMatrix.setToOrtho2D(0f, 0f, w, h); batch.begin(); batch.setColor(k, k, k, 1f); batch.draw(t, x, y, pw, ph, u0, v0, u1, v1); batch.setColor(1f, 1f, 1f, 1f); batch.end()
    }
    fun hit(name: String, x: Float, y: Float, bw: Float, bh: Float, pad: Float = 14f * u): Boolean {
        val a = x - pad; val b = y - pad; val c = bw + pad * 2; val d = bh + pad * 2
        hits += Hit(a, b, c, d, name)
        fun inside(px: Float, py: Float) = px in a..(a + c) && py in b..(b + d)
        val yes = tapX >= 0 && inside(tapX, tapY) && inside(pressX, pressY)
        if (yes) heard?.invoke(name)
        return yes
    }
    fun pressed(x: Float, y: Float, bw: Float, bh: Float) = downX >= 0 && downX in x..(x + bw) && downY in y..(y + bh)

    /** The colours of the world you are in: the bright one, its foot, the ink on it. */
    var paint = intArrayOf(0xFFD21F, 0xD98A00, 0x4A1A5E)
    private fun r(c: Int) = ((c shr 16) and 255) / 255f
    private fun g(c: Int) = ((c shr 8) and 255) / 255f
    private fun b(c: Int) = (c and 255) / 255f
    /** A thick piece of plastic. Returns how far it is pressed down. */
    private fun slab(x: Float, y: Float, bw: Float, bh: Float, face: Int, foot: Int, down: Boolean, corner: Float, lift: Float = 14f * u, a: Float = 1f): Float {
        val d = if (down) lift * 0.75f else 0f
        panel(x - 5f * u, y - lift - 5f * u, bw + 10f * u, bh + lift + 10f * u - d, corner + 5f * u, 0.13f, 0.04f, 0.22f, a)
        panel(x, y - lift, bw, bh, corner, r(foot), g(foot), b(foot), a); panel(x, y - d, bw, bh, corner, r(face), g(face), b(face), a)
        panel(x + corner * 0.5f, y - d + bh - bh * 0.26f, bw - corner, bh * 0.14f, bh, 1f, 1f, 1f, 0.38f * a); return d
    }
    /** The one big action on a screen. */
    fun primary(t: String, x: Float, y: Float, bw: Float, bh: Float, beat: Float = 0f, a: Float = 1f): Boolean {
        val p = pressed(x, y, bw, bh); val k = (if (p) 0f else 7f * beat) * u; val d = slab(x - k, y - k * 0.5f, bw + 2 * k, bh + k, paint[0], paint[1], p, bh * 0.36f, 18f * u, a)
        val s = min(1.2f, (bw - 70f * u) / (width(t, ink) + 1f)) * (1f + 0.02f * beat); text(t, ink, x, y - d + bh / 2 + ink.capHeight * s / 2, bw, Align.center, r(paint[2]), g(paint[2]), b(paint[2]), a, s)
        return hit(t, x, y - 18f * u, bw, bh + 18f * u)
    }
    /** Everything else you can press: white plastic. */
    fun secondary(t: String, x: Float, y: Float, bw: Float, bh: Float, big: Boolean = true): Boolean {
        val p = pressed(x, y, bw, bh); val d = slab(x, y, bw, bh, 0xFFFFFF, 0xB9B2D6, p, bh * 0.36f)
        val f = note; val s = min(if (big) 1.2f else 1f, (bw - 40f * u) / (width(t, f) + 1f)); text(t, f, x, y - d + bh / 2 + f.capHeight * s / 2, bw, Align.center, 0.29f, 0.10f, 0.37f, 1f, s)
        return hit(t, x, y - 14f * u, bw, bh + 14f * u, 6f * u)
    }
    fun forgetTouch() { pressX = -1f; pressY = -1f; downX = -1f; tapX = -1f }
    /** A square button with a sign on it: 0 pause, 1 settings, 2 back, 3 on. */
    fun round(x: Float, y: Float, d: Float, icon: Int, on: Boolean = true): Boolean {
        val p = pressed(x, y, d, d); val q = slab(x, y, d, d, if (on) 0xFFFFFF else 0xC9C2DE, 0xB9B2D6, p, d * 0.30f, 10f * u); val cx = x + d / 2; val cy = y + d / 2 - q
        fun bar(bx: Float, by: Float, bw: Float, bh: Float, rot: Float = 0f) = panel(cx + bx * d - bw * d / 2, cy + by * d - bh * d / 2, bw * d, bh * d, d, 0.29f, 0.10f, 0.37f, 1f, rot = rot)
        when (icon) {
            0 -> { bar(-0.13f, 0f, 0.14f, 0.42f); bar(0.13f, 0f, 0.14f, 0.42f) }
            2 -> { bar(-0.03f, 0.095f, 0.34f, 0.12f, 0.785f); bar(-0.03f, -0.095f, 0.34f, 0.12f, -0.785f) }
            3 -> { bar(0.03f, 0.095f, 0.34f, 0.12f, -0.785f); bar(0.03f, -0.095f, 0.34f, 0.12f, 0.785f) }
            1 -> for (i in -1..1) { bar(0f, i * 0.18f, 0.54f, 0.06f); bar(if (i == 0) 0.12f else -0.11f, i * 0.18f, 0.15f, 0.15f) }
        }
        return hit(when (icon) { 0 -> "pause"; 1 -> "settings"; 2 -> "previous"; else -> "next" }, x, y, d, d)
    }
    fun toggle(t: String, sub: String, on: Boolean, x: Float, y: Float, bw: Float, bh: Float): Boolean {
        val p = pressed(x, y, bw, bh); val d = slab(x, y, bw, bh, 0xFFFFFF, 0xB9B2D6, p, 34f * u, 10f * u)
        text(t, note, x + 40f * u, y - d + bh / 2 + (if (sub.isEmpty()) note.capHeight * 1.1f / 2 else note.capHeight * 1.1f + 6f * u), bw, Align.left, 0.29f, 0.10f, 0.37f, 1f, 1.1f)
        if (sub.isNotEmpty()) text(sub, note, x + 40f * u, y - d + bh / 2 - 10f * u, bw, Align.left, 0.52f, 0.42f, 0.62f, 1f, 0.72f)
        val sw = 128f * u; val sh = 68f * u; val sx = x + bw - sw - 30f * u; val sy = y - d + (bh - sh) / 2; val k = sh - 14f * u
        if (on) panel(sx, sy, sw, sh, sh, 0.10f, 0.74f, 0.45f, 1f, 0.13f, 0.04f, 0.22f, 1f, 5f * u) else panel(sx, sy, sw, sh, sh, 0.66f, 0.62f, 0.76f, 1f, 0.13f, 0.04f, 0.22f, 1f, 5f * u)
        panel(if (on) sx + sw - k - 7f * u else sx + 7f * u, sy + 7f * u, k, k, k, 1f, 1f, 1f, 1f, 0.13f, 0.04f, 0.22f, 1f, 5f * u)
        return hit(t, x, y, bw, bh, 2f * u)
    }
    /** How full something is. */
    fun meter(x: Float, y: Float, bw: Float, bh: Float, part: Float, c: Int, a: Float = 1f) {
        panel(x - 6f * u, y - 6f * u, bw + 12f * u, bh + 12f * u, bh, 0.13f, 0.04f, 0.22f, a); panel(x, y, bw, bh, bh, 1f, 1f, 1f, 0.28f * a)
        if (part > 0.005f) { val q = maxOf(bh, bw * part.coerceIn(0f, 1f)); panel(x, y, q, bh, bh, r(c), g(c), b(c), a); panel(x + bh * 0.3f, y + bh * 0.60f, q - bh * 0.6f, bh * 0.20f, bh, 1f, 1f, 1f, 0.5f * a) }
    }

    /** Draws what is queued so far. Call again to put a new layer on top. */
    fun flush(toW: Float = w, toH: Float = h) {
        Gl.premultiplied()
        if (n > 0) {
            mesh.setVertices(v, 0, n)
            panels.bind(); panels.setUniformf("u_screen", toW, toH)
            mesh.render(panels, GL20.GL_TRIANGLES, 0, n / F / 4 * 6)
            n = 0
        }
        if (used > 0) {
            batch.projectionMatrix.setToOrtho2D(0f, 0f, toW, toH)
            batch.begin()
            for (i in 0 until used) {
                val l = labels[i]
                l.font.data.setScale(l.scale)
                l.font.color = l.c
                val lift = l.font.capHeight * 0f
                l.font.draw(batch, l.text, l.x, l.y + lift, l.width, l.align, l.wrap)
                l.font.data.setScale(1f)
            }
            batch.end()
            used = 0
        }
        Gdx.gl.glDisable(GL20.GL_BLEND)
    }

    override fun dispose() { listOf(title, huge, big, mid, small, ink, note).forEach { it.dispose() }; batch.dispose(); shader.dispose(); panels.dispose(); mesh.dispose() }
}
