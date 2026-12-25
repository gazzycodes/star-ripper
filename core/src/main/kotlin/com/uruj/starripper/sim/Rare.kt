package com.uruj.starripper.sim

import java.util.Random
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Things that happen now and then, so a run can be the one you tell someone about. */
enum class Wonder(val title: String, val line: String, val secs: Float, val odds: Int) {
    STARFALL("STARFALL", "Fly into the sparks. Every one feeds you", 10f, 34),
    GOLDEN("A GOLDEN STAR", "Rip it before it gets away: it holds a power", 13f, 26),
    ECLIPSE("ECLIPSE", "Every point counts three times until the light returns", 14f, 24),
    WORMHOLE("A WORMHOLE", "Fly through the blue ring to jump ahead", 12f, 16),
}

/** Decides when a wonder comes, and runs it. */
class Rare(private val s: Sim, seed: Long) {
    private val rnd = Random(seed)
    var now: Wonder? = null; private set
    var left = 0f; private set
    private var nextIn = 34f + 34f * rnd.nextFloat()
    /** In the first flights the sky itself shows early what it can do. */
    private var gift = s.setup.gentle && s.setup.depth == 0
    init { if (gift) nextIn = 15f + 4f * rnd.nextFloat() }
    private var last: Wonder? = null
    private var pour = 0f; private var fall = 0f
    var golden: Star? = null; private set
    /** The wormhole's place and how open it is. */
    var hx = 0f; var hy = 0f; var open = 0f; private set
    var seen = 0; private set
    val eclipse get() = now == Wonder.ECLIPSE

    fun step(dt: Float) {
        if (s.training) return
        val w = now
        if (w == null) {
            if (s.giant != null || s.safe > 0f) return
            nextIn -= dt * (if (Twist.WONDERS in s.galaxy.twists) 3f else 1f)
            if (nextIn <= 0f) { begin(if (gift) Wonder.STARFALL else pick()); gift = false }
            return
        }
        left -= dt
        when (w) {
            Wonder.STARFALL -> { pour += dt * 7.5f; while (pour > 1f && left > 1.5f) { pour -= 1f; spark() } }
            Wonder.GOLDEN -> { val g = golden; if (g == null || g.dead) { end(); return } }
            Wonder.WORMHOLE -> {
                open = min(1f, min((w.secs - left) * 1.4f, left * 1.4f)).coerceAtLeast(0f)
                val dx = hx - s.x; val dy = hy - s.y; val d = hypot(dx, dy).coerceAtLeast(0.01f)
                if (d < 9f && s.tether == null && open > 0.5f) { s.vx += dx / d * 26f * (1f - d / 9f) * dt; s.vy += dy / d * 26f * (1f - d / 9f) * dt }
                if (d < 2.3f && open > 0.4f) { s.jump(); end(); return }
            }
            Wonder.ECLIPSE -> {}
        }
        if (left <= 0f || s.giant != null) end()
    }

    private fun pick(): Wonder {
        val can = Wonder.values().filter { it != last }; var k = rnd.nextInt(can.sumOf { it.odds })
        for (w in can) { if (k < w.odds) return w; k -= w.odds }
        return can.last()
    }

    /** Tests and the picture bench call this too. */
    fun begin(w: Wonder) {
        now = w; last = w; left = w.secs; pour = 0f; seen = seen or (1 shl w.ordinal)
        val go = atan2(s.vy, s.vx); val z = Tuning.viewWidth(s.mass) / 22f
        when (w) {
            Wonder.STARFALL -> fall = go + Math.PI.toFloat() + (rnd.nextFloat() - 0.5f) * 1.6f
            Wonder.GOLDEN -> {
                val a = go + (rnd.nextFloat() - 0.5f) * 0.9f; val d = 19f * z; val t = a + (if (rnd.nextBoolean()) 1.5f else -1.5f)
                golden = Star(s.x + cos(a) * d, s.y + sin(a) * d, 1.7f * z, Kind.SUN, Rgb(1.9f, 1.15f, 0.22f), rnd.nextFloat()).also { it.golden = true; it.drifts = true; it.vx = cos(t) * 4.6f; it.vy = sin(t) * 4.6f; it.fuse = w.secs - 0.5f; s.stars += it }
            }
            Wonder.WORMHOLE -> { val a = go + (rnd.nextFloat() - 0.5f) * 1.2f; hx = s.x + cos(a) * 17f * z; hy = s.y + sin(a) * 17f * z; open = 0f; for (o in s.stars) if (o !== s.tether && hypot(o.x - hx, o.y - hy) < o.r + 5f) o.dead = true }
            Wonder.ECLIPSE -> {}
        }
        s.events += Event(Ev.WONDER, s.x, s.y, w.ordinal.toFloat(), null)
    }

    private fun end() { val w = now ?: return; now = null; golden = null; open = 0f; nextIn = 40f + 45f * rnd.nextFloat(); s.events += Event(Ev.WONDER_ENDS, s.x, s.y, w.ordinal.toFloat(), null) }
    fun stop() { if (now != null) end() }

    private fun spark() {
        val z = Tuning.viewWidth(s.mass) / 22f; val back = 25f * z; val wide = (rnd.nextFloat() - 0.5f) * 30f * z; val v = 9f + 4f * rnd.nextFloat()
        val x = s.x + s.vx * 0.6f - cos(fall) * back - sin(fall) * wide; val y = s.y + s.vy * 0.6f - sin(fall) * back + cos(fall) * wide
        val c = s.galaxy.stars[rnd.nextInt(s.galaxy.stars.size)]
        s.stars += Star(x, y, max(0.26f, s.radius * 0.42f), Kind.SUN, Rgb(c.r * 0.7f + 0.8f, c.g * 0.7f + 0.7f, c.b * 0.7f + 0.6f), rnd.nextFloat()).also { it.shard = true; it.drifts = true; it.age = 2f; it.vx = cos(fall) * v; it.vy = sin(fall) * v }
    }
}
