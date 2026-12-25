package com.uruj.starripper.desktop

import com.uruj.starripper.sim.*
import java.util.TreeMap
import kotlin.math.hypot

/**
 * Every way in which two things touch, how often it happens in a run, and whether the game says so.
 * A touch counts as silent when you overlap something and no sign comes within a quarter of a second. args: runs depth thumb ...
 */
object Contacts {
    private val signs = setOf(Ev.HIT, Ev.BEAM, Ev.COMET, Ev.BITE, Ev.SCORCH, Ev.SHELL, Ev.SAVED, Ev.DEATH, Ev.CLANG, Ev.GRAZE, Ev.SWALLOW, Ev.BURST, Ev.SPARK, Ev.HUNTER_HURT, Ev.HUNTER_DOWN, Ev.SERPENT_CUT, Ev.SERPENT_DOWN, Ev.GIANT_LAYER, Ev.CRUMBLE, Ev.NERVE, Ev.JUMP, Ev.WARP, Ev.GOLD, Ev.TIMED, Ev.LATCH)
    @JvmStatic fun main(a: Array<String>) {
        val runs = a[0].toInt(); val depth = a[1].toInt()
        for (th in a.drop(2).map { Thumb.valueOf(it) }) {
            val seen = TreeMap<String, Int>(); val silent = TreeMap<String, Int>(); var secs = 0.0
            for (i in 0 until runs) {
                val s = Sim(Setup(i * 31L + 5, depth, Power.entries.toSet())); val b = Bot(i * 7L, th); var told = 0f; val quiet = HashMap<Any, Float>()
                while (!s.dead && s.time < 500f && !s.finale) {
                    s.step(b.press(s))
                    for (e in s.events) {
                        if (e.type in signs) told = s.time
                        val k = when (e.type) {
                            Ev.HIT -> if (e.n == 1) "nothing: the shell took a crash" else if (e.n == 2) "nothing: a free crash" else "it hurt you: ${s.cause}"; Ev.BEAM, Ev.COMET, Ev.BITE, Ev.SCORCH -> "it hurt you: ${s.cause}"; Ev.DEATH -> "it ended the run: ${s.cause}"
                            Ev.CLANG -> if (e.value > 0f) "nothing: hunter lunged while you were safe" else "nothing: hunter not open"
                            Ev.GRAZE -> if (e.value > 1.5f) "nothing: faded ghost" else if (e.value > 0.5f) "nothing: giant you don't hold" else "nothing: safe after a hit, ${e.star!!.kind}"
                            Ev.HUNTER_HURT, Ev.HUNTER_DOWN -> "you hurt it: hunter ${listOf("by a blast", "by a star", "rammed")[e.value.toInt()]}" + (if (e.type == Ev.HUNTER_DOWN) ", broken" else "")
                            Ev.SERPENT_CUT -> "you hurt it: serpent"
                            Ev.GIANT_LAYER -> "you hurt it: giant's layer"; Ev.SWALLOW -> "you ate it: ${e.star!!.kind}"; Ev.HUNTER_LUNGES -> "a hunter lunged"; Ev.DODGE -> "a hunter missed"; else -> null }
                        if (k != null) seen.merge(k, 1, Int::plus)
                    }
                    s.events.clear()
                    fun touch(o: Any, name: String, on: Boolean) { if (!on) { quiet.remove(o); return }; val t = quiet.getOrPut(o) { s.time }; if (s.time - t > 0.25f && t - told > 0.25f) { silent.merge(name, 1, Int::plus); quiet[o] = s.time + 5f } }
                    for (o in s.stars) if (!o.dead && o.shown > 0.5f) touch(o, "${o.kind}${if (o.ghost) " ghost" else ""}${if (o === s.tether) " held" else ""}", hypot(o.x - s.x, o.y - s.y) < o.r + s.radius * 0.6f)
                    for (h in s.pack.all) touch(h, "hunter ${h.mood}", hypot(h.x - s.x, h.y - s.y) < h.r * 0.5f + s.radius * 0.5f)
                    s.trail.it?.let { b -> var near = 99f; var t = maxOf(Trail.FREE + 0.05f, b.lag); while (t < b.lag + b.length) { near = minOf(near, hypot(s.trail.x(t) - s.x, s.trail.y(t) - s.y)); t += 0.03f }; touch(b, "serpent", !b.leaving && b.age > 1f && near < s.trail.wide() * 0.5f + s.radius * 0.5f) }
                }
                secs += s.time
            }
            println("\n$th from galaxy ${depth + 1}: $runs runs, ${secs.toInt() / 60} minutes. Times per 10 minutes:")
            for ((k, v) in seen) println("  %6.2f  %s".format(v * 600 / secs, k))
            println(if (silent.isEmpty()) "  no silent touch" else "  SILENT: $silent")
        }
    }
}
