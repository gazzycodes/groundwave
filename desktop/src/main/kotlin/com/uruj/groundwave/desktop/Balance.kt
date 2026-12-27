package com.uruj.groundwave.desktop

import com.uruj.groundwave.sim.*

/** Bots play many runs and print how they went. args: runs */
object Balance {
    @JvmStatic fun main(a: Array<String>) {
        val n = a[0].toInt()
        println("%-9s %6s %6s %6s %6s %7s %6s %5s %5s %5s %5s | %s".format("thumb", "p25 s", "med s", "p90 s", "dist", "score", "thrown", "most", "skies", "1st", "perf%", "deaths"))
        listOf(Triple("robot", 0f, 0f), Triple("sharp", 0.03f, 0.002f), Triple("good", 0.045f, 0.005f), Triple("average", 0.065f, 0.012f), Triple("new", 0.10f, 0.04f), Triple("child", 0.16f, 0.08f), Triple("masher", -1f, 0f), Triple("drummer", -2f, 0f), Triple("nobody", 0f, 1f)).parallelStream().map { (name, slop, sleep) ->
            val t = ArrayList<Float>(); val d = ArrayList<Float>(); val sc = ArrayList<Long>(); val th = ArrayList<Int>(); val mo = ArrayList<Int>(); val sk = ArrayList<Int>(); val first = ArrayList<Float>(); val deaths = HashMap<Death?, Int>(); var perf = 0; var sl = 0
            for (i in 1..n) {
                val s = Sim(i * 77L); val b = Bot(i.toLong(), maxOf(slop, 0f), sleep, if (slop > 0.05f) 0.09f else 0.06f); var k = 0; var f = 0f
                while (!s.dead && s.time < 200f) { k++; val tap = when (slop) { -1f -> k % 13 == 0; -2f -> k % 60 == 0; else -> b.press(s) }; if (tap) s.tap(); s.step(); if (f == 0f && s.big) f = s.time; s.events.clear() }
                t += s.time; d += s.distance; sc += s.score; th += s.thrown; mo += s.most; sk += s.skies; if (f > 0f) first += f; deaths.merge(s.death, 1, Int::plus); perf += s.perfects; sl += s.slams
            }
            t.sort(); d.sort(); sc.sort(); th.sort(); mo.sort(); sk.sort(); first.sort()
            "%-9s %6.1f %6.1f %6.1f %6.0f %7d %6d %5d %5d %5.0f %5.0f | %s".format(name, t[n / 4], t[n / 2], t[n * 9 / 10], d[n / 2], sc[n / 2], th[n / 2], mo[n / 2], sk[n / 2], if (first.isEmpty()) 0f else first[first.size / 2], 100f * perf / maxOf(sl, 1), deaths)
        }.toList().forEach { println(it) }
    }
}
