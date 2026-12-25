package com.uruj.starripper.desktop

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.uruj.starripper.StarRipper
import com.uruj.starripper.sim.Bot
import com.uruj.starripper.sim.Thumb

/** Plays with the flight log switched off, the way a build for the store is made, and proves that nothing of it is left: no recording, no button, no file. args: outDir */
object StoreCheck {
    @JvmStatic fun main(a: Array<String>) {
        System.setProperty("user.home", a[0]); var bad = 0
        Lwjgl3Application(object : StarRipper(DesktopPlatform(false, flightLog = false)) {
            fun ok(what: String, v: Boolean) { println((if (v) "ok    " else "WRONG ") + what); if (!v) bad++ }
            var seen = HashSet<String>()
            fun run(sec: Float) { var t = 0f; while (t < sec) { t += 1 / 60f; frame(1 / 60f); check(flight == null) { "it records" }; for (w in listOf("Flight log", "Something odd", "Mark an odd", "Marked", "Send flights", "mark flight")) if (button(w) != null) seen += w } }
            override fun render() {
                drawing = false; Gdx.files.local("flights/f3.txt").writeString("left behind by a test build", false); shelf = com.uruj.starripper.meta.Shelf(Gdx.files.local("flights"), phoneLog); shelf.sync()
                run(1f); openSettings(); run(0.5f); Gdx.input.inputProcessor.keyDown(com.badlogic.gdx.Input.Keys.BACK); run(0.2f)
                for (k in 0..3) { if (k == 3) beginDaily() else begin(k); useBot(Bot(5L + k, Thumb.LATE)); run(6f); if (mode == Mode.PLAY) { setPaused(true); run(0.5f); pause(); resume(); setPaused(false) }; var g = 0; while (mode != Mode.RESULT && g++ < 400) run(0.5f); run(3f) }
                learn(); useBot(Bot(3, Thumb.LATE)); run(5f); practice(1); run(3f); menu(); run(1f)
                ok("nothing was recorded", true); ok("no button of the flight log was ever on the screen $seen", seen.isEmpty()); ok("no flight on the phone, and what a test build left is gone", !Gdx.files.local("flights").exists() && !Gdx.files.local("shared/star-ripper-flights.txt").exists())
                println(if (bad == 0) "STORE GOOD" else "$bad WRONG"); Gdx.app.exit()
            }
        }, Shots.config(270, 600))
    }
}
