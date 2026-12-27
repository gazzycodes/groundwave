package com.uruj.groundwave.desktop

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.uruj.groundwave.Groundwave
import com.uruj.groundwave.sim.*

/** Walks through every screen the way a finger does, presses every button, and saves a picture of each. args: outDir w h */
object Tour {
    @JvmStatic fun main(a: Array<String>) {
        System.setProperty("user.home", a[0]); var bad = 0
        Lwjgl3Application(object : Groundwave(DesktopPlatform(false)) {
            var n = 0
            fun run(s: Float, stop: () -> Boolean = { false }) { var t = 0f; renderer.step = 1 / 60f; while (t < s && !stop()) { drawing = false; frame(1 / 60f); t += 1 / 60f }; drawing = true; frame(1 / 60f) }
            fun shot(name: String) { frame(1 / 60f); Shots.grab("${a[0]}/%02d_$name.png".format(n++)); println("$name mode=$mode err=${Gdx.gl.glGetError()}") }
            fun finger(x: Float, y: Float) { val p = Gdx.input.inputProcessor; val h = Gdx.graphics.height; p.touchDown(x.toInt(), h - y.toInt(), 0, 0); frame(1 / 60f); p.touchUp(x.toInt(), h - y.toInt(), 0, 0); frame(1 / 60f) }
            fun press(w: String) { repeat(2) { frame(1 / 60f) }; val b = button(w); if (b == null) { println("NO BUTTON $w"); bad++ } else finger(b.first, b.second) }
            fun want(m: Mode, what: String) { if (mode != m) { println("WRONG after $what: $mode, wanted $m"); bad++ } }
            override fun render() {
                val w = Gdx.graphics.width / 2f; val h = Gdx.graphics.height / 2f
                run(1f); shot("title"); run(3f); shot("title_later"); press("next"); run(1.0f); shot("title_locked"); val was = mode; finger(w, h * 1.2f); want(was, "tap on a locked world"); press("previous"); press("settings"); want(Mode.SETTINGS, "gear"); run(0.2f); shot("settings"); press("Music"); press("Music"); press("Vibration"); press("Vibration"); press("Show frame"); press("Show frame"); press("Copy"); shot("copied"); press("DONE"); want(Mode.TITLE, "done")
                press("PLAY"); want(Mode.PLAY, "play"); run(0.9f); shot("lesson_wait"); run(3f) { sim.next()?.let { sim.gap(it) < 2.0f } ?: false }; shot("lesson_tap"); finger(w, h); if (sim.mode == Sim.Mode.FLY && sim.slams == 0) { println("TAP DID NOTHING"); bad++ }; run(0.30f); shot("lesson_hit")
                press("pause"); want(Mode.PAUSE, "pause"); run(0.3f); shot("paused"); press("Settings"); press("DONE"); want(Mode.PAUSE, "back to pause"); press("RESUME"); want(Mode.PLAY, "resume")
                useBot(Bot(3, 0.012f)); run(6f) { sim.dead }; shot("play"); run(40f) { sim.big || sim.dead }; run(0.35f); shot("sky_full"); run(2.0f); shot("giant"); run(8f) { sim.boss?.let { sim.gap(it) < 13f } ?: true }; shot("boss"); run(4f) { (sim.boss?.state == Thing.State.AIR && sim.boss!!.air > 0.35f) || !sim.big }; shot("rip"); run(3f) { (sim.boss?.air ?: 9f) > 0.95f }; shot("rip_up"); run(8f) { !sim.big }; run(0.12f); shot("cash"); run(5f) { sim.dead }; shot("play_two"); useBot(null)
                run(30f) { sim.dead }; run(0.25f); shot("dying"); run(3f) { mode == Mode.RESULT }; run(1.2f); want(Mode.RESULT, "death"); shot("result"); finger(w, h * 0.9f); want(Mode.PLAY, "tap on the result")
                run(8f) { mode == Mode.RESULT }; run(1f); shot("result_again"); press("Worlds"); want(Mode.TITLE, "worlds"); run(0.5f); shot("title_best")
                save.thrown = 119; press("PLAY"); useBot(Bot(3, 0.02f)); run(7f) { sim.dead }; useBot(null); run(30f) { mode == Mode.RESULT }; run(0.8f); shot("new_world"); press("Play MID"); want(Mode.PLAY, "play the new world"); if (looking.id != "reef") { println("WRONG WORLD"); bad++ }; run(1f); shot("new_world_play")
                println(if (bad == 0) "TOUR CLEAN" else "TOUR: $bad WRONG"); Gdx.app.exit()
            }
        }, Shots.config(a[1].toInt(), a[2].toInt()))
    }
}
