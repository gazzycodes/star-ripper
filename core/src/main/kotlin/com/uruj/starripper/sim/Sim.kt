package com.uruj.starripper.sim

import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

enum class Kind { SUN, CINDER, GIANT, PULSAR, COMET, WELL }

class Star(var x: Float, var y: Float, val r0: Float, val kind: Kind, val color: Rgb, val seed: Float) {
    /** Matter left, 1 to 0. */
    var h = 1f
    var r = r0
    var vx = 0f; var vy = 0f
    /** 0 to 1, how hard you are tearing it right now. Drives the teardrop shape. */
    var tear = 0f
    /** Angle from the star to you, for the teardrop. */
    var tearAngle = 0f
    var age = 0f
    var dead = false
    /** Seconds it has been on your screen. Nothing may hurt you that you had no time to see. */
    var shown = 0f
    /** Seconds the dots or the ring have been telling you about it, and when they last did. */
    var told = 0f; var toldAt = -9f
    /** Seconds you have been standing in the line its beam is about to take. */
    var lined = 0f; var waited = 0f
    /** How many times it has been let go of. */
    var passes = 0

    /** A giant's shells. Matter is counted in shells, so each good pass visibly breaks one. */
    var layers = 1
    val layersLeft get() = if (kind == Kind.GIANT) kotlin.math.ceil(h * layers - 0.0001f).toInt() else 1
    /** How much of the shell you are on is left. */
    val shell get() = h * layers - (layersLeft - 1)

    /** Twins and moons go round a shared centre. */
    var twin: Star? = null
    var host: Star? = null
    var cx = 0f; var cy = 0f; var orbit = 0f; var turn = 0f; var phase = 0f

    /** Pulsars and beamed giants: dark, a thin warning line, then fire. */
    var beams = false
    var beamAngle = 0f; var beamClock = 0f; var beamPeriod = 2.6f
    val beamWarn get() = beams && age > 1f && beamClock > beamPeriod * 0.42f && beamClock <= beamPeriod * Tuning.BEAM_FIRE
    val beamFire get() = beams && age > 1f && beamClock > beamPeriod * Tuning.BEAM_FIRE

    /** Ghosts fade in and out. While they are faint they can't be grabbed, ripped or hit. */
    var ghost = false; var ghostClock = 0f
    val lit get() = eaten <= 0f && (!ghost || ghostClock < Tuning.GHOST_LIT)
    /** Seconds since a giant or a wormhole began to pull it in, 0 for every other star. It can't touch you any more. */
    var eaten = 0f; var hole = false
    /** 1 solid, 0 gone, for drawing. */
    val glow get() = if (!ghost) 1f else when {
        ghostClock < 0.4f -> ghostClock / 0.4f
        ghostClock < Tuning.GHOST_LIT - 0.7f -> 1f
        ghostClock < Tuning.GHOST_LIT -> 0.62f + 0.38f * abs(((Tuning.GHOST_LIT - ghostClock) * 5f) % 2f - 1f)      // it flickers before it goes
        else -> 0.13f
    }
    /** Seconds until something hurled gets going. */
    var delay = 0f
    /** Never slows down by itself. */
    var drifts = false
    /** The last giant's plates: the angle of the first, and how fast they go round. The second stands opposite. */
    var plates = false; var plateAngle = 0f; var plateTurn = 0.75f
    /** Breathing giants pull harder while this runs from 0 to 1. */
    var breathes = false; var breath = 0f
    /** Closest pass so far, for the nerve bonus. */
    var brushed = 99f
    var healAt = 0f

    /** How far the star stands out toward this angle, [ahead] seconds from now. */
    fun height(angle: Float, ahead: Float): Float {
        if (!plates) return 0f
        val a = abs(Sim.wrap((angle - plateAngle - plateTurn * ahead) * 2f)) * 0.5f          // two plates, half a turn apart
        val e = (Tuning.PLATE_HALF + 0.12f - a) / 0.24f
        return Tuning.PLATE * e.coerceIn(0f, 1f)
    }
    fun haste(ahead: Float) = if (!breathes) 1f else 1f + 0.62f * max(0f, sin((breath + ahead) * 1.75f))

    /** A falling spark: food you only touch. */
    var shard = false
    /** The rare one that holds a power. */
    var golden = false
    /** Seconds until it burns out, or 99 for a star that never does. It only burns while you are near and not holding it. */
    var fuse = 99f
    val burning get() = fuse < Heat.FUSE_WARN && !golden
    /** How far its end reaches. */
    val nova get() = r0 + Heat.NOVA_REACH

    /** A star with a hard crust: it can never be held through, only torn by letting go in time. */
    var dense = false

    /** Set while it can't be finished in one hold from here: the ring is red and you have to let go. */
    var heavy = false

    fun shrink() { r = r0 * (0.40f + 0.60f * h.coerceIn(0f, 1f).pow(0.8f)) * birth() }

    /** New stars ignite over their first moments instead of popping in. */
    fun birth(): Float { val t = (age / 0.9f).coerceIn(0f, 1f); return 0.15f + 0.85f * t * t * (3f - 2f * t) }
}

enum class Ev { AHEAD, LATCH, RELEASE, BURST, SWALLOW, CRUMBLE, HIT, TIMED, WARN, EVOLVE, DEVOLVE, DEATH, GIANT_WAKES, GIANT_LAYER, WARP, OFFER, POWER, BEAM, TWINS, SAVED, CHAIN_LOST, COMET, NERVE, SHELL, REGROW, HURL, FADED, WAYS, ROUTE, ECHO, DANGER, HUNTER, HUNTER_AIMS, HUNTER_LOCKS, HUNTER_LUNGES, HUNTER_HURT, HUNTER_DOWN, BITE, DODGE, NOVA, WONDER, WONDER_ENDS, SPARK, GOLD, JUMP, FINISH, CLUNG, CLANG, GRAZE, SCORCH, SERPENT, SERPENT_NEAR, SERPENT_BACK, SERPENT_CUT, SERPENT_DOWN, SERPENT_LOST, WIND, WIND_STAR, CALM_OVER }

class Event(val type: Ev, val x: Float, val y: Float, val value: Float, val star: Star?, val vx: Float = 0f, val vy: Float = 0f, val n: Int = 0)

/** Why the last hit or the end came, so the game can say it plainly. */
enum class Cause { NONE, HUNGER, GIANT, HEAVY, STAR, CINDER, TWIN, MOON, BEAM, COMET, WELL, PLATE, HUNTER, NOVA, SERPENT }

/** One point of the path, kept for the light painting. */
class PathPoint(val x: Float, val y: Float, val speed: Float, val mass: Float, val r: Float, val g: Float, val b: Float)
/** [at] is the point of the path where it happened. */
class Splash(val x: Float, val y: Float, val r: Float, val color: Rgb, val at: Int)

/** The safe sky of the tutorial: which stars there are, and whether you get hungry. */
class Drill(val armored: Float = 0f, val cinders: Float = 0f, val hungry: Boolean = false, val empty: Boolean = false, val hunter: Boolean = false,
            /** Practice borrows the sky of the galaxy where a danger lives. */ val sky: Galaxy? = null, val moons: Boolean = false, val comets: Float = 0f, val burning: Float = 0f, val serpent: Boolean = false)

/** What a run starts from. The daily sky fixes the map, so everyone flies the same one. */
class Setup(val seed: Long, val depth: Int = 0, val pool: Set<Power> = BASE, val twists: List<Twist> = emptyList(), val fixed: Boolean = false, val training: Boolean = false,
            /** Replaces the first galaxy, for the daily sky and the tutorial. */ val first: Galaxy? = null, /** The same journey for people who have finished it. */ val hard: Boolean = false,
            /** The first flights of someone who took no lessons: a short tap holds on by itself until the star breaks, and the first crashes cost little. */ val gentle: Boolean = false) {
    companion object {
        /** Powers you may pick when you start in a later galaxy: about half of what its giants would have left you. */
        fun gifts(depth: Int) = if (depth == 0) 0 else 1 + min(depth, 5) / 2
        val BASE: Set<Power> = Power.values().filter { it.rank == 0 }.toSet()
    }
}

/**
 * The whole game without a screen: fixed steps, one input (held or not), no libGDX.
 * That keeps it testable, and lets bots play thousands of runs.
 */
class Sim(val setup: Setup) {
    constructor(seed: Long, startDepth: Int = 0) : this(Setup(seed, startDepth))
    val seed get() = setup.seed
    val startDepth get() = setup.depth
    val training get() = setup.training
    private val rnd = Random(setup.seed)
    /** Gifts and ways come from their own dice, so they are the same for everyone on a daily sky. */
    private val luck = Random(setup.seed xor 0x5DEECE66DL)

    var x = 0f; var y = 0f
    var vx = 0f; var vy = Tuning.CRUISE
    var px = 0f; var py = 0f            // last step, for smooth drawing between steps
    var mass = Tuning.START_MASS
    var radius = Tuning.playerRadius(mass)
    var blackHole = false
    /** The colour of your tail: a running mix of what you've been eating. */
    var cr = 1f; var cg = 0.75f; var cb = 0.5f

    var depth = startDepth
    var galaxy = (setup.first ?: Galaxies.at(depth, setup.seed)).with(more = setup.twists)
    /** What the tutorial wants in its sky. */
    var drill = Drill()
    var ripped = 0                       // in this galaxy
    var rippedTotal = 0
    var giant: Star? = null
    var giantsKilled = 0

    var score = 0.0
    var chain = 0
    var chainLeft = 0f
    var bestChain = 0
    var peakMass = mass
    var time = 0f
    var perfects = 0

    val stars = ArrayList<Star>()
    val events = ArrayList<Event>()
    val path = ArrayList<PathPoint>()
    val splashes = ArrayList<Splash>()

    /** The danger level, and how far it is to the next one. It only ever climbs, except when a giant falls. */
    var heat = Heat.start(startDepth, setup.hard)
    private val coldest = heat
    val level get() = heat.toInt()
    var peakLevel = heat.toInt(); private set
    val pack = Pack(this, setup.seed xor 0x2545F491L)
    val trail = Trail(this, setup.seed xor 0x6A09E667L)
    val rare = Rare(this, setup.seed xor 0x9E3779B9L)
    /** What a point is worth right now. */
    val worthNow get() = bonus * (1.0 + Heat.PAYS * (level - 1)) * (if (rare.eclipse) 3.0 else 1.0) * (if (setup.hard) 2.0 else 1.0)
    /** Set when the giant of the last galaxy falls: the journey is done, and the world waits for you to say whether you fly on. */
    var finale = false; private set
    var finished = false; private set
    /** You ended the run yourself, at the top. */
    var retired = false; private set

    val powers = ArrayList<Power>()
    /** Three powers to choose from. While this is set the world stands still. */
    var offer: List<Power>? = null
    /** Two ways on, after the gift. The world still stands still. */
    var routes: List<Route>? = null
    val waiting get() = offer != null || routes != null || finale
    /** Points count this much in this galaxy. */
    var bonus = 1.0; private set
    var wild = false; private set
    var wildsBeaten = 0; private set
    /** Gifts still to choose, and whether the road forks after them. */
    var gifts = 0; private set
    var giftsAll = 0; private set
    private var fork = false
    /** Where in the path each galaxy ended. */
    val gates = ArrayList<Int>()
    /** Seconds until the hard light shell is back. */
    var shellIn = 0f; private set

    var held = false
    var tether: Star? = null
    /** The star a press would grab right now. */
    var target: Star? = null
    var spin = 1f
    /** How hard you are ripping right now, 0 to 1. */
    var ripping = 0f
    var gap = 99f
    /** Seconds until you touch something if you keep holding. 9 means nothing to fear. */
    var danger = 9f
    /** What you would touch. */
    var threat: Star? = null
    /** In free flight: seconds until you fly into something, 9 when the way is clear, and what it is. */
    var fear = 9f; private set
    var foe: Star? = null; private set
    /** While you hold: letting go right now would fling you into something. */
    var badFling = false; private set
    var flingFoe: Star? = null; private set
    var safe = 0f                        // seconds of not being hurt
    var dead = false
    var cause = Cause.NONE
    /** What hurt you last: the star, or the hunter. */
    var by: Star? = null; private set
    var byHunter: Hunter? = null; private set
    val byBeast get() = byHunter != null || cause == Cause.SERPENT

