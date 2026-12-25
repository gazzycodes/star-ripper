package com.uruj.starripper.sim

import java.util.Random
import kotlin.math.max
import kotlin.math.min

/** One hunter. It circles you, stops to aim, lunges along the line it showed you, and is helpless for a moment after. */
class Hunter(var x: Float, var y: Float, var r: Float, val most: Int, val seed: Float) {
    enum class Mood { STALK, AIM, LUNGE, TIRED, LEAVE }
    var vx = 0f; var vy = 0f
    var life = most
    var mood = Mood.STALK
    /** Seconds in this mood. */
    var clock = 0f
    /** Until it can be bumped again. */
    var bumped = 0f
    /** Helpless, and whoever flies into it hurts it. */
    val open get() = mood == Mood.TIRED && clock > 0.12f && hurt <= 0f && life > 0
    /** 1 when it has just opened, 0 when it closes. */
    val openLeft get() = if (mood == Mood.TIRED) (1f - clock / rest).coerceIn(0f, 1f) else 0f
    /** How long it lies helpless this time. */
    var rest = 1f
    var cool = 1.6f
    /** Where it looks, and while aiming where it will go. */
    var look = 0f
    /** 0 to 1, how close the lunge is. */
    var ready = 0f
    var age = 0f
    var hurt = 0f
    /** The line stands still now: change what you are doing. */
    var locked = false
    /** How close its jaws came this time. */
    var near = 99f
    /** How long it aims this time. */
    var long = 1f
    fun turn(m: Mood) { mood = m; clock = 0f; locked = false; if (m == Mood.LUNGE) near = 99f }
}

/** Everything that hunts you. Kept apart from the stars, because nothing about it is food. */
class Pack(private val s: Sim, seed: Long) {
    private val rnd = Random(seed)
    val all = ArrayList<Hunter>()
    private var backIn = 0.5f
    /** Seconds since your last star: the longer you wait, the bolder it gets. */
    private var idle = 0f
    var broken = 0; private set
    var bites = 0; private set

    companion object {
        const val SIZE = 1.55f
        const val REACH = 14f             // it aims from here
        const val LUNGE = 37f
        const val JAWS = 0.95f            // wide open while it lunges
        const val LUNGE_TIME = 0.50f
        const val LOCK = 0.58f            // the line stands still this long before it goes
        const val TIRED = 1.35f           // helpless for this long after a lunge
        /** What hurt it. */
        const val BURST = 0; const val CRASH = 1; const val RAM = 2
        /** How hard you draw in a hunter that lies open. */
        const val PULL = 26f
        const val BLAST = 2.8f            // a star bursting this close to it, beyond its own size, breaks it
    }
    fun aimTime(level: Int) = (1.10f - 0.045f * level).coerceAtLeast(0.70f)

    fun clear() { all.clear(); backIn = max(backIn, 5f) }
    /** They keep away from giants, and from nobody else. */
    fun leave() { for (h in all) if (h.mood != Hunter.Mood.LEAVE) h.turn(Hunter.Mood.LEAVE) }

    private fun scale() = Tuning.viewWidth(s.mass) / 22f

    fun step(dt: Float) {
        val level = s.level
        idle += dt
        val most = if (s.training) (if (s.drill.hunter) 1 else 0) else if (s.giant != null && level < Step.PACK.level) 0 else max(0, Heat.hunters(level) + (if (Twist.HUNTED in s.galaxy.twists) 1 else 0) - (if (s.trail.it != null && level < 8) 1 else 0))          // at first the serpent comes alone
        if (all.count { it.mood != Hunter.Mood.LEAVE } < most) {
            backIn -= dt
            if (backIn <= 0f && s.safe <= 0f) {
                val z = scale(); val a = atan2(-s.vy, -s.vx) + (rnd.nextFloat() - 0.5f) * 2.4f; val d = 27f * z
                all += Hunter(s.x + cos(a) * d, s.y + sin(a) * d, SIZE * z, if (s.training) 1 else Heat.hunterLife(level) + (if (s.setup.hard) 1 else 0), rnd.nextFloat())
                backIn = 4f
                s.events += Event(Ev.HUNTER, s.x + cos(a) * d, s.y + sin(a) * d, 0f, null)
            }
        } else if (most == 0 && all.isNotEmpty()) leave()
        var i = 0
        while (i < all.size) { val h = all[i]; if (move(h, dt, level)) i++ else all.removeAt(i); if (s.dead) return }
    }

