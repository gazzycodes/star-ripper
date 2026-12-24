package com.uruj.starripper.sim

import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class Kind { SUN, CINDER, GIANT, PULSAR }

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
    val beamWarn get() = beams && age > 1f && beamClock > beamPeriod * 0.42f && beamClock <= beamPeriod * 0.66f
    val beamFire get() = beams && age > 1f && beamClock > beamPeriod * 0.66f

    /** A star with a hard crust: it can never be held through, only torn by letting go in time. */
    var dense = false

    /** Set while it can't be finished in one hold from here: the ring is red and you have to let go. */
    var heavy = false

    fun shrink() { r = r0 * (0.40f + 0.60f * h.coerceIn(0f, 1f).pow(0.8f)) * birth() }

    /** New stars ignite over their first moments instead of popping in. */
    fun birth(): Float { val t = (age / 0.9f).coerceIn(0f, 1f); return 0.15f + 0.85f * t * t * (3f - 2f * t) }
}

enum class Ev { LATCH, RELEASE, BURST, SWALLOW, CRUMBLE, HIT, TIMED, WARN, EVOLVE, DEVOLVE, DEATH, GIANT_WAKES, GIANT_LAYER, WARP, OFFER, POWER, BEAM, TWINS, SAVED, CHAIN_LOST }

class Event(val type: Ev, val x: Float, val y: Float, val value: Float, val star: Star?, val vx: Float = 0f, val vy: Float = 0f)

/** Why the last hit or the end came, so the game can say it plainly. */
enum class Cause { NONE, HUNGER, GIANT, HEAVY, STAR, CINDER, TWIN, MOON, BEAM }

/** One point of the path, kept for the light painting. */
class PathPoint(val x: Float, val y: Float, val speed: Float, val mass: Float, val r: Float, val g: Float, val b: Float)
class Splash(val x: Float, val y: Float, val r: Float, val color: Rgb)

/**
 * The whole game without a screen: fixed steps, one input (held or not), no libGDX.
 * That keeps it testable, and lets bots play thousands of runs.
 */
class Sim(val seed: Long, val startDepth: Int = 0) {
    private val rnd = Random(seed)

    var x = 0f; var y = 0f
    var vx = 0f; var vy = Tuning.CRUISE
    var px = 0f; var py = 0f            // last step, for smooth drawing between steps
    var mass = Tuning.START_MASS
    var radius = Tuning.playerRadius(mass)
    var blackHole = false
    /** The colour of your tail: a running mix of what you've been eating. */
    var cr = 1f; var cg = 0.75f; var cb = 0.5f

    var depth = startDepth
    var galaxy = Galaxies.at(depth)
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

    val powers = ArrayList<Power>()
    /** Three powers to choose from. While this is set the world stands still. */
    var offer: List<Power>? = null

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
    var safe = 0f                        // seconds of not being hurt
    var dead = false
    var cause = Cause.NONE

    private var diving = false
    private var tetherTime = 0f
    private var late = 0f
    private var warned = 0
    private var lastLeft: Star? = null
    private var leftAt = -9f
    /** Seconds left without hunger. */
    var fed = 0f
    private var spent = false            // this press already had its star
    private var tick = 0
    private var calm = true              // hunger waits for your first rip
    private var beamCool = 0f
    private var galaxyTime = 0f
    private var twinBurst: Star? = null
    private var twinAt = -9f
    private var offerIn = 0f
    private var fanged = 0f
    private val blasts = ArrayList<Star>()
    private var warping: Star? = null

    val mult get() = 1 + chain
    fun has(p: Power) = powers.count { it == p }
    val hitKeep get() = when (has(Power.CORE)) { 0 -> Tuning.HIT_KEEP; 1 -> 0.66f; else -> 0.78f }
    /** Seconds before the touch at which the ring turns red. */
    val now get() = Tuning.now(depth)
    val hitsLeft get() = Tuning.hitsLeft(mass, hitKeep) + has(Power.SPARE)

