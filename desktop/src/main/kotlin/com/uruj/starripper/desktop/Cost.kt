package com.uruj.starripper.desktop

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.uruj.starripper.StarRipper
import com.uruj.starripper.sim.Bot

/** What a frame costs to draw here, so two builds can be compared. args: outDir w h depth */
object Cost {
    @JvmStatic fun main(a: Array<String>) {
        System.setProperty("user.home", a[0])
        Lwjgl3Application(object : StarRipper(DesktopPlatform(false)) {
            override fun render() {
                if (a.size > 4) { end(a[3].toInt()); return }
                val pass = LinkedHashMap<String, Double>(); var at = 0L; val ms = ArrayList<Double>(); drawing = false
                for (seed in 1L..3L) {          // the same three flights every time, at the sharpness a phone draws them
                    flyFrom(a[3].toInt(), seed * 77); renderer.resize(a[1].toInt(), a[2].toInt(), 0.79f)
                    useBot(Bot(seed, com.uruj.starripper.sim.Thumb.SHARP)); var frames = 0
                    renderer.mark = { n -> Gdx.gl.glFinish(); val t = System.nanoTime(); pass.merge(n, (t - at) / 1e6, Double::plus); at = t }
                    while (sim.time < 60f && mode == Mode.PLAY && frames < 60 * 90) {
                        if (sim.mass < 45f) sim.mass = 45f; while (sim.offer != null) sim.choose(0); if (sim.routes != null) sim.take(0)
                        drawing = frames++ % 30 == 0
                        if (!drawing) { frame(1 / 60f); continue }
                        Gdx.gl.glFinish(); val t = System.nanoTime(); at = t; frame(1 / 60f); Gdx.gl.glFinish(); ms += (System.nanoTime() - t) / 1e6
                    }
                }
                ms.sort(); println("depth ${a[3]}: ${ms.size} frames, middle %.1f ms, slowest tenth from %.1f ms, slowest %.1f".format(ms[ms.size / 2], ms[ms.size * 9 / 10], ms.last()))
                println("   " + pass.entries.joinToString("  ") { "${it.key} %.1f".format(it.value / ms.size) })
                Gdx.app.exit()
            }
            /** Every frame from the last blow on a giant until the next galaxy is under way, against ordinary flight just before it. */
            private fun end(depth: Int) {
                val all = java.util.TreeMap<Int, ArrayList<Double>>()
                for (seed in 1..3) {
                    begin(depth); useBot(Bot(seed.toLong(), com.uruj.starripper.sim.Thumb.SHARP)); drawing = false; val at = sim.giantsKilled; var g = 0
                    while (sim.giantsKilled == at && g++ < 60 * 300) {
                        if (sim.dead) { begin(depth); useBot(Bot(seed + g.toLong(), com.uruj.starripper.sim.Thumb.SHARP)) }
                        if (sim.mass < 40f) sim.mass = 40f; drawing = sim.giant != null && g % 3 == 0
                        if (drawing) { Gdx.gl.glFinish(); val t = System.nanoTime(); frame(1 / 60f); Gdx.gl.glFinish(); all.getOrPut(-1) { ArrayList() } += (System.nanoTime() - t) / 1e6 } else frame(1 / 60f)
                    }
                    var t0 = 0f; drawing = true
                    while (t0 < 6f) { Gdx.gl.glFinish(); val t = System.nanoTime(); frame(1 / 60f); Gdx.gl.glFinish(); all.getOrPut((t0 * 2).toInt()) { ArrayList() } += (System.nanoTime() - t) / 1e6; t0 += 1 / 60f; if (sim.offer != null && t0 > 2.5f) sim.choose(0); if (sim.routes != null && t0 > 3.5f) sim.take(0) }
                }
                for ((k, v) in all) { v.sort(); println((if (k < 0) "giant awake " else "%.1f s after  ".format(k / 2f)) + "middle %.1f  slowest %.1f ms".format(v[v.size / 2], v.last())) }
                Gdx.app.exit()
            }
        }, Shots.config(a[1].toInt(), a[2].toInt()))
    }
}
