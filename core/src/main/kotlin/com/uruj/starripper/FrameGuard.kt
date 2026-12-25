package com.uruj.starripper

/**
 * Watches real screen time (never game time, so slow motion can't fool it) and trades sharpness for smoothness, both ways.
 * It never removes an effect. Short stutters are ignored. A drop that doesn't help is taken back, because then the picture was
 * not the reason. When there is room again it sharpens again, and it learns how long to wait so it never swings up and down.
 *
 * On a fast screen it leans toward the picture: 90 even frames a second look as smooth as 115, but a softer picture is seen at
 * once. Only a phone that is getting hot is asked for its full pace.
 */
class FrameGuard(
    /** The sharpness the picture was designed for. */
    val design: Float,
    /** Where to begin, for example where the last session ended. */
    start: Float = design,
    /** As sharp as it may ever get. */
    val best: Float = (design * 1.30f).coerceAtMost(1f),
) {
    companion object { const val FLOOR = 0.62f; const val STEP = 0.06f; private const val WINDOW = 90 }

    var scale = start.coerceIn(FLOOR, best); private set
    var capped = false; private set
    var fps = 0f; private set
    /** Slowest frame of the last second, in milliseconds. */
    var worst = 0f; private set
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
    private var cappedFor = 0f; private var capFails = 0

    /** Call after a pause, a resize or a new run: the first frames say nothing about the phone. */
    fun settle(frames: Int = 45) { skip = frames; sum = 0f; n = 0; late = 0 }

    /** Call when a run begins: a phone that has cooled down gets another chance at its full speed. */
    fun fresh() {
        if (capped && cappedFor > 60f && capFails < 3) { capped = false; cappedFor = 0f; good = 0f; heavy = 0 }
        if (wait > 24f) wait = 24f
        settle()
    }

    /** [quiet] says a change would not be noticed now. Returns true when [scale] or [capped] changed. */
    fun frame(real: Float, refresh: Float, playing: Boolean, quiet: Boolean = false, hot: Boolean = false): Boolean {
        clock += real; frames++; if (real > peak) peak = real
        if (clock >= 1f) { fps = frames / clock; worst = peak * 1000f; clock = 0f; frames = 0; peak = 0f }
        if (!playing || real > 0.25f) return false
        if (capped) cappedFor += real
        sinceRaise += real; excuse -= real
        if (skip > 0) { skip--; return false }
        val hz = if (capped || excuse > 0f) minOf(60f, refresh) else refresh.coerceIn(50f, 125f)
        val target = 1f / hz
        sum += real; n++
        if (real > target * 1.45f) late++
        if (n < WINDOW) return false
        val lean = hz > 75f && !hot
        val avg = sum / n; val bad = avg > target * (if (lean) 1.36f else 1.16f) && late > n / 6
        val span = sum; val share = late.toFloat() / n
        sum = 0f; n = 0; late = 0

        if (bad) {
            good = 0f; held = 0f; heavy++; load += avg
            val patience = if (avg > target * 1.7f) 2 else if (lean && avg < target * 1.5f) 7 else 3          // a short crowded moment is no reason for a softer picture
            if (heavy < patience) return false
            val slow = load / heavy; heavy = 0; load = 0f
            if (!hot && drops >= 2 && slow > first * 0.95f) {          // a third fewer pixels and hardly a faster frame: something else holds it back, most likely the screen's own rate or the processor
                scale = firstScale; drops = 0; excuse = grace; grace = (grace * 3f).coerceAtMost(600f)
                settle(); return true
            }
            if (drops == 0) { first = slow; firstScale = scale }
            if (sinceRaise < 16f) wait = (wait * 2f).coerceAtMost(120f)      // that raise was too much for this phone right now
            sinceRaise = 99f
            if (scale > FLOOR + 0.01f) {
                val to = (scale - (if (avg > target * 1.75f) STEP * 2 else STEP)).coerceAtLeast(FLOOR)
                scale = to; drops++; settle(30); return true
            }
            if (!capped && refresh > 75f) { drops = 0; capped = true; cappedFor = 0f; capFails++; scale = design; settle(80); return true }
            return false
        }
        heavy = 0; load = 0f
        held += span; if (held > 8f) drops = 0          // it held: the drops were worth it
        if (if (lean) avg > target * 1.22f || share > 0.30f else share > 0.08f) return false     // smooth enough to stay, not smooth enough to ask for more
        good += span
        if (scale >= best - 0.005f || excuse > 0f && scale >= firstScale - 0.005f) return false          // what cannot be blamed on the picture is no reason to make it heavier either
        val need = if (scale >= design - 0.005f) wait * (if (lean) 2f else 3f) else wait
        if (good < need || !(quiet || good > need * 1.8f)) return false
        scale = (scale + STEP).let { if (scale < design && it > design) design else it }.coerceAtMost(best)
        good = 0f; sinceRaise = 0f; settle(30)
        return true
    }
}
