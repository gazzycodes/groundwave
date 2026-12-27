package com.uruj.groundwave.gfx

import com.uruj.groundwave.sim.Dice
import com.uruj.groundwave.sim.Thing
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** The light of one hour. Every filled sky moves a run on to the next one. */
class Mood(top: Int, low: Int, haze: Int, sun: Int, val power: Float, amb: Int, jelly: Int, jelly2: Int, deep: Int, line: Int, val night: Float) {
    val all = arrayOf(lin(top), lin(low), lin(haze), lin(sun).also { for (i in 0..2) it[i] *= power }, lin(amb), lin(jelly), lin(jelly2), lin(deep), lin(line))
}
fun lin(c: Int) = floatArrayOf(ch(c shr 16), ch(c shr 8), ch(c))
private fun ch(v: Int) = ((v and 255) / 255f).pow(2.2f)

/** One solid of a model: 0 box, 1 tube, 2 ball. Lengths in metres, seen from the middle of the foot. */
class Part(val mesh: Int, val x: Float, val y: Float, val z: Float, val w: Float, val h: Float, val d: Float, val taper: Float, val c: FloatArray, val mat: Float)

/** A place with its own houses, sky, ground and sound. */
abstract class World(val id: String, val name: String, val kind: Int, val need: Int, val moods: List<Mood>, val paints: List<FloatArray>, val second: FloatArray, val ball: FloatArray, val hot: FloatArray, val fever: Float = 0f) {
    /** Buttons and words: the bright one, its darker foot, and the ink on it. */
    abstract val button: IntArray
    abstract fun tower(t: Thing, d: Dice, o: MutableList<Part>)
    abstract fun small(t: Thing, d: Dice, o: MutableList<Part>)
    fun model(t: Thing): List<Part> { val o = ArrayList<Part>(10); val d = Dice((t.seed * 1e6f).toLong() + 11L); if (t.boss) boss(t, d, o) else if (t.lane) tower(t, d, o) else small(t, d, o); return o }
    /** What the walls of the boss are made of here. */
    protected open val skin = 1f
    /** The landlord: as high as the clouds, with a crown and a face, and it looks at you. */
    private fun boss(t: Thing, d: Dice, o: MutableList<Part>) {
        val w = t.w; val h = t.h; val a = paint(d); var b = paint(d); if (b === a) b = paints[(paints.indexOf(a) + 1) % paints.size]; val dark = floatArrayOf(0.01f, 0.01f, 0.02f)
        o.box(0f, w * 1.16f, 1.4f, WHITE); o.box(1.4f, w, h * 0.40f, a, skin); o.box(1.4f + h * 0.40f, w * 1.10f, 0.9f, WHITE); o.box(2.3f + h * 0.40f, w * 0.90f, h * 0.36f, b); o.box(2.3f + h * 0.76f, w * 1.06f, 1.0f, WHITE); o.box(3.3f + h * 0.76f, w * 0.72f, h * 0.10f, a, skin)
        for (i in 0..3) o.tube(3.3f + h * 0.76f, w * 0.20f, h * 0.17f, floatArrayOf(1.5f, 0.95f, 0.12f), 0f, 0.1f, x = (if (i % 2 == 0) -1 else 1) * w * 0.40f, z = (if (i < 2) -1 else 1) * w * 0.40f)
        val y = 2.3f + h * 0.62f; val f = -w * 0.46f
        for (k in intArrayOf(-1, 1)) { val x = k * w * 0.23f - w * 0.02f; o.ball(y, w * 0.40f, w * 0.44f, WHITE, x = x, z = f); o.ball(y - w * 0.05f, w * 0.19f, w * 0.22f, dark, x = x - w * 0.10f, z = f - w * 0.14f); o.box(y + w * 0.17f, w * 0.44f, w * 0.13f, a, x = x, z = f - w * 0.10f, d = w * 0.26f) }
        o.box(y - w * 0.52f, w * 0.42f, w * 0.12f, dark, x = -w * 0.02f, z = f, d = w * 0.10f)
    }
    protected fun paint(d: Dice) = paints[(d.next() * paints.size).toInt().coerceAtMost(paints.size - 1)]
    protected fun MutableList<Part>.box(y: Float, w: Float, h: Float, c: FloatArray, mat: Float = 0f, taper: Float = 1f, x: Float = 0f, z: Float = 0f, d: Float = w) { this += Part(0, x, y + h / 2, z, w, h, d, taper, c, mat) }
    protected fun MutableList<Part>.tube(y: Float, w: Float, h: Float, c: FloatArray, mat: Float = 0f, taper: Float = 1f, x: Float = 0f, z: Float = 0f) { this += Part(1, x, y + h / 2, z, w, h, w, taper, c, mat) }
    protected fun MutableList<Part>.ball(y: Float, w: Float, h: Float, c: FloatArray, mat: Float = 0f, x: Float = 0f, z: Float = 0f) { this += Part(2, x, y, z, w, h, w, 1f, c, mat) }
    companion object {
        val WHITE = floatArrayOf(0.90f, 0.90f, 0.92f)
        val all by lazy { listOf(Toy, Reef, Fever) }
        fun of(id: String) = all.firstOrNull { it.id == id } ?: Toy
    }
}