    private var diving = false
    private var tetherTime = 0f
    private var late = 0f
    /** What you let go for in time, and until when it keeps out of your way. */
    private var spared: Star? = null; private var sparedFor = 0f
    private var warned = 0
    private var lastLeft: Star? = null
    private var leftAt = -9f
    /** Seconds left without hunger. */
    var fed = 0f
    private var spent = false            // this press already had its star
    private var tick = 0
    private var calm = true              // hunger waits for your first rip
    private var beamCool = 0f
    private var twinBurst: Star? = null
    private var twinAt = -9f
    private var offerIn = 0f
    private var fanged = 0f
    private val blasts = ArrayList<Star>()
    private var pressed = 0f; private var swept: Star? = null
    private var warping: Star? = null
    var hitsTaken = 0; private set
    private var freeHits = 0
    /** Nobody loses before they have learned to hold: until the first star, and for a short while only, a crash is nothing but a bounce. */
    val beginner get() = calm && depth == 0 && !training
    /** How long the last beaten giant took, from the moment it woke. */
    var fight = 0f; private set
    private var woke = 0f
    /** Beaten without crashing once during the fight. */
    var cleanGiants = 0; private set

    val mult get() = 1 + chain
    fun has(p: Power) = powers.count { it == p }
    val hitKeep get() = Heat.keep(level).let { it + (1f - it) * (when (has(Power.CORE)) { 0 -> 0f; 1 -> 0.30f; else -> 0.50f }) }
    /** How much worse everything hurts now than at the start. */
    private val harm get() = (1f - Heat.keep(level)) / (1f - Tuning.HIT_KEEP)
    /** Seconds before the touch at which the ring turns red. */
    val now get() = Tuning.now(depth)
    val hitsLeft get() = Tuning.hitsLeft(mass, hitKeep, blackHole) + has(Power.SPARE) + (if (has(Power.SHELL) > 0 && shellIn <= 0f) 1 else 0)

    // ------------------------------------------------------------------ the field

    private fun starScale() = (mass / 10f).coerceAtLeast(1f).pow(0.24f)

    /** Where the camera looks, more or less, and whether a place is on the screen, with [more] units to spare. */
    private val eyeX get() = tether.let { if (it != null) x + (it.x - x) * 0.55f else x + vx * 0.30f }
    private val eyeY get() = tether.let { if (it != null) y + (it.y - y) * 0.55f else y + vy * 0.30f }
    private fun inSight(px: Float, py: Float, more: Float): Boolean {
        val hw = Tuning.viewWidth(mass) * 0.5f * Tuning.SIGHT * (giant?.let { if (it.dead) 1f else 1f + 0.38f * (1f - ((hypot(it.x - x, it.y - y) - it.r) / 26f).coerceIn(0f, 1f)) } ?: 1f)
        return abs(px - eyeX) < hw + more && abs(py - eyeY) < hw * 2.25f + more
    }

    /** Keeps space filled in every direction. [keepOut] is the empty circle around you. */
    private fun populate(keepOut: Float) {
        if (training && drill.empty) return
        val scale = starScale()
        val view = Tuning.viewWidth(mass)
        val reach = view * 2.1f
        val space = 11.6f * scale * (if (Twist.TITANS in galaxy.twists) 1.30f else if (Twist.SWARM in galaxy.twists) 0.74f else 1f)
        val it = stars.iterator()
        while (it.hasNext()) {
            val s = it.next()
            if (s.dead || (s !== giant && s.host == null && s !== tether && hypot(s.x - x, s.y - y) > reach * 1.7f)) { it.remove(); s.dead = true; s.twin?.let { t -> free(t) } }
        }
        val late = ripped > galaxy.quota / 3 || depth > 0 || training
        if (setup.fixed) { map(keepOut, reach, scale, space, late); return }
        for (i in 0 until 22) {
            val a = rnd.nextFloat() * 6.2831855f
            val d = keepOut + sqrt(rnd.nextFloat()) * (reach - keepOut)
            val sx = x + cos(a) * d; val sy = y + sin(a) * d
            if (time > 0f && keepOut > 9f && inSight(sx, sy, 4f * scale)) continue          // no star comes out of nothing before your eyes
            spawn(rnd, sx, sy, scale, space, late)
        }
    }

    /** The daily sky: every place has its own star, whoever flies there and whenever. */
    private val visited = HashMap<Long, Float>()
    private fun map(keepOut: Float, reach: Float, scale: Float, space: Float, late: Boolean) {
        val cell = 12.5f
        val n = (reach / cell).toInt() + 1; val cx = Math.floor((x / cell).toDouble()).toInt(); val cy = Math.floor((y / cell).toDouble()).toInt()
        for (j in -n..n) for (i in -n..n) {
            val gx = cx + i; val gy = cy + j; val key = (gx.toLong() shl 32) xor (gy.toLong() and 0xffffffffL)
            if (time - (visited[key] ?: -99f) < 16f) continue
            val r = Random((setup.seed * 31 + depth) * 1000003L + gx * 7919L + gy * 104729L); r.nextInt()
            val sx = (gx + 0.15f + 0.7f * r.nextFloat()) * cell; val sy = (gy + 0.15f + 0.7f * r.nextFloat()) * cell
            val d = hypot(sx - x, sy - y)
            if (d < keepOut || d > reach || time > 0f && keepOut > 9f && inSight(sx, sy, 4f * scale)) continue
            if (r.nextFloat() < 0.90f) { val was = stars.size; spawn(r, sx, sy, scale, space * 0.8f, late); if (stars.size > was) visited[key] = time }
        }
    }

    private fun spawn(rnd: Random, sx: Float, sy: Float, scale: Float, space: Float, late: Boolean) {
        run {
            // sizes: mostly your own size class, some small snacks, some you have to come back to
            val roll = rnd.nextFloat()
            val size = when {
                roll < 0.26f -> 1.25f + 0.35f * rnd.nextFloat()
                roll < 0.84f -> 1.75f + 0.75f * rnd.nextFloat()
                else -> 2.8f + 1.1f * rnd.nextFloat()
            } * scale * (if (Twist.TITANS in galaxy.twists) 1.6f else if (Twist.SWARM in galaxy.twists) 0.74f else 1f)
            val what = rnd.nextFloat()
            val dense = (ripped > 1 || depth > 0 || training) && rnd.nextFloat() < armored()
            val col = galaxy.stars[rnd.nextInt(galaxy.stars.size)]
            val g = galaxy; val cinders = if (training) drill.cinders else g.cinders
            if (what < g.twins) {
                val ra = (1.35f + 0.55f * rnd.nextFloat()) * scale; val rb = (1.25f + 0.45f * rnd.nextFloat()) * scale
                val orbit = (ra + rb + (4.6f + 1.4f * rnd.nextFloat()) * scale) * 0.5f
                if (!roomFor(sx, sy, orbit + ra, space * 0.7f)) return
                val b = Star(0f, 0f, rb, Kind.SUN, galaxy.stars[rnd.nextInt(galaxy.stars.size)], rnd.nextFloat())
                val s = Star(0f, 0f, ra, Kind.SUN, col, rnd.nextFloat())
                val w = (0.75f + 0.35f * rnd.nextFloat()) * (if (rnd.nextBoolean()) 1f else -1f); val ph = rnd.nextFloat() * 6.28f
                for ((k, q) in listOf(s, b).withIndex()) { q.cx = sx; q.cy = sy; q.orbit = orbit; q.turn = w; q.phase = ph + k * PI.toFloat(); place(q) }
                s.twin = b; b.twin = s
                stars += s; stars += b
            } else if (late && what < g.twins + cinders) {
                if (roomFor(sx, sy, size * 0.8f, space * 0.5f)) stars += Star(sx, sy, size * 0.8f, Kind.CINDER, col, rnd.nextFloat()).also { flow(it) }
            } else if (what >= g.twins + g.cinders && what < g.twins + g.cinders + g.pulsars) {
                val r = 1.15f * scale
                if (roomFor(sx, sy, r + 1.5f, space * 0.6f)) stars += Star(sx, sy, r, Kind.PULSAR, Rgb(0.55f, 0.85f, 1.25f), rnd.nextFloat()).also { p ->
                    p.beams = true; p.beamAngle = rnd.nextFloat() * 3.14f; p.beamPeriod = 2.5f + 0.7f * rnd.nextFloat(); p.beamClock = rnd.nextFloat() * p.beamPeriod; p.turn = if (rnd.nextBoolean()) 0.55f else -0.55f; flow(p) }
            } else if (what >= g.twins + g.cinders + g.pulsars && what < g.twins + g.cinders + g.pulsars + g.wells) {
                val r = (0.85f + 0.35f * rnd.nextFloat()) * scale
                if (roomFor(sx, sy, r + 2.5f, space * 0.62f)) stars += Star(sx, sy, r, Kind.WELL, Rgb(0.9f, 0.35f, 0.12f), rnd.nextFloat()).also { flow(it) }
            } else {
                val r = if (dense) (2.25f + 0.65f * rnd.nextFloat()) * scale else size
                if (roomFor(sx, sy, r, space * 0.5f)) stars += Star(sx, sy, r, Kind.SUN, col, rnd.nextFloat()).also {
                    it.dense = dense
                    if (!dense && rnd.nextFloat() < g.ghosts) { it.ghost = true; it.ghostClock = rnd.nextFloat() * Tuning.GHOST_ROUND }
                    if ((if (training) drill.burning > 0f else level >= Step.BURN.level) && !dense && !it.ghost && rnd.nextFloat() < (if (training) drill.burning else Heat.burning(level))) it.fuse = Heat.fuse(level) * (0.85f + 0.4f * rnd.nextFloat())
                    if (level >= Step.DRIFT.level && !training) drift(it, rnd)
                    // armored stars in twos: let go of one, and the other is right there
                    if (dense && level >= Step.PAIRS.level && !training && rnd.nextFloat() < 0.5f) {
                        val pa = rnd.nextFloat() * 6.28f; val r2 = (1.9f + 0.5f * rnd.nextFloat()) * scale; val pd = r + r2 + 4.2f * scale
                        if (roomFor(sx + cos(pa) * pd, sy + sin(pa) * pd, r2, space * 0.3f)) moons += Star(sx + cos(pa) * pd, sy + sin(pa) * pd, r2, Kind.SUN, col, rnd.nextFloat()).also { o -> o.dense = true; o.vx = it.vx; o.vy = it.vy; o.drifts = it.drifts }
                    }
                    if (Twist.DRIFT in g.twists) { val a = rnd.nextFloat() * 6.28f; val v = 1.6f + 1.8f * rnd.nextFloat(); it.vx = cos(a) * v; it.vy = sin(a) * v; it.drifts = true }
                    flow(it)
                    // from the second galaxy on, some armored stars have a dead moon: now you have two things to time
                    if (dense && (depth > 0 || drill.moons) && rnd.nextFloat() < (if (drill.moons) 1f else 0.22f + 0.05f * depth) && roomFor(sx, sy, r + 5f * scale, space * 0.35f)) {
                        val m = Star(0f, 0f, 0.85f * scale, Kind.CINDER, col, rnd.nextFloat())
                        m.host = it; m.cx = sx; m.cy = sy; m.orbit = r + 3.5f * scale; m.turn = (0.9f + 0.4f * rnd.nextFloat()) * (if (rnd.nextBoolean()) 1f else -1f); m.phase = rnd.nextFloat() * 6.28f; place(m)
                        moons += m
                    }
                }
            }
            if (moons.isNotEmpty()) { for (m in moons) if (m.host == null) flow(m); stars += moons; moons.clear() }
        }
    }

    private val moons = ArrayList<Star>()
    /** Where the current runs in this galaxy, or null where the sky stands still. */
    val current: Float? get() = if (Twist.CURRENT in galaxy.twists) ((setup.seed xor (depth * 7919L)) and 1023L) / 1023f * 6.2831855f else null
    private fun flow(s: Star) { val a = current ?: return; val v = 3.4f + 1.2f * s.seed; s.vx += cos(a) * v; s.vy += sin(a) * v; s.drifts = true }
    /** Share of stars that are armored: few at first, more the closer the giant, more in every galaxy. */
    private fun armored(): Float {
        if (training) return drill.armored
        val near = (ripped.toFloat() / galaxy.quota).coerceIn(0f, 1f)
        val base = Tuning.ARMORED + Tuning.ARMORED_DEPTH * depth + Tuning.ARMORED_LATE * near + Heat.armor(level)
        return (if (Twist.ARMOR in galaxy.twists) base * 1.7f else base).coerceAtMost(0.62f)
    }

