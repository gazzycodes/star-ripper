package com.uruj.starripper.desktop

import com.uruj.starripper.sim.*

/** After a run of hits left someone small: how often do they get big again? args: runs */
object Comeback {
    @JvmStatic fun main(a: Array<String>) {
        val n = a.getOrNull(0)?.toInt() ?: 300
        for (th in listOf(Thumb.LATE, Thumb.KEEN, Thumb.AVERAGE)) {
            val r = (0 until n).toList().parallelStream().map { i ->
                val s = Sim(Setup(i * 17L + 3)); val b = Bot(i.toLong(), th); var falls = 0; var back = 0; var low = false; var at = 0f; var left = 0f; var peak = 0f
                while (!s.dead && s.time < 400f) { s.step(b.press(s)); s.events.clear(); peak = maxOf(peak, s.mass)
                    if (!low && peak > 50f && s.mass < 0.36f * peak) { low = true; falls++; at = s.time } else if (low && s.mass > 0.65f * peak) { low = false; back++; peak = s.mass } }
                if (low) left += s.time - at; floatArrayOf(falls.toFloat(), back.toFloat(), left, s.time) }.toList()
            println("%-8s fell small %.2f times a run, came back from %.0f%% of them, and flew %.0f s after the last fall. Run %.0f s".format(th, r.map { it[0] }.average(), 100 * r.sumOf { it[1].toDouble() } / r.sumOf { it[0].toDouble() }, r.map { it[2] }.average(), r.map { it[3] }.average()))
        }
    }
}
