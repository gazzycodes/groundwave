package com.uruj.groundwave.gfx

/** The colours of a stretch of the way. All in light, not in screen colours. */
class Look(val name: String, val top: FloatArray, val mid: FloatArray, val rim: FloatArray, val sun: FloatArray, val low: FloatArray, val high: FloatArray, val city: FloatArray)

object Looks {
    private fun c(r: Float, g: Float, b: Float) = floatArrayOf(r, g, b)
    val all = arrayOf(
        Look("NEON DUSK", c(0.006f, 0.004f, 0.040f), c(0.10f, 0.012f, 0.20f), c(1.05f, 0.16f, 0.52f), c(3.2f, 1.05f, 0.75f), c(0.03f, 0.42f, 0.95f), c(1.7f, 0.18f, 1.15f), c(0.35f, 0.55f, 1.3f)),
        Look("EMBER TIDE", c(0.020f, 0.004f, 0.012f), c(0.20f, 0.025f, 0.02f), c(1.35f, 0.42f, 0.07f), c(3.6f, 1.9f, 0.55f), c(0.55f, 0.10f, 0.75f), c(2.0f, 0.62f, 0.10f), c(1.2f, 0.45f, 0.30f)),
        Look("DEEP AURORA", c(0.002f, 0.012f, 0.030f), c(0.008f, 0.075f, 0.11f), c(0.10f, 0.85f, 0.62f), c(1.0f, 3.0f, 2.3f), c(0.04f, 0.30f, 0.85f), c(0.35f, 1.75f, 0.85f), c(0.25f, 1.0f, 1.05f)),
        Look("WHITE NIGHT", c(0.012f, 0.014f, 0.034f), c(0.06f, 0.08f, 0.19f), c(0.62f, 0.72f, 1.15f), c(2.8f, 2.7f, 3.2f), c(0.16f, 0.30f, 0.95f), c(1.5f, 1.35f, 0.95f), c(0.75f, 0.80f, 1.2f)),
        Look("BLOOD SUN", c(0.022f, 0.000f, 0.010f), c(0.17f, 0.004f, 0.045f), c(1.35f, 0.07f, 0.12f), c(4.0f, 0.55f, 0.35f), c(0.40f, 0.05f, 0.95f), c(2.0f, 0.12f, 0.45f), c(1.0f, 0.22f, 0.65f)),
    )
    const val LONG = 550f
    fun at(d: Float) = (d / LONG).toInt()
    /** Mixes this stretch into the next over its last 60 metres. */
    fun mix(d: Float, out: Array<FloatArray>) {
        val i = at(d); val a = all[i % all.size]; val b = all[(i + 1) % all.size]; val k = (((d - i * LONG) - (LONG - 60f)) / 60f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
        val x = arrayOf(a.top, a.mid, a.rim, a.sun, a.low, a.high, a.city); val y = arrayOf(b.top, b.mid, b.rim, b.sun, b.low, b.high, b.city)
        for (j in x.indices) for (n in 0..2) out[j][n] = x[j][n] + (y[j][n] - x[j][n]) * k
    }
}
