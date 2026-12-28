package com.uruj.starripper.desktop

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.uruj.starripper.StarRipper
import com.uruj.starripper.sim.Bot
import com.uruj.starripper.sim.Power
import com.uruj.starripper.sim.Thumb

/**
 * Presses every button the way a finger does, through the real touch input, and checks that each one did its job.
 * Then thousands of random taps, holds, back keys, pauses and app switches. args: outDir w h seconds
 */
object Buttons {
    @JvmStatic fun main(a: Array<String>) {
        val out = a[0]; val w = a[1].toInt(); val h = a[2].toInt()
        System.setProperty("user.home", out)
        var bad = 0
        val pf = DesktopPlatform(false)
        Lwjgl3Application(object : StarRipper(pf) {
            var n = 0
            fun ok(what: String, v: Boolean) { println((if (v) "ok    " else "WRONG ") + what); if (!v) bad++ }
            fun run(sec: Float) { var t = 0f; while (t < sec) { t += 1 / 60f; frame(1 / 60f) } }
            fun shot(name: String) { drawing = true; frame(1 / 60f); drawing = false; Shots.grab("$out/f%02d_$name.png".format(n++)) }
            /** Taps the middle of the button with this word on it. */
            fun tap(word: String): Boolean {
                frame(1 / 60f)
                val b = button(word) ?: return false.also { ok("button '$word' is on screen", false) }
                val x = (b.first).toInt(); val y = h - b.second.toInt()
                Gdx.input.inputProcessor.touchDown(x, y, 0, 0); frame(1 / 60f); frame(1 / 60f)
                Gdx.input.inputProcessor.touchUp(x, y, 0, 0); frame(1 / 60f); return true
            }
            /** One short touch where no button is. */
            fun thumb() { frame(1 / 60f); val q = Gdx.input.inputProcessor; q.touchDown(w / 2, h / 2, 0, 0); run(0.05f); q.touchUp(w / 2, h / 2, 0, 0); frame(1 / 60f) }
            fun back() { Gdx.input.inputProcessor.keyDown(com.badlogic.gdx.Input.Keys.BACK); run(0.05f) }
            override fun render() {
                drawing = false
                run(2f); shot("title"); ok("three different missions", progress.active.map { it.id }.toSet().size == 3)
                save.num("probe", 5); val probe = Gdx.app.getPreferences("starripper"); probe.remove("p_probe"); ok("what was just written can be read back at once", save.num("probe") == 5L)
                tap("settings"); shot("settings")
                for ((t, get) in listOf<Pair<String, () -> Boolean>>("Music" to { save.music }, "Sound effects" to { save.sound }, "Vibration" to { save.buzz }, "Screen shake" to { save.shake }, "Battery saver" to { save.saver }, "Explain new things" to { save.hints }, "Show your last moment" to { save.replay }, "Show frame rate" to { save.fps })) {
                    val was = get(); tap(t); val now = get(); tap(t); ok("toggle $t", now != was && get() == was)
                }
                tap("DONE"); run(0.1f); ok("settings closed", button("DONE") == null)
                // a brand new player: the tutorial comes first, and every way through and out of it works
                tap("PLAY"); run(0.5f); ok("a new player gets the tutorial", mode == Mode.PLAY && tutor != null); shot("tutorial")
                tap("Skip tutorial"); ok("it can be skipped straight into a run", tutor == null && mode == Mode.PLAY && save.taught)
                ok("the first flights are gentle", sim.setup.gentle); for (k in 0 until 3) { Gdx.input.inputProcessor.touchDown(200, 500, 0, 0); frame(1 / 60f); frame(1 / 60f); frame(1 / 60f); Gdx.input.inputProcessor.touchUp(200, 500, 0, 0); run(1.6f) }; ok("three quick taps break a star", sim.rippedTotal >= 1); shot("tapped")
                run(1f); back(); val kept = sim; val at0 = sim.time; tap("Tutorial"); ok("tutorial from a paused run", tutor != null && sim !== kept)
                for (i in 0 until com.uruj.starripper.sim.Tutor.lessons.size) { run(0.3f); tap("Skip lesson") }; run(2f); ok("all lessons skipped, the end shows", tutor?.done == true); shot("tutorial_end")
                tap("BACK TO MY RUN"); ok("the run is back exactly as it was", sim === kept && sim.time == at0 && paused && tutor == null); tap("RESUME"); run(0.3f); ok("and goes on", sim.time > at0)
                back(); tap("Tutorial"); run(0.5f); tap("pause"); shot("tutorial_paused"); tap("Skip this lesson"); ok("skip from the pause menu", tutor?.at == 1 && !paused); pause(); resume(); ok("leaving the app pauses the tutorial", paused)
                back(); ok("back leaves it, the run waits", sim === kept && paused)
                for ((t, p) in listOf("Guide" to com.uruj.starripper.Pages.Page.GUIDE, "Missions" to com.uruj.starripper.Pages.Page.MISSIONS)) { tap(t); run(0.2f); ok("$t from pause", pages.page == p); val x = sim.time; run(0.5f); ok("the run waits behind it", sim.time == x); tap("DONE"); ok("$t closes, still paused", pages.page == com.uruj.starripper.Pages.Page.NONE && paused) }
                tap("Main menu"); ok("main menu", mode == Mode.TITLE); run(0.3f)
                tap("Tutorial"); ok("tutorial from the menu", tutor != null); back(); back(); ok("two backs return to the menu", mode == Mode.TITLE && tutor == null); run(0.2f)
                tap("Guide"); for (t in listOf("STARS", "DANGERS", "GIANTS", "POWERS")) { tap(t); run(0.1f) }; while (button("next") != null) { tap("next"); run(0.1f) }; shot("guide_last"); if (button("previous") != null) tap("previous"); rebuildGraphics(); run(0.2f); shot("guide_rebuilt"); back(); ok("back closes the guide", pages.page == com.uruj.starripper.Pages.Page.NONE && mode == Mode.TITLE)
                tap("Missions"); ok("a sheet that stands still is drawn before the game rests", Gdx.graphics.isContinuousRendering); run(1.5f); ok("then it rests", !Gdx.graphics.isContinuousRendering); tap("DONE"); ok("and wakes for a finger", Gdx.graphics.isContinuousRendering); tap("Tails"); run(0.2f); tap("AURORA"); ok("a locked tail stays locked", save.look == 0); save.num("xp", 200); tap("EMBER"); ok("an earned tail can be worn", save.look == 1); tap("STAR FED"); ok("and taken off", save.look == 0); tap("DONE")
                tap("Daily sky"); run(0.1f); ok("the daily sheet", pages.page == com.uruj.starripper.Pages.Page.DAILY); tap("Back"); ok("closes", pages.page == com.uruj.starripper.Pages.Page.NONE && mode == Mode.TITLE); tap("Daily sky"); tap("FLY"); run(0.5f); ok("the daily run starts", mode == Mode.PLAY && sim.setup.fixed); shot("daily")
                val b0 = save.best; useBot(Bot(1, Thumb.HOLDER)); var z = 0; while (mode != Mode.RESULT && z++ < 60 * 200) frame(1 / 60f); run(3f); shot("daily_result"); ok("a daily score is its own", save.best == b0 && save.dayBest > 0); useBot(null); tap("PLAY AGAIN"); ok("again flies the same sky", sim.setup.fixed); back(); tap("Main menu"); run(0.2f)

                tap("PLAY"); run(0.5f); ok("play starts a run", mode == Mode.PLAY); shot("first")
                tap("pause"); ok("pause", paused); shot("paused")
                val t0 = sim.time; run(1f); ok("nothing moves while paused", sim.time == t0)
                tap("RESUME"); ok("resume", !paused); thumb(); run(0.3f); if (sim.time <= t0) println("   stuck at ${sim.time}: mode $mode paused $paused, page ${pages.page}, waiting ${sim.waiting}, t0 $t0"); ok("moving again", sim.time > t0)
                back(); ok("back pauses", paused); tap("Settings"); shot("settings_in_run"); back(); ok("back closes settings first", paused && button("DONE") == null)
                run(1.5f); ok("a paused game rests", !Gdx.graphics.isContinuousRendering); tap("Settings"); tap("DONE"); run(0.05f); ok("closing settings is drawn before it rests", Gdx.graphics.isContinuousRendering && button("RESUME") != null); tap("Restart"); ok("restart", mode == Mode.PLAY && !paused && sim.time < 0.2f)
                // a gift from a giant: each of the three cards, and the world waits
                for (i in 0..2) {
                    sim.offer = listOf(Power.MAW, Power.SENSE, Power.SPARE); run(0.2f)
                    tap(sim.offer!![0].title); ok("a stray tap at once takes nothing", sim.offer != null)
                    run(1f); val t = sim.time; if (i == 0) shot("offer"); run(0.5f); ok("the world waits", sim.time == t)
                    if (i == 1) { back(); ok("pause over the cards", paused); tap("RESUME"); run(0.6f) }
                    if (i == 2) { pause(); resume(); ok("leaving the app over the cards", paused); shot("paused_powers"); tap("RESUME"); run(0.6f) }
                    val p = sim.offer!![i]; tap(p.title); ok("took ${p.title}", sim.has(p) >= 1 && sim.offer == null)
                }
                // two ways on
                for (i in 0..1) {
                    sim.routes = listOf(com.uruj.starripper.sim.Route(false, null), com.uruj.starripper.sim.Route(true, com.uruj.starripper.sim.Twist.DARK)); run(0.2f); tap("THE QUIET"); ok("a stray tap picks no way", sim.routes != null); run(1f); if (i == 0) shot("ways")
                    if (i == 1) { back(); ok("pause over the ways", paused); tap("RESUME"); run(0.6f) }
                    tap(if (i == 0) "THE QUIET" else "THE WILD"); ok("took way $i", sim.routes == null && sim.wild == (i == 1))
                }
                run(1.5f); shot("lights_out")
                run(0.5f); shot("after_offer")
                useBot(Bot(4, Thumb.LATE)); var g = 0
                while (mode != Mode.RESULT && g++ < 60 * 1500) frame(1 / 60f)
                run(3.2f); shot("result"); tap("Share painting"); ok("painting written", Gdx.files.local("shared/star-ripper.png").exists())
                useBot(null); ok("the run was written down", save.stars > 0 && progress.points > 0 && save.best > 0); tap("PLAY AGAIN"); ok("again", mode == Mode.PLAY)
                back(); tap("Main menu"); ok("main menu", mode == Mode.TITLE)
                save.reached = 4; run(0.2f)
                // the map: only places you have reached can be picked, and each says what a start there means
                tap("Journey map"); run(0.1f); ok("the map is open", button("START HERE") != null); shot("map"); tap("galaxy 6"); ok("a galaxy you never reached can't be picked", pages.chart.pick == 4); tap("galaxy 5"); run(0.2f); shot("map_5")
                tap("START HERE"); run(0.2f); ok("starts deeper with gifts to pick", sim.depth == 4 && sim.offer != null && sim.giftsAll == 3); run(1f); shot("deep_offer")
                for (k in 0..2) { run(0.7f); tap(sim.offer!![0].title) }; ok("three picked, then it flies", sim.offer == null && sim.powers.size == 3)
                back(); tap("Main menu"); tap("Journey map"); run(0.1f); tap("Back"); run(0.1f); ok("back from the map", button("START HERE") == null); tap("PLAY"); ok("PLAY always begins at the first galaxy", mode == Mode.PLAY && sim.depth == 0); back(); tap("Main menu")
                // the end of the journey, both answers, and what it opens
                for (stay in listOf(true, false)) {
                    begin(5); useBot(Bot(21, Thumb.SHARP).also { it.waits = true }); g = 0
                    while (!sim.finale && g++ < 60 * 600) { if (sim.mass < 60f && !sim.dead) sim.mass = 60f; if (sim.has(Power.SPARE) < 2) sim.powers += Power.SPARE; frame(1 / 60f); if (mode != Mode.PLAY) { begin(5); useBot(Bot(22L + g, Thumb.SHARP).also { it.waits = true }) } }
                    useBot(null); ok("the finale comes", sim.finale); run(0.3f); val fly = button("FLY ON"); if (fly != null) { Gdx.input.inputProcessor.touchDown(fly.first.toInt(), h - fly.second.toInt(), 0, 0); run(0.05f); Gdx.input.inputProcessor.touchUp(fly.first.toInt(), h - fly.second.toInt(), 0, 0) }; ok("a stray tap decides nothing", sim.finale); run(2.4f); shot("finale")
                    if (stay) { tap("FLY ON"); ok("flying on: a power, then the way", !sim.finale && sim.offer != null); back(); tap("Main menu") }
                    else { tap("Land here"); run(0.1f); ok("landed", sim.dead && sim.retired); g = 0; while (mode != Mode.RESULT && g++ < 600) frame(1 / 60f); run(3f); shot("landed"); tap("Main menu") }
                }
                ok("the finish is written down", ledger.finishes == 2 && ledger.hardOpen); run(0.5f); shot("title_after")
                // records: every number on it comes from what was just played
                tap("Records"); run(0.1f); ok("the records are open", pages.page == com.uruj.starripper.Pages.Page.RECORDS); shot("records"); ok("a giant's time was kept", records.quick(5) > 0 && records.beaten(5) > 0); ok("the last flights are there", records.flights.isNotEmpty()); run(1.5f); ok("the records rest", !Gdx.graphics.isContinuousRendering); tap("DONE"); ok("records closed", pages.page == com.uruj.starripper.Pages.Page.NONE)
                // behind the map
                tap("Journey map"); run(0.1f); tap("behind the map"); run(0.1f); ok("the gate can be picked", pages.chart.pick == 6); shot("map_behind"); tap("START HERE"); run(0.2f); ok("a start behind the map brings three gifts", sim.depth == 6 && sim.offer != null && sim.giftsAll == 3); val sky = sim.galaxy.name
                for (k in 0..2) { run(0.7f); tap(sim.offer!![0].title) }; useBot(Bot(4, Thumb.SHARP)); run(6f); shot("behind"); useBot(null); if (mode == Mode.PLAY) { back(); tap("Restart") } else { run(4f); if (mode == Mode.REPLAY) back(); tap("PLAY AGAIN") }; ok("the next one is another sky", sim.depth == 6 && sim.galaxy.name != sky); back(); tap("Main menu")
                tap("Journey map"); tap("Hard mode"); ok("hard mode is on", save.hard); shot("map_hard"); tap("galaxy 1"); tap("START HERE"); ok("a hard run", sim.setup.hard && sim.level >= 3); useBot(Bot(8, Thumb.KEEN)); g = 0
                while (mode != Mode.RESULT && g++ < 60 * 300) frame(1 / 60f); run(3f); shot("result_hard"); useBot(null); ok("hard has its own best", ledger.best(com.uruj.starripper.meta.Board.HARD) > 0 && ledger.best(com.uruj.starripper.meta.Board.HARD) == sim.score.toLong()); tap("Main menu"); save.hard = false

                // the last moment again: every button on it, and the run is written down whatever comes next
                fun fall(seed: Long) { begin(0); useBot(Bot(seed, Thumb.LATE)); var q = 0; while (mode != Mode.REPLAY && mode != Mode.RESULT && q++ < 60 * 900) frame(1 / 60f); useBot(null) }
                fall(31); ok("a crash is shown again", mode == Mode.REPLAY); run(0.7f); shot("replay"); var runs = save.runs; val pts = progress.points; tap("PLAY AGAIN"); ok("AGAIN works right there", mode == Mode.PLAY && sim.time < 0.2f && save.runs == runs && pts > 0)
                fall(32); run(0.7f); tap("Skip"); ok("it can be skipped", mode == Mode.RESULT); tap("Main menu"); fall(33); run(0.4f); back(); ok("back skips it too", mode == Mode.RESULT); tap("Main menu")
                fall(34); run(4f); ok("it ends by itself", mode == Mode.RESULT); tap("Main menu"); fall(35); run(0.3f); pause(); resume(); rebuildGraphics(); run(0.2f); ok("leaving the app during it does no harm", mode == Mode.RESULT); tap("Main menu")
                fall(36); run(0.7f); tap("Practice this"); ok("straight into practice", tutor != null && tutor!!.entry >= 0); run(1f); tap("Leave"); ok("and out to the menu", mode == Mode.TITLE && tutor == null)
                save.replay = false; fall(37); ok("switched off, it stays away", mode == Mode.RESULT); save.replay = true; tap("Main menu")
                begin(0); useBot(Bot(38, Thumb.HOLDER)); g = 0; runs = save.runs; while (mode == Mode.PLAY && g++ < 60 * 300) frame(1 / 60f); useBot(null); ok("a run counts the moment it ends", save.runs == runs + 1); run(5f); tap("Main menu")
                // a phone nobody touches: no flight, no points, no run counted
                run { runs = save.runs; val had = progress.points; val top = save.best
                    begin(0); run(30f); ok("a new run waits for the first touch", mode == Mode.PLAY && sim.time < 0.5f && sim.score == 0.0 && !paused); back(); ok("it can be paused while it waits", paused); tap("Main menu"); ok("a run nobody touched leaves no trace", save.runs == runs && progress.points == had && save.best == top)
                    beginDaily(); run(20f); ok("the daily sky waits too", sim.time < 0.5f && sim.score == 0.0); thumb(); run(1f); ok("one touch wakes it", sim.time > 1f); back(); tap("Main menu")
                    begin(0); thumb(); run(8f); ok("a few quiet seconds change nothing", !paused && sim.time > 5f || mode != Mode.PLAY); run(5f); ok("left alone, it pauses by itself", paused || mode != Mode.PLAY); val at = sim.time; run(30f); ok("and stays paused", sim.time == at)
                    if (paused) { tap("RESUME"); run(1f); ok("and goes on when asked", sim.time > at) }; back(); tap("Main menu") }
                // practice from the guide, and from a paused run that waits
                tap("Guide"); run(0.1f); tap("try ARMORED"); ok("practice from the guide", tutor?.entry == 1); useBot(Bot(5, Thumb.AVERAGE)); g = 0; while (tutor?.done == false && g++ < 60 * 100) frame(1 / 60f); useBot(null); run(1.5f); ok("mastered", save.mastered shr 1 and 1L == 1L); tap("Practice again"); ok("once more", tutor?.done == false); tap("Leave"); ok("back in the guide", pages.page == com.uruj.starripper.Pages.Page.GUIDE); tap("DONE")
                begin(0); useBot(Bot(9, Thumb.SHARP)); run(6f); useBot(null); back(); val wait = sim; val then = sim.time; tap("Guide"); tap("DANGERS"); tap("try THE HUNTER"); ok("practice from a paused run", tutor?.entry == 13 && sim !== wait); run(1f); tap("Leave"); ok("the run waited", sim === wait && sim.time == then && paused); tap("Main menu")
                // a first meeting: the sky all but stops, and it costs nothing
                save.met = 0L; save.vet = false; begin(0); useBot(Bot(12, Thumb.SHARP)); g = 0; while (save.met == 0L && g++ < 60 * 200) frame(1 / 60f); useBot(null); val wasHeld = sim.tether != null; run(1.5f); val t1 = sim.time; val m1 = sim.mass; run(6f); shot("meeting"); ok("a first meeting comes and waits, with the sky standing still", save.met != 0L && holding && sim.time == t1 && sim.mass == m1)
                val inp = Gdx.input.inputProcessor; fun put() { inp.touchDown(w / 2, h / 2, 0, 0); frame(1 / 60f) }; fun lift() { inp.touchUp(w / 2, h / 2, 0, 0); frame(1 / 60f) }
                put(); lift(); put(); ok("one calm tap goes on", !holding); lift(); run(0.3f); ok("gently: a third of a second later the sky has hardly moved (%.2f s)".format(sim.time - t1), sim.time - t1 < 0.2f); ok("and a thumb that was down is still down", !wasHeld || sim.tether != null); run(1f); ok("then it runs on", sim.time > t1 + 0.3f || mode != Mode.PLAY)
                // someone who taps along all the time must not wipe the words away before the eye has them
                save.met = 0L; begin(0); useBot(Bot(12, Thumb.SHARP)); g = 0; while (!holding && g++ < 60 * 200) frame(1 / 60f); useBot(null); run(0.1f); var taps = 0; while (holding && taps < 40) { inp.touchDown(w / 2, h - 40, 0, 0); run(0.1f); inp.touchUp(w / 2, h - 40, 0, 0); run(0.1f); taps++ }; ok("nervous taps leave the words up for 6 seconds, then count ($taps taps)", taps in 25..34)
                save.met = 0L; begin(0); useBot(Bot(12, Thumb.SHARP)); g = 0; while (!holding && g++ < 60 * 200) frame(1 / 60f); useBot(null); run(0.8f); tap("go on"); ok("the button itself always goes on", !holding)
                run(1.2f); if (mode == Mode.PLAY && !sim.dead) { save.met = 0L; g = 0; useBot(Bot(4, Thumb.SHARP)); while (!holding && mode == Mode.PLAY && g++ < 60 * 200) frame(1 / 60f); useBot(null); if (holding) { back(); ok("pause works while words wait", paused); val t = sim.time; tap("RESUME"); run(2f); if (!holding || sim.time - t >= 0.1f) println("   holding $holding, moved ${sim.time - t}, paused $paused, mode $mode, met ${save.met}"); ok("and the words still wait", holding && sim.time - t < 0.1f) } }
                save.met = -1L; begin(0); run(0.5f)
                // the flight log: mark a moment, see it, send it
                useBot(Bot(3, Thumb.SHARP)); run(8f); useBot(null); back(); tap("Mark an odd"); shot("paused_marked"); ok("the moment is marked", flight!!.marked); tap("Main menu"); run(0.3f); shelf.sync(); tap("settings"); tap("Flight log"); run(0.2f); shot("flight_log")
                ok("the log shows it", shelf.rows.firstOrNull()?.marked == true); val row = shelf.rows.first().id; tap("mark flight $row"); shelf.sync(); frame(1 / 60f); ok("the mark comes off", !shelf.rows.first().marked); tap("mark flight $row"); shelf.sync(); ok("and on", shelf.rows.first().marked)
                tap("Send flights"); val sent = com.uruj.starripper.meta.Flight.read(Gdx.files.local("shared/star-ripper-flights.txt").readString()); ok("the file holds ${sent.size} flights, all fly the same again", sent.size in 6..24 && sent.all { it.fly() == -1 }); tap("Save to phone"); tap("DONE"); ok("back to the menu", mode == Mode.TITLE)
                begin(0); useBot(Bot(3, Thumb.HOLDER)); g = 0; while (mode != Mode.RESULT && g++ < 60 * 200) frame(1 / 60f); useBot(null); run(4f); tap("Something odd"); run(0.7f); shot("result_marked"); ok("marked after the flight", flight!!.marked && mode == Mode.RESULT); tap("Marked."); ok("a second tap sends it", mode == Mode.RESULT); tap("Main menu")

                // a very long run: ten minutes, then its painting
                tap("PLAY"); useBot(Bot(11, Thumb.SHARP))
                while (sim.time < 600f && mode == Mode.PLAY) { if (sim.mass < 24f) sim.mass = 24f; if (sim.has(Power.SPARE) < 2) sim.powers += Power.SPARE; frame(1 / 60f) }
                val long = sim.time; val deep = sim.depth; sim.powers.clear(); sim.mass = 3.2f; useBot(null); g = 0
                while (mode != Mode.RESULT && g++ < 60 * 90) frame(1 / 60f)
                run(3.2f); shot("long_run"); ok("a run of ${long.toInt()} s to galaxy ${deep + 1}, ${sim.path.size} path points", long >= 590f && mode == Mode.RESULT); tap("Main menu"); run(0.2f)

                // a cat on the keyboard
                var live = 0; var again = 0; var stolen = 0; var was: com.uruj.starripper.sim.Sim? = null; var left = false
                val r = java.util.Random(5); var t = 0f; val end = a[3].toFloat(); val held = arrayOfNulls<Pair<Int, Int>>(3); val seen = java.util.TreeMap<String, Int>()
                Gdx.input.inputProcessor.keyDown(com.badlogic.gdx.Input.Keys.UNKNOWN)
                while (t < end) {
                    t += 1 / 60f
                    val f = r.nextInt(3)
                    if (r.nextFloat() < 0.10f) {
                        val at = held[f]
                        if (at == null) {
                            val x = r.nextInt(w); val y = r.nextInt(h); held[f] = x to y
                            Gdx.input.inputProcessor.touchDown(x, y, f, 0)
                        } else { if (r.nextFloat() < 0.05f) Gdx.input.inputProcessor.touchCancelled(at.first, at.second, f, 0) else Gdx.input.inputProcessor.touchUp(at.first, at.second, f, 0); held[f] = null }
                    }
                    if (r.nextFloat() < 0.002f && mode != Mode.TITLE) back()
                    if (r.nextFloat() < 0.002f) { pause(); resume() }
                    if (mode == Mode.PLAY && !sim.dead) { live++; if (button("PLAY AGAIN") != null) again++ }; if (mode == Mode.PLAY && was != null && was !== sim && !was!!.dead && !left) stolen++; was = if (mode == Mode.PLAY && tutor == null) sim else null; left = paused || tutor != null || pages.page != com.uruj.starripper.Pages.Page.NONE
                    // the screen locked at any moment, with new graphics after it, in each of the ways a phone does it
                    if (r.nextFloat() < 0.001f) { pause(); if (r.nextBoolean()) pf.handOut() else pf.graphics++; if (r.nextBoolean()) pf.dark { resume(); super.render() } else resume(); super.render() }
                    if (r.nextFloat() < 0.0004f && mode == Mode.PLAY && tutor == null) sim.routes = listOf(com.uruj.starripper.sim.Route(false, null), com.uruj.starripper.sim.Route(true, com.uruj.starripper.sim.Twist.values()[r.nextInt(8)]))
                    if (r.nextFloat() < 0.0006f && mode == Mode.PLAY && tutor == null) sim.offer = listOf(Power.CORE, Power.CALM, Power.BLAST)
                    if (r.nextFloat() < 0.01f && mode == Mode.TITLE && button("PLAY") != null) tap("PLAY")
                    if (r.nextFloat() < 0.01f && paused && button("RESUME") != null) tap("RESUME")
                    drawing = r.nextFloat() < 0.01f
                    seen.merge(if (pages.page != com.uruj.starripper.Pages.Page.NONE) pages.page.name else if (paused) "PAUSED" else if (tutor != null) "TUTORIAL" else mode.name, 1, Int::plus)
                    frame(1 / 60f)
                }
                ok("${end.toInt()} s of random fingers, screens seen $seen", true)
                ok("$live frames of live flight under those fingers: PLAY AGAIN on the screen $again times, a living run replaced $stolen times", live > 1000 && again == 0 && stolen == 0)
                println(if (bad == 0) "ALL GOOD" else "$bad WRONG")
                Gdx.app.exit()
            }
        }, Shots.config(w, h))
        if (bad > 0) System.exit(1)
    }
}
