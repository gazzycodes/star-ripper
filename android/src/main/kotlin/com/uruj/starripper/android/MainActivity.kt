package com.uruj.starripper.android

import android.content.ClipData
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.hardware.display.DisplayManager
import android.media.AudioTrack
import android.opengl.EGL14
import android.opengl.GLSurfaceView
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import android.view.Surface
import android.view.SurfaceView
import android.view.WindowManager
import android.widget.Toast
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration
import com.badlogic.gdx.files.FileHandle
import com.uruj.starripper.BuildConfig
import com.uruj.starripper.PcmOut
import com.uruj.starripper.Platform
import com.uruj.starripper.StarRipper
import com.uruj.starripper.sim.Bot
import com.uruj.starripper.sim.Ev
import com.uruj.starripper.sim.Power
import com.uruj.starripper.sim.Thumb

class MainActivity : AndroidApplication(), Platform {
    private companion object { const val KEEP = 41 }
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
        val lose = if (BuildConfig.DEBUG) intent.getStringExtra("lose") else null
        val game = if (lose != null) Loser(this, lose == "blink") else if (BuildConfig.DEBUG && intent.getBooleanExtra("scenes", false)) Scenes(this) else if (BuildConfig.DEBUG && intent.getBooleanExtra("autoplay", false)) AutoPlay(this, intent.getIntExtra("depth", 0)) else StarRipper(this)
        view = initializeForView(game, config) as? SurfaceView
        if (lose == "all") (view as? GLSurfaceView)?.preserveEGLContextOnPause = false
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
    override fun onDestroy() { (getSystemService(DISPLAY_SERVICE) as DisplayManager).unregisterDisplayListener(paces); aside.quitSafely(); super.onDestroy() }
    override fun onResume() { super.onResume(); later.removeCallbacks(feel); later.post(feel) }
    override fun onPause() { later.removeCallbacks(feel); super.onPause() }

    /** Debug builds only: plays by itself so an emulator can show real play. */
    private class AutoPlay(p: Platform, private val depth: Int) : StarRipper(p) {
        private var next = 0f
        override fun render() {
            super.render()
            next += com.badlogic.gdx.Gdx.graphics.deltaTime
            if (next > 3f && (mode == Mode.TITLE || mode == Mode.RESULT && next > 12f)) { next = 0f; begin(depth); useBot(Bot(7, 0.8f)) }
        }
    }

