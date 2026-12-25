package com.uruj.starripper.desktop

import com.uruj.starripper.meta.*
import com.uruj.starripper.sim.*

/** What one run brings on average, and how many runs each weekly goal takes people of every kind. args: runs */
object Weekly {
    @JvmStatic fun main(a: Array<String>) {
        val n = a.getOrNull(0)?.toInt() ?: 200
        for (th in listOf(Thumb.LATE, Thumb.KEEN, Thumb.AVERAGE)) {
            val all = (0 until n).toList().parallelStream().map { i -> val s = Sim(Setup(i * 31L + 5)); val b = Bot(i.toLong(), th); val t = Tally(); while (!s.dead && s.time < 600f) { s.step(b.press(s)); for (e in s.events) t.on(e); t.look(s, Tuning.DT); s.events.clear() }; t }.toList()
            println("$th per run: " + Count.values().joinToString("  ") { c -> "$c %.1f".format(all.map { it[c] }.average()) })
        }
    }
}
