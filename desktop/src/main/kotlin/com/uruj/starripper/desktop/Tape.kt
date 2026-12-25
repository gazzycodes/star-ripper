package com.uruj.starripper.desktop

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.uruj.starripper.StarRipper
import com.uruj.starripper.meta.Flight
import com.uruj.starripper.meta.Flown
import com.uruj.starripper.sim.*
import java.io.File

/**
 * Reads the flight log a player sent, flies every flight again and says what happened in it.
 *       file fair                                     for every hit: could the thumb still have got away, and how easily
 * args: file                                          a report on every flight, no pictures
 *       file outDir w h flight [at:SECONDS[:LONG]] ... pictures of that flight: around each mark, or where asked, and the last three seconds
 * The flight has to be flown by the build that wrote it: check out that build's commit first.
 */
object Tape {
    @JvmStatic fun main(a: Array<String>) {
        val text = File(a[0]).readText(); val all = Flight.read(text)
        println(text.lineSequence().takeWhile { !it.startsWith("FLIGHT ") }.filter { it.isNotBlank() }.joinToString("\n")); println("${all.size} flights in it")
        if (a.getOrNull(1) == "fair") { for (f in all) fair(f); return }
        if (a.size < 5) { var wrong = 0; for (f in all) if (!report(f)) wrong++; println(if (wrong == 0) "\nALL FLIGHTS FLY THE SAME HERE" else "\n$wrong FLIGHTS FLY DIFFERENTLY HERE"); return }
        val f = all.first { it.fields["id"] == a[4] }
        val spots = a.drop(5).map { it.split(":").let { p -> p[1].toFloat() to (p.getOrNull(2)?.toFloat() ?: 2f) } }.ifEmpty { f.diary.filter { " MARK " in it }.map { it.substringBefore(' ').toFloat() - 3f to 3.2f } + ((f.steps / 120f - 3f) to 4.5f) }
        System.setProperty("user.home", a[1]); File(a[1]).mkdirs()
        Lwjgl3Application(object : StarRipper(DesktopPlatform(false)) {
            override fun render() {
                save.hints = false; save.replay = false; drawing = false; frame(1 / 60f); fly(f); var n = 0; var after = 0
                while (after < 90) {
                    val t = (flight?.step ?: f.steps) / 120f; val show = spots.any { t >= it.first && t < it.first + it.second }
                    if (sim.dead || mode != Mode.PLAY || (flight?.step ?: 0) >= f.steps) after++
                    drawing = show; frame(1 / 60f); if (show && n++ % 6 == 0) { val p = "f%04d_%05.1f.png".format(n / 6, t); Shots.grab(a[1] + "/" + p) }
                }
                println("${n / 6} pictures, ended with ${sim.score.toLong()} points, the player had ${f.fields["score"]}"); Gdx.app.exit()
            }
        }, Shots.config(a[2].toInt(), a[3].toInt()))
    }

    /** Goes back a moment before each hit and tries what a thumb could have done from there. Needs --add-opens java.base/java.util=ALL-UNNAMED */
    private fun fair(f: Flown) {
        println("\nFLIGHT ${f.fields["id"]}"); val snaps = java.util.ArrayDeque<Triple<Sim, Boolean, Float>>(); var mass = 0f
        val off = f.fly { s, n ->
            val e = s.events.firstOrNull { Fair.hurt(it, s) }
            if (e != null && (s.dead || s.mass < mass * 0.97f)) {
                val at = s.time
                val said = listOf(0.4f, 0.8f, 1.5f).map { back -> val q = snaps.lastOrNull { it.third <= at - back }; if (q == null) "?" else Fair.ways(q.first, q.second, at - q.third + 0.4f, at - q.third).first.toString() }
                println("  %6.1f  %-10s %-8s danger %2d  ways out from 0.4 s before: %s, from 0.8 s: %s, from 1.5 s: %s".format(n / 120f, e.type, s.cause, s.level, said[0], said[1], said[2])); snaps.clear()
            }
            mass = s.mass; if (n % 6 == 0) { snaps.addLast(Triple(Fair.copy(s), s.held, s.time)); while (snaps.size > 40) snaps.removeFirst() }
        }
        if (off >= 0) println("  it flies differently here from ${off / 120f} s on, so nothing after that counts")
    }

    private fun report(f: Flown): Boolean {
        var last: Sim? = null; val found = ArrayList<String>(); var mass = 0f; val free = HashMap<Ev, Int>(); var held = 0; var bright = 0; var lastBurst = 0f; var dry = 0f
        val off = f.fly { s, n ->
            last = s; if (s.held) held++
            for (e in s.events) when (e.type) {
                Ev.HIT, Ev.BEAM, Ev.COMET, Ev.BITE, Ev.DEATH, Ev.NOVA -> if (e.type == Ev.DEATH || s.mass < mass * 0.97f) found += "%6.1f  %s by %s, mass %.1f to %.1f%s".format(n / 120f, e.type, s.cause, mass, s.mass, if (s.tether != null) ", while holding" else "")
                Ev.CLANG, Ev.GRAZE, Ev.HUNTER_HURT, Ev.HUNTER_DOWN, Ev.GIANT_LAYER, Ev.WARP -> free.merge(e.type, 1, Int::plus)
                Ev.BURST -> { bright++; dry = maxOf(dry, n / 120f - lastBurst); lastBurst = n / 120f }
                else -> {}
            }
            mass = s.mass
        }
        val s = last; val same = off < 0 && s != null && s.score.toLong().toString() == f.fields["score"]
        println("\nFLIGHT ${f.fields["id"]}  ${f.fields["kind"]}  ${f.fields["began"]}  ${"%.1f".format(f.steps / 120f)} s  ${f.fields["score"]} points  over: ${f.fields["over"]}${if (f.fields["marked"] == "true") "  MARKED" else ""}")
        println(if (same) "  flies the same here, to the last point" else "  FLIES DIFFERENTLY from ${"%.1f".format(off / 120f)} s on, ended with ${s?.score?.toLong()}: trust the diary after that")
        println("  $bright stars, thumb down ${held * 100 / maxOf(1, f.steps)}% of the time, longest without a star ${"%.1f".format(dry)} s, ${free.entries.joinToString { it.key.name.lowercase() + " " + it.value }}")
        found.forEach { println("  $it") }
        val pace = f.diary.mapNotNull { l -> Regex("PACE (\\d+) fps, slowest (\\d+) ms, sharp (\\d+)%.*heat (-?\\d+)").find(l)?.groupValues?.drop(1)?.map { it.toInt() } }
        if (pace.isNotEmpty()) println("  frames a second ${pace.minOf { it[0] }} to ${pace.maxOf { it[0] }}, slowest frame ${pace.maxOf { it[1] }} ms, sharpness ${pace.minOf { it[2] }} to ${pace.maxOf { it[2] }}%, heat ${pace.maxOf { it[3] }}")
        // the part no replay can tell: what the player read, pressed and marked
        for (l in f.diary) { val w = l.split(' ', limit = 4); if (w.size == 4 && Regex("^(MARK|words|read for|BUTTON|PAUSED|APP|NOW|CRASH|PICTURE|GRAPHICS|TOUCH|LEFT)").containsMatchIn(w[3])) println("  %6s  %s".format(w[0], w[3])) }
        return same
    }
}
