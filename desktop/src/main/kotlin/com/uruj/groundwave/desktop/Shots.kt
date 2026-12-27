package com.uruj.groundwave.desktop

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration
import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.PixmapIO
import com.uruj.groundwave.gfx.*
import com.uruj.groundwave.sim.*

/** Lets a bot play and saves the frames asked for, so the picture can be judged without a phone. args: outDir seed slop w h world times... (a time like "s3+0.1" means 0.1 s after the third slam) */
object Shots {
    fun grab(path: String) { val p = Pixmap.createFromFrameBuffer(0, 0, Gdx.graphics.backBufferWidth, Gdx.graphics.backBufferHeight); PixmapIO.writePNG(FileHandle(path), p, 1, true); p.dispose() }
    fun config(w: Int, h: Int) = Lwjgl3ApplicationConfiguration().apply { setOpenGLEmulation(Lwjgl3ApplicationConfiguration.GLEmulation.GL30, 3, 3); setWindowedMode(w, h); useVsync(false); setForegroundFPS(0); disableAudio(true); setTitle("Groundwave") }
    @JvmStatic fun main(a: Array<String>) {
        val w = a[3].toInt(); val h = a[4].toInt()
        Lwjgl3Application(object : ApplicationAdapter() {
            override fun create() {
                val s = Sim(a[1].toLong()); val bot = Bot(a[1].toLong(), a[2].toFloat()); val r = Renderer(); r.resize(w, h, 1f); val fx = Fx(); fx.world = World.of(a[5]); fx.reset(s); r.step = 1 / 60f
                val slams = HashMap<Int, Float>(); var next = 0; var acc = 0f; var wall = 0f; val f = 1 / 60f; val times = a.drop(6)
                while (next < times.size && wall < 200f) {
                    wall += f; val dt = f * fx.speed; acc += dt
                    while (acc >= Tuning.DT) { acc -= Tuning.DT; if (bot.press(s)) s.tap(); s.step(); if (!s.dead) fx.afterStep(s); for (e in s.events) { fx.on(e, s); if (e.type == Ev.SLAM) slams[s.slams] = wall; if (e.type == Ev.CHAIN && e.thing!!.lane) print("[road s%d %.2f n%d] ".format(s.slams, wall, e.n)); if (e.type == Ev.GIANT || e.type == Ev.RIP || e.type == Ev.CASH) print("[${e.type} %.2f] ".format(wall)) }; s.events.clear() }
                    fx.update(s, f, dt); fx.camera(s, f, h.toFloat() / w)
                    val q = times[next]; val due = if (q[0] == 's') { val (k, d) = q.drop(1).split("+"); slams[k.toInt()]?.let { wall >= it + d.toFloat() } ?: false } else wall >= q.toFloat()
                    if (due) { r.draw(s, fx, acc / Tuning.DT); grab("${a[0]}/f%03d.png".format(next)); println("shot %d wall %.2f x %.0f y %.1f sky %d/%d big %b last %s solids %d sparks %d pieces %d err %d".format(next, wall, s.x, s.y, s.sky.size, s.goal, s.big, s.last, r.drawn, fx.sparks, fx.pieces, Gdx.gl.glGetError())); next++ }
                }
                Gdx.app.exit()
            }
        }, config(w, h))
    }
}
