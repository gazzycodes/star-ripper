package com.uruj.starripper.desktop

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.uruj.starripper.Pages
import com.uruj.starripper.StarRipper
import com.uruj.starripper.sim.*

/** Walks through everything there is to see, at a phone's full size, so each picture can be judged up close. args: outDir w h part ... (sky:DEPTH, giant:DEPTH, hunter, serpent, hole, burning, menus) */
object Beauty {
    @JvmStatic fun main(a: Array<String>) {
        System.setProperty("user.home", a[0])
        Lwjgl3Application(object : StarRipper(DesktopPlatform(false)) {
            fun shot(name: String) { drawing = true; frame(1 / 60f); drawing = false; Shots.grab("${a[0]}/$name.png") }
            fun run(sec: Float) { var t = 0f; while (t < sec) { t += 1 / 60f; frame(1 / 60f) } }
            fun until(max: Float, f: () -> Boolean): Boolean { var t = 0f; while (t < max && !f()) { t += 1 / 60f; frame(1 / 60f); if (sim.offer != null) sim.choose(0); if (sim.routes != null) sim.take(0) }; return f() }
            fun fx() = sim.trail.let { q -> val b = q.it!!; var near = 99f; var i = 0f; while (i < b.length) { near = minOf(near, kotlin.math.hypot(q.x(b.lag + i) - sim.x, q.y(b.lag + i) - sim.y)); i += 0.05f }; near > 2.5f && kotlin.math.hypot(q.x(b.lag) - sim.x, q.y(b.lag) - sim.y) < 9f && kotlin.math.hypot(q.x(b.lag + b.length) - sim.x, q.y(b.lag + b.length) - sim.y) < 9f }
            /** Tries flights until one gets there alive. */
            fun find(d: Int, max: Float, f: () -> Boolean): Boolean { for (s in 0 until 14) { flyFrom(d, 77L + s); while (sim.offer != null) sim.choose(0); useBot(Bot(5L + s, Thumb.SHARP)); if (until(max) { sim.dead || f() } && !sim.dead) return true }; return false }
            override fun render() {
                drawing = false; save.hints = false; save.replay = false; save.runs = 9; run(0.5f)
                for (p in a.drop(3)) { val q = p.split(":"); val d = q.getOrNull(1)?.toInt() ?: 0; when (q[0]) {
                    "sky" -> { find(d, 9f) { sim.time > 8f && sim.tether != null }; shot("sky${d}_a"); find(d, 30f) { sim.time > 20f && sim.tether == null }; shot("sky${d}_b") }
                    "giant" -> { find(d, 120f) { sim.giant != null && sim.tether === sim.giant }; run(0.4f); shot("giant$d") }
                    "hunter" -> { find(1, 90f) { sim.pack.all.any { it.locked } }; shot("hunter_aims"); until(9f) { sim.pack.all.any { it.open } }; run(0.15f); shot("hunter_open") }
                    "serpent" -> { var k = 0; fun whole() = sim.trail.it.let { it != null && it.age > 1.5f && it.lag < 1.15f && fx() }
                        while (k < 3 && find(3 + k % 2, 60f) { sim.tether != null && whole() }) { shot("serpent_a${k++}") }
                        find(3, 60f) { sim.trail.it.let { it != null && it.lag < 0.45f && sim.trail.known > 3f } }; shot("serpent_near"); val c = sim.trail.cuts; if (until(30f) { sim.trail.cuts > c || sim.dead } && !sim.dead) { run(0.10f); shot("serpent_cut") } }
                    "hole" -> { find(2, 90f) { sim.blackHole && sim.mass > 90f && sim.tether != null }; shot("hole") }
                    "burning" -> { find(2, 90f) { sim.stars.any { it.burning && it.fuse < 1.6f && it !== sim.tether && kotlin.math.hypot(it.x - sim.x, it.y - sim.y) < 9f } }; shot("burning") }
                    "menus" -> { useBot(null); menu(); run(2f); shot("menu_title"); for (g in listOf(Pages.Page.GUIDE, Pages.Page.MISSIONS, Pages.Page.TAILS, Pages.Page.DAILY, Pages.Page.MAP, Pages.Page.RECORDS)) { pages.open(g); drawing = true; run(0.5f); shot("menu_" + g.name.lowercase()); pages.close() } }
                } }
                Gdx.app.exit()
            }
        }, Shots.config(a[1].toInt(), a[2].toInt()))
    }
}
