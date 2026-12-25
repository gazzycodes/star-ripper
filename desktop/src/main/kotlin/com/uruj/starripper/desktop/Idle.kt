package com.uruj.starripper.desktop

import com.uruj.starripper.sim.*

/** What becomes of a run nobody is playing, or that someone plays without ever breaking a star? The bare rules, without the screens that wait for a touch. args: runs */
object Idle {
    @JvmStatic fun main(a: Array<String>) {
        val runs = a[0].toInt()
        for ((name, thumb) in listOf<Pair<String, (Int, Sim) -> Boolean>>(
            "never touched" to { _, _ -> false },
            "touched once, then left" to { k, _ -> k < 90 },
            "taps, always far too short" to { k, _ -> k % 84 < 10 },
            "played for 40 s, then left" to { _, s -> s.time < 40f && (bots.get()[s.seed] ?: Bot(s.seed, Thumb.LATE).also { bots.get()[s.seed] = it }).press(s) })) {
            val r = (0 until runs).toList().parallelStream().map { i ->
                val s = Sim(Setup(i * 7919L + 13)); var k = 0; var hole = false; var from = 0f; var last = 0; var free = 0
                while (!s.dead && s.time < 600f) { val m = s.mass; if (name.startsWith("played") && s.offer != null) s.choose(0); if (s.routes != null) s.take(0); s.step(thumb(k++, s)); for (e in s.events) { if (e.type == Ev.EVOLVE) hole = true; if (e.type == Ev.HIT && s.mass >= m - 0.5f) free++ }; if (s.rippedTotal > last) { last = s.rippedTotal; from = s.time }; s.events.clear() }
                floatArrayOf(if (s.dead) s.time else 600f, s.score.toFloat(), if (hole) 1f else 0f, s.rippedTotal.toFloat(), free.toFloat()) }.toList()
            fun q(i: Int, p: Float) = r.map { it[i] }.sorted()[((r.size - 1) * p).toInt()]
            println("%-28s ends after %4.0f / %4.0f / %4.0f s (tenth, half, nine tenths), longest %4.0f, never within 600 s: %d of %d | points half %6.0f, best %7.0f | black hole in %2.0f%% | free crashes half %2.0f, most %3.0f".format(name, q(0, 0.1f), q(0, 0.5f), q(0, 0.9f), q(0, 1f), r.count { it[0] >= 600f }, runs, q(1, 0.5f), q(1, 1f), 100f * r.count { it[2] > 0f } / runs, q(4, 0.5f), q(4, 1f)))
        }
    }
    private val bots = ThreadLocal.withInitial { HashMap<Long, Bot>() }
}
