package com.uruj.starripper.desktop

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.uruj.starripper.StarRipper
import com.uruj.starripper.sim.Bot

/** Finds the big moments in a bot's run and saves frames just after them. args: outDir w h skill seed [depth:N] EVENT[@value]:delay ... */
object Moments {
    @JvmStatic fun main(a: Array<String>) {
        val out = a[0]; val depth = a.firstOrNull { it.startsWith("depth:") }?.drop(6)?.toInt() ?: 0
        val want = a.drop(5).filter { !it.startsWith("depth:") }.map { it.split(":").let { p -> p[0] to p[1].toFloat() } }.toMutableList()
        System.setProperty("user.home", out)
        Lwjgl3Application(object : StarRipper(DesktopPlatform(false)) {
            var n = 0
            override fun render() {
                drawing = false
                begin(depth); useBot(Bot(a[4].toLong(), a[3].toFloat()))
                val due = ArrayList<Pair<String, Float>>(); var clock = 0f
                watch = { e -> want.filter { it.first.split("@").let { q -> q[0] == e.type.name && (q.size < 2 || q[1].toFloat() == e.value) } }.forEach { due += it.first to clock + it.second; want.remove(it) } }
                while (clock < 260f && (want.isNotEmpty() || due.isNotEmpty()) && mode != Mode.RESULT) {
                    clock += 1 / 60f
                    val hit = due.filter { it.second <= clock }
                    drawing = hit.isNotEmpty(); frame(1 / 60f)
                    for (h in hit) { println("%d %s t=%.1f mass=%.0f".format(n, h.first, sim.time, sim.mass)); Shots.grab("$out/f%03d.png".format(n++)); due.remove(h) }
                }
                Gdx.app.exit()
            }
        }, Shots.config(a[1].toInt(), a[2].toInt()))
    }
}
