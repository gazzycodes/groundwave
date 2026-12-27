package com.uruj.groundwave.sim

/** Every number that decides how the game feels. Metres and seconds. */
object Tuning {
    const val DT = 1f / 120f

    // the ground: a stretched skin that carries waves
    const val DX = 0.25f
    const val CELLS = 640
    /** How much of the skin lies behind you. */
    const val BEHIND = 40f
    /** A wave runs ahead of you, and shrinks to a third in this many seconds. */
    const val WAVE = 34f
    const val FADE = 0.62f
    const val TALL = 7f

    // you
    const val R = 0.72f
    const val RUN = 15.5f
    /** Everything gets this much faster in the end. */
    const val FASTER = 0.62f
    const val RAMP = 1500f
    /** How high you glide while nothing happens. */
    const val GLIDE = 5.2f
    const val RISE = 0.34f
    const val SLAM = 84f
    const val READY = 0.15f
    const val TIRED = 0.38f
    const val CONTACT = 0.085f
    /** A tap this long after touching the wall still saves you. The best slam there is. */
    const val CLUTCH = 0.075f
    /** A tap that comes a little too soon after the last one is kept this long. */
    const val KEEP = 0.12f

    // how close a slam was, in seconds of flight before the wall
    const val PERFECT = 0.080f
    const val GREAT = 0.165f
    /** From how far away a light and a heavy building still fly. */
    const val LIGHT = 0.42f
    const val HEAVY = 0.150f

    // the city in the air
    const val FALL = 17f
    const val FIRST_SKY = 16          // buildings in the air at once that fill the sky the first time
    const val MORE_SKY = 4
    const val MOST_SKY = 34
    const val GIANT = 4.6f            // seconds you are huge

    // the beat that the buildings stand on
    const val BEAT = 0.68f
    const val FAST_BEAT = 0.46f
}
