package com.uruj.starripper.desktop

import com.uruj.starripper.meta.Flight
import com.uruj.starripper.sim.*
import java.io.File
import java.util.IdentityHashMap
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Looks for things no player should ever see: a star that jumps aside, one that is gone from one moment to the next, one that pops up in the
 * middle of the screen. args: runs depth thumbs…   or a flight log file
 */
object Slides {
    private class Was(var x: Float, var y: Float, var cx: Float, var cy: Float, var phase: Float) { var slid = 0f; var fast = 0f; var seen = 0f; var at = 0f; var view = false; var told = false }
    class Tally { val slides = ArrayList<Pair<Float, String>>(); val gone = ArrayList<String>(); val popped = ArrayList<String>(); var secs = 0.0; var free = 0; var hits = 0; var crowd = 0.0; var burst = 0
        fun line() = "%.1f minutes: %d slides in view (%.2f a minute, half %.1f units, longest %.1f), %d gone without a sign (%.2f a minute), %d popped up in view (%.2f a minute), %.2f hits a minute, %.2f bounces a minute, %.1f stars in view, %.1f broken a minute".format(secs / 60, slides.size, slides.size * 60 / secs, slides.map { it.first }.sorted().let { it.getOrElse(it.size / 2) { 0f } }, slides.maxOfOrNull { it.first } ?: 0f, gone.size, gone.size * 60 / secs, popped.size, popped.size * 60 / secs, hits * 60 / secs, free * 60 / secs, crowd / secs, burst * 60 / secs) }

    class Watcher(val out: Tally) {
        private val was = IdentityHashMap<Star, Was>(); private var last = 0f
        private fun visible(s: Sim, o: Star, slack: Float): Boolean { val t = s.tether; val hw = Tuning.viewWidth(s.mass) * 0.5f
            val cx = if (t != null) s.x + (t.x - s.x) * 0.55f else s.x + s.vx * 0.30f; val cy = if (t != null) s.y + (t.y - s.y) * 0.55f else s.y + s.vy * 0.30f
            return abs(o.x - cx) < hw + o.r * slack && abs(o.y - cy) < hw * 2.2f + o.r * slack }
        fun see(s: Sim) {
            val dt = s.time - last; last = s.time; out.secs += dt
            val named = s.events.filter { it.type != Ev.AHEAD && it.type != Ev.LATCH && it.type != Ev.RELEASE }.mapNotNull { it.star }.toSet(); for (o in named) was[o]?.told = true
            for (o in s.stars) if (!o.dead && o.r0 > 0.8f && visible(s, o, 0f)) out.crowd += dt
            for (e in s.events) { if (e.type == Ev.BURST) out.burst++; if (e.type == Ev.HIT && e.n == 0) out.hits++; if (e.type == Ev.HIT && e.n >= 2) out.free++ }
            val cleared = s.events.any { it.type == Ev.WARP || it.type == Ev.JUMP || it.type == Ev.OFFER || it.type == Ev.ROUTE || it.type == Ev.WAYS || it.type == Ev.FINISH } || s.dead || s.waiting
            val here = java.util.Collections.newSetFromMap(IdentityHashMap<Star, Boolean>())
            for (o in s.stars) { here += o; val v = visible(s, o, 0.2f)
                val w = was[o]; if (w == null) { was[o] = Was(o.x, o.y, o.cx, o.cy, o.phase).also { it.view = v }; if (v && s.time > 0.2f && o.r0 > 0.5f && !o.shard && o.delay <= 0f && !o.golden && o.kind != Kind.COMET && o !in named && !cleared) out.popped += "%.1f s %s r %.1f, %.0f away".format(s.time, o.kind, o.r0, hypot(o.x - s.x, o.y - s.y)); continue }
                val e = if (o.orbit > 0f && o.host == null) hypot(o.cx - w.cx, o.cy - w.cy) + abs(o.phase - w.phase - o.turn * dt).let { if (it > 3f) 0f else it } * o.orbit
                    else if (o.orbit > 0f) abs(o.phase - w.phase - o.turn * dt).let { if (it > 3f) 0f else it } * o.orbit
                    else hypot(o.x - w.x - o.vx * dt, o.y - w.y - o.vy * dt)
                if (v) { w.seen += dt; if (e > 0.012f && dt > 0f && o.delay <= 0f && o.kind != Kind.GIANT && w.seen > 0.05f) { if (w.slid == 0f) w.at = s.time; w.slid += e; w.fast = maxOf(w.fast, e / dt) } } else close(o, w)
                w.x = o.x; w.y = o.y; w.cx = o.cx; w.cy = o.cy; w.phase = o.phase; w.view = v }
            val i = was.entries.iterator()
            while (i.hasNext()) { val (o, w) = i.next(); if (o !in here) { close(o, w); if (w.view && !cleared && !w.told && o.r0 > 0.5f && o.kind != Kind.COMET && !o.golden && !o.shard) out.gone += "%.1f s %s r %.1f, seen %.1f s".format(s.time, o.kind, o.r0, w.seen); i.remove() } }
        }
        private fun close(o: Star, w: Was) { if (w.slid > 0.3f) out.slides += w.slid to "%.1f s %s r %.1f slid %.1f units, up to %.0f a second%s".format(w.at, o.kind, o.r0, w.slid, w.fast, if (o.host != null) ", a moon" else if (o.twin != null) ", a twin" else ""); w.slid = 0f; w.fast = 0f }
        fun end() { for ((o, w) in was) close(o, w); was.clear(); last = 0f }
    }

    @JvmStatic fun main(a: Array<String>) {
        if (File(a[0]).isFile) { for (f in Flight.read(File(a[0]).readText())) { val t = Tally(); val w = Watcher(t); var ghosts = false; val off = f.fly { s, _ -> w.see(s) }; w.end()
            println("FLIGHT ${f.fields["id"]}${if (off >= 0) " (flies differently from ${off / 120} s on)" else ""}: ${t.line()}"); (t.slides.map { it.second } + t.gone.map { "$it, gone" } + t.popped.map { "$it, popped up" }).sortedBy { it.substringBefore(' ').toFloat() }.forEach { println("    $it") } }; return }
        val runs = a[0].toInt(); val depth = a[1].toInt()
        for (th in a.drop(2).map { Thumb.valueOf(it) }) {
            val all = (0 until runs).toList().parallelStream().map { i -> val t = Tally(); val w = Watcher(t); val s = Sim(Setup(i * 31L + 5, depth, Power.entries.toSet())); val b = Bot(i * 7L, th)
                while (!s.dead && s.time < 400f) { while (s.waiting && !s.dead) { if (s.offer != null) s.choose(0) else if (s.routes != null) s.take(i % 2) else break }; if (s.waiting) break; s.step(b.press(s)); w.see(s); s.events.clear() }; w.end(); t }.toList()
            val sum = Tally(); for (t in all) { sum.slides += t.slides; sum.gone += t.gone; sum.popped += t.popped; sum.secs += t.secs; sum.free += t.free; sum.hits += t.hits; sum.crowd += t.crowd; sum.burst += t.burst }
            println("$th from ${depth + 1}: ${sum.line()}"); for (l in listOf(sum.slides.sortedByDescending { it.first }.map { it.second }, sum.gone, sum.popped)) { println("   " + l.take(6).joinToString("; ")) }
        }
    }
}