    private var cometIn = 3f
    /** Comets start out of sight and pass close by, never aimed right at you. */
    private fun comets(dt: Float) {
        val rate = if (training) drill.comets else max(galaxy.comets, Heat.comets(level)); if (rate <= 0f) return
        cometIn -= dt
        if (cometIn > 0f) return
        cometIn = (3.3f + 2.2f * rnd.nextFloat()) / rate / (1f + 0.05f * depth)
        val far = Tuning.viewWidth(mass) * 1.35f
        val a = rnd.nextFloat() * 6.2831855f; val side = (3.5f + 5.5f * rnd.nextFloat()) * (if (rnd.nextBoolean()) 1f else -1f)
        val lead = far / Tuning.COMET_SPEED
        val tx = x + vx * lead * 0.35f - sin(a) * side; val ty = y + vy * lead * 0.35f + cos(a) * side
        stars += Star(tx - cos(a) * far, ty - sin(a) * far, 0.85f * starScale(), Kind.COMET, Rgb(0.6f, 0.95f, 1.2f), rnd.nextFloat()).also { it.vx = cos(a) * Tuning.COMET_SPEED; it.vy = sin(a) * Tuning.COMET_SPEED; it.drifts = true; it.age = 2f }
    }

    private fun roomFor(sx: Float, sy: Float, size: Float, space: Float): Boolean {
        for (s in stars) {
            val own = if (s.twin != null) s.orbit + s.r0 else s.r0
            val cx = if (s.twin != null) s.cx else s.x; val cy = if (s.twin != null) s.cy else s.y
            val more = if (s.kind == Kind.GIANT) (if (galaxy.giantMoon) 11f else 5f) else 0f
            if (hypot(cx - sx, cy - sy) < space + own + size + more) return false
        }
        return true
    }

    private fun place(s: Star) {
        s.x = s.cx + cos(s.phase) * s.orbit; s.y = s.cy + sin(s.phase) * s.orbit
        s.vx = -sin(s.phase) * s.orbit * s.turn; s.vy = cos(s.phase) * s.orbit * s.turn
    }

    /** Its partner is gone, so it drifts off along its last direction. */
    private fun free(s: Star) { s.twin = null; s.host = null; s.orbit = 0f }

    private fun moveStars(dt: Float) {
        for (i in stars.indices) {
            val s = stars[i]
            s.age += dt
            if (s.age < 1f) s.shrink()
            val h = s.host
            if (s.kind == Kind.GIANT) { chase(s, dt); fight(s, dt) }
            if (s.fuse < 90f && s !== tether && (s.fuse > Heat.FUSE_WARN || s.shown > 0f) && hypot(s.x - x, s.y - y) < 19f) { s.fuse -= dt; if (s.fuse <= 0f && !s.dead) burnt += s }
            if (s.ghost) { s.ghostClock += dt; if (s.ghostClock > Tuning.GHOST_ROUND) s.ghostClock -= Tuning.GHOST_ROUND }
            if (s.eaten > 0f) { if (!s.dead) pulled(s, dt); continue }
            if (s.delay > 0f) { s.delay -= dt; giant?.let { g -> if (!g.dead) { val a = atan2(s.vy, s.vx); s.x = g.x + cos(a) * (g.r + s.r * 0.4f); s.y = g.y + sin(a) * (g.r + s.r * 0.4f) } }; continue }
            if (h != null) {
                if (h.dead) free(s) else { s.phase += s.turn * dt; s.cx = h.x; s.cy = h.y; place(s) }
            } else if (s.twin != null) { s.phase += s.turn * dt; place(s) }
            else if (s.kind == Kind.GIANT) { s.x += s.vx * dt; s.y += s.vy * dt }
            else if (s.drifts) { s.x += s.vx * dt; s.y += s.vy * dt }
            else if (s.vx != 0f || s.vy != 0f) { s.x += s.vx * dt; s.y += s.vy * dt; val k = exp(-dt * 0.8f); s.vx *= k; s.vy *= k; if (abs(s.vx) + abs(s.vy) < 0.05f) { s.vx = 0f; s.vy = 0f } }
            // out of your sight a pulsar stays dark, so its dashed line always comes first
            if (s.beams && s.shown <= 0f && tether !== s) s.beamClock = min(s.beamClock, s.beamPeriod * 0.22f)
            if (s.beams && !(s.beamWarn && courtesy(s, dt))) { s.beamClock += dt; if (s.beamClock > s.beamPeriod) s.beamClock -= s.beamPeriod; if (!s.beamFire) s.beamAngle += s.turn * dt else s.beamAngle += s.turn * 0.35f * dt }
        }
    }

    /** A beam waits a blink for someone who has only just come into its line. True while it waits. */
    private fun courtesy(s: Star, dt: Float): Boolean {
        val dx = x - s.x; val dy = y - s.y; val bx = cos(s.beamAngle); val by = sin(s.beamAngle)
        val on = abs(dx * bx + dy * by) < s.r + Tuning.BEAM_LENGTH * 1.15f + 1f && abs(-dx * by + dy * bx) < Tuning.BEAM_HALF + radius + 0.35f
        s.lined = if (on) s.lined + dt else 0f
        if (s.beamClock + dt <= s.beamPeriod * Tuning.BEAM_FIRE) { s.waited = 0f; return false }
        if (!on || s.lined > Tuning.TOLD || s.waited > Tuning.TOLD) return false
        s.waited += dt; return true
    }

    // ------------------------------------------------------------------ where you will be

    /** Your path over the next second: a point every 1/30 s. With [change] your thumb does the other thing after that many seconds. */
    fun foretell(out: FloatArray, change: Float = 99f) {
        val t = tether; val sp = spin; val dv = diving; val dt = 1f / 60f; var o = t; var ax = x; var ay = y; var ux = vx; var uy = vy; var from = tetherTime
        for (i in 0 until out.size) {
            val at = i * dt
            if (at >= change && at - dt < change) {
                if (o != null) {          // let go
                    val dx = ax - o.x - o.vx * at; val dy = ay - o.y - o.vy * at; val d = hypot(dx, dy).coerceAtLeast(0.01f); val vr = ((ux - o.vx) * dx + (uy - o.vy) * dy) / d
                    if (vr < 0f) { ux -= dx / d * vr; uy -= dy / d * vr }; ux *= Tuning.FLING_BOOST; uy *= Tuning.FLING_BOOST; o = null
                } else target?.let { q -> o = q; spin = if ((ax - q.x) * (uy - q.vy) - (ay - q.y) * (ux - q.vx) >= 0f) 1f else -1f; diving = q.dense || q.kind == Kind.GIANT; from = -at }
            }
            o?.let { q ->
                val qx = q.x + q.vx * at; val qy = q.y + q.vy * at
                fo[0] = ax - qx; fo[1] = ay - qy; fo[2] = ux - q.vx; fo[3] = uy - q.vy; swingStep(fo, q.r, q.kind == Kind.CINDER, diving, pace(q), from + at, dt); ux = fo[2] + q.vx; uy = fo[3] + q.vy }
            ax += ux * dt; ay += uy * dt
            if (i % 2 == 1) { out[i - 1] = ax; out[i] = ay }
        }
        spin = sp; diving = dv
    }

    private var hurlIn = 4f
    /** What each giant does besides being big. */
    private fun fight(g: Star, dt: Float) {
        if (g.breathes) g.breath += dt
        if (g.plates) g.plateAngle = wrap(g.plateAngle + g.plateTurn * dt)
        if (galaxy.giantHurls) {
            hurlIn -= dt
            if (hurlIn <= 0f && hypot(g.x - x, g.y - y) < g.r + 34f) {
                hurlIn = 2.6f + 1.2f * rnd.nextFloat()
                val a = atan2(y - g.y, x - g.x) + (rnd.nextFloat() - 0.5f) * 2.6f
                hurled += Star(g.x, g.y, 0.9f * starScale(), Kind.COMET, Rgb(0.6f, 0.95f, 1.2f), rnd.nextFloat()).also { it.vx = cos(a) * Tuning.COMET_SPEED * 0.8f; it.vy = sin(a) * Tuning.COMET_SPEED * 0.8f; it.drifts = true; it.delay = 1.1f; it.age = 2f }
                events += Event(Ev.HURL, g.x + cos(a) * g.r, g.y + sin(a) * g.r, 0f, g)
            }
        }
        if (Twist.REGROW in galaxy.twists && tether !== g && g.layersLeft < g.layers && time > g.healAt) {
            g.healAt = time + 8f
            g.h = min(1f, g.layersLeft.toFloat() / g.layers + 1f / g.layers); g.shrink()
            events += Event(Ev.REGROW, g.x, g.y, g.layersLeft.toFloat(), g)
        }
    }
    private val hurled = ArrayList<Star>()

    /** Something big takes this star. What you can see goes to it in plain view, and nothing you can see is ever just gone. */
    internal fun take(o: Star, hole: Boolean = false) {
        o.twin?.let { free(it) }; o.twin = null; o.orbit = 0f
        if (inSight(o.x, o.y, o.r)) { o.eaten = 0.001f; o.hole = hole; o.fuse = 99f } else o.dead = true
    }
    private fun pulled(s: Star, dt: Float) {
        s.eaten += dt; val g = giant; val tx = if (s.hole) rare.hx else g?.x ?: s.x; val ty = if (s.hole) rare.hy else g?.y ?: s.y
        val dx = tx - s.x; val dy = ty - s.y; val d = hypot(dx, dy).coerceAtLeast(0.01f); val v = 6f + 75f * s.eaten
        s.vx = dx / d * v; s.vy = dy / d * v; s.x += s.vx * dt; s.y += s.vy * dt; s.r = s.r0 * (1f - 0.45f * min(1f, s.eaten))
        if (d - (if (s.hole) 1f else g?.r ?: 0f) < s.r * 0.4f || s.eaten > 1.2f || (!s.hole && (g == null || g.dead))) { s.dead = true; events += Event(Ev.CRUMBLE, s.x, s.y, s.r0, s, -s.vx, -s.vy, 1) }
    }

    /** A woken giant comes after you, so the fight finds you wherever you fling yourself. */
    private fun chase(s: Star, dt: Float) {
        val dx = x - s.x; val dy = y - s.y; val d = hypot(dx, dy).coerceAtLeast(0.01f)
        val far = d - s.r - Tuning.viewWidth(mass) * 0.62f
        val want = if (tether === s) 0f else (far * 1.1f).coerceIn(0f, 19f)
        val k = 1f - exp(-dt * 2.2f)
        s.vx += (dx / d * want - s.vx) * k; s.vy += (dy / d * want - s.vy) * k
        // it burns up what it passes, which keeps the way round it clear
        if (tick % 6 == 0) for (i in stars.indices) {
            val o = stars[i]
            if (o === s || o === tether || o.host != null || o.dead || o.eaten > 0f || hypot(o.x - s.x, o.y - s.y) - s.r - o.r > 8.0f) continue
            take(o)
        }
    }

    /** A new lesson: the old sky goes, a fresh one comes. */
    fun teach(d: Drill, layers: Int = 0) {
        drill = d
        d.sky?.let { galaxy = it }
        for (o in stars) if (o !== tether) { o.dead = true; o.twin?.let { free(it) } }
        stars.removeAll { it.dead }
        giant = null
        if (!d.empty) populate(9f)
        if (layers > 0) { galaxy = galaxy.with(layers = layers); wakeGiant() }
    }

    private fun wakeGiant() {
        val sp = hypot(vx, vy).coerceAtLeast(0.01f)
        val d = Tuning.viewWidth(mass) * 1.9f
        val gx = x + vx / sp * d; val gy = y + vy / sp * d
        val g = Star(gx, gy, 8.2f * starScale().coerceAtMost(1.45f), Kind.GIANT, galaxy.giant, rnd.nextFloat())
        g.layers = galaxy.layers
        g.brushed = hitsTaken.toFloat()       // to know later whether you beat it without a scratch
        g.breathes = galaxy.giantBreathes; g.plates = galaxy.giantPlates; g.plateAngle = rnd.nextFloat() * 6.28f
        g.plateTurn = 0.75f * (if (rnd.nextBoolean()) 1f else -1f); hurlIn = 3f
        if (galaxy.giantBeams) { g.beams = true; g.beamPeriod = 3.7f; g.turn = 0.30f; g.beamAngle = rnd.nextFloat() * 3.14f }
        for (o in stars) if (o !== tether && hypot(o.x - gx, o.y - gy) < g.r0 + o.r0 + (if (galaxy.giantMoon) 14f else 7f)) take(o)
        stars.removeAll { it.dead }
        stars += g
        giant = g; woke = time
        if (galaxy.giantMoon) {
            val m = Star(0f, 0f, 1.9f * starScale().coerceAtMost(1.45f), Kind.CINDER, galaxy.giant, rnd.nextFloat())
            m.host = g; m.cx = gx; m.cy = gy; m.orbit = g.r0 + 5.6f; m.turn = 0.62f; m.phase = rnd.nextFloat() * 6.28f; place(m)
            stars += m
        }
        events += Event(Ev.GIANT_WAKES, gx, gy, g.r0, g)
    }

