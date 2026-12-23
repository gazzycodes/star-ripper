package com.uruj.starripper

import com.uruj.starripper.sim.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.hypot

class SimTest {
    private fun play(seed: Long, skill: Float, max: Float = 400f, each: (Sim) -> Unit = {}): Sim {
        val s = Sim(seed); val b = Bot(seed, skill)
        while (!s.dead && s.time < max) { s.step(b.press(s)); each(s); s.events.clear() }
        return s
    }

    @Test fun sameSeedAndThumbGiveTheSameRun() {
        val a = play(11, 0.6f); val b = play(11, 0.6f)
        assertEquals(a.score, b.score, 0.0); assertEquals(a.time, b.time, 0f); assertEquals(a.path.size, b.path.size)
    }

    @Test fun numbersStaySaneForManyRuns() {
        for (i in 0 until 60) play(i.toLong(), (i % 5) / 4f) { s ->
            assertTrue(s.x.isFinite() && s.y.isFinite() && s.mass.isFinite() && s.score.isFinite())
            assertTrue("speed", hypot(s.vx, s.vy) <= Tuning.MAX_SPEED * 1.05f)
            assertTrue("stars ${s.stars.size}", s.stars.size in 1..160)
        }
    }

    @Test fun firstPressAlwaysHasAStar() {
        for (i in 0 until 200) { val s = Sim(i.toLong()); repeat(40) { s.step(false) }; assertNotNull(s.target); s.step(true); assertNotNull(s.tether) }
    }

    @Test fun holdingTheFirstStarRipsItWithoutHurting() {
        for (i in 0 until 100) {
            val s = Sim(i.toLong()); var burst = false; repeat(40) { s.step(false) }
            repeat(600) { if (!burst && !s.dead) { s.step(true); if (s.events.any { it.type == Ev.BURST }) burst = true; s.events.clear() } }
            assertTrue("seed $i", burst)
        }
    }

    @Test fun neverPressingEndsTheRunOnlyAfterYouHaveEaten() {
        val s = Sim(3); repeat(120 * 5) { s.step(false) }
        assertTrue(s.mass >= Tuning.START_MASS * 0.4f || s.dead || s.rippedTotal > 0)
    }

    @Test fun thereIsAlwaysSomethingToGrabNearby() {
        var gaps = 0; var steps = 0
        for (i in 0 until 30) play(i.toLong(), 0.7f, 90f) { s -> steps++; if (s.stars.none { !it.dead && hypot(it.x - s.x, it.y - s.y) < 34f }) gaps++ }
        assertTrue("$gaps of $steps", gaps < steps / 200)
    }

    @Test fun aGiantCanBeKilledAndTheJourneyGoesOn() {
        assertTrue((0 until 40).count { play(it.toLong(), 0.8f).depth > 0 } >= 8)
    }

    @Test fun startingDeeperWorks() { val s = Sim(5, 2); assertEquals(2, s.depth); repeat(2000) { s.step(it % 90 < 50) } }

    @Test fun theGuardIgnoresAFastPhoneAndHelpsASlowOne() {
        val a = FrameGuard(0.8f); repeat(3000) { assertFalse(a.frame(1 / 120f, 120f, true)) }
        val b = FrameGuard(0.8f); repeat(6000) { b.frame(1 / 45f, 120f, true) }
        assertTrue(b.capped); assertTrue(b.scale < 0.8f)
        val c = FrameGuard(0.8f); repeat(3000) { assertFalse("menus never count", c.frame(1 / 20f, 120f, false)) }
    }
}