    /** False when it is gone. */
    private fun move(h: Hunter, dt: Float, level: Int): Boolean {
        h.clock += dt; h.age += dt; h.cool -= dt; h.hurt = max(0f, h.hurt - dt * 2.5f); h.bumped = max(0f, h.bumped - dt)
        val z = scale(); h.r += (SIZE * z - h.r) * min(1f, dt)
        val dx = s.x - h.x; val dy = s.y - h.y; val d = hypot(dx, dy).coerceAtLeast(0.01f)
        val bold = (1f + 0.035f * (level - 3) + ((idle - 2.5f) / 5f).coerceIn(0f, 0.6f)).coerceAtLeast(0.9f)
        when (h.mood) {
            Hunter.Mood.STALK -> {
                h.ready = max(0f, h.ready - dt * 3f)
                val keep = 9.5f * z
                val fast = ((11.5f + 0.35f * level) * bold + ((d - 15f * z) * 1.4f).coerceIn(0f, 17f)) * z
                // round you, not at you: it takes a side and holds it
                val side = if (h.seed < 0.5f) 1f else -1f; val pull = ((d - keep) / (4f * z)).coerceIn(-1f, 1f)
                val wx = dx / d * pull - dy / d * side * (1f - kotlin.math.abs(pull)) * 0.7f; val wy = dy / d * pull + dx / d * side * (1f - kotlin.math.abs(pull)) * 0.7f
                val k = 1f - exp(-dt * 2.6f)
                h.vx += (wx * fast - h.vx) * k; h.vy += (wy * fast - h.vy) * k
                gaze(h, atan2(dy, dx), dt, 7f)
                if (d < REACH * z && h.cool <= 0f && s.safe <= 0f && h.age > 1f && open(h, dx / d, dy / d, d)) { h.turn(Hunter.Mood.AIM); h.long = if (s.training) 1.15f else aimTime(level); s.events += Event(Ev.HUNTER_AIMS, h.x, h.y, 0f, null) }
            }
            Hunter.Mood.AIM -> {
                val long = h.long; val k = exp(-dt * 6f); h.vx *= k; h.vy *= k
                h.ready = min(1f, h.clock / long)
                val left = long - h.clock
                if (left > LOCK) {        // it learns to aim ahead of you
                    val lead = (if (s.training) 0f else (0.40f + 0.08f * (level - 3)).coerceIn(0f, 1f)) * (left + d / (LUNGE * z) * 0.8f)
                    val o = s.tether
                    if (o != null) {      // you go round: so does its aim
                        val rx = s.x - o.x; val ry = s.y - o.y; val rr = (rx * rx + ry * ry).coerceAtLeast(0.1f)
                        val w = (rx * (s.vy - o.vy) - ry * (s.vx - o.vx)) / rr * lead; val c = cos(w); val n = sin(w)
                        gaze(h, atan2(o.y + rx * n + ry * c - h.y, o.x + rx * c - ry * n - h.x), dt, 16f)
                    } else gaze(h, atan2(dy + s.vy * lead, dx + s.vx * lead), dt, 16f)
                    if (left - dt <= LOCK && s.tether == null && s.target == null && h.clock < 3f) h.long += dt          // nothing in reach to hold on to: it isn't sporting to jump now
                } else if (!h.locked) { h.locked = true; h.look += way(h, z); s.events += Event(Ev.HUNTER_LOCKS, h.x, h.y, 0f, null) }
                if (left <= 0f) { h.vx = cos(h.look) * LUNGE * z; h.vy = sin(h.look) * LUNGE * z; h.turn(Hunter.Mood.LUNGE); s.events += Event(Ev.HUNTER_LUNGES, h.x, h.y, 0f, null, h.vx, h.vy) }
            }
            Hunter.Mood.LUNGE -> {
                h.ready = 1f
                for (j in s.stars.indices) {
                    val o = s.stars[j]
                    if (o.dead || !o.lit || o.kind == Kind.COMET || o.kind == Kind.WELL || o.shard || hypot(o.x - h.x, o.y - h.y) > o.r + h.r * 0.42f) continue
                    val a = atan2(h.y - o.y, h.x - o.x); h.vx = cos(a) * 9f; h.vy = sin(a) * 9f
                    wound(h, 2.1f, CRASH); break
                }
                if (h.mood == Hunter.Mood.LUNGE && h.clock > LUNGE_TIME) {
                    if ((h.near < 2.2f * z || s.training) && s.safe <= 0f) s.dodged(h)
                    h.vx *= 0.35f; h.vy *= 0.35f; h.turn(Hunter.Mood.TIRED); h.rest = if (s.training) TIRED * 1.7f else TIRED }
            }
            Hunter.Mood.TIRED -> {
                h.ready = max(0f, h.ready - dt * 4f)
                val k = exp(-dt * 2.6f); h.vx *= k; h.vy *= k
                if (h.open && d < REACH * z) { val p = PULL * z * dt; h.vx += dx / d * p; h.vy += dy / d * p }          // helpless things fall towards you
                if (h.clock > h.rest) { h.cool = (1.35f / bold).coerceAtLeast(0.5f); h.turn(Hunter.Mood.STALK) }
            }
            Hunter.Mood.LEAVE -> {
                h.ready = 0f
                val k = 1f - exp(-dt * 3f); h.vx += (-dx / d * 25f * z - h.vx) * k; h.vy += (-dy / d * 25f * z - h.vy) * k; gaze(h, atan2(h.vy, h.vx), dt, 6f)
                if (d > 34f * z || h.clock > 5f) return false
            }
        }
        h.x += h.vx * dt; h.y += h.vy * dt
        if (h.life <= 0) return false
        // touching it
        val gap = hypot(s.x - h.x, s.y - h.y) - h.r * (if (h.mood == Hunter.Mood.LUNGE) JAWS else 0.65f) - s.radius
        if (h.mood == Hunter.Mood.LUNGE) h.near = min(h.near, gap)
        if (gap < 0f) when {
            h.open -> wound(h, 1.0f, RAM)          // helpless: now you are the hunter
            h.mood == Hunter.Mood.LUNGE && s.safe <= 0f -> { bites++; h.turn(Hunter.Mood.LEAVE); backIn = 6f; s.bitten(h) }
            h.mood != Hunter.Mood.TIRED && !(h.mood == Hunter.Mood.LEAVE && s.safe > 0f) && h.bumped <= 0f -> {          // its hide holds: it is knocked aside, and that is all
                h.bumped = 0.6f; val q = hypot(h.x - s.x, h.y - s.y).coerceAtLeast(0.01f); val ux = (h.x - s.x) / q; val uy = (h.y - s.y) / q
                if (h.mood == Hunter.Mood.AIM && !h.locked) { h.turn(Hunter.Mood.STALK); h.cool = 1f }          // knocked off its aim: it has to start again
                if (h.mood != Hunter.Mood.LUNGE) { h.vx += ux * 15f; h.vy += uy * 15f }
                s.events += Event(Ev.CLANG, h.x - ux * h.r * 0.7f, h.y - uy * h.r * 0.7f, if (h.mood == Hunter.Mood.LUNGE) 1f else 0f, null, ux, uy)
            }
        }
        return h.life > 0
    }