    // ------------------------------------------------------------------ one step

    /** Hears every input just before it counts: 0 and 1 for a step, 16 and up for a choice. */
    var tap: ((Int) -> Unit)? = null

    /** Nothing can hurt you for a moment, no star is about to blow and no hunter about to jump: a first meeting must never cost you anything. */
    fun shelter() { if (dead || waiting) return; tap?.invoke(50); safe = max(safe, 0.45f)
        for (o in stars) if (o.fuse < 2.4f && !o.golden) o.fuse = 2.4f
        for (h in pack.all) if (h.mood == Hunter.Mood.AIM) { h.turn(Hunter.Mood.STALK); h.cool = 0.9f }
        trail.it?.let { if (!it.leaving) it.lag = max(it.lag, Trail.NEAR + 0.35f) }
    }

    fun step(thumb: Boolean) {
        if (dead || waiting) return
        tap?.invoke(if (thumb) 1 else 0)
        val press = if (setup.gentle) cling(thumb) else thumb
        val dt = Tuning.DT
        px = x; py = y
        time += dt
        if (press && !held) spent = false
        val letGo = !press && held
        held = press
        safe = max(0f, safe - dt); beamCool = max(0f, beamCool - dt); fanged = max(0f, fanged - dt)

        shellIn = max(0f, shellIn - dt)
        if (beginner && (time > Tuning.CALM_SECONDS || freeHits >= Tuning.CALM_CRASHES)) { calm = false; events += Event(Ev.CALM_OVER, x, y, 0f, null) }
        climb(dt)
        moveStars(dt)
        if (burnt.isNotEmpty()) { for (s in burnt) nova(s); burnt.clear(); if (dead) return }
        pack.step(dt); if (dead) return
        trail.step(dt); if (dead) return
        rare.step(dt)
        if (hurled.isNotEmpty()) { stars += hurled; hurled.clear() }
        comets(dt)
        if (tether?.dead == true) { tether = null }
        tether?.let { if (!it.lit) { events += Event(Ev.FADED, it.x, it.y, 0f, it); release(false) } }
        target = tether ?: pickTarget()
        if (letGo && tether != null) release(false)
        if (held && !spent && tether == null) target?.let { latch(it) }

        val t = tether
        if (t != null) { tetherTime += dt; swing(t, dt) } else fly(dt)
        x += vx * dt; y += vy * dt

        ripping = 0f
        gap = 99f
        touchStars(dt)
        if (dead) return
        tether?.let { if (it.kind == Kind.CINDER && !it.dead) crumble(it, dt) }
        swept?.let { swept = null; if (!it.dead) { it.dead = true; if (tether === it) release(false); it.twin?.let { t -> free(t) }; events += Event(Ev.CRUMBLE, it.x, it.y, it.r0, it, vx, vy) } }
        if (tether == null) pressed = 0f
        beamsTouch()
        if (dead) return
        if (blasts.isNotEmpty()) { val b = ArrayList(blasts); blasts.clear(); for (s in b) if (!s.dead) burst(s) }
        warping?.let { warping = null; warp(it) }
        if (!training && giant == null && ripped >= galaxy.quota && safe <= 0f) wakeGiant()
        hunger(dt)
        if (dead) return
        look()

        if (chain > 0) {
            chainLeft -= dt
            if (chainLeft <= 0f) { events += Event(Ev.CHAIN_LOST, x, y, chain.toFloat(), null); chain = 0 }
        }
        for (s in stars) s.tear += ((if (s === tornStar) ripping else 0f) - s.tear) * (1f - exp(-dt * (if (s === tornStar) 14f else 6f)))
        if (offerIn > 0f) { offerIn -= dt; if (offerIn <= 0f) give() }
        if (++tick % 3 == 0) path += PathPoint(x, y, hypot(vx, vy), mass, cr, cg, cb)
        if (tick % 12 == 0) populate(Tuning.viewWidth(mass) * 0.78f)
    }

    /** Stars a new player held to the end alone, taps that let go too soon, and how often the game held on for them. */
    private var own = 0; private var hasty = 0; private var clung = 0
    var clinging = false; private set
    private var thumbDown = false
    /** Someone who only taps would never break a star, and never see what this game is. So a tap holds on for them, less and less often, until they do it themselves. */
    private fun cling(thumb: Boolean): Boolean {
        val lifted = thumbDown && !thumb; thumbDown = thumb; val t = tether
        if (clinging) {
            if (t == null) { clinging = false; clung++; hasty = 0; events += Event(Ev.CLUNG, x, y, clung.toFloat(), null); return false }
            if (danger < 0.9f || tetherTime > 2.6f) { clinging = false; return false }
            return true
        }
        if (t != null && lifted && tetherTime < 0.6f && t.h > 0.12f && own < 4 && t.kind == Kind.SUN && !t.dense) {
            if (clung < 3 || ++hasty > clung / 2) { clinging = true; return true }
        }
        return thumb
    }

    private var tornStar: Star? = null

    private fun reach() = 1f + 0.35f * has(Power.REACH)

    private fun pickTarget(): Star? {
        val sp = hypot(vx, vy).coerceAtLeast(0.01f)
        var best: Star? = null; var bestCost = 1e9f
        val range = Tuning.LATCH_RANGE * (Tuning.viewWidth(mass) / 22f) * reach() * (if (tether == null && fear < 1f) 1.45f else 1f)          // about to crash: a thumb down must have something to hold on to
        for (s in stars) {
            if (s.dead) continue
            val dx = s.x - x; val dy = s.y - y
            val d = hypot(dx, dy)
            val g = d - s.r - radius
            if (g > range) continue
            if (s.host != null || !s.lit || s.shard || s.kind == Kind.COMET || s.kind == Kind.WELL) continue          // only ever in the way, or not there
            if (s.r < swallowSize() && s.kind != Kind.CINDER) { if (g > range * 0.5f) continue }
            val ahead = (dx * vx + dy * vy) / (d * sp + 1e-4f)
            var cost = (g + 1.5f) * (1.32f - 0.55f * ahead)
            if (s === target) cost *= 0.86f       // don't flicker between two equal stars
            if (s.kind == Kind.CINDER) cost *= 1.7f
            if (s.golden) cost *= 0.45f
            if (s === lastLeft && time - leftAt < 0.55f && s.kind != Kind.GIANT) cost *= 1.8f
            if (cost < bestCost) { bestCost = cost; best = s }
        }
        return best
    }

    private fun latch(s: Star) {
        tether = s
        tetherTime = 0f; late = 0f; warned = 0; danger = 9f; threat = null
        val c = (x - s.x) * (vy - s.vy) - (y - s.y) * (vx - s.vx)
        spin = if (c >= 0f) 1f else -1f
        // a star you can finish pulls you straight in; one you can't gives you a slow, readable dive
        diving = s.kind == Kind.GIANT
        if (!diving && s.kind != Kind.CINDER) { if (s.dense || (foresee(s) < 8f && threat === s)) diving = true; threat = null }
        events += Event(Ev.LATCH, x, y, spin, s)
    }

    /** How well a release was timed: 3 perfect, 2 great, 1 good, 0 just a release. */
    private fun grade(t: Float) = when { t <= Tuning.PERFECT * (if (has(Power.FOCUS) > 0) 1.5f else 1f) -> 3; t <= Tuning.GREAT -> 2; t <= Tuning.GOOD -> 1; else -> 0 }

    private fun release(burst: Boolean) {
        val s = tether ?: return
        var g = 0
        if (!burst && diving && s.kind != Kind.CINDER) {
            val t = if (late > 0f) 0f else foresee(s)
            if (threat == null || threat === s || late > 0f) g = grade(t)
        }
        // letting go before the ring is closed has to save you from what it closed for
        val o = threat
        if (!burst && o != null && o !== s && danger > 0f) { spared = o; sparedFor = time + 0.9f; if (o.beams) beamCool = max(beamCool, 0.55f) }
        tether = null
        spent = true
        lastLeft = s; leftAt = time
        s.passes++
        danger = 9f; threat = null
        if (s.fuse < 1f) s.fuse = 1f          // it was yours a moment ago, so it gives you a moment
        val fang = if (has(Power.FANG) > 0) 1.22f else 1f
        val boost = (if (burst) Tuning.BURST_BOOST else Tuning.FLING_BOOST) * fang * (1f + 0.05f * g)
        // let go cleans up the inward fall: you leave along the tangent, which is what your thumb expects
        val dx = x - s.x; val dy = y - s.y; val d = hypot(dx, dy).coerceAtLeast(0.01f)
        val ux = dx / d; val uy = dy / d
        val vr = (vx - s.vx) * ux + (vy - s.vy) * uy
        if (vr < 0f) { vx -= ux * vr; vy -= uy * vr }
        // off a giant you also need to climb out, or the edge of it catches you
        if (s.kind == Kind.GIANT) { vx += ux * 4f; vy += uy * 4f }
        var sp = hypot(vx, vy).coerceAtLeast(0.01f)
        val cap = Tuning.MAX_SPEED * fang
        vx = vx / sp * min(sp * boost, cap); vy = vy / sp * min(sp * boost, cap)
        if (s.kind != Kind.GIANT) { val ox = vx; val oy = vy; assist(s); if (ahead(s, 0.8f) < 0.8f) { val nx = vx; val ny = vy; vx = ox; vy = oy; if (ahead(s, 0.8f) < 0.8f) { vx = nx; vy = ny } } }          // luck never pushes you into anything
        sp = hypot(vx, vy)
        fanged = if (has(Power.FANG) > 0) 1.6f else 0f
        events += Event(Ev.RELEASE, x, y, sp, s, vx, vy)
        if (g > 0) timed(s, g)
    }

    /** Letting go at the last moment snaps a piece of the star off with you. The later, the bigger. */
    private fun timed(s: Star, g: Int) {
        safe = max(safe, 0.25f)
        if (g == 3) perfects++
        val points = when (g) { 3 -> 150.0; 2 -> 70.0; else -> 25.0 }
        gain(points * mult)
        if (chain > 0) chainLeft = max(chainLeft, chainTime())
        events += Event(Ev.TIMED, x, y, g.toFloat(), s, vx, vy); trail.thrown(0.10f * g)
        if (s.kind == Kind.GIANT) {
            val part = when (g) { 3 -> 1.0f; 2 -> 0.62f; else -> 0.34f }
            eat(s, min(s.h, part / s.layers), true)
        } else eat(s, min(s.h, when (g) { 3 -> 0.70f; 2 -> 0.42f; else -> 0.20f }), true)
        if (g == 3) { feed(1f + mass * 0.012f); fed = Tuning.feeds(depth) }
        if (s.kind == Kind.GIANT) s.healAt = time + 9f
        if (s.h <= 0.0005f && !s.dead) burst(s)
        if (g == 3 && has(Power.ECHO) > 0) stars.filter { !it.dead && it !== s && it.kind == Kind.SUN && !it.dense && it.lit && hypot(it.x - x, it.y - y) < 17f }.minByOrNull { hypot(it.x - x, it.y - y) }?.let { o ->
            eat(o, o.h, true); events += Event(Ev.ECHO, o.x, o.y, 0f, o); if (!o.dead) blasts += o
        }
    }

    private fun gain(points: Double) { score += points * worthNow }

    /** Takes matter off a star and feeds it to you. Breaks a giant's shells as they run out. */
    private fun eat(s: Star, bite: Float, snap: Boolean): Float {
        val before = s.layersLeft
        s.h = max(0f, s.h - bite)
        if (s.kind == Kind.GIANT && s.h * s.layers - (s.layersLeft - 1) < 0.02f && s.layersLeft == before) s.h = (s.layersLeft - 1).toFloat() / s.layers   // no sliver left over
        s.shrink()
        val food = bite * worth(s) * (1f + 0.25f * has(Power.MAW))
        feed(food)
        gain(food * 6.0 * mult)
        val k = (bite * 3.2f).coerceAtMost(0.25f)
        cr += (s.color.r - cr) * k; cg += (s.color.g - cg) * k; cb += (s.color.b - cb) * k
        if (s.kind == Kind.GIANT && s.layersLeft < before && s.h > 0.0005f) {
            gain(400.0 * mult)
            feed(5f)
            if (chain > 0) chainLeft = chainTime()
            events += Event(Ev.GIANT_LAYER, x, y, s.layersLeft.toFloat(), s, vx, vy)
            if (!snap && tether === s) {          // the shell bursts under you and throws you clear
                release(true)
                val d = hypot(x - s.x, y - s.y).coerceAtLeast(0.1f)
                vx += (x - s.x) / d * 11f; vy += (y - s.y) / d * 11f
                safe = max(safe, 0.6f)
            }
        }
        return food
    }

