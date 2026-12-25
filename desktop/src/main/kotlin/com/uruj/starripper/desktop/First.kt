package com.uruj.starripper.desktop

import com.uruj.starripper.meta.*
import com.uruj.starripper.sim.*

/** The first five runs of someone who skips the tutorial: how long, how many stars, what ends it, and whether anything came of it. args: people */
object First {
    private class Box : Store { val m = HashMap<String, Long>(); override fun num(k: String) = m[k] ?: 0L; override fun num(k: String, v: Long) { m[k] = v } }
    private class Out(val run: Int, val time: Float, val stars: Int, val first: Float, val hits: Int, val missions: Int, val gift: Boolean, val rank: Int, val cause: Cause, val wonder: Boolean)

    @JvmStatic fun main(a: Array<String>) {
        val people = a.getOrNull(0)?.toInt() ?: 200
        for (who in listOf("only ever taps", "taps until told", "only ever holds", "learns fast", "ordinary, took the lessons", "ordinary, skipped them")) {
            val runs = if (who.startsWith("ordinary")) 12 else 5; val gentle = who != "ordinary, took the lessons"
            val th = when (who) { "only ever holds" -> Thumb.HOLDER; "learns fast", "ordinary, took the lessons", "ordinary, skipped them" -> Thumb.LATE; else -> Thumb.TAPPER }
            val all = (0 until people).toList().parallelStream().map { p ->
                val st = Box(); val pr = Progress(st); val out = ArrayList<Out>(); val mind = java.util.Random(p * 13L); var got = false
                for (n in 0 until runs) {
                    val s = Sim(setup(p * 1000L + n, pr, n, gentle)); var b = Bot(p * 77L + n, if (got) Thumb.LATE else th); val t = Tally(false, pr.active.map { it.id }.toSet()); var k = 0; var first = 99f; var hits = 0; var w = false
                    while (!s.dead && s.time < 400f) { s.step(b.press(s)); for (e in s.events) { t.on(e); if (e.type == Ev.BURST && first > 90f) first = s.time; if (e.type == Ev.HIT || e.type == Ev.BITE) hits++; if (e.type == Ev.WONDER) w = true; if (who == "taps until told" && !got && (e.type == Ev.CLUNG || e.type == Ev.RELEASE && e.star?.dead == false && mind.nextInt(6) == 0) && mind.nextFloat() < 0.3f) { got = true; b = Bot(p * 79L + n, Thumb.LATE) } }; s.events.clear(); if (++k % 12 == 0) t.look(s, 0.1f) }
                    t.look(s, 0f); val r0 = pr.rank
                    st.num("stars", st.num("stars") + t[Count.STARS]); st.num("runs", n + 1L); val g = pr.bank(t, first = n == 0)
                    out += Out(n + 1, s.time, s.rippedTotal, first, hits, g.done.size, (r0 + 1..pr.rank).any { pr.gift(it) != null }, pr.rank, s.cause, w)
                }
                out as List<Out>
            }.toList().flatten()
            println("$who   run | sec 10%/50%/90% | stars 50% | first star s | hits | rare | mission | unlock | nothing | rank | ends")
            for (n in 1..runs) {
                val q = all.filter { it.run == n }; val t = q.map { it.time }.sorted(); fun pc(f: (Out) -> Boolean) = q.count(f) * 100 / q.size
                val ends = q.groupingBy { it.cause }.eachCount().entries.sortedByDescending { it.value }.take(4).joinToString(" ") { "${it.key} ${it.value * 100 / q.size}" }
                println("          %d | %3.0f / %3.0f / %3.0f  | %3d       | %4.1f         | %.1f  | %3d%% | %3d%%    | %3d%%   | %3d%%    | %.1f  | %s".format(n, t[t.size / 10], t[t.size / 2], t[t.size * 9 / 10], q.map { it.stars }.sorted()[q.size / 2], q.map { it.first }.sorted()[q.size / 2], q.sumOf { it.hits } / q.size.toFloat(), pc { it.wonder }, pc { it.missions > 0 }, pc { it.gift }, pc { it.missions == 0 && !it.gift }, q.map { it.rank }.average(), ends))
            }
        }
    }
    private fun setup(seed: Long, pr: Progress, n: Int, gentle: Boolean) = Setup(seed, 0, pr.pool, gentle = gentle && n < 5)
}
