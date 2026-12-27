package com.uruj.groundwave

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.Align
import com.uruj.groundwave.audio.AudioEngine
import com.uruj.groundwave.gfx.Fx
import com.uruj.groundwave.gfx.Renderer
import com.uruj.groundwave.gfx.World
import com.uruj.groundwave.sim.*
import com.uruj.groundwave.ui.Ui
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** The game around the rules: screens, words, sound and the clock. */
open class Groundwave(private val platform: Platform) : ApplicationAdapter() {
    enum class Mode { TITLE, PLAY, PAUSE, RESULT, SETTINGS }
    var mode = Mode.TITLE; private set
    lateinit var save: Save; lateinit var renderer: Renderer; lateinit var ui: Ui; lateinit var fx: Fx
    lateinit var sim: Sim; private set
    private var audio: AudioEngine? = null
    private lateinit var guard: FrameGuard
    private var acc = 0f; private var clock = 0f; private var since = 0f; private var quiet = 0f; private var opened = 0
    private var from = Mode.TITLE          // where settings goes back to
    private var bot: Bot? = null
    private var show = Bot(5L, 0.012f)          // plays behind the title
    private var shownScore = 0f; private var newBest = false; private var passed = false; private var copied = 0f; private var hopp = 0f; private var skyHop = 0f
    private var lost = 0L; private val gaps = ArrayList<Float>()          // how close every slam was, in thousandths of a second before the wall
    /** The world you look at on the title. It may still be locked. */
    var looking: World = World.all[0]; private set
    /** For tests: hears everything that happens. */
    var watch: ((Event) -> Unit)? = null
    /** For tests that only want the rules and the screens. */
    var drawing = true
    private val design = 0.82f

    private class Pop(val text: String, val big: Int, val x: Float, val y: Float, val r: Float, val g: Float, val b: Float, val life: Float, val size: Float, val seat: Int) { var age = 0f }
    private val pops = ArrayList<Pop>(); private val at = Vector3()

    override fun create() {
        platform.step("save"); save = Save()
        platform.step("shaders"); renderer = Renderer(); fx = Fx(); fx.shakeOn = save.shake
        platform.step("words"); ui = Ui(); guard = FrameGuard(design, if (save.sharp in 40..100) save.sharp / 100f else design)
        platform.step("sound"); audio = try { platform.openAudio()?.let { AudioEngine(it) } } catch (e: Throwable) { Gdx.app.error("Groundwave", "sound", e); null }
        audio?.musicOn = save.music; audio?.soundOn = save.sound; audio?.start()
        ui.heard = { audio?.play("tap", 0.6f) }
        if (save.shown == 0) save.shown = opened(save.thrown); look(World.of(save.world).takeIf { it.need <= save.thrown } ?: World.all[0])
        fresh(); lost = platform.graphicsId()
        Gdx.input.inputProcessor = Hand(); Gdx.input.setCatchKey(Input.Keys.BACK, true)
        platform.wantFps(0); platform.step("first picture")
        log("started best=${save.best} runs=${save.runs} rules=3")
    }
    private fun log(s: String) = Gdx.app.log("Groundwave", "GW $s")
    private fun opened(thrown: Int) = World.all.count { it.need <= thrown }

    override fun resize(w: Int, h: Int) {
        if (w < 10 || h < 10) return
        renderer.resize(w, h, guard.scale); ui.resize(w, h, Gdx.graphics.safeInsetTop, Gdx.graphics.safeInsetBottom); guard.settle()
    }

    // ---------------------------------------------------------------- runs

    private fun look(w: World) { looking = w; fx.world = w; ui.paint = w.button; audio?.world = w.kind }
    private fun fresh(seed: Long = System.nanoTime()) { sim = Sim(seed); show = Bot(seed, 0.012f); fx.reset(sim); audio?.hush(); audio?.fresh(); acc = 0f; pops.clear(); gaps.clear(); shownScore = 0f; passed = false }

    fun begin(seed: Long = System.nanoTime()) {
        if (looking.need > save.thrown) look(World.of(save.world))
        save.world = looking.id; fresh(seed); go(Mode.PLAY); guard.fresh(); save.runs++; fx.menu = 0f
        audio?.play("open", 0.35f); for (i in 0..5) audio?.tone(i, 0.30f, (i - 2.5f) * 0.2f, 0.15f + i * 0.17f); log("run started seed=$seed world=${looking.id} lesson=${save.learned}")
    }
    fun useBot(b: Bot?) { bot = b }
    private fun go(m: Mode) { mode = m; since = 0f; quiet = 0f; platform.stayLit(m == Mode.PLAY); ui.forgetTouch() }
    fun menu() { if (looking.need > save.thrown) look(World.of(save.world)); fresh(); go(Mode.TITLE) }