    /** A small nudge toward a star you were nearly aiming at. You feel lucky; you never see it. */
    private fun assist(from: Star) {
        val a = atan2(vy, vx)
        var best = 0f; var bestCost = 1e9f
        for (s in stars) {
            if (s === from || s.dead || s.shard || s.kind == Kind.CINDER || s.kind == Kind.COMET || s.kind == Kind.WELL || !s.lit) continue
            val dx = s.x - x; val dy = s.y - y
            val d = hypot(dx, dy)
            if (d > 34f || d < 4f) continue
            // aim beside the star, on the nearer side, never straight at it
            val off = (s.r + radius + 1.7f) / d
            val to = atan2(dy, dx)
            val e = wrap(to - a)
            val aim = if (e > 0f) e - off else e + off
            if (abs(e) < off) { if (abs(aim) > Tuning.AIM_ASSIST) continue }
            val cost = abs(aim) + d * 0.006f
            if (abs(aim) < Tuning.AIM_ASSIST * 1.6f && cost < bestCost) { bestCost = cost; best = aim }
        }
        if (bestCost > 1e8f) return
        val n = best.coerceIn(-Tuning.AIM_ASSIST, Tuning.AIM_ASSIST) * 0.85f
        val c = cos(n); val s = sin(n)
        val nx = vx * c - vy * s; vy = vx * s + vy * c; vx = nx
    }

    // ------------------------------------------------------------------ the swing, shared by the real step and the look ahead

    private val sw = FloatArray(4)      // position and velocity relative to the star

    /** One step of swinging in the star's own frame. [r] is its radius, [held] seconds since the grab. */
    private fun swingStep(p: FloatArray, r: Float, cinder: Boolean, dive: Boolean, pace: Float, held: Float, dt: Float) {
        val d = hypot(p[0], p[1]).coerceAtLeast(0.05f)
        val ux = p[0] / d; val uy = p[1] / d
        val tx = -uy * spin; val ty = ux * spin
        var vr = p[2] * ux + p[3] * uy
        var vt = p[2] * tx + p[3] * ty
        // half a step of turning is still in the velocity. Left alone it pushes you outward, and a dive on a small star would hang in the air
        vr -= vt * vt / d * 0.5f * (if (dive) dt else dt - Tuning.DT)
        val g = max(0.02f, d - r - radius)
        val near = (1f - g / (Tuning.RIP_RANGE * 1.6f)).coerceIn(0f, 1f)
        val wantT = min(Tuning.SWING_BASE + Tuning.SWING_CLOSE * near, Tuning.MAX_SPIN * d)
        var fall = when {
            cinder -> 2.4f * (g - 1.5f)                                        // a dead star holds you at arm's length
            dive -> (Tuning.DIVE_SPEED + 2.6f * max(0f, g - Tuning.DIVE_ZONE)) * pace
            else -> Tuning.SPIRAL * (d - r * 0.9f) + 0.4f
        }
        fall = min(fall, Tuning.SPIRAL_MAX)
        // however you grab, the surface stays at least a moment away
        if (held < Tuning.SETTLE) fall = min(fall, max(0f, g - 0.35f) / (Tuning.SETTLE - held + 0.12f))
        vt += (wantT - vt) * (1f - exp(-dt * 7f))
        val grip = 8f + 26f / (g + 0.6f)
        vr += (-fall - vr) * (1f - exp(-dt * grip))
        if (g < 0.5f && vr < -fall * 1.5f) vr = -fall * 1.5f
        // turning with the star, so the circle is exact at any speed
        val nvx = ux * vr + tx * vt; val nvy = uy * vr + ty * vt
        val turn = vt / d * spin * dt * 0.5f
        val c = cos(turn); val sn = sin(turn)
        p[2] = nvx * c - nvy * sn; p[3] = nvx * sn + nvy * c
    }

    private fun pace(s: Star, ahead: Float = 0f): Float {
        val sky = (1f + Tuning.PACE_DEPTH * min(depth, 8)) * (if (Twist.QUICK in galaxy.twists) 1.33f else 1f) * Heat.pace(level)
        return if (s.kind == Kind.GIANT) sky * (1f + 0.05f * (s.layers - s.layersLeft)) * s.haste(ahead) else sky
    }

    private fun swing(s: Star, dt: Float) {
        sw[0] = x - s.x; sw[1] = y - s.y; sw[2] = vx - s.vx; sw[3] = vy - s.vy
        swingStep(sw, s.r, s.kind == Kind.CINDER, diving, pace(s), tetherTime, dt)
        vx = sw[2] + s.vx; vy = sw[3] + s.vy
    }

    private val fo = FloatArray(4)
    private val near = ArrayList<Star>()

    /** Plays the hold forward and answers when you would touch something, or 9 when the star gives out first. Sets [threat]. */
    private fun foresee(s: Star): Float {
        val dead = s.kind == Kind.CINDER          // it holds you at arm's length, and only for so long
        fo[0] = x - s.x; fo[1] = y - s.y; fo[2] = vx - s.vx; fo[3] = vy - s.vy
        val dt = 1f / 60f
        var h = s.h; var r = s.r; val birth = s.birth(); var t = 0f; val fade = if (s.ghost) Tuning.GHOST_LIT - s.ghostClock else 99f
        val floor = if (s.kind == Kind.GIANT) (s.layersLeft - 1f) / s.layers + 0.02f / s.layers else 0f
        // whatever else is close enough to be in the way
        near.clear()
        val reach = hypot(fo[0], fo[1]) + radius + 2.5f; val small = swallowSize()
        for (i in stars.indices) { val o = stars[i]; if (o !== s && !o.dead && o.lit && o.kind != Kind.GIANT && (o.r >= small || o.kind == Kind.WELL || o.beams) && hypot(o.x - s.x, o.y - s.y) - o.r < reach + o.orbit + (if (o.beams) Tuning.BEAM_LENGTH else 0f) + (if (o.host != null) 14f else if (o.drifts) (abs(o.vx) + abs(o.vy)) * 1.8f else 0f)) near += o }
        while (t < 2.6f) {
            swingStep(fo, r, dead, diving, pace(s, t), tetherTime + t, dt)
            fo[0] += fo[2] * dt; fo[1] += fo[3] * dt
            t += dt
            if (t > fade) { threat = null; return 9f }
            var g = hypot(fo[0], fo[1]) - r - radius
            if (s.plates && g < Tuning.PLATE) g -= s.height(atan2(fo[1], fo[0]), t)
            h -= (if (dead) 0.55f else ripRate(s, g, hypot(fo[2], fo[3]))) * dt
            if (h <= floor + 0.0005f) { threat = null; return 9f }
            if (!dead) r = s.r0 * (0.40f + 0.60f * h.coerceIn(0f, 1f).pow(0.8f)) * birth
            if (g < 0f) {
                if (diving || tether !== s || tetherTime == 0f) { threat = s; return t }
                val d = hypot(fo[0], fo[1]).coerceAtLeast(0.01f); fo[0] -= fo[0] / d * g; fo[1] -= fo[1] / d * g      // it began as safe, so it stays safe
            }
            if (s.beams && t > beamCool && burns(s, fo[0], fo[1], t)) { threat = s; return max(0f, t - Tuning.SIDE) }
            for (i in near.indices) {
                val o = near[i]
                if (o.beams && t > beamCool && burns(o, fo[0] + s.x + s.vx * t - o.x - o.vx * t, fo[1] + s.y + s.vy * t - o.y - o.vy * t, t)) { threat = o; return max(0f, t - Tuning.SIDE) }
                val ox: Float; val oy: Float
                val ph = o.phase + o.turn * t
                if (o.host === s) { ox = cos(ph) * o.orbit; oy = sin(ph) * o.orbit }
                else if (o.twin === s) { ox = cos(ph) * o.orbit * 2f; oy = sin(ph) * o.orbit * 2f }
                else if (o.orbit > 0f) { val hx = o.host?.vx ?: 0f; val hy = o.host?.vy ?: 0f; ox = o.cx + cos(ph) * o.orbit - s.x + (hx - s.vx) * t; oy = o.cy + sin(ph) * o.orbit - s.y + (hy - s.vy) * t }
                else { val go = max(0f, t - o.delay); ox = o.x - s.x + o.vx * go - s.vx * t; oy = o.y - s.y + o.vy * go - s.vy * t }
                if (o.r >= small && hypot(fo[0] - ox, fo[1] - oy) < o.r + radius) { threat = o; return max(0f, t - Tuning.SIDE) }
            }
        }
        threat = null
        return 9f
    }

    private var hitBy: Star? = null
    /** Does the beam of [o] touch the place [px], [py] (seen from its star) [t] seconds from now? */
    private fun burns(o: Star, px: Float, py: Float, t: Float): Boolean {
        val len = o.r + Tuning.BEAM_LENGTH * (if (o.kind == Kind.GIANT) 1.15f else 1f); if (px * px + py * py > len * len || o.age + t < 1f) return false
        var c = o.beamClock + t; while (c >= o.beamPeriod) c -= o.beamPeriod
        if (c <= o.beamPeriod * Tuning.BEAM_FIRE) return false
        val dark = max(0f, min(t, o.beamPeriod * Tuning.BEAM_FIRE - o.beamClock)); val a = o.beamAngle + o.turn * (dark + (t - dark) * 0.35f)
        val bx = cos(a); val by = sin(a)
        return abs(px * bx + py * by) in o.r..len && abs(-px * by + py * bx) <= Tuning.BEAM_HALF + radius * 0.55f + 0.05f
    }
    /** Plays free flight forward from here and answers when you would touch something that hurts, or 9. Sets [hitBy]. [but] is the star you are leaving. */
    private fun ahead(but: Star?, secs: Float): Float {
        hitBy = null
        var qx = x; var qy = y; var ux = vx; var uy = vy; val dt = 1f / 50f; var t = 0f; val small = swallowSize()
        near.clear()
        val cruise = Tuning.CRUISE * (Tuning.viewWidth(mass) / 22f).pow(0.8f) * (if (has(Power.FANG) > 0) 1.12f else 1f)
        val wa = current; val wx = if (wa != null) cos(wa) * 9f else 0f; val wy = if (wa != null) sin(wa) * 9f else 0f
        val far = max(hypot(vx, vy), cruise) * secs + 5f; val keep = exp(-dt * Tuning.FLING_KEEP)
        for (i in stars.indices) { val o = stars[i]; if (o.dead || !o.lit || o.shard) continue; val dx = o.x - x; val dy = o.y - y
            val r = far + o.r + o.orbit * 2f + (if (o.beams) Tuning.BEAM_LENGTH * 1.15f else if (o.host == null && o.kind != Kind.COMET) 9f else 0f) + (abs(o.vx) + abs(o.vy)) * (if (o.orbit > 0f) 0f else secs); if (dx * dx + dy * dy < r * r) near += o }
        while (t < secs) {
            t += dt
            for (i in near.indices) {
                val o = near[i]
                val ox: Float; val oy: Float
                if (o.orbit > 0f) { val ph = o.phase + o.turn * t; ox = o.cx + cos(ph) * o.orbit + (o.host?.vx ?: 0f) * t; oy = o.cy + sin(ph) * o.orbit + (o.host?.vy ?: 0f) * t } else { val go = max(0f, t - o.delay); ox = o.x + o.vx * go; oy = o.y + o.vy * go }
                val dx = ox - qx; val dy = oy - qy; val d2 = dx * dx + dy * dy
                if (!o.beams && d2 > 270f) continue
                val d = sqrt(d2).coerceAtLeast(0.01f)
                if (o.beams && t > beamCool && burns(o, -dx, -dy, t)) { hitBy = o; return t }
                if (d < 16.2f && o.host == null && o.kind != Kind.COMET) {
                    if (o.kind == Kind.WELL) { if (d < Tuning.WELL_REACH) { val k = 1f - d / Tuning.WELL_REACH; val a = Tuning.WELL_PULL * k * (0.35f + k) * (o.r / 1.2f); ux += dx / d * a * dt; uy += dy / d * a * dt } }
                    else { val r = min(o.r, 4.5f); val a = Tuning.PULL * r * r / (d * d + r * r) * (1f - d / 16.2f); ux += dx / d * a * dt; uy += dy / d * a * dt }
                }
                if (d < o.r + radius + 0.12f && o.kind != Kind.GIANT && o !== but && (o.r >= small || o.host != null || o.kind == Kind.WELL || (o.kind == Kind.CINDER && !blackHole))) { hitBy = o; return t }
            }
            if (wa != null) { ux += wx * dt; uy += wy * dt }
            val sp = sqrt(ux * ux + uy * uy).coerceAtLeast(0.01f); val n = cruise + (sp - cruise) * keep; ux *= n / sp; uy *= n / sp
            qx += ux * dt; qy += uy * dt
        }
        return 9f
    }

