package com.uruj.starripper

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.badlogic.gdx.graphics.PixmapIO
import com.badlogic.gdx.utils.Align
import com.uruj.starripper.audio.AudioEngine
import com.uruj.starripper.gfx.Fx
import com.uruj.starripper.gfx.Painting
import com.uruj.starripper.gfx.Renderer
import com.uruj.starripper.sim.Bot
import com.uruj.starripper.sim.Ev
import com.uruj.starripper.sim.Event
import com.uruj.starripper.sim.Galaxies
import com.uruj.starripper.sim.Kind
import com.uruj.starripper.sim.Sim
import com.uruj.starripper.sim.Tuning
import com.uruj.starripper.ui.Ui
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** The whole game: which screen is up, the clock, and what each moment sounds, feels and reads like. */
open class StarRipper(private val phone: Platform) : ApplicationAdapter() {
    enum class Mode { TITLE, PLAY, DYING, RESULT }

    lateinit var save: Save
    private lateinit var r: Renderer
    private lateinit var ui: Ui
    private lateinit var fx: Fx
    private var painting: Painting? = null
    private var audio: AudioEngine? = null
    lateinit var sim: Sim; private set
    private var bot: Bot? = null
    var mode = Mode.TITLE; private set
    var paused = false; private set
    private var settings = false
    private lateinit var guard: FrameGuard
    /** The test bench turns this off to fast-forward. */
    protected var drawing = true
    protected var watch: ((Event) -> Unit)? = null

    private var acc = 0f
    private var modeTime = 0f
    private var wall = 0f
    private val fingers = HashSet<Int>()
    private var tapped = false
    private var startDepth = 0
    private var shownScore = 0f
    private var draw = 0f
    private var newBest = false
    private var oldBest = 0L
    private var lesson = 0
    private var lessonTime = 0f
    private var buzzWait = 0f
    private var backAsked = false
    private var sharing = false

    private class Floater(val text: String, val x: Float, val y: Float, val big: Boolean, val r: Float, val g: Float, val b: Float) { var t = 0f }
    private val floaters = ArrayList<Floater>()
    private var banner = ""; private var bannerNote = ""; private var bannerTime = 9f; private var bannerLong = 1.6f
    private var chainPop = 0f

    override fun create() {
        save = Save()
        fun ideal() = min(1f, kotlin.math.sqrt(1_650_000f / (Gdx.graphics.backBufferWidth.toFloat() * Gdx.graphics.backBufferHeight)))
        guard = FrameGuard(if (save.sharp in 50..100) save.sharp / 100f else ideal())
        phone.step("shaders on ${Gdx.graphics.glVersion.rendererString}, ${Gdx.graphics.glVersion.majorVersion}.${Gdx.graphics.glVersion.minorVersion}")
        r = Renderer(); ui = Ui(); fx = Fx(r.particles)
        phone.step("sound and title")
        fx.shakeOn = save.shake
        phone.openAudio()?.let { audio = AudioEngine(it).apply { musicOn = save.music; soundOn = save.sound; start() } }
        Gdx.input.setCatchKey(Input.Keys.BACK, true)
        Gdx.input.inputProcessor = Touch()
        contextId = phone.graphicsId()
        toTitle()
        Gdx.app.log("StarRipper", "SR started ${Gdx.graphics.backBufferWidth}x${Gdx.graphics.backBufferHeight} scale=${guard.scale} gl=${Gdx.graphics.glVersion.rendererString}")
    }

    /** The graphics context died while the app was away: build the drawing side again, keep the run. */
    fun rebuildGraphics() {
        val hold = painting != null
        painting = null
        r = Renderer(); ui = Ui()
        val old = fx; fx = Fx(r.particles); fx.shakeOn = save.shake; fx.reset(sim); fx.camX = old.camX; fx.camY = old.camY; fx.hole = old.hole; fx.disk = old.disk
        resize(Gdx.graphics.width, Gdx.graphics.height)
        if (hold && mode == Mode.RESULT) { painting = Painting(r).also { it.build(sim) } }
        Gdx.app.log("StarRipper", "SR graphics rebuilt")
    }

    override fun resize(width: Int, height: Int) {
        val w = Gdx.graphics.backBufferWidth; val h = Gdx.graphics.backBufferHeight
        if (w < 2 || h < 2) return
        // Android calls this on every return to the game; the same size needs nothing new, so coming back is instant
        if (r.outW == w && r.outH == h) { guard.settle(); awake(); return }
        r.resize(w, h, guard.scale)
        ui.resize(w, h, Gdx.graphics.safeInsetTop, Gdx.graphics.safeInsetBottom)
        guard.settle()
        Gdx.graphics.requestRendering()
        Gdx.app.log("StarRipper", "SR picture ${w}x$h light=0x${Integer.toHexString(com.uruj.starripper.gfx.Gl.hdrFormat)} screen=${phone.refresh}Hz")
    }