    private var wasThrown = 0; private var unlocked: World? = null
    private fun over() {
        val before = save.best; newBest = sim.score > before && sim.score > 0
        if (newBest) save.best = sim.score
        save.most = max(save.most, sim.most); save.skies = max(save.skies, sim.skies); save.chain = max(save.chain, sim.bestChain); save.city = max(save.city, sim.city); wasThrown = save.thrown; save.thrown += sim.thrown
        val now = opened(save.thrown); unlocked = if (now > save.shown) World.all[now - 1] else null; save.shown = max(save.shown, now)
        val mean = if (gaps.isEmpty()) 0f else gaps.sum() / gaps.size
        val line = "%s %.0fs %dm score %d %s sky %d filled %d city %d chain %d slams %d perfect %d thrown %d avg %.0fms fps %.0f sharp %.2f heat %d".format(java.util.Locale.US, looking.id, sim.time, sim.distance.toInt(), sim.score, sim.death?.name ?: "?", sim.most, sim.skies, sim.city, sim.bestChain, sim.slams, sim.perfects, sim.thrown, mean, guard.fps, guard.scale, platform.heat)
        save.log = (save.log.split("\n").filter { it.isNotEmpty() } + line).takeLast(20).joinToString("\n"); save.sharp = (guard.scale * 100).toInt(); save.flush()
        log("result $line best=${save.best}"); if (unlocked != null) audio?.play("best", 0.8f) else if (newBest && before > 0L) audio?.play("best", 0.7f)
        nearly = nearly(before); go(Mode.RESULT)
    }

    /** What this run came closest to, in true numbers. Nothing is said when nothing was close. */
    private var nearly: String? = null
    private fun nearly(before: Long): String? {
        val all = ArrayList<Pair<Float, String>>(); val sky = sim.goal - sim.near; val far = sky / sim.goal.toFloat()
        if (far < 0.45f) all += far to (if (sky == 1) "1 more in the air and you were a giant!" else "$sky more in the air and you were a giant!")
        val s = before - sim.score; if (s > 0 && s < before * 0.35f) all += s / before.toFloat() to "Only ${num(s)} short of your best!"
        World.all.firstOrNull { it.need > save.thrown }?.let { w -> val left = w.need - save.thrown; if (left <= max(12, sim.thrown)) all += left / w.need.toFloat() * 0.8f to "$left more thrown open ${w.name}!" }
        return all.minByOrNull { it.first }?.second
    }

    /** What a tester can paste into the chat: the phone and the last runs. Nothing leaves the phone by itself. */
    private fun report() = "Groundwave ${platform.versionName}\n${platform.device}, ${renderer.outW}x${renderer.outH} at ${platform.refresh.toInt()} Hz\nbest ${save.best}, runs ${save.runs}, thrown ${save.thrown}, most in the air ${save.most}, skies ${save.skies}, city ${save.city}, chain ${save.chain}\n${save.log}"

    /** A finger or a key. The rules hear it in the same moment, not when it is lifted. */
    private fun press() {
        when (mode) {
            Mode.TITLE -> if (looking.need <= save.thrown) begin()
            Mode.PLAY -> sim.tap()
            Mode.RESULT -> if (since > 0.35f) begin()
            else -> {}
        }
    }
    private fun buzz(ms: Int, k: Float) { if (save.buzz && drawing && mode == Mode.PLAY) platform.buzz(ms, k) }

    private inner class Hand : InputAdapter() {
        override fun touchDown(x: Int, y: Int, p: Int, b: Int): Boolean {
            quiet = 0f; wakeUp(); val fy = Gdx.graphics.height - y.toFloat()
            if (ui.covers(x.toFloat(), fy) || mode == Mode.PAUSE || mode == Mode.SETTINGS) ui.touchDown(x.toFloat(), fy) else press()
            return true
        }
        override fun touchUp(x: Int, y: Int, p: Int, b: Int): Boolean { ui.touchUp(x.toFloat(), Gdx.graphics.height - y.toFloat()); wakeUp(); return true }
        override fun keyDown(k: Int): Boolean {
            quiet = 0f; wakeUp()
            when (k) { Input.Keys.BACK, Input.Keys.ESCAPE -> back(); Input.Keys.SPACE, Input.Keys.ENTER -> press(); else -> return false }
            return true
        }
    }
    private fun back() { when (mode) { Mode.PLAY -> if (!sim.dead) hold(); Mode.PAUSE -> menu(); Mode.SETTINGS -> go(from); Mode.RESULT -> menu(); Mode.TITLE -> Gdx.app.exit() } }
    private fun hold() { go(Mode.PAUSE); audio?.hush(); save.flush() }
    private fun wakeUp() { if (!Gdx.graphics.isContinuousRendering) { Gdx.graphics.isContinuousRendering = true; Gdx.graphics.requestRendering(); guard.settle() } }

