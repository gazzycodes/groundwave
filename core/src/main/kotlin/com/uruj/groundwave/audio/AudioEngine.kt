package com.uruj.groundwave.audio

import com.badlogic.gdx.Gdx
import com.uruj.groundwave.PcmOut
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

/**
 * There is no song on a tape. Every slam is the first beat of a bar: a big drum, a bass note, and one note for each thing that is in the air.
 * The next slam brings the next chord. So the fuller your sky, the fuller the music, and when you stop, it stops.
 */
class AudioEngine(private val out: PcmOut) {
    private class Clip(val rate: Int, val left: ShortArray, val right: ShortArray) { val frames get() = left.size }
    private class Voice { var clip: Clip? = null; var pos = 0.0; var step = 1.0; var gl = 0f; var gr = 0f; var wait = 0; var bar = 0 }
    private class Order(val name: String, val gain: Float, val semis: Float, val pan: Float, val wait: Float, val bar: Int)

    private val clips = java.util.concurrent.ConcurrentHashMap<String, Clip>()
    private val voices = Array(80) { Voice() }
    private val queue = java.util.concurrent.ConcurrentLinkedQueue<Order>()
    private var thread: Thread? = null
    @Volatile private var alive = false
    @Volatile private var asleep = false
    private val lock = Object()

    @Volatile var musicOn = true
    @Volatile var soundOn = true
    /** 1 is normal; lower closes a filter over everything. */
    @Volatile var speed = 1f
    @Volatile var wind = 0f
    /** Over all of it, for menus that should be quieter. */
    @Volatile var volume = 1f
    /** Which world plays: every one has its own drums, its own notes and its own chords. */
    @Volatile var world = 0

    fun start() {
        if (alive) return
        alive = true
        thread = Thread({ loadAll(); run() }, "groundwave-audio").apply { isDaemon = true; priority = Thread.MAX_PRIORITY; start() }
    }
    fun sleep() { asleep = true }
    fun wake() { synchronized(lock) { asleep = false; lock.notifyAll() } }
    fun close() { alive = false; wake(); thread?.join(600); out.close() }

    /** [semis] shifts the pitch in semitones, [pan] -1 to 1, [wait] in seconds. */
    fun play(name: String, gain: Float = 1f, semis: Float = 0f, pan: Float = 0f, wait: Float = 0f) { if (soundOn && !asleep) queue.add(Order(name, gain, semis, pan, wait, 0)) }
    private fun note(name: String, gain: Float, semis: Float, pan: Float, wait: Float) { if (musicOn && !asleep) queue.add(Order(name, gain, semis, pan, wait, bar)) }

    private var bar = 1; private var chord = -1
    /** One bar, started by a slam. [n] things are in the air, [beat] is a beat in seconds, [k] how hard it was. */
    fun bar(n: Int, beat: Float, k: Float, hit: Boolean, giant: Boolean) {
        val w = SETS[world]; val s = NAMES[world]
        play("${s}_slam", min(1.1f, 0.62f + 0.34f * k), if (k > 1.3f) -2f else 1.5f - 1.5f * k)
        bar++; if (hit || giant) chord++; if (chord < 0) chord = 0
        val c = w[(chord / 1) % w.size]; val q = beat / 4f
        note("${s}_low", 0.72f, (c[0] - 12 * (if (c[0] > 6) 1 else 0)).toFloat(), 0f, 0f); if (n > 6) note("${s}_low", 0.5f, (c[0] - 12 * (if (c[0] > 6) 1 else 0)).toFloat(), 0f, beat * 1.5f)
        // one note for each thing in the air, climbing the chord and coming back down; then once more, softer
        val m = min(14, 2 + n); val fast = if (giant) 0.5f else if (n > 9) 0.5f else 1f
        for (r in 0..1) for (i in 0 until m) { val at = (i + r * max(8, m)) * q * fast; if (at > beat * 7f) break; val up = if (i < 9) i else 17 - i; val semis = c[up % 4] + 12f * (up / 4); note("${s}_note", (0.46f - 0.012f * i) * (1f - 0.34f * r) * (if (i % 4 == 0) 1.15f else 0.9f), semis, if (i % 2 == 0) -0.4f else 0.4f, at) }
        if (n > 4) for (i in 0..3) note("${s}_pad", 0.20f + 0.010f * min(16, n), c[i].toFloat(), (i - 1.5f) * 0.4f, 0.02f)
        if (n > 2) for (i in 1..15) if (i % 2 == 0 || n > 11) note("${s}_hat", if (i % 4 == 2) 0.32f else 0.17f, 0f, 0.25f, i * q)
        if (n > 7) for (i in 0..3) note("${s}_snap", 0.42f, 0f, -0.1f, beat * (1 + 2 * i)); if (n > 13 || giant) for (i in 1..7) note("${s}_kick", 0.40f, 0f, 0f, beat * i)
    }
    /** A single note of the chord that is playing now. */
    fun tone(i: Int, gain: Float, pan: Float = 0f, wait: Float = 0f) { val c = SETS[world][max(0, chord) % SETS[world].size]; play("${NAMES[world]}_note", gain, c[i % 4] + 12f * (i / 4), pan, wait) }
    /** The music lets go: what has not sounded yet never will. */
    fun hush() { bar++; queue.add(Order("", 0f, 0f, 0f, 0f, bar)) }
    fun fresh() { chord = -1 }