/** A box of toys in the sun: plastic houses, round trees and little cars on mint jelly. */
object Toy : World("toy", "TOY CITY", 0, 0, listOf(
    Mood(0x1C86F0, 0x9FE0FF, 0xA9E4FF, 0xFFF3D6, 2.1f, 0x9CC8F2, 0x18C79A, 0x8CFFD2, 0x067A6E, 0xFF7FA6, 0f),
    Mood(0x3A7CF0, 0xFFC98A, 0xFFD09A, 0xFFD9A0, 2.3f, 0xB9B8E8, 0xFF9A3D, 0xFFE08A, 0xC2521A, 0x5B4BE0, 0f),
    Mood(0x5A2FD8, 0xFF8FB4, 0xFF9DBB, 0xFFB08A, 2.2f, 0xA88AE0, 0xF0529A, 0xFFB3DA, 0x9A1F6C, 0x3DD6E8, 0.5f),
    Mood(0x141C5C, 0x4353C0, 0x3A48A8, 0xA8BCFF, 1.15f, 0x5663C8, 0x3A6CF0, 0x8FC4FF, 0x14257E, 0xFFC93D, 1f),
    Mood(0x3FA0F5, 0xD6F2FF, 0xCDEFFF, 0xFFF0CC, 1.9f, 0x9CC4E8, 0x5DB82A, 0xC4F060, 0x2F6E10, 0xFF6B5B, 0f)),
    listOf(lin(0xFF4B4B), lin(0xFFC61A), lin(0x2F7BFF), lin(0xFF8A1F), lin(0xF7F3EA), lin(0xB05CFF), lin(0xFF6FB1), lin(0x22C1E6)), WHITE, lin(0x3A1466), floatArrayOf(2.0f, 1.55f, 0.35f)) {
    override val button = intArrayOf(0xFFD21F, 0xD98A00, 0x4A1A5E)
    private val leaf = listOf(lin(0x35B84A), lin(0x7FD13B), lin(0x1F9E6E), lin(0xFF9EBB)); private val wood = lin(0x9A5A2B); private val tyre = lin(0x22202E)
    override fun tower(t: Thing, d: Dice, o: MutableList<Part>) {
        val w = t.w; val h = t.h; val a = paint(d); var b = paint(d); if (b === a) b = WHITE
        when ((d.next() * 5f).toInt()) {
            0 -> { o.box(0f, w * 1.10f, 0.7f, WHITE); o.box(0.7f, w, h * 0.56f, a, 1f); o.box(0.7f + h * 0.56f, w * 0.72f, h * 0.27f, b, 1f); o.box(0.7f + h * 0.83f, w * 0.80f, 0.45f, WHITE); o.tube(0.7f + h * 0.83f, 0.24f, h * 0.17f, WHITE); o.ball(h * 1.02f + 0.7f, 0.8f, 0.8f, lin(0xFF4B4B)) }
            1 -> { o.box(0f, w, h * 0.68f, a, 1f); o.box(h * 0.68f, w * 1.22f, h * 0.30f, b, 0f, 0.05f); o.box(h * 0.66f, w * 0.24f, h * 0.22f, WHITE, x = -w * 0.30f, z = w * 0.2f) }
            2 -> { o.tube(0f, w * 1.12f, 0.8f, WHITE); o.tube(0.8f, w, h * 0.74f, a, 2f); o.ball(0.8f + h * 0.74f, w * 0.98f, w * 0.98f, b); o.tube(0.8f + h * 0.74f + w * 0.45f, 0.22f, 1.5f, WHITE) }
            3 -> { val n = 3 + (h / 4.5f).toInt(); val p = h / n; for (i in 0 until n) o.box(i * p, w * (if (i % 2 == 0) 1f else 0.86f), p * 0.98f, paint(d), if (i % 2 == 0) 1f else 0f, x = d.of(-0.12f, 0.12f) * w * (if (i == 0) 0f else 1f)) }
            else -> { o.box(0f, w, h * 0.86f, a, 1f); o.box(h * 0.86f, w * 1.08f, 0.5f, WHITE); o.tube(h * 0.86f + 0.5f, w * 0.52f, h * 0.10f, b); o.tube(h * 0.96f + 0.5f, w * 0.60f, 0.9f, lin(0xFF4B4B), 0f, 0.1f) }
        }
    }
    override fun small(t: Thing, d: Dice, o: MutableList<Part>) {
        val w = t.w; val h = t.h
        if (t.z < 0f) { val q = d.next(); if (q < 0.55f) o.ball(h * 0.36f, w * 1.1f, h * 0.95f, leaf[(d.next() * 4).toInt().coerceAtMost(3)]) else car(o, d); return }
        val q = d.next()
        if (h < 2.6f && q < 0.40f || q < 0.16f) { o.tube(0f, 0.34f, h * 0.45f + 0.5f, wood); val c = leaf[(d.next() * 4).toInt().coerceAtMost(3)]; o.ball(h * 0.45f + 1.0f, w * 0.95f + 0.4f, h * 0.55f + 1.1f, c) }
        else if (h < 2.2f && q < 0.62f) car(o, d)
        else if (h < 4.5f) { o.box(0f, w, h * 0.66f, paint(d), 1f); o.box(h * 0.64f, w * 1.24f, h * 0.42f + 0.3f, paint(d), 0f, 0.06f) }
        else { val a = paint(d); if (q < 0.7f) { o.box(0f, w, h * 0.92f, a, 1f); o.box(h * 0.92f, w * 1.1f, 0.4f, WHITE) } else { o.tube(0f, w, h * 0.86f, a, 2f); o.ball(h * 0.86f, w * 0.96f, w * 0.96f, paint(d)) } }
    }
    private fun car(o: MutableList<Part>, d: Dice) { val c = paint(d); o.box(0.28f, 1.9f, 0.62f, c, 0f, 0.96f, d = 1.05f); o.box(0.86f, 1.05f, 0.55f, WHITE, 1f, 0.8f, d = 0.92f); for (i in 0..3) o.ball(0.28f, 0.52f, 0.52f, tyre, x = if (i < 2) -0.58f else 0.58f, z = if (i % 2 == 0) -0.5f else 0.5f) }
}