    override fun pause() { if (mode == Mode.PLAY && !sim.dead) hold(); save.flush(); audio?.sleep() }
    override fun resume() {
        val id = platform.graphicsId(); if (id != lost) { lost = id; renderer.dispose(); renderer = Renderer(); ui.dispose(); ui = Ui().also { it.heard = { audio?.play("tap", 0.6f) }; it.paint = looking.button }; resize(Gdx.graphics.width, Gdx.graphics.height); log("graphics rebuilt") }
        audio?.wake(); wakeUp()
    }
    override fun dispose() { audio?.close(); renderer.dispose(); ui.dispose() }

    // ---------------------------------------------------------------- the clock

    override fun render() {
        val real = Gdx.graphics.deltaTime
        if (guard.frame(real, platform.refresh, mode == Mode.PLAY && !sim.dead, sim.mode == Sim.Mode.CONTACT, platform.heat >= 3)) { renderer.resize(Gdx.graphics.width, Gdx.graphics.height, guard.scale); if (guard.capped) platform.wantFps(60) else platform.wantFps(0); log("sharpness ${guard.scale} capped=${guard.capped} fps=${guard.fps}") }
        frame(real)
        if (opened < 3 && ++opened == 3) platform.step("")
    }

    /** Time almost stands still in front of the first few walls, so a new thumb sees what it is waiting for. */
    private fun lesson(): Float {
        if (mode != Mode.PLAY || save.learned >= Save.LESSON || sim.dead || sim.big || sim.mode != Sim.Mode.FLY) return -1f
        val t = sim.next() ?: return -1f; return sim.gap(t) / max(1f, sim.vx)
    }

    fun frame(real: Float) {
        val dt0 = min(real, 0.05f); clock += dt0; since += dt0; quiet += dt0; copied -= dt0; hopp *= exp(-dt0 * 9f); skyHop *= exp(-dt0 * 9f)
        val title = mode == Mode.TITLE || mode == Mode.SETTINGS && from == Mode.TITLE
        if (mode == Mode.PLAY || mode == Mode.RESULT || title) {
            val l = lesson(); val slow = if (l in 0f..0.20f) 0.10f + 0.05f * save.learned else if (l in 0f..0.45f) 0.45f else 1f
            val dt = dt0 * fx.speed * slow * (if (title) 0.8f else 1f); acc += dt
            fx.menu += ((if (title) 1f else 0f) - fx.menu) * (1f - exp(-dt0 * 4f)); if (title && since < 0.05f) fx.menu = 1f
            var n = 0
            while (acc >= Tuning.DT && n++ < 12) {
                acc -= Tuning.DT
                if (title) { if (show.press(sim)) sim.tap() } else bot?.let { if (it.press(sim)) sim.tap() }
                val was = sim.dead; sim.step(); if (!sim.dead) fx.afterStep(sim)
                for (e in sim.events) hear(e); sim.events.clear()
                if (sim.dead && !was) break
            }
            if (acc > Tuning.DT) acc = 0f
            // a giant makes the ground shake with every beat, and that keeps the band going until he meets the boss
            if (sim.big && !sim.dead) { stomp -= dt; if (stomp <= 0f) { stomp += sim.beat; fx.stomp(sim); audio?.play("rock", 0.55f, -6f); audio?.bar(sim.sky.size, sim.beat, 1f, true, true); buzz(16, 0.7f) } } else stomp = 0.5f
            fx.update(sim, dt0, dt)
            if (title && sim.dead) fresh()
            if (mode == Mode.PLAY && sim.dead) { deadFor += dt0; if (deadFor > 0.65f) { deadFor = 0f; over() } } else deadFor = 0f
        }
        audio?.let { a -> a.volume = if (title) 0.42f else if (mode == Mode.PAUSE || mode == Mode.SETTINGS) 0.5f else 1f; a.speed = if (sim.dead) 0.45f else if (mode == Mode.PLAY && fx.speed in 0.1f..0.6f) 0.55f else 1f; a.wind = if (mode == Mode.PLAY && !sim.dead) (if (sim.mode == Sim.Mode.SLAM) 0.9f else 0.25f + (if (sim.big) 0.3f else 0f)) else 0f }
        val i = pops.iterator(); while (i.hasNext()) { val p = i.next(); p.age += dt0; if (p.age > p.life) i.remove() }
        val was = shownScore.toLong(); shownScore += (sim.score - shownScore) * (1f - exp(-dt0 * 14f)); if (sim.score - shownScore < 0.6f) shownScore = sim.score.toFloat(); if (shownScore.toLong() != was) hopp = max(hopp, 0.35f)
        if (drawing) renderer.draw(sim, fx, (acc / Tuning.DT).coerceIn(0f, 1f), if (mode == Mode.PAUSE || mode == Mode.SETTINGS) 0.45f else if (mode == Mode.RESULT) 1f - 0.35f * min(1f, since * 3f) else if (looking.need > save.thrown) 0.40f else 1f)
        ui.begin(); screens(dt0); if (drawing) ui.flush(); ui.endTouches(); ui.map()?.let { log("buttons $it") }
        // nothing moves on these screens, so nothing is drawn until a finger comes back
        val still = (mode == Mode.PAUSE || mode == Mode.SETTINGS) && quiet > 1.2f || mode == Mode.RESULT && since > 6f && quiet > 6f || mode == Mode.TITLE && quiet > 45f
        if (still && Gdx.graphics.isContinuousRendering && bot == null) { Gdx.graphics.isContinuousRendering = false; audio?.hush() }
    }
    private var deadFor = 0f; private var stomp = 0f; private var bonked = 0f

