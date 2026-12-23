package com.uruj.starripper

/**
 * Watches real screen time (never game time, so slow motion can't fool it) and trades a little sharpness for smoothness.
 * It never removes an effect. If the sharpness floor isn't enough at the screen's top speed, it settles for a steady 60.
 */
class FrameGuard(start: Float) {
    var scale = start; private set
    var capped = false; private set
    var fps = 0f; private set
    /** Slowest frame of the last second, in milliseconds. */
    var worst = 0f; private set
    private var sum = 0f; private var n = 0; private var late = 0; private var skip = 60
    private var clock = 0f; private var frames = 0; private var peak = 0f

    /** Call after a pause, a resize or a new run: the first frames say nothing about the phone. */
    fun settle(frames: Int = 60) { skip = frames; sum = 0f; n = 0; late = 0 }

    /** Returns true when [scale] or [capped] changed. */
    fun frame(real: Float, refresh: Float, playing: Boolean): Boolean {
        clock += real; frames++; if (real > peak) peak = real
        if (clock >= 1f) { fps = frames / clock; worst = peak * 1000f; clock = 0f; frames = 0; peak = 0f }
        if (!playing || real > 0.25f) return false
        if (skip > 0) { skip--; return false }
        val target = 1f / (if (capped) 60f else refresh.coerceIn(50f, 125f))
        sum += real; n++
        if (real > target * 1.45f) late++
        if (n < 120) return false
        val avg = sum / n; val bad = late > n / 7 || avg > target * 1.22f
        sum = 0f; n = 0; late = 0
        if (!bad) return false
        if (scale > 0.60f) { scale = (scale - 0.07f).coerceAtLeast(0.58f); settle(40); return true }
        if (!capped && refresh > 75f) { capped = true; scale = 0.78f; settle(80); return true }
        return false
    }
}