    private inner class Touch : InputAdapter() {
        private fun fy(y: Int) = Gdx.graphics.backBufferHeight - y.toFloat() * Gdx.graphics.backBufferHeight / Gdx.graphics.height
        private fun fx(x: Int) = x.toFloat() * Gdx.graphics.backBufferWidth / Gdx.graphics.width
        override fun touchDown(x: Int, y: Int, p: Int, b: Int): Boolean {
            Gdx.graphics.requestRendering()
            val a = fx(x); val c = fy(y)
            ui.touchDown(a, c)
            if (mode == Mode.PLAY && !paused && !ui.covers(a, c)) { fingers += p; tapped = true }
            return true
        }
        override fun touchUp(x: Int, y: Int, p: Int, b: Int): Boolean {
            Gdx.graphics.requestRendering()
            if (!fingers.remove(p)) ui.touchUp(fx(x), fy(y))
            return true
        }
        override fun touchCancelled(x: Int, y: Int, p: Int, b: Int): Boolean { fingers.remove(p); ui.downX = -1f; return true }
        override fun keyDown(k: Int): Boolean {
            Gdx.graphics.requestRendering()
            when (k) {
                Input.Keys.BACK, Input.Keys.ESCAPE -> backAsked = true
                Input.Keys.SPACE -> if (mode == Mode.PLAY && !paused) { fingers += 99; tapped = true } else if (mode == Mode.RESULT || mode == Mode.TITLE) begin(startDepth)
            }
            return true
        }
        override fun keyUp(k: Int): Boolean { if (k == Input.Keys.SPACE) fingers.remove(99); return true }
    }

    // ------------------------------------------------------------------ moving between screens

    private fun go(m: Mode) { mode = m; modeTime = 0f; fingers.clear(); tapped = false; acc = 0f; guard.settle(); awake() }
    /** Screens that stand still stop drawing entirely. That is where the battery goes otherwise. */
    private fun awake() { Gdx.graphics.isContinuousRendering = true; Gdx.graphics.requestRendering() }

    private fun toTitle() {
        go(Mode.TITLE); paused = false; settings = false
        demo(); floaters.clear(); bannerTime = 9f
        phone.wantFps(60)
    }
    private fun demo() { val s = System.nanoTime(); sim = Sim(s); bot = Bot(s, 0.85f); fx.reset(sim) }

    fun begin(depth: Int) {
        painting?.dispose(); painting = null
        bot = null
        sim = Sim(System.nanoTime(), depth)
        fx.reset(sim)
        floaters.clear(); bannerTime = 9f
        go(Mode.PLAY); paused = false; settings = false
        lesson = if (save.runs < 2 && save.best < 9000) 0 else 99; lessonTime = 0f
        chainPop = 0f; newBest = false
        phone.wantFps(if (save.saver || guard.capped) 60 else 0)
        audio?.play("tap", 0.5f)
        if (depth > 0) say(name(depth), "")
        Gdx.app.log("StarRipper", "SR run started depth=$depth")
    }

    private fun name(d: Int): String { val lap = d / Galaxies.all.size; return Galaxies.at(d).name + if (lap > 0) " " + (lap + 1) else "" }

    private fun finish() {
        val sc = sim.score.toLong()
        oldBest = save.best; newBest = sc > save.best
        if (newBest) save.best = sc
        save.runs++; save.stars += sim.rippedTotal
        save.bestTime = max(save.bestTime, sim.time.toInt()); save.bestChain = max(save.bestChain, sim.bestChain); save.reached = max(save.reached, sim.depth)
        save.flush()
        painting = Painting(r).also { it.build(sim) }
        shownScore = 0f; draw = 0f
        go(Mode.RESULT); hush(0.5f)
        phone.wantFps(60)
        Gdx.app.log("StarRipper", "SR result score=$sc time=${sim.time} ripped=${sim.rippedTotal} starved=${sim.causeStarved}")
    }

    /** Off the playing field: only the pad, and a little pulse if asked. */
    private fun hush(beat: Float) { audio?.apply { rip = 0f; wind = 0f; rumble = 0f; drums = 0f; sky = 0f; pulse = beat; pad = 0.9f; speed = 1f } }

    fun setPaused(p: Boolean) {
        if (mode != Mode.PLAY && p) return
        paused = p; settings = false; fingers.clear()
        if (!p) { awake(); guard.settle() }
        if (p) hush(0.25f)
    }

