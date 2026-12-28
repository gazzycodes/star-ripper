package com.uruj.starripper

/**
 * Watches real screen time (never game time, so slow motion can't fool it) and trades sharpness for smoothness, both ways.
 * It never removes an effect. Short stutters are ignored. A drop that doesn't help is taken back, because then the picture was
 * not the reason. When there is room again it sharpens again, and it learns how long to wait so it never swings up and down.
 *
 * On a fast screen about 90 even frames a second are enough. It sharpens only when even the busiest moment of the last minute would
 * have stayed smooth with the sharper picture, so a calm start never sets a sharpness that a crowded sky can't keep.
 * A hot phone, or one held at a slower pace, is never sharpened past the design: there the screen itself hides how little room is left.
 *
 * When less sharpness no longer helps, the screen goes one pace down, first to 90 and only then to 60, because an even pace looks smoother than a
 * fast one that stumbles. That is no sentence for the rest of the run: after a calm while it tries the faster pace again, and each time that
 * was too much it waits three times as long. A hot phone comes back to 90 at most.
 */
class FrameGuard(
    /** The sharpness the picture was designed for. */
    val design: Float,
    /** Where to begin, for example where the last session ended. */
    start: Float = design,
    /** As sharp as it may ever get. */
    val best: Float = (design * 1.30f).coerceAtMost(1f),
) {
    companion object { const val FLOOR = 0.66f; const val STEP = 0.06f; private const val WINDOW = 90 }

    var scale = start.coerceIn(FLOOR, best); private set
    /** The pace the screen is held at, or 0 when it may run as fast as it likes. */
    var cap = 0; private set
    val capped get() = cap != 0
    var fps = 0f; private set
    /** Slowest frame of the last second, in milliseconds. */
    var worst = 0f; private set
    /** The longest average frame of the last minute or so, as it would be at sharpness 1, and how much play it rests on. */
    private var crowd = 0f; private var watched = 0f; private var moved = false
    private var clock = 0f; private var frames = 0; private var peak = 0f

    private var sum = 0f; private var n = 0; private var late = 0; private var skip = 60
    private var heavy = 0                  // heavy windows in a row
    private var held = 0f                  // seconds without a heavy window
    private var good = 0f                  // seconds of smooth play since the last change
    private var wait = 6f                  // seconds of smooth play before trying sharper
    private var sinceRaise = 99f
    private var load = 0f                  // frame time of the heavy windows so far
    private var first = 0f; private var firstScale = 0f; private var drops = 0          // where a series of drops began
    private var excuse = 0f                // seconds in which the screen itself is the slow part
    private var grace = 45f
    private var cappedFor = 0f; private var capFails = 0; private var calm = 0f; private var again = 20f; private var sinceFaster = 999f

    /** Call after a pause, a resize or a new run: the first frames say nothing about the phone. */
    fun settle(frames: Int = 45) { skip = frames; sum = 0f; n = 0; late = 0 }

    /** Call when a run begins: a phone that has cooled down gets another chance at its full speed. */
    fun fresh() {
        if (capped && cappedFor > 60f && capFails < 3) { cap = 0; cappedFor = 0f; good = 0f; heavy = 0; moved = true }
        if (again > 60f) again = 60f; calm = 0f
        if (wait > 24f) wait = 24f
        if (scale > design) { scale = design; moved = true }          // each run begins at the design and earns more
        good = 0f; watched = 0f; settle()
    }

    /** [quiet] says a change would not be noticed now. Returns true when [scale] or [capped] changed. */
    fun frame(real: Float, refresh: Float, playing: Boolean, quiet: Boolean = false, hot: Boolean = false): Boolean {
        clock += real; frames++; if (real > peak) peak = real
        if (clock >= 1f) { fps = frames / clock; worst = peak * 1000f; clock = 0f; frames = 0; peak = 0f }
        if (moved) { moved = false; return true }
        if (!playing || real > 0.25f) return false
        if (capped) { cappedFor += real; calm += real }
        sinceFaster += real; sinceRaise += real; excuse -= real
        if (skip > 0) { skip--; return false }
        val hz = if (excuse > 0f) minOf(60f, refresh) else if (capped) minOf(cap.toFloat(), refresh) else refresh.coerceIn(50f, 125f)
        val target = 1f / hz
        sum += real; n++
        if (real > target * 1.45f) late++
        if (n < WINDOW) return false
        val lean = hz > 75f
        val avg = sum / n; val bad = avg > target * (if (hz > 100f) 1.36f else if (lean) 1.22f else 1.16f) && late > n / 6
        val span = sum; val share = late.toFloat() / n
        sum = 0f; n = 0; late = 0
        crowd = maxOf(crowd * kotlin.math.exp(-span / 60f), avg / part(scale)); watched += span

        if (bad) {
            good = 0f; held = 0f; calm = 0f; heavy++; load += avg
            val patience = if (avg > target * 1.7f) 2 else 3
            if (heavy < patience) return false
            val slow = load / heavy; heavy = 0; load = 0f
            if (!hot && drops >= 2 && slow > first * 0.985f) {          // a third fewer pixels and hardly a faster frame: something else holds it back, most likely the screen's own rate or the processor
                scale = firstScale; drops = 0; excuse = grace; grace = (grace * 3f).coerceAtMost(600f)
                settle(); return true
            }
            if (drops == 0) { first = slow; firstScale = scale }
            if (sinceRaise < 16f) wait = (wait * 2f).coerceAtMost(120f)      // that raise was too much for this phone right now
            sinceRaise = 99f
            if (sinceFaster < 25f) { again = (again * 3f).coerceAtMost(600f); sinceFaster = 999f; return slower() }      // the faster pace was too much: back at once, before anything gets softer for it
            if (scale > FLOOR + 0.01f) {
                val to = (scale - (if (avg > target * 1.75f) STEP * 2 else STEP)).coerceAtLeast(FLOOR)
                scale = to; drops++; settle(30); return true
            }
            return slower(refresh)
        }
        heavy = 0; load = 0f
        held += span; if (held > 8f) drops = 0          // it held: the drops were worth it
        if (if (hz > 100f) avg > target * 1.22f || share > 0.30f else if (lean) avg > target * 1.10f || share > 0.20f else share > 0.08f) return false     // smooth enough to stay, not smooth enough to ask for more
        good += span
        if (capped && calm > again && quiet && !(hot && cap >= 90)) { cap = if (cap < 90) 90 else 0; calm = 0f; cappedFor = 0f; sinceFaster = 0f; good = 0f; settle(60); return true }
        val most = if (hot || capped || !lean) design else best
        if (scale >= most - 0.005f || excuse > 0f && scale >= firstScale - 0.005f) return false          // what cannot be blamed on the picture is no reason to make it heavier either
        val need = if (scale >= design - 0.005f) wait * 3f else wait
        if (good < need || !(quiet || good > need * 1.8f)) return false
        val to = (scale + STEP).let { if (scale < design && it > design - 0.03f) design else it }.coerceAtMost(most)
        if (lean && to - scale > 0.03f && (crowd * part(to) > target * (if (hz > 100f) 1.30f else 1.14f) || to > design && watched < 25f)) return false
        scale = to
        good = 0f; sinceRaise = 0f; settle(30)
        return true
    }

    private fun slower(refresh: Float = 120f): Boolean {
        val to = if (cap == 0 && refresh > 95f) 90 else if (cap != 60 && refresh > 75f) 60 else return false
        drops = 0; cap = to; cappedFor = 0f; calm = 0f; capFails++; scale = if (to == 60) design else minOf(design, scale + STEP); settle(80); return true
    }

    /** What a frame costs at sharpness [s], next to one at 1: about a third of it is the same at any sharpness. */
    private fun part(s: Float) = 0.34f + 0.66f * s * s
}
