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
                run(1f); shot("title"); press("settings"); want(Mode.SETTINGS, "gear"); run(0.2f); shot("settings"); press("Music"); press("Music"); press("Vibration"); press("Vibration"); press("Show frame"); press("Show frame"); press("Copy"); shot("copied"); press("DONE"); want(Mode.TITLE, "done")
                press("TAP TO"); want(Mode.PLAY, "tap to drop"); run(0.8f); shot("lesson_wait"); run(3f) { sim.hasWave && sim.aim > -0.3f }; shot("lesson_tap"); finger(w, h); if (sim.mode != Sim.Mode.SLAM && sim.mode != Sim.Mode.CONTACT) { println("TAP DID NOTHING"); bad++ }; run(0.45f); shot("lesson_perfect")
                press("pause"); want(Mode.PAUSE, "pause"); run(0.3f); shot("paused"); press("Settings"); press("DONE"); want(Mode.PAUSE, "back to pause"); press("RESUME"); want(Mode.PLAY, "resume")
                useBot(Bot(3, 0.02f)); run(14f) { sim.dead }; shot("play"); watchFor(Grade.NOVA, 60f); run(0.10f); shot("tidal"); run(0.5f); shot("tidal_after"); useBot(null)
                run(12f) { sim.dead }; run(0.5f); shot("dying"); run(3f) { mode == Mode.RESULT }; run(0.6f); want(Mode.RESULT, "death"); shot("result"); finger(w, h * 1.2f); want(Mode.PLAY, "tap on the result")
                run(8f) { mode == Mode.RESULT }; run(1f); shot("result_again"); press("Main menu"); want(Mode.TITLE, "main menu"); run(0.5f); shot("title_best")
                println(if (bad == 0) "TOUR CLEAN" else "TOUR: $bad WRONG"); Gdx.app.exit()
            }
            fun watchFor(g: Grade, s: Float) { var got = false; watch = { if (it.type == Ev.SLAM && it.grade == g) got = true; if (it.type == Ev.DIE && !got) println("died before $g") }; run(s) { got || sim.dead }; watch = null }
        }, Shots.config(a[1].toInt(), a[2].toInt()))
    }
}