    override fun pause() { save.flush(); if (mode == Mode.PLAY && !sim.dead) setPaused(true); fingers.clear(); audio?.sleep() }
    private var contextId = 0L
    override fun resume() { if (phone.graphicsId() != contextId) { contextId = phone.graphicsId(); rebuildGraphics() }; audio?.wake(); fingers.clear(); guard.settle(); awake() }
    override fun dispose() { audio?.close(); painting?.dispose(); r.dispose(); ui.dispose() }

    // ------------------------------------------------------------------ the frame

    private var drawn = 0
    override fun render() {
        if (drawn == 0) phone.step("first frame")
        val raw = Gdx.graphics.deltaTime
        frame(raw)
        if (drawn < 20 && ++drawn == 20) phone.step("")
    }

    /** One frame of [raw] real seconds. The test bench calls this with a fixed step. */
    fun frame(raw: Float) {
        val real = raw.coerceIn(0.0005f, 0.066f)
        wall += real; modeTime += real
        ui.begin()
        if (backAsked) { backAsked = false; back() }
        if (guard.frame(raw, phone.refresh, mode == Mode.PLAY && !paused)) {
            save.sharp = (guard.scale * 100).toInt()
            r.resize(r.outW, r.outH, guard.scale)
            if (guard.capped) phone.wantFps(60)
            Gdx.app.log("StarRipper", "SR guard scale=${guard.scale} capped=${guard.capped}")
        }
        if (mode == Mode.RESULT) result(real)
        else {
            if (!paused) world(real)
            val lead = if (mode == Mode.TITLE) 1f else 1f
            if (drawing) r.draw(sim, fx, (acc / Tuning.DT).coerceIn(0f, 1f), mode == Mode.PLAY && !paused, if (paused) 0.55f else 0f, (if (paused) 0.42f else 1f) * lead * min(1f, modeTime * 3f + (if (mode == Mode.DYING) 1f else 0.25f)))
            when {
                settings && mode == Mode.TITLE -> { }
                mode == Mode.TITLE -> title()
                paused -> if (!settings) pauseMenu()
                else -> hud(real)
            }
        }
        if (settings) settingsSheet()
        if (save.fps) readout()
        ui.flush()
        ui.endTouches()
        tapped = false
        // nothing moves behind a pause menu or a finished painting, so stop drawing until a finger lands
        val still = paused || (mode == Mode.RESULT && draw >= 1f && modeTime > 6f)
        if (still && Gdx.graphics.isContinuousRendering) Gdx.graphics.isContinuousRendering = false
        else if (!still && !Gdx.graphics.isContinuousRendering) awake()
    }

    private fun back() {
        when {
            settings -> settings = false
            paused -> toTitle()
            mode == Mode.PLAY -> setPaused(true)
            mode == Mode.RESULT -> toTitle()
            mode == Mode.TITLE -> Gdx.app.exit()
            else -> {}
        }
    }

    private fun world(real: Float) {
        val dt = real * fx.speed
        acc = min(acc + dt, Tuning.DT * 12f)
        val b = bot
        var first = true
        while (acc >= Tuning.DT) {
            acc -= Tuning.DT
            if (!sim.dead) {
                sim.step(b?.press(sim) ?: (fingers.isNotEmpty() || (tapped && first)))
                fx.afterStep(sim)
            }
            first = false
            for (e in sim.events) { fx.on(e, sim); watch?.invoke(e); if (mode != Mode.TITLE) react(e) }
            sim.events.clear()
        }
        if (fx.sky < 1f) fx.sky = min(1f, fx.sky + real * 0.55f)
        val low = if (mode == Mode.PLAY && sim.rippedTotal > 0) (1f - (sim.mass - Tuning.STARVE_MASS) / 7f).coerceIn(0f, 1f) else 0f
        fx.danger += (low * (0.65f + 0.35f * sin(wall * 9f)) - fx.danger) * (1f - exp(-real * 6f))
        fx.update(sim, real, dt, sim.dead)
        mix(real)
        if (mode == Mode.TITLE && sim.dead && modeTime > 0f) { deadFor += real; if (deadFor > 1.6f) { deadFor = 0f; demo() } }
        if (mode == Mode.PLAY && sim.dead) { go(Mode.DYING); fx.danger = 0f }
        if (mode == Mode.DYING && modeTime > 1.35f) finish()
    }
    private var deadFor = 0f

