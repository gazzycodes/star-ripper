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
        Lwjgl3Application(object : StarRipper(DesktopPlatform(false)) {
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
            fun back() { Gdx.input.inputProcessor.keyDown(com.badlogic.gdx.Input.Keys.BACK); run(0.05f) }
            override fun render() {
                drawing = false
                run(2f); shot("title")
                tap("settings"); shot("settings")
                for ((t, get) in listOf<Pair<String, () -> Boolean>>("Music" to { save.music }, "Sound effects" to { save.sound }, "Vibration" to { save.buzz }, "Screen shake" to { save.shake }, "Battery saver" to { save.saver }, "Show frame rate" to { save.fps })) {
                    val was = get(); tap(t); val now = get(); tap(t); ok("toggle $t", now != was && get() == was)
                }
                tap("DONE"); run(0.1f); ok("settings closed", button("DONE") == null)
                tap("PLAY"); run(0.5f); ok("play starts a run", mode == Mode.PLAY); shot("first")
                tap("pause"); ok("pause", paused); shot("paused")
                val t0 = sim.time; run(1f); ok("nothing moves while paused", sim.time == t0)
                tap("RESUME"); ok("resume", !paused); run(0.3f); ok("moving again", sim.time > t0)
                back(); ok("back pauses", paused); tap("Settings"); shot("settings_in_run"); back(); ok("back closes settings first", paused && button("DONE") == null)
                tap("Restart"); ok("restart", mode == Mode.PLAY && !paused && sim.time < 0.2f)
                // a gift from a giant: each of the three cards, and the world waits
                for (i in 0..2) {
                    sim.offer = listOf(Power.MAW, Power.SENSE, Power.SPARE); run(0.2f)
                    tap(sim.offer!![0].title); ok("a stray tap at once takes nothing", sim.offer != null)
                    run(1f); val t = sim.time; if (i == 0) shot("offer"); run(0.5f); ok("the world waits", sim.time == t)
                    if (i == 1) { back(); ok("pause over the cards", paused); tap("RESUME"); run(0.6f) }
                    if (i == 2) { pause(); resume(); ok("leaving the app over the cards", paused); shot("paused_powers"); tap("RESUME"); run(0.6f) }
                    val p = sim.offer!![i]; tap(p.title); ok("took ${p.title}", sim.has(p) >= 1 && sim.offer == null)
                }
                run(0.5f); shot("after_offer")
                useBot(Bot(4, Thumb.LATE)); var g = 0
                while (mode != Mode.RESULT && g++ < 60 * 500) frame(1 / 60f)
                run(3.2f); shot("result"); tap("Share painting"); ok("painting written", Gdx.files.local("shared/star-ripper.png").exists())
                useBot(null); tap("AGAIN"); ok("again", mode == Mode.PLAY)
                back(); tap("Main menu"); ok("main menu", mode == Mode.TITLE)
                save.reached = 4; run(0.2f)
                for (d in 1..4) { tap("Start:"); if (d == 4) shot("start_deeper") }
                tap("PLAY"); run(0.2f); ok("starts deeper with a gift", sim.depth == 4 && sim.offer != null); run(1f); shot("deep_offer")
                back(); tap("Main menu"); tap("Start:"); tap("PLAY"); ok("back to the first galaxy", mode == Mode.PLAY && sim.depth == 0); back(); tap("Main menu")

                // a very long run: ten minutes, then its painting
                tap("PLAY"); useBot(Bot(11, Thumb.SHARP))
                while (sim.time < 600f && mode == Mode.PLAY) { if (sim.mass < 24f && sim.tether == null) sim.mass = 24f; if (sim.has(Power.SPARE) < 2) sim.powers += Power.SPARE; frame(1 / 60f) }
                val long = sim.time; val deep = sim.depth; sim.powers.clear(); sim.mass = 3.2f; useBot(null); g = 0
                while (mode != Mode.RESULT && g++ < 60 * 90) frame(1 / 60f)
                run(3.2f); shot("long_run"); ok("a run of ${long.toInt()} s to galaxy ${deep + 1}, ${sim.path.size} path points", long >= 590f && mode == Mode.RESULT); tap("Main menu"); run(0.2f)

                // a cat on the keyboard
                val r = java.util.Random(5); var t = 0f; val end = a[3].toFloat(); val held = arrayOfNulls<Pair<Int, Int>>(3); val seen = java.util.TreeMap<String, Int>()
                Gdx.input.inputProcessor.keyDown(com.badlogic.gdx.Input.Keys.UNKNOWN)
                while (t < end) {
                    t += 1 / 60f
                    val f = r.nextInt(3)
                    if (r.nextFloat() < 0.10f) {
                        val at = held[f]
                        if (at == null) {
                            val x = r.nextInt(w); val y = r.nextInt(h); held[f] = x to y
                            if (!(mode == Mode.TITLE && y < h * 0.2f)) Gdx.input.inputProcessor.touchDown(x, y, f, 0)
                        } else { if (r.nextFloat() < 0.05f) Gdx.input.inputProcessor.touchCancelled(at.first, at.second, f, 0) else Gdx.input.inputProcessor.touchUp(at.first, at.second, f, 0); held[f] = null }
                    }
                    if (r.nextFloat() < 0.002f && mode != Mode.TITLE) back()
                    if (r.nextFloat() < 0.002f) { pause(); resume() }
                    if (r.nextFloat() < 0.001f) rebuildGraphics()
                    if (r.nextFloat() < 0.0006f && mode == Mode.PLAY) sim.offer = listOf(Power.CORE, Power.CALM, Power.BLAST)
                    if (r.nextFloat() < 0.01f && mode == Mode.TITLE && button("PLAY") != null) tap("PLAY")
                    if (r.nextFloat() < 0.01f && paused && button("RESUME") != null) tap("RESUME")
                    drawing = r.nextFloat() < 0.01f
                    seen.merge(if (paused) "PAUSED" else mode.name, 1, Int::plus)
                    frame(1 / 60f)
                }
                ok("${end.toInt()} s of random fingers, screens seen $seen", true)
                println(if (bad == 0) "ALL GOOD" else "$bad WRONG")
                Gdx.app.exit()
            }
        }, Shots.config(w, h))
        if (bad > 0) System.exit(1)
    }
}
