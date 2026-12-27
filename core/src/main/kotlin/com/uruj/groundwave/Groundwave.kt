package com.uruj.groundwave

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.math.Vector3
import com.badlogic.gdx.utils.Align
import com.uruj.groundwave.audio.AudioEngine
import com.uruj.groundwave.gfx.Fx
import com.uruj.groundwave.gfx.Looks
import com.uruj.groundwave.gfx.Renderer
import com.uruj.groundwave.sim.*
import com.uruj.groundwave.ui.Ui
import kotlin.math.abs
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
    private var shownScore = 0f; private var newBest = false; private var region = 0; private var say = ""; private var sayFor = 0f; private var sayRed = false
    private var lost = 0L; private val hits = ArrayList<Float>()          // how far each slam was from the middle of the sweet spot, in metres
    private var copied = 0f
    /** For tests: hears everything that happens. */
    var watch: ((Event) -> Unit)? = null
    /** For tests that only want the rules and the screens. */
    var drawing = true
    private val design = 0.82f

    private class Pop(val text: String, val f: Int, val x: Float, val y: Float, val z: Float, val r: Float, val g: Float, val b: Float, val life: Float, val size: Float) { var age = 0f }
    private val pops = ArrayList<Pop>(); private val at = Vector3()

    override fun create() {
        platform.step("save"); save = Save()
        platform.step("shaders"); renderer = Renderer(); fx = Fx(); fx.shakeOn = save.shake
        platform.step("words"); ui = Ui(); guard = FrameGuard(design, if (save.sharp in 40..100) save.sharp / 100f else design)
        platform.step("sound"); audio = try { platform.openAudio()?.let { AudioEngine(it) } } catch (e: Throwable) { Gdx.app.error("Groundwave", "sound", e); null }
        audio?.musicOn = save.music; audio?.soundOn = save.sound; audio?.start()
        ui.heard = { audio?.play("tap", 0.5f) }
        fresh(); lost = platform.graphicsId()
        Gdx.input.inputProcessor = Hand(); Gdx.input.setCatchKey(Input.Keys.BACK, true)
        platform.wantFps(0); platform.step("first picture")
        log("started best=${save.best} runs=${save.runs}")
    }
    private fun log(s: String) = Gdx.app.log("Groundwave", "GW $s")

    override fun resize(w: Int, h: Int) {
        if (w < 10 || h < 10) return
        renderer.resize(w, h, guard.scale); ui.resize(w, h, Gdx.graphics.safeInsetTop, Gdx.graphics.safeInsetBottom); guard.settle()
    }

    // ---------------------------------------------------------------- runs

    private fun fresh(seed: Long = System.nanoTime()) { sim = Sim(seed); fx.reset(sim); acc = 0f; region = 0; pops.clear(); hits.clear(); shownScore = 0f; sayFor = 0f; say = "" }

    fun begin(seed: Long = System.nanoTime()) {
        fresh(seed); go(Mode.PLAY); guard.fresh(); save.runs++; sim.tap(); fx.menu = 0f
        audio?.play("dive", 0.6f); log("run started seed=$seed lesson=${save.learned}")
    }
    fun useBot(b: Bot?) { bot = b }
    private fun go(m: Mode) { mode = m; since = 0f; quiet = 0f; platform.stayLit(m == Mode.PLAY); ui.forgetTouch() }
    fun menu() { fresh(); go(Mode.TITLE) }

    private fun over() {
        newBest = sim.score > save.best && sim.score > 0; val first = save.best == 0L
        if (newBest) save.best = sim.score
        save.far = max(save.far, sim.distance.toInt()); save.tall = max(save.tall, (sim.tallest * 10).toInt()); save.streak = max(save.streak, sim.bestStreak)
        val off = if (hits.isEmpty()) 0f else hits.sum() / hits.size
        val line = "%.0fs %dm score %d %s wave %.1f slams %d perfect %d avg off %+.2fm fps %.0f sharp %.2f heat %d".format(java.util.Locale.US, sim.time, sim.distance.toInt(), sim.score, sim.death?.name ?: "?", sim.tallest, sim.slams, sim.perfectSlams, off, guard.fps, guard.scale, platform.heat)
        save.log = (save.log.split("\n").filter { it.isNotEmpty() } + line).takeLast(20).joinToString("\n"); save.sharp = (guard.scale * 100).toInt(); save.flush()
        log("result $line best=${save.best}"); if (newBest && !first) audio?.play("best", 0.7f)
        go(Mode.RESULT)
    }

    /** What a tester can paste into the chat: the phone and the last runs. Nothing leaves the phone by itself. */
    private fun report() = "Groundwave ${platform.versionName}\n${platform.device}, ${renderer.outW}x${renderer.outH} at ${platform.refresh.toInt()} Hz\nbest ${save.best}, runs ${save.runs}\n${save.log}"

    /** A finger or a key. The rules hear it in the same moment, not when it is lifted. */
    private fun press() {
        when (mode) {
            Mode.TITLE -> begin()
            Mode.PLAY -> if (!sim.dead) { if (sim.tap()) { audio?.play("dive", 0.55f); platform_buzz(8, 0.25f) } }
            Mode.RESULT -> if (since > 0.45f) begin()
            else -> {}
        }
    }
    private fun platform_buzz(ms: Int, k: Float) { if (save.buzz && drawing) platform.buzz(ms, k) }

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
    private fun hold() { go(Mode.PAUSE); save.flush() }
    private fun wakeUp() { if (!Gdx.graphics.isContinuousRendering) { Gdx.graphics.isContinuousRendering = true; Gdx.graphics.requestRendering(); guard.settle() } }

    override fun pause() { if (mode == Mode.PLAY && !sim.dead) hold(); save.flush(); audio?.sleep() }
    override fun resume() {
        val id = platform.graphicsId(); if (id != lost) { lost = id; renderer.dispose(); renderer = Renderer(); ui.dispose(); ui = Ui().also { it.heard = { audio?.play("tap", 0.5f) } }; resize(Gdx.graphics.width, Gdx.graphics.height); log("graphics rebuilt") }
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

    fun frame(real: Float) {
        val dt0 = min(real, 0.05f); clock += dt0; since += dt0; quiet += dt0; copied -= dt0
        val live = mode == Mode.PLAY || mode == Mode.RESULT
        if (live) {
            // the lesson: time almost stands still while the ring crosses the light, so a new thumb can see what it is waiting for
            val lesson = mode == Mode.PLAY && save.learned < Save.LESSON && sim.mode == Sim.Mode.FALL && sim.hasWave && !sim.dead && sim.slams > 0
            val slow = if (lesson && sim.aim > -Tuning.GOOD && sim.aim < Tuning.PERFECT) 0.24f - 0.03f * save.learned.coerceAtMost(2) + 0.12f * save.learned else 1f
            val dt = dt0 * fx.speed * slow; acc += dt
            var n = 0
            while (acc >= Tuning.DT && n++ < 12) {
                acc -= Tuning.DT
                bot?.let { if (it.press(sim) && sim.tap()) audio?.play("dive", 0.5f) }
                val was = sim.dead; sim.step(); if (!sim.dead) fx.afterStep(sim)
                for (e in sim.events) hear(e); sim.events.clear()
                if (sim.dead && !was) break
            }
            if (acc > Tuning.DT) acc = 0f
            fx.update(sim, dt0, dt)
            if (mode == Mode.PLAY && sim.dead) { deadFor += dt0; if (deadFor > 0.95f) { deadFor = 0f; over() } } else deadFor = 0f
        } else if (mode == Mode.TITLE || mode == Mode.SETTINGS && from == Mode.TITLE) { fx.menu = 1f; fx.update(sim, dt0, dt0); acc = 0f }
        sound(dt0)
        val i = pops.iterator(); while (i.hasNext()) { val p = i.next(); p.age += dt0; if (p.age > p.life) i.remove() }
        sayFor -= dt0; val d = if (sim.dead) 9f else 1f; shownScore += (sim.score - shownScore) * (1f - exp(-dt0 * 12f * d)); if (sim.score - shownScore < 0.6f) shownScore = sim.score.toFloat()
        if (drawing) { renderer.draw(sim, fx, (acc / Tuning.DT).coerceIn(0f, 1f), if (mode == Mode.PAUSE || mode == Mode.SETTINGS) 0.35f else if (mode == Mode.RESULT) 1f - 0.45f * min(1f, since * 3f) else 1f) }
        ui.begin(); screens(dt0); if (drawing) ui.flush(); ui.endTouches(); ui.map()?.let { log("buttons $it") }
        // nothing moves on these screens, so nothing is drawn until a finger comes back
        val still = (mode == Mode.PAUSE || mode == Mode.SETTINGS) && quiet > 1.2f || mode == Mode.RESULT && since > 6f && quiet > 6f || mode == Mode.TITLE && quiet > 40f
        if (still && Gdx.graphics.isContinuousRendering && bot == null) Gdx.graphics.isContinuousRendering = false
    }
    private var deadFor = 0f

    private fun sound(dt: Float) {
        val a = audio ?: return; val play = mode == Mode.PLAY && !sim.dead
        a.pad = if (mode == Mode.PAUSE) 0.35f else 0.9f; a.pulse = if (play) 0.95f else 0.0f; a.drums = if (play && sim.slams > 1) min(1f, 0.45f + sim.streak * 0.12f) else 0f; a.sky = if (play) ((sim.streak - 3) / 5f).coerceIn(0f, 1f) else 0f
        a.speed = if (play || mode == Mode.TITLE) (if (fx.speed < 0.1f) 1f else fx.speed) else 0.4f; a.rumble = if (play) min(0.8f, sim.waveH / 11f) else 0f
        a.wind = if (play) (if (sim.mode == Sim.Mode.SLAM) 0.9f else 0.20f + 0.02f * max(0f, sim.y)) else 0f; a.key = intArrayOf(0, 3, -2, 5, 1)[Looks.at(sim.distance) % 5]
    }

    private fun pop(t: String, f: Int, x: Float, y: Float, z: Float, r: Float, g: Float, b: Float, life: Float = 0.9f, size: Float = 1f) { if (pops.size > 7) pops.removeAt(0); pops += Pop(t, f, x, y, z, r, g, b, life, size) }
    private fun tell(t: String, secs: Float, red: Boolean = false) { say = t; sayFor = secs; sayRed = red }
    private var before = 0f

    private fun hear(e: Event) {
        fx.on(e, sim); watch?.invoke(e); val a = audio
        when (e.type) {
            Ev.SLAM -> {
                val g = e.grade!!; val good = g == Grade.PERFECT || g == Grade.NOVA; before = sim.waveH
                a?.play(if (g == Grade.NOVA) "nova" else "slam", if (good || g == Grade.START) 1f else 0.62f, if (good) -2f else 0f)
                if (sim.hasWave) hits += (sim.x - sim.pocket).coerceIn(-9f, 9f)
                if (good) a?.bell(sim.streak, 0.5f, 0f)
                if (g != Grade.START) { val name = when (g) { Grade.NOVA -> "TIDAL SLAM"; Grade.PERFECT -> "PERFECT"; Grade.EARLY -> "TOO EARLY"; Grade.LATE -> "TOO LATE"; else -> "MISSED THE WAVE" }
                    when (g) { Grade.NOVA -> pop(name, 3, e.x, e.y + 5f, 0f, 0.55f, 0.95f, 1f, 1.5f, 1.15f); Grade.PERFECT -> pop(name, 2, e.x, e.y + 4f, 0f, 1f, 0.84f, 0.35f, 0.9f, 1.15f); Grade.MISS -> pop(name, 1, e.x, e.y + 4f, 0f, 1f, 0.45f, 0.45f, 1.1f, 1.1f); else -> pop(name, 1, e.x, e.y + 4f, 0f, 0.85f, 0.82f, 1f, 0.8f) } }
                if (save.learned < Save.LESSON && g != Grade.START && g != Grade.MISS) { save.learned++; if (save.learned == Save.LESSON) tell("You've got it. Now at full speed!", 2.2f) }
                platform_buzz(if (g == Grade.NOVA) 90 else if (good || g == Grade.START) 38 else 18, if (good) 1f else 0.6f)
            }
            Ev.LAUNCH -> { a?.play("launch", 0.5f, (e.k - 18f) * 0.5f); if (sim.last != Grade.START && sim.hasWave) { val d = sim.waveH - before; if (abs(d) >= 0.2f) pop("wave %s%.1f m".format(java.util.Locale.US, if (d > 0) "+" else "", d), 0, sim.waveX, sim.waveH + 1.6f, 0f, if (d > 0) 0.5f else 1f, if (d > 0) 1f else 0.5f, if (d > 0) 0.9f else 0.5f, 0.9f, 1.15f) } }
            Ev.THROW -> { val t = e.thing!!; if (t.kind == Thing.Kind.TOWER) { a?.play("throw", 0.75f, -t.need * 0.6f + 2f, 0.3f); pop("+${(10 + (t.need * 8).toInt()) * sim.multiplier}", 0, t.x, t.y + t.h + 1f, 0f, 0.5f, 0.95f, 1f, 0.8f); platform_buzz(12, 0.4f) } else if (e.z < 20f && t.h > 3f) a?.play("throw", 0.16f, 5f, 0.4f) }
            Ev.SMASH -> { a?.play("smash", 0.75f, ((sim.smashed % 5) - 2).toFloat()); pop("SMASH", 1, e.x, e.y + 2f, 0f, 1f, 0.75f, 0.4f, 0.7f); platform_buzz(22, 0.7f) }
            Ev.LAND -> if (abs(e.x - sim.x) < 40f && e.k > 2.5f) a?.play("land", (0.5f - abs(e.x - sim.x) * 0.01f) * (if (e.z > 15f) 0.35f else 0.8f), 4f - e.k * 0.6f, ((e.x - sim.x) / 30f).coerceIn(-0.8f, 0.8f))
            Ev.SWARM -> a?.play("bug", 0.16f, e.thing!!.seed * 9f, 0.3f)
            Ev.KILL -> { a?.play("kill", 0.85f); pop("MINE DOWN +${100 * sim.multiplier}", 1, e.x, e.y + 2f, 0f, 1f, 0.6f, 0.5f, 1.0f); platform_buzz(40, 0.9f) }
            Ev.BOUNCE -> { a?.play("bounce", 0.7f); if (sim.slams > 0) pop("NO SLAM", 1, e.x, e.y + 3f, 0f, 1f, 0.5f, 0.5f, 0.9f); platform_buzz(10, 0.4f) }
            Ev.NEAR -> { a?.play("near", 0.6f); pop("OVER IT", 0, e.x, e.y + 2f, 0f, 0.6f, 1f, 1f, 0.7f) }
            Ev.NOVA_READY -> { a?.play("ready", 0.55f); if (save.told and 4 == 0) { save.told = save.told or 4; tell("Four perfect in a row. Your next perfect is huge!", 2.6f) } }
            Ev.DIE -> { a?.play("death", 1f); a?.play("slam", 0.7f, -5f); platform_buzz(140, 1f) }
            Ev.REGION -> {}
        }
    }

    // ---------------------------------------------------------------- screens

    private fun num(v: Long) = String.format(java.util.Locale.US, "%,d", v)
    private fun screens(dt: Float) {
        val u = ui.u
        when (mode) {
            Mode.TITLE -> title(); Mode.PLAY -> hud(dt); Mode.RESULT -> result()
            Mode.PAUSE -> {
                ui.center("PAUSED", ui.huge, ui.h * 0.72f); val bw = 640f * u; val x = (ui.w - bw) / 2
                if (ui.primary("RESUME", x, ui.h * 0.52f, bw, 150f * u, 0.5f + 0.5f * sin(clock * 3f))) go(Mode.PLAY)
                if (ui.secondary("Start over", x, ui.h * 0.52f - 170f * u, bw, 120f * u)) begin()
                if (ui.secondary("Settings", x, ui.h * 0.52f - 310f * u, bw, 120f * u)) { from = Mode.PAUSE; go(Mode.SETTINGS) }
                if (ui.secondary("Main menu", x, ui.h * 0.52f - 450f * u, bw, 120f * u)) menu()
            }
            Mode.SETTINGS -> settings()
        }
        if (save.fps) ui.text("${guard.fps.toInt()} fps  worst ${guard.worst.toInt()} ms  ${(guard.scale * 100).toInt()}% sharp", ui.small, 0f, ui.bottom + 20f * u, ui.w, Align.center, 0.7f, 0.9f, 0.8f, 0.9f, 0.8f)
    }

    private fun title() {
        val u = ui.u; val b = 0.5f + 0.5f * sin(clock * 3.2f); val k = min(1f, (ui.w - 90f * u) / (ui.width("GROUNDWAVE", ui.title) + 1f))
        ui.center("GROUNDWAVE", ui.title, ui.h * 0.80f, 1f, 0.95f, 0.9f, 1f, k)
        ui.center("Slam the ground. Ride the wave.", ui.small, ui.h * 0.80f - 175f * u * k, 0.92f, 0.86f, 1f, 1f, 1.15f)
        val bw = 700f * u; if (ui.primary("TAP TO DROP", (ui.w - bw) / 2, ui.h * 0.17f, bw, 160f * u, b)) begin()
        if (save.best > 0) ui.center("BEST  ${num(save.best)}", ui.mid, ui.h * 0.17f - 60f * u, 1f, 0.85f, 0.5f)
        val d = 116f * u; if (ui.round(ui.w - d - 40f * u, ui.top - d, d, 1)) { from = Mode.TITLE; go(Mode.SETTINGS) }
    }

    private fun hud(dt: Float) {
        val u = ui.u; val d = 104f * u
        // the newest word keeps its place, older ones step up out of its way, and all of them stay off the line of help
        taken = 0; if (save.learned < Save.LESSON || sayFor > 0f) take(0f, ui.h * 0.67f - 60f * u, ui.w, 190f * u)
        for (i in pops.indices.reversed()) {
            val p = pops[i]; renderer.spot(p.x, p.y, p.z, at); if (at.z > 1f) continue; val q = p.age / p.life; val a = min(1f, (1f - q) * 3f); val f: BitmapFont = when (p.f) { 0 -> ui.mid; 1 -> ui.mid; 2 -> ui.big; else -> ui.huge }
            val plain = ui.width(p.text, f); val s = min(p.size * (1f + 0.55f * exp(-p.age * 18f)), (ui.w - (if (p.f == 3) 48f else 254f) * u) / plain); val w = plain * s; val left = 230f * u; val x = if (p.f == 3) (ui.w - w) / 2 else (at.x * ui.w - w / 2).coerceIn(left, max(left, ui.w - w - 24f * u))
            var y = if (p.f == 3) ui.h * 0.83f else (at.y * ui.h + 60f * u * q).coerceIn(ui.h * 0.2f, ui.h * 0.80f); val tall = f.capHeight * p.size + 22f * u
            for (n in 0 until 8) { val k = (0 until taken).firstOrNull { x < spots[it * 4] + spots[it * 4 + 2] && x + w > spots[it * 4] && y - tall < spots[it * 4 + 1] + spots[it * 4 + 3] && y > spots[it * 4 + 1] } ?: break; y = spots[k * 4 + 1] + spots[k * 4 + 3] + tall }
            take(x, y - tall, w, tall); ui.text(p.text, f, x, y, w, Align.left, p.r, p.g, p.b, a, s)
        }
        ui.center(num(shownScore.toLong()), ui.huge, ui.top - 6f * u)
        if (sim.multiplier > 1) ui.center("×${sim.multiplier}", ui.big, ui.top - 112f * u, 1f, 0.84f, 0.35f)
        // four lamps: perfect slams in a row, then the big one
        val n = Tuning.STREAK; val g = 46f * u; if (sim.perfects > 0) for (i in 0 until n) { val on = i < sim.perfects; val s = (if (on) 26f else 18f) * u; ui.panel(ui.w / 2 + (i - (n - 1) / 2f) * g - s / 2, ui.top - 196f * u - s / 2, s, s, s, if (on) 0.5f else 0.1f, if (on) 0.95f else 0.1f, if (on) 1f else 0.2f, 1f, 0.6f, 0.95f, 1f, 0.9f, 2f * u, if (on) 14f * u else 0f) }
        if (sim.novaReady) ui.center("NEXT PERFECT IS HUGE", ui.small, ui.top - 222f * u, 0.6f, 0.97f, 1f, 0.75f + 0.25f * sin(clock * 9f), 0.95f)
        gauge()
        if (!sim.dead && ui.round(ui.w - d - 32f * u, ui.top - d, d, 0)) hold()
        words(dt)
    }

    private val spots = FloatArray(12 * 4); private var taken = 0
    private fun take(x: Float, y: Float, w: Float, h: Float) { if (taken >= 12) return; val k = taken++ * 4; spots[k] = x; spots[k + 1] = y; spots[k + 2] = w; spots[k + 3] = h }

    /** The wave against what the next tower asks for: the one number that decides whether you live. */
    private fun gauge() {
        val u = ui.u; val gh = min(560f * u, ui.h * 0.28f); val gw = 26f * u; val x = 40f * u; val y = ui.h * 0.50f; val most = 10f
        val next = sim.things.filter { it.kind == Thing.Kind.TOWER && it.state == Thing.State.STAND && it.x > sim.x }.minByOrNull { it.x }
        val ok = next == null || fx.enough(sim, next); val k = (sim.waveH / most).coerceIn(0f, 1f)
        ui.panel(x, y, gw, gh, gw, 0.03f, 0.02f, 0.08f, 0.72f, 1f, 1f, 1f, 0.35f, 2f * u)
        if (k > 0.02f) ui.panel(x, y, gw, max(gw, gh * k), gw, if (ok) 0.25f else 1f, if (ok) 0.85f else 0.25f, if (ok) 1f else 0.20f, 1f, if (ok) 0.3f else 1f, if (ok) 0.9f else 0.3f, if (ok) 1f else 0.2f, 1f, 0f, 12f * u, 0.6f)
        if (next != null && next.x - sim.x < 75f) { val ny = y + gh * (next.need / most).coerceIn(0f, 1f); ui.panel(x - 12f * u, ny - 5f * u, gw + 24f * u, 10f * u, 6f * u, if (ok) 0.6f else 1f, if (ok) 1f else 0.35f, if (ok) 1f else 0.30f, 1f, 1f, 1f, 1f, 0f, 0f, 0f); ui.text("tower", ui.small, x + gw + 22f * u, ny + 12f * u, 300f * u, Align.left, if (ok) 0.6f else 1f, if (ok) 1f else 0.5f, if (ok) 1f else 0.45f, 1f, 0.78f) }
        ui.text("%.1f m".format(java.util.Locale.US, sim.waveH), ui.mid, x - 6f * u, y - 18f * u, 300f * u, Align.left, 1f, 1f, 1f, 0.95f); ui.text("your wave", ui.small, x - 6f * u, y - 62f * u, 300f * u, Align.left, 0.8f, 0.8f, 0.95f, 0.9f, 0.78f)
    }

    /** One line of help at a time, only while it is news. */
    private fun words(dt: Float) {
        val u = ui.u; val y = ui.h * 0.67f; if (sim.dead) return
        val lesson = save.learned < Save.LESSON
        if (lesson && sim.slams > 0 && sim.hasWave && sim.mode == Sim.Mode.FALL) {
            val now = abs(sim.aim) < Tuning.PERFECT * 1.15f
            if (now) { ui.center("TAP!", ui.title, y + 60f * u, 1f, 0.86f, 0.35f, 1f, 1f + 0.06f * sin(clock * 22f)) }
            else if (sim.aim < 0f) { ui.center("Wait for the ring", ui.big, y + 50f * u); ui.center("to reach the gold", ui.big, y - 16f * u, 1f, 0.84f, 0.35f) }
            else ui.center("Too late, tap now", ui.big, y + 20f * u, 1f, 0.6f, 0.5f)
            return
        }
        if (sayFor <= 0f && !lesson) {
            val t = sim.things.firstOrNull { it.state == Thing.State.STAND && it.x - sim.x in 6f..42f && (it.kind == Thing.Kind.TOWER && save.told and 1 == 0 && !fx.enough(sim, it) && sim.waveX < it.x || it.kind == Thing.Kind.EYE && save.told and 2 == 0) }
            if (t != null) { if (t.kind == Thing.Kind.TOWER) { save.told = save.told or 1; tell("Red tower: your wave must reach its line", 3.2f, true) } else { save.told = save.told or 2; tell("Mine: slam through it, never just touch it", 3.2f, true) } }
        }
        if (sayFor > 0f) { val a = min(1f, sayFor * 3f); val bw = ui.w - 120f * u; val k = min(1f, (bw - 60f * u) / (ui.width(say, ui.mid) + 1f)); ui.panel(60f * u, y - 40f * u, bw, 104f * u, 52f * u, 0.04f, 0.02f, 0.09f, 0.82f * a, if (sayRed) 1f else 0.5f, if (sayRed) 0.35f else 0.9f, if (sayRed) 0.3f else 1f, 0.9f * a, 3f * u); ui.text(say, ui.mid, 60f * u, y + 12f * u + ui.mid.capHeight * k / 2, bw, Align.center, 1f, 1f, 1f, a, k) }
        val r = Looks.at(sim.distance); if (r != region) { region = r; bigName = 2.4f; audio?.play("region", 0.6f) }
        if (bigName > 0f) { bigName -= dt; ui.center(Looks.all[r % Looks.all.size].name, ui.big, ui.h * 0.78f, 1f, 1f, 1f, min(1f, min(bigName * 2f, (2.4f - bigName) * 4f)), 1.1f) }
    }
    private var bigName = 0f

    private fun result() {
        val u = ui.u; val a = min(1f, since * 4f); val death = sim.death ?: return; val need = sim.killer?.need ?: 0f
        val why = when (death) {
            Death.TOWER -> if (sim.lastWave < 0.4f) (if (sim.slams > 1) "Your wave had died out. Keep feeding it." else "There was no wave yet. Tap to slam and make one.") else "It needed a %.1f m wave. Yours reached %.1f m.".format(java.util.Locale.US, need, min(sim.lastWave, need - 0.1f))
            Death.EYE -> "Slam through mines, or stay clear of them."
            Death.BUG -> "They only catch you when no wave is ahead."
        }
        ui.center(death.word, ui.big, ui.h * 0.83f, 1f, 0.45f, 0.38f, a, min(1f, (ui.w - 80f * u) / (ui.width(death.word, ui.big) + 1f)))
        ui.center(why, ui.small, ui.h * 0.83f - 84f * u, 0.95f, 0.92f, 1f, a, min(1.1f, (ui.w - 70f * u) / (ui.width(why, ui.small) + 1f)))
        ui.center(num(shownScore.toLong()), ui.title, ui.h * 0.68f, 1f, 1f, 1f, a, 1.05f)
        if (newBest) ui.center("NEW BEST", ui.big, ui.h * 0.68f - 170f * u, 1f, 0.84f, 0.35f, a, 1f + 0.05f * sin(clock * 8f)) else ui.center("BEST ${num(save.best)}", ui.mid, ui.h * 0.68f - 170f * u, 0.85f, 0.82f, 1f, a)
        val rows = listOf("Distance" to "${sim.distance.toInt()} m", "Tallest wave" to "%.1f m".format(java.util.Locale.US, sim.tallest), "Perfect slams" to "${sim.perfectSlams} of ${sim.slams}", "Thrown" to "${sim.thrown}")
        val bw = 760f * u; val x = (ui.w - bw) / 2; var y = ui.h * 0.68f - 290f * u
        ui.panel(x, y - 262f * u, bw, 290f * u, 40f * u, 0.05f, 0.03f, 0.11f, 0.80f * a, 1f, 1f, 1f, 0.22f * a, 2f * u)
        for ((l, r) in rows) { ui.text(l, ui.small, x + 44f * u, y, bw, Align.left, 0.82f, 0.80f, 0.96f, a, 1.05f); ui.text(r, ui.mid, x, y + 3f * u, bw - 44f * u, Align.right, 1f, 1f, 1f, a); y -= 64f * u }
        val by = ui.h * 0.17f
        if (ui.primary("AGAIN", x, by, bw, 160f * u, 0.5f + 0.5f * sin(clock * 3.5f)) && since > 0.45f) begin()
        val half = (bw - 24f * u) / 2; if (ui.secondary("Main menu", x, by - 130f * u, half, 104f * u, ui.small)) menu(); if (ui.secondary("Settings", x + half + 24f * u, by - 130f * u, half, 104f * u, ui.small)) { from = Mode.RESULT; go(Mode.SETTINGS) }
    }

    private fun settings() {
        val u = ui.u; val bw = min(900f * u, ui.w - 80f * u); val x = (ui.w - bw) / 2; val h = 122f * u; var y = ui.top - 260f * u
        ui.center("SETTINGS", ui.huge, ui.top - 40f * u, 1f, 1f, 1f, 1f, 0.85f)
        fun row(t: String, n: String, on: Boolean, f: (Boolean) -> Unit) { if (ui.toggle(t, n, on, x, y - h + 60f * u, bw, h)) { f(!on); save.flush() }; y -= h + 16f * u }
        row("Music", "", save.music) { save.music = it; audio?.musicOn = it }
        row("Sounds", "", save.sound) { save.sound = it; audio?.soundOn = it }
        row("Vibration", "", save.buzz) { save.buzz = it; if (it) platform.buzz(30, 1f) }
        row("Screen shake", "", save.shake) { save.shake = it; fx.shakeOn = it }
        row("Show frame rate", "for testing", save.fps) { save.fps = it }
        y -= 10f * u
        if (ui.secondary(if (save.learned < Save.LESSON) "The lesson runs next time" else "Teach me again", x, y - 60f * u, bw, 110f * u, ui.small)) { save.learned = 0; save.told = 0; save.flush() }
        if (ui.secondary(if (copied > 0f) "Copied. Paste it to Claude" else "Copy test report", x, y - 190f * u, bw, 110f * u, ui.small)) { platform.copy(report()); copied = 3f }
        // right under the list and not at the foot of the screen: there Android lays its own bubble over it after a copy
        if (ui.primary("DONE", x, max(ui.bottom + 20f * u, y - 390f * u), bw, 140f * u)) go(from)
        ui.center("Groundwave ${platform.versionName}", ui.small, ui.bottom + 20f * u, 0.6f, 0.6f, 0.8f, 1f, 0.8f)
    }
    /** For tests: the middle of the button whose name starts with [word]. */
    fun button(word: String) = ui.find(word)
}
