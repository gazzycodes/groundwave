package com.uruj.groundwave.desktop

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.uruj.groundwave.gfx.Fx
import com.uruj.groundwave.gfx.Renderer
import com.uruj.groundwave.sim.*

/** The app icon is a real frame of the game: the drop of sun over its wave. args: outDir seed seconds... */
object Icon {
    @JvmStatic fun main(a: Array<String>) {
        Lwjgl3Application(object : ApplicationAdapter() {
            override fun create() {
                val s = Sim(a[1].toLong()); val b = Bot(a[1].toLong(), 0f); val r = Renderer(); r.resize(1024, 1024, 1f); val fx = Fx(); fx.shakeOn = false; fx.reset(s); r.step = 1 / 60f; var acc = 0f; var wall = 0f; var n = 0; val f = 1 / 60f
                for (at in a.drop(2).map { it.toFloat() }) {
                    while (wall < at) { wall += f; val dt = f * fx.speed; acc += dt; while (acc >= Tuning.DT) { acc -= Tuning.DT; if (b.press(s)) s.tap(); s.step(); if (!s.dead) fx.afterStep(s); for (e in s.events) fx.on(e, s); s.events.clear() }; fx.update(s, f, dt); fx.camera(s, f, 1f) }
                    val show = fx.show; fx.show = 0f; fx.lens = 0.62f; r.draw(s, fx, 1f); fx.lens = 1f; fx.show = show; Shots.grab("${a[0]}/i%02d.png".format(n++))
                }
                Gdx.app.exit()
            }
        }, Shots.config(1024, 1024))
    }
}
