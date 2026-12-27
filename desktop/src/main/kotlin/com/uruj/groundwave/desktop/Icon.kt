package com.uruj.groundwave.desktop

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.uruj.groundwave.gfx.Fx
import com.uruj.groundwave.gfx.Renderer
import com.uruj.groundwave.gfx.World
import com.uruj.groundwave.sim.*

/** The app icon is a real frame of the game: the ball with the big eyes, throwing a house. args: outDir seed world seconds... */
object Icon {
    @JvmStatic fun main(a: Array<String>) {
        Lwjgl3Application(object : ApplicationAdapter() {
            override fun create() {
                val s = Sim(a[1].toLong()); val b = Bot(a[1].toLong(), 0f); val r = Renderer(); r.resize(1024, 1024, 1f); val fx = Fx(); fx.shakeOn = false; fx.world = World.of(a[2]); fx.reset(s); r.step = 1 / 60f; var acc = 0f; var wall = 0f; var n = 0; val f = 1 / 60f
                for (at in a.drop(3).map { it.toFloat() }) {
                    while (wall < at) { wall += f; val dt = f * fx.speed; acc += dt; while (acc >= Tuning.DT) { acc -= Tuning.DT; if (b.press(s)) s.tap(); s.step(); if (!s.dead) fx.afterStep(s); for (e in s.events) fx.on(e, s); s.events.clear() }; fx.update(s, f, dt); fx.camera(s, f, 1f) }
                    val b0 = fx.blink; fx.blink = -1f; fx.stage = floatArrayOf(-2.4f, 0.7f, -9.5f, 0.25f, 0.55f, 0f, 24f); r.draw(s, fx, 1f); fx.stage = null; fx.blink = b0; Shots.grab("${a[0]}/i%02d.png".format(n++))
                }
                Gdx.app.exit()
            }
        }, Shots.config(1024, 1024))
    }
}