    /** What letting go this very moment would do. */
    private fun fling(s: Star) {
        val ox = vx; val oy = vy; val dx = x - s.x; val dy = y - s.y; val d = hypot(dx, dy).coerceAtLeast(0.01f)
        val vr = (vx - s.vx) * dx / d + (vy - s.vy) * dy / d; if (vr < 0f) { vx -= dx / d * vr; vy -= dy / d * vr }
        val sp = hypot(vx, vy).coerceAtLeast(0.01f); val fang = if (has(Power.FANG) > 0) 1.22f else 1f; val to = min(sp * Tuning.FLING_BOOST * fang, Tuning.MAX_SPEED * fang); vx *= to / sp; vy *= to / sp
        badFling = ahead(s, Tuning.FORESIGHT * 0.7f) < 9f; flingFoe = hitBy
        vx = ox; vy = oy
    }

    /** Counts how long everything has been on your screen, and makes what you had no time to see slip out of your way. */
    private fun watch(dt: Float) {
        val t = tether; val hw = Tuning.viewWidth(mass) * 0.5f
        val cx = if (t != null) x + (t.x - x) * 0.55f else x + vx * 0.30f; val cy = if (t != null) y + (t.y - y) * 0.55f else y + vy * 0.30f
        for (i in stars.indices) { val o = stars[i]; if (abs(o.x - cx) < hw + o.r * 0.3f && abs(o.y - cy) < hw * 2f + o.r * 0.3f) o.shown += dt else o.shown = 0f }
    }

    private fun tell(o: Star?) { if (o == null) return; if (time - o.toldAt > 0.25f) o.told = 0f; if (o.toldAt < time) { o.told += min(Tuning.DT, time - o.toldAt); o.toldAt = time } }

    /** Something you had no time to see, or no warning of. It must never cost you anything. */
    private fun sudden(o: Star) = !training && o.kind != Kind.GIANT && !o.beams && o !== tether && (o === spared && time < sparedFor || o.shown < Tuning.UNSEEN || (o.host != null || o.twin != null) && o.told < Tuning.UNTOLD)

    /**
     * Keeps out of your way what you would have no time to see. Only while it is out of sight: a star on your screen never jumps.
     * What is on the screen already stays where it is. In free flight your own path bends a little, and if that is not enough, the crash is free.
     */
    private fun slip(dt: Float) {
        tell(if (tether != null) threat else foe); if (badFling) tell(flingFoe)
        val t = tether; val o = (if (t != null) threat else foe) ?: return; val left = if (t != null) danger + (if (o !== t) Tuning.SIDE else 0f) else fear
        if (o === t || training || left > 8f || o.kind == Kind.COMET || o.kind == Kind.GIANT || o.beams || o.dead) return
        val saved = o === spared && time < sparedFor && t == null
        if (!saved && o.shown + left > Tuning.NOTICE && ((o.host == null && o.twin == null) || o.told + left > Tuning.TOLD)) return
        val sp = hypot(vx, vy).coerceAtLeast(0.01f); val side = ((o.x - x) * -vy + (o.y - y) * vx) / sp; val way = if (side >= 0f) 1f else -1f
        if (o.host == null && o.twin == null && !inSight(o.x, o.y, o.r + 1f)) {
            val by = o.r + radius + 1.2f
            for (k in 0..3) { val m = (if (k % 2 == 0) way else -way) * by * (if (k < 2) 1f else 1.8f) + (if (k % 2 == 0) 0f else side); val nx = o.x - vy / sp * m; val ny = o.y + vx / sp * m
                if (inSight(nx, ny, o.r + 1f)) continue
                var room = true; for (q in stars) if (q !== o && !q.dead && hypot(q.x - nx, q.y - ny) < q.r0 + q.orbit * 2f + o.r0 + 2f) { room = false; break }
                if (room) { o.x = nx; o.y = ny; if (t != null) { threat = null; danger = 9f } else { foe = null; fear = 9f }; return } }
        }
        if (t != null || o.host != null) return
        val turn = (2f * (o.r + radius + 0.5f - abs(side)) / max(0.04f, left * left) / sp).coerceIn(0f, Tuning.BEND) * -way * dt
        val c = cos(turn); val q = sin(turn); val ux = vx * c - vy * q; vy = vx * q + vy * c; vx = ux
    }

    /** Keeps [danger], the red rings and the warnings up to date. */
    private fun look() {
        val t = tether
        if (tick % 6 == 0) watch(Tuning.DT * 6f)
        if (t != null) { fear = 9f; foe = null; if (tick % 6 == 0) { if (t.kind == Kind.GIANT) { badFling = false; flingFoe = null } else fling(t) } }
        else {
            badFling = false; flingFoe = null
            if (tick % 4 == 0) { val was = fear; fear = if (safe > 0.5f) 9f else ahead(if (time - leftAt < 0.1f) lastLeft else null, Tuning.FORESIGHT); foe = hitBy
                if (fear < 8f && was > 8f) events += Event(Ev.AHEAD, foe!!.x, foe!!.y, fear, foe) }
            else if (fear < 8f) fear = max(0f, fear - Tuning.DT)
        }
        slip(Tuning.DT)
        if (t != null) {
            if (tick % 2 == 0 || danger < 0.3f) {
                danger = if (safe > 0.3f) 9f else foresee(t)
                t.heavy = danger < 8f && threat === t
            } else if (danger < 8f) danger -= Tuning.DT
            val stage = when { danger <= now -> 3; danger <= Tuning.GOOD -> 2; danger <= Tuning.WARN -> 1; else -> 0 }
            if (stage > warned) { warned = stage; events += Event(Ev.WARN, x, y, stage.toFloat(), threat, vx, vy) }
        } else {
            danger = 9f; threat = null
            val g = target
            if (g != null && tick % 6 == 0) {
                if (g.kind == Kind.GIANT) g.heavy = true
                else if (g.kind == Kind.CINDER || !g.lit) g.heavy = false
                else {
                    val hold = tetherTime; val dv = diving; val sp = spin
                    tetherTime = 0f; diving = false
                    spin = if ((x - g.x) * (vy - g.vy) - (y - g.y) * (vx - g.vx) >= 0f) 1f else -1f
                    g.heavy = foresee(g) < 8f && threat === g
                    if (g.heavy) { diving = true; g.heavy = foresee(g) < 8f && threat === g }
                    threat = null; tetherTime = hold; diving = dv; spin = sp
                }
            }
        }
    }

    private fun fly(dt: Float) {
        for (i in stars.indices) {
            val s = stars[i]
            val dx = s.x - x; val dy = s.y - y
            val d2 = dx * dx + dy * dy
            if (d2 > 260f || s.host != null || s.shard || s.kind == Kind.COMET || !s.lit) continue
            val d = sqrt(d2)
            if (s.kind == Kind.WELL) {
                if (d < Tuning.WELL_REACH) { val k = 1f - d / Tuning.WELL_REACH; val a = Tuning.WELL_PULL * k * (0.35f + k) * (s.r / 1.2f); vx += dx / d * a * dt; vy += dy / d * a * dt }
                continue
            }
            val r = min(s.r, 4.5f)               // a giant bends you, it doesn't drag you in
            val a = Tuning.PULL * r * r / (d2 + r * r) * (1f - d / 16.2f)
            vx += dx / d * a * dt; vy += dy / d * a * dt
            // nobody flies into a giant by accident: its wind carries you round. Only holding on too long gets you hurt
            if (s.kind == Kind.GIANT) {
                val g = d - s.r - radius
                if (g < 3.2f) { val vr = ((vx - s.vx) * dx + (vy - s.vy) * dy) / d; if (vr > 0f) { val k = (1f - exp(-dt * 26f * (1f - g / 3.2f))) * vr; vx -= dx / d * k; vy -= dy / d * k } }
            }
        }
        current?.let { vx += cos(it) * 9f * dt; vy += sin(it) * 9f * dt }
        val sp = hypot(vx, vy).coerceAtLeast(0.01f)
        val cruise = Tuning.CRUISE * (Tuning.viewWidth(mass) / 22f).pow(0.8f) * (if (has(Power.FANG) > 0) 1.12f else 1f)
        val n = sp + (cruise - sp) * (1f - exp(-dt * Tuning.FLING_KEEP))
        vx *= n / sp; vy *= n / sp
    }

    fun swallowSize() = radius * 1.12f * (1f + 0.45f * has(Power.MAW))

    private fun ripRange(s: Star) = Tuning.RIP_RANGE * (if (s.kind == Kind.GIANT) 1.45f else 1f) * (1f + 0.12f * radius) * (1f + 0.35f * has(Power.REACH))

    /** Share of the star torn off per second at this gap and speed. */
    private fun ripRate(s: Star, g: Float, speed: Float): Float {
        val close = (1f - g / ripRange(s)).coerceIn(0f, 1f)
        if (close <= 0f) return 0f
        if (s.kind == Kind.GIANT) return 0.36f * close.pow(1.15f) / s.layers * (if (has(Power.BANE) > 0) 2f else 1f)         // a whole dive wears a shell down by about a third
        if (s.dense) return 0.30f * close.pow(1.15f)
        val fast = (speed / 20f).coerceIn(0.35f, 1.7f)
        val power = (mass / 10f).pow(0.42f)
        val hard = (s.r0 / 2f).pow(1.55f) * (if (s.kind == Kind.PULSAR) 1.5f else 1f)
        val free = if (tether !== s && fanged > 0f) 7f else 1f
        return Tuning.RIP_RATE * close.pow(1.15f) * fast * power / hard * free
    }

    private fun touchStars(dt: Float) {
        tornStar = null
        var bestRip = 0f
        for (i in stars.indices) {
            val s = stars[i]
            if (s.dead) continue
            val dx = x - s.x; val dy = y - s.y
            val d = hypot(dx, dy)
            if (s.eaten > 0f) continue
            if (!s.lit) { if (d < s.r * 0.8f && time - grazedAt > 0.5f) { grazedAt = time; events += Event(Ev.GRAZE, x, y, 2f, s, dx / max(d, 0.01f), dy / max(d, 0.01f)) }; continue }          // a ghost that has faded: you fly right through
            var g = d - s.r - radius
            var plate = false
            if (s.plates && g < Tuning.PLATE) { val up = s.height(atan2(dy, dx), 0f); if (up > 0.3f) plate = true; g -= up }
            if (s.shard) { if (g < 0f) spark(s) else { val far = 6.5f * Tuning.viewWidth(mass) / 22f; if (g < far) { val k = 1f - exp(-dt * 9f * (1f - g / far)); s.vx += (vx + dx / d * 16f - s.vx) * k; s.vy += (vy + dy / d * 16f - s.vy) * k } }; continue }
            if (g < gap) gap = g
            if (s.kind == Kind.COMET || s.kind == Kind.WELL) { if (menace(s, d, g, dx, dy)) return; continue }
            if (g > 9f) continue
            if (s.kind != Kind.CINDER) {
                val rate = ripRate(s, g, hypot(vx - s.vx, vy - s.vy))
                if (rate > 0f && !(s.kind == Kind.GIANT && safe > 0f)) {
                    val close = (1f - g / ripRange(s)).coerceIn(0f, 1f)
                    eat(s, min(s.h, rate * dt), false)
                    if (close > bestRip) { bestRip = close; tornStar = s; s.tearAngle = atan2(dy, dx) }
                    if (s.h <= 0.0005f) { burst(s); continue }
                }
            }
            if (g < 0f) {
                if (s.r < swallowSize() && s.host == null && (s.kind != Kind.CINDER || blackHole)) {
                    val left = s.h * worth(s) * 1.1f * (1f + 0.25f * has(Power.MAW))
                    feed(left)
                    s.h = 0f
                    events += Event(Ev.SWALLOW, s.x, s.y, s.r, s, vx, vy)
                    burst(s)
                } else if (s === tether && !diving) {
                    // a star with a white ring was promised to break, so it never hurts, however close it gets
                    x -= dx / d * g; y -= dy / d * g
                } else if (s === tether && held && safe <= 0f && late < Tuning.GRACE) {
                    // a hair too late still counts as in time
                    late += dt
                    x -= dx / d * g; y -= dy / d * g
                } else if (safe <= 0f && !(s.kind == Kind.GIANT && s !== tether)) {      // a giant only hurts the one who holds on
                    hit(s, dx / d, dy / d, plate)
                    if (dead) return
                } else {
                    // a giant that rolls over the star you hold: the star goes, or you would be stuck between them
                    if (s.kind == Kind.GIANT && tether != null && tether !== s) { pressed += dt; if (pressed > 0.35f) { pressed = 0f; swept = tether } }
                    // still safe from the last hit, or a giant you don't hold: slide around the surface, and say that it cost nothing
                    graze(s, dx / d, dy / d)
                    x -= dx / d * g; y -= dy / d * g
                    val vr = ((vx - s.vx) * dx + (vy - s.vy) * dy) / d
                    if (vr < 0f) { vx -= dx / d * vr * 1.6f; vy -= dy / d * vr * 1.6f }
                }
            }
        }
        ripping = bestRip
        grow()
    }