    /** Music grows with you. */
    private fun mix(real: Float) {
        val a = audio ?: return
        val live = mode == Mode.PLAY
        a.speed = if (live || mode == Mode.DYING) fx.speed else 1f
        a.pulse = if (!live) 0f else 0.55f + 0.45f * min(1f, sim.mass / 40f)
        a.drums = if (!live) 0f else if (sim.chain >= 2 || sim.blackHole) 0.95f else if (sim.rippedTotal > 0) 0.35f else 0f
        a.sky = if (!live) 0f else if (sim.blackHole) min(1f, 0.5f + sim.chain * 0.06f) else 0f
        a.pad = if (mode == Mode.TITLE) 0.95f else 0.8f
        a.key = sim.galaxy.key
        a.rip = if (live) sim.ripping else 0f
        a.spin = if (live && sim.tether != null) min(1f, hypot(sim.vx, sim.vy) / 30f) else 0f
        a.wind = if (live) ((hypot(sim.vx, sim.vy) - 14f) / 24f).coerceIn(0f, 1f) * 0.6f else 0f
        a.rumble = if (live) fx.hole * min(1f, 0.35f + sim.mass / 200f) else 0f
        if (live && save.buzz && sim.ripping > 0.15f) {
            buzzWait -= real
            if (buzzWait <= 0f) { buzzWait = 0.055f; phone.buzz(16, 0.10f + 0.34f * sim.ripping) }
        }
    }

    private fun pan(x: Float) = ((x - fx.camX) / (fx.viewW * 0.7f)).coerceIn(-0.8f, 0.8f)
    private fun buzz(ms: Int, k: Float) { if (save.buzz) phone.buzz(ms, k) }
    private fun say(t: String, note: String, long: Float = 1.6f) { banner = t; bannerNote = note; bannerTime = 0f; bannerLong = long }

    private fun react(e: Event) {
        val a = audio; val p = pan(e.x)
        when (e.type) {
            Ev.LATCH -> { a?.play("latch", 0.42f, if (e.star?.kind == Kind.CINDER) -9f else 0f, p); buzz(9, 0.35f); if (lesson == 0) { lesson = 1; lessonTime = 0f } }
            Ev.RELEASE -> { a?.play("fling", 0.34f + 0.2f * min(1f, e.value / 40f), (e.value - 26f) * 0.2f, p); if (lesson == 1) { lesson = 2; lessonTime = 0f } }
            Ev.BURST -> {
                val s = e.star!!
                a?.bell(sim.chain, 0.42f, p * 0.6f)
                if (s.kind == Kind.GIANT) { a?.play("giant", 1.0f); buzz(420, 1f) }
                else { a?.play("boom", 0.40f + 0.06f * s.r0, 5f - s.r0 * 1.8f, p); buzz(34, 0.75f) }
                chainPop = 1f
                val pts = ((30.0 + s.r0 * 25.0) * sim.chain).toInt()
                floaters += Floater("+$pts", e.x, e.y, false, 0.6f + s.color.r * 0.4f, 0.6f + s.color.g * 0.4f, 0.6f + s.color.b * 0.4f)
                if (lesson == 2) { lesson = 3; lessonTime = 0f }
            }
            Ev.SWALLOW -> { a?.play("skim", 0.4f, -10f, p) }
            Ev.CRUMBLE -> { a?.play("crumble", 0.6f, 0f, p); buzz(20, 0.4f) }
            Ev.SKIM -> { a?.play("skim", 1.1f, 0f, p); buzz(22, 0.9f); floaters += Floater("SKIM", e.x, e.y, true, 0.75f, 0.95f, 1f) }
            Ev.HIT -> { a?.play("hit", 0.95f, 0f, p); buzz(140, 1f); floaters += Floater("-${e.value.toInt()} MASS", e.x, e.y, true, 1f, 0.35f, 0.28f) }
            Ev.EVOLVE -> { a?.play("evolve", 0.95f); buzz(260, 0.9f); say("BLACK HOLE", "Small stars are food now. Just touch them.", 2.2f) }
            Ev.DEVOLVE -> { say("COLLAPSED", "Feed to grow back", 1.4f); a?.play("hit", 0.4f, -7f) }
            Ev.GIANT_WAKES -> { a?.play("wake", 0.95f); buzz(200, 0.6f); say("A GIANT WAKES", "Tear it apart to leave this galaxy", 2.2f) }
            Ev.GIANT_CHUNK -> { a?.play("boom", 0.9f, -7f, p); a?.play("hit", 0.4f, -4f, p); buzz(90, 1f) }
            Ev.WARP -> { a?.play("warp", 0.9f); say(name(sim.depth), "Deeper. Hungrier.", 2.8f); save.reached = max(save.reached, sim.depth) }
            Ev.DEATH -> { a?.play("death", 0.95f); buzz(if (e.value > 0.5f) 160 else 320, 1f) }
            Ev.CHAIN_LOST -> {}
        }
    }

    // ------------------------------------------------------------------ what you read

    private fun sx(x: Float) = ((x - fx.camX) / fx.half() * 0.5f + 0.5f) * ui.w
    private fun sy(y: Float) = (y - fx.camY) / (fx.half() * ui.h / ui.w) * 0.5f * ui.h + ui.h * 0.5f

