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
    const val TIRED = 0.24f
    const val CONTACT = 0.085f
    /** A tap this long after touching the wall still saves you. The best slam there is. */
    const val CLUTCH = 0.075f
    /** A tap that comes a little too soon after the last one is kept this long. */
    const val KEEP = 0.12f

    // how close a slam was, in seconds of flight before the wall
    const val PERFECT = 0.115f
    const val GREAT = 0.235f
    /** From how far away a light and a heavy building still fly. */
    const val LIGHT = 0.62f
    const val HEAVY = 0.29f

    // the city in the air
    const val FALL = 17f
    /** So long the ground stays awake after a slam. What lands later only bounces, and what lands twice on sleeping ground breaks. */
    const val AWAKE = 0.95f
    const val FIRST_SKY = 22          // buildings in the air at once that fill the sky the first time
    const val MORE_SKY = 6
    const val MOST_SKY = 46
    /** More than this never flies at once. What is hit then bursts instead. */
    const val FULL = 56
    /** A giant stomps along until he meets the boss, this many seconds away. */
    const val GIANT = 4.4f
    const val STOMP = 1.42f
    /** Every city after a boss is this much faster. */
    const val CITY = 0.06f
    /** And from so much closer it must be, down to [CLOSEST] of the first city. */
    const val CLOSER = 0.075f
    const val CLOSEST = 0.55f

    // one building hits the next
    /** A perfect slam fires the building down the street this fast. */
    const val SHOT = 31f
    const val SPRINGY = 0.35f
    /** So hard it must be hit to come off the ground, and how much more a heavy one needs. */
    const val LOOSE = 12f
    const val LINK = 1.1f             // seconds a chain waits for its next hit

    // the beat that the buildings stand on
    const val BEAT = 0.68f
    const val FAST_BEAT = 0.46f
}