    private fun pop(t: String, big: Int, x: Float, y: Float, c: Int, life: Float = 0.9f, size: Float = 1f, seat: Int = 0) {
        if (mode != Mode.PLAY) return; pops.removeAll { it.seat == seat }          // one word at a time in every place
        pops += Pop(t, big, x, y, ((c shr 16) and 255) / 255f, ((c shr 8) and 255) / 255f, (c and 255) / 255f, life, size, seat)
    }

    private fun hear(e: Event) {
        fx.on(e, sim); if (mode == Mode.PLAY) watch?.invoke(e); val a = audio; val w = AudioEngine.NAMES[looking.kind]; val pan = ((e.x - sim.x - 6f) / 22f).coerceIn(-0.7f, 0.7f)
        when (e.type) {
            Ev.DIVE -> { a?.play("dive", 0.5f); buzz(6, 0.25f) }
            Ev.SLAM -> {
                val g = e.grade!!; a?.bar(sim.sky.size, sim.beat, e.k, g.times > 0 && g != Grade.FREE, sim.big)
                e.thing?.let { if (g != Grade.FREE && mode == Mode.PLAY && !sim.big) gaps += if (g == Grade.CLUTCH) -40f else (sim.gap(it) / (Tuning.RUN * sim.pace) * 1000f).coerceIn(0f, 700f) }
                when (g) {
                    Grade.CLUTCH -> { pop("SO CLOSE!", 2, e.x, e.y + 7.5f, 0xFF5FA8, 1.2f, 1.25f); for (i in 0..5) a?.tone(4 + i, 0.4f, 0f, 0.05f * i); a?.play("gem", 0.8f, 5f) }
                    Grade.PERFECT -> if (!sim.big) { pop(if (sim.streak > 2) "PERFECT ${sim.streak}" else "PERFECT", 1, e.x, e.y + 7f, 0xFFE24B, 0.8f, 1f + 0.03f * min(10, sim.streak)); a?.play("gem", 0.55f, min(12, sim.streak).toFloat()) }
                    Grade.SOON -> pop("TOO FAR", 0, e.x, e.y + 6.5f, 0xFFFFFF, 0.9f, 1.1f)
                    else -> {}
                }
                buzz(if (g == Grade.CLUTCH) 70 else if (g == Grade.PERFECT) 40 else 22, if (g.times >= 3) 1f else 0.6f)
            }
            Ev.THROW -> { a?.play("${w}_pop", 0.75f, 2f - e.k * 6f, pan); skyHop = 1f; if (mode == Mode.PLAY && save.learned < Save.LESSON) save.learned++; if (!sim.big) pop("+${sim.gained}", 0, e.x + 1.5f, e.y + 11f, 0xFFFFFF, 0.8f, 1f + min(0.5f, sim.gained * 0.01f), 1)
                if (!passed && mode == Mode.PLAY && save.best > 0 && sim.score > save.best) { passed = true; pop("NEW BEST!", 2, 0f, 0f, 0x7CFFB0, 1.8f, 1f, 2); a?.play("best", 0.5f) } }
            Ev.JOIN -> { a?.play("${w}_pop", 0.35f, 7f, pan); skyHop = 1f }
            Ev.ROCK -> a?.play("rock", 0.5f, 0f, 0.3f)
            Ev.BOUNCE -> a?.play("${w}_land", 0.45f, 4f - e.k * 0.35f, pan)
            Ev.LOST -> if (e.x - sim.x > -20f) a?.play("${w}_land", 0.6f, -3f, pan)
            Ev.WALL -> { a?.play("wall", 0.6f); buzz(10, 0.5f) }
            Ev.GIANT -> { a?.play("giant", 0.9f); pop("GIANT!", 2, 0f, 0f, 0xFFE24B, 1.5f, 1.25f, 2); buzz(120, 1f) }
            Ev.BURST -> { a?.play("${w}_pop", 0.6f, if (e.k > 0.5f) (e.thing!!.seed * 9f) else -4f, pan, if (e.k > 0.5f) e.thing!!.seed * 0.5f else 0f); if (e.k < 0.5f) { skyHop = 1f; buzz(18, 0.8f) } }
            Ev.CASH -> { a?.play("cash", 0.9f); pop("+${num(e.n.toLong())}", 2, 0f, 0f, 0x7CFFB0, 1.4f, 1.2f, 2); pop("CITY ${sim.city}", 2, 0f, 0f, 0xFFFFFF, 1.9f, 0.8f, 3); buzz(60, 1f) }
            Ev.DIE -> { a?.hush(); a?.play("crash", 1f); buzz(140, 1f) }
            Ev.KICK -> { a?.play("${w}_pop", 0.28f, 5f - e.k * 0.3f, pan); skyHop = max(skyHop, 0.5f) }
            Ev.CHAIN -> { val road = e.thing!!.lane; val up = min(14, e.n); a?.play("${w}_pop", if (road) 0.9f else 0.4f, up - (if (road) 6f else 0f), pan); a?.tone(up, if (road) 0.6f else 0.32f, pan); skyHop = 1f; if (road) { a?.play("rock", 0.7f, 3f, pan); buzz(26, 0.9f) }
                if (e.n > 1) pop("CHAIN ${e.n}", 1, e.x, e.y + 5f, if (e.n > 9) 0xFF5FA8 else if (e.n > 4) 0xFF9A3D else 0x7CFFB0, 0.95f, 0.85f + 0.035f * min(14, e.n), 1) }
            Ev.BONK -> if (e.k > 2f && clock - bonked > 0.14f) { bonked = clock; a?.play("rock", 0.30f, 5f, pan) }
            Ev.BOSS -> { a?.play("rock", 0.9f, -7f); a?.play("rock", 0.9f, -5f, 0f, 0.3f) }
            Ev.RIP -> { a?.play("crash", 0.9f, -4f); a?.play("giant", 0.8f, 5f); for (i in 0..7) a?.tone(3 + i, 0.4f, 0f, 0.06f * i); pop(when (e.grade) { Grade.PERFECT -> "BOSS OUT! x3"; Grade.GREAT -> "BOSS OUT! x2"; else -> "BOSS OUT!" }, 2, 0f, 0f, 0xFFE24B, 1.1f, 1.1f, 2); buzz(180, 1f) }
        }
    }

