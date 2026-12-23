package com.uruj.starripper.desktop

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration
import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.PixmapIO
import com.uruj.starripper.gfx.Fx
import com.uruj.starripper.gfx.Renderer
import com.uruj.starripper.sim.Bot
import com.uruj.starripper.sim.Sim
import com.uruj.starripper.sim.Tuning

/** Lets a bot play and saves the frames asked for, so the picture can be judged without a phone. args: outDir seed skill w h t1 t2 ... */
object Shots {
    fun grab(path: String) {
        val p = Pixmap.createFromFrameBuffer(0, 0, Gdx.graphics.backBufferWidth, Gdx.graphics.backBufferHeight)
        PixmapIO.writePNG(FileHandle(path), p, 1, true); p.dispose()
    }
    fun config(w: Int, h: Int) = Lwjgl3ApplicationConfiguration().apply {
        setOpenGLEmulation(Lwjgl3ApplicationConfiguration.GLEmulation.GL30, 3, 3)
        setWindowedMode(w, h); useVsync(false); setForegroundFPS(0); disableAudio(true); setTitle("Star ripper")
    }
    @JvmStatic fun main(a: Array<String>) {
        val w = a[3].toInt(); val h = a[4].toInt()
        val times = a.drop(5).map { it.toFloat() }.sorted()
        Lwjgl3Application(object : ApplicationAdapter() {
            override fun create() {
                val s = Sim(a[1].toLong()); val bot = Bot(a[1].toLong(), a[2].toFloat())
                val r = Renderer(); r.resize(w, h, 1f)
                val fx = Fx(r.particles); fx.reset(s)
                var next = 0; var acc = 0f; val frame = 1f / 60f; var wall = 0f
                while (next < times.size && wall < 400f) {
                    wall += frame
                    val dt = frame * fx.speed
                    acc += dt
                    while (acc >= Tuning.DT) { acc -= Tuning.DT; if (!s.dead) { s.step(bot.press(s)); fx.afterStep(s) }; for (e in s.events) fx.on(e, s); s.events.clear() }
                    if (fx.sky < 1f) fx.sky = minOf(1f, fx.sky + frame * 0.6f)
                    fx.update(s, frame, dt, s.dead)
                    if (s.time >= times[next] || s.dead) {
                        r.draw(s, fx, acc / Tuning.DT, !s.dead)
                        grab("${a[0]}/f%03d.png".format(next))
                        println("shot %d t=%.2f mass=%.1f rip=%.2f stars=%d parts=%d hole=%.2f".format(next, s.time, s.mass, s.ripping, s.stars.size, r.particles.count, fx.hole))
                        next++
                        if (s.dead && next < times.size) { var k = 0f; while (k < 0.2f) { k += frame; fx.update(s, frame, frame * fx.speed, true) } }
                    }
                }
                Gdx.app.exit()
            }
        }, config(w, h))
    }
}