    /** Debug builds only: visits every galaxy's giant, its gifts, both ways on and the tutorial, skipping the flying in between. */
    private class Scenes(p: Platform) : StarRipper(p) {
        private fun log(s: String) = Log.i("StarRipper", "SR scene $s")
        private fun wait(name: String, secs: Float) = sequence { drawing = true; var t = -0.3f; while (t < secs) { t += com.badlogic.gdx.Gdx.graphics.deltaTime.coerceAtMost(0.5f); if (mode == Mode.PLAY && tutor == null && sim.mass < 70f && !sim.dead) sim.mass = 70f; if (t >= 0f && t - 0.5f < 0f && !said) { said = true; log(name) }; yield(Unit) }; said = false }
        private var said = false
        private fun until(limit: Float, done: () -> Boolean) = sequence { drawing = false; var t = 0f; while (t < limit && !done()) { repeat(30) { if (!done()) { t += 1 / 60f; if (sim.mass < 70f) sim.mass = 70f; frame(1 / 60f) } }; yield(Unit) }; drawing = true }
        private fun press(word: String) {
            repeat(3) { frame(1 / 60f) }; var n = 0; while (button(word) == null && n++ < 200) frame(1 / 60f); val b = button(word); if (b == null) { log("NO BUTTON $word"); return }; val p = com.badlogic.gdx.Gdx.input.inputProcessor; val y = com.badlogic.gdx.Gdx.graphics.height - b.second.toInt()
            p.touchDown(b.first.toInt(), y, 0, 0); repeat(2) { frame(1 / 60f) }; p.touchUp(b.first.toInt(), y, 0, 0); repeat(2) { frame(1 / 60f) }
        }
        private val script = sequence {
            save.hints = false; yieldAll(wait("title", 3f))
            for (d in 0..6) for (go in 0..7) {
                begin(d); while (sim.offer != null) sim.choose(0); sim.events.clear(); repeat(3) { sim.powers += Power.SPARE }
                useBot(Bot(7L + d + go * 31, Thumb.SHARP).also { it.waits = true }); var layer = false; var gift = false
                watch = { e -> if (e.type == Ev.GIANT_LAYER) layer = true; if (e.type == Ev.OFFER || e.type == Ev.FINISH) { gift = true; useBot(null) } }
                yieldAll(until(300f) { layer || gift || mode != Mode.PLAY }); if (layer && !gift) yieldAll(wait("giant_${d + 1}", 5f))
                yieldAll(until(300f) { gift || mode != Mode.PLAY }); useBot(null)
                if (sim.finale) { yieldAll(wait("finale", 6f)); press("FLY ON"); yieldAll(wait("after_finale", 1f)) }
                if (sim.offer == null) { log("again_${d + 1}"); continue }
                yieldAll(wait("gift_${d + 1}", 4f)); while (sim.offer != null) sim.choose(0)
                yieldAll(wait("ways_${d + 1}", 4f)); sim.take(d % 2); useBot(Bot(3L + d, Thumb.SHARP)); yieldAll(wait("galaxy_${d + 2}", 6f)); break
            }
            watch = null; if (!ledger.hardOpen) log("NO FINISH WRITTEN")
            // the hunter, aiming
            begin(0); useBot(Bot(5, Thumb.SHARP)); sim.heat = 3f; yieldAll(until(60f) { sim.pack.all.any { it.mood == com.uruj.starripper.sim.Hunter.Mood.AIM } }); yieldAll(wait("hunter", 3f))
            for (w in com.uruj.starripper.sim.Wonder.values()) { sim.rare.stop(); sim.rare.begin(w); yieldAll(wait("rare_${w.name.lowercase()}", 3f)) }
            sim.heat = 9.5f; yieldAll(wait("danger_9", 6f)); useBot(null)
            // the way a finger goes: menu, map, a later start, hard mode
            menu(); yieldAll(wait("title_again", 2f)); press("Journey map"); yieldAll(wait("map", 3f)); press("Hard mode"); press("galaxy 4"); yieldAll(wait("map_hard", 3f)); press("START HERE"); yieldAll(wait("start_later", 3f))
            if (sim.depth != 3 || !sim.setup.hard || sim.offer == null) log("WRONG START")
            while (sim.offer != null) sim.choose(0); useBot(Bot(6, Thumb.SHARP)); yieldAll(wait("hard", 6f)); useBot(null); save.hard = false
            // behind the map: three skies nobody has seen, started through the gate, and the page with every record
            for (k in 1..3) { menu(); yieldAll(wait("title_gate", 1f)); press("Journey map"); press("behind the map"); if (k == 1) yieldAll(wait("map_behind", 3f)); press("START HERE"); yieldAll(wait("gate", 1f)); if (sim.depth != 6) log("WRONG START"); while (sim.offer != null) sim.choose(0)
                useBot(Bot(10L + k, Thumb.SHARP)); yieldAll(wait("behind_$k", 6f)); if (k == 1 && mode == Mode.PLAY) { sim.mass = 60f; sim.ripped = 99; yieldAll(until(60f) { sim.giant?.let { it.shown > 2f } == true || mode != Mode.PLAY }); yieldAll(wait("behind_giant", 5f)) }; useBot(null) }
            // the serpent close behind, which only draws with its own shader
            var coil = false; for (k in 0 until 6) { begin(3); while (sim.offer != null) sim.choose(0); useBot(Bot(5L + k, Thumb.KEEN)); yieldAll(until(45f) { sim.dead || sim.trail.it.let { it != null && it.age > 1.5f && it.lag < 1.2f } }); if (sim.trail.it != null && !sim.dead) { coil = true; break } }
            if (!coil) log("NO SERPENT"); yieldAll(wait("serpent", 2f)); useBot(null)
            menu(); yieldAll(wait("title_week", 1f)); press("Missions"); yieldAll(wait("missions", 2f)); press("DONE")
            menu(); yieldAll(wait("title_records", 1f)); press("Records"); yieldAll(wait("records", 3f)); press("DONE")
            begin(0); yieldAll(wait("start", 4f)); if (sim.time > 0.5f || sim.score > 0) log("NO WAITING START"); menu()
            learn(); useBot(Bot(4, Thumb.LATE)); yieldAll(wait("tutorial", 8f)); yieldAll(until(200f) { tutor?.done != false }); yieldAll(wait("tutorial_end", 5f)); useBot(null)
            // practice from the guide, a first meeting, and the last moment again
            menu(); yieldAll(wait("title_third", 1f)); press("Guide"); yieldAll(wait("guide_try", 2f)); press("try ARMORED"); if (tutor?.entry != 1) log("WRONG PRACTICE"); useBot(Bot(5, Thumb.AVERAGE)); yieldAll(wait("practice", 5f)); useBot(null); press("Leave"); press("DONE")
            save.hints = true; save.met = 0L; save.vet = false; begin(0); useBot(Bot(12, Thumb.SHARP)); drawing = false; var g = 0; while (save.met == 0L && g++ < 400) { repeat(30) { if (save.met == 0L) frame(1 / 60f) }; yield(Unit) }; if (save.met == 0L) log("NO MEETING"); drawing = true; yieldAll(wait("meeting", 2f)); save.hints = false
            begin(0); useBot(Bot(3, Thumb.HOLDER)); drawing = false; yieldAll(sequence { while (mode != Mode.RESULT && mode != Mode.REPLAY) { repeat(30) { if (mode != Mode.RESULT && mode != Mode.REPLAY) frame(1 / 60f) }; yield(Unit) } }); if (mode != Mode.REPLAY) log("NO REPLAY"); yieldAll(wait("replay", 1.2f)); if (mode == Mode.REPLAY) press("Skip")
            drawing = false; yieldAll(sequence { while (mode != Mode.RESULT) { repeat(30) { if (mode != Mode.RESULT) frame(1 / 60f) }; yield(Unit) } }); yieldAll(wait("result", 8f)); log("all done")
        }.iterator()
        override fun render() { super.render(); com.badlogic.gdx.Gdx.graphics.isContinuousRendering = true; if (script.hasNext()) script.next() }      // a still page draws nothing until a finger comes, and no finger comes here
    }