    // ---------------------------------------------------------------- screens

    private fun num(v: Long) = String.format(java.util.Locale.US, "%,d", v)
    private fun screens(dt: Float) {
        val u = ui.u
        when (mode) {
            Mode.TITLE -> title(); Mode.PLAY -> hud(); Mode.RESULT -> result()
            Mode.PAUSE -> {
                ui.center("PAUSED", ui.huge, ui.h * 0.76f); val bw = 700f * u; val x = (ui.w - bw) / 2; var y = ui.h * 0.53f
                if (ui.primary("RESUME", x, y, bw, 170f * u, 0.5f + 0.5f * sin(clock * 3f))) go(Mode.PLAY)
                y -= 190f * u; if (ui.secondary("Start over", x, y, bw, 130f * u)) begin(); y -= 172f * u; if (ui.secondary("Settings", x, y, bw, 130f * u)) { from = Mode.PAUSE; go(Mode.SETTINGS) }; y -= 172f * u; if (ui.secondary("Main menu", x, y, bw, 130f * u)) menu()
            }
            Mode.SETTINGS -> settings()
        }
        if (save.fps) ui.text("${guard.fps.toInt()} fps  worst ${guard.worst.toInt()} ms  ${(guard.scale * 100).toInt()}% sharp", ui.small, 0f, ui.bottom + 24f * u, ui.w, Align.center, 1f, 1f, 1f, 0.9f, 0.75f)
    }