/** The bottom of the sea by moonlight: corals that glow, shells, and jellyfish instead of clouds. */
object Reef : World("reef", "MIDNIGHT REEF", 1, 120, listOf(
    Mood(0x061848, 0x0A5A86, 0x0A4A74, 0xB8F4FF, 1.0f, 0x2E6CB0, 0x0E4C8C, 0x3FE0E0, 0x041A44, 0x37FFE0, 1f),
    Mood(0x0E0A40, 0x3240A8, 0x28348E, 0xC9C4FF, 1.0f, 0x4A4EC0, 0x3A239E, 0xA88CFF, 0x140A48, 0xFF6BE8, 1f),
    Mood(0x06322E, 0x148C6A, 0x0F7058, 0xD8FFC4, 1.0f, 0x2A8C74, 0x0A6A54, 0x7CFFA0, 0x03241E, 0xC8FF4B, 1f),
    Mood(0x3A0C3C, 0xB83A6A, 0x8E2C5C, 0xFFD0B8, 1.05f, 0x8C3C80, 0x8A1C5A, 0xFF8CA0, 0x300428, 0xFFB03D, 1f)),
    listOf(lin(0xFF5D8F), lin(0xFF9A4B), lin(0x9A5CFF), lin(0x27C8D8), lin(0xF2E6D0), lin(0x5C7BFF)), lin(0x5BFFE6), floatArrayOf(3.0f, 1.9f, 0.55f), floatArrayOf(0.9f, 2.0f, 2.1f)) {
    override val button = intArrayOf(0x3DFFD8, 0x0E9A9A, 0x06284E); override val skin = 7f
    override fun tower(t: Thing, d: Dice, o: MutableList<Part>) {
        val w = t.w; val h = t.h; val a = paint(d)
        when ((d.next() * 4f).toInt()) {
            0 -> { o.tube(0f, w, h * 0.78f, a, 7f, 0.62f); o.tube(h * 0.15f, w * 0.5f, h * 0.62f, a, 7f, 0.7f, x = -w * 0.34f, z = w * 0.25f); o.tube(h * 0.10f, w * 0.44f, h * 0.46f, a, 7f, 0.7f, x = w * 0.36f); o.ball(h * 0.80f, w * 0.78f, w * 0.78f, second, 7f); o.ball(h * 0.77f, w * 0.44f, w * 0.44f, second, 6.001f, x = -w * 0.34f, z = w * 0.25f) }
            1 -> { val n = 4 + (h / 4f).toInt(); val p = h / n; for (i in 0 until n) { val k = 1.15f - 0.75f * i / n; o.ball(p * (i + 0.5f), w * k * 1.05f, p * 1.5f, if (i % 2 == 0) a else paints[4], 0f) }; o.ball(h, w * 0.34f, w * 0.34f, floatArrayOf(1.6f, 1.9f, 1.5f), 6f) }
            2 -> { o.tube(0f, w * 0.42f, h * 0.72f, paints[4], 2f, 0.8f); o.ball(h * 0.76f, w * 1.35f, h * 0.36f, a, 4f); for (i in 0..2) o.ball(h * (0.22f + 0.17f * i), w * 0.8f, 0.8f, a, 7f) }
            else -> { o.box(0f, w, h * 0.80f, paints[4], 1f, 0.72f); o.box(h * 0.80f, w * 0.86f, h * 0.10f, a, 0f); o.tube(h * 0.90f, w * 0.5f, h * 0.14f, a, 7f, 0.05f) }
        }
    }
    override fun small(t: Thing, d: Dice, o: MutableList<Part>) {
        val w = t.w; val h = t.h; val q = d.next(); val a = paint(d)
        if (t.z < 0f || h < 1.8f) { if (q < 0.5f) { o.ball(h * 0.28f, w * 1.1f, h * 0.8f, a, 4f) } else { for (i in 0..2) o.tube(0f, 0.22f, h * (0.8f + 0.4f * i), a, 7f, 0.5f, x = (i - 1) * 0.42f, z = d.of(-0.3f, 0.3f)) }; return }
        if (q < 0.4f) { o.tube(0f, w * 0.75f, h * 0.9f, a, 7f, 0.6f); o.tube(0f, w * 0.42f, h * 0.55f, a, 7f, 0.7f, x = w * 0.45f); o.ball(h * 0.9f, w * 0.5f, w * 0.5f, second, 7f) }
        else if (q < 0.7f) { o.tube(0f, w * 0.34f, h * 0.7f, paints[4]); o.ball(h * 0.74f, w * 1.4f, h * 0.42f, a, 4f) }
        else { o.ball(h * 0.34f, w * 1.5f, h * 0.75f, a, 2f); o.ball(h * 0.74f, w * 0.5f, w * 0.5f, floatArrayOf(0.5f, 1.8f, 1.6f), 6f) }
    }
}

