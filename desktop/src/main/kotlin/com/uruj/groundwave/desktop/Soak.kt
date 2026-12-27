package com.uruj.groundwave.desktop

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.uruj.groundwave.Groundwave
import com.uruj.groundwave.sim.*

/** Hours of play in minutes, with wild fingers on every screen, leaving and coming back, and changes of size. args: outDir hours */
object Soak {
    @JvmStatic fun main(a: Array<String>) {
        System.setProperty("user.home", a[0]); val want = a[1].toFloat() * 3600f
        Lwjgl3Application(object : Groundwave(DesktopPlatform(false)) {
            override fun render() {
                val r = java.util.Random(8); var t = 0f; var runs = 0; var n = 0; val seen = java.util.TreeMap<String, Int>(); var most = 0; val rt = Runtime.getRuntime(); System.gc(); val before = (rt.totalMemory() - rt.freeMemory()) / 1000000; val clock = System.nanoTime()
                watch = { e -> seen.merge(e.type.name, 1, Int::plus); if (e.type == Ev.DIE) { runs++; seen.merge("DIE_${sim.death}", 1, Int::plus) } }
                val p = Gdx.input.inputProcessor; var x = 0; var y = 0; var down = false; useBot(Bot(1, 0.03f))
                while (t < want) {
                    drawing = n++ % 400 == 0; val f = if (r.nextInt(300) == 0) 0.2f else if (n / 5000 % 2 == 0) 1 / 60f else 1 / 120f; frame(f); t += f
                    if (r.nextInt(if (n / 20000 % 2 == 0) 90 else 900) == 0) { if (down) p.touchUp(x, y, 0, 0) else { x = r.nextInt(Gdx.graphics.width); y = r.nextInt(Gdx.graphics.height); p.touchDown(x, y, 0, 0) }; down = !down }
                    if (r.nextInt(6000) == 0) { pause(); resume() }; if (r.nextInt(9000) == 0) resize(Gdx.graphics.width, Gdx.graphics.height); if (r.nextInt(3000) == 0) useBot(Bot(n.toLong(), r.nextFloat() * 0.12f)); if (r.nextInt(4000) == 0) p.keyDown(com.badlogic.gdx.Input.Keys.SPACE)
                    most = maxOf(most, sim.things.size); check(!sim.x.isNaN() && !sim.y.isNaN()) { "lost" }; val e = if (drawing) Gdx.gl.glGetError() else 0; if (e != 0) { println("GL ERROR $e"); break }
                }
                System.gc(); println("%.1f hours in %.0f s, %d runs, best %d, most things %d, memory %d -> %d MB".format(t / 3600, (System.nanoTime() - clock) / 1e9, runs, save.best, most, before, (rt.totalMemory() - rt.freeMemory()) / 1000000)); println(seen); Gdx.app.exit()
            }
        }, Shots.config(270, 600))
    }
}
