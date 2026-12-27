package com.uruj.groundwave.sim

/** Every number that decides how the game feels. Metres and seconds. */
object Tuning {
    const val DT = 1f / 120f

    // the ground: a stretched skin that carries waves
    const val DX = 0.25f
    const val CELLS = 760
    /** How much of the skin lies behind you. */
    const val BEHIND = 52f
    /** A wave left alone shrinks to a third in this many seconds. */
    const val FADE = 3.7f
    /** Waves taller than this tear themselves down. */
    const val TALL = 8.6f

    // speeds
    const val WAVE = 15f
    /** How much faster than the wave you fly. Decides how quickly the sweet spot comes by. */
    const val CHASE = 5.4f
    /** How much the skin's tightness wanders, so no two waits are the same. */
    const val UNEVEN = 0.14f
    /** Everything gets this much faster in the end. */
    const val FASTER = 0.42f
    const val RAMP = 2600f

    // you
    const val R = 0.62f
    const val GRAVITY = 27f
    const val SLAM = 62f
    const val CONTACT = 0.30f
    const val LAUNCH = 12.2f
    const val LIFT = 1.30f

    // the slam
    /** The best place to hit is this far behind the top of the wave. */
    const val POCKET = 3.4f
    const val PERFECT = 0.58f
    const val GOOD = 2.3f
    const val WIDTH = 2.5f
    const val STRENGTH = 1.75f

    const val STREAK = 4          // perfect slams in a row before the big one
}
