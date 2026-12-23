package com.uruj.starripper.desktop

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.uruj.starripper.gfx.Fx
import com.uruj.starripper.gfx.Renderer
import com.uruj.starripper.sim.*

/** The app icon is a real frame of the game: the hole tearing a star. args: out.png */
object Icon {
    @JvmStatic fun main(a: Array<String>) {
        Lwjgl3Application(object : ApplicationAdapter() {
            override fun create() {
                val r = Renderer(); r.resize(1024, 1024, 1f)
                val s = Sim(4); val fx = Fx(r.particles)
                s.mass = 120f; s.radius = 1.32f; s.blackHole = true; s.cr = 1f; s.cg = 0.36f; s.cb = 0.07f
                s.stars.clear(); s.path.clear(); fx.reset(s); fx.particles.clear()
                val st = Star(2.75f, 2.9f, 1.9f, Kind.SUN, Rgb(0.16f, 0.55f, 1.0f), 0.37f); st.age = 3f; st.h = 0.8f; st.tearAngle = kotlin.math.atan2(-2.9f, -2.75f)
                s.stars += st
                s.vx = 12f; s.vy = -10f
                for (i in 0 until 90) { st.tear = 0.85f; s.ripping = 0.4f; fx.update(s, 1 / 60f, 1 / 60f, false) }
                fx.camX = 0.15f; fx.camY = 0.15f; fx.viewW = 20.5f; fx.fringe = 0f
                r.draw(s, fx, 1f, false); Shots.grab(a[0]); Gdx.app.exit()
            }
        }, Shots.config(1024, 1024))
    }
}