    private fun title() {
        val u = ui.u; val w = ui.w
        val drop = (1f - min(1f, modeTime * 2.2f)).let { it * it * it }
        val y = ui.h * 0.80f + drop * 120f * u
        ui.center("STAR", ui.title, y, 1f, 0.93f, 0.85f, 1f - drop)
        ui.center("RIPPER", ui.title, y - 158f * u, 1f, 0.55f, 0.22f, 1f - drop)
        ui.center("Hold to swing. Let go to fling.", ui.small, y - 330f * u, 0.88f, 0.86f, 1f, 1f - drop)
        val beat = 0.5f + 0.5f * sin(modeTime * 3.2f)
        val bw = 560f * u; val bh = 156f * u; val by = ui.bottom + 210f * u
        if (ui.primary("PLAY", (w - bw) / 2, by, bw, bh, beat)) begin(startDepth)
        if (save.reached > 0) {
            val t = "Start: " + name(startDepth); val tw = max(560f * u, ui.width(t, ui.small) + 90f * u)
            if (ui.secondary(t, (w - tw) / 2, by - 128f * u, tw, 92f * u, ui.small)) { startDepth = (startDepth + 1) % (save.reached + 1); audio?.play("tap", 0.5f) }
        }
        if (save.best > 0) ui.center("Best " + num(save.best), ui.mid, by + bh + 88f * u, 1f, 0.85f, 0.6f)
        val d = 112f * u
        if (ui.round(w - d - 40f * u, ui.top - d, d, 1)) { settings = true; audio?.play("tap", 0.5f) }
    }

