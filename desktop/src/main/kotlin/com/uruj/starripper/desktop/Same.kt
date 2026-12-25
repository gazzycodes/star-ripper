package com.uruj.starripper.desktop

import com.uruj.starripper.sim.*

/** How often a star bursts in the very step in which the player crashes. args: runs depth */
object Same {
    @JvmStatic fun main(a: Array<String>) {
        val runs = a[0].toInt(); val d = a[1].toInt()
        for (t in listOf(Thumb.HOLDER, Thumb.TAPPER, Thumb.LATE, Thumb.AVERAGE, Thumb.KEEN, Thumb.SHARP)) {
            val r = (0 until runs).toList().parallelStream().map { i ->
                val s = Sim(Setup(i * 31L + 5, d, Power.entries.toSet())); val b = Bot(i * 7L, t); var n = 0
                while (!s.dead && s.time < 400f) { s.step(b.press(s)); if (s.offer != null) { while (s.offer != null) s.choose(0) }; if (s.routes != null) s.take(0); if (s.finale) break; if (s.chain == 0) n += s.events.count { it.type == Ev.BURST }; s.events.clear() }
                n to s.time
            }.toList()
            println("$t: ${r.count { it.first > 0 }} of $runs runs, ${r.sumOf { it.second.toDouble() }.toInt() / 60} minutes")
        }
    }
}
