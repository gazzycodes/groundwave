package com.uruj.groundwave.desktop

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration
import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.PixmapIO
import com.uruj.groundwave.gfx.Fx
import com.uruj.groundwave.gfx.Renderer
import com.uruj.groundwave.sim.*

/** Lets a bot play and saves the frames asked for, so the picture can be judged without a phone. args: outDir seed slop w h t1 t2 ... ("slam3" means just after the third slam) */
object Shots {
    fun grab(path: String) { val p = Pixmap.createFromFrameBuffer(0, 0, Gdx.graphics.backBufferWidth, Gdx.graphics.backBufferHeight); PixmapIO.writePNG(FileHandle(path), p, 1, true); p.dispose() }
    fun config(w: Int, h: Int) = Lwjgl3ApplicationConfiguration().apply { setOpenGLEmulation(Lwjgl3ApplicationConfiguration.GLEmulation.GL30, 3, 3); setWindowedMode(w, h); useVsync(false); setForegroundFPS(0); disableAudio(true); setTitle("Groundwave") }
    @JvmStatic fun main(a: Array<String>) {
        val w = a[3].toInt(); val h = a[4].toInt(); val times = a.drop(5).map { it.toFloat() }.sorted()
        Lwjgl3Application(object : ApplicationAdapter() {
            override fun create() {
                val s = Sim(a[1].toLong()); val bot = Bot(a[1].toLong(), a[2].toFloat()); val r = Renderer(); r.resize(w, h, 1f); val fx = Fx(); fx.reset(s); r.step = 1 / 60f
                var next = 0; var acc = 0f; var wall = 0f; val f = 1 / 60f
                while (next < times.size && wall < 300f) {
                    wall += f; val dt = f * fx.speed; acc += dt
                    while (acc >= Tuning.DT) { acc -= Tuning.DT; if (bot.press(s)) s.tap(); s.step(); if (!s.dead) fx.afterStep(s); for (e in s.events) fx.on(e, s); s.events.clear() }
                    fx.update(s, f, dt); fx.camera(s, f, h.toFloat() / w)
                    if (wall >= times[next]) { r.draw(s, fx, acc / Tuning.DT); grab("${a[0]}/f%03d.png".format(next)); println("shot %d wall %.2f t %.2f x %.0f y %.1f wave %.1f blocks %d sparks %d pieces %d err %d".format(next, wall, s.time, s.x, s.y, s.waveH, r.drawn, fx.sparks, fx.pieces, Gdx.gl.glGetError())); next++ }
                }
                Gdx.app.exit()
            }
        }, config(w, h))
    }
}
