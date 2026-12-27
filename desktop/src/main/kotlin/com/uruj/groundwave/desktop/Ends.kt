package com.uruj.groundwave.desktop

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.uruj.groundwave.Groundwave
import com.uruj.groundwave.sim.*

/** Pictures of the moment a run ends, to see whether you can tell why. args: outDir w h many */
object Ends {
    @JvmStatic fun main(a: Array<String>) {
        System.setProperty("user.home", a[0])
        Lwjgl3Application(object : Groundwave(DesktopPlatform(false)) {
            override fun render() {
                save.learned = 9; renderer.step = 1 / 60f
                for (i in 0 until a[3].toInt()) { begin(i * 31L + 5); useBot(Bot(i.toLong(), 0.10f)); drawing = false; var n = 0; while (!sim.dead && n++ < 60 * 200) frame(1 / 60f); repeat(24) { frame(1 / 60f) }; drawing = true; frame(1 / 60f); Shots.grab("${a[0]}/f%03d.png".format(i)); println("${sim.death} ${sim.time}") }
                Gdx.app.exit()
            }
        }, Shots.config(a[1].toInt(), a[2].toInt()))
    }
}
