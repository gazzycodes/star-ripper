package com.uruj.starripper

import com.uruj.starripper.sim.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.hypot

class SimTest {
    private fun play(seed: Long, thumb: Thumb, depth: Int, power: Power? = null, max: Float = 300f, each: (Sim) -> Unit = {}): Sim {
        val s = Sim(seed, depth); s.offer = null; if (power != null) s.powers += power; val b = Bot(seed, thumb)
        while (!s.dead && s.time < max) { s.step(b.press(s)); each(s); s.events.clear() }
        return s
    }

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
        (0 until 60).toList().parallelStream().forEach { i -> play(i.toLong(), (i % 5) / 4f) { s ->
            assertTrue(s.x.isFinite() && s.y.isFinite() && s.mass.isFinite() && s.score.isFinite())
            assertTrue("speed ${hypot(s.vx, s.vy)}", hypot(s.vx, s.vy) <= Tuning.MAX_SPEED * 1.45f)
            assertTrue("stars ${s.stars.size}", s.stars.size in 1..160)
        } }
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
        assertTrue((0 until 24).toList().parallelStream().filter { play(it.toLong(), 0.8f, 150f).depth > 0 }.count() >= 12)
    }

    @Test fun everyGalaxyAndEveryPowerPlays() {
        for (d in 0 until 7) for (p in Power.values()) play(d * 31L + p.ordinal, Thumb.values()[(d + p.ordinal) % 5], d, p, 120f) { s ->
            assertTrue("$d $p", s.x.isFinite() && s.mass.isFinite() && s.mass < 2000f && s.score.isFinite() && s.stars.size < 200)
        }
    }

    /** The rule of the whole game: whatever you crash into while holding has been announced, early enough to let go. */
    @Test fun holdingTooLongIsAlwaysAnnounced() {
        var crashes = 0; var short = 0
        for (d in 0 until 3) for (i in 0 until 40) {
            var red = -1f; var held: Star? = null
            play(i.toLong(), Thumb.HOLDER, d) { s ->
                for (e in s.events) when (e.type) {
                    Ev.LATCH -> { held = e.star; red = -1f }
                    Ev.WARN -> if (red < 0f && e.value == 3f) red = s.time
                    Ev.RELEASE -> held = null
                    Ev.HIT, Ev.DEATH -> { if (held != null && s.cause != Cause.HUNGER) { crashes++; if (red < 0f || s.time - red < 0.25f) short++ }; held = null }
                    else -> {}
                }
            }
        }
        assertTrue("$short of $crashes came without fair warning", crashes > 100 && short <= crashes / 100)
    }

    @Test fun aGiantOnlyHurtsWhoeverHoldsIt() {
        for (d in 0 until 3) for (i in 0 until 30) {
            var tether: Star? = null
            play(i.toLong(), Thumb.TAPPER, d, max = 60f) { s -> for (e in s.events) if (e.type == Ev.HIT && s.cause == Cause.GIANT) assertTrue("hit while not holding", tether === e.star); tether = s.tether }
        }
    }

    @Test fun lettingGoInTimeBeatsHoldingOn() {
        fun won(t: Thumb) = (0 until 40).toList().parallelStream().filter { play(it.toLong(), t, 0, max = 150f).giantsKilled > 0 }.count()
        val holder = won(Thumb.HOLDER); val late = won(Thumb.LATE); val sharp = won(Thumb.SHARP)
        assertTrue("holder $holder late $late sharp $sharp", holder <= 10 && late >= 24 && sharp >= 32)
    }

    @Test fun nobodyCanHangOnAStarForLong() {
        for (d in 0 until 4) for (i in 0 until 12) {
            var held: Star? = null; var since = 0f
            play(i.toLong(), Thumb.SHARP, d, max = 120f) { s -> if (s.tether !== held) { held = s.tether; since = s.time }; assertTrue("galaxy $d seed $i held ${s.time - since} s", held == null || s.time - since < 4.5f) }
        }
    }

    @Test fun eachGalaxyBringsOnlyItsOwnDangers() {
        for (i in 0 until 30) {
            play(i.toLong(), Thumb.HOLDER, 0, max = 40f) { s -> if (s.depth == 0) assertTrue(s.stars.none { it.kind == Kind.PULSAR || it.twin != null || it.beams }) }
            play(i.toLong(), Thumb.HOLDER, 1, max = 40f) { s -> if (s.depth == 1) assertTrue(s.stars.none { it.kind == Kind.PULSAR || it.beams }) }
            play(i.toLong(), Thumb.HOLDER, 2, max = 40f) { s -> if (s.depth == 2) assertTrue(s.stars.none { it.twin != null }) }
        }
    }

    @Test fun nobodyLosesInTheFirstSecondsBeforeTheirFirstStar() {
        for (i in 0 until 60) for (on in intArrayOf(8, 14, 24, 40, 70)) {
            val s = Sim(i.toLong()); var k = 0
            while (!s.dead && s.time < 12f && s.rippedTotal == 0) { s.step(k++ % (on * 2) < on); s.events.clear() }
            assertFalse("seed $i, thumb $on, ${s.time} s, ${s.cause}", s.dead)
        }
    }

    @Test fun skillPays() {
        fun score(t: Thumb) = (0 until 40).toList().parallelStream().map { play(it.toLong(), t, 0).score }.sorted().toList()[20]
        val h = score(Thumb.HOLDER); val l = score(Thumb.LATE); val s = score(Thumb.SHARP)
        assertTrue("holder $h late $l sharp $s", l > h * 1.8 && s > l * 1.4)
    }

    @Test fun aBeatenGiantOffersThreeDifferentPowersAndTheWorldWaits() {
        val s = Sim(9, 1); assertEquals(3, s.offer!!.distinct().size)
        val x = s.x; repeat(200) { s.step(true) }; assertEquals(x, s.x, 0f)
        val p = s.offer!![1]; s.choose(1); assertEquals(1, s.has(p)); assertNull(s.offer); repeat(20) { s.step(false) }; assertTrue(s.y != 0f)
    }

    @Test fun secondLifeSavesYouOnce() {
        var saved = 0
        for (i in 0 until 20) play(i.toLong(), Thumb.HOLDER, 0, Power.SPARE) { s -> for (e in s.events) if (e.type == Ev.SAVED) { saved++; assertFalse(s.dead); assertEquals(0, s.has(Power.SPARE)) } }
        assertTrue("$saved", saved >= 12)
    }

    @Test fun startingDeeperWorks() { val s = Sim(5, 2); assertEquals(2, s.depth); s.choose(0); repeat(2000) { s.step(it % 90 < 50) } }

    @Test fun theGuardIgnoresAFastPhoneAndHelpsASlowOne() {
        val a = FrameGuard(0.8f); repeat(3000) { assertFalse(a.frame(1 / 120f, 120f, true)) }
        val b = FrameGuard(0.8f); repeat(6000) { b.frame(1 / 45f, 120f, true) }
        assertTrue(b.capped); assertTrue(b.scale < 0.8f)
        val c = FrameGuard(0.8f); repeat(3000) { assertFalse("menus never count", c.frame(1 / 20f, 120f, false)) }
    }
}
