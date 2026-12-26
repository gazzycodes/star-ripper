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
            private var beat = 1
            private fun touch(secs: Float = 0.05f) { val q = Gdx.input.inputProcessor; q.touchDown(Gdx.graphics.width / 2, Gdx.graphics.height / 2, 0, 0); run(secs); q.touchUp(Gdx.graphics.width / 2, Gdx.graphics.height / 2, 0, 0); frame(1 / 60f) }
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
                    "crisp" -> for (d in 0..3) { flyFrom(d, 40L + d); while (sim.offer != null) sim.choose(0); useBot(Bot(5, Thumb.SHARP)); run(8f); useBot(null); run(2.2f)          // the same still moment, drawn small and enlarged, against itself drawn in full
                        for (k in listOf(0.79f, 0.86f, 1f)) { renderer.resize(renderer.outW, renderer.outH, k); drawing = true; frame(0f); drawing = false; Shots.grab("${a[0]}/crisp${d}_${(k * 100).toInt()}.png") }; useBot(null) }
                    "start" -> { save.hints = false; begin(0); run(3f); shot("start"); beginDaily(); run(3f); shot("start_daily"); begin(2); while (sim.offer != null) sim.choose(0); run(3f); shot("start_deep"); touch(); run(13f); shot("left_alone"); setPaused(false)
                        // a thumb that touches now and then and breaks nothing: the first free crash, and the moment crashes begin to count
                        for (k in 0..9) { flyFrom(0, 100L + k); touch(); var h = 0; watch = { e -> if (e.type == Ev.HIT && e.n == 2) h++ }; while (h == 0 && sim.time < 30f && sim.beginner) { if (beat++ % 420 == 419) touch(0.02f); frame(1 / 60f) }; if (h == 0) continue
                            run(0.25f); shot("free_crash"); while (sim.beginner && sim.time < 35f) { if (beat++ % 420 == 419) touch(0.02f); frame(1 / 60f) }; if (sim.rippedTotal > 0) continue; run(0.4f); shot("calm_over"); break }; watch = null; save.hints = true }
                    // a star that a giant takes, step by step, and a crash that came too fast to see
                    "eaten" -> { save.hints = false; for (hole in listOf(false, true)) for (k in 0..40) { flyFrom(0, 500L + k); useBot(Bot(40L + k, Thumb.KEEN)); if (!hole) sim.ripped = 13; var n = 0; while (mode == Mode.PLAY && n++ < 60 * 40 && sim.stars.none { it.eaten > 0.04f && it.eaten < 0.1f && it.hole == hole && it.r0 > 1.8f && (hole || kotlin.math.hypot(it.x - sim.x, it.y - sim.y) < 17f) }) { if (hole && n == 300) sim.rare.begin(com.uruj.starripper.sim.Wonder.WORMHOLE); if (sim.offer != null) sim.choose(0); frame(1 / 60f) }
                            if (mode != Mode.PLAY || n >= 60 * 40) continue; for (i in 0..5) { shot(if (hole) "hole_$i" else "eaten_$i"); run(0.07f) }; break }
                        for (k in 0..60) { flyFrom(0, 900L + k); useBot(Bot(80L + k, Thumb.LATE)); var q = 0; watch = { e -> if (e.type == Ev.HIT && e.n == 3) q++ }; var n = 0; while (mode == Mode.PLAY && n++ < 60 * 60 && q == 0) frame(1 / 60f); if (q == 0) continue; run(0.2f); shot("too_fast"); break }; watch = null; useBot(null); save.hints = true }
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
