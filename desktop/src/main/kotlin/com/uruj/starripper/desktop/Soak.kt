package com.uruj.starripper.desktop

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.uruj.starripper.StarRipper
import com.uruj.starripper.sim.*

/** Plays the whole game for hours of game time, with every sound made, frames of uneven length and a drawn picture now and then, and stops on any error. args: outDir seconds seed */
object Soak {
    @JvmStatic fun main(a: Array<String>) {
        System.setProperty("user.home", a[0]); val secs = a[1].toLong(); val rnd = java.util.Random(a[2].toLong()); val from = System.nanoTime()
        Lwjgl3Application(object : StarRipper(DesktopPlatform(false)) {
            var runs = 0; var played = 0.0; var same = 0; var same2 = 0L; var size = 0; var deep = 0; var day = 20_810L
            override fun today() = day
            fun one() {
                val f = if (rnd.nextInt(4) == 0) 0.02f + rnd.nextFloat() * 0.12f else 1f / 120f + rnd.nextFloat() * 0.01f
                drawing = rnd.nextInt(90) == 0; frame(f); played += f
                check(mode != Mode.PLAY || sim.dead || button("PLAY AGAIN") == null) { "the button of a finished run shows during play" }
            }
            fun play() {
                useBot(Bot(rnd.nextLong(), Thumb.values()[rnd.nextInt(Thumb.values().size)])); var g = 0
                val f = flight!!
                watch = { e -> if (e.type == Ev.BURST && sim.chain == 0) same++ }
                val end = played + 400.0
                while (mode == Mode.PLAY && played < end) { one(); if (sim.offer != null && g++ > 60) { sim.choose(rnd.nextInt(3)); g = 0 }; if (sim.routes != null && g++ > 60) { sim.take(rnd.nextInt(2)); g = 0 }; if (sim.finale) { if (g++ > 60) { sim.flyOn(rnd.nextInt(4) > 0); g = 0 } } }
                deep = maxOf(deep, sim.depth); runs++; useBot(null); val t = played + 1.0 + rnd.nextInt(5); while (played < t) one()
                val r = com.uruj.starripper.meta.Flight.read("words around it\n" + f.text() + "more\n").single(); var last: Sim? = null; val off = r.fly { s, _ -> last = s }          // every flight, read back and flown again, ends at the same place
                check(off == -1 && (last == null || last!!.score == f.sim.score && last!!.x == f.sim.x && last!!.dead == f.sim.dead)) { "flight ${f.kind} ${f.extra} of ${f.step} steps flies differently from step $off\n" + f.text().take(600) }; same2 += f.step; size = maxOf(size, f.text().length)
            }
            override fun render() {
                repeat(30) { one() }
                while (System.nanoTime() - from < secs * 1_000_000_000L) {
                    when (rnd.nextInt(8)) { 0 -> { day++; beginDaily() }; 1 -> { learn() }; 2, 3 -> begin(0); 4 -> { save.hard = rnd.nextBoolean(); begin(6 + rnd.nextInt(3)) }; else -> begin(rnd.nextInt(6)) }
                    play()
                }
                println("SOAK GOOD: $runs runs, ${(played / 60).toInt()} minutes of play, as far as sky ${deep + 1}, ${same2 / 7200} minutes flown again the same way, largest log ${size / 1024} KB, $same bursts in the same step as a crash"); Gdx.app.exit()
            }
        }, Shots.config(270, 600))
    }
}
