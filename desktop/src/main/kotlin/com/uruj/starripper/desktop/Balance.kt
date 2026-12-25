package com.uruj.starripper.desktop

import com.uruj.starripper.sim.*
import kotlin.math.*

/** Five kinds of thumb play many runs. Prints how long they live, how far they get, and what stops them. Also "giant": what each does to a giant. */
object Balance {
    private fun q(l: List<Float>, p: Float) = if (l.isEmpty()) 0f else l.sorted()[(l.size * p).toInt().coerceAtMost(l.size - 1)]

    @JvmStatic fun main(a: Array<String>) {
        when (a.getOrNull(0)) { "giant" -> giant(a.getOrNull(1)?.toInt() ?: 200); "powers" -> powers(a.getOrNull(1)?.toInt() ?: 60); "curve" -> curve(a.getOrNull(1)?.toInt() ?: 200, a.getOrNull(2)?.toInt() ?: 0, a.getOrNull(3)?.let { l -> l.split(",").map { Thumb.valueOf(it) } } ?: Thumb.values().toList()); "trace" -> trace(Thumb.valueOf(a[1]), a[2].toLong()); else -> runs(a.getOrNull(0)?.toInt() ?: 200, a.getOrNull(1)?.toInt() ?: 0) }
    }

    private fun runs(n: Int, depth: Int) {
        println("thumb     secs p25/p50/p75/p90    hole%  @s | saw giant% @s  beat1%  beat2%  beat3%  most | score50   perfects  stars/s  heavy grabs%  hits/min  mass@15,30,60,120,240s  ends by")
        Thumb.values().toList().parallelStream().map { th ->
            val t = ArrayList<Float>(); val sc = ArrayList<Float>(); val causes = HashMap<Cause, Int>(); val hole = ArrayList<Float>(); val saw = ArrayList<Float>()
            val beat = IntArray(30); var most = 0; var perf = 0; var stars = 0; var secs = 0f; var heavy = 0; val ms = Array(5) { ArrayList<Float>() }; val at = floatArrayOf(15f, 30f, 60f, 120f, 240f); var nh = 0; var grabs = 0
            for (i in 0 until n) {
                val s = Sim(i * 7919L + 13, depth); val b = Bot(i.toLong(), th); var h = false; var g = false
                while (!s.dead && s.time < 600f) {
                    s.step(b.press(s))
                    for (e in s.events) when (e.type) { Ev.EVOLVE -> if (!h) { h = true; hole += s.time }; Ev.GIANT_WAKES -> if (!g) { g = true; saw += s.time }
                        Ev.LATCH -> { grabs++; if (e.star!!.dense) heavy++ }; else -> {} }
                    for (e in s.events) if (e.type == Ev.HIT) nh++
                    s.events.clear()
                    for (k in at.indices) if (abs(s.time - at[k]) < 0.0083f && s.time >= at[k]) ms[k] += s.mass
                    check(s.x.isFinite() && s.vx.isFinite() && s.mass.isFinite())
                }
                t += s.time; sc += s.score.toFloat(); causes.merge(s.cause, 1, Int::plus); for (k in 0 until s.giantsKilled) if (k < 30) beat[k]++; most = max(most, s.giantsKilled)
                perf += s.perfects; stars += s.rippedTotal; secs += s.time
            }
            "%-8s  %5.0f %5.0f %5.0f %5.0f       %3d  %3.0f |  %3d  %3.0f      %3d     %3d     %3d    %3d | %9.0f  %5.1f     %.2f     %3d   %4.1f   m %s  %s".format(th, q(t, .25f), q(t, .5f), q(t, .75f), q(t, .9f), hole.size * 100 / n, q(hole, .5f),
                saw.size * 100 / n, q(saw, .5f), beat[0] * 100 / n, beat[1] * 100 / n, beat[2] * 100 / n, most, q(sc, .5f), perf.toFloat() / n, stars / secs, heavy * 100 / max(1, grabs), nh * 60f / secs, ms.joinToString("/") { "%.0f".format(q(it, .5f)) }, causes.entries.sortedByDescending { it.value }.joinToString(" ") { "${it.key}:${it.value * 100 / n}" })
        }.toList().forEach { println(it) }
    }

