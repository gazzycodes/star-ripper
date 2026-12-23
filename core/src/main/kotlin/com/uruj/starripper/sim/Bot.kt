package com.uruj.starripper.sim

import java.util.Random
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Plays the way a thumb does: late, a bit wrong, and greedy.
 * Used behind the title screen and to test the balance over thousands of runs.
 * [skill] 0 is a first-timer, 1 is someone who has played for a week.
 */
class Bot(seed: Long, val skill: Float) {
    private val rnd = Random(seed)
    private var want = false
    private var press = false
    private var delay = 0f
    private var gapGoal = 0.5f
    private var wait = 0f
    private var lastSwing = -9f

    fun press(s: Sim): Boolean {
        val dt = Tuning.DT
        val decide = decide(s)
        if (decide != want) { want = decide; delay = 0.03f + (1f - skill) * 0.16f * (0.4f + rnd.nextFloat()) }
        if (press != want) { delay -= dt; if (delay <= 0f) press = want }
        return press
    }

    private fun decide(s: Sim): Boolean {
        val t = s.tether
        if (t == null) {
            wait -= Tuning.DT
            if (s.held && s.target != null && wait > 0f) return false
            val g = s.target ?: return false
            if (g.kind == Kind.CINDER && s.time - lastSwing < 1.2f) return false
            if (s.held) return false                       // that press is used up: lift the thumb
            gapGoal = 0.18f + rnd.nextFloat() * (0.5f + (1f - skill) * 0.9f)
            val d = hypot(g.x - s.x, g.y - s.y) - g.r - s.radius
            return d < 9f + 3f * skill || want
        }
        lastSwing = s.time
        val d = hypot(t.x - s.x, t.y - s.y) - t.r - s.radius
        // will it burst before we touch it?
        val melting = t.h < 0.35f && t.kind == Kind.SUN
        if (d > gapGoal || (melting && d > 0.1f)) return true
        // low enough: let go as soon as the way out points at something, or it gets too close
        if (d < 0.12f + 0.1f * (1f - skill)) return false
        val a = atan2(s.vy, s.vx)
        for (o in s.stars) {
            if (o === t || o.dead || o.kind == Kind.CINDER) continue
            val dd = hypot(o.x - s.x, o.y - s.y)
            if (dd > 30f) continue
            if (abs(Sim.wrap(atan2(o.y - s.y, o.x - s.x) - a)) < 0.2f + 0.2f * skill) return false
        }
        return true
    }
}
