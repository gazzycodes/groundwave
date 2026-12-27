package com.uruj.groundwave

import com.badlogic.gdx.Gdx

/** Settings and records. Everything stays on the phone. */
class Save {
    private val p = Gdx.app.getPreferences("groundwave")
    /** On Android a value that was just written can't be read back before the next flush, so it is remembered here too. */
    private val now = HashMap<String, Any>()
    @Suppress("UNCHECKED_CAST") private inline fun <T : Any> read(k: String, from: () -> T): T = (now[k] as T?) ?: from()
    // build 2 plays by other rules, so it counts from the start under names of its own
    var best: Long by L("best2"); var most: Int by I("most2"); var skies: Int by I("skies2"); var runs: Int by I("runs2")
    /** Everything ever thrown. It opens the next world. */
    var thrown: Int by I("thrown2")
    /** The longest chain and the furthest city. */
    var chain: Int by I("chain3"); var city: Int by I("city3")
    /** The world chosen last, and how many worlds you were already shown as open. */
    var world: String by S("world"); var shown: Int by I("shown2")
    /** Buildings thrown while the lesson was running. The lesson is over at [LESSON]. */
    var learned: Int by I("learned2")
    var music: Boolean by B("music", true); var sound: Boolean by B("sound", true); var buzz: Boolean by B("buzz", true); var shake: Boolean by B("shake", true); var fps: Boolean by B("fps", false)
    /** Where the frame guard ended last time, in hundredths. */
    var sharp: Int by I("sharp")
    /** The last runs, one line each, for the test report. */
    var log: String by S("log2")
    fun flush() = p.flush()
    companion object { const val LESSON = 3 }
    private inner class L(val k: String) { operator fun getValue(t: Any?, q: Any?) = read(k) { p.getLong(k, 0L) }; operator fun setValue(t: Any?, q: Any?, v: Long) { now[k] = v; p.putLong(k, v) } }
    private inner class I(val k: String) { operator fun getValue(t: Any?, q: Any?) = read(k) { p.getInteger(k, 0) }; operator fun setValue(t: Any?, q: Any?, v: Int) { now[k] = v; p.putInteger(k, v) } }
    private inner class B(val k: String, val d: Boolean) { operator fun getValue(t: Any?, q: Any?) = read(k) { p.getBoolean(k, d) }; operator fun setValue(t: Any?, q: Any?, v: Boolean) { now[k] = v; p.putBoolean(k, v) } }
    private inner class S(val k: String) { operator fun getValue(t: Any?, q: Any?) = read(k) { p.getString(k, "") }; operator fun setValue(t: Any?, q: Any?, v: String) { now[k] = v; p.putString(k, v) } }
}