    private val rainbow = intArrayOf(0xFF5B5B, 0xFFB020, 0xFFE24B, 0x5CE07A, 0x3FC8FF, 0xB98CFF, 0xFF7FC0)
    /** The name rides on a wave, every letter a toy of its own. */
    private fun word(t: String, y: Float, k: Float, first: Int) {
        var full = 0f; for (c in t) full += ui.width(c.toString(), ui.title) * k; var x = (ui.w - full) / 2
        for ((i, c) in t.withIndex()) { val s = c.toString(); val w = ui.width(s, ui.title) * k; val p = sin(clock * 2.6f - (i + first) * 0.62f); val col = rainbow[(i + first) % rainbow.size]; ui.text(s, ui.title, x, y + p * 20f * ui.u, w, Align.left, ((col shr 16) and 255) / 255f, ((col shr 8) and 255) / 255f, (col and 255) / 255f, 1f, k); x += w }
    }

    private fun title() {
        val u = ui.u; val k = min(1f, (ui.w - 100f * u) / (6.2f * ui.width("O", ui.title) + 1f)); val open = looking.need <= save.thrown; val i = World.all.indexOf(looking)
        word("GROUND", ui.h * 0.865f, k, 0); word("WAVE", ui.h * 0.865f - 238f * u * k, k, 6)
        // the world, with an arrow on each side
        val bw = ui.w - 120f * u; val x = 60f * u; val y = ui.h * 0.30f; val d = 132f * u
        ui.panel(x + d * 0.5f, y - 6f * u, bw - d, d + 12f * u, 44f * u, 0.13f, 0.04f, 0.22f, 0.86f)
        if (ui.round(x, y, d, 2, i > 0) && i > 0) turn(World.all[i - 1]); if (ui.round(x + bw - d, y, d, 3, i < World.all.size - 1) && i < World.all.size - 1) turn(World.all[i + 1])
        val inner = bw - 2 * d - 40f * u; val s = min(1f, inner / (ui.width(looking.name, ui.big) + 1f)); ui.text(looking.name, ui.big, x + d + 20f * u, y + d / 2 + ui.big.capHeight * s / 2, inner, Align.center, 1f, 1f, 1f, 1f, s)
        val b = 0.5f + 0.5f * sin(clock * 3.4f)
        if (open) { if (ui.primary("PLAY", x, ui.h * 0.155f, bw, 190f * u, b)) begin(); if (save.best > 0) ui.center("BEST ${num(save.best)}", ui.mid, ui.h * 0.155f - 50f * u) else ui.center("Tap to slam. Throw the city.", ui.mid, ui.h * 0.155f - 50f * u, scale = 0.95f) }
        else unlock(looking, save.thrown, x, ui.h * 0.155f + 60f * u, bw)
        val g = 120f * u; if (ui.round(ui.w - g - 40f * u, ui.top - g, g, 1)) { from = Mode.TITLE; go(Mode.SETTINGS) }
    }
    private fun turn(w: World) { look(w); if (w.need <= save.thrown) { save.world = w.id; save.flush() }; fresh(); since = 0f }
    /** How far the next world still is. */
    private fun unlock(w: World, have: Int, x: Float, y: Float, bw: Float) {
        val u = ui.u; ui.text("Throw ${w.need} buildings to open", ui.mid, x, y + 122f * u, bw, Align.center, 1f, 1f, 1f, 1f, 0.95f)
        ui.meter(x + 20f * u, y, bw - 40f * u, 54f * u, have / w.need.toFloat(), w.button[0]); ui.text("${min(have, w.need)} / ${w.need}", ui.small, x, y - 24f * u, bw, Align.center, 1f, 1f, 1f)
    }

