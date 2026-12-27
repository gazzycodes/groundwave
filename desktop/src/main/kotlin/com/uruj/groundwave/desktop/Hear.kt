package com.uruj.groundwave.desktop

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.uruj.groundwave.Groundwave
import com.uruj.groundwave.PcmOut
import com.uruj.groundwave.Platform
import com.uruj.groundwave.gfx.World
import com.uruj.groundwave.sim.*

/** Records what a run sounds like, in step with the game, and says how loud it gets. args: outDir world seconds slop */
object Hear {
    private class Tape(val file: java.io.OutputStream) : PcmOut {
        override val rate = 48000; val gate = java.util.concurrent.Semaphore(0); var peak = 0; var sum = 0.0; var n = 0L; var hard = 0L; val loud = ArrayList<Double>(); private var part = 0.0; private var pn = 0
        override fun write(stereo: ShortArray, samples: Int) { gate.acquire(samples); val b = ByteArray(samples * 2); for (i in 0 until samples) { val s = stereo[i].toInt(); b[i * 2] = s.toByte(); b[i * 2 + 1] = (s shr 8).toByte(); peak = maxOf(peak, Math.abs(s)); if (Math.abs(s) > 29500) hard++; sum += s.toDouble() * s; part += s.toDouble() * s; if (++pn == 48000) { loud += Math.sqrt(part / pn) / 32768; part = 0.0; pn = 0 } }; n += samples; file.write(b) }
        override fun pause() {}
        override fun resume() {}
        override fun close() { file.close() }
    }
    @JvmStatic fun main(a: Array<String>) {
        System.setProperty("user.home", a[0]); val tape = Tape(java.io.FileOutputStream("${a[0]}/${a[1]}.pcm").buffered()); val base = DesktopPlatform(false)
        Lwjgl3Application(object : Groundwave(object : Platform by base { override fun openAudio(): PcmOut = tape }) {
            override fun render() {
                Thread.sleep(1500); save.learned = 9; save.thrown = 9999; save.world = a[1]; useBot(Bot(4, a[3].toFloat())); drawing = false; visit(a[1])
                begin(12L); var t = 0f; val want = a[2].toFloat(); while (t < want) { frame(1 / 60f); t += 1 / 60f; tape.gate.release(1600); while (tape.gate.availablePermits() > 1600) Thread.sleep(1); if (mode == Mode.RESULT && t % 3f < 0.02f) begin(13L) }
                println("%s peak %.2f, mean loudness %.3f, samples near the limit %.4f%%, second by second %s".format(a[1], tape.peak / 32768.0, Math.sqrt(tape.sum / tape.n) / 32768, 100.0 * tape.hard / tape.n, tape.loud.joinToString(" ") { "%.2f".format(it) })); Runtime.getRuntime().halt(0)
            }
        }, Shots.config(270, 600))
    }
}