    private val keep = FloatArray(66); private val swap = FloatArray(66); private val soon = FloatArray(66)
    private fun meets(h: Hunter, a: Float, p: FloatArray, more: Float, z: Float): Boolean {
        val r = h.r * JAWS + s.radius + more; val ux = cos(a) * LUNGE * z; val uy = sin(a) * LUNGE * z
        for (i in 0 until p.size / 2) { val t = (i + 1) / 30f - LOCK; if (t < 0f || t > LUNGE_TIME) continue; if (hypot(h.x + ux * t - p[i * 2], h.y + uy * t - p[i * 2 + 1]) < r) return true }
        return false
    }
    /** "Change what you do" has to be true: if the line would catch you either way, it turns until the other way is open. */
    private fun way(h: Hunter, z: Float): Float {
        s.foretell(swap, 0.44f); s.foretell(soon, 0.20f); s.foretell(keep)
        fun shut(a: Float) = (if (meets(h, a, swap, 0.7f, z)) 1 else 0) + (if (meets(h, a, soon, 0.7f, z)) 1 else 0)
        val now = shut(h.look); if (now == 0) return 0f
        var best = 0f; var cost = now * 10f + (if (meets(h, h.look, keep, 0f, z)) 0f else 3f)
        for (i in 1..14) for (g in -1..1 step 2) { val a = g * i * 0.05f; val c = shut(h.look + a) * 10f + (if (meets(h, h.look + a, keep, 0f, z)) 0f else 3f) + i * 0.1f; if (c < cost) { cost = c; best = a } }
        return best
    }

    /** Nothing between it and you. It doesn't throw itself at a wall: you have to put the wall there. */
    private fun open(h: Hunter, ux: Float, uy: Float, d: Float): Boolean {
        for (j in s.stars.indices) {
            val o = s.stars[j]
            if (o.dead || !o.lit || o.shard || o.kind == Kind.COMET || o.kind == Kind.WELL) continue
            val ox = o.x - h.x; val oy = o.y - h.y; val along = ox * ux + oy * uy
            if (along < 0f || along > d) continue
            if (kotlin.math.abs(ox * uy - oy * ux) < o.r + h.r * 0.45f) return false
        }
        return true
    }

    private fun gaze(h: Hunter, to: Float, dt: Float, k: Float) { h.look = Sim.wrap(h.look + Sim.wrap(to - h.look) * (1f - exp(-dt * k))) }

    private fun wound(h: Hunter, stun: Float, how: Int) {
        h.life--; h.hurt = 1f; h.turn(Hunter.Mood.TIRED); h.rest = max(TIRED, stun); h.clock = h.rest - stun
        if (h.life > 0) { s.events += Event(Ev.HUNTER_HURT, h.x, h.y, how.toFloat(), null, h.vx, h.vy, h.life); return }
        broken++; backIn = (17f - 0.7f * s.level).coerceAtLeast(6f)
        s.hunterDown(h, how)
    }

    /** A star burst or burned out here. */
    fun blast(x: Float, y: Float, reach: Float) {
        idle = 0f
        for (h in all) if (h.life > 0 && h.mood != Hunter.Mood.LEAVE && hypot(h.x - x, h.y - y) < reach * scale() + h.r) {
            val a = atan2(h.y - y, h.x - x); h.vx = cos(a) * 16f; h.vy = sin(a) * 16f; wound(h, TIRED, BURST)
        }
    }
}
