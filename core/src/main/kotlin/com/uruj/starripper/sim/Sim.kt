package com.uruj.starripper.sim

import java.util.Random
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

enum class Kind { SUN, CINDER, GIANT }

class Star(val x: Float, val y: Float, val r0: Float, val kind: Kind, val color: Rgb, val seed: Float) {
    /** Matter left, 1 to 0. */
    var h = 1f
    var r = r0
    /** 0 to 1, how hard you are tearing it right now. Drives the teardrop shape. */
    var tear = 0f
    /** Angle from the star to you, for the teardrop. */
    var tearAngle = 0f
    var age = 0f
    var chunk = 3
    var dead = false
    /** Whether this star has been let go of since it was last whole. */
    var passes = 0

    fun shrink() { r = r0 * (0.40f + 0.60f * h.coerceIn(0f, 1f).pow(0.8f)) * birth() }

    /** New stars ignite over their first moments instead of popping in. */
    fun birth(): Float { val t = (age / 0.9f).coerceIn(0f, 1f); return 0.15f + 0.85f * t * t * (3f - 2f * t) }
}

enum class Ev { LATCH, RELEASE, BURST, CRUMBLE, SWALLOW, HIT, SKIM, EVOLVE, DEVOLVE, DEATH, GIANT_WAKES, GIANT_CHUNK, WARP, CHAIN_LOST }

class Event(val type: Ev, val x: Float, val y: Float, val value: Float, val star: Star?, val vx: Float = 0f, val vy: Float = 0f)

/** One point of the path, kept for the light painting. */
class PathPoint(val x: Float, val y: Float, val speed: Float, val mass: Float, val r: Float, val g: Float, val b: Float)
class Splash(val x: Float, val y: Float, val r: Float, val color: Rgb)

/**
 * The whole game without a screen: fixed steps, one input (held or not), no libGDX.
 * That keeps it testable, and lets a bot play thousands of runs.
 */
class Sim(val seed: Long, startDepth: Int = 0) {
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

    var score = 0.0
    var chain = 0
    var chainLeft = 0f
    var bestChain = 0
    var peakMass = mass
    var time = 0f

    val stars = ArrayList<Star>()
    val events = ArrayList<Event>()
    val path = ArrayList<PathPoint>()
    val splashes = ArrayList<Splash>()

    var held = false
    var tether: Star? = null
    /** The star a press would grab right now. */
    var target: Star? = null
    var spin = 1f
    /** How hard you are ripping right now, 0 to 1. */
    var ripping = 0f
    var gap = 99f
    private var minGap = 99f
    private var lastLeft: Star? = null
    private var leftAt = -9f
    private var spent = false            // this press already had its star
    var safe = 0f                        // seconds of not being hurt
    var dead = false
    var causeStarved = false
    private var pathTick = 0
    private var skimCool = 0f
    private var calm = true              // hunger waits for your first rip

    val mult get() = 1 + chain

