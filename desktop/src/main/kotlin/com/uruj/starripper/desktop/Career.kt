package com.uruj.starripper.desktop

import com.uruj.starripper.meta.*
import com.uruj.starripper.sim.*

/** The first hundred runs of one person, over and over: how long runs last, how often something good happens, and how long the dry spells are. args: people runs */
object Career {
    private class Box : Store { val m = HashMap<String, Long>(); override fun num(k: String) = m[k] ?: 0L; override fun num(k: String, v: Long) { m[k] = v } }
    private class Run(val time: Float, val score: Long, val best: Boolean, val missions: Int, val gift: Boolean, val galaxy: Boolean, val meets: Int, val rank: Int, val done: Int, val close: Float, val cause: Cause, val level: Int, val today: Boolean) { val good get() = best || today || missions > 0 || gift || galaxy }

    private val stuck = java.util.concurrent.ConcurrentHashMap<String, Int>()
    @JvmStatic fun main(a: Array<String>) {
        val people = a.getOrNull(0)?.toInt() ?: 20; val runs = a.getOrNull(1)?.toInt() ?: 100
        // thumbs get better with practice: which one plays run number n
        val kinds = listOf<Pair<String, (Int) -> Thumb>>("new, learns slowly" to { n -> if (n < 4) Thumb.TAPPER else Thumb.LATE }, "new, learns quickly" to { n -> if (n < 3) Thumb.LATE else Thumb.KEEN }, "strong from the start" to { Thumb.KEEN }, "gets really good" to { n -> if (n < 20) Thumb.KEEN else Thumb.AVERAGE })
        for ((name, thumb) in kinds) {
            val all = (0 until people).toList().parallelStream().map { p ->
                val st = Box(); val pr = Progress(st); var best = 0L; val out = ArrayList<Run>(); var met = 0L; var day = 0L
                for (n in 0 until runs) {
                    val s = Sim(Setup(p * 1000L + n, 0, pr.pool)); val b = Bot(p * 77L + n, thumb(n)); val t = Tally(false, pr.active.map { it.id }.toSet()); var k = 0; var news = 0; var last = -9f
                    while (!s.dead && s.time < 900f) { s.step(b.press(s)); for (e in s.events) t.on(e); s.events.clear(); if (++k % 12 == 0) { t.look(s, 0.1f); if (s.time - last > 6f) for (m in Meets.all) if (met shr m.id and 1L == 0L && m.find(s) { _, _, _ -> true } != null) { met = met or (1L shl m.id); news++; last = s.time; break } } }
                    t.look(s, 0f); val r0 = pr.rank; val reach = st.num("reached")
                    st.num("stars", st.num("stars") + t[Count.STARS]); st.num("giants", st.num("giants") + t[Count.GIANTS]); st.num("perfect", st.num("perfect") + t[Count.PERFECT]); st.num("reached", maxOf(reach, s.depth.toLong()))
                    st.num("runs", n + 1L); if (n % 8 == 0) day = 0L
                    val g = pr.bank(t); val sc = s.score.toLong()
                    out += Run(s.time, sc, sc > best && n > 0, g.done.size, (r0 + 1..pr.rank).any { pr.gift(it) != null }, s.depth > reach, news, pr.rank, pr.missionsDone, if (best > 0) sc.toFloat() / best else 0f, s.cause, s.peakLevel, day in 1 until sc && sc < best)
                    for (m in pr.active) stuck.merge("$name|" + (n / 15) + "|" + m.text, 1, Int::plus)
                    best = maxOf(best, sc); day = maxOf(day, sc)
                }
                out as List<Run>
            }.toList()
            println("\n$name")
            println("  runs        sec  danger  best  mission  gift  galaxy  news/run  nothing new  rank  missions done")
            for ((x, y) in listOf(0 to 1, 1 to 5, 5 to 10, 10 to 20, 20 to 35, 35 to 50, 50 to 75, 75 to 100)) { if (y > runs) continue; val q = all.flatMap { it.subList(x, y) }; fun pc(f: (Run) -> Boolean) = q.count(f) * 100 / q.size
                println("  %-9s %5.0f  %5d  %3d%%   %4d%%   %3d%%   %3d%%   %5.1f      %4d%%      %4.1f   %4.1f".format("${x + 1}-$y", q.map { it.time }.sorted()[q.size / 2], q.map { it.level }.sorted()[q.size / 2], pc { it.best }, pc { it.missions > 0 }, pc { it.gift }, pc { it.galaxy }, q.sumOf { it.meets } / q.size.toFloat(), pc { !it.good }, all.map { it[y - 1].rank }.average(), all.map { it[y - 1].done }.average())) }
            if (System.getenv("STUCK") != null) for (z in 1..4) println("  waiting in runs ${z * 15}: " + stuck.entries.filter { it.key.startsWith("$name|$z|") }.sortedByDescending { it.value }.take(6).joinToString("; ") { it.key.substringAfterLast("|") + " " + it.value })
            val dry = all.map { r -> var m = 0; var c = 0; for (q in r) { if (q.good) c = 0 else { c++; m = maxOf(m, c) } }; m }.sorted(); println("  longest stretch of runs that brought nothing: middle ${dry[dry.size / 2]}, worst ${dry.last()}")
        }
    }
}
