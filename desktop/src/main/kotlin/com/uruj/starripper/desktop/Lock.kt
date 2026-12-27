package com.uruj.starripper.desktop

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.badlogic.gdx.graphics.Pixmap
import com.uruj.starripper.Pages
import com.uruj.starripper.StarRipper
import com.uruj.starripper.sim.*
import kotlin.math.abs

/**
 * The phone is locked and opened again on every screen of the game, and loses its graphics each time, in the three ways a phone can:
 * "number" there are new graphics with a new number, "handed" libGDX is told to make everything again, "dark" for the first moments there are none at all.
 * The run, the painting and the pictures must be what they were. args: outDir w h [ways]
 */
object Lock {
    @JvmStatic fun main(a: Array<String>) {
        val out = a[0]; System.setProperty("user.home", out); val pf = DesktopPlatform(false); val ways = a.getOrElse(3) { "number,handed,dark" }.split(",")
        // libGDX itself may never come back from this, so somebody has to be able to say so
        val limit = 25e9; var doing = ""; var since = System.nanoTime()
        Thread { while (true) { Thread.sleep(500); if (doing != "" && System.nanoTime() - since > limit) { println("WRONG $doing: never comes back"); Runtime.getRuntime().halt(1) } } }.also { it.isDaemon = true }.start()
        var bad = 0; var n = 0
        Lwjgl3Application(object : StarRipper(pf) {
            fun ok(what: String, v: Boolean) { println((if (v) "ok    " else "WRONG ") + what); if (!v) bad++ }
            fun run(sec: Float) { var t = 0f; while (t < sec) { t += 1 / 60f; frame(1 / 60f) } }
            fun tap(word: String) { frame(1 / 60f); val b = button(word) ?: return ok("button '$word' is on screen", false); val p = Gdx.input.inputProcessor; val y = Gdx.graphics.height - b.second.toInt()
                p.touchDown(b.first.toInt(), y, 0, 0); repeat(2) { frame(1 / 60f) }; p.touchUp(b.first.toInt(), y, 0, 0); frame(1 / 60f) }
            fun look(name: String): Pixmap { drawing = true; frame(1e-4f); val p = Pixmap.createFromFrameBuffer(0, 0, Gdx.graphics.backBufferWidth, Gdx.graphics.backBufferHeight); if (name != "") Shots.grab("$out/f%02d_$name.png".format(n++)); return p }
            /** How much of the picture is not what it was, in percent. */
            fun apart(p: Pixmap, q: Pixmap): Float { var d = 0; val b = p.pixels; val c = q.pixels; for (i in 0 until b.capacity()) if (abs((b.get(i).toInt() and 255) - (c.get(i).toInt() and 255)) > 24) d++; return d * 100f / b.capacity() }
            fun lock(how: String) {
                pause(); val t = Gdx.graphics
                when (how) { "number" -> pf.graphics++; "handed" -> pf.handOut(); "dark" -> { pf.graphics += 5 } }
                if (how == "dark") pf.dark { resume(); resize(t.width, t.height); repeat(4) { super.render() } } else { resume(); resize(t.width, t.height) }
                super.render(); super.render()
            }
            fun everyWay(screen: String, still: Boolean, more: () -> Boolean = { true }) {
                for (how in ways) {
                    val m = mode; val page = pages.page; val x = sim.x; val time = sim.time; val score = sim.score; val was = look(""); doing = "$screen, $how"; since = System.nanoTime()
                    try { lock(how) } catch (e: Throwable) { doing = ""; ok("$screen, $how: ${e.message} at ${e.stackTrace.firstOrNull { "starripper" in it.className }}", false); throw e }
                    doing = ""; val now = look("${screen}_$how"); val d = apart(was, now); val e = Gdx.gl.glGetError()
                    ok("$screen, $how: same place, nothing lost, %.1f%% of the picture differs".format(d) + (if (e != 0) ", GL ERROR $e" else ""), (mode == m || m == Mode.REPLAY) && pages.page == page && (m == Mode.TITLE || sim.x == x && sim.time == time && sim.score == score) && (!still || d < 1.5f) && e == 0 && more()); was.dispose(); now.dispose()
                }
            }
            override fun render() {
                save.hints = false; save.learned = true; save.num("xp", 400); save.runs = 9; save.reached = 3; save.stars = 300; drawing = false; run(1f)
                everyWay("menu", false)
                tap("Guide"); run(1f); everyWay("guide", false); tap("DONE"); tap("Tails"); run(1f); everyWay("tails", false); tap("DONE"); tap("Journey map"); run(0.5f); everyWay("map", false); back2()
                tap("Missions"); run(1.6f); everyWay("missions", true); tap("DONE"); tap("Records"); run(1.6f); everyWay("records", true); tap("DONE"); tap("settings"); run(0.5f); everyWay("settings", false); tap("DONE")
                flyFrom(0, 77L); everyWay("waiting to start", false)
                flyFrom(0, 77L); useBot(Bot(5, Thumb.KEEN)); run(25f); useBot(null); val stars = sim.rippedTotal; everyWay("a run", false) { paused && sim.rippedTotal == stars }
                everyWay("paused", true) { paused }; tap("RESUME"); val t0 = sim.time; useBot(Bot(5, Thumb.KEEN)); run(1.5f); ok("the run goes on", sim.time > t0 && !paused)
                // a black hole and a giant, with everything on the screen
                flyFrom(1, 5L); while (sim.offer != null) sim.choose(0); sim.mass = 90f; useBot(Bot(5, Thumb.SHARP)); run(12f); everyWay("a black hole", false)
                learn(); run(2f); everyWay("the tutorial", false); useBot(null); home()
                // the end of a run: gray, the replay, and the painting
                for (how in ways) { flyFrom(0, 99L); useBot(Bot(3, Thumb.HOLDER)); var g = 0; while (mode == Mode.PLAY && g++ < 60 * 300) frame(1 / 60f); run(0.2f); doing = "dying, $how"; since = System.nanoTime(); lock(how); doing = ""; look("dying_$how"); g = 0; while (mode != Mode.REPLAY && mode != Mode.RESULT && g++ < 60 * 20) frame(1 / 60f); ok("dying, $how: the end still comes", mode == Mode.REPLAY || mode == Mode.RESULT)
                    if (mode == Mode.REPLAY) { run(0.7f); doing = "replay, $how"; since = System.nanoTime(); lock(how); doing = ""; look("replay_$how"); ok("replay, $how: then the painting ($mode)", mode == Mode.REPLAY || mode == Mode.RESULT); g = 0; while (mode != Mode.RESULT && g++ < 60 * 20) frame(1 / 60f); ok("replay, $how: and the result", mode == Mode.RESULT && currentPainting() != null) } }
                useBot(null); drawing = true; run(9f); everyWay("the painting", true) { currentPainting()?.ready == true }
                val f = paintingFile(currentPainting()!!); ok("it can still be shared (${f.length() / 1000} KB)", f.length() > 200_000)
                tap("PLAY AGAIN"); ok("and a new run starts", mode == Mode.PLAY && sim.time < 1f)
                // many times: nothing may pile up
                val rt = Runtime.getRuntime(); System.gc(); val before = com.badlogic.gdx.graphics.Texture.getNumManagedTextures() to com.badlogic.gdx.graphics.glutils.ShaderProgram.getNumManagedShaderPrograms(); repeat(6) { lock(ways[it % ways.size]) }
                val after = com.badlogic.gdx.graphics.Texture.getNumManagedTextures() to com.badlogic.gdx.graphics.glutils.ShaderProgram.getNumManagedShaderPrograms(); ok("nothing piles up: textures and shaders $before, after 6 more locks $after", after == before)
                println(if (bad == 0) "LOCK GOOD" else "$bad WRONG"); Gdx.app.exit()
            }
            fun back2() { Gdx.input.inputProcessor.keyDown(com.badlogic.gdx.Input.Keys.BACK); run(0.2f) }
            fun home() { back2(); back2(); if (mode != Mode.TITLE) tap("Main menu") }
        }, Shots.config(a[1].toInt(), a[2].toInt()))
        if (bad > 0) Runtime.getRuntime().halt(1)
    }
}