    private fun loadAll() {
        for (n in COMMON + NAMES.flatMap { w -> PARTS.map { "${w}_$it" } }) {
            try { clips[n] = read(n) } catch (e: Throwable) { Gdx.app.error("Groundwave", "sound $n: $e") }
            if (!alive) return
        }
    }
    private fun read(n: String): Clip {
        val b = java.nio.ByteBuffer.wrap(Gdx.files.internal("audio/$n.sra").readBytes()).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        b.int; val ch = b.int; val rate = b.int; val frames = b.int; val c = Array(ch) { decode(b, frames) }
        return Clip(rate, c[0], c[ch - 1])
    }
    private fun decode(b: java.nio.ByteBuffer, frames: Int): ShortArray {
        val o = ShortArray(frames); var p = 0; var ix = 0; var i = 0
        while (i < frames) {
            val by = b.get().toInt()
            for (k in 0..1) {
                if (i >= frames) break
                val c = (by shr (4 * k)) and 15; val st = STEP[ix]; var v = st shr 3
                if (c and 4 != 0) v += st; if (c and 2 != 0) v += st shr 1; if (c and 1 != 0) v += st shr 2
                p = (if (c and 8 != 0) p - v else p + v).coerceIn(-32768, 32767); ix = (ix + IDX[c and 7]).coerceIn(0, 88); o[i++] = p.toShort()
            }
        }
        return o
    }

