package com.uruj.starripper.desktop

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.uruj.starripper.Pages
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
                    "week" -> { save.num("wk_done", q[1].toLong()); if (q.getOrNull(2) == "rest") save.num("wk_at", com.uruj.starripper.meta.Week.of(today()) + 1) else save.num("wk_n" + q[1], (progress.week.need * 0.58).toLong()); menu(); run(0.6f); pages.open(Pages.Page.MISSIONS); run(0.6f); shot("week"); pages.close() }
                    "guide" -> { save.seen = -1L; menu(); run(0.4f); pages.show(q[1].toInt()); run(1f); shot("guide"); pages.close() }
                    "result" -> { save.num("wk_n0", 330L); save.runs = 9; begin(0); useBot(Bot(3, Thumb.KEEN)); until(400f) { mode == Mode.RESULT }; run(4f); shot("result"); useBot(null) }
                    "sharp" -> { flyFrom(1, 5L); while (sim.offer != null) sim.choose(0); useBot(Bot(5, Thumb.SHARP)); run(12f); for (k in listOf(0.62f, 0.80f, 0.92f, 1f)) { renderer.resize(renderer.outW, renderer.outH, k); drawing = true; frame(0.0005f); drawing = false; Shots.grab("${a[0]}/sharp_${(k * 100).toInt()}.png") }; useBot(null) }
                    "signs" -> { begin(2); while (sim.offer != null) sim.choose(0); useBot(Bot(4, Thumb.KEEN)); for (w in listOf(Ev.HIT, Ev.SERPENT_CUT, Ev.HUNTER_HURT, Ev.GRAZE)) { val seen = intArrayOf(0); val was = sim.hitsTaken; until(90f) { sim.dead || (if (w == Ev.HIT) sim.hitsTaken > was else if (w == Ev.SERPENT_CUT) sim.trail.cuts > sim.trail.broken + 0 && sim.trail.it?.hurt ?: 0f > 0.9f else if (w == Ev.HUNTER_HURT) sim.pack.all.any { it.hurt > 0.9f } else sim.pack.all.any { it.bumped > 0f }).also { if (it) seen[0]++ } }; if (sim.dead) { begin(2); while (sim.offer != null) sim.choose(0); useBot(Bot(9, Thumb.KEEN)) } else { run(0.12f); shot("sign_" + w.name.lowercase()) } }; useBot(null) }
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