    private var grazedAt = -9f
    /** You just touched something, and it cost you nothing. */
    val brushed get() = grazedAt > 0f && time - grazedAt < 1.6f
    /** A touch that takes nothing. It still has to be seen, or nobody knows why it was free. */
    private fun graze(s: Star, nx: Float, ny: Float) {
        val new = time - grazedAt > 0.5f; grazedAt = time
        if (new) events += Event(Ev.GRAZE, x - nx * radius, y - ny * radius, if (s.kind == Kind.GIANT && safe <= 0f) 1f else 0f, s, nx, ny)
    }

    /** Comets and rogue holes: nothing to rip, everything to avoid, and a bonus for cutting it close. Returns true when the run ended. */
    private fun menace(s: Star, d: Float, g: Float, dx: Float, dy: Float): Boolean {
        if (g < 2.4f) s.brushed = min(s.brushed, g)
        else if (g > 3.4f && s.brushed < 90f) {
            if (safe <= 0f && s.brushed > 0f) { gain(120.0 * mult); events += Event(Ev.NERVE, x, y, 120f * mult, s, vx, vy); if (chain > 0) chainLeft = max(chainLeft, 1.6f) }
            s.brushed = 99f
        }
        if (g < 0f && safe > 0f) graze(s, dx / d, dy / d)
        if (g >= 0f || safe > 0f) return false
        s.brushed = -1f
        if (s.kind == Kind.COMET) {
            s.dead = true
            if (s.r < swallowSize()) { feed(4f + 0.05f * mass); gain(150.0 * mult); events += Event(Ev.SWALLOW, s.x, s.y, s.r, s, vx, vy); return false }
            val lost = mass * (1f - Tuning.COMET_KEEP) * harm * (if (has(Power.COLD) > 0) 0.5f else 1f)
            mass -= lost; cause = Cause.COMET; by = s; byHunter = null; safe = 0.9f
            events += Event(Ev.COMET, x, y, lost, s, s.vx, s.vy)
            if (mass < Tuning.HIT_KILL_MASS * 0.7f) { if (training) mass = Tuning.START_MASS else { die(); return true } }
            return false
        }
        hit(s, dx / d, dy / d, false)
        return dead
    }

    private fun grow() {
        radius = Tuning.playerRadius(mass)
        peakMass = max(peakMass, mass)
        if (!blackHole && mass >= Tuning.BLACK_HOLE_MASS) { blackHole = true; events += Event(Ev.EVOLVE, x, y, mass, null) }
        else if (blackHole && mass < Tuning.BLACK_HOLE_LOST) { blackHole = false; events += Event(Ev.DEVOLVE, x, y, mass, null) }
    }

    /** Second wind: stars that still feed you double. It comes once in a galaxy, when hits have left you small. */
    var wind = 0; private set
    private var windIn = -1
    private fun fallen() {
        if (training || dead || wind > 0 || windIn == depth || peakMass < 50f || mass > 0.36f * peakMass) return
        windIn = depth; wind = 3; events += Event(Ev.WIND, x, y, 3f, null)
    }
    private fun feed(m: Float) { mass += m * (if (training) 1f else Heat.food(level)) }

    /** How much mass a whole star holds. */
    fun worth(s: Star) = when (s.kind) {
        Kind.GIANT -> 34f
        Kind.CINDER -> 1f
        Kind.PULSAR -> 9f + 0.06f * mass
        else -> 1.45f * s.r0.pow(1.45f) * (if (s.dense) 1.5f else 1f)
    }

    fun chainTime() = max(Tuning.CHAIN_TIME_MIN, Tuning.CHAIN_TIME - 0.12f * chain) * (if (has(Power.LINKS) > 0) 1.6f else 1f)

    private fun burst(s: Star) {
        if (s.dead) return
        s.dead = true
        calm = false
        pack.blast(s.x, s.y, s.r0 * 0.9f + Pack.BLAST); trail.thrown(0.46f)
        chain++
        bestChain = max(bestChain, chain)
        chainLeft = chainTime()
        val oneGo = s.passes == 0 && s === tether
        if (s === tether && !clinging) own++
        gain((30.0 + s.r0 * 25.0) * chain * (if (oneGo) 1.5 else 1.0) * (if (s.kind == Kind.PULSAR) 3.0 else if (s.dense) 2.0 else 1.0))
        splashes += Splash(s.x, s.y, s.r0, s.color, path.size)
        if (s === tether) release(true)
        events += Event(Ev.BURST, s.x, s.y, s.r0, s, vx, vy, chain)      // a crash in the same step sets the chain back to 0
        if (wind > 0 && !s.shard && s.kind != Kind.CINDER && s.kind != Kind.GIANT) { wind--; val was = mass; feed(worth(s)); events += Event(Ev.WIND_STAR, s.x, s.y, mass - was, s, n = wind) }
        s.twin?.let { t -> twinBurst = t; twinAt = time; free(t) }
        if (twinBurst === s && time - twinAt < 3f) { gain(300.0 * chain); feed(4f); twinBurst = null; events += Event(Ev.TWINS, s.x, s.y, 300f * chain, s, n = chain) }
        val blast = has(Power.BLAST)
        if (blast > 0) for (o in stars) if (!o.dead && o !== s && o.kind != Kind.CINDER) {
            val g = hypot(o.x - s.x, o.y - s.y) - o.r
            if (g < 11f + 3f * blast) { val was = o.h; eat(o, min(o.h, if (o.kind == Kind.GIANT) 0.10f * blast / o.layers else 0.32f * blast), true); if (o.h <= 0.0005f && was > 0f) blasts += o }
        }
        if (s.kind == Kind.GIANT && !training) { warping = s; return }
        if (s.kind == Kind.GIANT) { giant = null; giantsKilled++; safe = 2f }
        ripped++; rippedTotal++
        if (s.golden) golden(s)
    }

    /** A golden star holds a power, right now and without asking. */
    private fun golden(s: Star) {
        val can = Power.values().filter { it in setup.pool && has(it) < it.most }
        gain(1500.0); feed(6f)
        val p = if (can.isEmpty()) null else can[luck.nextInt(can.size)]
        if (p != null) { powers += p; if (p == Power.SHELL) shellIn = 0f }
        events += Event(Ev.GOLD, s.x, s.y, p?.ordinal?.toFloat() ?: -1f, s)
    }

    private fun spark(s: Star) {
        s.dead = true; feed(0.7f + 0.008f * mass); gain(35.0 * mult)
        if (chain > 0) chainLeft = chainTime()
        cr += (s.color.r - cr) * 0.05f; cg += (s.color.g - cg) * 0.05f; cb += (s.color.b - cb) * 0.05f
        events += Event(Ev.SPARK, s.x, s.y, 0f, s, vx, vy)
    }

    // ------------------------------------------------------------------ danger

    /** The level climbs with every second of flight. Each new one is said out loud, once. */
    private fun climb(dt: Float) {
        if (training || (calm && depth == 0)) return
        heat += dt / Heat.SECONDS * (if (giant != null) Heat.IN_FIGHT else 1f) * (if (setup.hard) 1.2f else 1f)
        if (level <= peakLevel) return
        peakLevel = level
        if (level >= Step.DRIFT.level) for (o in stars) drift(o, rnd)
        events += Event(Ev.DANGER, x, y, level.toFloat(), null)
    }

    /** Sets a star moving. Pairs and moons already do, and what you hold stays put. */
    private fun drift(o: Star, rnd: Random) {
        if (o.kind != Kind.SUN || o.drifts || o.twin != null || o.host != null || o === tether || stars.any { it.host === o }) return
        val a = rnd.nextFloat() * 6.28f; val v = Heat.drift(level) * (0.6f + 0.6f * rnd.nextFloat())
        o.vx = cos(a) * v; o.vy = sin(a) * v; o.drifts = true
    }

    private val burnt = ArrayList<Star>()
    /** A star nobody ripped in time. Whoever is still close pays for it, a hunter too. */
    private fun nova(s: Star) {
        if (s.dead) return
        s.dead = true; s.twin?.let { free(it) }
        events += Event(Ev.NOVA, s.x, s.y, s.nova, s)
        if (s.golden) return
        pack.blast(s.x, s.y, s.nova)
        val off = hypot(s.x - x, s.y - y); if (off - radius > s.nova) return
        if (safe > 0f) { graze(s, (x - s.x) / max(off, 0.01f), (y - s.y) / max(off, 0.01f)); return }
        by = s; byHunter = null
        val lost = mass * (1f - Heat.NOVA_KEEP) * harm * (if (has(Power.COLD) > 0) 0.5f else 1f) * (1f - 0.3f * min(1, has(Power.CORE)))
        wound(lost, Cause.NOVA, x - s.x, y - s.y)
    }

    /** A hunter got you. */
    fun bitten(h: Hunter) {
        val lost = mass * (1f - Heat.BITE_KEEP) * harm * (1f - 0.3f * min(1, has(Power.CORE)))
        by = null; byHunter = h
        if (!(has(Power.SHELL) > 0 && shellIn <= 0f)) events += Event(Ev.BITE, x, y, if (training) 0f else lost, null, h.vx, h.vy)
        wound(lost, Cause.HUNTER, h.vx, h.vy)
    }

    /** The serpent caught up with you. */
    fun eaten(b: Serpent, nx: Float, ny: Float) {
        val lost = mass * (1f - Heat.BITE_KEEP) * harm * (1f - 0.3f * min(1, has(Power.CORE)))
        by = null; byHunter = null
        if (!(has(Power.SHELL) > 0 && shellIn <= 0f)) events += Event(Ev.BITE, x, y, if (training) 0f else lost, null, nx * 60f, ny * 60f, 1)
        wound(lost, Cause.SERPENT, nx, ny)
    }
    /** You cut the serpent: what falls off is food. */
    fun cut(px: Float, py: Float, lost: Int, left: Int) {
        gain(120.0 * mult * lost); feed((0.8f + 0.010f * mass) * lost); if (chain > 0) chainLeft = max(chainLeft, chainTime())
        events += Event(Ev.SERPENT_CUT, px, py, lost.toFloat(), null, vx, vy, left)
    }
    fun serpentDown(px: Float, py: Float) { gain(250.0 * mult); feed(1f + 0.010f * mass); events += Event(Ev.SERPENT_DOWN, px, py, 0f, null, vx, vy) }
    /** It gave up. */
    fun shaken(px: Float, py: Float) { gain(100.0 * mult); events += Event(Ev.SERPENT_LOST, px, py, (100.0 * mult * worthNow).toFloat(), null) }

    /** Loses matter without a crash: you keep your star if you hold one. */
    private fun wound(lost: Float, why: Cause, nx: Float, ny: Float) {
        cause = why
        if (has(Power.SHELL) > 0 && shellIn <= 0f) { shellIn = 25f; safe = 1f; events += Event(Ev.SHELL, x, y, 0f, null); return }
        if (training) { safe = 1f; return }
        val before = mass
        mass -= lost; safe = 1.0f; hitsTaken++; if (why == Cause.HUNTER || why == Cause.SERPENT) chain = 0 else events += Event(Ev.SCORCH, x, y, lost, by, nx, ny)
        val d = hypot(nx, ny).coerceAtLeast(0.01f); if (tether == null) { vx += nx / d * 7f; vy += ny / d * 7f }
        if (mass < Tuning.HIT_KILL_MASS) {
            if (has(Power.SPARE) > 0) { powers.remove(Power.SPARE); mass = max(before, 30f); events += Event(Ev.SAVED, x, y, 0f, null) } else die()
        }
        fallen()
    }