    init {
        // one easy star just off to the side of the first flight, so the first press always works
        stars += Star(4.6f, 13f, 2.1f, Kind.SUN, galaxy.stars[0], 0.3f)
        stars += Star(-5.2f, 23f, 2.2f, Kind.SUN, galaxy.stars[2], 0.6f)
        if (depth > 0) mass = 24f
        populate(12f)
        for (s in stars) s.age = 2f
        px = x; py = y
        if (depth > 0) offer = pickOffer()          // you skipped a giant, you still get its gift
    }

    // ------------------------------------------------------------------ the field

    private fun starScale() = (mass / 10f).coerceAtLeast(1f).pow(0.24f)

    /** Keeps space filled in every direction. [keepOut] is the empty circle around you. */
    private fun populate(keepOut: Float) {
        val scale = starScale()
        val view = Tuning.viewWidth(mass)
        val reach = view * 1.75f
        val space = 11.6f * scale
        val it = stars.iterator()
        while (it.hasNext()) {
            val s = it.next()
            if (s.dead || (s !== giant && s.host == null && s !== tether && hypot(s.x - x, s.y - y) > reach * 1.7f)) { it.remove(); s.twin?.let { t -> free(t) } }
        }
        val late = ripped > galaxy.quota / 3 || depth > 0
        for (i in 0 until 22) {
            val a = rnd.nextFloat() * 6.2831855f
            val d = keepOut + sqrt(rnd.nextFloat()) * (reach - keepOut)
            val sx = x + cos(a) * d; val sy = y + sin(a) * d
            // sizes: mostly your own size class, some small snacks, some you have to come back to
            val roll = rnd.nextFloat()
            val size = when {
                roll < 0.26f -> 1.25f + 0.35f * rnd.nextFloat()
                roll < 0.84f -> 1.75f + 0.75f * rnd.nextFloat()
                else -> 2.8f + 1.1f * rnd.nextFloat()
            } * scale
            val what = rnd.nextFloat()
            val dense = (ripped > 1 || depth > 0) && rnd.nextFloat() < (0.22f + 0.07f * depth).coerceAtMost(0.42f)
            val col = galaxy.stars[rnd.nextInt(galaxy.stars.size)]
            val g = galaxy
            if (what < g.twins) {
                val ra = (1.35f + 0.55f * rnd.nextFloat()) * scale; val rb = (1.25f + 0.45f * rnd.nextFloat()) * scale
                val orbit = (ra + rb + (4.6f + 1.4f * rnd.nextFloat()) * scale) * 0.5f
                if (!roomFor(sx, sy, orbit + ra, space * 0.7f)) continue
                val b = Star(0f, 0f, rb, Kind.SUN, galaxy.stars[rnd.nextInt(galaxy.stars.size)], rnd.nextFloat())
                val s = Star(0f, 0f, ra, Kind.SUN, col, rnd.nextFloat())
                val w = (0.75f + 0.35f * rnd.nextFloat()) * (if (rnd.nextBoolean()) 1f else -1f); val ph = rnd.nextFloat() * 6.28f
                for ((k, q) in listOf(s, b).withIndex()) { q.cx = sx; q.cy = sy; q.orbit = orbit; q.turn = w; q.phase = ph + k * PI.toFloat(); place(q) }
                s.twin = b; b.twin = s
                stars += s; stars += b
            } else if (late && what < g.twins + g.cinders) {
                if (roomFor(sx, sy, size * 0.8f, space * 0.5f)) stars += Star(sx, sy, size * 0.8f, Kind.CINDER, col, rnd.nextFloat())
            } else if (what >= g.twins + g.cinders && what < g.twins + g.cinders + g.pulsars) {
                val r = 1.15f * scale
                if (roomFor(sx, sy, r + 1.5f, space * 0.6f)) stars += Star(sx, sy, r, Kind.PULSAR, Rgb(0.55f, 0.85f, 1.25f), rnd.nextFloat()).also { p ->
                    p.beams = true; p.beamAngle = rnd.nextFloat() * 3.14f; p.beamPeriod = 2.5f + 0.7f * rnd.nextFloat(); p.beamClock = rnd.nextFloat() * p.beamPeriod; p.turn = if (rnd.nextBoolean()) 0.55f else -0.55f }
            } else {
                val r = if (dense) (2.25f + 0.65f * rnd.nextFloat()) * scale else size
                if (roomFor(sx, sy, r, space * 0.5f)) stars += Star(sx, sy, r, Kind.SUN, col, rnd.nextFloat()).also { it.dense = dense }
            }
        }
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
            if (s.kind == Kind.GIANT) chase(s, dt)
            if (h != null) {
                if (h.dead) free(s) else { s.phase += s.turn * dt; s.cx = h.x; s.cy = h.y; place(s) }
            } else if (s.twin != null) { s.phase += s.turn * dt; place(s) }
            else if (s.kind == Kind.GIANT) { s.x += s.vx * dt; s.y += s.vy * dt }
            else if (s.vx != 0f || s.vy != 0f) { s.x += s.vx * dt; s.y += s.vy * dt; val k = exp(-dt * 0.8f); s.vx *= k; s.vy *= k; if (abs(s.vx) + abs(s.vy) < 0.05f) { s.vx = 0f; s.vy = 0f } }
            if (s.beams) { s.beamClock += dt; if (s.beamClock > s.beamPeriod) s.beamClock -= s.beamPeriod; if (!s.beamFire) s.beamAngle += s.turn * dt else s.beamAngle += s.turn * 0.35f * dt }
        }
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
            if (o === s || o === tether || o.host != null || o.dead || hypot(o.x - s.x, o.y - s.y) - s.r - o.r > 8.0f) continue
            o.dead = true; o.twin?.let { free(it) }
            events += Event(Ev.CRUMBLE, o.x, o.y, o.r0, o)
        }
    }

    private fun wakeGiant() {
        val sp = hypot(vx, vy).coerceAtLeast(0.01f)
        val d = Tuning.viewWidth(mass) * 1.9f
        val gx = x + vx / sp * d; val gy = y + vy / sp * d
        val g = Star(gx, gy, 8.2f * starScale().coerceAtMost(1.45f), Kind.GIANT, galaxy.giant, rnd.nextFloat())
        g.layers = galaxy.layers
        if (galaxy.giantBeams) { g.beams = true; g.beamPeriod = 3.7f; g.turn = 0.30f; g.beamAngle = rnd.nextFloat() * 3.14f }
        for (o in stars) if (o !== tether && hypot(o.x - gx, o.y - gy) < g.r0 + o.r0 + (if (galaxy.giantMoon) 14f else 7f)) { o.dead = true; o.twin?.let { free(it) } }
        stars.removeAll { it.dead }
        stars += g
        giant = g
        if (galaxy.giantMoon) {
            val m = Star(0f, 0f, 1.9f * starScale().coerceAtMost(1.45f), Kind.CINDER, galaxy.giant, rnd.nextFloat())
            m.host = g; m.cx = gx; m.cy = gy; m.orbit = g.r0 + 5.6f; m.turn = 0.62f; m.phase = rnd.nextFloat() * 6.28f; place(m)
            stars += m
        }
        events += Event(Ev.GIANT_WAKES, gx, gy, g.r0, g)
    }

    // ------------------------------------------------------------------ one step

    fun step(press: Boolean) {
        if (dead || offer != null) return
        val dt = Tuning.DT
        px = x; py = y
        time += dt; galaxyTime += dt
        if (press && !held) spent = false
        val letGo = !press && held
        held = press
        safe = max(0f, safe - dt); beamCool = max(0f, beamCool - dt); fanged = max(0f, fanged - dt)

        moveStars(dt)
        if (tether?.dead == true) { tether = null }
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
        beamsTouch()
        if (dead) return
        if (blasts.isNotEmpty()) { val b = ArrayList(blasts); blasts.clear(); for (s in b) if (!s.dead) burst(s) }
        warping?.let { warping = null; warp(it) }
        if (giant == null && ripped >= galaxy.quota && safe <= 0f) wakeGiant()
        hunger(dt)
        if (dead) return
        look()

        if (chain > 0) {
            chainLeft -= dt
            if (chainLeft <= 0f) { events += Event(Ev.CHAIN_LOST, x, y, chain.toFloat(), null); chain = 0 }
        }
        for (s in stars) s.tear += ((if (s === tornStar) ripping else 0f) - s.tear) * (1f - exp(-dt * (if (s === tornStar) 14f else 6f)))
        if (offerIn > 0f) { offerIn -= dt; if (offerIn <= 0f) { offer = pickOffer(); events += Event(Ev.OFFER, x, y, 0f, null) } }
        if (++tick % 3 == 0) path += PathPoint(x, y, hypot(vx, vy), mass, cr, cg, cb)
        if (tick % 12 == 0) populate(Tuning.viewWidth(mass) * 0.78f)
    }

    private var tornStar: Star? = null

    private fun reach() = 1f + 0.35f * has(Power.REACH)

    private fun pickTarget(): Star? {
        val sp = hypot(vx, vy).coerceAtLeast(0.01f)
        var best: Star? = null; var bestCost = 1e9f
        val range = Tuning.LATCH_RANGE * (Tuning.viewWidth(mass) / 22f) * reach()
        for (s in stars) {
            if (s.dead) continue
            val dx = s.x - x; val dy = s.y - y
            val d = hypot(dx, dy)
            val g = d - s.r - radius
            if (g > range) continue
            if (s.host != null) continue                     // a giant's moon is only ever in the way
            if (s.r < swallowSize() && s.kind != Kind.CINDER) { if (g > range * 0.5f) continue }
            val ahead = (dx * vx + dy * vy) / (d * sp + 1e-4f)
            var cost = (g + 1.5f) * (1.32f - 0.55f * ahead)
            if (s === target) cost *= 0.86f       // don't flicker between two equal stars
            if (s.kind == Kind.CINDER) cost *= 1.7f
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
    private fun grade(t: Float) = when { t <= Tuning.PERFECT -> 3; t <= Tuning.GREAT -> 2; t <= Tuning.GOOD -> 1; else -> 0 }

    private fun release(burst: Boolean) {
        val s = tether ?: return
        var g = 0
        if (!burst && diving && s.kind != Kind.CINDER) {
            val t = if (late > 0f) 0f else foresee(s)
            if (threat == null || threat === s || late > 0f) g = grade(t)
        }
        tether = null
        spent = true
        lastLeft = s; leftAt = time
        s.passes++
        danger = 9f; threat = null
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
        if (s.kind != Kind.GIANT) assist(s)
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
        score += points * mult
        if (chain > 0) chainLeft = max(chainLeft, chainTime())
        events += Event(Ev.TIMED, x, y, g.toFloat(), s, vx, vy)
        if (s.kind == Kind.GIANT) {
            val part = when (g) { 3 -> 1.0f; 2 -> 0.62f; else -> 0.34f }
            eat(s, min(s.h, part / s.layers), true)
        } else eat(s, min(s.h, when (g) { 3 -> 0.70f; 2 -> 0.42f; else -> 0.20f }), true)
        if (g == 3) { mass += 1f + mass * 0.012f; fed = Tuning.PERFECT_FEEDS }
        if (s.h <= 0.0005f && !s.dead) burst(s)
    }

    /** Takes matter off a star and feeds it to you. Breaks a giant's shells as they run out. */
    private fun eat(s: Star, bite: Float, snap: Boolean): Float {
        val before = s.layersLeft
        s.h = max(0f, s.h - bite)
        if (s.kind == Kind.GIANT && s.h * s.layers - (s.layersLeft - 1) < 0.02f && s.layersLeft == before) s.h = (s.layersLeft - 1).toFloat() / s.layers   // no sliver left over
        s.shrink()
        val food = bite * worth(s) * (1f + 0.25f * has(Power.MAW))
        mass += food
        score += food * 6.0 * mult
        val k = (bite * 3.2f).coerceAtMost(0.25f)
        cr += (s.color.r - cr) * k; cg += (s.color.g - cg) * k; cb += (s.color.b - cb) * k
        if (s.kind == Kind.GIANT && s.layersLeft < before && s.h > 0.0005f) {
            score += 400.0 * mult
            mass += 5f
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
            if (s === from || s.dead || s.kind == Kind.CINDER) continue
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

    private fun pace(s: Star) = if (s.kind == Kind.GIANT) (1f + 0.06f * (s.layers - s.layersLeft)) * (1f + 0.05f * min(depth, 5)) else 1f

    private fun swing(s: Star, dt: Float) {
        sw[0] = x - s.x; sw[1] = y - s.y; sw[2] = vx - s.vx; sw[3] = vy - s.vy
        swingStep(sw, s.r, s.kind == Kind.CINDER, diving, pace(s), tetherTime, dt)
        vx = sw[2] + s.vx; vy = sw[3] + s.vy
    }

    private val fo = FloatArray(4)
    private val near = ArrayList<Star>()

    /** Plays the hold forward and answers when you would touch something, or 9 when the star gives out first. Sets [threat]. */
    private fun foresee(s: Star): Float {
        if (s.kind == Kind.CINDER && s.host == null) { threat = null; return 9f }
        fo[0] = x - s.x; fo[1] = y - s.y; fo[2] = vx - s.vx; fo[3] = vy - s.vy
        val dt = 1f / 60f
        var h = s.h; var r = s.r; val birth = s.birth(); val pace = pace(s); var t = 0f
        val floor = if (s.kind == Kind.GIANT) (s.layersLeft - 1f) / s.layers + 0.02f / s.layers else 0f
        // whatever else is close enough to be in the way
        near.clear()
        val reach = hypot(fo[0], fo[1]) + radius + 2.5f; val small = swallowSize()
        for (i in stars.indices) { val o = stars[i]; if (o !== s && !o.dead && o.kind != Kind.GIANT && o.r >= small && hypot(o.x - s.x, o.y - s.y) - o.r < reach + o.orbit + (if (o.host != null) 14f else 0f)) near += o }
        while (t < 2.6f) {
            swingStep(fo, r, false, diving, pace, tetherTime + t, dt)
            fo[0] += fo[2] * dt; fo[1] += fo[3] * dt
            t += dt
            val g = hypot(fo[0], fo[1]) - r - radius
            h -= ripRate(s, g, hypot(fo[2], fo[3])) * dt
            if (h <= floor + 0.0005f) { threat = null; return 9f }
            r = s.r0 * (0.40f + 0.60f * h.coerceIn(0f, 1f).pow(0.8f)) * birth
            if (g < 0f) {
                if (diving || tether !== s || tetherTime == 0f) { threat = s; return t }
                val d = hypot(fo[0], fo[1]).coerceAtLeast(0.01f); fo[0] -= fo[0] / d * g; fo[1] -= fo[1] / d * g      // it began as safe, so it stays safe
            }
            for (i in near.indices) {
                val o = near[i]
                val ox: Float; val oy: Float
                val ph = o.phase + o.turn * t
                if (o.host === s) { ox = cos(ph) * o.orbit; oy = sin(ph) * o.orbit }
                else if (o.twin === s) { ox = cos(ph) * o.orbit * 2f; oy = sin(ph) * o.orbit * 2f }
                else if (o.orbit > 0f) { val hx = o.host?.vx ?: 0f; val hy = o.host?.vy ?: 0f; ox = o.cx + cos(ph) * o.orbit - s.x + (hx - s.vx) * t; oy = o.cy + sin(ph) * o.orbit - s.y + (hy - s.vy) * t }
                else { ox = o.x - s.x + (o.vx - s.vx) * t; oy = o.y - s.y + (o.vy - s.vy) * t }
                if (hypot(fo[0] - ox, fo[1] - oy) < o.r + radius) { threat = o; return t }
            }
        }
        threat = null
        return 9f
    }

    /** Keeps [danger], the red rings and the warnings up to date. */
    private fun look() {
        val t = tether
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
                else if (g.kind == Kind.CINDER) g.heavy = false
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
            if (d2 > 260f || s.host != null) continue
            val d = sqrt(d2)
            val r = min(s.r, 4.5f)               // a giant bends you, it doesn't drag you in
            val a = Tuning.PULL * r * r / (d2 + r * r) * (1f - d / 16.2f)
            vx += dx / d * a * dt; vy += dy / d * a * dt
            // nobody flies into a giant by accident: its wind carries you round. Only holding on too long gets you hurt
            if (s.kind == Kind.GIANT) {
                val g = d - s.r - radius
                if (g < 3.2f) { val vr = ((vx - s.vx) * dx + (vy - s.vy) * dy) / d; if (vr > 0f) { val k = (1f - exp(-dt * 26f * (1f - g / 3.2f))) * vr; vx -= dx / d * k; vy -= dy / d * k } }
            }
        }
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
        if (s.kind == Kind.GIANT) return 0.36f * close.pow(1.15f) / s.layers         // a whole dive wears a shell down by about a third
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
            val g = d - s.r - radius
            if (g < gap) gap = g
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
                    mass += left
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
                    hit(s, dx / d, dy / d)
                    if (dead) return
                } else {
                    // still safe from the last hit: slide around the surface
                    x -= dx / d * g; y -= dy / d * g
                    val vr = ((vx - s.vx) * dx + (vy - s.vy) * dy) / d
                    if (vr < 0f) { vx -= dx / d * vr * 1.6f; vy -= dy / d * vr * 1.6f }
                }
            }
        }
        ripping = bestRip
        grow()
    }

    private fun grow() {
        radius = Tuning.playerRadius(mass)
        peakMass = max(peakMass, mass)
        if (!blackHole && mass >= Tuning.BLACK_HOLE_MASS) { blackHole = true; events += Event(Ev.EVOLVE, x, y, mass, null) }
        else if (blackHole && mass < Tuning.BLACK_HOLE_LOST) { blackHole = false; events += Event(Ev.DEVOLVE, x, y, mass, null) }
    }

    /** How much mass a whole star holds. */
    fun worth(s: Star) = when (s.kind) {
        Kind.GIANT -> 34f
        Kind.CINDER -> 1f
        Kind.PULSAR -> 9f + 0.06f * mass
        else -> 1.45f * s.r0.pow(1.45f) * (if (s.dense) 1.5f else 1f)
    }

    private fun chainTime() = max(Tuning.CHAIN_TIME_MIN, Tuning.CHAIN_TIME - 0.12f * chain)

    private fun burst(s: Star) {
        if (s.dead) return
        s.dead = true
        calm = false
        chain++
        bestChain = max(bestChain, chain)
        chainLeft = chainTime()
        val oneGo = s.passes == 0 && s === tether
        score += (30.0 + s.r0 * 25.0) * chain * (if (oneGo) 1.5 else 1.0) * (if (s.kind == Kind.PULSAR) 3.0 else 1.0)
        splashes += Splash(s.x, s.y, s.r0, s.color)
        if (s === tether) release(true)
        events += Event(Ev.BURST, s.x, s.y, s.r0, s, vx, vy)
        s.twin?.let { t -> twinBurst = t; twinAt = time; free(t) }
        if (twinBurst === s && time - twinAt < 3f) { score += 300.0 * chain; mass += 4f; twinBurst = null; events += Event(Ev.TWINS, s.x, s.y, 300f * chain, s) }
        val blast = has(Power.BLAST)
        if (blast > 0) for (o in stars) if (!o.dead && o !== s && o.kind != Kind.CINDER) {
            val g = hypot(o.x - s.x, o.y - s.y) - o.r
            if (g < 11f + 3f * blast) { val was = o.h; eat(o, min(o.h, if (o.kind == Kind.GIANT) 0.10f * blast / o.layers else 0.32f * blast), true); if (o.h <= 0.0005f && was > 0f) blasts += o }
        }
        if (s.kind == Kind.GIANT) { warping = s; return }
        ripped++; rippedTotal++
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
        score += 2500.0 * (depth + 1)
        giantsKilled++
        depth++
        galaxy = Galaxies.at(depth)
        ripped = 0
        giant = null
        galaxyTime = 0f
        rippedTotal++
        safe = 3.2f
        mass = mass.coerceIn(28f, 70f)
        for (o in stars) if (o !== s && hypot(o.x - x, o.y - y) < 90f) o.dead = true
        events += Event(Ev.WARP, s.x, s.y, depth.toFloat(), s)
        offerIn = 1.1f
        populate(12f)
    }

    // ------------------------------------------------------------------ powers

    private fun pickOffer(): List<Power> {
        val can = Power.values().filter { has(it) < it.most }.toMutableList()
        val out = ArrayList<Power>()
        while (out.size < 3 && can.isNotEmpty()) out += can.removeAt(rnd.nextInt(can.size))
        return out
    }

    fun choose(i: Int) {
        val o = offer ?: return
        val p = o[i.coerceIn(0, o.size - 1)]
        powers += p
        offer = null
        safe = max(safe, 2.0f)
        held = false; spent = true
        events += Event(Ev.POWER, x, y, p.ordinal.toFloat(), null)
    }

    // ------------------------------------------------------------------ getting hurt

    private fun beamsTouch() {
        if (beamCool > 0f || safe > 0f) return
        for (i in stars.indices) {
            val s = stars[i]
            if (!s.beamFire || s.dead) continue
            val dx = x - s.x; val dy = y - s.y
            val bx = cos(s.beamAngle); val by = sin(s.beamAngle)
            val along = abs(dx * bx + dy * by); val across = abs(-dx * by + dy * bx)
            if (along < s.r || along > s.r + Tuning.BEAM_LENGTH * (if (s.kind == Kind.GIANT) 1.15f else 1f) || across > Tuning.BEAM_HALF + radius * 0.55f) continue
            beamCool = 1.0f
            val keep = 1f - (1f - Tuning.BEAM_KEEP) * (1f - 0.4f * min(1, has(Power.CORE)))
            val lost = mass * (1f - keep)
            mass -= lost
            cause = Cause.BEAM
            events += Event(Ev.BEAM, x, y, lost, s, vx, vy)
            if (mass < Tuning.STARVE_MASS) die()
            return
        }
    }

    private fun hit(s: Star, nx: Float, ny: Float) {
        cause = when {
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
        mass = if (calm && depth == 0) max(mass, Tuning.START_MASS) else Tuning.afterHit(mass, hitKeep)
        tether = null; danger = 9f; threat = null
        spent = true
        chain = 0
        if (mass < Tuning.HIT_KILL_MASS) {
            if (has(Power.SPARE) > 0) { powers.remove(Power.SPARE); mass = max(before, 30f); events += Event(Ev.SAVED, x, y, 0f, s) }
            else { die(); return }
        }
        safe = 1.2f
        x = s.x + nx * (s.r + radius + 0.05f); y = s.y + ny * (s.r + radius + 0.05f)
        val vn = vx * nx + vy * ny
        vx -= nx * vn * 1.7f; vy -= ny * vn * 1.7f
        vx += nx * 9f; vy += ny * 9f
        val sp = hypot(vx, vy).coerceAtLeast(0.01f)
        val want = sp.coerceIn(17f, 26f)
        vx *= want / sp; vy *= want / sp
        events += Event(Ev.HIT, x, y, before - mass, s, vx, vy)
    }

    private fun hunger(dt: Float) {
        fed = max(0f, fed - dt)
        if ((calm && time < 12f) || safe > 0f || fed > 0f) return
        val harder = 1f + Tuning.HUNGER_DEPTH * depth + galaxyTime * Tuning.HUNGER_GROWS + time * Tuning.HUNGER_TIME
        var rate = (Tuning.HUNGER_BASE + Tuning.HUNGER_SHARE * mass) * harder * (1f - 0.30f * has(Power.CALM))
        if (ripping > 0.1f) rate *= 0.35f
        if (giant != null) rate *= 0.80f                 // a fight leaves little time to eat
        mass -= rate * dt
        if (mass < Tuning.STARVE_MASS) { cause = Cause.HUNGER; die() }
    }

    private fun die() {
        dead = true
        tether = null
        path += PathPoint(x, y, hypot(vx, vy), mass, cr, cg, cb)
        events += Event(Ev.DEATH, x, y, if (cause == Cause.HUNGER) 1f else 0f, null, vx, vy)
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
