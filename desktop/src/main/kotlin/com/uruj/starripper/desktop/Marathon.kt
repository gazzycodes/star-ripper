package com.uruj.starripper.desktop

import com.uruj.starripper.sim.*

/** Does any thumb ever play on for ever? args: runs seconds thumb ... */
object Marathon {
    @JvmStatic fun main(a: Array<String>) {
        val most = a[1].toFloat()
        for (t in a.drop(2).map { Thumb.valueOf(it) }) {
            val r = (0 until a[0].toInt()).toList().parallelStream().map { i ->
                val s = Sim(Setup(i * 7919L + 11, 0, Power.entries.toSet())); val b = Bot(4, t)
                for (p in listOf(Power.MAW, Power.SENSE, Power.SPARE)) { s.offer = listOf(p, Power.REACH, Power.FANG); s.choose(0) }
                var g = 0; val at = FloatArray(12)
                while (!s.dead && s.time < most) { s.step(b.press(s)); while (s.offer != null) s.choose(0); if (s.routes != null) s.take(i % 2); s.events.clear(); if (s.depth != g) { g = s.depth; if (g < 12) at[g] = s.time } }
                "%4d  %5.0f s  %9d points  galaxy %d  %s  %s".format(i, s.time, s.score.toLong(), s.depth + 1, if (s.dead) s.cause.name else "ALIVE", at.filter { it > 0f }.joinToString(" ") { "%.0f".format(it) })
            }.toList().sortedByDescending { it.substring(4, 11).trim().toFloat() }
            println("$t"); r.take(8).forEach { println(it) }; println("   half of them end by " + r[r.size / 2].substring(4, 12))
        }
    }
}