    private fun hud(real: Float) {
        val u = ui.u; val w = ui.w; val top = ui.top
        val gone = if (mode == Mode.DYING) (1f - modeTime * 3f).coerceIn(0f, 1f) else 1f
        // off-screen things that matter
        chainPop *= exp(-real * 9f)
        val it = floaters.iterator()
        while (it.hasNext()) {
            val f = it.next(); f.t += real
            if (f.t > 0.95f) { it.remove(); continue }
            val k = min(1f, f.t * 9f); val a = min(1f, (0.95f - f.t) * 3f)
            ui.text(f.text, if (f.big) ui.big else ui.mid, sx(f.x) - 400f * u, sy(f.y) + (40f + 90f * f.t) * u, 800f * u, Align.center, f.r, f.g, f.b, a, 0.7f + 0.3f * k)
        }
        if (gone > 0f) {
            ui.center(num(sim.score.toLong()), ui.huge, top - 4f * u, 1f, 0.97f, 0.93f, gone)
            // how close the giant is
            val q = sim.galaxy.quota; val bw = 420f * u; val by = top - 128f * u; val bx = (w - bw) / 2
            val giant = sim.giant
            val part = if (giant == null) sim.ripped.toFloat() / q else giant.h
            ui.panel(bx, by, bw, 14f * u, 20f, 0.05f, 0.03f, 0.10f, 0.75f * gone, 1f, 1f, 1f, 0.35f * gone, 2f * u)
            if (part > 0.02f) ui.panel(bx, by, max(14f * u, bw * part), 14f * u, 20f, 1f, if (giant == null) 0.62f else 0.25f, if (giant == null) 0.28f else 0.12f, gone, 1f, 0.5f, 0.2f, 0.9f * gone, 0f, 16f * u)
            ui.center(if (giant == null) "${sim.ripped} / $q to the giant" else "GIANT", ui.small, by - 20f * u, 0.86f, 0.83f, 0.98f, 0.95f * gone, 0.82f)
            if (sim.chain > 1) {
                val s = 1f + 0.45f * chainPop
                ui.center("x${sim.chain}", ui.big, by - 84f * u, 1f, 0.80f, 0.35f, gone, s)
                val cw = 170f * u * (sim.chainLeft / 4.2f).coerceIn(0f, 1f)
                ui.panel((w - cw) / 2, by - 158f * u, cw, 8f * u, 10f, 1f, 0.80f, 0.35f, 0.9f * gone)
            }
            // mass: what keeps you alive
            val mw = 520f * u; val mx = (w - mw) / 2; val my = ui.bottom + 26f * u; val mh = 26f * u
            val full = if (sim.blackHole) 200f else Tuning.BLACK_HOLE_MASS
            val m = (sim.mass / full).coerceIn(0f, 1f); val low = sim.mass < 8f && sim.rippedTotal > 0
            val blink = if (low) 0.6f + 0.4f * sin(wall * 14f) else 1f
            ui.panel(mx, my, mw, mh, 30f, 0.05f, 0.03f, 0.10f, 0.75f * gone, 1f, 1f, 1f, 0.4f * gone, 2f * u)
            val cr = if (low) 1f else 0.35f + 0.65f * sim.cr; val cg = if (low) 0.18f else 0.35f + 0.65f * sim.cg; val cb = if (low) 0.12f else 0.35f + 0.65f * sim.cb
            ui.panel(mx, my, max(mh, mw * m), mh, 30f, cr, cg, cb, gone * blink, cr, cg, cb, gone, 0f, 18f * u, 0.8f)
            ui.center(if (low) "STARVING" else if (sim.blackHole) "MASS ${sim.mass.toInt()}" else "MASS ${sim.mass.toInt()} / ${full.toInt()}", ui.small, my + 70f * u, if (low) 1f else 0.9f, if (low) 0.45f else 0.88f, if (low) 0.4f else 1f, gone, 0.82f)
        }
        sim.giant?.let { g ->
            val gx = sx(g.x); val gy = sy(g.y); val pad = 90f * u
            val rad = g.r / fx.half() * 0.5f * w
            if ((gx + rad < 0 || gx - rad > w || gy + rad < 0 || gy - rad > ui.h) && mode == Mode.PLAY) {
                val a = atan2(gy - ui.h / 2, gx - w / 2)
                val k = min((w / 2 - pad) / max(0.001f, abs(cos(a))), (ui.h / 2 - 330f * u) / max(0.001f, abs(sin(a))))
                val px = w / 2 + cos(a) * k; val py = ui.h / 2 + sin(a) * k; val p = 1f + 0.12f * sin(wall * 8f)
                for (s in -1..1 step 2) {
                    val r0 = a + s * 2.45f; val l = 74f * u * p; val t = 17f * u
                    val cx = px + cos(r0) * l * 0.45f; val cy = py + sin(r0) * l * 0.45f
                    ui.panel(cx - l / 2, cy - t / 2, l, t, t, 1f, 0.50f, 0.20f, 1f, 1f, 0.35f, 0.1f, 1f, 0f, 26f * u, 0f, r0)
                }
                ui.text("GIANT", ui.small, px - cos(a) * 92f * u - 100f * u, py - sin(a) * 70f * u + 12f * u, 200f * u, Align.center, 1f, 0.75f, 0.5f, 1f, 0.85f)
            }
        }
        bannerTime += real
        if (bannerTime < bannerLong && mode == Mode.PLAY) {
            val a = min(1f, bannerTime * 8f) * min(1f, (bannerLong - bannerTime) * 4f)
            val s = 1f + 0.5f * exp(-bannerTime * 12f)
            val fit = min(1f, (w - 60f * u) / (ui.width(banner, ui.huge) + 1f))
            ui.center(banner, ui.huge, ui.h * 0.735f, 1f, 0.95f, 0.88f, a, s * fit)
            if (bannerNote.isNotEmpty()) ui.center(bannerNote, ui.small, ui.h * 0.735f - 116f * u, 0.88f, 0.86f, 1f, a, 0.95f)
        }
        if (mode == Mode.PLAY) {
            teach(real)
            val d = 104f * u
            if (ui.round(36f * u, top - d, d, 0)) setPaused(true)
        }
    }

    /** First two runs only: one short line at a time, each gone once you've done it. */
    private fun teach(real: Float) {
        if (lesson > 4) return
        lessonTime += real
        val t = when (lesson) {
            0 -> "HOLD anywhere" to "to swing around the marked star"
            1 -> "KEEP HOLDING" to "Fall close and the star tears apart"
            2 -> "HOLD the next one" to "Let go to fling when the dots point where you want"
            3 -> "KEEP FEEDING" to "You shrink all the time. Touching a big star hurts."
            else -> return
        }
        if (lesson == 3 && lessonTime > 4.5f) { lesson = 5; return }
        if (bannerTime < bannerLong) return
        val a = min(1f, lessonTime * 4f); val y = ui.h * 0.27f; val u = ui.u
        ui.panel(ui.w / 2 - 490f * u, y - 122f * u, 980f * u, 172f * u, 40f * u, 0.03f, 0.01f, 0.08f, 0.62f * a)
        ui.center(t.first, ui.big, y + 14f * u, 1f, 0.80f, 0.45f, a)
        ui.center(t.second, ui.small, y - 62f * u, 0.93f, 0.92f, 1f, a, 0.90f)
    }