    /** Its jaws closed on nothing. */
    fun dodged(h: Hunter) { gain(150.0 * mult); if (chain > 0) chainLeft = max(chainLeft, 1.8f); events += Event(Ev.DODGE, x, y, (150.0 * mult * worthNow).toFloat(), null, vx, vy) }

    fun hunterDown(h: Hunter, how: Int) {
        gain(150.0 * mult * h.most); feed(5f + 0.05f * mass); if (chain > 0) chainLeft = chainTime()
        events += Event(Ev.HUNTER_DOWN, h.x, h.y, how.toFloat(), null, h.vx, h.vy)
    }

    /** Through the wormhole: a new place, five stars closer to the giant, and nothing on your heels. */
    fun jump() {
        gain(1500.0 * mult); ripped = min(galaxy.quota, ripped + 5); if (chain > 0) chainLeft = chainTime() + 2f
        pack.clear(); trail.clear(); heat = max(coldest, heat - Heat.RELIEF)
        for (o in stars) if (o.kind != Kind.GIANT) o.dead = true
        stars.removeAll { it.dead }; tether = null; populate(9f); safe = 2f
        events += Event(Ev.JUMP, x, y, 5f, null)
    }

    /** The answer to the finale: fly on, or land here with the whole journey behind you. */
    fun flyOn(on: Boolean) {
        if (!finale) return
        tap?.invoke(if (on) 49 else 48); finale = false
        if (on) give() else { retired = true; cause = Cause.NONE; dead = true; tether = null; path += PathPoint(x, y, hypot(vx, vy), mass, cr, cg, cb); events += Event(Ev.DEATH, x, y, 2f, null, vx, vy) }
    }

    /** Dead stars hold you for one swing, then fall apart. Nobody gets to park on one. */
    private fun crumble(s: Star, dt: Float) {
        s.h -= dt * 0.55f
        if (s.h > 0f) return
        s.dead = true
        release(false)
        events += Event(Ev.CRUMBLE, s.x, s.y, s.r0, s, vx, vy)
    }

    private fun warp(s: Star) {
        gain(2500.0 * (depth + 1)); fight = time - woke
        if (wild) wildsBeaten++
        giantsKilled++
        if (s.brushed == hitsTaken.toFloat()) cleanGiants++
        depth++
        heat = max(coldest, heat - Heat.RELIEF); pack.clear(); trail.clear(); rare.stop()
        if (!finished && setup.first == null && depth >= Galaxies.all.size && startDepth < Galaxies.all.size) { finished = true; finaleNext = true }
        gates += path.size
        gifts = if (wild) 2 else 1; giftsAll = gifts; fork = true
        wild = false; bonus = 1.0
        galaxy = Galaxies.at(depth, setup.seed).with(more = setup.twists)
        cometIn = 4f; visited.clear()
        ripped = 0
        giant = null
        rippedTotal++
        safe = 3.2f
        mass = mass.coerceIn(26f, 62f)
        for (o in stars) if (o !== s && hypot(o.x - x, o.y - y) < 90f) o.dead = true
        events += Event(Ev.WARP, s.x, s.y, depth.toFloat(), s)
        offerIn = 1.1f
        populate(12f)
    }

    // ------------------------------------------------------------------ powers

    private fun pickOffer(): List<Power> {
        val can = Power.values().filter { it in setup.pool && has(it) < it.most }.toMutableList()
        val out = ArrayList<Power>()
        while (out.size < 3 && can.isNotEmpty()) out += can.removeAt(luck.nextInt(can.size))
        return out
    }

    /** The next gift, then the ways on. Once you own everything there is only the way. */
    private fun give() {
        if (finaleNext) { finaleNext = false; finale = true; events += Event(Ev.FINISH, x, y, 0f, null); return }
        val o = if (gifts > 0) pickOffer() else emptyList()
        if (o.isNotEmpty()) { gifts--; offer = o; events += Event(Ev.OFFER, x, y, 0f, null) }
        else { gifts = 0; if (fork) { fork = false; routes = ways(); events += Event(Ev.WAYS, x, y, 0f, null) } }
    }

    private var finaleNext = false

    fun choose(i: Int) {
        val o = offer ?: return
        tap?.invoke(16 + i.coerceIn(0, 15)); val p = o[i.coerceIn(0, o.size - 1)]
        powers += p
        offer = null
        if (p == Power.SHELL) shellIn = 0f
        safe = max(safe, 2.0f)
        held = false; spent = true
        events += Event(Ev.POWER, x, y, p.ordinal.toFloat(), null)
        give()
    }

    /** A calmer sky, or one more twist for half again the points and two gifts from its giant. */
    private fun ways(): List<Route> {
        val can = Twist.values().filter { it.wild && it !in galaxy.twists && !(it == Twist.COMETS && galaxy.comets > 0f) && !(it == Twist.HOLES && galaxy.wells > 0f) && !(it == Twist.HOLES && depth < 2) }
        return listOf(Route(false, null), Route(true, can[luck.nextInt(can.size)]))
    }

    fun take(i: Int) {
        val r = (routes ?: return)[i.coerceIn(0, 1)]; tap?.invoke(32 + i.coerceIn(0, 1))
        routes = null
        wild = r.wild
        if (r.wild) { bonus = 1.5; galaxy = galaxy.with(quota = galaxy.quota + 2, more = listOfNotNull(r.twist)) }
        else galaxy = galaxy.with(quota = galaxy.quota - 1)
        for (o in stars) if (hypot(o.x - x, o.y - y) < 90f) o.dead = true
        stars.removeAll { it.dead }
        populate(12f)
        safe = max(safe, 2.2f); held = false; spent = true
        events += Event(Ev.ROUTE, x, y, if (r.wild) 1f else 0f, null)
    }

    // ------------------------------------------------------------------ getting hurt

    private fun beamsTouch() {
        if (beamCool > 0f) return
        for (i in stars.indices) {
            val s = stars[i]
            if (!s.beamFire || s.dead) continue
            val dx = x - s.x; val dy = y - s.y
            val bx = cos(s.beamAngle); val by = sin(s.beamAngle)
            val along = abs(dx * bx + dy * by); val across = abs(-dx * by + dy * bx)
            if (along < s.r || along > s.r + Tuning.BEAM_LENGTH * (if (s.kind == Kind.GIANT) 1.15f else 1f) || across > Tuning.BEAM_HALF + radius * 0.55f) continue
            if (safe > 0f) { val q = hypot(dx, dy).coerceAtLeast(0.01f); graze(s, dx / q, dy / q); return }
            if (s.told < Tuning.TOLD * 0.8f || time - s.toldAt > 0.5f) { beamCool = 0.6f; if (!training) { gain(120.0 * mult); events += Event(Ev.NERVE, x, y, 120f * mult, s, vx, vy) }; continue }          // nobody warned you in time: it only singes you
            beamCool = 1.0f
            val keep = 1f - (1f - Tuning.BEAM_KEEP) * (1f - 0.4f * min(1, has(Power.CORE)))
            val lost = mass * (1f - keep) * harm * (if (has(Power.COLD) > 0) 0.5f else 1f)
            mass -= lost
            cause = Cause.BEAM; this.by = s; byHunter = null
            events += Event(Ev.BEAM, x, y, lost, s, vx, vy)
            if (mass < Tuning.STARVE_MASS) { if (training) mass = Tuning.START_MASS else die() }
            return
        }
    }

    private fun hit(s: Star, nx: Float, ny: Float, plate: Boolean) {
        by = s; byHunter = null
        cause = when {
            plate -> Cause.PLATE
            s.kind == Kind.WELL -> Cause.WELL
            s.kind == Kind.GIANT -> Cause.GIANT
            s.host != null -> Cause.MOON
            s.kind == Kind.CINDER -> Cause.CINDER
            s.twin != null && s !== tether -> Cause.TWIN
            s === tether || (s === lastLeft && tether == null && time - leftAt < 0.6f) -> Cause.HEAVY
            else -> Cause.STAR
        }
        // a crash still tears something off, so even a clumsy pass at a giant gets somewhere
        if (s === tether && s.kind == Kind.GIANT) eat(s, min(s.h, 0.22f / s.layers), true)
        val before = mass
        // until your first star a crash costs you nothing but the bounce: nobody loses before they have learned to hold
        val quick = !beginner && !plate && sudden(s); val free = beginner || quick; val shielded = has(Power.SHELL) > 0 && shellIn <= 0f && !free
        mass = if (shielded || quick) mass else if (free || training) max(mass, Tuning.START_MASS) else Tuning.afterHit(mass, if (setup.gentle && hitsTaken < 3) max(hitKeep, 0.80f) else if (cause == Cause.STAR) 0.5f + 0.5f * hitKeep else hitKeep, blackHole)          // brushing a star in flight costs half of a real crash
        if (shielded) { shellIn = 25f; events += Event(Ev.SHELL, x, y, 0f, s) }
        tether = null; danger = 9f; threat = null
        spent = true
        if (quick) {} else if (free) { chain = 0; freeHits++ } else if (!shielded) { chain = 0; hitsTaken++ }
        if (mass < Tuning.HIT_KILL_MASS && !quick) {
            if (has(Power.SPARE) > 0) { powers.remove(Power.SPARE); mass = max(before, 30f); events += Event(Ev.SAVED, x, y, 0f, s) }
            else { die(); return }
        }
        safe = 1.2f
        val out = s.r + radius + 0.05f + (if (plate) Tuning.PLATE else 0f)
        x = s.x + nx * out; y = s.y + ny * out
        val vn = vx * nx + vy * ny
        vx -= nx * vn * 1.7f; vy -= ny * vn * 1.7f
        vx += nx * 9f; vy += ny * 9f
        val sp = hypot(vx, vy).coerceAtLeast(0.01f)
        val want = sp.coerceIn(17f, 26f)
        vx *= want / sp; vy *= want / sp
        events += Event(Ev.HIT, x, y, before - mass, s, vx, vy, if (shielded) 1 else if (quick) 3 else if (free) 2 else 0)          // 0 it hurt, 1 the shell took it, 2 crashes are still free, 3 you had no time to see it
        fallen()
    }

    private fun hunger(dt: Float) {
        fed = max(0f, fed - dt)
        if ((calm && time < 12f) || safe > 0f || fed > 0f) return
        if (training && !drill.hungry) return
        val harder = if (training) 0.7f else (if (Twist.THIN in galaxy.twists) 1.33f else 1f) * (1f + Tuning.HUNGER_LEVEL * (heat - 1f))
        var rate = (Tuning.HUNGER_BASE + Tuning.HUNGER_SHARE * mass) * harder * (1f - 0.30f * has(Power.CALM))
        if (ripping > 0.1f) rate *= 0.35f
        if (giant != null) rate *= 0.80f                 // a fight leaves little time to eat
        mass -= rate * dt
        if (training) { mass = max(mass, 5f); return }
        if (mass < Tuning.STARVE_MASS) { cause = Cause.HUNGER; by = null; byHunter = null; die() }
    }

    private fun die() {
        dead = true
        tether = null
        path += PathPoint(x, y, hypot(vx, vy), mass, cr, cg, cb)
        events += Event(Ev.DEATH, x, y, if (cause == Cause.HUNGER) 1f else 0f, null, vx, vy)
    }

    init {
        if (training) { px = x; py = y } else {
        // one easy star just off to the side of the first flight, so the first press always works
        stars += Star(4.6f, 13f, 2.1f, Kind.SUN, galaxy.stars[0], 0.3f)
        stars += Star(-5.2f, 23f, 2.2f, Kind.SUN, galaxy.stars[2], 0.6f)
        if (depth > 0) mass = 24f + 6f * min(depth, 5)
        populate(12f)
        for (s in stars) s.age = 2f
        px = x; py = y
        if (depth > 0) { gifts = Setup.gifts(depth); giftsAll = gifts; give(); events.clear() }          // you skipped its giants, you still get some of their gifts
        }
    }

    companion object {
        fun wrap(a: Float): Float {
            var v = a
            while (v > Math.PI) v -= 6.2831855f
            while (v < -Math.PI) v += 6.2831855f
            return v
        }
    }
}
