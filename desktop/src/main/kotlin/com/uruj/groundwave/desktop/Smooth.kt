package com.uruj.groundwave.desktop

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.badlogic.gdx.math.Vector3
import com.uruj.groundwave.Groundwave
import com.uruj.groundwave.sim.*
import kotlin.math.abs

/** Follows the ball, the next wall and a flying house across the screen, frame by frame, and says how much they shiver. args: outDir fps */
object Smooth {
    @JvmStatic fun main(a: Array<String>) {
        System.setProperty("user.home", a[0]); val dt = 1f / a[1].toFloat()
        Lwjgl3Application(object : Groundwave(DesktopPlatform(false)) {
            override fun render() {
                save.learned = 9; save.shake = false; fx.shakeOn = false; renderer.step = dt; visit("toy"); begin(12L); useBot(Bot(4, 0f)); val v = Vector3(); val worst = HashMap<String, ArrayList<Float>>(); val was = HashMap<String, FloatArray>(); var calm = 0; var n = 0; var wall: Thing? = null; var fly: Thing? = null; val h = 2400f; val al = Groundwave::class.java.getDeclaredField("acc").apply { isAccessible = true }
                while (n++ < 900 && !sim.dead) {
                    frame(dt); val k = (al.getFloat(this) / Tuning.DT).coerceIn(0f, 1f); calm = if (sim.mode == Sim.Mode.FLY && fx.speed > 0.99f && !sim.big && abs(fx.zoom) < 0.002f) calm + 1 else 0; if (calm < 12) { was.clear(); continue }
                    if (wall !== sim.next()) { wall = sim.next(); was.remove("wall") }; if (fly !== sim.sky.lastOrNull()) { fly = sim.sky.lastOrNull(); was.remove("house") }
                    fun see(name: String, x: Float, y: Float, z: Float) { renderer.spot(x, y, z, v); val px = v.x * 1080f; val py = v.y * h; val w = was[name]; if (w == null) { was[name] = floatArrayOf(px, py, Float.NaN, Float.NaN, 0f); return }; val dx = px - w[0]; val dy = py - w[1]; if (!w[2].isNaN() && ++w[4] > 2f) worst.getOrPut(name) { ArrayList() } += abs(dx - w[2]) + abs(dy - w[3]); w[0] = px; w[1] = py; w[2] = dx; w[3] = dy }
                    see("ball", sim.px + (sim.x - sim.px) * k, sim.py + (sim.y - sim.py) * k, 0f); wall?.let { see("wall", it.px + (it.x - it.px) * k, 0f, 0f) }; fly?.let { see("house", it.px + (it.x - it.px) * k, it.py + (it.y - it.py) * k, it.pz + (it.z - it.pz) * k) }
                }
                for ((q, l) in worst) { l.sort(); println("%-6s %d frames at %s a second: the step from frame to frame changes by %.2f points in the middle, %.2f in the worst twentieth (of 2400)".format(q, l.size, a[1], l[l.size / 2], l[l.size * 19 / 20])) }; Gdx.app.exit()
            }
        }, Shots.config(270, 600))
    }
}
