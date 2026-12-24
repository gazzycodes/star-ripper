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
                drawing = false; begin(a[3].toInt())
                useBot(Bot(3, 0.5f))
                val pass = LinkedHashMap<String, Double>(); var at = 0L
                renderer.mark = { n -> Gdx.gl.glFinish(); val t = System.nanoTime(); pass.merge(n, (t - at) / 1e6, Double::plus); at = t }
                val ms = ArrayList<Double>(); var frames = 0
                while (sim.time < 60f && mode == Mode.PLAY) {
                    drawing = frames++ % 20 == 0
                    if (!drawing) { frame(1 / 60f); continue }
                    Gdx.gl.glFinish(); val t = System.nanoTime(); at = t; frame(1 / 60f); Gdx.gl.glFinish(); ms += (System.nanoTime() - t) / 1e6
                }
                ms.sort(); println("depth ${a[3]}: ${ms.size} frames, middle %.1f ms, slowest tenth from %.1f ms, slowest %.1f".format(ms[ms.size / 2], ms[ms.size * 9 / 10], ms.last()))
                println("   " + pass.entries.joinToString("  ") { "${it.key} %.1f".format(it.value / ms.size) })
                Gdx.app.exit()
            }
        }, Shots.config(a[1].toInt(), a[2].toInt()))
    }
}