    init {
        // one easy star just off to the side of the first flight, so the first press always works
        stars += Star(4.6f, 13f, 2.1f, Kind.SUN, galaxy.stars[0], 0.3f)
        stars += Star(-5.2f, 23f, 2.2f, Kind.SUN, galaxy.stars[2], 0.6f)
        populate(12f)
        for (s in stars) s.age = 2f
        px = x; py = y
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
            if (s.dead || (s !== giant && s !== tether && hypot(s.x - x, s.y - y) > reach * 1.7f)) it.remove()
        }
        val tries = 22
        for (i in 0 until tries) {
            val a = rnd.nextFloat() * 6.2831855f
            val d = keepOut + sqrt(rnd.nextFloat()) * (reach - keepOut)
            val sx = x + cos(a) * d; val sy = y + sin(a) * d
            // sizes: mostly your own size class, some small snacks, some you have to come back to
            val roll = rnd.nextFloat()
            val size = when {
                roll < 0.26f -> 1.25f + 0.35f * rnd.nextFloat()
                roll < 0.84f -> 1.75f + 0.75f * rnd.nextFloat()
                else -> 2.7f + 1.0f * rnd.nextFloat()
            } * scale
            var free = true
            for (s in stars) {
                val need = (space * 0.5f) + s.r0 + size + (if (s.kind == Kind.GIANT) 3f else 0f)
                if (hypot(s.x - sx, s.y - sy) < need) { free = false; break }
            }
            if (!free) continue
            val late = ripped > galaxy.quota / 3 || depth > 0
            val kind = if (late && rnd.nextFloat() < galaxy.cinders) Kind.CINDER else Kind.SUN
            val col = galaxy.stars[rnd.nextInt(galaxy.stars.size)]
            stars += Star(sx, sy, if (kind == Kind.CINDER) size * 0.8f else size, kind, col, rnd.nextFloat())
        }
    }

    private fun wakeGiant() {
        val sp = hypot(vx, vy).coerceAtLeast(0.01f)
        val d = Tuning.viewWidth(mass) * 1.9f
        val gx = x + vx / sp * d; val gy = y + vy / sp * d
        val g = Star(gx, gy, 8.6f * starScale().coerceAtMost(1.7f), Kind.GIANT, galaxy.giant, rnd.nextFloat())
        stars.removeAll { it !== tether && hypot(it.x - gx, it.y - gy) < g.r0 + it.r0 + 6f }
        stars += g
        giant = g
        events += Event(Ev.GIANT_WAKES, gx, gy, g.r0, g)
    }

    // ------------------------------------------------------------------ one step

    fun step(press: Boolean) {
        if (dead) return
        val dt = Tuning.DT
        px = x; py = y
        time += dt
        if (press && !held) spent = false
        val letGo = !press && held
        held = press
        safe = max(0f, safe - dt)
        skimCool = max(0f, skimCool - dt)

        if (tether?.dead == true) tether = null
        target = tether ?: pickTarget()
        if (letGo && tether != null) release(false)
        if (held && !spent && tether == null) target?.let { latch(it) }

        val t = tether
        if (t != null) swing(t, dt) else fly(dt)
        x += vx * dt; y += vy * dt

        ripping = 0f
        gap = 99f
        touchStars(dt)
        if (dead) return
        t?.let { if (it.kind == Kind.CINDER && !it.dead && tether === it) crumble(it, dt) }
        warping?.let { warping = null; warp(it) }
        if (giant == null && ripped >= galaxy.quota) wakeGiant()
        hunger(dt)
        if (dead) return

        if (chain > 0) {
            chainLeft -= dt
            if (chainLeft <= 0f) { events += Event(Ev.CHAIN_LOST, x, y, chain.toFloat(), null); chain = 0 }
        }
        for (s in stars) {
            s.age += dt
            if (s.age < 1f) s.shrink()
            s.tear += ((if (s === tornStar) ripping else 0f) - s.tear) * (1f - exp(-dt * (if (s === tornStar) 14f else 6f)))
        }
        if (++pathTick % 3 == 0) path += PathPoint(x, y, hypot(vx, vy), mass, cr, cg, cb)
        if (pathTick % 12 == 0) populate(Tuning.viewWidth(mass) * 0.78f)
    }

    private var tornStar: Star? = null

    private fun pickTarget(): Star? {
        val sp = hypot(vx, vy).coerceAtLeast(0.01f)
        var best: Star? = null; var bestCost = 1e9f
        val range = Tuning.LATCH_RANGE * (Tuning.viewWidth(mass) / 22f)
        for (s in stars) {
            if (s.dead) continue
            val dx = s.x - x; val dy = s.y - y
            val d = hypot(dx, dy)
            val g = d - s.r - radius
            if (g > range) continue
            if (s.r < swallowSize() && s.kind != Kind.CINDER) { if (g > range * 0.5f) continue }
            val ahead = (dx * vx + dy * vy) / (d * sp + 1e-4f)
            var cost = (g + 1.5f) * (1.32f - 0.55f * ahead)
            if (s === target) cost *= 0.86f       // don't flicker between two equal stars
            if (s.kind == Kind.CINDER) cost *= 1.7f
            if (s === lastLeft && time - leftAt < 0.55f) cost *= 1.8f
            if (cost < bestCost) { bestCost = cost; best = s }
        }
        return best
    }

    private fun latch(s: Star) {
        tether = s
        minGap = 99f
        val c = (x - s.x) * vy - (y - s.y) * vx
        spin = if (c >= 0f) 1f else -1f
        events += Event(Ev.LATCH, x, y, spin, s)
    }

    private fun release(burst: Boolean) {
        val s = tether ?: return
        tether = null
        spent = true
        lastLeft = s; leftAt = time
        s.passes++
        val boost = if (burst) Tuning.BURST_BOOST else Tuning.FLING_BOOST
        // let go cleans up the inward fall: you leave along the tangent, which is what your thumb expects
        val dx = x - s.x; val dy = y - s.y; val d = hypot(dx, dy).coerceAtLeast(0.01f)
        val ux = dx / d; val uy = dy / d
        val vr = vx * ux + vy * uy
        if (vr < 0f) { vx -= ux * vr * 0.85f; vy -= uy * vr * 0.85f }
        var sp = hypot(vx, vy).coerceAtLeast(0.01f)
        vx = vx / sp * min(sp * boost, Tuning.MAX_SPEED); vy = vy / sp * min(sp * boost, Tuning.MAX_SPEED)
        assist(s)
        sp = hypot(vx, vy)
        if (!burst && minGap < Tuning.SKIM_GAP * (1f + 0.25f * radius) && s.kind != Kind.CINDER && skimCool <= 0f) {
            skimCool = 0.5f
            val bonus = 1.2f + mass * 0.03f
            mass += bonus
            score += 40.0 * mult
            if (chain > 0) chainLeft = chainTime()
            events += Event(Ev.SKIM, x, y, minGap, s, vx, vy)
        }
        events += Event(Ev.RELEASE, x, y, sp, s, vx, vy)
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

    private fun swing(s: Star, dt: Float) {
        val dx = x - s.x; val dy = y - s.y
        val d = hypot(dx, dy).coerceAtLeast(0.05f)
        val ux = dx / d; val uy = dy / d
        val tx = -uy * spin; val ty = ux * spin
        var vr = vx * ux + vy * uy
        var vt = vx * tx + vy * ty
        val g = max(0.02f, d - s.r - radius)
        val near = (1f - g / (Tuning.RIP_RANGE * 1.6f)).coerceIn(0f, 1f)
        val wantT = min(Tuning.SWING_BASE + Tuning.SWING_CLOSE * near, Tuning.MAX_SPIN * d)
        val wantR = -min(Tuning.SPIRAL_MAX, Tuning.SPIRAL * (d - s.r * 0.9f) + 0.4f)
        vt += (wantT - vt) * (1f - exp(-dt * 7f))
        val grip = 8f + 26f / (g + 0.6f)
        vr += (wantR - vr) * (1f - exp(-dt * grip))
        // turning with the star, so the circle is exact at any speed
        val nvx = ux * vr + tx * vt; val nvy = uy * vr + ty * vt
        val turn = vt / d * spin * dt * 0.5f
        val c = cos(turn); val sn = sin(turn)
        vx = nvx * c - nvy * sn; vy = nvx * sn + nvy * c
    }

    private fun fly(dt: Float) {
        for (s in stars) {
            val dx = s.x - x; val dy = s.y - y
            val d2 = dx * dx + dy * dy
            if (d2 > 260f) continue
            val d = sqrt(d2)
            val a = Tuning.PULL * s.r * s.r / (d2 + s.r * s.r) * (1f - d / 16.2f)
            vx += dx / d * a * dt; vy += dy / d * a * dt
        }
        val sp = hypot(vx, vy).coerceAtLeast(0.01f)
        val cruise = Tuning.CRUISE * (Tuning.viewWidth(mass) / 22f).pow(0.8f)
        val n = sp + (cruise - sp) * (1f - exp(-dt * Tuning.FLING_KEEP))
        vx *= n / sp; vy *= n / sp
    }

    private fun swallowSize() = radius * 1.12f

    private fun touchStars(dt: Float) {
        tornStar = null
        val sp = hypot(vx, vy)
        var bestRip = 0f
        for (i in stars.indices) {
            val s = stars[i]
            if (s.dead) continue
            val dx = x - s.x; val dy = y - s.y
            val d = hypot(dx, dy)
            val g = d - s.r - radius
            if (g < gap) gap = g
            if (s === tether) minGap = min(minGap, g)
            if (g > Tuning.RIP_RANGE * 1.5f) continue
            if (s.kind != Kind.CINDER) {
                val range = Tuning.RIP_RANGE * (if (s.kind == Kind.GIANT) 1.45f else 1f) * (1f + 0.12f * radius)
                val close = (1f - g / range).coerceIn(0f, 1f)
                if (close > 0f) {
                    val fast = (sp / 20f).coerceIn(0.35f, 1.7f)
                    val power = (mass / 10f).pow(0.42f)
                    val hard = (s.r0 / 2f).pow(1.55f)
                    val rate = Tuning.RIP_RATE * close.pow(1.15f) * fast * power / hard
                    val bite = min(s.h, rate * dt)
                    s.h -= bite
                    s.shrink()
                    val food = bite * worth(s)
                    mass += food
                    score += food * 6.0 * mult
                    val k = (bite * 3.2f).coerceAtMost(0.25f)
                    cr += (s.color.r - cr) * k; cg += (s.color.g - cg) * k; cb += (s.color.b - cb) * k
                    if (close > bestRip) { bestRip = close; tornStar = s; s.tearAngle = atan2(dy, dx) }
                    if (s.kind == Kind.GIANT && s.h < s.chunk * 0.25f && s.h > 0.01f) {
                        s.chunk--
                        events += Event(Ev.GIANT_CHUNK, x, y, s.h, s)
                    }
                    if (s.h <= 0.0005f) { burst(s); continue }
                }
            }
            if (g < 0f) {
                if (s.r < swallowSize() && (s.kind != Kind.CINDER || blackHole)) {
                    val left = s.h * worth(s) * 1.1f
                    mass += left
                    s.h = 0f
                    events += Event(Ev.SWALLOW, s.x, s.y, s.r, s, vx, vy)
                    burst(s)
                } else if (safe <= 0f) {
                    hit(s, dx / d, dy / d)
                    if (dead) return
                } else {
                    // still safe from the last hit: slide around the surface
                    val push = -g
                    x += dx / d * push; y += dy / d * push
                    val vr = (vx * dx + vy * dy) / d
                    if (vr < 0f) { vx -= dx / d * vr * 1.6f; vy -= dy / d * vr * 1.6f }
                }
            }
        }
        ripping = bestRip
        radius = Tuning.playerRadius(mass)
        peakMass = max(peakMass, mass)
        if (!blackHole && mass >= Tuning.BLACK_HOLE_MASS) { blackHole = true; events += Event(Ev.EVOLVE, x, y, mass, null) }
        else if (blackHole && mass < Tuning.BLACK_HOLE_LOST) { blackHole = false; events += Event(Ev.DEVOLVE, x, y, mass, null) }
    }

    /** How much mass a whole star holds. */
    fun worth(s: Star) = when (s.kind) {
        Kind.GIANT -> 26f
        Kind.CINDER -> 1f
        else -> 1.45f * s.r0.pow(1.45f)
    }

    private fun chainTime() = max(Tuning.CHAIN_TIME_MIN, Tuning.CHAIN_TIME - 0.12f * chain)

    private fun burst(s: Star) {
        s.dead = true
        calm = false
        chain++
        bestChain = max(bestChain, chain)
        chainLeft = chainTime()
        val oneGo = s.passes == 0 && s === tether
        score += (30.0 + s.r0 * 25.0) * chain * (if (oneGo) 1.5 else 1.0)
        splashes += Splash(s.x, s.y, s.r0, s.color)
        if (s === tether) { release(true) }
        events += Event(Ev.BURST, s.x, s.y, s.r0, s, vx, vy)
        if (s.kind == Kind.GIANT) { warping = s; return }
        ripped++; rippedTotal++
            }

    private var warping: Star? = null

    /** Dead stars hold you for one swing, then fall apart. Nobody gets to park on one. */
    private fun crumble(s: Star, dt: Float) {
        s.h -= dt * 0.62f
        if (s.h > 0f) return
        s.dead = true
        release(false)
        events += Event(Ev.CRUMBLE, s.x, s.y, s.r0, s, vx, vy)
    }

    private fun warp(s: Star) {
        score += 2500.0 * (depth + 1)
        depth++
        galaxy = Galaxies.at(depth)
        ripped = 0
        giant = null
        rippedTotal++
        safe = 3.2f
        mass = min(mass, 62f)
        for (o in stars) if (o !== s && hypot(o.x - x, o.y - y) < 90f) o.dead = true
        events += Event(Ev.WARP, s.x, s.y, depth.toFloat(), s)
        populate(12f)
    }

    private fun hit(s: Star, nx: Float, ny: Float) {
        val before = mass
        mass *= Tuning.HIT_KEEP
        tether = null
        spent = true
        chain = 0
        if (mass < Tuning.HIT_KILL_MASS) { die(false); return }
        safe = 1.1f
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
        if (calm || safe > 0f) return
        val harder = 1f + 0.12f * depth + time * Tuning.HUNGER_GROWS
        var rate = (Tuning.HUNGER_BASE + Tuning.HUNGER_SHARE * mass) * harder
        if (ripping > 0.1f) rate *= 0.35f
        mass -= rate * dt
        if (mass < Tuning.STARVE_MASS) { causeStarved = true; die(true) }
    }

    private fun die(starved: Boolean) {
        dead = true
        causeStarved = starved
        tether = null
        path += PathPoint(x, y, hypot(vx, vy), mass, cr, cg, cb)
        events += Event(Ev.DEATH, x, y, if (starved) 1f else 0f, null, vx, vy)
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