    private fun run() {
        val n = 384; val rate = out.rate.toFloat(); val buf = ShortArray(n * 2); val ml = FloatArray(n); val mr = FloatArray(n)
        var fl = 0f; var fr = 0f; var fl2 = 0f; var fr2 = 0f; var cut = 1f; var master = 0f; var windG = 0f; var lw = 0f; var lw2 = 0f; var seed = 12345; var vol = 1f; var now = 0; var squeeze = 1f
        while (alive) {
            if (asleep) {
                out.pause(); synchronized(lock) { while (asleep && alive) lock.wait() }
                if (!alive) break
                out.resume(); master = 0f
            }
            while (true) {
                val q = queue.poll() ?: break
                if (q.bar > now) { now = q.bar; for (v in voices) if (v.clip != null && v.wait > 0 && v.bar in 1 until now) v.clip = null }          // a new bar begins: the rest of the old one falls silent
                val c = clips[q.name] ?: continue
                // when all are busy, the note that is furthest away gives up its place, never the drum that is sounding
                var v = voices[0]; var far = -1.0
                for (o in voices) { if (o.clip == null) { v = o; break }; val f = if (o.wait > 0) 1.0 + o.wait else o.pos / o.clip!!.frames; if (f > far) { far = f; v = o } }
                v.clip = c; v.pos = 0.0; v.step = c.rate / rate * 2.0.pow(q.semis / 12.0); v.wait = (q.wait * rate).toInt(); v.bar = q.bar
                v.gl = q.gain * cos((q.pan + 1) * PI.toFloat() / 4) * 1.2f; v.gr = q.gain * sin((q.pan + 1) * PI.toFloat() / 4) * 1.2f
            }
            val target = 0.05f + 0.95f * speed.coerceIn(0f, 1f).pow(1.3f); windG += ((if (soundOn) wind else 0f) - windG) * (1f - exp(-n / rate * 12f)); vol += (volume - vol) * (1f - exp(-n / rate * 8f))
            ml.fill(0f); mr.fill(0f)
            for (v in voices) {
                val c = v.clip ?: continue; var i = 0; if (v.wait > 0) { if (v.wait >= n) { v.wait -= n; continue }; i = v.wait; v.wait = 0 }
                val end = c.frames - 1; var p = v.pos; val st = v.step; val gl = v.gl; val gr = v.gr; val l = c.left; val r = c.right
                while (i < n) { val a = p.toInt(); if (a >= end) { v.clip = null; break }; val f = (p - a).toFloat(); ml[i] += (l[a] + (l[a + 1] - l[a]) * f) * gl; mr[i] += (r[a] + (r[a + 1] - r[a]) * f) * gr; p += st; i++ }
                v.pos = p
            }
            for (i in 0 until n) {
                cut += (target - cut) * 0.0012f
                fl += (ml[i] - fl) * cut; fr += (mr[i] - fr) * cut; fl2 += (fl - fl2) * cut; fr2 += (fr - fr2) * cut
                seed = seed * 1103515245 + 12345; lw += ((seed shr 16).toShort() * 0.6f - lw) * 0.05f; lw2 += (lw - lw2) * 0.02f
                val air = (lw - lw2) * windG * 0.35f; var l = fl2 + air; var r = fr2 + air
                // when much sounds at once everything steps back a little, instead of tearing
                val peak = max(kotlin.math.abs(l), kotlin.math.abs(r)) / 24000f; val want = if (peak > 1f) 1f / peak else 1f; squeeze += (want - squeeze) * (if (want < squeeze) 0.02f else 0.00006f); l *= squeeze; r *= squeeze
                if (master < 1f) master = min(1f, master + 1f / (rate * 0.4f)); val k = master * vol
                buf[i * 2] = (tanh(l * k / 29000f) * 31000f).toInt().toShort(); buf[i * 2 + 1] = (tanh(r * k / 29000f) * 31000f).toInt().toShort()
            }
            out.write(buf, n * 2)
        }
    }

    companion object {
        val NAMES = arrayOf("toy", "reef", "fever")
        val PARTS = listOf("slam", "low", "note", "pad", "hat", "snap", "kick", "pop", "land")
        val COMMON = listOf("dive", "crash", "wall", "giant", "cash", "gem", "tap", "best", "open", "rock")
        /** Chords, four notes each, in semitones over C. */
        private val SETS = arrayOf(
            arrayOf(intArrayOf(0, 4, 7, 9), intArrayOf(7, 11, 14, 16), intArrayOf(9, 12, 16, 19), intArrayOf(5, 9, 12, 16), intArrayOf(0, 4, 7, 14), intArrayOf(4, 7, 11, 14), intArrayOf(5, 9, 12, 14), intArrayOf(7, 11, 14, 17)),
            arrayOf(intArrayOf(2, 5, 9, 12), intArrayOf(10, 14, 17, 21), intArrayOf(5, 9, 12, 16), intArrayOf(0, 4, 7, 14), intArrayOf(2, 5, 9, 16), intArrayOf(7, 10, 14, 17), intArrayOf(10, 14, 17, 19), intArrayOf(9, 12, 16, 19)),
            arrayOf(intArrayOf(4, 8, 11, 14), intArrayOf(5, 9, 12, 16), intArrayOf(4, 8, 11, 17), intArrayOf(2, 5, 9, 13), intArrayOf(4, 8, 11, 14), intArrayOf(8, 12, 15, 18), intArrayOf(5, 9, 12, 15), intArrayOf(10, 14, 17, 20)))
        private val STEP = intArrayOf(7,8,9,10,11,12,13,14,16,17,19,21,23,25,28,31,34,37,41,45,50,55,60,66,73,80,88,97,107,118,130,143,157,173,190,209,230,253,279,307,337,371,408,449,494,544,598,658,724,796,876,963,1060,1166,1282,1411,1552,1707,1878,2066,2272,2499,2749,3024,3327,3660,4026,4428,4871,5358,5894,6484,7132,7845,8630,9493,10442,11487,12635,13899,15289,16818,18500,20350,22385,24623,27086,29794,32767)
        private val IDX = intArrayOf(-1, -1, -1, -1, 2, 4, 6, 8)
    }
}