    private fun pauseMenu() {
        val u = ui.u; val w = ui.w; val bw = 620f * u; val bh = 142f * u; val x = (w - bw) / 2; var y = ui.h * 0.52f
        ui.center("PAUSED", ui.huge, ui.h * 0.74f)
        if (ui.primary("RESUME", x, y, bw, bh)) { setPaused(false); audio?.play("tap", 0.5f) }
        y -= 180f * u
        if (ui.secondary("Restart", x, y, bw, 120f * u)) begin(startDepth)
        y -= 150f * u
        if (ui.secondary("Settings", x, y, bw, 120f * u)) { settings = true; audio?.play("tap", 0.5f) }
        y -= 150f * u
        if (ui.secondary("Main menu", x, y, bw, 120f * u)) toTitle()
    }

    private fun settingsSheet() {
        ui.flush()
        val u = ui.u; val w = ui.w; val pw = min(w - 40f * u, 980f * u); val x = (w - pw) / 2
        val rh = 124f * u; val gap = 16f * u; val ph = 6 * rh + 5 * gap + 440f * u; val y0 = (ui.h - ph) / 2
        ui.panel(-10f, -10f, w + 20f, ui.h + 20f, 0f, 0.01f, 0f, 0.03f, 0.66f)
        ui.panel(x, y0, pw, ph, 56f * u, 0.065f, 0.045f, 0.13f, 0.98f, 0.55f, 0.50f, 0.85f, 0.9f, 3f * u)
        ui.text("SETTINGS", ui.big, x, y0 + ph - 60f * u, pw, Align.center, 1f, 0.95f, 0.9f)
        var y = y0 + ph - 170f * u - rh; val rx = x + 36f * u; val rw = pw - 72f * u
        fun click() { audio?.play("tap", 0.5f); save.flush() }
        if (ui.toggle("Music", "", save.music, rx, y, rw, rh)) { save.music = !save.music; audio?.musicOn = save.music; click() }; y -= rh + gap
        if (ui.toggle("Sound effects", "", save.sound, rx, y, rw, rh)) { save.sound = !save.sound; audio?.soundOn = save.sound; click() }; y -= rh + gap
        if (ui.toggle("Vibration", "", save.buzz, rx, y, rw, rh)) { save.buzz = !save.buzz; click(); buzz(30, 0.8f) }; y -= rh + gap
        if (ui.toggle("Screen shake", "", save.shake, rx, y, rw, rh)) { save.shake = !save.shake; fx.shakeOn = save.shake; click() }; y -= rh + gap
        if (ui.toggle("Battery saver", "Keeps the game at 60 frames a second", save.saver, rx, y, rw, rh)) { save.saver = !save.saver; if (mode == Mode.PLAY) phone.wantFps(if (save.saver) 60 else 0); click() }; y -= rh + gap
        if (ui.toggle("Show frame rate", "", save.fps, rx, y, rw, rh)) { save.fps = !save.fps; click() }
        if (ui.primary("DONE", x + pw / 2 - 210f * u, y0 + 96f * u, 420f * u, 118f * u)) { settings = false; click() }
        ui.text("Star Ripper ${phone.versionName}", ui.small, x, y0 + 62f * u, pw, Align.center, 0.60f, 0.57f, 0.76f, 1f, 0.75f)
    }

    private fun readout() {
        val u = ui.u
        val t = "${guard.fps.toInt()} fps   slowest ${guard.worst.toInt()} ms   sharp ${(guard.scale * 100).toInt()}%   screen ${phone.refresh.toInt()} Hz"
        val tw = ui.width(t, ui.small) * 0.72f + 40f * u
        ui.panel((ui.w - tw) / 2, ui.bottom - 32f * u, tw, 40f * u, 20f, 0f, 0f, 0f, 0.65f)
        ui.text(t, ui.small, 0f, ui.bottom - 1f * u, ui.w, Align.center, 0.7f, 1f, 0.75f, 1f, 0.72f)
    }

