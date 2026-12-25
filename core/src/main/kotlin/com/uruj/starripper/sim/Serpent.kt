package com.uruj.starripper.sim

import kotlin.math.max
import kotlin.math.min

/**
 * The other hunter. It never aims and never jumps: it swims along the exact path you flew, and gains on you.
 * Every star you break throws it back. Where your path closes into a circle you come up behind it, and whatever you touch of it, you cut.
 */
class Serpent(val most: Int, val seed: Float, /** Seconds of your path between you and its jaws. */ var lag: Float) {
    /** How many pieces it still has behind its head. */
    var life = most
    var age = 0f
    var hurt = 0f
    /** 0 while it is far, 1 when its jaws are about to close. */
    var ready = 0f
    var leaving = false; var gone = 0f
    /** Until it can be cut again. */
    var numb = 0f
    /** Its jaws were heard behind you. It has to come so close first, and that takes a while. */
    var near = false; var nearFor = 0f
    /** Seconds of your path that its body covers. It follows [life] smoothly. */
    var length = 0.1f
    /** How visible it is: it swims up out of your trail, and sinks back into it. */
    val shown get() = min(1f, age / 0.7f) * (1f - gone).coerceIn(0f, 1f)
}

/** Keeps the last seconds of your path, and what swims in it. */
class Trail(private val s: Sim, seed: Long) {
    private val rnd = java.util.Random(seed)
    var it: Serpent? = null; private set
    private var comesIn = 2.5f
    var cuts = 0; private set
    var broken = 0; private set
    var bites = 0; private set
    var shaken = 0; private set

    companion object {
        const val SIZE = 720                 // steps of path that are kept: six seconds
        const val PIECE = 0.26f              // seconds of path one piece covers
        const val WIDE = 0.95f               // half as wide as this, at the start's zoom
        const val START = 2.4f
        const val JAWS = 0.17f               // so close, and they close
        const val NEAR = 0.92f               // from here on you hear it
        const val FREE = 0.42f               // the path right behind you is never touched by you
        const val STAYS = 26f                // then it gives up
        fun pieces(level: Int) = if (level < 9) 2 else if (level < 12) 3 else 4
    }
    private val tx = FloatArray(SIZE); private val ty = FloatArray(SIZE); private var n = 0; private var kept = 0

    /** Where you were [ago] seconds before now. */
    fun x(ago: Float) = at(tx, ago)
    fun y(ago: Float) = at(ty, ago)
    private fun at(a: FloatArray, ago: Float): Float {
        val f = (ago / Tuning.DT).coerceIn(0f, max(0, kept - 2).toFloat()); val i = f.toInt(); val k = f - i
        val p = a[(n - 1 - i + SIZE * 2) % SIZE]; val q = a[(n - 2 - i + SIZE * 2) % SIZE]
        return p + (q - p) * k
    }
    /** For pictures: a serpent on a path made up for it. [at] says where that path was so many seconds ago. */
    fun stage(b: Serpent, at: (Float) -> Pair<Float, Float>) { it = b; b.age = 9f; b.length = b.life * PIECE; kept = SIZE; n = 0; for (i in 0 until SIZE) { val (a, c) = at((SIZE - 1 - i) * Tuning.DT); tx[i] = a; ty[i] = c } }
    /** How much of your path is known. */
    val known get() = kept * Tuning.DT

    fun wide() = WIDE * Tuning.viewWidth(s.mass) / 22f
    fun clear() { it = null; comesIn = max(comesIn, 7f) }
    fun leave() { it?.let { b -> if (!b.leaving) b.leaving = true } }

    fun step(dt: Float) {
        tx[n] = s.x; ty[n] = s.y; n = (n + 1) % SIZE; kept = min(SIZE, kept + 1)
        val level = s.level; val b = it
        if (b == null) {
            val may = if (s.training) s.drill.serpent else level >= Step.SERPENT.level && s.giant == null
            if (!may) return
            comesIn -= dt
            if (comesIn <= 0f && s.safe <= 0f && known > START + 1.5f) {
                it = Serpent(if (s.training) 2 else pieces(level) + (if (s.setup.hard) 1 else 0), rnd.nextFloat(), START)
                s.events += Event(Ev.SERPENT, x(START), y(START), 0f, null)
            }
            return
        }
        b.age += dt; b.hurt = max(0f, b.hurt - dt * 2.5f); b.numb = max(0f, b.numb - dt)
        b.length += (b.life * PIECE - b.length) * (1f - exp(-dt * 7f))
        if (b.leaving) { b.gone += dt * 1.6f; b.lag += dt * 1.5f; b.ready = max(0f, b.ready - dt * 3f); if (b.gone >= 1f) rest(); return }
        if (!s.training && (s.giant != null || b.age > STAYS && b.lag > NEAR)) {
            b.leaving = true; if (s.giant == null) { shaken++; s.shaken(x(b.lag), y(b.lag)) }; return }
        // it gains on you, the quicker the further back it is. With nothing in reach to hold on to, or nothing that could hurt you, it waits
        val idle = s.safe > 0f || s.tether == null && s.target == null
        if (!idle) b.lag -= dt * ((if (s.training) 0.17f else 0.23f + 0.012f * (level - Step.SERPENT.level)).coerceAtMost(0.32f) + max(0f, b.lag - 1.05f) * 0.75f) * (if (b.near && s.tether != null) 0.72f else 1f)          // so close, a star in your hands buys you time: whoever breaks it or swings it round gets away
        b.ready = ((NEAR + 0.25f - b.lag) / (NEAR + 0.25f - JAWS)).coerceIn(0f, 1f)
        if (b.lag < NEAR) { b.nearFor += dt; if (!b.near) { b.near = true; b.nearFor = 0f; s.events += Event(Ev.SERPENT_NEAR, x(b.lag), y(b.lag), 0f, null) } } else if (b.lag > NEAR + 0.2f) { b.near = false; b.nearFor = 0f }
        if (b.lag <= JAWS) {
            bites++; val hx = s.x - x(0.12f); val hy = s.y - y(0.12f)
            b.leaving = true; s.eaten(b, hx, hy); return
        }
        if (b.numb <= 0f && b.age > 0.7f) touch(b)
    }

    /** Whatever you touch of it is cut there, and all behind the cut falls off. */
    private fun touch(b: Serpent) {
        val reach = wide() * 0.8f + s.radius; val end = b.lag + b.length; var t = max(FREE, b.lag)
        while (t <= end) {
            val dx = x(t) - s.x; val dy = y(t) - s.y
            if (dx * dx + dy * dy < reach * reach) { cut(b, ((t - b.lag) / PIECE).toInt().coerceIn(0, b.life - 1), x(t), y(t)); return }
            t += 0.03f
        }
    }

    private fun cut(b: Serpent, left: Int, px: Float, py: Float) {
        val lost = b.life - left; b.life = left; b.hurt = 1f; b.numb = 0.55f; b.lag = min(b.lag + 0.45f, START); cuts++
        s.cut(px, py, lost, left)
        if (left == 0) { broken++; rest(); s.serpentDown(px, py) }
    }
    private fun rest() { it = null; comesIn = if (s.training) 1.2f else (15f - 0.6f * (s.level - Step.SERPENT.level)).coerceAtLeast(8f) }

    /** You broke a star, or tore a piece off one at the last moment: that throws it back. */
    fun thrown(by: Float) { val b = it ?: return; if (b.leaving) return; val was = b.lag; b.lag = min(b.lag + by, START + 0.4f); if (was < NEAR && b.lag >= NEAR) s.events += Event(Ev.SERPENT_BACK, x(b.lag), y(b.lag), 0f, null) }
}
