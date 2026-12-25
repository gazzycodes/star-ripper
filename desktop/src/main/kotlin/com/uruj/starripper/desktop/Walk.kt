package com.uruj.starripper.desktop

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.uruj.starripper.Pages
import com.uruj.starripper.StarRipper
import com.uruj.starripper.sim.Bot
import com.uruj.starripper.sim.Power
import com.uruj.starripper.sim.Route
import com.uruj.starripper.sim.Thumb
import com.uruj.starripper.sim.Tutor
import com.uruj.starripper.sim.Twist

/** Pictures of every menu and of each lesson, as a new player and as an old one. args: outDir w h [new|menus|result ...] */
object Walk {
    @JvmStatic fun main(a: Array<String>) {
        val out = a[0]; val h = a[2].toInt(); val parts = a.drop(3).ifEmpty { listOf("new", "menus", "result") }
        System.setProperty("user.home", out)
        Lwjgl3Application(object : StarRipper(DesktopPlatform(false)) {
            var n = 0
            fun run(sec: Float) { var t = 0f; while (t < sec) { t += 1 / 60f; frame(1 / 60f) } }
            fun shot(name: String) { drawing = true; frame(1 / 60f); drawing = false; Shots.grab("$out/f%03d_$name.png".format(n++)) }
            fun ok(v: Boolean) { println(if (v) "ok" else "WRONG") }
            fun tap(word: String) {
                frame(1 / 60f); val b = button(word) ?: run { println("NO BUTTON $word"); return }
                val x = b.first.toInt(); val y = h - b.second.toInt()
                Gdx.input.inputProcessor.touchDown(x, y, 0, 0); frame(1 / 60f); Gdx.input.inputProcessor.touchUp(x, y, 0, 0); frame(1 / 60f)
            }
            override fun render() {
                drawing = false
                if ("new" in parts) {
                    run(2f); shot("title_new"); tap("PLAY"); useBot(Bot(3, Thumb.LATE))
                    var at = -1; var g = 0
                    while (tutor?.done == false && g++ < 60 * 200) { frame(1 / 60f); val t = tutor!!; if (t.at != at && t.time > 1.6f) { at = t.at; shot("lesson$at") } }
                    println("tutorial took ${g / 60} s"); run(2.5f); shot("ready"); useBot(null); tap("START A RUN"); run(0.6f); shot("first_run")
                }
                save.runs = 12; save.best = 111564; save.reached = 4; save.stars = 430; save.giants = 9; save.perfect = 51; save.num("xp", 700); save.taught = true; save.num("done0", 1); save.num("slot0", 0)
                if ("menus" in parts) {
                    run(0.1f); if (mode == Mode.PLAY) { setPaused(true); tap("Main menu") }
                    run(2f); shot("title"); tap("Guide"); for (t in listOf("STARS", "DANGERS", "GIANTS", "POWERS")) { tap(t); run(0.5f); shot(t); if (button("next") != null) { tap("next"); run(0.4f); shot(t + "2") } }; tap("DONE")
                    tap("Missions"); shot("missions"); tap("DONE"); tap("Tails"); run(0.5f); shot("tails"); tap("DONE"); tap("Daily sky"); shot("daily"); tap("FLY"); run(1.2f); shot("daily_start")
                    useBot(Bot(2, Thumb.SHARP)); run(12f); shot("daily_run"); setPaused(true); shot("paused"); setPaused(false); useBot(null)
                    sim.offer = listOf(Power.FOCUS, Power.SHELL, Power.COLD); run(1f); shot("offer"); sim.choose(0)
                    sim.routes = listOf(Route(false, null), Route(true, Twist.REGROW)); run(1f); shot("ways"); sim.take(1); run(0.5f); shot("wild")
                }
                if ("five" in parts || "hunter" in parts) {
                    begin(0); useBot(Bot(5, Thumb.SHARP)); run(5f)
                    val moods = com.uruj.starripper.sim.Hunter.Mood.values()
                    for ((i, m) in listOf(moods[0], moods[1], moods[1], moods[2], moods[3]).withIndex()) {
                        sim.pack.all.clear(); sim.heat = 2.4f; val z = com.uruj.starripper.sim.Tuning.viewWidth(sim.mass) / 22f
                        sim.pack.all += com.uruj.starripper.sim.Hunter(sim.x + 6.5f * z, sim.y - 9f, 1.55f * z, 2, 0.3f).also { it.mood = m; it.age = 5f; it.clock = when (i) { 1 -> 0.3f; 2 -> 0.75f; else -> 0.1f }; it.look = if (i == 3) 2.6f else 2.2f; it.ready = if (i == 2) 0.8f else 0.3f; if (m == moods[2]) { it.vx = -30f; it.vy = 18f }; if (i == 0) { it.vx = -8f; it.vy = 4f } }
                        run(0.05f); shot("hunter$i"); run(0.6f)
                    }
                }
                if ("five" in parts) {
                    for (w in com.uruj.starripper.sim.Wonder.values()) { sim.rare.stop(); if (sim.dead) { begin(0); useBot(Bot(6, Thumb.SHARP)); run(4f) }; sim.mass = 30f; sim.rare.begin(w); sim.pack.all.clear(); run(if (w.ordinal == 0) 3.2f else 1.6f); shot(w.name); if (w.ordinal == 0) { run(1.5f); shot("STARFALL2") } }
                    sim.rare.stop(); for (d in listOf(0, 3)) { begin(d); if (d > 0) { run(1f); shot("start$d"); for (k in 0..1) { sim.choose(0) } }; sim.heat = 8.2f; sim.mass = 40f; useBot(Bot(5L + d, Thumb.SHARP)); run(1f); for (o in sim.stars.filter { it.fuse > 90f && !it.dense }.take(8)) o.fuse = 1.5f + (o.seed * 1.2f); run(0.7f); shot("danger8_$d") }
                    save.reached = 3; for (d in listOf(1, 3, 6)) { begin(0); run(0.4f); sim.depth = d; sim.galaxy = com.uruj.starripper.sim.Galaxies.at(d); sim.routes = listOf(Route(false, null), Route(true, Twist.REGROW)); run(1.4f); shot("ways$d") }
                    if (mode == Mode.PLAY) { setPaused(true); tap("Main menu") }; run(1.5f); shot("title5"); tap("Journey map"); run(0.3f); shot("map"); tap("galaxy 2"); run(0.2f); shot("map2"); ledger.finish(false); run(0.2f); tap("galaxy 4"); run(0.2f); shot("map_open"); tap("Back")
                    tap("Guide"); for (t in listOf("DANGERS", "RARE")) { tap(t); run(0.5f); shot(t); if (button("next") != null) { tap("next"); run(0.4f); shot(t + "2") } }; tap("DONE")
                }
                if ("chase" in parts) {
                    save.best = 6000; begin(0); useBot(Bot(5, Thumb.SHARP)); run(9f); shot("chase"); var g = 0
                    while (sim.score < 6000 && g++ < 60 * 100) frame(1 / 60f); for (k in 0 until 6) { run(1.4f); shot("toast$k") }
                }
                if ("meets" in parts) {          // every first meeting, a second after it came up
                    save.runs = 1; save.taught = true; save.vet = false; val got = HashSet<Long>(); var k = 0L; var secs = 0f; var last = 0L
                    var hurt = 0; var all = 0; watch = { e -> if (explaining && (e.type == com.uruj.starripper.sim.Ev.HIT || e.type == com.uruj.starripper.sim.Ev.BITE || e.type == com.uruj.starripper.sim.Ev.BEAM || e.type == com.uruj.starripper.sim.Ev.COMET || e.type == com.uruj.starripper.sim.Ev.DEATH)) { hurt++; println("HURT while explaining: ${e.type} ${sim.cause}") } }
                    while (k < 60) {
                        begin((k % 6).toInt()); if (k % 4 == 3L) sim.heat = 8.9f; useBot(Bot(11L + k, Thumb.AVERAGE)); var g = 0; var t = 0f; last = save.met
                        while (mode == Mode.PLAY && g++ < 60 * 150) { frame(1 / 60f); if (save.met != last) { val id = com.uruj.starripper.meta.Meets.all.firstOrNull { (save.met xor last) shr it.id and 1L == 1L }; last = save.met; all++; run(1.2f); if (id != null) { got += id.id.toLong(); shot("meet${id.id}"); println("run $k at %.0f s: ${id.title}".format(sim.time)) } } }
                        k++; if (k % 5 == 0L) save.met = 0L
                    }
                    println("$hurt of $all explanations were interrupted by a hit"); println("${got.size} of ${com.uruj.starripper.meta.Meets.all.size} met in $k runs, missing " + com.uruj.starripper.meta.Meets.all.filter { it.id.toLong() !in got }.joinToString { it.title })
                }
                if ("replay" in parts) {
                    save.runs = 3; save.taught = true; save.hints = false; var k = 0L; var shots = 0; val seen = HashSet<Any>()
                    while (k < 40 && shots < 9) {
                        begin((k % 5).toInt()); useBot(Bot(100 + k, Thumb.LATE)); var g = 0
                        while (mode != Mode.REPLAY && mode != Mode.RESULT && g++ < 60 * 300) frame(1 / 60f)
                        println("run $k ended by ${sim.cause}, replay ${mode == Mode.REPLAY}")
                        if (mode == Mode.REPLAY && seen.add(sim.cause)) { drawing = true; run(0.7f); shot("${sim.cause}_a"); drawing = true; run(0.9f); shot("${sim.cause}_b"); while (mode == Mode.REPLAY) { drawing = true; frame(1 / 60f); if (modeTime() > 2.55f) { shot("${sim.cause}_c"); break } }; shots++ }
                        k++
                    }
                }
                if ("practice" in parts) {
                    save.runs = 3; save.taught = true; save.reached = 6; save.seen = -1L; run(1f); tap("Guide"); run(0.4f); shot("guide"); tap("DANGERS"); run(0.4f); shot("dangers"); tap("GIANTS"); run(0.4f); shot("giants"); tap("DONE")
                    for (id in Tutor.practice.keys) { practice(id); useBot(Bot(5, Thumb.AVERAGE)); run(5f); shot("p$id"); if (id == 0) { var g = 0; while (tutor?.done == false && g++ < 6000) frame(1 / 60f); run(2f); shot("mastered") } }
                    useBot(null); tap("pause"); run(0.2f); shot("paused"); tap("Leave practice"); tap("Guide"); tap("try STAR"); useBot(Bot(5, Thumb.AVERAGE)); var g = 0; while (tutor?.done == false && g++ < 6000) frame(1 / 60f); run(2f); shot("done2"); useBot(null); tap("BACK TO THE GUIDE"); run(0.3f); shot("guide_back")
                    tap("DONE"); tap("settings"); run(0.2f); shot("settings"); tap("Show frame rate"); tap("DONE"); begin(0); useBot(Bot(3, Thumb.HOLDER)); g = 0; while (mode != Mode.RESULT && g++ < 60 * 300) frame(1 / 60f); run(3f); shot("result_fps")
                }
                if ("sheets" in parts) {          // the menus of someone who has played a lot
                    save.runs = 40; save.taught = true; save.reached = 3; save.num("xp", com.uruj.starripper.meta.Progress.at(33)); save.num("mdone", 30); for (i in 0..30) save.num("done$i", 1); for (i in 0..2) save.num("slot$i", 0); progress = com.uruj.starripper.meta.Progress(save); save.best = 90000
                    run(1f); shot("title"); tap("Missions"); run(0.3f); shot("missions"); tap("Swap"); run(0.3f); shot("swapped"); ok(button("Swap") == null); tap("DONE"); tap("Tails"); run(0.5f); shot("tails1"); tap("next"); run(0.5f); shot("tails2"); tap("DONE")
                    for (l in listOf("MAGMA", "VENOM", "ROSE FIRE", "SIGNAL", "FIRE AND ICE", "STARLIGHT", "SUPERNOVA", "TRUE NORTH")) { val k = com.uruj.starripper.meta.Look.values().first { it.title == l }; save.num("xp", com.uruj.starripper.meta.Progress.at(60)); save.mastered = -1L; save.look = k.ordinal; save.hints = false; begin(0); useBot(Bot(5, Thumb.SHARP)); run(7f); shot(l.replace(" ", "")) }
                    save.replay = false; for (k in 0..2) { begin(0); useBot(Bot(60L + k, Thumb.KEEN)); var g = 0; while (mode != Mode.RESULT && g++ < 60 * 300) frame(1 / 60f); run(3.2f); shot("result$k") }
                }
                if ("skip" in parts) {          // someone who skips the lessons and only taps
                    save.num("xp", 0); save.num("done0", 0); save.runs = 0; save.best = 0; save.reached = 0; save.stars = 0; save.giants = 0; save.perfect = 0; save.taught = false; save.timed = 0
                    toMenu(); run(1f); shot("title_new"); tap("PLAY"); run(0.3f); tap("Skip tutorial"); useBot(Bot(3, Thumb.TAPPER))
                    var k = 0; var was = 0; var t = 0f; while (mode == Mode.PLAY && t < 150f) { frame(1 / 60f); t += 1 / 60f; if (sim.clinging && k < 2) { run(0.25f); k++; shot("clinging$k") }; if (sim.rippedTotal != was && was < 4) { was = sim.rippedTotal; run(0.5f); shot("star$was") }; if (sim.rare.now != null && was < 90) { was = 99; run(2.5f); shot("starfall") } }
                    var g = 0; while (mode != Mode.RESULT && g++ < 60 * 100) frame(1 / 60f); run(3.4f); shot("result_first"); toMenu(); run(1f); shot("title_second"); tap("Records"); shot("records_first"); tap("DONE")
                    begin(0); useBot(null); g = 0; while (mode != Mode.RESULT && g++ < 60 * 100) frame(1 / 60f); run(3f); shot("result_nothing"); toMenu()
                }
                if ("records" in parts) {
                    save.best = 135505; save.num("bestHard", 48200); save.num("bestTime", 227); save.num("bestChain", 31); save.num("r_stars", 96); save.num("r_giants", 4); save.num("r_perfect", 41); save.num("r_row", 6); save.num("r_mass", 212); save.num("r_danger", 14); save.num("r_hunters", 9); save.num("t_seconds", 15400); save.runs = 143; save.stars = 5210; save.giants = 122
                    save.num("n_0", 81); save.num("q_0", 1000000 - 214); save.num("n_1", 34); save.num("q_1", 1000000 - 307); save.num("n_2", 7); save.num("q_2", 1000000 - 418); for ((i, v) in listOf(30045L, 12200, 54000, 81000, 23000, 7000, 135505, 64000, 48000, 92000, 15000, 71000, 110200).withIndex()) records.landed(v)
                    toMenu(); run(1f); shot("title_records"); tap("Records"); shot("records"); tap("DONE")
                }
                if ("beyond" in parts) {          // skies behind the map, from different runs
                    save.hints = false; save.replay = false; save.reached = 6; ledger.finish(false)
                    for (k in 0 until 10) { flyFrom(6 + k % 4, 40L + k); for (q in 0..2) if (sim.offer != null) sim.choose(0); useBot(Bot(5L + k, Thumb.SHARP)); sim.powers += Power.SPARE; sim.powers += Power.SPARE; run(7f); shot("sky$k"); println("$k ${sim.galaxy.name}: ${sim.galaxy.danger} | ${sim.galaxy.fight} | ${sim.galaxy.twists} shape ${sim.galaxy.shape} stars ${sim.stars.size}") }
                    for (k in 0..3) { flyFrom(6, 60L + k); for (q in 0..2) if (sim.offer != null) sim.choose(0); useBot(Bot(5L + k, Thumb.SHARP)); for (q in 0..5) sim.powers += Power.SPARE; sim.mass = 50f; run(1f); sim.ripped = 99; var g = 0; while (sim.tether?.kind != com.uruj.starripper.sim.Kind.GIANT && g++ < 1200) frame(1 / 60f); run(0.5f); shot("giant$k") }
                    if (mode != Mode.TITLE) { toMenu() }; tap("Journey map"); run(0.2f); shot("map"); tap("behind the map"); run(0.2f); shot("map_behind")
                }
                if ("result" in parts) { begin(0); useBot(Bot(3, Thumb.KEEN)); var g = 0; while (mode != Mode.RESULT && g++ < 60 * 400) frame(1 / 60f); run(3.5f); shot("result"); beginDaily(); useBot(Bot(4, Thumb.SHARP)); g = 0; while (mode != Mode.RESULT && g++ < 60 * 400) { frame(1 / 60f); if (sim.time > 60f) useBot(Bot(4, Thumb.HOLDER)) }; run(3.5f); shot("result_daily") }
                Gdx.app.exit()
            }
        }, Shots.config(a[1].toInt(), h))
    }
}