    /**
     * Debug builds only: what a real phone may do in the dark and an emulator never does by itself. With [blink] the first pictures after every return
     * have no graphics to draw with, though Android says that they are there. It also writes down where the game was before and after the screen went dark.
     */
    private class Loser(val p: MainActivity, private val blink: Boolean) : StarRipper(p) {
        private var dark = 0; private var back = false; private var was = Mode.TITLE; private var rest = false; private var going = false; private var beat = 0f
        private fun log(s: String) = Log.i("StarRipper", "SR $s")
        private fun state() = if (mode == Mode.TITLE) "mode=$mode page=${pages.page} settings=$settings" else "mode=$mode page=${pages.page} tutorial=${tutor != null} time=${sim.time} score=${sim.score} ripped=${sim.rippedTotal} mass=${sim.mass}"
        override fun create() { super.create(); save.hints = false; save.learned = true; save.runs = 9; save.reached = 3; save.stars = 300; save.num("xp", 400) }
        override fun pause() { super.pause(); log("before ${state()}") }
        override fun resume() { if (blink) { dark = 6; blind { super.resume() } } else super.resume(); back = true }
        private fun blind(what: () -> Unit) {
            val d = EGL14.eglGetCurrentDisplay(); val c = EGL14.eglGetCurrentContext(); val a = EGL14.eglGetCurrentSurface(EGL14.EGL_DRAW); val b = EGL14.eglGetCurrentSurface(EGL14.EGL_READ)
            EGL14.eglMakeCurrent(d, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT); p.pretend = 77L
            try { what() } finally { EGL14.eglMakeCurrent(d, a, b, c); p.pretend = 0L }
        }
        override fun render() {
            if (dark > 0) {
                dark--; blind { super.render() }; if (dark == 0) log("dark is over")
                com.badlogic.gdx.Gdx.graphics.requestRendering(); return
            }
            super.render()
            if (back) { back = false; log("after ${state()}") }
            // an emulator can sit on one picture for a minute after new graphics: the script waits for these beats before it goes on
            val d = com.badlogic.gdx.Gdx.graphics.deltaTime; if (d > 0.8f) beat = 0f else { beat += d; if (beat > 1f) { beat = 0.3f; log("beat") } }
            com.badlogic.gdx.Gdx.graphics.requestRendering()
            if (mode != was) { was = mode; log("now $mode") }
            // a run plays by itself; once it was paused and goes on, a thumb that only holds ends it soon
            if (mode == Mode.PLAY && tutor == null) { if (paused) rest = true else if (sim.time < 0.01f && !going) { going = true; rest = false; useBot(Bot(5, Thumb.KEEN)) } else if (rest) { rest = false; useBot(Bot(3, Thumb.HOLDER)) } } else going = false
        }
    }
    private var pretend = 0L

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
        } catch (e: Exception) { Log.w("StarRipper", "display mode: $e") }
    }

    override val refresh get() = hz
    override fun step(s: String) = if (s.isEmpty()) { Crash.opened(this); Log.i("StarRipper", "SR open and drawing"); Unit } else Crash.step(this, s)
    override val versionName: String get() = BuildConfig.VERSION_NAME
    override fun graphicsId() = if (pretend != 0L) pretend else try { EGL14.eglGetCurrentContext().nativeHandle } catch (_: Throwable) { 0L }

    /** Asking the system for anything can take longer than a frame, so what the game asks for while it plays never waits on the thread that draws. */
    private val aside = HandlerThread("aside").apply { start() }; private val later = Handler(aside.looper)
    private val fine by lazy { vibrator?.hasAmplitudeControl() == true }

    override fun buzz(millis: Int, strength: Float) { later.post { shake(millis, strength) } }
    private fun shake(millis: Int, strength: Float) {
        val v = vibrator ?: return
        try {
            val a: Int = if (fine) (strength * 255).toInt().coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE
            if (a == VibrationEffect.DEFAULT_AMPLITUDE && strength < 0.5f) return     // a weak motor can't whisper, so stay quiet
            v.vibrate(VibrationEffect.createOneShot(millis.toLong(), a))
        } catch (e: Exception) { Log.w("StarRipper", "vibration: $e") }
    }

    override fun share(png: FileHandle, text: String) = runOnUiThread {
        val uri = PaintingProvider.uri(this)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"; putExtra(Intent.EXTRA_STREAM, uri); putExtra(Intent.EXTRA_TEXT, text)
            clipData = ClipData.newRawUri(null, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(send, "Share your painting"))
    }

    override fun stayLit(on: Boolean) = runOnUiThread { if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    override val flightLog get() = BuildConfig.FLIGHT_LOG
    override val device: String get() = "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (${Build.VERSION.SDK_INT}), ${Build.SUPPORTED_ABIS.firstOrNull()}"
    private val power by lazy { getSystemService(POWER_SERVICE) as PowerManager }
    @Volatile override var heat = -1; private set
    private val feel = object : Runnable { override fun run() { heat = try { if (Build.VERSION.SDK_INT >= 29) power.currentThermalStatus else -1 } catch (_: Exception) { -1 }; later.postDelayed(this, 2000) } }

    override fun shareFlights(file: FileHandle) = runOnUiThread {
        val uri = PaintingProvider.uri(this, PaintingProvider.LOG)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"; putExtra(Intent.EXTRA_STREAM, uri); putExtra(Intent.EXTRA_SUBJECT, "Star Ripper flights")
            clipData = ClipData.newRawUri(null, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(send, "Send your flights"))
    }
    /** Android's own file window asks where to put it, so the game needs no permission for your files. */
    override fun keepFlights(file: FileHandle) = runOnUiThread {
        val ask = Intent(Intent.ACTION_CREATE_DOCUMENT).apply { addCategory(Intent.CATEGORY_OPENABLE); type = "text/plain"; putExtra(Intent.EXTRA_TITLE, PaintingProvider.LOG) }
        try { startActivityForResult(ask, KEEP) } catch (e: Exception) { Toast.makeText(this, "This phone has no window for saving files. Use Send flights.", Toast.LENGTH_LONG).show() }
    }
    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        super.onActivityResult(code, result, data)
        val to = data?.data
        if (code != KEEP || result != RESULT_OK || to == null) return
        Thread {
            val good = try { contentResolver.openOutputStream(to, "wt")!!.use { o -> PaintingProvider.file(this, PaintingProvider.LOG).inputStream().use { it.copyTo(o) } }; true } catch (e: Exception) { Log.w("StarRipper", "flights: $e"); false }
            Log.i("StarRipper", "SR flights saved=$good")
            runOnUiThread { Toast.makeText(this, if (good) "Saved" else "Could not save it there", Toast.LENGTH_SHORT).show() }
        }.start()
    }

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
    } catch (e: Exception) { Log.e("StarRipper", "no sound", e); null }
}