    private fun hud() {
        val u = ui.u; val d = 116f * u
        ui.center(num(shownScore.toLong()), ui.huge, ui.top + 4f * u, scale = 1f + 0.10f * hopp)
        // the one meter: how full the sky is
        val bw = 520f * u; val x = (ui.w - bw) / 2; val y = ui.top - 210f * u; val n = sim.sky.size; val full = if (sim.big) sim.giant / Tuning.GIANT else n / sim.goal.toFloat(); val c = if (sim.big) rainbow[(clock * 14f).toInt() % 7] else if (full > 0.74f) 0xFF7FC0 else looking.button[0]; val hop = 4f * u * skyHop
        ui.meter(x - hop, y - hop, bw + 2 * hop, 46f * u + 2 * hop, full, c)
        ui.text(if (sim.big) "RIP OUT THE BOSS" else "$n / ${sim.goal} in the air", ui.small, x, y + 23f * u + ui.small.capHeight / 2, bw, Align.center, 1f, 1f, 1f, 1f, 1f + 0.12f * skyHop)
        for (p in pops) {
            val q = p.age / p.life; val a = min(1f, (1f - q) * 4f); val f = when (p.big) { 0 -> ui.big; 1 -> ui.big; else -> ui.huge }; val s0 = p.size * (1f + 0.7f * exp(-p.age * 16f)); val plain = ui.width(p.text, f)
            if (p.seat >= 2) { val s = min(s0, (ui.w - 60f * u) / plain); ui.center(p.text, f, ui.h * 0.74f - (if (p.seat == 2) 0f else 215f * u), p.r, p.g, p.b, a, s); continue }
            renderer.spot(p.x, p.y, 0f, at); if (at.z > 1f) continue; val s = min(s0, (ui.w - 90f * u) / plain); val w = plain * s
            ui.text(p.text, f, (at.x * ui.w - w / 2).coerceIn(36f * u, max(36f * u, ui.w - w - 36f * u)), (at.y * ui.h + 90f * u * q).coerceIn(ui.h * 0.18f, ui.h * 0.80f), w, Align.left, p.r, p.g, p.b, a, s)
        }
        if (!sim.dead && ui.round(ui.w - d - 36f * u, ui.top - d, d, 0)) hold()
        val l = lesson(); val y1 = ui.h * 0.155f          // under the road, so it never covers what it talks about
        val b = sim.boss; val pull = b != null && b.state == Thing.State.STAND && save.skies < 2 && sim.gap(b) < sim.vx * 0.55f
        if (l in 0f..0.20f || pull) ui.center("TAP!", ui.title, y1 + 90f * u, 1f, 0.89f, 0.30f, 1f, 1f + 0.08f * sin(clock * 24f))
        else if (l >= 0f) { val t = if (sim.slams == 0) "Tap over the arrows" else "Closer throws more"; ui.center(t, ui.big, y1 + 40f * u, scale = min(1f, (ui.w - 70f * u) / (ui.width(t, ui.big) + 1f))) }
    }