    private fun result(real: Float) {
        val p = painting
        val u = ui.u; val w = ui.w
        draw = min(1f, draw + real / 2.6f)
        val eased = 1f - (1f - draw) * (1f - draw)
        p?.frame(if (draw >= 1f) 1f else eased)
        com.uruj.starripper.gfx.Gl.opaque()
        Gdx.gl.glViewport(0, 0, Gdx.graphics.backBufferWidth, Gdx.graphics.backBufferHeight)
        Gdx.gl.glClearColor(0.020f, 0.012f, 0.045f, 1f); Gdx.gl.glClear(com.badlogic.gdx.graphics.GL20.GL_COLOR_BUFFER_BIT)

        val score = sim.score
        val before = shownScore
        shownScore += ((score.toFloat()) - shownScore) * (1f - exp(-real * 5f)) + 1f
        if (shownScore > score) shownScore = score.toFloat()
        if (shownScore - before > score * 0.004 && (modeTime * 22f).toInt() != ((modeTime - real) * 22f).toInt()) audio?.play("count", 0.22f, 8f * (shownScore / max(1.0, score).toFloat()))

        // the picture, as large as the screen allows under the buttons
        val need = 600f * u + ui.bottom
        var ih = min(ui.top - need, (w - 64f * u) * Painting.H / Painting.W); val iw = ih * Painting.W / Painting.H
        val ix = (w - iw) / 2; val iy = ui.top - ih
        ui.panel(ix - 5f * u, iy - 5f * u, iw + 10f * u, ih + 10f * u, 10f * u, 0f, 0f, 0f, 1f, 0.75f, 0.68f, 1f, 0.75f, 3f * u, 30f * u)
        ui.flush()
        if (p != null && p.ready) {
            ui.batch.projectionMatrix.setToOrtho2D(0f, 0f, w, ui.h); ui.batch.disableBlending(); ui.batch.begin()
            ui.batch.setColor(1f, 1f, 1f, 1f)
            ui.batch.draw(p.texture, ix, iy, iw, ih, 0f, 0f, 1f, 1f); ui.batch.end(); ui.batch.enableBlending()
        }
        val room = iy - (ui.bottom + 296f * u)          // whatever the picture left free, shared evenly
        var y = iy - max(30f * u, (room - 330f * u) * 0.5f)
        ui.center(num(shownScore.toLong()), ui.huge, y, 1f, 0.95f, 0.88f, 1f, 1.1f); y -= 124f * u
        val line = when {
            newBest && oldBest > 0 -> "New best! +" + num(score.toLong() - oldBest)
            newBest -> "Your first mark. Beat it."
            else -> num(oldBest - score.toLong()) + " short of your best"
        }
        ui.center(line, ui.mid, y, 1f, if (newBest) 0.72f else 0.80f, if (newBest) 0.30f else 0.62f, min(1f, modeTime * 2f)); y -= 66f * u
        val giant = sim.giant
        val close = if (giant != null) (if (giant.h > 0.985f) "The giant is still out there" else "The giant had ${max(1, (giant.h * 100).toInt())}% left") else if (sim.galaxy.quota - sim.ripped <= 6) "${sim.galaxy.quota - sim.ripped} stars from the giant" else if (sim.causeStarved) "You starved" else "You hit a star bigger than you"
        ui.center("${sim.rippedTotal} stars   ·   chain x${sim.bestChain}   ·   ${sim.time.toInt() / 60}:${"%02d".format(sim.time.toInt() % 60)}", ui.small, y, 0.90f, 0.88f, 1f); y -= 48f * u
        ui.center(close, ui.small, y, 0.72f, 0.69f, 0.90f)

        val bh = 150f * u; val by = ui.bottom + 146f * u; val bw = min(w - 80f * u, 900f * u)
        if (ui.primary("AGAIN", (w - bw) / 2, by, bw, bh, 0.5f + 0.5f * sin(modeTime * 4f))) { begin(startDepth); return }
        val half = (bw - 28f * u) / 2; val sy = ui.bottom + 6f * u
        if (ui.secondary(if (sharing) "Opening" else "Share painting", (w - bw) / 2, sy, half, 108f * u) && p != null && p.ready && !sharing) { sharing = true; sharePainting(p); sharing = false }
        if (ui.secondary("Main menu", (w - bw) / 2 + half + 28f * u, sy, half, 108f * u)) toTitle()
    }

    fun paintingFile(p: Painting): com.badlogic.gdx.files.FileHandle {
        ui.flush()
        val pix = p.export {
            val k = Painting.W / ui.w; val W = Painting.W.toFloat(); val H = Painting.H.toFloat()
            val f = 1f / ui.u
            ui.text("STAR RIPPER", ui.big, 54f, 86f, W, Align.left, 1f, 0.62f, 0.30f, 1f, f * 0.80f)
            ui.text(num(sim.score.toLong()), ui.big, 0f, 86f, W - 54f, Align.right, 1f, 0.96f, 0.90f, 1f, f * 0.80f)
            ui.flush(W, H)
        }
        val file = Gdx.files.local("shared/star-ripper.png")
        PixmapIO.writePNG(file, pix, 6, true); pix.dispose()
        return file
    }
    private fun sharePainting(p: Painting) {
        try { phone.share(paintingFile(p), "I ripped ${sim.rippedTotal} stars for ${num(sim.score.toLong())} points in Star Ripper. This is my path.") }
        catch (e: Throwable) { Gdx.app.error("StarRipper", "share failed", e) }
        Gdx.gl.glViewport(0, 0, Gdx.graphics.backBufferWidth, Gdx.graphics.backBufferHeight)
        awake()
    }
    fun currentPainting() = painting
    fun openSettings() { settings = true }
    fun useBot(b: Bot?) { bot = b }

    private fun num(n: Long) = "%,d".format(java.util.Locale.US, n)
}
