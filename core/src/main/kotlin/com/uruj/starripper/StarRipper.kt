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
import com.uruj.starripper.sim.Cause
import com.uruj.starripper.sim.Echo
import com.uruj.starripper.sim.Ev
import com.uruj.starripper.sim.Event
import com.uruj.starripper.sim.Galaxies
import com.uruj.starripper.sim.Heat
import com.uruj.starripper.sim.Hunter
import com.uruj.starripper.sim.Kind
import com.uruj.starripper.sim.Power
import com.uruj.starripper.sim.Sim
import com.uruj.starripper.sim.Star
import com.uruj.starripper.sim.Thumb
import com.uruj.starripper.sim.Setup
import com.uruj.starripper.sim.Tuning
import com.uruj.starripper.sim.Step
import com.uruj.starripper.sim.Tutor
import com.uruj.starripper.sim.Wonder
import com.uruj.starripper.meta.Count
import com.uruj.starripper.meta.Goal
import com.uruj.starripper.meta.Board
import com.uruj.starripper.meta.Flight
import com.uruj.starripper.meta.Flight.Companion.tenths
import com.uruj.starripper.meta.Shelf
import com.uruj.starripper.meta.Focus
import com.uruj.starripper.meta.Guide
import com.uruj.starripper.meta.Meet
import com.uruj.starripper.meta.Meets
import com.uruj.starripper.meta.Ledger
import com.uruj.starripper.meta.Records
import com.uruj.starripper.meta.Report
import com.uruj.starripper.meta.Look
import com.uruj.starripper.meta.Mission
import com.uruj.starripper.meta.Progress
import com.uruj.starripper.meta.Tally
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
    enum class Mode { TITLE, PLAY, DYING, REPLAY, RESULT }

    lateinit var save: Save
    lateinit var progress: Progress; protected set
    lateinit var pages: Pages; private set
    lateinit var ledger: Ledger; private set
    lateinit var records: Records; private set
    private var marks = LongArray(0); private var record: Records.Mark? = null; private var fastest = -1
    private lateinit var chart: Chart
    private lateinit var r: Renderer
    protected val renderer get() = r
    private lateinit var ui: Ui
    private lateinit var fx: Fx
    private var painting: Painting? = null
    private var audio: AudioEngine? = null
    lateinit var sim: Sim; private set
    private var bot: Bot? = null
    var mode = Mode.TITLE; private set
    var paused = false; private set
    var settings = false; private set
    private lateinit var guard: FrameGuard
    /** The tutorial, while it runs, and the run it interrupted. */
    var tutor: Tutor? = null; private set
    private class Parked(val sim: Sim, val tally: Tally?, val daily: Boolean, val day: Long, val best: Long, val counted: Boolean, val before: Long, val open: Set<Look>, val done: List<Mission>, val told: HashSet<String>, val echo: Echo?, val flight: Flight?)
    private var parked: Parked? = null
    private var tally: Tally? = null
    /** The same run a moment behind, for the replay. */
    private var echo: Echo? = null
    /** What you did and what came of it, kept on the phone so an odd moment can be looked at later. */
    var flight: Flight? = null; private set
    lateinit var shelf: Shelf; protected set
    protected val phoneLog get() = phone.flightLog
    private fun record(kind: String, extra: Long) { if (!phone.flightLog) return; flight = Flight(sim, kind, extra, java.time.LocalDateTime.now().withNano(0).toString().replace('T', ' ')); slow = 0; paceIn = 5f; flight!!.note("SCREEN ${ui.w.toInt()}x${ui.h.toInt()}, ${phone.refresh.toInt()} Hz") }
    private fun shelve() { flight?.let { shelf.put(it) } }
    private var paceIn = 5f
    private fun logs(): String = "STAR RIPPER FLIGHTS 1\nbuild ${phone.versionName}\nphone ${phone.device}\nscreen ${ui.w.toInt()}x${ui.h.toInt()} at ${phone.refresh.toInt()} Hz\nplayer best ${save.best}, runs ${save.runs}, rank ${progress.rank}, reached ${save.reached}, learned ${save.learned}, met ${java.lang.Long.toHexString(save.met)}\n" +
        "settings music=${save.music} sound=${save.sound} buzz=${save.buzz} shake=${save.shake} saver=${save.saver} explain=${save.hints} replay=${save.replay}\n"
    /** The one file the player may send or keep. */
    fun flightFile(): com.badlogic.gdx.files.FileHandle { shelve(); val f = Gdx.files.local("shared/star-ripper-flights.txt"); f.writeString(shelf.bundle(logs()), false, "UTF-8"); return f }
    private fun sendFlights(keep: Boolean) { try { val f = flightFile(); if (keep) phone.keepFlights(f) else phone.shareFlights(f) } catch (e: Throwable) { Gdx.app.error("StarRipper", "flights not sent", e) } }
    /** The day this run belongs to. A run that crosses midnight still counts for the day it began. */
    private var daily = false; private var runDay = 0L
    private var counted = false; private var pointsBefore = 0L; private var openBefore = emptySet<Look>(); private var gained = ArrayList<Mission>(); private var told = HashSet<String>(); private var sealNow = false; private var weekNow: com.uruj.starripper.meta.Week.Gain? = null
    private val toasts = ArrayList<String>(); private var toastTime = 9f
    private var chase: Triple<String, String, Float>? = null; private var chaseIn = 0f; private var beaten = false; private var topped = false
    private var goal: Goal? = null; private var gifts = emptyList<String>()
    private var seeIn = 0f
    /** Today, counted from 1970, by the phone's own calendar. The test bench can move it. */
    protected open fun today() = java.time.LocalDate.now().toEpochDay()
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

    private class Floater(val text: String, val x: Float, val y: Float, val big: Boolean, val r: Float, val g: Float, val b: Float) { var t = 0f; var px = 0f; var py = -1f; var half = 0f; /** How far it gave way to words that were there first. */ var low = -1f }
    private val floaters = ArrayList<Floater>()
    private var banner = ""; private var bannerNote = ""; private var bannerTime = 9f; private var bannerLong = 1.6f
    private var chainPop = 0f
    private var offerAge = 0f
    /** Shown once the banner before it is done. */
    private var later: Pair<String, String>? = null; private var last: Pair<String, String>? = null
    /** Behind the map every sky has a law of its own, said last. */
    private fun law() = if (sim.depth >= Galaxies.all.size && !daily) sim.galaxy.twists.firstOrNull()?.let { it.title to it.line } else null
    private var gripped = 0f; private var shortTaps = 0
    private var hitGlow = 0f

    override fun create() {
        save = Save()
        if (!save.metSet) { save.metSet = true; if (save.runs > 0) { save.vet = true; save.met = Meets.known(save.seen, save.reached) }; save.flush() }
        progress = Progress(save); ledger = Ledger(save); chart = Chart(save, ledger); records = Records(save); shelf = Shelf(Gdx.files.local("flights"), phone.flightLog); pages = Pages(save, progress, chart, records, ledger, shelf)
        fun ideal() = min(1f, kotlin.math.sqrt(1_650_000f / (Gdx.graphics.backBufferWidth.toFloat() * Gdx.graphics.backBufferHeight)))
        val i = ideal(); guard = FrameGuard(i, if (save.sharp in 50..100) max(if (save.sharp / 100f < i) min(i, save.sharp / 100f + FrameGuard.STEP) else save.sharp / 100f, i * 0.88f) else i)
        phone.step("shaders on ${Gdx.graphics.glVersion.rendererString}, ${Gdx.graphics.glVersion.majorVersion}.${Gdx.graphics.glVersion.minorVersion}")
        r = Renderer(); if (phone.flightLog) r.clock = com.uruj.starripper.gfx.GpuClock.open(); ui = Ui(); fx = Fx(r.particles); listen()
        phone.step("sound and title")
        fx.shakeOn = save.shake; fx.look = look()
        phone.openAudio()?.let { audio = AudioEngine(it).apply { musicOn = save.music; soundOn = save.sound; start() } }
        Gdx.input.setCatchKey(Input.Keys.BACK, true)
        Gdx.input.inputProcessor = Touch()
        contextId = phone.graphicsId(); witness = com.uruj.starripper.gfx.Witness(); born = witness.births
        toTitle()
        Gdx.app.log("StarRipper", "SR started ${Gdx.graphics.backBufferWidth}x${Gdx.graphics.backBufferHeight} scale=${guard.scale} gl=${Gdx.graphics.glVersion.rendererString} best=${save.best} points=${progress.points} missions=${progress.missionsDone} runs=${save.runs} reached=${save.reached} met=${java.lang.Long.bitCount(save.met)} asked=${progress.active.joinToString(",") { it.id }}")
    }

    private fun listen() { ui.heard = { if (mode != Mode.TITLE) flight?.note("BUTTON $it") } }

    /** The graphics context died while the app was away: build the drawing side again, keep the run. */
    fun rebuildGraphics() {
        val hold = painting != null || paints; val was = pages.page; val old = fx
        // the old things go first: their numbers may already belong to something new
        if (!gone) { gone = true; paints = hold; sheet = was; try { pages.close(); painting?.dispose(); r.dispose(); ui.dispose() } catch (e: Throwable) { Gdx.app.log("StarRipper", "SR old graphics: $e") } }
        painting = null
        r = Renderer(); if (phone.flightLog) r.clock = com.uruj.starripper.gfx.GpuClock.open(); ui = Ui(); listen()
        fx = Fx(r.particles); fx.shakeOn = save.shake; fx.look = look(); fx.reset(sim); fx.camX = old.camX; fx.camY = old.camY; fx.hole = old.hole; fx.disk = old.disk
        fit(Gdx.graphics.backBufferWidth, Gdx.graphics.backBufferHeight)
        if (paints && mode == Mode.RESULT) painting = Painting(r).also { it.build(sim) }
        if (sheet != Pages.Page.NONE) pages.open(sheet)
        gone = false; paints = false; sheet = Pages.Page.NONE; flight?.note("GRAPHICS REBUILT"); Gdx.app.log("StarRipper", "SR graphics rebuilt")
        if (mode == Mode.REPLAY) finish()
    }
    /** The old graphics are gone and the new ones are not all there yet, and what has to come back with them. */
    private var gone = false; private var paints = false; private var sheet = Pages.Page.NONE
    private lateinit var witness: com.uruj.starripper.gfx.Witness; private var born = 0
    private var stale = false; private var tries = 0
    /**
     * Android may have thrown the graphics away while the screen was dark, and on the way back it can still have none for a moment. So nothing is
     * made again at the moment of return: the next frame does it, and if that one has nothing to draw with either, the one after it.
     */
    private fun revive() {
        val id = phone.graphicsId(); if (id == 0L && contextId != 0L && tries++ < PATIENCE) return
        val birth = witness.births
        try { if (id != contextId || birth != born || gone) { rebuildGraphics(); contextId = id; born = birth }; stale = false; tries = 0; resize(Gdx.graphics.width, Gdx.graphics.height) }
        catch (e: Throwable) { if (tries++ > PATIENCE) throw e; if (tries < 3) Gdx.app.log("StarRipper", "SR graphics not ready: $e"); stale = true; Gdx.graphics.requestRendering() }
    }

    override fun resize(width: Int, height: Int) {
        val w = Gdx.graphics.backBufferWidth; val h = Gdx.graphics.backBufferHeight
        if (w < 2 || h < 2 || stale || gone || witness.births != born) return          // with nothing to draw with, the next frame that has something does it
        // Android calls this on every return to the game; the same size needs nothing new, so coming back is instant
        if (r.outW == w && r.outH == h) { guard.settle(); awake(); return }
        fit(w, h)
        Gdx.graphics.requestRendering()
        Gdx.app.log("StarRipper", "SR picture ${w}x$h light=0x${Integer.toHexString(com.uruj.starripper.gfx.Gl.hdrFormat)} screen=${phone.refresh}Hz")
    }

    private fun fit(w: Int, h: Int) { r.resize(w, h, guard.scale); ui.resize(w, h, Gdx.graphics.safeInsetTop, Gdx.graphics.safeInsetBottom); guard.settle() }

    private inner class Touch : InputAdapter() {
        private fun fy(y: Int) = Gdx.graphics.backBufferHeight - y.toFloat() * Gdx.graphics.backBufferHeight / Gdx.graphics.height
        private fun fx(x: Int) = x.toFloat() * Gdx.graphics.backBufferWidth / Gdx.graphics.width
        override fun touchDown(x: Int, y: Int, p: Int, b: Int): Boolean {
            awake()
            val a = fx(x); val c = fy(y)
            if (holding && mode == Mode.PLAY && !paused && pages.page == Pages.Page.NONE && !settings) {
                val on = ui.nameAt(a, c); val calm = wall - lastFinger > 0.4f; lastFinger = wall; flight?.note("TOUCH while words wait")
                if (on == null || on.startsWith(GO)) {
                    // a thumb that was tapping along when the words came must not wipe them away; the button itself always counts
                    if (holdTime > 0.35f && on != null || holdTime > 1.0f && calm || holdTime > 6f) goOn()
                    fingers += p; return true
                }
            }
            ui.touchDown(a, c); pages.touch()
            if (mode == Mode.PLAY && !paused && pages.page == Pages.Page.NONE && !ui.covers(a, c)) { fingers += p; tapped = true }
            return true
        }
        override fun touchUp(x: Int, y: Int, p: Int, b: Int): Boolean {
            awake()
            lastFinger = wall
            if (!fingers.remove(p)) ui.touchUp(fx(x), fy(y))
            return true
        }
        override fun touchCancelled(x: Int, y: Int, p: Int, b: Int): Boolean { fingers.remove(p); ui.downX = -1f; return true }
        override fun keyDown(k: Int): Boolean {
            awake()
            when (k) {
                Input.Keys.BACK, Input.Keys.ESCAPE -> backAsked = true
                Input.Keys.SPACE -> if (mode == Mode.PLAY && !paused) { fingers += 99; tapped = true } else if (pages.page == Pages.Page.NONE && !settings && mode == Mode.RESULT) again() else if (pages.page == Pages.Page.NONE && !settings && mode == Mode.TITLE) play()
            }
            return true
        }
        override fun keyUp(k: Int): Boolean { if (k == Input.Keys.SPACE) fingers.remove(99); return true }
    }

    // ------------------------------------------------------------------ moving between screens

    private fun go(m: Mode) { if (m != Mode.TITLE) flight?.note("NOW $m"); mode = m; ui.forgetTouch(); modeTime = 0f; fingers.clear(); tapped = false; acc = 0f; guard.settle(); awake() }
    /** Screens that stand still stop drawing entirely. That is where the battery goes otherwise. */
    private fun awake() { lively = 0f; since = 0; Gdx.graphics.isContinuousRendering = true; Gdx.graphics.requestRendering() }

    private fun look() = Look.values().getOrElse(save.look) { Look.FED }.let { if (progress.open(it)) it else Look.FED }

    fun menu() = toTitle()
    private fun toTitle() {
        leave(); pages.close()
        go(Mode.TITLE); paused = false; settings = false
        demo(); floaters.clear(); bannerTime = 9f
        phone.wantFps(60)
    }
    private fun demo() { val s = System.nanoTime(); sim = Sim(s); bot = Bot(s, Thumb.SHARP); fx.reset(sim) }

    /** The big button. Someone who never played learns first. */
    private fun play() { if (save.runs == 0 && !save.taught) learn() else { startDepth = 0; begin(0) } }
    /** The same start once more. */
    fun again() { if (daily) beginDaily() else begin(startDepth) }

    /** Leaves the tutorial or a run that isn't over. What the run earned so far is yours. */
    private fun leave() { if (tutor != null) { tutor = null } else if (mode == Mode.PLAY && !sim.dead) settle(); parked?.let { p -> parked = null; shelve(); sim = p.sim; restore(p); settle() }; shelve(); flight = null; tally = null }

    /** The tutorial. From a paused run it waits behind and comes back exactly as it was. */
    fun learn() = lessons(Tutor(System.nanoTime()))
    /** A safe sky with one thing in it, from the guide or from the end of a run. */
    fun practice(entry: Int) { val l = Tutor.practice[entry] ?: return; val from = pages.page == Pages.Page.GUIDE; val again = tutor?.entry ?: -1; if (again < 0) toGuide = from; lessons(Tutor(System.nanoTime(), listOf(l), entry)) }
    private var toGuide = false; private var firstMastered = false

    private fun lessons(t: Tutor) {
        if (mode == Mode.PLAY && tutor == null && !sim.dead && tally != null) parked = Parked(sim, tally, daily, runDay, oldBest, counted, pointsBefore, openBefore, gained, told, echo, flight)
        else if (mode == Mode.DYING || mode == Mode.REPLAY) wrap()
        flight?.note("LEFT for lessons"); shelve(); painting?.dispose(); painting = null; bot = null; echo = null; endMeet(); firstMastered = false
        taughtAt = -1; tutor = t; sim = t.sim; tally = null; if (parked != null || t.entry < 0) daily = false
        record(if (t.entry < 0) "tutorial" else "practice", t.entry.toLong())
        fx.reset(sim); floaters.clear(); toasts.clear(); bannerTime = 9f; chase = null
        go(Mode.PLAY); paused = false; settings = false; pages.close(); lesson = 99; later = null; last = null; hitGlow = 0f; offerAge = 0f
        guard.fresh(); phone.wantFps(if (save.saver) 60 else guard.cap); audio?.play("tap", 0.5f)
        Gdx.app.log("StarRipper", if (t.entry < 0) "SR tutorial started" else "SR practice started ${t.entry}")
    }
    private fun unlearn(finished: Boolean) {
        val entry = tutor?.entry ?: -1
        if (entry < 0) { save.taught = true; if (finished) { save.learned = true; save.met = save.met or Meets.taught } }
        save.flush(); tutor = null; shelve(); flight = null
        Gdx.app.log("StarRipper", "SR lessons left entry=$entry finished=$finished")
        val p = parked
        if (p != null) { parked = null; sim = p.sim; restore(p); fx.reset(sim); floaters.clear(); go(Mode.PLAY); paused = true; hush(0.25f) }
        else if (entry >= 0 && toGuide) { toTitle(); pages.show(entry) }
        else if (finished) { if (entry >= 0) again() else begin(0) } else toTitle()
    }
    private fun restore(p: Parked) { tally = p.tally; daily = p.daily; runDay = p.day; oldBest = p.best; counted = p.counted; pointsBefore = p.before; openBefore = p.open; gained = ArrayList(p.done); told = p.told; echo = p.echo; flight = p.flight }

    /** Today's sky, the same for everyone. */
    fun beginDaily() { val d = today(); start(Sim(Setup(d * 7919L + 17, fixed = true, first = Galaxies.daily(d))), true, d) }
    fun begin(depth: Int) { startDepth = depth; start(Sim(Setup(System.nanoTime(), depth, progress.pool, hard = ledger.hardOpen && save.hard, gentle = green)), false, today()) }
    /** Someone who took no lessons and hasn't shown yet that they need none. */
    private val green get() = !save.learned && save.runs < 5 && save.timed < 6 && save.best < 9000
    /** The test bench asks for one exact run. */
    fun flyFrom(depth: Int, seed: Long) { startDepth = depth; start(Sim(Setup(seed, depth, progress.pool)), false, today()) }
    fun toMenu() = toTitle()
    /** Your best of today on the journey: a mark that is fresh every day. */
    private var todayBest = 0L
    private val board get() = if (daily) Board.DAILY else if (sim.setup.hard) Board.HARD else Board.JOURNEY

    private fun start(s: Sim, dailySky: Boolean, day: Long) {
        if (mode == Mode.DYING || mode == Mode.REPLAY) wrap()
        leave(); pages.close(); endMeet(); meetN = 0; meetWait = 2.5f; wrapped = false
        painting?.dispose(); painting = null
        bot = null; echo = if (save.replay) Echo(s) else null
        sim = s; daily = dailySky; runDay = day; record(if (dailySky) "daily" else "run", if (dailySky) day else 0L)
        val depth = s.depth
        tally = Tally(dailySky, progress.active.map { it.id }.toSet(), s.setup.hard); hinted = false; counted = false; pointsBefore = progress.points; openBefore = Look.values().filter { progress.open(it) }.toSet(); gained = ArrayList(); told = HashSet(); sealNow = false; weekNow = null
        oldBest = if (dailySky) (if (save.day == day) save.dayBest else 0L) else ledger.best(board); beaten = false; todayBest = if (!dailySky && save.num("jday") == day) save.num("jbest") else 0L; if (todayBest >= oldBest || todayBest < oldBest * 0.15) todayBest = 0L; topped = false; chase = null; chaseIn = 0f; toasts.clear(); toastTime = 9f
        fx.look = look()
        fx.reset(sim)
        floaters.clear(); bannerTime = 9f; quickTold = 0
        go(Mode.PLAY); paused = false; settings = false; asleep = true; idle = 0f; dozed = false
        maiden = save.runs == 0 && !dailySky; marks = records.now(); record = null; fastest = -1
        lesson = if (save.runs < 2 && !save.learned && save.best < 9000) 0 else 99; lessonTime = 0f
        chainPop = 0f; newBest = false; offerAge = 0f; later = null; last = null; shortTaps = 0; hitGlow = 0f
        guard.fresh()
        phone.wantFps(if (save.saver) 60 else guard.cap)
        audio?.play("tap", 0.5f)
        if (dailySky) { val t = Galaxies.dailyTwist(day); say(t.title, t.line, 2.8f) }
        else if (depth > 0) say(name(depth), sim.galaxy.danger, 2.8f)
        else if (s.setup.hard) say("HARD MODE", "Danger starts at ${s.level}. Points count twice", 2.6f)
        dangerPop = 0f; seenLevel = s.level
        Gdx.app.log("StarRipper", "SR run started depth=$depth daily=$dailySky hard=${s.setup.hard} danger=${s.level}")
    }
    private var dangerPop = 0f; private var seenLevel = 1; private var hinted = false; private var sparkle = 0f

    /** Behind the map the skies have names of their own. */
    private fun name(d: Int) = if (d == sim.depth && !(daily && d == 0)) sim.galaxy.name else Galaxies.label(d)

    private var wrapped = false; private var maiden = false
    /** Everything a finished run brings, written down once, whichever button comes next. */
    private fun wrap() {
        if (wrapped || tally == null) return
        wrapped = true
        val sc = sim.score.toLong()
        newBest = sc > oldBest
        settle()
        val t = tally!!
        gifts = (Progress.rankOf(pointsBefore) + 1..progress.rank).mapNotNull { progress.gift(it) } + Look.values().filter { it.how != com.uruj.starripper.meta.Unlock.RANK && progress.open(it) && it !in openBefore }.map { "new tail " + it.title }
        records.landed(sc); record = if (save.runs > 3) records.news(marks) else null; save.flush()
        goal = progress.goals(sim, t, oldBest, save.reached, ::num, today()).firstOrNull()
        lastPlay = pace(); flight?.note("RESULT $sc, ${lastPlay}"); shelve()
        phone.services.runEnded(Report(board, sc, sim.time.toInt(), sim.rippedTotal, sim.giantsKilled, sim.depth, sim.startDepth, sim.peakLevel, sim.finished, runDay, sim.seed)); phone.services.saved(ledger)
        Gdx.app.log("StarRipper", "SR result score=$sc time=${sim.time} ripped=${sim.rippedTotal} cause=${sim.cause} giants=${sim.giantsKilled} perfects=${sim.perfects} powers=${sim.powers} danger=${sim.peakLevel} hunters=${sim.pack.broken}/${sim.pack.bites} finished=${sim.finished}")
    }
    private fun finish() {
        wrap(); echo = null
        painting = Painting(r).also { it.build(sim) }
        shownScore = 0f; draw = 0f
        go(Mode.RESULT); hush(0.5f)
        phone.wantFps(60)
    }

    // ------------------------------------------------------------------ the last moment again

    private var backFx: Fx? = null; private var endHold = 0f; private var replayAcc = 0f; private var culpritSeed = -1f; private var culpritR = 0f
    /** Ready when the run behind still has its last moment ahead of it, and something hit you. */
    private fun canReplay(): Boolean { val e = echo ?: return false; return save.replay && !e.broken && !e.sim.dead && e.left > 150 && (sim.by != null || sim.byBeast) }

    private fun startReplay() {
        val e = echo!!
        culpritSeed = sim.by?.seed ?: sim.byHunter?.seed ?: -1f; culpritR = sim.by?.r0 ?: 0f
        val f = Fx(r.particles); f.shakeOn = save.shake; f.look = look(); f.reset(e.sim); backFx = f
        // the first part runs unseen, so the camera and your tail are where they were
        var k = 0; while (e.left > 126 && !e.broken) { e.next(); e.sim.events.clear(); f.afterStep(e.sim); if (++k % 2 == 0) f.update(e.sim, 1 / 60f, 1 / 60f, false) }
        endHold = 0f; replayAcc = 0f
        go(Mode.REPLAY); hush(0.15f); audio?.play("rise", 0.35f, -8f)
        if (e.broken) finish()
    }

    private fun replay(real: Float) {
        val e = echo; val f = backFx
        if (e == null || f == null) { finish(); return }
        val left = e.left * Tuning.DT; val go = if (e.sim.dead || e.left == 0) 0.10f else if (left > 0.45f) 0.75f else 0.34f
        val dt = real * go; replayAcc += dt
        while (replayAcc >= Tuning.DT) { replayAcc -= Tuning.DT; if (e.left > 0 && !e.sim.dead) { e.next(); f.afterStep(e.sim); for (q in e.sim.events) if (q.type != Ev.DEATH && q.type != Ev.WARN) f.on(q, e.sim); if (e.sim.dead) { audio?.play("hit", 0.6f, -7f); f.bump(0.7f) }; e.sim.events.clear() } }
        if (e.broken) { finish(); return }
        if (e.sim.dead || e.left == 0) endHold += real
        f.update(e.sim, real, dt, false)
        if (drawing) r.draw(e.sim, f, (replayAcc / Tuning.DT).coerceIn(0f, 1f), false, 0.80f, 0.82f * min(1f, modeTime * 5f))
        val u = ui.u; val w = ui.w; val a = min(1f, modeTime * 4f)
        // whoever did it
        val star: Star? = if (sim.by != null) e.sim.stars.firstOrNull { it.seed == culpritSeed && it.r0 == culpritR } ?: (if (e.sim.dead) e.sim.by else null) else null
        val beast = if (sim.byHunter != null) e.sim.pack.all.firstOrNull { it.seed == culpritSeed } else null
        val coil = if (sim.cause == Cause.SERPENT) e.sim.trail.let { q -> q.it?.let { floatArrayOf(q.x(it.lag), q.y(it.lag), q.wide()) } } else null
        val x = star?.x ?: beast?.x ?: coil?.get(0); val y = star?.y ?: beast?.y ?: coil?.get(1); val rad = star?.r ?: beast?.r ?: coil?.get(2) ?: 0f
        val (what, advice) = why(sim.cause)
        if (x != null && y != null) ring(f, x, y, rad, 1f, 0.24f, 0.12f, a, name(sim.cause))
        // nobody may take this for the game itself: no colour, dark bars, and it says what it is
        val bar = 232f * u; ui.panel(-10f, ui.top - bar, w + 20f, ui.h - ui.top + bar + 20f, 0f, 0f, 0f, 0.01f, 0.86f * a); ui.panel(-10f, -10f, w + 20f, ui.bottom + 512f * u, 0f, 0f, 0f, 0.01f, 0.86f * a)
        ui.center("RUN OVER", ui.huge, ui.top - 12f * u, 1f, 0.95f, 0.88f, a)
        val rw = ui.width("REPLAY OF YOUR LAST MOMENT", ui.mid); val ry = ui.top - 152f * u; val rx = (w - rw - 52f * u) / 2
        ui.panel(rx, ry - 30f * u, 30f * u, 30f * u, 30f * u, 1f, 0.22f, 0.14f, a * (if ((modeTime * 1.6f) % 1f < 0.6f) 1f else 0.15f)); ui.text("REPLAY OF YOUR LAST MOMENT", ui.mid, rx + 52f * u, ry, rw + 20f, Align.left, 1f, 0.72f, 0.52f, a)
        ui.panel(40f * u, ui.bottom + 316f * u, w - 80f * u, 168f * u, 44f * u, 0.04f, 0.02f, 0.09f, 0.80f * a, 1f, 0.42f, 0.28f, 0.7f * a, 2f * u)
        ui.center(what, ui.big, ui.bottom + 460f * u, 1f, 0.80f, 0.62f, a, min(1f, (w - 130f * u) / (ui.width(what, ui.big) + 1f)))
        ui.center(advice, ui.small, ui.bottom + 372f * u, 0.95f, 0.93f, 1f, a, min(1f, (w - 130f * u) / (ui.width(advice, ui.small) + 1f)))
        // the same place as on the next screen, so the way back into the game is never further away
        val bh = 150f * u; val by = ui.bottom + 140f * u; val bw = min(w - 80f * u, 900f * u); val half = (bw - 28f * u) / 2; val ready = modeTime > 0.6f          // a thumb that was still playing must not press anything
        if (ui.primary("PLAY AGAIN", (w - bw) / 2, by, bw, bh, 0.5f + 0.5f * sin(modeTime * 4f)) && ready) { wrap(); again(); return }
        val p = drillFor(sim)
        if (p >= 0) { if (ui.secondary("Practice this", (w - bw) / 2, ui.bottom + 6f * u, half, 108f * u) && ready) { practice(p); return } }
        if (ui.secondary("Skip", if (p >= 0) (w - bw) / 2 + half + 28f * u else (w - half) / 2, ui.bottom + 6f * u, half, 108f * u) && ready) { finish(); return }
        if (endHold > 1.0f) finish()
    }

    /** A ring that stays round something on the screen, with its name beside it. */
    private fun ring(f: Fx, x: Float, y: Float, rad: Float, cr: Float, cg: Float, cb: Float, a: Float, word: String) {
        val u = ui.u; val w = ui.w; val k = w * 0.5f / f.half(); val cx = (x - f.camX) * k + w * 0.5f; val cy = (y - f.camY) * k + ui.h * 0.5f
        val d = (rad * k + (20f + 6f * sin(wall * 7f)) * u) * 2f
        ui.panel(cx - d / 2, cy - d / 2, d, d, d, 0f, 0f, 0f, 0f, cr, cg, cb, a, 6f * u, 20f * u * a, 0.3f)
        if (word.isNotEmpty()) {          // on its own dark plate, or a bright star swallows it
            val tw = ui.width(word, ui.mid) + 56f * u; val th = 66f * u; val lx = (cx - tw / 2).coerceIn(20f * u, max(20f * u, w - tw - 20f * u)); val ly = (cy + d / 2 + 16f * u).let { if (it > ui.top - 320f * u) cy - d / 2 - 16f * u - th else it }.coerceIn(ui.bottom + 530f * u, ui.top - 320f * u)
            ui.panel(lx, ly, tw, th, th, 0.10f, 0.02f, 0.03f, 0.86f * a, cr, cg, cb, a, 3f * u); ui.text(word, ui.mid, lx, ly + th / 2 + ui.mid.capHeight / 2, tw, Align.center, 1f, 0.86f, 0.76f, a)
        }
    }
    private fun name(c: Cause) = when (c) { Cause.GIANT -> "THE GIANT"; Cause.HEAVY -> "ARMORED STAR"; Cause.STAR -> "THIS STAR"; Cause.CINDER -> "DEAD STAR"; Cause.TWIN -> "THE OTHER TWIN"; Cause.MOON -> "THE MOON"; Cause.BEAM -> "ITS BEAM"; Cause.COMET -> "COMET"; Cause.WELL -> "ROGUE HOLE"; Cause.PLATE -> "A PLATE"; Cause.HUNTER -> "THE HUNTER"; Cause.SERPENT -> "THE SERPENT"; Cause.NOVA -> "IT BLEW UP"; else -> "" }
    /** Which of the six giants this one fights like. */
    private fun kin(s: Sim): Int { val g = s.galaxy; return if (s.setup.first != null && s.depth == 0) 0 else if (s.depth < Galaxies.all.size) s.depth else if (g.giantPlates) 5 else if (g.giantHurls) 3 else if (g.giantBreathes) 4 else if (g.giantBeams) 2 else 1 }
    /** The practice sky for what ended this run, or -1. */
    private fun drillFor(s: Sim): Int = when (s.cause) {
        Cause.GIANT, Cause.PLATE -> 20 + kin(s); Cause.HEAVY -> 1; Cause.CINDER -> 7; Cause.TWIN -> 2; Cause.MOON -> 8; Cause.BEAM -> if (s.by?.kind == Kind.GIANT) 22 else 9
        Cause.COMET -> 10; Cause.WELL -> 11; Cause.HUNTER -> 13; Cause.SERPENT -> 19; Cause.NOVA -> 14; Cause.HUNGER -> 6; Cause.STAR -> 0; else -> -1 }

    // ------------------------------------------------------------------ first meetings

    private var meet: Meet? = null; private var focus: Focus? = null; private var meetTime = 0f; private var meetWait = 2f; private var meetN = 0; private var meetShut = false; private var meetScan = 0f
    /** Something new is being explained right now. */
    val explaining get() = meet != null && !meetShut
    private fun endMeet() { meet = null; placed = null; focus = null; fx.meet = 0f; fx.still = 0f; lessonHold = false; easing = 0f }

    // Words that wait. The sky slows, then stands still until a finger says go on, and then it comes back gently.
    /** A new run waits, with its first star marked, until a thumb comes down. A phone nobody holds neither flies nor scores. */
    private var asleep = false
    /** Seconds without any touch, and whether that is why the run is paused. */
    private var idle = 0f; private var dozed = false
    private val waits get() = asleep && mode == Mode.PLAY && tutor == null && !sim.waiting && sim.time >= FIRST_LOOK
    private fun watchful(real: Float) {
        val down = fingers.isNotEmpty() || tapped
        if (bot != null || tape != null) { asleep = false; idle = 0f; return }
        if (mode != Mode.PLAY || paused || sim.dead) { idle = 0f; return }
        if (asleep && down && !sim.waiting && tutor == null) { asleep = false; flight?.note("FIRST TOUCH after ${tenths(modeTime)}"); Gdx.app.log("StarRipper", "SR first touch, score ${sim.score.toLong()}"); audio?.play("tap", 0.4f, 2f) }
        idle = if (down || waits || holding || sim.waiting) 0f else idle + real
        if (idle > DOZE) { setPaused(true); dozed = true; flight?.note("NOBODY THERE"); Gdx.app.log("StarRipper", "SR nobody there") }
    }
    private var lessonHold = false; private var taughtAt = -1
    private var holdTime = 0f; private var lastFinger = -9f
    /** What the thumb was doing when the sky stopped. It goes on doing that until the sky is moving again. */
    private var held = false; private var easing = 0f; private var easeLong = 1f
    val holding get() = meet != null && !meetShut || lessonHold
    private fun hold() { holdTime = 0f; lastFinger = wall; held = sim.held }
    private fun goOn() {
        if (!holding) return
        flight?.note("read for ${tenths(holdTime)}")
        if (meet != null) { meetShut = true; meetTime = 0f }
        lessonHold = false; sim.shelter(); ease(if (sim.tether != null) 0.9f else 0.5f); audio?.play("tap", 0.5f, 3f)
    }
    /** The sky comes back from a standstill, and there is time to put the thumb back where it was. */
    private fun ease(long: Float) { easing = long; easeLong = long }
    /** Time stands still, or is only just coming back: the thumb doesn't count yet. */
    private val frozen get() = holding || easing > 0f
    private fun waitFor(real: Float) {
        if (holding) {
            holdTime += real; easing = 0f
            if (bot != null && holdTime > 1.2f + 0.02f * (meet?.line?.length ?: 60)) goOn()
        } else if (easing > 0f) easing = max(0f, easing - real)
        if (holding) { fx.meet += (1f - fx.meet) * (1f - exp(-real * 14f)); fx.still = min(1f, max(fx.still, (holdTime - 0.5f) / 0.8f)) }
        else { val q = 1f - easing / easeLong; fx.still = 0f; if (easing > 0f) fx.meet = min(1f, 1f - q * q) else { fx.meet *= exp(-real * 9f); if (fx.meet < 0.01f) fx.meet = 0f } }
    }
    private fun lessonWords() {
        val l = tutor ?: return
        if (tape != null || l.done || lessonHold || taughtAt == l.at || sim.waiting || (if (l.at == 0) modeTime < 0.55f else l.cheer < 1.15f)) return
        taughtAt = l.at; lessonHold = true; hold()
    }
    /** The button under words that wait. */
    private fun goButton(px: Float, py: Float, pw: Float, a: Float) {
        val u = ui.u; val t = if (sim.tether != null) "HOLD TO GO ON" else "TAP TO GO ON"; val k = min(1f, holdTime * 3f - 0.6f).coerceIn(0f, 1f) * a; val b = 0.5f + 0.5f * sin(wall * 4f)
        val bw = 520f * u; val bh = 88f * u; val x = px + (pw - bw) / 2
        ui.panel(x - 3f * b * u, py - 2f * b * u, bw + 6f * b * u, bh + 4f * b * u, bh, 1f, 0.45f, 0.12f, k, 1f, 0.62f, 0.30f, k, 3f * u, (16f + 14f * b) * u * k, 0.8f)
        ui.text(t, ui.ink, x, py + bh / 2 + ui.ink.capHeight * 0.74f / 2, bw, Align.center, 0.13f, 0.03f, 0.05f, k, 0.74f)
        if (holdTime > 0.35f) ui.hit(GO, x, py, bw, bh, 6f * u)
    }
    /** Will this still be explained when it shows up? Someone who already played a lot gets at most a few in one run. */
    private fun pending(id: Int) = save.hints && tutor == null && save.met shr id and 1L == 0L && meetN < (if (save.vet) 3 else 8)
    private fun plain(x: Float, y: Float, rad: Float): Boolean { val a = sx(x); val b = sy(y); val m = min(60f * ui.u, rad * 9f * ui.u); return a > m && a < ui.w - m && b > ui.bottom + 130f * ui.u && b < ui.top - 250f * ui.u }

    private fun meeting(real: Float) {
        val m = meet
        if (m != null) {
            meetTime += real
            if (!meetShut && (sim.waiting || hitGlow > 1.5f)) { meetShut = true; meetTime = 0f; ease(0.4f) }
            if (meetShut && meetTime > 0.45f) { meet = null; placed = null; focus = null; meetWait = 9f }
        } else {
            meetWait -= real; meetScan -= real
            if (meetWait <= 0f && meetScan <= 0f && save.hints && !sim.waiting && bannerTime >= bannerLong && later == null && sim.safe < 0.3f && calmNow()) {
                meetScan = 0.1f
                for (q in Meets.all) if (pending(q.id)) { val f = q.find(sim, ::plain) ?: continue
                    sim.shelter(); meet = q; focus = f; meetTime = 0f; meetShut = false; meetN++; hold(); flight?.note("words: ${q.title}"); save.met = save.met or (1L shl q.id) or (if (q.id == 9) 1L shl 3 else 0L); save.flush()
                    audio?.play("power", 0.45f, if (q.bad) -5f else 5f); buzz(30, 0.4f); Gdx.app.log("StarRipper", "SR first meeting ${q.id} ${q.title}"); break }
            }
        }
    }
    /** No ring closing, nothing about to hit, no hunter about to jump: a moment in which stopping the sky takes nothing away. */
    private fun calmNow() = (sim.tether?.let { sim.danger > 1.3f && !sim.badFling && it.h > 0.45f && it.fuse > 1.5f && !(it.ghost && it.ghostClock > Tuning.GHOST_LIT - 1f) } ?: (sim.fear > 1.1f)) && sim.pack.all.none { it.locked || it.mood == Hunter.Mood.LUNGE } && (sim.trail.it?.near != true) && sim.time > 2f

    private var placed: Meet? = null; private var place = 0.18f
    /** The ring round the new thing, a line to it, and one sentence. */
    private fun showMeet() {
        val m = meet ?: return; val f = focus ?: return; val u = ui.u; val w = ui.w
        val a = if (meetShut) max(0f, 1f - meetTime / 0.45f) else min(1f, meetTime * 7f); val since = if (meetShut) 9f else meetTime
        val cr = if (m.bad) 1f else 0.45f; val cg = if (m.bad) 0.42f else 0.95f; val cb = if (m.bad) 0.20f else 1f
        val fx0 = sx(f.x); val fy0 = sy(f.y)
        val pw = min(w - 48f * u, 1000f * u); val px = (w - pw) / 2; val words = min(160f * u, ui.tall(m.line, ui.small, pw - 88f * u, 1.1f)); val ph = 254f * u + words
        // the words go where they hide nothing they speak of, and rather below than above
        fun hides(y: Float) = listOf(fy0, f.other?.let { sy(it.y) } ?: fy0).count { it > y - f.r * 60f * u - 40f * u && it < y + ph + f.r * 60f * u }
        if (m !== placed) { placed = m; place = if (f.sky || f.bar) 0.18f else listOf(0.18f, 0.57f, 0.085f).minByOrNull { hides(ui.h * it) }!! }; val py = ui.h * place; val low = fy0 > py + ph / 2
        if (f.bar) { val mw = 560f * u; ui.panel((w - mw) / 2, ui.bottom + 8f * u, mw, 62f * u, 62f * u, 0f, 0f, 0f, 0f, cr, cg, cb, a, 5f * u, 18f * u * a) }
        else if (!f.sky) for (o in listOf(f.hunter ?: f.star, f.other)) {
            if (o == null && f.other != null || o == null && (f.hunter != null || f.star != null)) continue
            val ox = (o as? Hunter)?.x ?: f.x; val oy = (o as? Hunter)?.y ?: f.y; val fx0 = sx(ox); val fy0 = sy(oy)
            val d = (f.r / fx.half() * 0.5f * w + (22f + 90f * exp(-since * 7f) + 5f * sin(wall * 7f)) * u) * 2f
            val ey = if (low) py + ph else py; val dx = w / 2 + (fx0 - w / 2) * 0.55f - fx0; val dy = ey - fy0; val l = hypot(dx, dy); val on = l - d / 2 - 4f * u
            if (on > 12f * u && open(ox, oy, wx(fx0 + dx), wy(ey), o)) { val ang = atan2(dy, dx); val mx = fx0 + dx / l * (d / 2 + on / 2); val my = fy0 + dy / l * (d / 2 + on / 2); ui.panel(mx - on / 2, my - 2f * u, on, 4f * u, 4f * u, cr, cg, cb, 0.8f * a, rot = ang) }
            ui.panel(fx0 - d / 2, fy0 - d / 2, d, d, d, 0f, 0f, 0f, 0f, cr, cg, cb, a, 6f * u, 22f * u * a, 0.3f)
        }
        ui.panel(px, py, pw, ph, 46f * u, 0.045f, 0.025f, 0.10f, 0.90f * a, cr, cg, cb, 0.85f * a, 3f * u, 18f * u * a)
        ui.panel(px + 30f * u, py + ph - 22f * u, 124f * u, 48f * u, 48f * u, cr, cg, cb, a, 1f, 1f, 1f, 0.6f * a, 2f * u)
        ui.text("NEW", ui.ink, px + 30f * u, py + ph + 2f * u + ui.ink.capHeight * 0.52f / 2, 124f * u, Align.center, 0.10f, 0.02f, 0.05f, a, 0.52f)
        ui.center(m.title, ui.big, py + ph - 34f * u, cr * 0.5f + 0.5f, cg * 0.5f + 0.5f, cb * 0.5f + 0.5f, a, min(1f, (pw - 60f * u) / (ui.width(m.title, ui.big) + 1f)))
        ui.para(m.line, ui.small, px + 44f * u, py + ph - 116f * u, pw - 88f * u, 164f * u, 0.96f, 0.94f, 1f, a, 1.1f, Align.center)
        if (!meetShut) goButton(px, py + 22f * u, pw, a)
    }

    /** Is there nothing between the ringed thing and its words? A line across another danger would point at that one. */
    private fun open(ax: Float, ay: Float, bx: Float, by: Float, self: Any?): Boolean {
        fun near(x: Float, y: Float, r: Float): Boolean { val dx = bx - ax; val dy = by - ay; val q = (((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy + 1e-4f)).coerceIn(0f, 1f); return hypot(ax + dx * q - x, ay + dy * q - y) < r }
        return !near(sim.x, sim.y, sim.radius * 2.5f) && sim.stars.none { it !== self && !it.dead && near(it.x, it.y, if (it.burning) it.nova else it.r) } && sim.pack.all.none { it !== self && near(it.x, it.y, it.r) }
    }
    private fun wx(x: Float) = fx.camX + (x - ui.w * 0.5f) / (ui.w * 0.5f / fx.half())
    private fun wy(y: Float) = fx.camY + (y - ui.h * 0.5f) / (ui.w * 0.5f / fx.half())

    /** Writes down what this run has earned so far. Safe at any moment: leaving the app in the middle of a run loses nothing. */
    private fun settle() {
        val t = tally ?: return
        t.look(sim, 0f)
        val sc = sim.score.toLong()
        fun fresh(c: Count) = (t[c] - t.banked[c.ordinal]).toInt()
        save.stars += fresh(Count.STARS); save.giants += fresh(Count.GIANTS); save.perfect += fresh(Count.PERFECT)
        if (daily) { if (save.day != runDay) { if (runDay > save.day) { save.day = runDay; save.dayBest = sc } } else save.dayBest = max(save.dayBest, sc) }
        else { if (save.num("jday") != runDay) { if (runDay > save.num("jday")) { save.num("jday", runDay); save.num("jbest", sc) } } else save.num("jbest", max(save.num("jbest"), sc)); ledger.score(board, sc); save.reached = max(save.reached, sim.depth) }
        if (!counted && sim.time > 3f) { counted = true; save.runs++ }
        records.write(t)
        val g = progress.bank(t, runDay, maiden); gained += g.done; if (g.newSeal) sealNow = true; if (g.week != null) weekNow = g.week
        save.flush()
        Gdx.app.log("StarRipper", "SR written points=${progress.points} best=${save.best} missions=${progress.missionsDone}")
    }

    /** Off the playing field: only the pad, and a little pulse if asked. */
    private fun hush(beat: Float) { audio?.apply { rip = 0f; wind = 0f; rumble = 0f; drums = 0f; sky = 0f; pulse = beat; pad = 0.9f; speed = 1f } }

    fun setPaused(p: Boolean) {
        if (mode != Mode.PLAY && p) return
        lively = 0f; since = 0
        paused = p; settings = false; fingers.clear(); ui.forgetTouch(); idle = 0f; if (!p) dozed = false
        if (!p) { awake(); guard.settle(); if (!holding && mode == Mode.PLAY && !sim.waiting && !sim.dead) { held = sim.held; ease(if (sim.tether != null) 0.9f else 0.35f) } }
        flight?.note(if (p) "PAUSED" else "RESUMED"); oddMarked = false
        if (p) { hush(0.25f); shelve() }
    }
    private var oddMarked = false

    override fun pause() { if (mode == Mode.PLAY && tutor == null && !sim.dead) settle(); save.flush(); if (mode == Mode.PLAY && !sim.dead) setPaused(true); fingers.clear(); audio?.sleep(); flight?.note("APP LEFT"); shelve(); shelf.sync() }
    private var contextId = 0L
    override fun resume() { stale = true; audio?.wake(); fingers.clear(); guard.settle(); awake() }
    override fun dispose() { audio?.close(); painting?.dispose(); r.dispose(); ui.dispose(); witness.dispose() }

    // ------------------------------------------------------------------ the frame

    private var drawn = 0; private var mapIn = 0f; private var pace = 0; private var lastBusy = 0.0; private var slow = 0          // slow frames written down in this flight
    /** Seconds since a finger or a change. A screen only rests once its last change has surely been drawn. */
    private var lively = 0f; private var since = 0
    override fun render() {
        if (stale || witness.births != born) { revive(); if (stale || gone) return }
        if (drawn == 0) phone.step("first frame")
        val raw = Gdx.graphics.deltaTime
        val t0 = System.nanoTime()
        if (raw > 0.030f && raw < 1f && mode == Mode.PLAY && !paused && !waits && slow < 80) flight?.let { slow++; it.note("SLOW ${Flight.tenths(raw * 1000f)} ms, of which the game itself took ${Flight.tenths(lastBusy.toFloat())}") }
        try { frame(raw); lastBusy = (System.nanoTime() - t0) / 1e6; if (mode == Mode.PLAY && !paused) { busySum += lastBusy; busyN++ } } catch (e: Throwable) { flight?.let { it.note("CRASH $e at ${e.stackTrace.take(4).joinToString(" < ")}"); it.marked = true }; shelve(); shelf.sync(); throw e }
        if (drawn < 20 && ++drawn == 20) phone.step("")
    }

    /** One frame of [raw] real seconds. The test bench calls this with a fixed step. */
    fun frame(raw: Float) {
        val busy = mode == Mode.DYING || mode == Mode.REPLAY || mode == Mode.PLAY && !paused && !waits; if (busy != alight) { alight = busy; phone.stayLit(busy) }
        val real = raw.coerceIn(0.0005f, 0.066f)
        wall += real; modeTime += real; lively += raw; since++
        ui.begin(); val open = pages.page
        if (backAsked) { backAsked = false; back() }
        if (guard.frame(raw, phone.refresh, mode == Mode.PLAY && !paused, quiet = sim.waiting || sim.tether == null, hot = phone.heat >= 2)) {
            save.sharp = (guard.scale * 100).toInt()
            r.resize(r.outW, r.outH, guard.scale)
            if (guard.cap != pace) { pace = guard.cap; if (!save.saver) phone.wantFps(pace) }
            flight?.note("PICTURE sharp ${(guard.scale * 100).toInt()}%" + (if (guard.capped) ", held at ${guard.cap}" else ""))
            Gdx.app.log("StarRipper", "SR guard scale=${guard.scale} held=${guard.cap}")
        }
        if (mode == Mode.RESULT) result(real)
        else if (mode == Mode.REPLAY) replay(real)
        else {
            val sheet = pages.page != Pages.Page.NONE
            if (!paused && !sheet) world(real)
            val lead = 1f
            if (drawing && !sheet) r.draw(sim, fx, (acc / Tuning.DT).coerceIn(0f, 1f), mode == Mode.PLAY && !paused, if (paused) 0.55f else if (mode == Mode.DYING) min(0.85f, modeTime * 1.6f) else 0f, (if (paused) 0.42f else 1f) * lead * min(1f, modeTime * 3f + (if (mode == Mode.DYING) 1f else 0.25f)))
            when {
                sheet || (settings && mode == Mode.TITLE) -> { }
                mode == Mode.TITLE -> title()
                paused -> if (!settings) pauseMenu()
                else -> hud(real)
            }
        }
        if (settings) settingsSheet()
        if (pages.page != Pages.Page.NONE && pages.page == open) {          // never in the frame that opened it, or one tap would press two things
            pages.busy = mode == Mode.PLAY; pages.today = today(); pages.left = untilMidnight()
            when (pages.draw(ui, r, real, wall) { audio?.play("tap", 0.5f); save.flush() }) { "send" -> sendFlights(false); "keep" -> sendFlights(true); "close" -> { pages.close(); fx.look = look(); awake() }; "daily" -> beginDaily(); "start" -> { val d = pages.start; pages.close(); begin(d) }; "practice" -> practice(pages.start) }
        }
        if (save.fps) readout()
        ui.flush()
        ui.endTouches()
        mapIn -= raw; if (mapIn <= 0f) { mapIn = 0.4f; ui.map()?.let { Gdx.app.log("StarRipper", "SR buttons $it") } }
        tapped = false
        // nothing moves behind a pause menu or a finished painting, so stop drawing until a finger lands
        val still = if (pages.page != Pages.Page.NONE) !pages.moving && pages.page != Pages.Page.DAILY else paused || (mode == Mode.RESULT && draw >= 1f && modeTime > 6f)
        if (still && lively > 1f && since > 5 && Gdx.graphics.isContinuousRendering) Gdx.graphics.isContinuousRendering = false
        else if (!still && !Gdx.graphics.isContinuousRendering) awake()
    }

    private fun back() {
        when {
            pages.page != Pages.Page.NONE -> { pages.close(); fx.look = look(); awake() }
            settings -> settings = false
            paused && tutor != null -> unlearn(false)
            mode == Mode.REPLAY -> finish()
            paused -> toTitle()
            mode == Mode.PLAY -> setPaused(true)
            mode == Mode.RESULT -> toTitle()
            mode == Mode.TITLE -> Gdx.app.exit()
            else -> {}
        }
    }

    private fun world(real: Float) {
        flight?.let { it.wall += real; paceIn -= real; if (paceIn <= 0f && mode == Mode.PLAY) { paceIn = 5f; it.note("PACE ${pace().replace("   ", ", ")}, heat ${phone.heat}, ${r.particles.count} sparks, cpu ${Flight.tenths((busySum / max(1, busyN)).toFloat())} ms" + (r.clock?.report()?.let { g -> if (g.isEmpty()) "" else ", $g" } ?: "")); busySum = 0.0; busyN = 0 } }
        val dt = real * fx.speed
        acc = min(acc + dt, Tuning.DT * 12f)
        var first = true
        watchful(real); if (paused) return; if (waits) acc = 0f
        while (acc >= Tuning.DT) {
            val b = bot          // asked at every step: a test that takes the bot away when a gift comes means it from that moment on
            acc -= Tuning.DT
            if (!sim.dead) {
                val press = if (tape != null) tape!!() else if (frozen) held else b?.press(sim) ?: (fingers.isNotEmpty() || (tapped && first))
                val l = tutor
                if (l != null) { val at = l.at; l.step(press); if (l.at != at) { audio?.play("power", 0.7f, l.at.toFloat()); buzz(60, 0.8f) } } else sim.step(press)
                fx.afterStep(sim)
            }
            if (sim.tether != null) gripped += Tuning.DT
            first = false
            for (e in sim.events) { fx.on(e, sim); watch?.invoke(e); tally?.on(e); if (mode != Mode.TITLE) { flight?.on(e); react(e) } }
            sim.events.clear()
        }
        if (mode == Mode.PLAY) { if (tutor != null) lessonWords() else if (tally != null && tape == null && !asleep) meeting(real); waitFor(real) } else { fx.meet = 0f; fx.still = 0f }
        tally?.let { if (mode == Mode.PLAY) { if (!sim.waiting && !waits) it.look(sim, dt); follow(real, it) } }
        if (fx.sky < 1f) fx.sky = min(1f, fx.sky + real * 0.55f)
        val low = if (mode == Mode.PLAY && sim.rippedTotal > 0) (1f - (sim.mass - Tuning.STARVE_MASS) / 7f).coerceIn(0f, 1f) else 0f
        // the first lessons, and one of the powers, slow the world while the ring closes
        val t = sim.tether
        val learn = mode == Mode.PLAY && t != null && (save.timed < 4 || tutor?.slow == true) && sim.danger < sim.now + 0.30f
        val sense = sim.has(Power.SENSE) > 0 && sim.danger < sim.now + 0.12f
        fx.sense += ((if (learn || sense) 1f else 0f) - fx.sense) * (1f - exp(-real * 16f))
        if (sim.finale) { sparkle -= real; if (sparkle <= 0f) { sparkle = 0.22f; fx.firework(sim) } }
        if (sim.waiting) { if (offerAge == 0f) { fingers.clear(); ui.forgetTouch(); shelve() }; offerAge += real } else offerAge = 0f
        hitGlow = max(0f, hitGlow - real)
        fx.danger += (low * (0.65f + 0.35f * sin(wall * 9f)) - fx.danger) * (1f - exp(-real * 6f))
        fx.update(sim, real, dt, sim.dead)
        mix(real)
        if (mode == Mode.TITLE && sim.dead && modeTime > 0f) { deadFor += real; if (deadFor > 1.6f) { deadFor = 0f; demo() } }
        if (mode == Mode.PLAY && sim.dead) { go(Mode.DYING); fx.danger = 0f; endMeet(); settle() }          // written down at once, so even a killed app keeps it
        if (mode == Mode.DYING && modeTime > 1.15f && canReplay()) startReplay()
        else if (mode == Mode.DYING && modeTime > 1.6f) finish()
    }
    private var deadFor = 0f

    /** Watches for finished missions, a beaten best, things met for the first time, and picks what to chase next. */
    private fun follow(real: Float, t: Tally) {
        seeIn -= real
        if (seeIn <= 0f) {
            seeIn = 0.3f
            for (m in progress.finished(t)) if (told.add(m.id)) toast("MISSION DONE", m.text)
            if (oldBest > 0 && !beaten && sim.score > oldBest) { beaten = true; toast(if (daily) "TODAY'S BEST BEATEN" else "NEW BEST", "Every point from here is new ground") }
            else if (todayBest > 0 && !topped && sim.score > todayBest) { topped = true; toast("BEST OF TODAY", "${num(oldBest - sim.score.toLong())} more to your best ever") }
            if (daily && t[Count.DAILY] > 0 && !pages.sealed && told.add("seal")) toast("TODAY'S SEAL IS YOURS", "Now see how far this sky goes")
            notice()
        }
        chaseIn -= real
        if (chaseIn <= 0f) { chaseIn = 0.25f; chase = next(t) }
    }
    private fun toast(a: String, b: String) { toasts += "$a\n$b" }

    /** The closest thing to reach right now: your best score, a mission, or the next galaxy. */
    private fun next(t: Tally): Triple<String, String, Float>? {
        val sc = sim.score.toLong()
        val near = progress.active.filter { it.id !in told && t.counts(it) }.map { m -> m to progress.have(m, t).toFloat() / m.need }.filter { it.second > 0f }.maxByOrNull { it.second }
        if (todayBest > sc && sc > todayBest * 0.4) return Triple("TODAY'S BEST", num(todayBest - sc), sc.toFloat() / todayBest)
        if (oldBest > sc && (sc > oldBest * 0.4 || near == null || near.second < 0.3f)) return Triple(if (daily) "TODAY'S BEST" else "TO YOUR BEST", num(oldBest - sc), sc.toFloat() / oldBest)
        if (near != null) { val m = near.first; return Triple("MISSION", num(min(progress.have(m, t), m.need)) + " / " + num(m.need) + " " + unit(m.count), near.second) }
        return null
    }
    private fun unit(c: Count) = when (c) { Count.STARS -> "stars"; Count.ARMORED -> "armored"; Count.TWINS -> "twins"; Count.PULSARS -> "pulsars"; Count.GHOSTS -> "ghosts"; Count.PERFECT -> "perfect"; Count.GREAT -> "great"; Count.CLOSE -> "close"; Count.GIANTS, Count.WILD, Count.CLEAN, Count.DAILY -> "giants"; Count.HUNTERS -> "hunters"; Count.SERPENTS -> "serpents"; Count.CUTS -> "cuts"; Count.DODGES -> "dodged"; Count.DANGER -> "danger"; Count.WONDERS -> "seen"; Count.GOLD -> "golden"; Count.FINISH, Count.HARD -> "journey"
        Count.HOLE_SECONDS, Count.SECONDS -> "s"; Count.CHAIN -> "chain"; Count.ROW -> "in a row"; Count.MASS -> "mass"; Count.SCORE -> ""; Count.GALAXY -> "galaxy" }

    /** What is near you is no mystery any more: the guide shows it from now on. */
    private fun notice() {
        var v = save.seen; val far = fx.viewW
        fun met(i: Int) { v = v or (1L shl i) }
        for (o in sim.stars) {
            if (abs(o.x - sim.x) > far * 0.6f || abs(o.y - sim.y) > far) continue
            when { o.kind == Kind.PULSAR -> { met(3); met(9) }; o.kind == Kind.COMET -> met(10); o.kind == Kind.WELL -> met(11); o.host != null -> met(8); o.twin != null -> met(2); o.ghost -> met(4)
                o.kind == Kind.GIANT && !daily -> { if (sim.depth < Galaxies.all.size) met(20 + sim.depth); if (o.plates) met(12); if (o.beams) met(9) } }
        }
        if (sim.pack.all.isNotEmpty()) met(13); if (sim.trail.it != null) met(19); if (sim.level >= Step.BURN.level) met(14); for (k in 0..3) if (sim.rare.seen shr k and 1 == 1) met(15 + k)
        if (v != save.seen) save.seen = v
    }

    private fun untilMidnight(): String {
        val now = java.time.LocalDateTime.now(); val m = java.time.Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay()).toMinutes() + 1
        return if (m >= 60) "${m / 60} h ${m % 60} min" else "$m min"
    }

    /** Music grows with you. */
    private fun mix(real: Float) {
        val a = audio ?: return
        val live = mode == Mode.PLAY
        a.speed = if (sim.waiting && live) 0.25f else if (live && fx.meet > 0.3f) 0.4f else if (live || mode == Mode.DYING) fx.speed else 1f
        a.pulse = if (!live) 0f else 0.55f + 0.45f * min(1f, sim.mass / 40f)
        a.drums = if (!live) 0f else if (sim.chain >= 2 || sim.blackHole) 0.95f else if (sim.rippedTotal > 0) 0.35f else 0f
        a.sky = if (!live) 0f else if (sim.blackHole) min(1f, 0.5f + sim.chain * 0.06f) else 0f
        a.pad = if (mode == Mode.TITLE) 0.95f else 0.8f
        a.key = sim.galaxy.key
        a.rip = if (live) sim.ripping else 0f
        a.spin = if (live && sim.tether != null) min(1f, hypot(sim.vx, sim.vy) / 30f) else 0f
        a.wind = if (live) ((hypot(sim.vx, sim.vy) - 14f) / 24f).coerceIn(0f, 1f) * 0.6f else 0f
        a.rumble = if (live) fx.hole * min(1f, 0.35f + sim.mass / 200f) else 0f
        // the rip buzz goes quiet while the ring closes, so the warning is all your thumb feels
        if (live && save.buzz && sim.ripping > 0.15f && sim.danger > Tuning.WARN) {
            buzzWait -= real
            if (buzzWait <= 0f) { buzzWait = 0.055f; phone.buzz(16, 0.10f + 0.34f * sim.ripping) }
        }
    }

    private fun pan(x: Float) = ((x - fx.camX) / (fx.viewW * 0.7f)).coerceIn(-0.8f, 0.8f)
    private fun buzz(ms: Int, k: Float) { if (save.buzz) phone.buzz(ms, k) }
    private var firstFinish = false; private var bannerTag = ""
    private fun say(t: String, note: String, long: Float = 1.6f, tag: String = "") { bannerTag = tag; banner = t; bannerNote = note; bannerTime = 0f; bannerLong = max(long, if (note.isEmpty()) 0f else 1.1f + 0.05f * note.length) }

    /** It cost you something: always red, always a number, whatever did it. In the lessons it costs nothing, and still says that it was a hit. */
    private fun lost(e: Event) { floaters += Floater(if (e.value >= 1f && !sim.training) "-${e.value.toInt()} MASS" else "CRASH!", e.x, e.y, true, 1f, 0.30f, 0.22f) }

    private fun react(e: Event) {
        val a = audio; val p = pan(e.x)
        when (e.type) {
            Ev.LATCH -> { a?.play("latch", 0.42f, if (e.star?.kind == Kind.CINDER) -9f else 0f, p); buzz(9, 0.35f); gripped = 0f; if (lesson == 0) { lesson = 1; lessonTime = 0f } }
            Ev.RELEASE -> { a?.play("fling", 0.34f + 0.2f * min(1f, e.value / 40f), (e.value - 26f) * 0.2f, p); if (lesson == 1) { lesson = 2; lessonTime = 0f }
                if (gripped < 0.24f && sim.ripping < 0.05f) { if (++shortTaps == (if (sim.setup.gentle) 3 else 5) && mode == Mode.PLAY && !sim.clinging) { say("HOLD LONGER", "Keep your thumb down until the star breaks", 2.4f); shortTaps = 0 } } else shortTaps = 0 }
            Ev.BURST -> {
                if (e.star?.burning == true) { a?.play("power", 0.45f, 4f, p); floaters += Floater("DEFUSED", e.x, e.y + 1.2f, true, 1f, 0.80f, 0.45f) }
                val s = e.star!!
                a?.bell(e.n, 0.42f, p * 0.6f)
                if (s.kind == Kind.GIANT) { a?.play("giant", 1.0f); buzz(420, 1f) }
                else if (s.dense) { a?.play("layer", 0.55f, 5f, p); a?.play("boom", 0.6f, -2f, p); buzz(60, 1f) }
                else { a?.play("boom", 0.40f + 0.06f * s.r0, 5f - s.r0 * 1.8f, p); buzz(34, 0.75f) }
                chainPop = 1f
                val pts = ((30.0 + s.r0 * 25.0) * e.n).toInt()
                floaters += Floater("+$pts", e.x, e.y, false, 0.6f + s.color.r * 0.4f, 0.6f + s.color.g * 0.4f, 0.6f + s.color.b * 0.4f)
                if (lesson == 2) { lesson = 3; lessonTime = 0f }
            }
            Ev.SWALLOW -> { a?.play("skim", 0.4f, -10f, p); if (e.star?.kind == Kind.COMET) { a?.play("bell", 0.5f, 0f, p); floaters += Floater("COMET EATEN", e.x, e.y, true, 1f, 0.80f, 0.45f) } }
            Ev.CRUMBLE -> if (e.n == 1) { a?.play("rip", 0.55f, -5f, p); buzz(30, 0.5f); if (e.star?.hole == false && eatenTold != sim.giant) { eatenTold = sim.giant; floaters += Floater("EATEN BY THE GIANT", e.x, e.y, false, 1f, 0.72f, 0.40f) } } else { a?.play("crumble", 0.6f, 0f, p); buzz(20, 0.4f) }
            Ev.WARN -> when (e.value.toInt()) {
                1 -> { a?.play("tick", 0.40f, 0f, p); buzz(10, 0.30f) }
                2 -> { a?.play("tick", 0.62f, 5f, p); buzz(14, 0.55f) }
                else -> { a?.play("now", 0.55f, 0f, p); buzz(55, 1f) }
            }
            Ev.TIMED -> {
                val g = e.value.toInt(); save.timed++
                when (g) {
                    3 -> { a?.play("perfect", 0.80f, 0f, p); buzz(36, 1f); floaters += Floater("PERFECT", e.x, e.y, true, 0.70f, 0.95f, 1f) }
                    2 -> { a?.play("skim", 0.9f, 0f, p); buzz(24, 0.8f); floaters += Floater("GREAT", e.x, e.y, true, 1f, 0.82f, 0.40f) }
                    else -> { a?.play("skim", 0.45f, -5f, p); floaters += Floater("GOOD", e.x, e.y, false, 1f, 0.75f, 0.55f) }
                }
            }
            Ev.CALM_OVER -> say("CRASHES COUNT NOW", "Hold near a star to break it, and stay off big ones", 2.6f)
            Ev.HIT -> if (e.n == 2) {
                a?.play("latch", 0.6f, -7f, p); buzz(40, 0.5f); floaters += Floater("NO HARM", e.x, e.y, true, 0.72f, 0.88f, 1f)
                say("BOUNCED OFF", "Crashes are free until your first star breaks", 1.8f)
            } else if (e.n == 3) {          // it came too fast to see: it costs nothing, and says so
                a?.play("latch", 0.6f, -7f, p); buzz(40, 0.5f); floaters += Floater("NO HARM", e.x, e.y, true, 0.72f, 0.88f, 1f)
                if (quickTold++ < 2) say("TOO FAST TO SEE", "That one came out of nowhere, so it cost nothing", 1.8f)
            } else if (e.n == 0) {          // with 1 the shell took it, and says so itself
                a?.play("hit", 0.95f, 0f, p); buzz(140, 1f); hitGlow = 2.4f; lost(e)
                val (t, n) = why(sim.cause); say(t, n, 2.0f)
            }
            Ev.BEAM -> { a?.play("zap", 0.9f, 0f, p); buzz(110, 1f); hitGlow = 1.6f; lost(e); if (sim.giant == null || bannerTime > bannerLong) { val (t, n) = why(Cause.BEAM); say(t, n, 1.7f) } }
            Ev.TWINS -> { a?.bell(e.n + 2, 0.5f, p); floaters += Floater("BOTH TWINS +${e.value.toInt()}", e.x, e.y, true, 0.6f, 1f, 0.85f) }
            Ev.SAVED -> { a?.play("power", 0.9f); buzz(260, 1f); hitGlow = 2.4f; say("SECOND LIFE", "That crash would have ended the run", 2.2f) }
            Ev.OFFER -> { a?.play("power", 0.55f, -5f); buzz(40, 0.5f) }
            Ev.POWER -> { a?.play("power", 0.95f); buzz(90, 0.9f); val w = Power.values()[e.value.toInt()]; say(w.title, w.line, 1.6f); if (sim.depth > sim.startDepth || sim.offer == null) later = name(sim.depth) to sim.galaxy.danger; if (sim.depth == sim.startDepth && sim.offer == null && sim.startDepth > 0) { later = name(sim.depth) to "Danger ${sim.level} from the start. ${sim.galaxy.danger}"; last = law() } }
            Ev.EVOLVE -> { a?.play("evolve", 0.95f); buzz(260, 0.9f); if (tutor == null) say("BLACK HOLE", if (pending(5)) "" else "Small stars are food now. Just touch them.", if (pending(5)) 1.3f else 2.2f) }
            Ev.DEVOLVE -> { if (hitGlow <= 0f && tutor == null) say("COLLAPSED", "Feed to grow back", 1.4f); a?.play("hit", 0.4f, -7f) }
            Ev.GIANT_WAKES -> { a?.play("wake", 0.95f); buzz(200, 0.6f); say("A GIANT WAKES", sim.galaxy.fight, 2.6f) }
            Ev.GIANT_LAYER -> { a?.play("layer", 1.0f, 0f, p); a?.play("boom", 0.8f, -7f, p); buzz(150, 1f); val n = e.value.toInt(); floaters += Floater(if (n == 1) "LAST LAYER" else "$n LAYERS LEFT", e.star!!.x, e.star.y, true, 1f, 0.90f, 0.70f) }
            Ev.WARP -> { if (tally != null && !daily) { val d = sim.depth - 1; val s = sim.fight; if (records.felled(d, s)) { fastest = d; toast("YOUR FASTEST GIANT HERE", Galaxies.label(d) + " in " + tenths(s)) } }; a?.play("warp", 0.9f); say(name(sim.depth), sim.galaxy.danger, 3.0f) }
            Ev.DEATH -> { a?.play("death", 0.95f); buzz(if (e.value > 0.5f) 160 else 320, 1f) }
            Ev.COMET -> { a?.play("zap", 0.7f, -4f, p); a?.play("hit", 0.6f, 4f, p); buzz(120, 1f); hitGlow = 1.6f; lost(e); val (t, n) = why(Cause.COMET); say(t, n, 1.7f) }
            Ev.NERVE -> { a?.play("skim", 0.8f, 7f, p); buzz(22, 0.6f); floaters += Floater("CLOSE! +${num(e.value.toLong())}", e.x, e.y, true, 0.6f, 1f, 1f) }
            Ev.SHELL -> { a?.play("layer", 0.8f, 7f, p); floaters += Floater("SHELL HELD", e.x, e.y, true, 0.7f, 0.95f, 1f) }
            Ev.REGROW -> { a?.play("evolve", 0.4f, 5f, p); floaters += Floater("IT HEALS", e.x, e.y, true, 1f, 0.6f, 0.4f) }
            Ev.HURL -> { a?.play("fling", 0.5f, -8f, p) }
            Ev.FADED -> { a?.play("latch", 0.35f, -12f, p); floaters += Floater("FADED", e.x, e.y, false, 0.95f, 0.8f, 1f) }
            Ev.ECHO -> { a?.play("perfect", 0.4f, 7f, p); floaters += Floater("ECHO", e.x, e.y, false, 0.8f, 1f, 1f) }
            Ev.WAYS -> { a?.play("power", 0.45f, 2f) }
            Ev.ROUTE -> { a?.play("warp", 0.7f, if (e.value > 0.5f) -4f else 2f); buzz(80, 0.8f); if (e.value > 0.5f) { val w = sim.galaxy.twists.last(); say(w.title, w.line, 2.4f); later = name(sim.depth) to sim.galaxy.danger; last = law() } else { later = law(); last = null } }
            Ev.DANGER -> { a?.play("rise", 0.85f, (e.value - 3f) * 0.5f); buzz(180, 0.8f); dangerPop = 1f; val st = Step.at(e.value.toInt()); if (st != null) { val soon = pending(Meets.of(st)); say(st.title, if (soon) "" else st.line, if (soon) 1.3f else 2.6f, "DANGER ${e.value.toInt()}") } else say("DANGER ${e.value.toInt()}", "Everything is a little faster now", 1.8f) }
            Ev.AHEAD -> if (e.value < 0.95f) { a?.play("tick", 0.30f, -7f, p); buzz(12, 0.25f) }
            Ev.HUNTER -> { a?.play("howl", 0.70f, 0f, p); buzz(90, 0.5f); if (!pending(13) && sim.pack.all.size == 1 && sim.pack.broken == 0 && tutor == null && save.seen shr 13 and 1L == 0L) later = "THE HUNTER" to "When its line turns solid, change what you do" }
            Ev.HUNTER_AIMS -> { a?.play("aim", 0.55f, 0f, p) }
            Ev.HUNTER_LOCKS -> { a?.play("tick", 0.8f, 10f, p); buzz(22, 0.9f) }
            Ev.HUNTER_LUNGES -> { a?.play("snap", 0.75f, 0f, p) }
            Ev.HUNTER_HURT -> { a?.play("smack", 0.95f, 0f, p); a?.play("crumble", 0.5f, -3f, p); buzz(90, 1f); floaters += Floater((if (e.value > 1.5f) "RAMMED! " else if (e.value > 0.5f) "IT CRASHED! " else "BLAST HIT IT! ") + e.n + " TO GO", e.x, e.y, true, 1f, 0.80f, 0.45f) }
            Ev.HUNTER_DOWN -> { a?.play("smack", 0.9f, -4f, p); a?.play("giant", 0.6f, 5f, p); a?.play("perfect", 0.6f, -5f, p); buzz(220, 1f); say("HUNTER BROKEN", if (e.value > 1.5f) "You rammed it apart. Another will come" else if (e.value > 0.5f) "It threw itself into a star. Another will come" else "Your blast took it. Another will come", 1.7f) }
            Ev.CLANG -> { a?.play("clang", 0.75f, 0f, p); buzz(26, 0.55f); if (bannerTime > bannerLong || !banner.startsWith("THE HUNTER")) floaters += Floater(if (e.value > 0.5f) "SAFE" else "NOT OPEN YET", e.x, e.y, false, 0.72f, 0.80f, 0.98f) }
            // the three signs: red numbers cost you, gold words cost them, and pale blue means that this touch did nothing
            Ev.GRAZE -> { val gone = e.value > 1.5f; a?.play("clang", if (gone) 0.16f else 0.40f, if (gone) 12f else -5f, p); buzz(20, 0.4f); floaters += Floater(if (gone) "FADED" else "SAFE", e.x, e.y, false, 0.72f, 0.80f, 0.98f) }
            Ev.SCORCH -> { a?.play("hit", 0.9f, -2f, p); buzz(160, 1f); hitGlow = 2.0f; lost(e); val (t, n) = why(Cause.NOVA); say(t, n, 2.0f) }
            Ev.BITE -> { a?.play("hit", 0.95f, -3f, p); a?.play("snap", 0.6f, -5f, p); buzz(180, 1f); hitGlow = 2.4f; lost(e); val (t, n) = why(if (e.n == 1) Cause.SERPENT else Cause.HUNTER); say(t, n, 2.0f) }
            Ev.DODGE -> { a?.play("skim", 0.85f, 5f, p); buzz(24, 0.7f); floaters += Floater("DODGED +${num(e.value.toLong())}", e.x, e.y, true, 0.65f, 1f, 0.85f) }
            Ev.NOVA -> { a?.play("boom", 0.75f, -5f, p); if (sim.training && sim.cause == Cause.NOVA && sim.safe > 0.98f) { buzz(160, 1f); hitGlow = 2.0f; val (t, n) = why(Cause.NOVA); say(t, n, 2.0f) } else buzz(40, 0.5f) }
            Ev.WONDER -> { a?.play("wonder", 0.9f); buzz(120, 0.6f); val w = Wonder.values()[e.value.toInt()]; val soon = pending(Meets.of(w)); say(w.title, if (soon) "" else w.line, if (soon) 1.2f else 2.8f, "RARE") }
            Ev.WONDER_ENDS -> { }
            Ev.SPARK -> { a?.play("count", 0.35f, (sim.chain % 8).toFloat() + 4f, p) }
            Ev.GOLD -> { a?.play("wonder", 0.8f, 7f); a?.play("power", 0.95f); buzz(300, 1f); val w = Power.values().getOrNull(e.value.toInt()); say(w?.title ?: "PURE GOLD", w?.line ?: "You already have every power", 2.6f, "THE GOLDEN STAR GIVES YOU") }
            Ev.JUMP -> { a?.play("warp", 0.9f, 5f); buzz(260, 1f); say("THROUGH!", "Five stars closer to the giant, and nothing behind you", 2.2f) }
            Ev.FINISH -> { a?.play("wonder", 1f); a?.play("giant", 0.8f, -3f); buzz(500, 1f); firstFinish = !ledger.hardOpen; ledger.finish(sim.setup.hard); save.flush() }
            Ev.CLUNG -> { buzz(40, 0.6f); if (e.value < 3f) say(if (e.value < 2f) "LIKE THAT" else "NOW YOU", "Keep your thumb down until the star breaks", 2.4f) }
            Ev.SERPENT -> { a?.play("slither", 0.85f, 0f, p); buzz(90, 0.5f); if (!pending(19) && sim.trail.broken + sim.trail.shaken + sim.trail.bites == 0 && tutor == null) later = "THE SERPENT" to "Break stars to throw it back. A full circle cuts it" }
            Ev.SERPENT_NEAR -> { a?.play("hiss", 0.95f, 0f, p); buzz(70, 0.9f); floaters += Floater("RIGHT BEHIND YOU", e.x, e.y, true, 1f, 0.42f, 0.30f) }
            Ev.SERPENT_BACK -> { a?.play("latch", 0.35f, -5f, p); floaters += Floater("IT FALLS BACK", e.x, e.y, false, 1f, 0.80f, 0.45f) }
            Ev.SERPENT_CUT -> { a?.play("slice", 0.95f, (if (e.n == 0) 5f else 0f), p); buzz(80, 1f); if (e.n > 0) floaters += Floater("CUT! ${e.n} TO GO", e.x, e.y, true, 1f, 0.80f, 0.45f) }
            Ev.SERPENT_DOWN -> { a?.play("smack", 0.85f, -4f, p); a?.play("giant", 0.6f, 5f, p); a?.play("perfect", 0.6f, -5f, p); buzz(220, 1f); say("SERPENT CUT DOWN", "You swung round into its trail. Another will come", 1.7f) }
            Ev.WIND -> { a?.play("evolve", 0.45f, 4f, p); buzz(120, 0.7f); later = "SECOND WIND" to "You got small. The next 3 stars feed you double" }
            Ev.WIND_STAR -> { a?.play("power", 0.55f, 3f + 2f * (2 - e.n), p); floaters += Floater("FED DOUBLE", e.x, e.y, true, 0.50f, 1f, 0.70f) }
            Ev.SERPENT_LOST -> { a?.play("skim", 0.6f, -3f, p); floaters += Floater("IT GAVE UP", e.x, e.y, true, 0.65f, 1f, 0.85f) }
            Ev.CHAIN_LOST -> {}
        }
    }

    // ------------------------------------------------------------------ what you read

    private fun sx(x: Float) = ((x - fx.camX) / fx.half() * 0.5f + 0.5f) * ui.w
    private fun sy(y: Float) = (y - fx.camY) / (fx.half() * ui.h / ui.w) * 0.5f * ui.h + ui.h * 0.5f

    private fun title() {
        val u = ui.u; val w = ui.w
        val drop = (1f - min(1f, modeTime * 2.2f)).let { it * it * it }
        val y = ui.h * 0.86f + drop * 120f * u
        ui.center("STAR", ui.title, y, 1f, 0.93f, 0.85f, 1f - drop)
        ui.center("RIPPER", ui.title, y - 158f * u, 1f, 0.55f, 0.22f, 1f - drop)
        ui.center("Hold to swing. Let go to fling.", ui.small, y - 330f * u, 0.88f, 0.86f, 1f, 1f - drop)
        val beat = 0.5f + 0.5f * sin(modeTime * 3.2f)
        val m = 40f * u; val gap = 14f * u; val click = { audio?.play("tap", 0.5f); save.flush() }
        // the bottom row: four doors, each with a light until it was opened once
        var by = ui.bottom + 4f * u; val tw = (w - 2 * m - 3 * gap) / 4; val th = 108f * u
        val doors = arrayOf("Tutorial" to null, "Guide" to Pages.Page.GUIDE, "Missions" to Pages.Page.MISSIONS, "Tails" to Pages.Page.TAILS)
        for (i in doors.indices) {
            val (t, p) = doors[i]; val x = m + i * (tw + gap)
            if (ui.secondary(t, x, by, tw, th, ui.small)) { if (p == null) learn() else { pages.open(p); click() }; return }
            if (if (p == null) !save.taught && save.runs > 0 else save.runs > 0 && (pages.fresh(p) || p == Pages.Page.MISSIONS && progress.week.fresh(today()))) ui.dot(x + tw - 16f * u, by + th - 10f * u, beat)
        }
        by += th + 26f * u
        // today's sky
        pages.today = today()
        val dh = 128f * u; val dw = w - 2 * m; val c = Galaxies.daily(pages.today); val p = ui.pressed(m, by, dw, dh)
        ui.panel(m, by, dw, dh, 44f * u, 0.06f + c.gasA.r * 0.25f, 0.04f + c.gasA.g * 0.25f, (if (p) 0.25f else 0.12f) + c.gasA.b * 0.25f, 0.95f, c.hot.r * 0.7f + 0.3f, c.hot.g * 0.7f + 0.3f, c.hot.b * 0.7f + 0.3f, 1f, 3f * u, 12f * u, 0.5f)
        ui.text("DAILY SKY", ui.mid, m + 40f * u, by + dh - 28f * u, dw, Align.left, 1f, 0.95f, 0.88f)
        ui.text(Galaxies.dailyTwist(pages.today).title.lowercase().replaceFirstChar { it.uppercase() }, ui.small, m + 40f * u, by + 46f * u, dw, Align.left, 0.88f, 0.86f, 1f, 1f, 0.9f)
        ui.text(if (save.day == pages.today && save.dayBest > 0) num(save.dayBest) else "New today", ui.mid, m, by + dh - 28f * u, dw - 40f * u, Align.right, 1f, 0.85f, 0.6f)
        ui.text(if (pages.sealed) "Seal earned" else "Seal to earn", ui.small, m, by + 46f * u, dw - 40f * u, Align.right, if (pages.sealed) 0.65f else 0.88f, if (pages.sealed) 1f else 0.86f, if (pages.sealed) 0.8f else 1f, 1f, 0.9f)
        if (ui.hit("Daily sky", m, by, dw, dh, 6f * u)) { pages.open(Pages.Page.DAILY); click(); return }
        by += dh + 30f * u
        // the journey so far, and the door to its map
        if (save.runs > 0) {
            val jh = 150f * u; val jp = ui.pressed(m, by, dw, jh)
            ui.panel(m, by, dw, jh, 44f * u, if (jp) 0.16f else 0.075f, if (jp) 0.12f else 0.05f, if (jp) 0.30f else 0.16f, 0.95f, 1f, 0.72f, 0.42f, 1f, 3f * u, 12f * u, 0.5f)
            ui.text("JOURNEY MAP", ui.mid, m + 40f * u, by + jh - 26f * u, dw, Align.left, 1f, 0.95f, 0.88f)
            val far = min(save.reached, 5); ui.text(if (ledger.finishes > 0) "Finished " + (if (ledger.finishes == 1) "once" else "${ledger.finishes} times") else "Galaxy ${far + 1} of 6", ui.small, m, by + jh - 30f * u, dw - 40f * u, Align.right, 1f, 0.85f, 0.6f)
            chart.row(ui, m + 62f * u, by + 42f * u, (dw - 124f * u) / 6)
            if (ui.hit("Journey map", m, by, dw, jh, 6f * u)) { pages.open(Pages.Page.MAP); click(); return }
            if (pages.fresh(Pages.Page.MAP)) ui.dot(m + dw - 16f * u, by + jh - 10f * u, beat)
            by += jh + 28f * u
        }
        val hard = ledger.hardOpen && save.hard
        val bw = 620f * u; val bh = 168f * u
        if (ui.primary(if (hard) "PLAY HARD" else "PLAY", (w - bw) / 2, by, bw, bh, beat)) { play(); return }
        by += bh + 34f * u
        val top = ledger.best(if (hard) Board.HARD else Board.JOURNEY)
        if (save.runs > 0) {          // what you have done so far, and the door to all of it
            val rh = 186f * u; val rp = ui.pressed(m, by - 22f * u, dw, rh)
            ui.panel(m, by - 22f * u, dw, rh, 40f * u, if (rp) 0.14f else 0.045f, if (rp) 0.10f else 0.025f, if (rp) 0.26f else 0.10f, 0.86f, 0.72f, 0.66f, 1f, 0.95f, 3f * u, 0f, 0.4f)
            pages.rankBar(ui, m + 40f * u, by, dw - 80f * u)
            ui.text(if (top > 0) "Best " + num(top) else "No best yet", ui.mid, m + 40f * u, by + 134f * u, dw, Align.left, 1f, 0.85f, 0.6f)
            val pw = 210f * u; ui.panel(m + dw - pw - 26f * u, by + 86f * u, pw, 60f * u, 60f * u, 0.14f, 0.10f, 0.28f, 1f, 0.72f, 0.66f, 1f, 1f, 3f * u, 0f, 0.5f); ui.text("Records", ui.small, m + dw - pw - 26f * u, by + 116f * u + ui.small.capHeight / 2, pw, Align.center, 0.97f, 0.95f, 1f)
            if (ui.hit("Records", m, by - 22f * u, dw, rh, 4f * u)) { pages.open(Pages.Page.RECORDS); click(); return }
            if (pages.fresh(Pages.Page.RECORDS)) ui.dot(m + dw - 16f * u, by + rh - 32f * u, beat)
        } else if (top > 0) ui.center("Best " + num(top), ui.mid, by + 44f * u, 1f, 0.85f, 0.6f)
        val d = 112f * u
        if (ui.round(w - d - 40f * u, ui.top - d, d, 1)) { settings = true; audio?.play("tap", 0.5f) }
    }

    private fun hud(real: Float) {
        val u = ui.u; val w = ui.w; val top = ui.top
        val gone = if (mode == Mode.DYING) (1f - modeTime * 3f).coerceIn(0f, 1f) else 1f
        if (mode == Mode.DYING && !sim.retired) {          // the end of a run must never be a guess
            val a = min(1f, max(0f, modeTime - 0.12f) * 6f); val s = 1f + 0.6f * exp(-max(0f, modeTime - 0.12f) * 9f); val (t, _) = why(sim.cause)
            ui.center("RUN OVER", ui.title, ui.h * 0.735f, 1f, 0.95f, 0.88f, a, min(s, 1.4f) * min(1f, (w - 80f * u) / (ui.width("RUN OVER", ui.title) + 1f)))
            ui.center(t, ui.mid, ui.h * 0.735f - 190f * u, 1f, 0.62f, 0.45f, a, min(1f, (w - 80f * u) / (ui.width(t, ui.mid) + 1f)))
        }
        // off-screen things that matter
        chainPop *= exp(-real * 9f)
        val it = floaters.iterator()
        while (it.hasNext()) {
            val f = it.next(); f.t += real
            if (f.t > 0.95f) { it.remove(); continue }
            val k = min(1f, f.t * 9f); val a = min(1f, (0.95f - f.t) * 3f)
            val font = if (f.big) ui.big else ui.mid
            val sign = if (f.r > 0.95f && f.g < 0.45f) -1 else if (f.r > 0.95f && f.g == 0.80f) 1 else if (f.b > 0.97f && f.r == 0.72f) 2 else 0
            val room = ui.width(f.text, font) / 2 + (if (sign != 0) font.capHeight * 1.45f else 0f) + 24f * u          // never cut off at the edge
            val fx0 = sx(f.x).coerceIn(min(room, w / 2), max(w - room, w / 2)); val fy0 = (sy(f.y) + (40f + 90f * f.t) * u).coerceIn(ui.bottom + 190f * u, top - 230f * u).let { y -> if (mode == Mode.PLAY && bannerTime < bannerLong && y > ui.h * 0.735f - 190f * u) ui.h * 0.735f - 190f * u else y }
            f.px = fx0; f.half = room - 14f * u; f.py = fy0 - max(0f, f.low)
            if (f.low < 0f) {          // two things said in the same place stand below each other, not on top
                f.low = 0f; var again = true
                while (again) { again = false; for (o in floaters) if (o !== f && o.low >= 0f && o.py >= 0f && abs(o.px - f.px) < o.half + f.half && abs(o.py - f.py) < 60f * u) { f.low += f.py - (o.py - 62f * u); f.py = o.py - 62f * u; again = f.low < 400f * u } }
            }
            // and a shape beside it for people who see these colours alike: pointing down, it cost you; pointing up, it cost them; a ring, nothing happened
            if (sign != 0) { val z = font.capHeight * (0.7f + 0.3f * k); val cy = f.py - z / 2; val cx = fx0 - ui.width(f.text, font) * (0.7f + 0.3f * k) / 2 - z * 0.95f
                if (sign == 2) ui.panel(cx - z * 0.42f, cy - z * 0.42f, z * 0.84f, z * 0.84f, z, 0f, 0f, 0f, 0f, f.r, f.g, f.b, a, z * 0.17f)
                else for (side in -1..1 step 2) ui.panel(cx + side * z * 0.24f - z * 0.42f, cy - z * 0.10f, z * 0.84f, z * 0.24f, z * 0.12f, f.r, f.g, f.b, a, 0f, 0f, 0f, 0.7f * a, 2f * u, 0f, 0f, side * sign * -0.80f) }
            ui.text(f.text, font, fx0 - 400f * u, f.py, 800f * u, Align.center, f.r, f.g, f.b, a, 0.7f + 0.3f * k)
        }
        val lessonNow = tutor
        if (gone > 0f && lessonNow == null) {
            val points = num(sim.score.toLong()); val free = w - 2f * (min(230f * u, w / 2 - 270f * u).coerceAtLeast(150f * u) + 48f * u)          // a million and more must not run into what stands beside it
            ui.center(points, ui.huge, top - 4f * u, 1f, 0.97f, 0.93f, gone, min(1f, free / (ui.width(points, ui.huge) + 1f)))
            // how close the giant is
            val q = sim.galaxy.quota; val bw = 420f * u; val by = top - 128f * u; val bx = (w - bw) / 2
            val giant = sim.giant
            val part = if (giant == null) sim.ripped.toFloat() / q else giant.h
            if (giant != null) {          // one block for every shell
                val n = giant.layers; val gp = 8f * u; val gw = min(560f * u, w - 330f * u); val lw = (gw - gp * (n - 1)) / n; val gx0 = (w - gw) / 2
                for (i in 0 until n) {
                    val k = (giant.h * n - i).coerceIn(0f, 1f); val x0 = gx0 + i * (lw + gp)
                    ui.panel(x0, by - 4f * u, lw, 22f * u, 20f, 0.05f, 0.03f, 0.10f, 0.75f * gone, 1f, 0.6f, 0.4f, 0.55f * gone, 2f * u)
                    if (k > 0.03f) ui.panel(x0, by - 4f * u, max(20f * u, lw * k), 22f * u, 20f, 1f, 0.27f, 0.13f, gone, 1f, 0.4f, 0.2f, 0.9f * gone, 0f, 14f * u)
                }
            } else ui.panel(bx, by, bw, 14f * u, 20f, 0.05f, 0.03f, 0.10f, 0.75f * gone, 1f, 1f, 1f, 0.35f * gone, 2f * u)
            if (giant == null && part > 0.02f) ui.panel(bx, by, max(14f * u, bw * part), 14f * u, 20f, 1f, if (giant == null) 0.62f else 0.25f, if (giant == null) 0.28f else 0.12f, gone, 1f, 0.5f, 0.2f, 0.9f * gone, 0f, 16f * u)
            ui.center(if (giant == null) "${sim.ripped} / $q to the giant" else "GIANT   ·   ${giant.layersLeft} of ${giant.layers} layers", ui.small, by - 20f * u, 0.86f, 0.83f, 0.98f, 0.95f * gone, 0.82f)
            if (sim.chain > 1) {
                val s = 1f + 0.45f * chainPop
                ui.center("x${sim.chain}", ui.big, by - 84f * u, 1f, 0.80f, 0.35f, gone, s)
                val cw = 170f * u * (sim.chainLeft / 4.2f).coerceIn(0f, 1f)
                ui.panel((w - cw) / 2, by - 158f * u, cw, 8f * u, 10f, 1f, 0.80f, 0.35f, 0.9f * gone)
            }
            // how dangerous the sky is right now, what that pays, and how far it is to the next step
            run {
                if (sim.level != seenLevel) { seenLevel = sim.level; dangerPop = 1f }
                dangerPop = max(0f, dangerPop - real * 0.9f)
                val k = ((sim.level - 1) / 9f).coerceIn(0f, 1f); val cr = 0.45f + 0.55f * min(1f, k * 3f); val cg = 0.85f - 0.62f * k; val cb = 0.95f - 0.80f * min(1f, k * 1.6f); val p = dangerPop * dangerPop
                val cw = min(230f * u, w / 2 - 270f * u).coerceAtLeast(150f * u); val ch = 128f * u; val cx0 = 34f * u; val cy0 = top - 104f * u - 18f * u - ch
                ui.panel(cx0 - 10f * u * p, cy0 - 10f * u * p, cw + 20f * u * p, ch + 20f * u * p, 28f * u, 0.05f + 0.25f * p, 0.03f, 0.10f, (0.66f + 0.3f * p) * gone, cr, cg, cb, (0.55f + 0.45f * p) * gone, 2f * u + 3f * u * p, (6f + 26f * p + 8f * k) * u)
                ui.text("DANGER", ui.small, cx0 + 18f * u, cy0 + ch - 22f * u, cw, Align.left, 0.90f, 0.86f, 0.98f, gone, if (sim.level > 9) 0.66f else 0.80f)
                ui.text("${sim.level}", ui.big, cx0, cy0 + ch - 14f * u, cw - 16f * u, Align.right, cr * 0.7f + 0.3f, cg * 0.7f + 0.3f, cb * 0.7f + 0.3f, gone, (if (sim.level > 9) 0.86f else 1f) + 0.18f * p)
                val pays = "Points x" + "%.1f".format(java.util.Locale.US, sim.worthNow)
                ui.text(pays, ui.small, cx0 + 18f * u, cy0 + 54f * u, cw - 30f * u, Align.left, 1f, 0.85f, 0.55f, gone, min(0.78f, (cw - 34f * u) / (ui.width(pays, ui.small) + 1f)))
                ui.bar(cx0 + 16f * u, cy0 + 12f * u, cw - 32f * u, 9f * u, sim.heat - sim.level, cr, cg, cb, gone)
            }
            chase?.let { (a, b, part) ->
                val cw = min(230f * u, w / 2 - 270f * u).coerceAtLeast(150f * u); val cx0 = w - cw - 34f * u; val cy0 = top - 104f * u
                ui.panel(cx0, cy0, cw, 104f * u, 26f * u, 0.05f, 0.03f, 0.10f, 0.66f * gone, 1f, 0.70f, 0.40f, 0.35f * gone, 2f * u)
                ui.text(a, ui.small, cx0, cy0 + 88f * u, cw, Align.center, 0.86f, 0.83f, 0.98f, gone, min(0.72f, (cw - 20f * u) / (ui.width(a, ui.small) + 1f)))
                ui.text(b, ui.small, cx0, cy0 + 56f * u, cw, Align.center, 1f, 0.85f, 0.55f, gone, min(0.95f, (cw - 20f * u) / (ui.width(b, ui.small) + 1f)))
                ui.bar(cx0 + 16f * u, cy0 + 14f * u, cw - 32f * u, 8f * u, part, 1f, 0.70f, 0.35f, gone)
            }
        }
        if (gone > 0f && (lessonNow == null || lessonNow.lesson.bar)) {
            // mass: what keeps you alive
            val mw = 520f * u; val mx = (w - mw) / 2; val my = ui.bottom + 26f * u; val mh = 26f * u
            val full = if (sim.blackHole) 200f else Tuning.BLACK_HOLE_MASS
            val m = (sim.mass / full).coerceIn(0f, 1f); val low = sim.mass < 8f && sim.rippedTotal > 0
            val blink = if (low) 0.6f + 0.4f * sin(wall * 14f) else 1f
            ui.panel(mx, my, mw, mh, 30f, 0.05f, 0.03f, 0.10f, 0.75f * gone, 1f, 1f, 1f, 0.4f * gone, 2f * u)
            val cr = if (low) 1f else 0.35f + 0.65f * sim.cr; val cg = if (low) 0.18f else 0.35f + 0.65f * sim.cg; val cb = if (low) 0.12f else 0.35f + 0.65f * sim.cb
            ui.panel(mx, my, max(mh, mw * m), mh, 30f, cr, cg, cb, gone * blink, cr, cg, cb, gone, 0f, 18f * u, 0.8f)
            // under the mark the next crash ends the run
            val hits = sim.hitsLeft
            val mark = mx + mw * (Tuning.fatalBelow(sim.hitKeep, sim.blackHole) / full).coerceIn(0f, 1f)
            ui.panel(mark - 2f * u, my - 7f * u, 4f * u, mh + 14f * u, 2f, 1f, 1f, 1f, 0.85f * gone)
            ui.text(if (low) "STARVING" else "MASS ${sim.mass.toInt()}", ui.small, mx + 6f * u, my + 70f * u, mw, Align.left, if (low) 1f else 0.9f, if (low) 0.45f else 0.88f, if (low) 0.4f else 1f, gone, 0.82f)
            val last = hits == 0 && !sim.beginner; val hot = hitGlow > 0f && sin(wall * 18f) > -0.2f
            if (sim.wind > 0) { val t = if (sim.wind == 1) "NEXT STAR FEEDS DOUBLE" else "NEXT ${sim.wind} STARS FEED DOUBLE"; val pw = ui.width(t, ui.small) * 0.82f + 44f * u; val py = my + 92f * u
                ui.panel(w / 2 - pw / 2, py, pw, 50f * u, 50f * u, 0.02f, 0.14f, 0.09f, 0.85f * gone, 0.45f, 1f, 0.68f, gone, 2.5f * u, 12f * u * gone, 0.4f); ui.text(t, ui.small, w / 2 - pw / 2, py + 25f * u + ui.small.capHeight * 0.41f, pw, Align.center, 0.70f, 1f, 0.84f, gone, 0.82f) }
            if (lessonNow == null) ui.text(if (sim.beginner) "Crashes are free" else if (last) "Next crash ends it" else if (hits == 1) "Can take 1 crash" else "Can take $hits crashes", ui.small, mx, my + 70f * u, mw - 6f * u, Align.right, if (last || hot) 1f else 0.82f, if (last) 0.45f else if (hot) 0.75f else 0.80f, if (last) 0.35f else if (hot) 0.55f else 0.95f, gone, 0.82f)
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
        if (mode == Mode.PLAY && !sim.waiting) {
            saidN = 0
            for (h in sim.pack.all) if (h.mood != Hunter.Mood.LEAVE) point(h.x, h.y, h.r, if (h.mood == Hunter.Mood.AIM) "IT AIMS" else "HUNTER", 1f, 0.24f, 0.12f, if (h.mood == Hunter.Mood.AIM) 1.25f else 0.85f)
            sim.trail.it?.let { b -> if (!b.leaving) point(sim.trail.x(b.lag), sim.trail.y(b.lag), sim.trail.wide(), "SERPENT", 0.30f, 1f, 0.62f, 0.95f) }
            for (h in sim.pack.all) if (h.open) open(h)
            clocks()
            sim.rare.golden?.let { if (!it.dead) point(it.x, it.y, it.r, "GOLD", 1f, 0.78f, 0.25f, 1f) }
            if (sim.rare.open > 0.2f) point(sim.rare.hx, sim.rare.hy, 2.2f, "WORMHOLE", 0.40f, 0.78f, 1f, 1f)
            sim.rare.now?.let { q ->
                val pw = 300f * u; val y = top - 316f * u; val (cr, cg, cb) = when (q) { Wonder.GOLDEN -> Triple(1f, 0.78f, 0.28f); Wonder.WORMHOLE -> Triple(0.40f, 0.78f, 1f); Wonder.ECLIPSE -> Triple(1f, 0.70f, 0.42f); else -> Triple(0.85f, 0.85f, 1f) }
                val word = if (q == Wonder.ECLIPSE) "ALL POINTS x3" else q.title
                ui.center(word, ui.small, y, cr * 0.6f + 0.4f, cg * 0.6f + 0.4f, cb * 0.6f + 0.4f, gone, 0.95f); ui.bar((w - pw) / 2, y - 56f * u, pw, 10f * u, sim.rare.left / q.secs, cr, cg, cb, gone)
            }
        }
        bannerTime += real
        if (waits) { ready(); if (ui.round(36f * u, top - 104f * u, 104f * u, 0)) setPaused(true); return }
        if (sim.waiting || lessonNow != null && lessonNow.cheer < 1.1f) bannerTime = 99f          // the cards have the floor, and so does the cheer
        else if (easing > 0f && held && fingers.isEmpty() && sim.tether != null && bot == null) { cue("PUT YOUR THUMB DOWN", "to keep holding on", min(1f, (easeLong - easing) * 8f)) }
        else if (bannerTime >= bannerLong && later != null && mode == Mode.PLAY) { say(later!!.first, later!!.second, 2.4f); later = last; last = null }
        if (bannerTime < bannerLong && mode == Mode.PLAY && meet == null) {
            val a = min(1f, bannerTime * 8f) * min(1f, (bannerLong - bannerTime) * 4f)
            val s = 1f + 0.5f * exp(-bannerTime * 12f)
            val fit = min(s, (w - 40f * u) / (ui.width(banner, ui.huge) + 1f))
            if (bannerTag.isNotEmpty()) ui.center(bannerTag, ui.mid, ui.h * 0.735f + 62f * u, 1f, 0.55f, 0.32f, a)
            ui.center(banner, ui.huge, ui.h * 0.735f, 1f, 0.95f, 0.88f, a, fit)
            if (bannerNote.isNotEmpty()) ui.center(bannerNote, ui.small, ui.h * 0.735f - 116f * u, 0.88f, 0.86f, 1f, a, min(0.95f, (w - 50f * u) / (ui.width(bannerNote, ui.small) + 1f)))
        }
        if (mode == Mode.PLAY) {
            if (sim.finale) { finale(); return }
            if (sim.offer != null) { offer(); return }
            if (sim.routes != null) { ways(real); return }
            if (lessonNow != null) { lecture(lessonNow, real); return }
            // good news slides in under the chain
            val busy = bannerTime < bannerLong; toastWait = if (busy) toastWait + real else 0f
            if (toastTime > 2.6f && toasts.isNotEmpty() && (!busy || toastWait > 5f)) { toastLow = 0f; toastNow = toasts.removeAt(0); toastTime = 0f; audio?.play("power", 0.5f, 4f) }
            if (toastTime < 2.6f) {
                toastTime += real; if (busy) toastLow = min(1f, toastLow + real * 5f)          // big words need that place: slide below them
                val a = min(1f, toastTime * 6f) * min(1f, (2.6f - toastTime) * 4f); val (t, n) = toastNow.split("\n"); val pw = min(w - 80f * u, max(ui.width(t, ui.mid), ui.width(n, ui.small)) + 90f * u); val ty = (top - 524f * u) * (1f - toastLow) + (ui.h * 0.735f - 330f * u) * toastLow + (1f - min(1f, toastTime * 6f)) * 40f * u
                ui.panel((w - pw) / 2, ty, pw, 124f * u, 40f * u, 0.10f, 0.06f, 0.18f, 0.88f * a, 1f, 0.72f, 0.35f, a, 3f * u, 16f * u * a)
                ui.center(t, ui.mid, ty + 98f * u, 1f, 0.80f, 0.42f, a); ui.center(n, ui.small, ty + 48f * u, 0.95f, 0.93f, 1f, a, min(0.92f, (pw - 40f * u) / (ui.width(n, ui.small) + 1f)))
            }
            if (meet != null) showMeet() else teach(real)
            val d = 104f * u
            if (ui.round(36f * u, top - d, d, 0)) setPaused(true)
        }
    }

    private fun cue(t: String, note: String, a: Float) { ui.center(t, ui.huge, ui.h * 0.735f, 0.70f, 0.95f, 1f, a, min(0.9f, (ui.w - 40f * ui.u) / (ui.width(t, ui.huge) + 1f))); ui.center(note, ui.small, ui.h * 0.735f - 116f * ui.u, 0.88f, 0.86f, 1f, a) }
    /** The sky holds its breath until the first touch. */
    private fun ready() {
        val u = ui.u; val b = 0.5f + 0.5f * sin(wall * 3.2f); val a = min(1f, modeTime * 4f); bannerTime = 99f
        val t = "HOLD TO START"; ui.center(t, ui.huge, ui.h * 0.735f, 1f, 0.95f, 0.88f, a * (0.80f + 0.20f * b), min(0.95f, (ui.w - 60f * u) / (ui.width(t, ui.huge) + 1f)))
        val (n, m) = if (daily) { val q = Galaxies.dailyTwist(runDay); q.title to q.line } else if (sim.startDepth > 0) name(sim.depth) to sim.galaxy.danger else if (sim.setup.hard) "HARD MODE" to "Danger starts at ${sim.level}. Points count twice" else "" to "Swing around the marked star, then let go to fling"
        if (n.isNotEmpty()) ui.center(n, ui.mid, ui.h * 0.735f + 62f * u, 1f, 0.72f, 0.42f, a)
        ui.center(m, ui.small, ui.h * 0.735f - 116f * u, 0.90f, 0.90f, 1f, a, min(0.95f, (ui.w - 50f * u) / (ui.width(m, ui.small) + 1f)))
    }
    private var toastNow = "\n"; private var toastLow = 0f; private var toastWait = 0f

    /** The tutorial's words: what to do now, how far along you are, and what went wrong. */
    private fun lecture(l: Tutor, real: Float) {
        val u = ui.u; val w = ui.w; val top = ui.top; val n = l.size; val drill = l.entry >= 0
        val d = 104f * u
        if (l.done) {
            val a = min(1f, max(0f, l.cheer - 0.6f) * 3f); if (a <= 0f) { ui.center("YES!", ui.title, ui.h * 0.70f, 0.70f, 0.95f, 1f, 1f, 0.8f); return }
            ui.flush(); ui.panel(-10f, -10f, w + 20f, ui.h + 20f, 0f, 0.01f, 0f, 0.03f, 0.62f * a)
            if (drill) { mastered(l, a); return }
            ui.center("YOU ARE READY", ui.huge, ui.h * 0.70f, 1f, 0.95f, 0.88f, a, min(1f, (w - 60f * u) / (ui.width("YOU ARE READY", ui.huge) + 1f)))
            ui.center("Every galaxy hides one new danger. The Guide knows them all.", ui.small, ui.h * 0.70f - 130f * u, 0.88f, 0.86f, 1f, a, min(1f, (w - 60f * u) / (ui.width("Every galaxy hides one new danger. The Guide knows them all.", ui.small) + 1f)))
            ui.center("You find this tutorial in the main menu and in the pause menu", ui.small, ui.h * 0.70f - 184f * u, 0.75f, 0.72f, 0.92f, a, min(0.95f, (w - 60f * u) / (ui.width("You find this tutorial in the main menu and in the pause menu", ui.small) + 1f)))
            val back = parked != null
            if (ui.primary(if (back) "BACK TO MY RUN" else "START A RUN", (w - 760f * u) / 2, ui.h * 0.38f, 760f * u, 160f * u, 0.5f + 0.5f * sin(wall * 4f)) && a > 0.9f) { unlearn(true); return }
            if (!back && ui.secondary("Main menu", (w - 560f * u) / 2, ui.h * 0.38f - 150f * u, 560f * u, 116f * u) && a > 0.9f) { save.taught = true; save.learned = true; save.met = save.met or Meets.taught; toTitle() }
            return
        }
        // where you are in the course
        val step = 44f * u; val x0 = w / 2 - step * (n - 1) / 2
        if (n > 1) for (i in 0 until n) { val on = i < l.at; val here = i == l.at; val z = (if (here) 26f else 18f) * u
            ui.panel(x0 + i * step - z / 2, top - 52f * u - z / 2, z, z, z, if (on) 0.55f else if (here) 1f else 0.10f, if (on) 0.90f else if (here) 0.62f else 0.07f, if (on) 0.70f else if (here) 0.28f else 0.20f, 1f, 0.8f, 0.75f, 1f, 0.7f, 2f * u) }
        val q = l.lesson; val a = min(1f, l.time * 3f)
        val pw = min(w - 48f * u, 1000f * u); val ph = 330f * u; val px = (w - pw) / 2; val py = ui.bottom + (if (q.bar) 128f else 20f) * u
        if (l.cheer < 1.1f && l.at > 0) ui.center("YES!", ui.title, ui.h * 0.74f, 0.70f, 0.95f, 1f, min(1f, (1.1f - l.cheer) * 3f), 0.75f + 0.25f * min(1f, l.cheer * 6f))
        ui.panel(px, py, pw, ph, 46f * u, 0.045f, 0.025f, 0.10f, 0.84f * a, 1f, 0.70f, 0.40f, 0.45f * a, 2f * u)
        ui.center(q.title, ui.big, py + ph - 30f * u, 1f, 0.80f, 0.45f, a, min(1f, (pw - 60f * u) / (ui.width(q.title, ui.big) + 1f)))
        ui.para(q.line, ui.small, px + 40f * u, py + ph - 100f * u, pw - 80f * u, 116f * u, 0.95f, 0.93f, 1f, a, 1.05f, Align.center)
        if (l.hint.isNotEmpty() && !lessonHold) ui.center(l.hint, ui.small, py + 104f * u, 1f, 0.62f, 0.45f, a, min(1f, (pw - 60f * u) / (ui.width(l.hint, ui.small) + 1f)))
        if (lessonHold) goButton(px, py + 16f * u, pw, 1f)
        else ui.bar(px + 40f * u, py + 34f * u, pw - 80f * u - (if (q.word.isEmpty()) 0f else 190f * u), 18f * u, l.part, 0.55f, 0.90f, 0.70f, a)
        if (!lessonHold && q.word.isNotEmpty()) ui.text("${min(l.have, q.need)} of ${q.need} ${q.word}", ui.small, px, py + 58f * u, pw - 36f * u, Align.right, 0.85f, 0.95f, 0.90f, a, 0.85f)
        if (ui.round(36f * u, top - d, d, 0)) setPaused(true)
        val st = if (drill) "Leave" else if (l.at == 0 && parked == null) "Skip tutorial" else "Skip lesson"; val sw = 280f * u
        if (ui.secondary(st, w - sw - 30f * u, top - d + 6f * u, sw, 92f * u, ui.small)) { audio?.play("tap", 0.5f); if (drill) unlearn(false) else if (l.at == 0 && parked == null) { save.taught = true; tutor = null; begin(0) } else { flight?.skipped(); lessonHold = false; l.next() } }
    }

    /** The end of a practice sky. */
    private fun mastered(l: Tutor, a: Float) {
        val u = ui.u; val w = ui.w; val bit = 1L shl l.entry
        if (save.mastered and bit == 0L) { save.mastered = save.mastered or bit; firstMastered = true; save.flush(); audio?.play("perfect", 0.7f) }
        val n = Tutor.practice.keys.count { save.mastered shr it and 1L == 1L }
        ui.center(if (firstMastered) "MASTERED" else "WELL FLOWN", ui.huge, ui.h * 0.70f, 1f, 0.95f, 0.88f, a)
        ui.center(l.lesson.title, ui.mid, ui.h * 0.70f - 122f * u, 1f, 0.72f, 0.40f, a, min(1f, (w - 80f * u) / (ui.width(l.lesson.title, ui.mid) + 1f)))
        if (firstMastered && n == Look.NORTH.amount) ui.center("New tail: ${Look.NORTH.title}", ui.mid, ui.h * 0.70f - 240f * u, 0.55f, 0.88f, 1f, a)
        ui.center("$n of ${Tutor.practice.size} in the Guide mastered", ui.small, ui.h * 0.70f - 186f * u, 0.86f, 0.84f, 1f, a)
        val bw = 760f * u; val x = (w - bw) / 2; var y = ui.h * 0.38f
        if (ui.primary(if (parked != null) "BACK TO MY RUN" else if (toGuide) "BACK TO THE GUIDE" else "FLY A RUN", x, y, bw, 160f * u, 0.5f + 0.5f * sin(wall * 4f)) && a > 0.9f) { unlearn(true); return }
        y -= 150f * u
        if (ui.secondary("Practice again", x + 100f * u, y, bw - 200f * u, 116f * u) && a > 0.9f) { practice(l.entry); return }
        if (parked == null) { y -= 138f * u; if (ui.secondary("Main menu", x + 100f * u, y, bw - 200f * u, 116f * u) && a > 0.9f) toTitle() }
    }

    /** First two runs only: one short line at a time, each gone once you've done it. */
    private fun teach(real: Float) {
        val hold = sim.tether
        if (hold != null && save.timed < 4 && sim.danger < 1.4f) {
            say2("LET GO", if (sim.threat === hold) "when the rings meet. The later, the more you tear off" else "when the rings meet. Something is in your way", 1f)
            return
        }
        if (sim.clinging) { say2("HOLD", "Keep your thumb down, and the star comes apart", 1f); return }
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
        say2(t.first, t.second, min(1f, lessonTime * 4f))
    }

    private fun say2(big: String, note: String, a: Float) {
        val y = ui.h * 0.27f; val u = ui.u
        ui.panel(ui.w / 2 - 490f * u, y - 122f * u, 980f * u, 172f * u, 40f * u, 0.03f, 0.01f, 0.08f, 0.62f * a)
        ui.center(big, ui.big, y + 14f * u, 1f, 0.80f, 0.45f, a)
        ui.center(note, ui.small, y - 62f * u, 0.93f, 0.92f, 1f, a, min(0.90f, 930f * u / (ui.width(note, ui.small) + 1f)))
    }

    /** What went wrong and what to do about it, in one breath. */
    private fun why(c: Cause): Pair<String, String> = when (c) {
        Cause.GIANT -> "YOU HELD THE GIANT TOO LONG" to "Let go when the rings meet"
        Cause.HEAVY -> "YOU HELD TOO LONG" to "Let go when the rings meet"
        Cause.STAR -> "CRASHED INTO A STAR" to "Flying into a star bigger than you hurts"
        Cause.CINDER -> "CRASHED INTO A DEAD STAR" to "Dark ones with red cracks are never food"
        Cause.TWIN -> "CRASHED INTO THE OTHER TWIN" to "Let go before it swings round to you"
        Cause.MOON -> "THE MOON HIT YOU" to "It runs along the thin red line. Watch its path"
        Cause.BEAM -> "A BEAM HIT YOU" to "A thin line shows where it will fire"
        Cause.COMET -> "A COMET HIT YOU" to "The dashes show where it flies"
        Cause.WELL -> "CRASHED INTO A ROGUE HOLE" to "It pulls you in. Swing wide around it"
        Cause.HUNTER -> "THE HUNTER BIT YOU" to "When its line turns solid, change what you are doing"
        Cause.SERPENT -> "THE SERPENT CAUGHT YOU" to "Break stars to throw it back, or swing a full circle and cut it"
        Cause.NOVA -> "A STAR BLEW UP ON YOU" to "When a red ring closes on a star, leave the big circle"
        Cause.PLATE -> "CRASHED INTO A PLATE" to "Plates stand higher than its skin. Let go before one comes round"
        else -> "YOU STARVED" to "You shrink all the time. Keep ripping"
    }

    private val tints = arrayOf(floatArrayOf(1f, 0.55f, 0.22f), floatArrayOf(0.35f, 0.85f, 1f), floatArrayOf(0.80f, 0.55f, 1f))

    /** A beaten giant's gift. The world waits. */
    private fun offer() {
        val o = sim.offer ?: return
        val u = ui.u; val w = ui.w; val a = min(1f, offerAge * 5f)
        ui.flush()
        ui.panel(-10f, -10f, w + 20f, ui.h + 20f, 0f, 0.01f, 0f, 0.03f, 0.62f * a)
        val bw = min(w - 80f * u, 940f * u); val bh = 292f * u; val gap = 30f * u; val x = (w - bw) / 2
        val all = o.size * bh + (o.size - 1) * gap; var y = ui.h * 0.45f + all / 2
        val all0 = sim.giftsAll; val nth = all0 - sim.gifts; val early = sim.startDepth > 0 && sim.depth == sim.startDepth
        ui.center(if (all0 > 1) "PICK A POWER" else "TAKE ONE", ui.huge, y + 226f * u, 1f, 0.95f, 0.88f, a, min(1f, (w - 60f * u) / (ui.width("PICK A POWER", ui.huge) + 1f)))
        if (all0 > 1) ui.center("$nth of $all0", ui.big, y + 122f * u, 1f, 0.72f, 0.40f, a)
        val why = if (early) "You skipped " + (if (sim.startDepth == 1) "1 giant" else "${sim.startDepth} giants") + ": " + (if (all0 == 1) "1 power" else "$all0 powers") + " to start with" else if (all0 > 1) "The wild way pays: $all0 powers for this run" else "It stays with you for the rest of this run"
        ui.center(why, ui.small, y + (if (all0 > 1) 56f else 108f) * u, 0.88f, 0.86f, 1f, a, min(1f, (w - 60f * u) / (ui.width(why, ui.small) + 1f)))
        for (i in o.indices) {
            val p = o[i]; val c = tints[i % 3]; y -= bh
            val own = sim.has(p); val slide = (1f - min(1f, max(0f, offerAge * 5f - i * 0.5f))).let { it * it } * 160f * u
            if (ui.card(p.title, p.line, if (own > 0) "You have $own" else "", x + slide, y, bw, bh, c[0], c[1], c[2], a, 0.5f + 0.5f * sin(wall * 3f + i), p) && offerAge > 0.45f) { sim.choose(i); offerAge = 0f; fingers.clear(); ui.forgetTouch(); return }
            y -= gap
        }
    }

    /** Two roads on. The world waits. */
    private fun ways(real: Float) {
        val o = sim.routes ?: return
        val u = ui.u; val w = ui.w; val a = min(1f, offerAge * 5f)
        ui.flush()
        ui.panel(-10f, -10f, w + 20f, ui.h + 20f, 0f, 0.01f, 0f, 0.03f, 0.62f * a)
        val bw = min(w - 80f * u, 940f * u); val bh = 372f * u; val x = (w - bw) / 2; val gap = 36f * u; var y = ui.h * 0.385f + bh + gap / 2
        chart.strip(ui, r, real, min(ui.top - 170f * u, y + 400f * u), sim.depth, (offerAge - 0.35f) / 1.1f, a)
        ui.center("CHOOSE YOUR WAY", ui.huge, y + 200f * u, 1f, 0.95f, 0.88f, a, min(1f, (w - 60f * u) / (ui.width("CHOOSE YOUR WAY", ui.huge) + 1f)))
        ui.center("into " + name(sim.depth), ui.small, y + 82f * u, 0.88f, 0.86f, 1f, a)
        for (i in o.indices) {
            y -= bh; val q = o[i]; val c = if (q.wild) floatArrayOf(1f, 0.30f, 0.16f) else floatArrayOf(0.35f, 0.85f, 1f); val slide = (1f - min(1f, max(0f, offerAge * 5f - i * 0.5f))).let { it * it } * 160f * u
            val p = ui.pressed(x, y, bw, bh); val beat = 0.5f + 0.5f * sin(wall * 3f + i); val z = x + slide
            ui.panel(z, y, bw, bh, 44f * u, (if (p) 0.24f else 0.085f) + c[0] * 0.05f, if (p) 0.18f else 0.055f, if (p) 0.40f else 0.16f, 0.96f * a, c[0], c[1], c[2], a, 4f * u, (16f + 14f * beat) * u, 0.4f)
            ui.text(if (q.wild) "THE WILD WAY" else "THE QUIET WAY", ui.big, z + 44f * u, y + bh - 44f * u, bw, Align.left, c[0] * 0.6f + 0.4f, c[1] * 0.6f + 0.4f, c[2] * 0.6f + 0.4f, a)
            val t = q.twist
            val lines = if (t != null) listOf(t.title.lowercase().replaceFirstChar { it.uppercase() } + ": " + t.line.replaceFirstChar { it.lowercase() }, "Two more stars to its giant", "All points x1.5, and two powers from its giant") else listOf("The galaxy as it is", "One star less to its giant", "One power from its giant")
            for ((k, l) in lines.withIndex()) ui.text(l, ui.small, z + 44f * u, y + bh - (122f + 48f * k) * u, bw, Align.left, if (k == 2) 1f else 0.93f, if (k == 2) 0.85f else 0.92f, if (k == 2) 0.55f else 1f, a, min(1f, (bw - 88f * u) / (ui.width(l, ui.small) + 1f)))
            val gw = 250f * u; val gh = 80f * u; val gx = z + bw - gw - 36f * u; val gy = y + 28f * u
            ui.panel(gx, gy, gw, gh, gh, c[0], c[1], c[2], a, 1f, 1f, 1f, 0.55f * a, 2f * u, 0f, 1f)
            ui.text("GO", ui.ink, gx, gy + gh / 2 + ui.ink.capHeight * 0.75f / 2, gw, Align.center, 0.06f, 0.02f, 0.08f, a, 0.75f)
            if (ui.hit(if (q.wild) "THE WILD WAY" else "THE QUIET WAY", x, y, bw, bh, 4f * u) && offerAge > 0.45f) { sim.take(i); offerAge = 0f; fingers.clear(); ui.forgetTouch(); return }
            y -= gap
        }
    }

    /** An arrow at the edge for something that matters and can't be seen. */
    private val said = FloatArray(12); private var saidN = 0
    private fun point(x: Float, y: Float, rad0: Float, word: String, cr: Float, cg: Float, cb: Float, k0: Float) {
        val u = ui.u; val w = ui.w; val gx = sx(x); val gy = sy(y); val rad = rad0 / fx.half() * 0.5f * w; val pad = 78f * u
        if (gx + rad > 0 && gx - rad < w && gy + rad > 0 && gy - rad < ui.h) return
        val a = atan2(gy - ui.h / 2, gx - w / 2)
        val k = min((w / 2 - pad) / max(0.001f, abs(cos(a))), (ui.h / 2 - 330f * u) / max(0.001f, abs(sin(a))))
        val px = w / 2 + cos(a) * k; val py = ui.h / 2 + sin(a) * k; val p = k0 * (1f + 0.12f * sin(wall * 10f))
        for (s in -1..1 step 2) {
            val r0 = a + s * 2.45f; val l = 58f * u * p; val t = 14f * u; val cx = px + cos(r0) * l * 0.45f; val cy = py + sin(r0) * l * 0.45f
            ui.panel(cx - l / 2, cy - t / 2, l, t, t, cr, cg, cb, 1f, cr, cg, cb, 1f, 0f, 22f * u, 0f, r0)
        }
        for (i in 0 until saidN step 2) if (abs(said[i] - px) < 200f * u && abs(said[i + 1] - py) < 74f * u) return          // one name is enough for two arrows this close
        if (saidN < said.size) { said[saidN++] = px; said[saidN++] = py }
        ui.text(word, ui.small, (px - cos(a) * 104f * u - 110f * u).coerceIn(-50f * u, w - 170f * u), py - sin(a) * 58f * u + 12f * u, 220f * u, Align.center, cr * 0.5f + 0.5f, cg * 0.5f + 0.5f, cb * 0.5f + 0.5f, 1f, 0.78f)
    }

    /** Whole seconds until a star blows up, on the star. While you hold it the clock stands. */
    private fun clocks() {
        val u = ui.u
        for (i in sim.stars.indices) { val o = sim.stars[i]; if (o.dead || !o.burning || hypot(o.x - sim.x, o.y - sim.y) > 19f) continue
            val x = sx(o.x); val y = sy(o.y); if (x < 0f || x > ui.w || y < ui.bottom + 150f * u || y > ui.top - 240f * u) continue
            val mine = o === sim.tether; val n = kotlin.math.ceil(o.fuse).toInt().coerceIn(1, 3); val beat = 1f + 0.35f * exp(-(n - o.fuse) * 7f)
            ui.text(if (mine) "RIP IT" else "$n", ui.huge, x - 300f * u, y + ui.huge.capHeight * (if (mine) 0.42f else 0.8f * beat) / 2, 600f * u, Align.center, 1f, if (mine) 0.88f else 0.96f, if (mine) 0.55f else 0.92f, 1f, if (mine) 0.42f else 0.8f * beat) }
    }

    /** It lies helpless: this is the moment to fly into it. */
    private fun open(h: Hunter) {
        val u = ui.u; val x = sx(h.x); val y = sy(h.y) - (h.r * 2.9f / fx.half() * 0.5f * ui.w) - 14f * u; val b = 0.5f + 0.5f * sin(wall * 16f)
        if (x < -60f * u || x > ui.w + 60f * u || y < ui.bottom || y > ui.top) return
        ui.text("HIT IT", ui.big, x - 300f * u, y, 600f * u, Align.center, 0.55f + 0.45f * b, 0.95f, 1f, 1f, 0.80f + 0.08f * b)
    }

    /** All six giants are beaten. Take the glory, or fly on without end. */
    private fun finale() {
        val u = ui.u; val w = ui.w; val a = min(1f, offerAge * 1.2f); val b = min(1f, max(0f, offerAge - 1.0f) * 1.6f)
        ui.flush()
        ui.panel(-10f, -10f, w + 20f, ui.h + 20f, 0f, 0.01f, 0f, 0.03f, 0.50f * a)
        val y = ui.h * 0.80f; val pop = 1f + 0.4f * exp(-offerAge * 6f)
        ui.center(if (sim.setup.hard) "HARD MODE" else "YOU DID IT", ui.big, y + 90f * u, 1f, 0.70f, 0.38f, a)
        ui.center("THE JOURNEY", ui.huge, y, 1f, 0.95f, 0.88f, a, pop); ui.center("IS COMPLETE", ui.huge, y - 106f * u, 1f, 0.95f, 0.88f, a, pop)
        val lines = listOf("All six giants are dust", "${sim.rippedTotal} stars in ${sim.time.toInt() / 60}:${"%02d".format(sim.time.toInt() % 60)}", num(sim.score.toLong()) + " points")
        for ((i, l) in lines.withIndex()) ui.center(l, ui.mid, y - (268f + 62f * i) * u, 0.94f, 0.91f, 1f, b)
        val hy = y - 520f * u
        if (firstFinish) { ui.panel(60f * u, hy - 96f * u, w - 120f * u, 128f * u, 40f * u, 0.16f, 0.07f, 0.06f, 0.92f * b, 1f, 0.55f, 0.28f, b, 3f * u, 18f * u * b); ui.center("HARD MODE IS OPEN", ui.mid, hy + 4f * u, 1f, 0.80f, 0.45f, b); ui.center("You find it on the journey map", ui.small, hy - 46f * u, 0.95f, 0.92f, 1f, b) }
        ui.center(BEHIND, ui.small, ui.h * 0.40f, 0.88f, 0.86f, 1f, b, min(1f, (w - 60f * u) / (ui.width(BEHIND, ui.small) + 1f)))
        if (b < 0.9f) return
        if (ui.primary("FLY ON", (w - 760f * u) / 2, ui.h * 0.235f, 760f * u, 164f * u, 0.5f + 0.5f * sin(wall * 4f))) { sim.flyOn(true); offerAge = 0f; fingers.clear(); ui.forgetTouch(); audio?.play("power", 0.8f); return }
        if (ui.secondary("Land here and keep the score", (w - 760f * u) / 2, ui.h * 0.235f - 146f * u, 760f * u, 116f * u, ui.small)) { sim.flyOn(false); offerAge = 0f; fingers.clear(); ui.forgetTouch() }
    }

    private fun pauseMenu() {
        val u = ui.u; val w = ui.w; val bw = 660f * u; val bh = 142f * u; val x = (w - bw) / 2; var y = ui.h * 0.56f; val half = (bw - 20f * u) / 2; val low = 116f * u; val step = 138f * u
        val click = { audio?.play("tap", 0.5f) }
        ui.center(if (dozed) "STILL THERE?" else "PAUSED", ui.huge, ui.h * 0.84f)
        if (dozed) ui.center("No touch for a while, so the sky waits for you", ui.small, ui.h * 0.84f + 40f * u, 0.80f, 0.88f, 1f)
        val l = tutor
        if (l != null) {
            ui.center(if (l.entry >= 0) "Practice: " + l.lesson.title.lowercase() else "Tutorial, lesson ${min(l.at + 1, l.size)} of ${l.size}", ui.small, ui.h * 0.84f - 125f * u, 0.80f, 0.77f, 0.95f)
            if (ui.primary("RESUME", x, y, bw, bh)) { setPaused(false); click() }
            y -= 160f * u
            if (l.entry < 0) { if (ui.secondary("Skip this lesson", x, y, bw, low)) { flight?.skipped(); l.next(); setPaused(false); click() }; y -= step }
            if (ui.secondary(if (parked != null) "Back to my run" else if (l.entry >= 0) "Leave practice" else "Leave tutorial", x, y, bw, low)) unlearn(false)
            y -= step
            if (ui.secondary("Settings", x, y, bw, low)) { settings = true; click() }
            return
        }
        val own = sim.powers.groupingBy { it }.eachCount()
        if (own.isEmpty()) ui.center("Beat a giant to take a power", ui.small, ui.h * 0.84f - 125f * u, 0.80f, 0.77f, 0.95f)
        else own.entries.toList().chunked(2).forEachIndexed { i, r -> ui.center(r.joinToString("   ·   ") { it.key.title + if (it.value > 1) " x${it.value}" else "" }, ui.small, ui.h * 0.84f - (120f + 44f * i) * u, 0.60f, 0.88f, 1f, 1f, 0.92f) }
        if (ui.primary("RESUME", x, y, bw, bh)) { setPaused(false); click() }
        y -= 160f * u
        if (ui.secondary("Tutorial", x, y, half, low)) { learn(); return }
        if (ui.secondary("Guide", x + half + 20f * u, y, half, low)) { pages.open(Pages.Page.GUIDE); click() }
        y -= step
        if (ui.secondary("Missions", x, y, half, low)) { settle(); pages.open(Pages.Page.MISSIONS); click() }
        if (ui.secondary("Settings", x + half + 20f * u, y, half, low)) { settings = true; click() }
        y -= step
        if (ui.secondary("Restart", x, y, half, low)) { again(); return }
        if (ui.secondary("Main menu", x + half + 20f * u, y, half, low)) { toTitle(); return }
        y -= step
        if (!phone.flightLog) return
        if (oddMarked) ui.center("Marked. You can send it from Settings, Flight log", ui.small, y + 74f * u, 0.65f, 1f, 0.80f)
        else if (ui.secondary("Mark an odd moment", x, y, bw, low, ui.small)) { flight?.mark("by the player, while paused"); shelve(); oddMarked = true; click() }
    }

    private fun settingsSheet() {
        ui.flush()
        val u = ui.u; val w = ui.w; val pw = min(w - 40f * u, 980f * u); val x = (w - pw) / 2
        val gap = 14f * u; val rh = min(124f * u, (ui.top - ui.bottom - 470f * u) / 8 - gap); val ph = 8 * rh + 7 * gap + 440f * u; val y0 = (ui.h - ph) / 2
        ui.panel(-10f, -10f, w + 20f, ui.h + 20f, 0f, 0.01f, 0f, 0.03f, 0.66f)
        ui.panel(x, y0, pw, ph, 56f * u, 0.065f, 0.045f, 0.13f, 0.98f, 0.55f, 0.50f, 0.85f, 0.9f, 3f * u)
        ui.text("SETTINGS", ui.big, x, y0 + ph - 60f * u, pw, Align.center, 1f, 0.95f, 0.9f)
        var y = y0 + ph - 170f * u - rh; val rx = x + 36f * u; val rw = pw - 72f * u
        fun click() { audio?.play("tap", 0.5f); save.flush() }
        if (ui.toggle("Music", "", save.music, rx, y, rw, rh)) { save.music = !save.music; audio?.musicOn = save.music; click() }; y -= rh + gap
        if (ui.toggle("Sound effects", "", save.sound, rx, y, rw, rh)) { save.sound = !save.sound; audio?.soundOn = save.sound; click() }; y -= rh + gap
        if (ui.toggle("Vibration", "", save.buzz, rx, y, rw, rh)) { save.buzz = !save.buzz; click(); buzz(30, 0.8f) }; y -= rh + gap
        if (ui.toggle("Screen shake", "", save.shake, rx, y, rw, rh)) { save.shake = !save.shake; fx.shakeOn = save.shake; click() }; y -= rh + gap
        if (ui.toggle("Battery saver", "Keeps the game at 60 frames a second", save.saver, rx, y, rw, rh)) { save.saver = !save.saver; if (mode == Mode.PLAY) phone.wantFps(if (save.saver) 60 else guard.cap); click() }; y -= rh + gap
        if (ui.toggle("Explain new things", "The first time something shows up", save.hints, rx, y, rw, rh)) { save.hints = !save.hints; click() }; y -= rh + gap
        if (ui.toggle("Show your last moment", "A short replay of what hit you", save.replay, rx, y, rw, rh)) { save.replay = !save.replay; if (!save.replay) echo = null; click() }; y -= rh + gap
        if (ui.toggle("Show frame rate", "", save.fps, rx, y, rw, rh)) { save.fps = !save.fps; click() }
        val hw = (rw - 20f * u) / 2
        val log = phone.flightLog
        if (log && ui.secondary("Flight log", rx, y0 + 96f * u, hw, 118f * u)) { settings = false; pages.open(Pages.Page.FLIGHTS); click(); return }
        if (ui.primary("DONE", if (log) rx + hw + 20f * u else rx + hw / 2, y0 + 96f * u, hw, 118f * u)) { settings = false; click() }
        ui.text("Star Ripper ${phone.versionName}" + (if (log) "   ·   test build, keeps a flight log" else ""), ui.small, x, y0 + 62f * u, pw, Align.center, 0.60f, 0.57f, 0.76f, 1f, 0.75f)
    }

    private var alight = false
    private var eatenTold: com.uruj.starripper.sim.Star? = null; private var quickTold = 0
    private var lastPlay = ""; private var busySum = 0.0; private var busyN = 0
    private fun pace() = "${guard.fps.toInt()} fps   slowest ${guard.worst.toInt()} ms   sharp ${(guard.scale * 100).toInt()}%   screen ${phone.refresh.toInt()} Hz" + (if (guard.capped) "   held at ${guard.cap}" else "")
    private fun readout() {
        val u = ui.u; val live = mode == Mode.PLAY && !paused
        // menus and the painting rest at 60 on purpose, so there it shows what the last flight ran at
        val t = if (live) pace() else if (lastPlay.isEmpty()) return else "Last flight: $lastPlay"
        val k = min(0.72f, (ui.w - 90f * u) / (ui.width(t, ui.small) + 1f)); val tw = ui.width(t, ui.small) * k + 40f * u
        val y = if (live) ui.bottom - 32f * u else if (mode == Mode.RESULT && pages.page == Pages.Page.NONE && !settings) ui.top - 46f * u else return
        ui.panel((ui.w - tw) / 2, y, tw, 40f * u, 20f, 0f, 0f, 0f, 0.65f)
        ui.text(t, ui.small, 0f, y + 31f * u, ui.w, Align.center, 0.7f, 1f, 0.75f, 1f, k)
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

        // the picture, as large as the screen allows above the words and buttons
        val news = record != null && !newBest && gained.size + gifts.size < 3          // a new best score says it all
        val g = goal; val extra = gained.size.coerceAtMost(2) + gifts.size.coerceAtMost(2) + (if (sealNow) 1 else 0) + (if (weekNow != null) 1 else 0) + (if (news) 1 else 0)
        val need = (842f + 50f * extra) * u + ui.bottom
        val ih = min(ui.top - need, (w - 64f * u) * Painting.H / Painting.W).coerceAtLeast(300f * u); val iw = ih * Painting.W / Painting.H
        val ix = (w - iw) / 2; val iy = ui.top - ih
        ui.panel(ix - 5f * u, iy - 5f * u, iw + 10f * u, ih + 10f * u, 10f * u, 0f, 0f, 0f, 1f, 0.75f, 0.68f, 1f, 0.75f, 3f * u, 30f * u)
        ui.flush()
        if (p != null && p.ready) {
            ui.batch.projectionMatrix.setToOrtho2D(0f, 0f, w, ui.h); ui.batch.disableBlending(); ui.batch.begin()
            ui.batch.setColor(1f, 1f, 1f, 1f)
            ui.batch.draw(p.texture, ix, iy, iw, ih, 0f, 0f, 1f, 1f); ui.batch.end(); ui.batch.enableBlending()
        }
        val m = 48f * u; val spare = max(0f, iy - need)          // whatever the picture left free, shared evenly
        var y = iy - 24f * u - spare * 0.3f
        ui.center(num(shownScore.toLong()), ui.huge, y, 1f, 0.95f, 0.88f, 1f, 1.05f); y -= 112f * u
        val line = when {
            newBest && oldBest > 0 -> (if (daily) "Best of today! +" else "New best! +") + num(score.toLong() - oldBest)
            newBest -> if (daily) "Your first flight today" else if (sim.setup.hard) "Your first hard mode mark. Beat it." else "Your first mark. Beat it."
            todayBest > 0 && score > todayBest -> "Your best run today! +" + num(score.toLong() - todayBest)
            todayBest > score && todayBest < oldBest * 0.8 -> num(todayBest - score.toLong()) + " short of your best today"
            else -> num(oldBest - score.toLong()) + (if (daily) " short of today's best" else " short of your best")
        }
        ui.center(line, ui.mid, y, 1f, if (newBest) 0.72f else 0.80f, if (newBest) 0.30f else 0.62f, min(1f, modeTime * 2f)); y -= 58f * u
        val end = if (sim.retired) "You flew the whole journey and landed safely" else if (sim.cause == Cause.HUNGER) "You starved. Keep ripping, you shrink all the time" else why(sim.cause).let { (t, n) -> t.lowercase().replaceFirstChar { c -> c.uppercase() } + ". " + n }
        ui.center("${sim.rippedTotal} ${if (sim.rippedTotal == 1) "star" else "stars"}   ·   chain x${sim.bestChain}   ·   danger ${sim.peakLevel}   ·   ${sim.time.toInt() / 60}:${"%02d".format(sim.time.toInt() % 60)}", ui.small, y, 0.90f, 0.88f, 1f); y -= 46f * u
        ui.center(end, ui.small, y, 1f, 0.70f, 0.52f, 1f, min(0.92f, (w - 60f * u) / (ui.width(end, ui.small) + 1f))); y -= 46f * u
        // what this run brought
        fun won(t: String, r: Float, g: Float, b: Float) { ui.center(t, ui.small, y, r, g, b, min(1f, max(0f, modeTime * 2f - 1f)), min(1f, (w - 60f * u) / (ui.width(t, ui.small) + 1f))); y -= 50f * u }
        weekNow?.let { won(if (it.finished) "This week's goal is done. You lit a star!  +${it.points}" else (if (it.third == 1) "A third" else "Two thirds") + " of this week's goal done  +${it.points}", 0.55f, 0.92f, 1f) }
        if (sealNow) won("Today's seal earned", 0.65f, 1f, 0.8f)
        if (news) record?.let { won("Record: ${it.news.replaceFirstChar { c -> c.lowercase() }}, " + pages.show(it), 0.70f, 0.95f, 1f) }
        for (q in gained.take(2)) won("Mission done: ${q.text}  +${q.points}", 1f, 0.80f, 0.42f)
        for (q in gifts.takeLast(2)) won("Unlocked: $q", 0.55f, 0.88f, 1f)
        // the next thing to chase
        y -= spare * 0.25f
        if (g != null) {
            val gh = 112f * u; y -= gh
            ui.panel(m, y, w - 2 * m, gh, 34f * u, 0.085f, 0.055f, 0.165f, 1f, 1f, 0.62f, 0.30f, 0.65f, 2f * u)
            ui.center(g.text, ui.small, y + gh - 28f * u, 1f, 0.93f, 0.82f, 1f, min(1f, (w - 2 * m - 50f * u) / (ui.width(g.text, ui.small) + 1f)))
            ui.bar(m + 34f * u, y + 24f * u, w - 2 * m - 68f * u, 16f * u, g.part.toFloat() * min(1f, modeTime), 1f, 0.62f, 0.28f)
        }
        y -= 92f * u + spare * 0.2f
        val now = progress.points; val shownPoints = (pointsBefore + (now - pointsBefore) * min(1f, max(0f, modeTime - 0.4f) / 1.6f).let { 1f - (1f - it) * (1f - it) }).toLong()
        pages.rankBar(ui, m, y, w - 2 * m, shownPoints)

        val bh = 150f * u; val by = ui.bottom + 140f * u; val bw = min(w - 80f * u, 900f * u)
        if (ui.primary("PLAY AGAIN", (w - bw) / 2, by, bw, bh, 0.5f + 0.5f * sin(modeTime * 4f))) { again(); return }
        flight?.let { f ->          // an odd flight, marked the moment it is over; the second tap sends it
            val t = if (!f.marked) "Something odd? Mark it" else "Marked. Tap to send"; val fw = ui.width(t, ui.small) * 0.86f + 60f * u; oddFor += real
            if (ui.pill(t, ix + iw - fw - 14f * u, iy + ih - 88f * u, fw, 74f * u, f.marked) && modeTime > 0.6f && oddFor > 0.5f) { oddFor = 0f; audio?.play("tap", 0.5f); if (f.marked) sendFlights(false) else { f.mark("by the player, after the flight"); shelve() } }
        }
        val half = (bw - 28f * u) / 2; val sy = ui.bottom + 6f * u
        // hardly a star, and no lessons yet: then the way to learn it is worth more than the picture
        if (!save.learned && !daily && sim.rippedTotal < 6 && !sharing) { if (ui.secondary("Show me how", (w - bw) / 2, sy, half, 108f * u)) { learn(); return }; ui.dot((w - bw) / 2 + half - 16f * u, sy + 98f * u, 0.5f + 0.5f * sin(modeTime * 4f)) }
        else if (ui.secondary(if (sharing) "Opening" else "Share painting", (w - bw) / 2, sy, half, 108f * u) && p != null && p.ready && !sharing) { sharing = true; sharePainting(p); sharing = false }
        if (ui.secondary("Main menu", (w - bw) / 2 + half + 28f * u, sy, half, 108f * u)) toTitle()
    }

    private var oddFor = 9f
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
    fun modeTime() = modeTime
    fun button(word: String) = ui.find(word)
    fun openSettings() { settings = true }
    fun useBot(b: Bot?) { bot = b }
    /** The thumb of a flight read back from a file. It makes the choices too, exactly when the player did. */
    private var tape: (() -> Boolean)? = null
    fun fly(f: com.uruj.starripper.meta.Flown) {
        tape = null; val l = f.tutor(); if (l != null) lessons(l) else { startDepth = f.setup().depth; start(Sim(f.setup()), f.kind == "daily", if (f.kind == "daily") f.extra else today()) }
        val codes = f.codes().iterator()
        tape = { var c = 0; while (codes.hasNext()) { c = codes.next(); if (c == 0 || c == 1) break; com.uruj.starripper.meta.Flown.play(c, sim, tutor); c = 0 }; c == 1 }
    }

    private fun tenths(s: Float) = "%.1f s".format(java.util.Locale.US, s)
    private fun num(n: Long) = "%,d".format(java.util.Locale.US, n)
    private companion object { const val GO = "go on"; const val FIRST_LOOK = 0.34f; const val DOZE = 12f; const val PATIENCE = 600; const val BEHIND = "Behind the map no two journeys are alike" }
}
