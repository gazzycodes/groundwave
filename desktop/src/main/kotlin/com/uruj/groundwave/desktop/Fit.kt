package com.uruj.groundwave.desktop

import com.uruj.groundwave.sim.*

/** Thumbs that tap as early as a real player did in his test report, to see how long the rules let him live. args: runs */
object Fit {
    private val evs = java.util.concurrent.ConcurrentHashMap<Ev, Int>()
    @JvmStatic fun main(a: Array<String>) {
        val n = a[0].toInt(); println("%-14s %6s %6s %6s %6s %6s %5s %5s %5s %6s %6s %7s %6s | %s".format("aim/slop", "p25 s", "med s", "p90 s", "<4 s", "thrown", "most", "skies", "chain", "perf%", "avg ms", "score", "gap s", "deaths"))
        (listOf(0.06f, 0.15f, 0.20f, 0.25f, 0.30f).flatMap { m -> listOf(0.04f, 0.07f, 0.10f).map { m to it } }).parallelStream().map { (aim, slop) ->
            val t = ArrayList<Float>(); val th = ArrayList<Int>(); val mo = ArrayList<Int>(); val sk = ArrayList<Int>(); val sc = ArrayList<Long>(); val ch = ArrayList<Int>(); var links = 0; var p = 0; var sl = 0; var ms = 0f; var mn = 0; val d = HashMap<Death?, Int>()
            for (i in 1..n) { val s = Sim(i * 91L); val b = Bot(i.toLong(), slop, 0.01f, aim); while (!s.dead && s.time < 150f) { if (b.press(s)) s.tap(); s.step(); for (e in s.events) evs.merge(e.type, 1, Int::plus); for (e in s.events) if (e.type == Ev.SLAM && e.thing != null && e.grade != Grade.FREE && !s.big) { ms += s.gap(e.thing!!) / (Tuning.RUN * s.pace) * 1000; mn++ } else if (e.type == Ev.CHAIN) links++; s.events.clear() }
                t += s.time; th += s.thrown; mo += s.most; sk += s.skies; ch += s.bestChain; sc += s.score; p += s.perfects; sl += s.slams; d.merge(s.death, 1, Int::plus) }
            val quick = t.count { it < 4f } * 100 / n; t.sort(); th.sort(); mo.sort(); sk.sort(); ch.sort(); sc.sort()
            "%.2f / %.2f    %6.1f %6.1f %6.1f %5d%% %6d %5d %5d %5s %6.0f %6.0f %7d %6.2f | %s".format(aim, slop, t[n / 4], t[n / 2], t[n * 9 / 10], quick, th[n / 2], mo[n / 2], sk[n / 2], "${ch[n / 2]}/%.1f".format(links / sl.toFloat()), 100f * p / sl, ms / mn, sc[n / 2], t.sum() / sl, d)
        }.toList().forEach { println(it) }; println("for every slam: " + evs.entries.sortedBy { it.key }.joinToString("  ") { "${it.key} %.2f".format(it.value / evs[Ev.SLAM]!!.toFloat()) })
    }
}
