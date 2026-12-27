package com.uruj.groundwave.sim

/** A sine that gives the same last digit on every phone and computer, so a run can be played again anywhere. */
object Exact {
    fun sin(v: Float): Float {
        val turns = v * 0.15915494f; var q = turns - kotlin.math.floor(turns); q = if (q > 0.5f) q - 1f else q
        val x = q * 6.2831855f; val y = 1.2732395f * x - 0.40528473f * x * kotlin.math.abs(x); return 0.225f * (y * kotlin.math.abs(y) - y) + y
    }
}
