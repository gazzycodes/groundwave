package com.uruj.groundwave.android

import android.content.ClipData
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.hardware.display.DisplayManager
import android.media.AudioTrack
import android.opengl.EGL14
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import android.view.Surface
import android.view.SurfaceView
import android.view.WindowManager
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration
import com.uruj.groundwave.BuildConfig
import com.uruj.groundwave.PcmOut
import com.uruj.groundwave.Platform
import com.uruj.groundwave.Groundwave
import com.uruj.groundwave.sim.Bot

class MainActivity : AndroidApplication(), Platform {
    private var vibrator: Vibrator? = null
    private var view: SurfaceView? = null
    @Volatile private var hz = 60f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Crash.install(this)
        Crash.step(this, "window")
        volumeControlStream = AudioManager.STREAM_MUSIC
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        }
        vibrator = if (Build.VERSION.SDK_INT >= 31) (getSystemService(VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
                   else @Suppress("DEPRECATION") (getSystemService(VIBRATOR_SERVICE) as Vibrator)
        val config = AndroidApplicationConfiguration().apply {
            useGL30 = true
            useImmersiveMode = true
            useAccelerometer = false; useCompass = false; useGyroscope = false
            disableAudio = true              // the game brings its own mixer
            r = 8; g = 8; b = 8; a = 0; depth = 0; stencil = 0; numSamples = 0
        }
        val game = if (BuildConfig.DEBUG && intent.getBooleanExtra("scenes", false)) Scenes(this) else Groundwave(this)
        view = initializeForView(game, config) as? SurfaceView
        setContentView(view)
        hz = currentHz()
        // Android changes the screen's pace by itself, for heat or battery. The game must know, or it takes a slower screen for a slow phone
        (getSystemService(DISPLAY_SERVICE) as DisplayManager).registerDisplayListener(paces, Handler(Looper.getMainLooper()))
    }
    private val paces = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(id: Int) {}
        override fun onDisplayRemoved(id: Int) {}
        override fun onDisplayChanged(id: Int) { hz = currentHz() }
    }
    override fun onDestroy() { (getSystemService(DISPLAY_SERVICE) as DisplayManager).unregisterDisplayListener(paces); super.onDestroy() }

    /** Debug builds only: walks through every screen and plays by itself, so an emulator can show real play. It says what it shows, and the script takes the pictures. */
    private class Scenes(p: Platform) : Groundwave(p) {
        private fun log(s: String) = Log.i("Groundwave", "GW scene $s")
        private fun press(word: String) { val b = button(word); if (b == null) { log("NO BUTTON $word"); return }; val p = com.badlogic.gdx.Gdx.input.inputProcessor; val y = com.badlogic.gdx.Gdx.graphics.height - b.second.toInt(); p.touchDown(b.first.toInt(), y, 0, 0); p.touchUp(b.first.toInt(), y, 0, 0) }
        private fun wait(name: String, secs: Float) = sequence { var t = 0f; var said = false; while (t < secs) { t += com.badlogic.gdx.Gdx.graphics.deltaTime.coerceAtMost(0.5f); if (!said && t > 0.4f) { said = true; log(name) }; yield(Unit) } }
        private fun until(limit: Float, done: () -> Boolean) = sequence { var t = 0f; while (t < limit && !done()) { t += com.badlogic.gdx.Gdx.graphics.deltaTime.coerceAtMost(0.5f); yield(Unit) } }
        private val script = sequence {
            yieldAll(wait("title", 3f)); press("settings"); yieldAll(wait("settings", 3f)); if (mode != Mode.SETTINGS) log("WRONG SCREEN settings"); press("DONE"); yieldAll(wait("back", 1f))
            press("PLAY"); useBot(Bot(3, 0.012f)); yieldAll(wait("lesson", 6f)); if (mode != Mode.PLAY) log("WRONG SCREEN play"); press("pause"); yieldAll(wait("paused", 3f)); if (mode != Mode.PAUSE) log("WRONG SCREEN pause"); press("RESUME"); yieldAll(wait("playing", 9f)); yieldAll(until(40f) { sim.big || mode == Mode.RESULT }); yieldAll(wait("sky_full", 1f)); yieldAll(until(12f) { !sim.big || sim.boss?.let { sim.gap(it) < 14f } ?: true }); yieldAll(wait("boss", 1.5f)); yieldAll(wait("city_two", 4f))
            for (k in 1..3) { if (mode == Mode.RESULT) { useBot(null); yieldAll(wait("result_$k", 3f)); press("AGAIN"); useBot(Bot(3L + k, 0.012f)) }; yieldAll(wait("later_$k", 6f)) }
            for (w in listOf("reef", "fever")) { save.thrown = 9999; visit(w); begin(); useBot(Bot(8L, 0.012f)); yieldAll(wait(w, 8f)); yieldAll(wait("${w}_later", 7f)) }
            useBot(null); yieldAll(until(60f) { mode == Mode.RESULT }); yieldAll(wait("result", 4f)); if (mode != Mode.RESULT) log("WRONG SCREEN result"); press("Worlds"); yieldAll(wait("title_best", 3f)); if (mode != Mode.TITLE) log("WRONG SCREEN menu")
            log("all done"); while (true) { if (mode == Mode.TITLE || mode == Mode.RESULT) { yieldAll(wait("again", 2f)); begin(); useBot(Bot(System.nanoTime(), 0.03f)) }; yield(Unit) }
        }.iterator()
        override fun render() { super.render(); com.badlogic.gdx.Gdx.graphics.isContinuousRendering = true; if (script.hasNext()) script.next() }
    }

    private fun currentHz(): Float {
        val d = if (Build.VERSION.SDK_INT >= 30) display else @Suppress("DEPRECATION") windowManager.defaultDisplay
        return d?.refreshRate ?: 60f
    }

    override fun wantFps(fps: Int) = runOnUiThread {
        try {
            val d = (if (Build.VERSION.SDK_INT >= 30) display else @Suppress("DEPRECATION") windowManager.defaultDisplay) ?: return@runOnUiThread
            val now = d.mode
            val modes = d.supportedModes.filter { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight }
            // 120 is as fast as the picture needs to be; past that only heat grows
            val pick = if (fps == 0) (modes.filter { it.refreshRate <= 121f }.maxByOrNull { it.refreshRate } ?: now)
                       else modes.filter { it.refreshRate >= fps - 1f }.minByOrNull { it.refreshRate } ?: now
            window.attributes = window.attributes.apply { preferredDisplayModeId = pick.modeId }
            if (Build.VERSION.SDK_INT >= 30) view?.holder?.surface?.takeIf { it.isValid }?.setFrameRate(pick.refreshRate, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT)
            view?.postDelayed({ hz = currentHz() }, 700)
        } catch (e: Exception) { Log.w("Groundwave", "display mode: $e") }
    }

    override val refresh get() = hz
    override fun step(s: String) = if (s.isEmpty()) { Crash.opened(this); Log.i("Groundwave", "GW open and drawing"); Unit } else Crash.step(this, s)
    override val versionName: String get() = BuildConfig.VERSION_NAME
    override fun graphicsId() = EGL14.eglGetCurrentContext().nativeHandle

    override fun buzz(millis: Int, strength: Float) {
        val v = vibrator ?: return
        try {
            val a: Int = if (v.hasAmplitudeControl()) (strength * 255).toInt().coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE
            if (a == VibrationEffect.DEFAULT_AMPLITUDE && strength < 0.5f) return     // a weak motor can't whisper, so stay quiet
            v.vibrate(VibrationEffect.createOneShot(millis.toLong(), a))
        } catch (e: Exception) { Log.w("Groundwave", "vibration: $e") }
    }

    override fun stayLit(on: Boolean) = runOnUiThread { if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    override val device: String get() = "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (${Build.VERSION.SDK_INT}), ${Build.SUPPORTED_ABIS.firstOrNull()}"
    private val power by lazy { getSystemService(POWER_SERVICE) as PowerManager }
    override val heat: Int get() = try { if (Build.VERSION.SDK_INT >= 29) power.currentThermalStatus else -1 } catch (_: Exception) { -1 }

    override fun copy(text: String) = runOnUiThread { (getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(ClipData.newPlainText("Groundwave test report", text)) }

    override fun openAudio(): PcmOut? = try {
        val am = getSystemService(AUDIO_SERVICE) as AudioManager
        val best = am.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull() ?: 48000
        val min = AudioTrack.getMinBufferSize(best, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        val t = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(best).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(maxOf(min, 384 * 4 * 3)).build()
        t.play()
        object : PcmOut {
            override val rate = best
            override fun write(stereo: ShortArray, samples: Int) { if (t.write(stereo, 0, samples) < 0) Thread.sleep(8) }
            override fun pause() { t.pause(); t.flush() }
            override fun resume() { t.play() }
            override fun close() { try { t.stop() } catch (_: Exception) {}; t.release() }
        }
    } catch (e: Exception) { Log.e("Groundwave", "no sound", e); null }
}