    private fun result() {
        val u = ui.u; val a = min(1f, since * 5f); val death = sim.death ?: return
        val (head, why) = when (death) { Death.SOON -> "TOO EARLY" to "Your slam fell short. Tap over the arrows."; Death.LATE -> "CRASH!" to "Slam just before the wall."; Death.NOTHING -> "CRASH!" to "Tap before you reach the wall." }
        ui.center(head, ui.huge, ui.h * 0.90f, 1f, 0.42f, 0.48f, a, min(0.85f, (ui.w - 80f * u) / (ui.width(head, ui.huge) + 1f))); ui.center(why, ui.mid, ui.h * 0.90f - 128f * u, 1f, 1f, 1f, a, min(1f, (ui.w - 60f * u) / (ui.width(why, ui.mid) + 1f)))
        val pump = 1f + 0.35f * exp(-since * 9f); ui.center(num(shownScore.toLong()), ui.title, ui.h * 0.735f, 1f, 1f, 1f, a, min(pump, (ui.w - 60f * u) / (ui.width(num(sim.score), ui.title) + 1f)))
        val y0 = ui.h * 0.735f - 225f * u
        if (newBest) ui.center("NEW BEST!", ui.big, y0, 1f, 0.89f, 0.30f, a, 1f + 0.06f * sin(clock * 9f)) else if (nearly != null) ui.center(nearly!!, ui.mid, y0 - 6f * u, 1f, 0.89f, 0.30f, a, min(1f, (ui.w - 60f * u) / (ui.width(nearly!!, ui.mid) + 1f)) * (1f + 0.02f * sin(clock * 6f))) else ui.center("BEST ${num(save.best)}", ui.mid, y0 - 6f * u, 1f, 1f, 1f, a)
        val bw = ui.w - 120f * u; val x = 60f * u; var y = y0 - 260f * u; val third = (bw - 40f * u) / 3
        for ((i, r) in listOf("${sim.most}" to "in the air", "${sim.bestChain}" to "best chain", "${sim.city}" to "city").withIndex()) { val cx = x + i * (third + 20f * u); ui.panel(cx, y, third, 160f * u, 40f * u, 0.13f, 0.04f, 0.22f, 0.80f * a); ui.text(r.first, ui.big, cx, y + 138f * u, third, Align.center, 1f, 0.89f, 0.30f, a); ui.text(r.second, ui.small, cx, y + 50f * u, third, Align.center, 1f, 1f, 1f, a, 0.9f) }
        // what comes next is always in sight, and every run moves it
        y -= 190f * u; val next = World.all.firstOrNull { it.need > save.thrown }; val got = unlocked
        if (got != null) { ui.center("NEW WORLD OPEN!", ui.big, y + 118f * u, 0.49f, 1f, 0.69f, a, 1f + 0.05f * sin(clock * 8f)); if (ui.secondary("Play ${got.name}", x + 60f * u, y - 80f * u, bw - 120f * u, 112f * u)) { look(got); begin() } }
        else if (next != null) { val k = min(1f, since * 1.4f); val have = (wasThrown + (save.thrown - wasThrown) * (1f - (1f - k) * (1f - k))).toInt(); ui.text("Next world: ${next.name}", ui.mid, x, y + 120f * u, bw, Align.center, 1f, 1f, 1f, a, min(1f, bw / (ui.width("Next world: ${next.name}", ui.mid) + 1f))); ui.meter(x + 20f * u, y + 2f * u, bw - 40f * u, 50f * u, have / next.need.toFloat(), next.button[0], a); ui.text("$have / ${next.need} thrown", ui.small, x, y + 27f * u + ui.small.capHeight / 2, bw, Align.center, 1f, 1f, 1f, a) }
        else ui.text("Most in the air ever: ${save.most}", ui.mid, x, y + 60f * u, bw, Align.center, 1f, 1f, 1f, a)
        val by = ui.h * 0.155f
        if (ui.primary("AGAIN", x, by, bw, 190f * u, 0.5f + 0.5f * sin(clock * 3.6f)) && since > 0.45f) begin()
        val half = (bw - 28f * u) / 2; if (ui.secondary("Worlds", x, by - 168f * u, half, 118f * u)) menu(); if (ui.secondary("Settings", x + half + 28f * u, by - 168f * u, half, 118f * u)) { from = Mode.RESULT; go(Mode.SETTINGS) }
    }

    private fun settings() {
        val u = ui.u; val bw = min(900f * u, ui.w - 100f * u); val x = (ui.w - bw) / 2; val h = 132f * u; var y = ui.top - 260f * u
        ui.center("SETTINGS", ui.huge, ui.top - 20f * u, scale = 0.9f)
        fun row(t: String, n: String, on: Boolean, f: (Boolean) -> Unit) { if (ui.toggle(t, n, on, x, y - h + 60f * u, bw, h)) { f(!on); save.flush() }; y -= h + 28f * u }
        row("Music", "", save.music) { save.music = it; audio?.musicOn = it; if (!it) audio?.hush() }
        row("Sounds", "", save.sound) { save.sound = it; audio?.soundOn = it }
        row("Vibration", "", save.buzz) { save.buzz = it; if (it) platform.buzz(30, 1f) }
        row("Screen shake", "", save.shake) { save.shake = it; fx.shakeOn = it }
        row("Show frame rate", "for testing", save.fps) { save.fps = it }
        y -= 6f * u
        if (ui.secondary(if (save.learned < Save.LESSON) "The lesson runs next time" else "Teach me again", x, y - 60f * u, bw, 116f * u, false)) { save.learned = 0; save.flush() }
        if (ui.secondary(if (copied > 0f) "Copied. Paste it to Claude" else "Copy test report", x, y - 206f * u, bw, 116f * u, false)) { platform.copy(report()); copied = 3f }
        // right under the list and not at the foot of the screen: there Android lays its own bubble over it after a copy
        if (ui.primary("DONE", x, max(ui.bottom + 40f * u, y - 410f * u), bw, 160f * u)) go(from)
        ui.center("Groundwave ${platform.versionName}", ui.small, ui.bottom + 24f * u, 1f, 1f, 1f, 0.8f, 0.8f)
    }
    /** For tests: goes to a world, open or not. */
    fun visit(id: String) { save.world = id; look(World.of(id)); fresh() }
    /** For tests: the middle of the button whose name starts with [word]. */
    fun button(word: String) = ui.find(word)
}
