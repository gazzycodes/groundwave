package com.uruj.groundwave.desktop

import com.uruj.groundwave.sim.*
import java.util.stream.IntStream

/** Goes back to just before every death and lets other thumbs try: was there a way out? args: runs slop seconds... */
object Fair {
    @JvmStatic fun main(a: Array<String>) {
        val n = a[0].toInt(); val slop = a[1].toFloat()
        for (back in a.drop(2).map { it.toFloat() }) {
            val open = IntStream.rangeClosed(1, n).parallel().map { i ->
                val seed = i * 991L; val s = Sim(seed); val b = Bot(i.toLong(), slop); val taps = ArrayList<Int>(); var k = 0
                while (!s.dead && s.time < 300f) { if (b.press(s) && s.tap()) taps += k; s.step(); s.events.clear(); k++ }
                val end = k - (back / Tuning.DT).toInt(); val r = java.util.Random(i.toLong()); var out = 0
                for (tryAt in 0 until 30) {
                    val t = Sim(seed); var j = 0; var at = 0; var next = end + r.nextInt(130)
                    while (!t.dead && j < k + 240) { if (j < end) { if (at < taps.size && taps[at] == j) { t.tap(); at++ } } else if (j >= next) { if (t.tap()) next = j + 60 + r.nextInt(130) }; t.step(); t.events.clear(); j++ }
                    if (!t.dead) { out = 1; break }
                }
                out
            }.sum()
            println("%.1f s before the end: %d of %d deaths had a way out".format(back, open, n))
        }
    }
}