    /** How far each kind of thumb gets: the share of runs that enter each galaxy, and when. */
    private fun curve(n: Int, from: Int, thumbs: List<Thumb>) {
        println("thumb      secs p25/p50/p75/p90   score50  score90   best10 | % of runs that enter galaxy 2 3 4 5 6 7 8 ..  | median second they enter | ends by | gap between hits")
        System.getenv("SLIPS")?.let { Bot.KEEN_SLIPS = it.toFloat() }
        thumbs.parallelStream().map { th ->
            val t = ArrayList<Float>(); val sc = ArrayList<Float>(); val enter = Array(14) { ArrayList<Float>() }; val causes = HashMap<Cause, Int>(); val where = IntArray(20); var hits = 0; var secs = 0f; var rip = 0; var perf = 0; val at = HashMap<String, Int>(); val hc2 = HashMap<Cause, Int>(); var lu = 0; var cr = 0; var hc = 0; var hb = 0; var hk = 0; var sb = 0; var sc2 = 0; var sk = 0; var sl = 0; var ss = 0; var won = 0; val lv = ArrayList<Float>(); val ms = ArrayList<Float>(); var blind = 0
            for (i in 0 until n) {
                var rnd = 1; val s = Sim(Setup(i * 7919L + 13, from, hard = System.getenv("HARD") != null)); val b = Bot(i.toLong(), th, System.getenv("BOLD")?.toFloat() ?: 0.5f)
                while (!s.dead && s.time < 600f) { s.step(b.press(s)); for (e in s.events) { if (e.type == Ev.WARP && s.depth - from < 14) enter[s.depth - from] += s.time; if (e.type == Ev.HIT || e.type == Ev.BITE || e.type == Ev.COMET || e.type == Ev.BEAM || (e.type == Ev.NOVA && s.cause == Cause.NOVA && s.safe > 0.99f)) hc2.merge(s.cause, 1, Int::plus); if (e.type == Ev.HIT) hits++; when (e.type) { Ev.HUNTER -> hc++; Ev.SERPENT -> ss++; Ev.HUNTER_LUNGES -> lu++; Ev.HUNTER_HURT -> if (e.value > 0.5f) cr++; Ev.HUNTER_DOWN -> hk++; Ev.FINISH -> won++; Ev.BITE -> hb++; else -> {} } }; s.events.clear(); if (rnd++ % 1200 == 0) ms += s.mass }
                at.merge("g${s.depth + 1}:" + s.cause, 1, Int::plus); lv += s.peakLevel.toFloat(); sb += s.trail.bites; sc2 += s.trail.cuts; sk += s.trail.broken; sl += s.trail.shaken
                t += s.time; sc += s.score.toFloat(); causes.merge(s.cause, 1, Int::plus); secs += s.time; rip += s.rippedTotal; perf += s.perfects
            }
            val best = t.chunked(10).map { it.max() }
            "%-8s %4.0f %4.0f %4.0f %4.0f   %8.0f %8.0f   %4.0f | %s | %s | %s | %.1f stars/min %.0f perf/run %.1f".format(th, q(t, .25f), q(t, .5f), q(t, .75f), q(t, .9f), q(sc, .5f), q(sc, .9f), q(best, .5f),
                (1..10).joinToString(" ") { "%3d".format(enter[it].size * 100 / n) }, (1..8).joinToString("/") { if (enter[it].size < 5) "-" else "%.0f".format(q(enter[it], .5f)) }, causes.entries.sortedByDescending { it.value }.joinToString(" ") { "${it.key}:${it.value * 100 / n}" }, secs / max(1, hits), rip * 60f / secs, perf.toFloat() / n) + "\n          level %.0f/%.0f  mass %.0f/%.0f/%.0f  hunters met %.1f broken %.1f bites %.2f lunges %.1f  finished %d%%  ends: %s\n          serpents %.2f cuts %.2f killed %.2f lost %.2f bites %.2f\n          hurt per run: %s".format(q(lv, .5f), q(lv, .9f), q(ms, .1f), q(ms, .5f), q(ms, .9f), hc.toFloat() / n, hk.toFloat() / n, hb.toFloat() / n, lu.toFloat() / n, won * 100 / n, at.entries.sortedBy { it.key.substringBefore(":").drop(1).toInt() * 1000 - it.value }.filter { it.value * 100 >= n * 2 }.joinToString(" ") { "${it.key} ${it.value * 100 / n}" }, ss.toFloat() / n, sc2.toFloat() / n, sk.toFloat() / n, sl.toFloat() / n, sb.toFloat() / n, hc2.entries.sortedByDescending { it.value }.joinToString(" ") { "${it.key} %.1f".format(it.value.toFloat() / n) })
        }.toList().forEach { println(it) }
    }

