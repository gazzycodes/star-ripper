package com.uruj.starripper.desktop

import com.uruj.starripper.sim.*

/** Bots play many runs and print how long they live, how often they grow into a black hole, and why they die. */
object Balance {
    @JvmStatic fun main(a: Array<String>) {
        if (a.getOrNull(0) == "trace") return trace(a[1].toFloat(), a.getOrNull(2)?.toLong() ?: 5L)
        val n = a.getOrNull(0)?.toInt() ?: 300
        println("skill  secs(p25/p50/p75/p90)   hole%  hole@s  warp%  starved%  stars/s  bestChain  score50  flightShare  avgHold")
        for (skill in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
            val t = ArrayList<Float>(); val sc = ArrayList<Double>(); var hole = 0; var warps = 0; var starved = 0
            var stars = 0; var secs = 0f; var ch = 0; val holeAt = ArrayList<Float>(); var fly = 0L; var steps = 0L; var holds = 0L; var latches = 0L
            for (i in 0 until n) {
                val s = Sim(i * 7919L + 13); val b = Bot(i.toLong(), skill); var h = false
                while (!s.dead && s.time < 600f) {
                    s.step(b.press(s)); steps++
                    if (s.tether == null) fly++ else holds++
                    for (e in s.events) { if (e.type == Ev.EVOLVE && !h) { h = true; holeAt += s.time }; if (e.type == Ev.LATCH) latches++ }
                    s.events.clear()
                    check(s.x.isFinite() && s.vx.isFinite() && s.mass.isFinite())
                }
                t += s.time; sc += s.score; if (h) hole++; if (s.depth > 0) warps++; if (s.causeStarved) starved++
                stars += s.rippedTotal; secs += s.time; ch += s.bestChain
            }
            t.sort(); sc.sort(); holeAt.sort()
            fun q(p: Float) = t[(t.size * p).toInt().coerceAtMost(t.size - 1)]
            println("%.2f   %5.0f %5.0f %5.0f %5.0f       %4d  %5.0f   %4d   %4d     %.2f     %5.1f   %8.0f   %.2f   %.2f".format(skill, q(.25f), q(.5f), q(.75f), q(.9f),
                hole * 100 / n, holeAt.getOrElse(holeAt.size / 2) { 0f }, warps * 100 / n, starved * 100 / n, stars / secs, ch.toFloat() / n, sc[sc.size / 2],
                fly.toFloat() / steps, holds * Tuning.DT / latches.coerceAtLeast(1)))
        }
    }

    private fun trace(skill: Float, seed: Long) {
        val s = Sim(seed); val b = Bot(seed, skill); var next = 0f; val log = StringBuilder(); var hits = 0; var skims = 0
        while (!s.dead && s.time < 300f) {
            s.step(b.press(s))
            for (e in s.events) when (e.type) {
                Ev.HIT -> hits++; Ev.SKIM -> skims++
                Ev.BURST -> log.append(" %.1fs:R%.1f/p%d".format(s.time, e.star!!.r0, e.star!!.passes))
                Ev.EVOLVE, Ev.DEVOLVE, Ev.GIANT_WAKES, Ev.GIANT_CHUNK, Ev.WARP, Ev.DEATH -> log.append(" [%s]".format(e.type))
                else -> {}
            }
            s.events.clear()
            if (s.time >= next) { println("t=%3.0f mass=%5.1f r=%.2f sp=%4.1f chain=%d hits=%d skims=%d score=%.0f %s".format(s.time, s.mass, s.radius, Math.hypot(s.vx.toDouble(), s.vy.toDouble()), s.chain, hits, skims, s.score, log)); log.clear(); next += 4f
                (s.tether ?: s.target)?.let { println("      on %s r=%.1f/%.1f h=%.2f d=%.1f tethered=%s gap=%.2f rip=%.2f near=%d".format(it.kind, it.r, it.r0, it.h, Math.hypot((it.x-s.x).toDouble(), (it.y-s.y).toDouble()), s.tether != null, s.gap, s.ripping, s.stars.count { o -> Math.hypot((o.x-s.x).toDouble(), (o.y-s.y).toDouble()) < 25 })) } }
        }
        println("END t=%.1f starved=%s %s".format(s.time, s.causeStarved, log))
    }
}
