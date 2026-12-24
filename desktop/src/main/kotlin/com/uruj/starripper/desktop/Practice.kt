package com.uruj.starripper.desktop

import com.uruj.starripper.sim.Bot
import com.uruj.starripper.sim.Thumb
import com.uruj.starripper.sim.Tuning
import com.uruj.starripper.sim.Tutor

/** Can every practice sky be finished by people of every kind, and how long does it take? */
object Practice {
    @JvmStatic fun main(a: Array<String>) {
        val n = a.getOrNull(0)?.toInt() ?: 20
        println("%-26s".format("seconds, middle and slowest") + listOf(Thumb.LATE, Thumb.KEEN, Thumb.AVERAGE).joinToString("") { "%-18s".format(it) })
        for ((id, l) in Tutor.practice) println("%-26s".format("$id ${l.title}") + listOf(Thumb.LATE, Thumb.KEEN, Thumb.AVERAGE).joinToString("") { th ->
            val t = (0 until n).map { i -> val q = Tutor(i * 77L + 1, listOf(l), id); val b = Bot(i.toLong(), th); var s = 0; while (!q.done && s++ < 120 * 180) { q.step(b.press(q.sim)); q.sim.events.clear() }; s * Tuning.DT }.sorted()
            "%-18s".format("%.0f / %.0f".format(t[n / 2], t[n - 1])) })
    }
}
