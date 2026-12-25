package com.uruj.starripper.desktop

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.uruj.starripper.StarRipper
import com.uruj.starripper.sim.*

/** Pictures of the things that have to be understood at a glance. args: outDir w h part ... (burning, death, lesson, meet:ID[:DEPTH], practice:ID) */
object Look {
    @JvmStatic fun main(a: Array<String>) {
        System.setProperty("user.home", a[0])
        Lwjgl3Application(object : StarRipper(DesktopPlatform(false)) {
            var n = 0
            fun run(sec: Float) { var t = 0f; while (t < sec) { t += 1 / 60f; frame(1 / 60f) } }
            fun shot(name: String) { drawing = true; frame(1 / 60f); drawing = false; Shots.grab("${a[0]}/f%02d_$name.png".format(n++)) }
            fun until(max: Float, f: () -> Boolean): Boolean { var t = 0f; while (t < max && !f()) { t += 1 / 60f; frame(1 / 60f) }; return f() }
            override fun render() {
                drawing = false; run(0.5f)
                for (p in a.drop(3)) { val q = p.split(":"); when (q[0]) {
                    "burning" -> { practice(14); useBot(Bot(3, Thumb.LATE)); until(30f) { sim.stars.any { it.burning && it.fuse < 2.9f } }; repeat(7) { shot("burning"); run(0.42f) }; useBot(null) }
                    "death" -> { begin(1); while (sim.offer != null) sim.choose(0); useBot(Bot(8, Thumb.LATE)); until(300f) { mode == Mode.DYING }; for (k in 0..6) { shot("death"); run(0.25f) }; useBot(null); run(4f) }
                    "lesson" -> { learn(); run(1.4f); shot("lesson"); }
                    "sky" -> for (d in listOf(0, 1, 4)) { begin(d); while (sim.offer != null) sim.choose(0); useBot(Bot(5, Thumb.SHARP)); run(9f); useBot(null); for (w in listOf(true, false)) { renderer.slowSky = w; drawing = true; frame(0.0005f); drawing = false; Shots.grab("${a[0]}/sky$d$w.png") } }
                    "practice" -> { practice(q[1].toInt()); run(1.4f); shot("practice"); useBot(Bot(3, Thumb.LATE)); run(7f); shot("practice"); useBot(null) }
                    "meet" -> { val id = q[1].toInt(); save.hints = true; save.vet = false; save.met = (1L shl id).inv(); var k = 0; while (k++ < 12 && save.met shr id and 1L == 0L) { begin(q.getOrNull(2)?.toInt() ?: 2); while (sim.offer != null) sim.choose(0); useBot(Bot(40L + k, Thumb.SHARP)); until(200f) { save.met shr id and 1L == 1L || mode != Mode.PLAY } }; useBot(null); run(1.4f); shot("meet$id") }
                } }
                Gdx.app.exit()
            }
        }, Shots.config(a[1].toInt(), a[2].toInt()))
    }
}
