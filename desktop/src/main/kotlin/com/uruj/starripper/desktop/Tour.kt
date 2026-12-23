package com.uruj.starripper.desktop

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.uruj.starripper.StarRipper
import com.uruj.starripper.sim.Bot
import com.uruj.starripper.sim.Tuning

/** Walks through every screen of the real game with a fixed clock and saves each one. args: outDir w h skill [w/ timed run shots t1 t2 ...] */
object Tour {
    @JvmStatic fun main(a: Array<String>) {
        val out = a[0]; val w = a[1].toInt(); val h = a[2].toInt(); val skill = a[3].toFloat(); val at = a.drop(4).map { it.toFloat() }
        val cfg = Shots.config(w, h)
        System.setProperty("user.home", out)
        Lwjgl3Application(object : StarRipper(DesktopPlatform(false)) {
            var n = 0
            fun shot() { drawing = true; frame(1 / 60f); drawing = false; Shots.grab("$out/f%03d.png".format(n++)) }
            fun run(sec: Float) { var t = 0f; while (t < sec) { t += 1 / 60f; frame(1 / 60f) } }
            override fun render() {
                drawing = false
                run(4f); shot()
                openSettings(); run(0.1f); shot()
                begin(0); run(0.8f); shot()
                useBot(Bot(3, skill))
                for (t in at) { while (sim.time < t && !sim.dead && mode == Mode.PLAY) frame(1 / 60f); if (mode == Mode.PLAY) shot() }
                setPaused(true); run(0.1f); shot(); setPaused(false)
                var guard = 0
                while (mode != Mode.RESULT && guard++ < 60 * 400) frame(1 / 60f)
                run(1.1f); shot(); run(3f); shot()
                currentPainting()?.let { println("painting " + paintingFile(it).file().absolutePath + " time=" + sim.time + " score=" + sim.score.toLong()) }
                Gdx.app.exit()
            }
        }, cfg)
    }
}
