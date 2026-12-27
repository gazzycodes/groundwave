package com.uruj.groundwave.desktop

import com.uruj.groundwave.sim.*

/** Bots play many runs and print how they went. args: runs [trace] */
object Balance {
    @JvmStatic fun main(a: Array<String>) {
        if (a.size > 1) { trace(a[0].toLong(), a[1].toFloat()); return }
        val n = a[0].toInt()
        println("%-10s %6s %6s %6s %6s %7s %6s %6s %6s  deaths".format("thumb", "p25 s", "med s", "p90 s", "dist", "score", "perf%", "miss%", "wave"))
        for ((name, slop, sleep) in listOf(Triple("robot", 0f, 0f), Triple("sharp", 0.03f, 0f), Triple("good", 0.06f, 0f), Triple("average", 0.10f, 0.01f), Triple("new", 0.17f, 0.05f), Triple("masher", -1f, 0f), Triple("late", -2f, 0f), Triple("nobody", 0f, 1f))) {
            val t = ArrayList<Float>(); val d = ArrayList<Float>(); val sc = ArrayList<Long>(); val deaths = HashMap<Death?, Int>(); var perf = 0; var miss = 0; var sl = 0; val tall = ArrayList<Float>(); val wait = ArrayList<Float>()
            for (i in 1..n) {
                val s = Sim(i * 77L); val b = Bot(i.toLong(), maxOf(slop, 0f), sleep); var left = 0f
                while (!s.dead && s.time < 420f) {
                    val tap = when (slop) { -1f -> s.vy < 6f; -2f -> s.vy < -3f; else -> b.press(s) }; if (tap && s.tap() && s.slams > 1) wait += s.time - left; s.step()
                    for (e in s.events) if (e.type == Ev.LAUNCH) left = s.time else if (e.type == Ev.SLAM) { sl++; if (e.grade == Grade.PERFECT || e.grade == Grade.NOVA) perf++; if (e.grade == Grade.MISS) miss++ }; s.events.clear()
                }
                t += s.time; d += s.distance; sc += s.score; deaths.merge(s.death, 1, Int::plus); tall += s.tallest
            }
            wait.sort(); val ww = if (wait.isEmpty()) "" else "wait %.2f/%.2f/%.2f".format(wait[wait.size / 10], wait[wait.size / 2], wait[wait.size * 9 / 10])
            t.sort(); d.sort(); sc.sort(); tall.sort()
            println("%-10s %6.1f %6.1f %6.1f %6.0f %7d %6.0f %6.0f %6.1f  %s".format(name, t[n / 4], t[n / 2], t[n * 9 / 10], d[n / 2], sc[n / 2], 100f * perf / maxOf(sl, 1), 100f * miss / maxOf(sl, 1), tall[n / 2], deaths) + "  " + ww)
        }
    }
    private fun trace(seed: Long, slop: Float) {
        val s = Sim(seed); val b = Bot(seed, slop); var at = 0f
        while (!s.dead && s.time < 25f) {
            if (b.press(s)) { s.tap() }
            s.step()
            for (e in s.events) if (e.type != Ev.SWARM && !(e.type == Ev.THROW && e.thing!!.kind == Thing.Kind.CITY) && e.type != Ev.LAND) println("%6.2f %-8s x %.1f y %.1f k %.2f %s wave %.2f at %+.1f aim %.2f %s".format(s.time, e.type, e.x, e.y, e.k, e.grade ?: "", s.waveH, s.waveX - s.x, s.aim, e.thing?.let { "need %.1f felt %.1f".format(it.need, it.felt) } ?: ""))
            s.events.clear()
            if (s.time > at) { at += 0.2f; println("%6.2f   %-7s y %.1f vy %.1f vx %.1f wave %.2f at %+.1f aim %.2f".format(s.time, s.mode, s.y, s.vy, s.vx, s.waveH, s.waveX - s.x, s.aim)) }
        }
        println("dead ${s.death} at ${s.distance} t ${s.time}")
    }
}
