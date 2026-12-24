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
                if ("chase" in parts) {
                    save.best = 6000; begin(0); useBot(Bot(5, Thumb.SHARP)); run(9f); shot("chase"); var g = 0
                    while (sim.score < 6000 && g++ < 60 * 100) frame(1 / 60f); for (k in 0 until 6) { run(1.4f); shot("toast$k") }
                }
                if ("result" in parts) { begin(0); useBot(Bot(3, Thumb.KEEN)); var g = 0; while (mode != Mode.RESULT && g++ < 60 * 400) frame(1 / 60f); run(3.5f); shot("result"); beginDaily(); useBot(Bot(4, Thumb.SHARP)); g = 0; while (mode != Mode.RESULT && g++ < 60 * 400) { frame(1 / 60f); if (sim.time > 60f) useBot(Bot(4, Thumb.HOLDER)) }; run(3.5f); shot("result_daily") }
                Gdx.app.exit()
            }
        }, Shots.config(a[1].toInt(), h))
    }
}
