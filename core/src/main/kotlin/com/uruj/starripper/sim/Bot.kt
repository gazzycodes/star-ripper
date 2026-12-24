package com.uruj.starripper.sim

import java.util.Random
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/** The ways people really press. Each sees only what the screen shows, and sees it late. */
enum class Thumb {
    /** Presses and never lets go until the star is gone. */
    HOLDER,
    /** Quick little taps, no patience. */
    TAPPER,
    /** Understands the ring, reacts slowly, and misses the cue now and then. */
    LATE,
    /** A strong player, set to match a real one (135,505 in 2:18 on build 4): rarely crashes, but plays safe and often lets go early. */
    KEEN,
    /** Lets go when the cue comes. */
    AVERAGE,
    /** Reads the ring and aims for the last moment. */
    SHARP,
}

class Bot(seed: Long, val thumb: Thumb, /** How often it takes the wild way. */ val bold: Float = 0.5f) {
    constructor(seed: Long, skill: Float) : this(seed, if (skill >= 0.8f) Thumb.SHARP else if (skill >= 0.4f) Thumb.AVERAGE else Thumb.LATE)

    private val rnd = Random(seed)
    private var down = false
    private var wait = 0.4f
    private var since = 0f
    private var cueAt = -1f
    private var react = 0f
    private var goal = 0f; private var minds = false
    private var had: Star? = null
    private var alarm = -1f
    private var aimed: Hunter? = null; private var jumpIn = 0f

    /** What a press or release decided now looks like at the glass. */
    fun press(s: Sim): Boolean {
        val dt = Tuning.DT
        if (s.offer != null) { s.choose(rnd.nextInt(s.offer!!.size)); down = false; wait = 0.5f; return false }
        if (s.finale) { if (waits) return false; s.flyOn(true); down = false; wait = 0.5f; return false }
        if (s.routes != null) { s.take(if (rnd.nextFloat() < bold) 1 else 0); down = false; wait = 0.5f; return false }
        since += dt
        // a hunter's line has frozen: whoever sees it changes what they are doing
        val h = if (thumb == Thumb.HOLDER || thumb == Thumb.TAPPER) null else s.pack.all.firstOrNull { it.locked }
        if (h == null) aimed = null
        else if (h !== aimed) { aimed = h; jumpIn = if (rnd.nextFloat() < (when (thumb) { Thumb.LATE -> 0.35f; Thumb.KEEN -> 0.5f; Thumb.AVERAGE -> 0.6f; else -> 0.8f })) (if (thumb == Thumb.LATE) 0.38f else 0.27f) + 0.06f * g() else 99f }
        else if (jumpIn > -90f) { jumpIn -= dt; if (jumpIn <= 0f) { jumpIn = -99f; if (s.tether?.kind != Kind.GIANT) { down = !down; since = 0f; cueAt = -1f; had = null; wait = 0.25f; if (down) plan(); return down } } }
        // something lit up red in the way: grab the marked star instead of flying into it
        if (s.fear > 8f || s.tether != null) alarm = -1f
        else if (alarm < 0f) alarm = if (thumb == Thumb.HOLDER || thumb == Thumb.TAPPER || rnd.nextFloat() < (when (thumb) { Thumb.LATE -> 0.5f; Thumb.KEEN -> 0.35f; Thumb.AVERAGE -> 0.25f; else -> 0.1f })) 99f else (if (thumb == Thumb.LATE) 0.45f else if (thumb == Thumb.KEEN) 0.38f else 0.28f) + 0.07f * g()
        else if (alarm < 90f) { alarm -= dt; if (alarm <= 0f && !down) wait = 0f }
        if (!down) {
            wait -= dt
            val t = s.target
            if (wait <= 0f && t != null && willing(s, t)) { down = true; since = 0f; cueAt = -1f; had = null; plan() }
            return down
        }
        val t = s.tether
        if (t != null) had = t
        val up = when {
            had != null && t == null -> since > 0.05f                    // the star is gone, the thumb notices
            thumb == Thumb.HOLDER -> since > 4f
            thumb == Thumb.TAPPER -> since > goal
            t == null -> since > 0.8f
            else -> letGo(s, dt)
        }
        if (up) { down = false; wait = when (thumb) { Thumb.TAPPER -> 0.10f + 0.12f * rnd.nextFloat(); Thumb.HOLDER -> 0.18f; Thumb.LATE, Thumb.KEEN -> 0.22f + 0.25f * rnd.nextFloat(); Thumb.AVERAGE -> 0.12f + 0.18f * rnd.nextFloat(); Thumb.SHARP -> 0.05f + 0.10f * rnd.nextFloat() } }
        return down
    }

    private fun plan() {
        react = when (thumb) { Thumb.LATE -> 0.40f + 0.09f * g(); Thumb.KEEN -> 0.36f + 0.10f * g(); Thumb.AVERAGE -> 0.27f + 0.06f * g(); else -> 0.2f }
        if (rnd.nextFloat() < (if (thumb == Thumb.KEEN) KEEN_SLIPS else if (thumb == Thumb.LATE) 0.12f else if (thumb == Thumb.AVERAGE) 0.05f else 0.015f)) react += 0.5f          // wasn't looking
        minds = rnd.nextFloat() < (when (thumb) { Thumb.LATE -> 0.3f; Thumb.KEEN -> 0.6f; Thumb.AVERAGE -> 0.6f; else -> 0.9f })
        goal = when (thumb) { Thumb.TAPPER -> 0.10f + 0.14f * rnd.nextFloat(); Thumb.SHARP -> 0.10f + 0.055f * g(); Thumb.KEEN -> if (rnd.nextFloat() < 0.5f) 0.30f + 0.6f * rnd.nextFloat() else 0f; else -> 0f }
    }

    private fun letGo(s: Sim, dt: Float): Boolean {
        if (thumb == Thumb.SHARP && react < 0.5f) return s.danger < goal.coerceAtLeast(-0.02f) || (s.danger < 0.14f && goal < 0.02f)
        val wait = s.badFling && s.danger > 0.45f && minds          // the dots are red: not now
        if (thumb == Thumb.KEEN && goal > 0f && s.danger < goal && !wait) return true
        if (s.danger <= s.now && cueAt < 0f) cueAt = 0f
        if (cueAt >= 0f) { cueAt += dt; if (cueAt >= react) return true }
        return false
    }

    private fun willing(s: Sim, t: Star): Boolean {
        if (thumb == Thumb.HOLDER || thumb == Thumb.TAPPER) return true
        if (t.ghost && t.ghostClock > Tuning.GHOST_LIT - 0.8f && thumb != Thumb.LATE) return false
        if (t.beams && (t.beamFire || t.beamWarn) && thumb != Thumb.LATE) return false
        if (t.burning && t.fuse < 0.8f && thumb != Thumb.LATE) return false
        if (t.kind == Kind.CINDER && thumb == Thumb.SHARP) {
            val a = atan2(s.vy, s.vx)
            if (s.stars.any { it !== t && !it.dead && it.kind == Kind.SUN && hypot(it.x - s.x, it.y - s.y) < 28f && abs(Sim.wrap(atan2(it.y - s.y, it.x - s.x) - a)) < 0.4f }) return false
        }
        return true
    }

    /** Tests that want to answer the end of the journey themselves. */
    var waits = false
    companion object { @JvmField var KEEN_SLIPS = 0.05f }

    private fun g() = rnd.nextGaussian().toFloat()
}