/** What the city dreams when it has a temperature: mushrooms, chessboards, and houses that look at you. */
object Fever : World("fever", "FEVER DREAM", 2, 600, listOf(
    Mood(0x8A2BFF, 0xFF5FB0, 0xF25CB4, 0xFFF0C0, 1.9f, 0xC07AE0, 0x7A2BE0, 0xFF8CF0, 0x22063E, 0x12D6C0, 0.3f),
    Mood(0x0AA8C8, 0xC8FF5C, 0x7CE8A0, 0xFFF6D0, 1.9f, 0x7AC0D8, 0xFF4B2B, 0xFFD24B, 0x5C0420, 0xFF2BD6, 0.2f),
    Mood(0x3A1CFF, 0xFF5CE0, 0xB04CF0, 0xFFD8F0, 1.7f, 0x8A6CF0, 0x10C8A0, 0xD0FF5C, 0x04283E, 0xFFE02B, 0.6f),
    Mood(0xFFE02B, 0xFF6B2B, 0xFFA03D, 0xFFFFFF, 1.9f, 0xE0A08C, 0x1C6BFF, 0x8CF6FF, 0x0A0A4E, 0xFF2B5C, 0.1f)),
    listOf(lin(0xFF2B6E), lin(0x2BE0C8), lin(0xFFE02B), lin(0x8A2BFF), lin(0xF7F0FF), lin(0xFF7A1F)), lin(0x1A0A2E), lin(0x0E0E14), floatArrayOf(1.9f, 1.5f, 2.0f), 1f) {
    override val button = intArrayOf(0xFF3FA4, 0x8A0E6A, 0xFFF6D8); override val skin = 3f
    override fun tower(t: Thing, d: Dice, o: MutableList<Part>) {
        val w = t.w; val h = t.h; val a = paint(d); val c = paint(d)
        when ((d.next() * 5f).toInt()) {
            0 -> { o.box(0f, w, h * 0.70f, paints[4], 3f); o.tube(h * 0.70f, w * 0.4f, h * 0.08f, a); o.ball(h * 0.70f + h * 0.08f + w * 0.52f, w * 1.15f, w * 1.15f, c, 5f) }
            1 -> { o.tube(0f, w * 0.62f, h * 0.70f, paints[4], 2f, 0.8f); o.ball(h * 0.74f, w * 1.7f, h * 0.42f, a, 4f) }
            2 -> { val n = 4; val p = h / n; for (i in 0 until n) { o.box(i * p, w * (if (i % 2 == 0) 1f else 0.74f), p, if (i % 2 == 0) a else paints[4], if (i % 2 == 0) 0f else 3f) }; o.ball(p * 0.55f, w * 0.66f, w * 0.66f, c, 5f, x = -w * 0.36f); o.ball(p * 2.55f, w * 0.66f, w * 0.66f, c, 5f, x = -w * 0.36f) }
            3 -> { o.tube(0f, w * 1.0f, h * 0.60f, a, 2f, 0.55f); o.tube(h * 0.58f, w * 0.60f, h * 0.36f, c, 2f, 1.7f); o.ball(h * 0.96f, w * 0.7f, w * 0.7f, a, 5f) }
            else -> { val n = 5; val p = h / n; for (i in 0 until n) o.ball(p * (i + 0.5f), w * (1.2f - 0.12f * i), p * 1.2f, if (i % 2 == 0) a else c, if (i == n - 1) 5f else 4f) }
        }
    }
    override fun small(t: Thing, d: Dice, o: MutableList<Part>) {
        val w = t.w; val h = t.h; val q = d.next(); val a = paint(d)
        if (q < 0.45f) { o.tube(0f, w * 0.36f, h * 0.72f, paints[4]); o.ball(h * 0.76f, w * 1.5f, h * 0.5f + 0.4f, a, 4f) }
        else if (q < 0.65f) { o.tube(0f, w * 0.26f, h * 0.7f, a); o.ball(h * 0.7f + w * 0.4f, w * 0.95f, w * 0.95f, paint(d), 5f) }
        else if (q < 0.85f || t.z < 0f) o.box(0f, w, h * 0.95f, paints[4], 3f) else { o.tube(0f, w, h, a, 2f, 0.2f) }
    }
}