    /** The same runs from the second galaxy, each time with one power from the start. */
    private fun powers(n: Int) {
        (listOf<Power?>(null) + Power.values()).parallelStream().map { p ->
            val t = ArrayList<Float>(); val sc = ArrayList<Float>(); var beat = 0; var saved = 0
            for (i in 0 until n) {
                val s = Sim(i * 104729L + 3, 1); while (s.offer != null) s.choose(0); s.powers.clear(); if (p != null) s.powers += p; val b = Bot(i.toLong(), if (i % 2 == 0) Thumb.AVERAGE else Thumb.LATE)
                while (!s.dead && s.time < 400f) { s.step(b.press(s)); for (e in s.events) if (e.type == Ev.SAVED) saved++; s.events.clear() }
                t += s.time; sc += s.score.toFloat(); beat += s.giantsKilled
            }
            "%-6s secs %4.0f %4.0f %4.0f   score %7.0f  giants %.2f  saved %d".format(p?.name ?: "none", q(t, .25f), q(t, .5f), q(t, .75f), q(sc, .5f), beat.toFloat() / n, saved)
        }.toList().forEach { println(it) }
    }

    /** A fresh giant and nothing else in the sky but small food: passes to beat it, damage per pass, crashes. */
    private fun giant(n: Int) {
        println("galaxy thumb     won%  secs  passes  torn per pass  crashes  first pass: secs to touch or let go (min..max)  warning before touch")
        (System.getenv("FROM")?.toInt() ?: 0).let { it..(it + 2) }.flatMap { d -> Thumb.values().map { d to it } }.parallelStream().map { (d, th) ->
            var won = 0; val secs = ArrayList<Float>(); val passes = ArrayList<Float>(); var torn = 0f; var np = 0; var hits = 0; val why = HashMap<String, Int>(); val dive = ArrayList<Float>(); val warn = ArrayList<Float>()
            for (i in 0 until n) {
                val s = Sim(i * 31L + 5, d); while (s.offer != null) s.choose(0); s.powers.clear(); val b = Bot(i.toLong(), th); s.mass = 45f; s.ripped = s.galaxy.quota
                var g: Star? = null; var grabAt = 0f; var p = 0; var woke = 0f; var h0 = 1f; var warnedAt = -1f
                while (!s.dead && s.time < 150f) {
                    s.step(b.press(s))
                    for (e in s.events) when (e.type) {
                        Ev.GIANT_WAKES -> { g = e.star; woke = s.time }
                        Ev.LATCH -> if (e.star === g) { grabAt = s.time; p++; h0 = g!!.h; warnedAt = -1f }
                        Ev.WARN -> if (e.value == 3f && s.tether === g) warnedAt = s.time
                        Ev.HIT, Ev.DEATH -> { if (s.cause == Cause.GIANT) { hits++; if (warnedAt > 0) warn += s.time - warnedAt; dive += s.time - grabAt } }
                        Ev.RELEASE -> if (e.star === g) { dive += s.time - grabAt }
                        else -> {}
                    }
                    s.events.clear()
                    if (s.giantsKilled > 0) break
                }
                np += p; torn += (1f - (g?.h ?: 1f))
                why.merge(if (s.giantsKilled > 0) "WON" else if (s.dead) s.cause.name else "TIME", 1, Int::plus); if (s.giantsKilled > 0) { won++; secs += s.time - woke; passes += p.toFloat() }
            }
            "%d      %-8s  %3d  %5.1f  %5.1f     %4.1f%%         %.2f     %.2f (%.2f..%.2f)        %.2f (min %.2f)  %s".format(d + 1, th, won * 100 / n, q(secs, .5f), q(passes, .5f), 100 * torn / max(1, np), hits.toFloat() / n, q(dive, .5f), q(dive, 0f), q(dive, 1f), q(warn, .5f), q(warn, 0f), why)
        }.toList().forEach { println(it) }
    }

    private fun trace(th: Thumb, seed: Long) {
        val s = Sim(seed); val b = Bot(seed, th)
        while (!s.dead && s.time < 300f) {
            s.step(b.press(s))
            for (e in s.events) if (e.type != Ev.LATCH && e.type != Ev.RELEASE && e.type != Ev.WARN && e.type != Ev.CHAIN_LOST) println("%6.1f m=%5.1f x%d %s %s %.1f".format(s.time, s.mass, s.chain, e.type, e.star?.let { "${it.kind} r0=%.1f h=%.2f".format(it.r0, it.h) } ?: "", e.value))
            s.events.clear()
        }
        println("END ${s.time} ${s.cause}")
    }
}
