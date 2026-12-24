package com.uruj.starripper

import com.uruj.starripper.meta.*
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
        for (d in 0 until 14) for (p in Power.values()) play(d * 31L + p.ordinal, Thumb.values()[(d + p.ordinal) % 6], d, p, 90f) { s ->
            assertTrue("$d $p", s.x.isFinite() && s.mass.isFinite() && s.mass < 2000f && s.score.isFinite() && s.stars.size < 200)
        }
    }

    /** The rule of the whole game: whatever you crash into while holding has been announced, early enough to let go. */
    @Test fun holdingTooLongIsAlwaysAnnounced() {
        var crashes = 0; var short = 0
        for (d in 0 until 14) for (i in 0 until 24) {
            var red = -1f; var held: Star? = null
            play(i.toLong(), Thumb.HOLDER, d) { s ->
                for (e in s.events) when (e.type) {
                    Ev.LATCH -> { held = e.star; red = -1f }
                    Ev.WARN -> if (red < 0f && e.value == 3f) red = s.time
                    Ev.RELEASE -> held = null
                    Ev.HIT, Ev.DEATH -> { if (held != null && s.cause != Cause.HUNGER && s.cause != Cause.COMET && s.cause != Cause.BEAM) { crashes++; if (red < 0f || s.time - red < 0.25f) short++ }; held = null }
                    else -> {}
                }
            }
        }
        assertTrue("$short of $crashes came without fair warning", crashes > 100 && short <= crashes / 100)
    }

    @Test fun aGiantOnlyHurtsWhoeverHoldsIt() {
        for (d in 0 until 6) for (i in 0 until 20) {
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
        for (d in 0 until 12) for (i in 0 until 8) {
            var held: Star? = null; var since = 0f
            play(i.toLong(), Thumb.SHARP, d, max = 120f) { s -> if (s.tether !== held) { held = s.tether; since = s.time }; assertTrue("galaxy $d seed $i held ${s.time - since} s", held == null || s.time - since < 4.5f) }
        }
    }

    @Test fun eachGalaxyBringsOnlyItsOwnDangers() {
        for (i in 0 until 30) {
            play(i.toLong(), Thumb.HOLDER, 0, max = 40f) { s -> if (s.depth == 0) assertTrue(s.stars.none { it.kind == Kind.PULSAR || it.twin != null || it.beams || it.ghost || it.kind == Kind.COMET || it.kind == Kind.WELL }) }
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

    // ---------------------------------------------------------------- the frame guard

    /** A phone whose frames take [ms] at full sharpness, on a screen of [hz]. */
    private fun phone(g: FrameGuard, secs: Float, hz: Float = 120f, playing: Boolean = true, ms: (Float, Float) -> Float) {
        var t = 0f; var k = 0
        while (t < secs) { val need = ms(t, g.scale); val slot = 1000f / hz; val real = kotlin.math.ceil(need / slot - 0.02f).coerceAtLeast(1f) * slot / 1000f; g.frame(real, hz, playing, k++ % 200 < 60); t += real }
    }

    @Test fun aFastPhoneStaysSharp() { val g = FrameGuard(0.8f, 0.8f); phone(g, 120f) { _, _ -> 5f }; assertTrue("${g.scale}", g.scale >= 0.8f && !g.capped) }
    @Test fun aStutterNowAndThenChangesNothing() { val g = FrameGuard(0.8f, 0.8f); var n = 0; phone(g, 240f) { _, _ -> if (++n % 300 < 3) 40f else 6f }; assertTrue("${g.scale}", g.scale >= 0.8f) }
    @Test fun aSlowPhoneIsHelped() { val g = FrameGuard(0.8f, 0.8f); phone(g, 120f) { _, s -> 12.5f * s * s / 0.64f }; assertTrue("${g.scale}", g.scale < 0.8f) }
    @Test fun aPhoneThatCoolsDownGetsItsSharpnessBack() {
        val g = FrameGuard(0.8f, 0.8f); phone(g, 60f) { _, s -> 13f * s * s / 0.64f }; val low = g.scale
        g.fresh(); phone(g, 240f) { _, _ -> 5f }; assertTrue("$low then ${g.scale}", low < 0.8f && g.scale >= 0.8f)
    }
    @Test fun menusNeverCount() { val g = FrameGuard(0.8f, 0.8f); phone(g, 60f, playing = false) { _, _ -> 50f }; assertEquals(0.8f, g.scale, 0f) }

    // ---------------------------------------------------------------- the tutorial

    @Test fun peopleWhoDoWhatItSaysFinishTheTutorial() {
        for (th in listOf(Thumb.KEEN, Thumb.LATE, Thumb.AVERAGE)) (0 until 30).toList().parallelStream().forEach { i ->
            val t = Tutor(i * 77L + 1); val b = Bot(i.toLong(), th)
            while (!t.done && t.sim.time < 400f) { t.step(b.press(t.sim)); t.sim.events.clear(); assertFalse(t.sim.dead) }
            assertTrue("$th $i stuck at lesson ${t.at + 1}", t.done)
        }
    }
    @Test fun nobodyCanDieInTheTutorialAndEveryLessonCanBeSkipped() {
        for (i in 0 until 10) for (th in listOf(Thumb.HOLDER, Thumb.TAPPER)) {
            val t = Tutor(i.toLong()); val b = Bot(i.toLong(), th)
            for (k in 0 until 7) { val from = t.sim.time; while (t.sim.time - from < 15f) { t.step(b.press(t.sim)); t.sim.events.clear(); assertFalse(t.sim.dead); assertTrue(t.sim.mass > 3f) }; t.next() }
            assertTrue(t.done)
        }
    }

    // ---------------------------------------------------------------- the daily sky

    private fun daily(day: Long) = Sim(Setup(day * 7919L + 17, fixed = true, first = Galaxies.daily(day)))
    @Test fun aDayHasOneSkyAndTheNextDayAnother() {
        fun places(s: Sim) = s.stars.map { "%.3f %.3f".format(it.x, it.y) }.toSet()
        assertEquals(places(daily(20811)), places(daily(20811))); assertNotEquals(places(daily(20811)), places(daily(20812)))
        assertEquals(Twist.values().size - 1, (0L until 14L).map { Galaxies.dailyTwist(it) }.toSet().size)
    }
    @Test fun everyDayCanBePlayed() {
        (0L until 60L).toList().parallelStream().forEach { d ->
            val s = daily(20800 + d); val b = Bot(d, Thumb.AVERAGE); var far = 0; var n = 0
            while (!s.dead && s.time < 200f) { s.step(b.press(s)); s.events.clear(); n++; if (s.stars.none { !it.dead && hypot(it.x - s.x, it.y - s.y) < 34f }) far++; assertTrue(s.stars.size < 240) }
            assertTrue("day $d ended after ${s.time}", s.time > 15f); assertTrue(far < n / 100)
        }
    }

    // ---------------------------------------------------------------- what lasts

    private class Box : Store { val m = HashMap<String, Long>(); override fun num(k: String) = m[k] ?: 0L; override fun num(k: String, v: Long) { m[k] = v } }

    @Test fun someoneWhoPlayedBeforeStartsWithWhatTheyDid() { val b = Box(); b.m["stars"] = 300; b.m["giants"] = 9; b.m["perfect"] = 30; val p = Progress(b); assertEquals(585L, p.points); assertTrue(p.rank >= 6); assertEquals(585L, Progress(b).points) }
    @Test fun leavingInTheMiddleOfARunCountsNothingTwice() {
        fun total(stops: Int): Pair<Long, Int> { val b = Box(); val p = Progress(b); val t = Tally(false, p.active.map { it.id }.toSet()); val s = Sim(5); val bot = Bot(5, Thumb.SHARP); var k = 0
            while (!s.dead && s.time < 150f) { s.step(bot.press(s)); for (e in s.events) t.on(e); s.events.clear(); t.look(s, Tuning.DT); if (stops > 0 && ++k % (18000 / stops) == 0) { p.bank(t); Progress(b) } }
            p.bank(t); return b.m["xp"]!! to p.missionsDone }
        val a = total(0); val b = total(12)
        assertTrue("$a $b", a == b)
        val box = Box(); val p = Progress(box); val t = Tally(); t.n[Count.STARS.ordinal] = 7; p.bank(t); val x = p.points; repeat(5) { p.bank(t) }; assertEquals(x, p.points)
    }
    @Test fun missionsSurviveARestartAndTheListNeverRunsDry() {
        val b = Box(); b.m["reached"] = 6; var p = Progress(b); val seen = HashSet<String>()
        repeat(80) {
            val now = p.active; assertEquals(3, now.size); assertEquals(3, now.map { it.id }.toSet().size)
            val t = Tally(); val m = now[it % 3]; assertTrue("again ${m.text}", seen.add(m.id)); t.n[m.count.ordinal] = m.need
            assertTrue(p.finished(t).any { q -> q.id == m.id }); assertTrue(p.bank(t).done.any { q -> q.id == m.id })
            p = Progress(b)
            for (q in p.active) seen.remove(q.id)
        }
        assertTrue(p.missionsDone >= 80)
    }
    @Test fun nobodyIsAskedForWhatTheyCannotReachYet() { val p = Progress(Box()); assertTrue(p.active.all { it.after == 0 }) }
    @Test fun oneSealADay() {
        val b = Box(); val p = Progress(b); fun win(day: Long): Boolean { val t = Tally(true); t.n[Count.DAILY.ordinal] = 1; return p.bank(t, day).newSeal }
        assertTrue(win(5)); assertFalse(win(5)); assertTrue(win(6)); assertTrue(win(90)); assertEquals(3, p.seals)
    }
    @Test fun ranksOpenThePowersAndTheFirstEightAreAlwaysThere() {
        assertEquals(8, Progress(Box()).pool.size); val b = Box(); b.m["xpSet"] = 1; b.m["xp"] = Progress.at(18); assertEquals(Power.values().size, Progress(b).pool.size)
        for (r in 1..60) { assertEquals(r, Progress.rankOf(Progress.at(r))); assertEquals(r, Progress.rankOf(Progress.at(r + 1) - 1)) }
    }
    @Test fun theGuideKnowsEverything() { for (tab in 0..3) for (e in Guide.list(tab)) assertTrue(e.title + e.line, e.line.length in 20..125); assertEquals(Power.values().size, Guide.powers.size); assertEquals(Galaxies.all.size, Guide.giants.size) }

    @Test fun bothWaysLeadOnAndTheWildOnePaysMore() {
        for (i in 0..1) {
            var took = 0
            for (seed in 0L until 12L) { val s = Sim(seed); val b = Bot(seed, Thumb.SHARP, i.toFloat()); while (!s.dead && s.time < 120f) { s.step(b.press(s)); for (e in s.events) if (e.type == Ev.ROUTE) { took++; assertEquals(i == 1, s.wild); assertEquals(if (i == 1) 1.5 else 1.0, s.bonus, 0.0); assertEquals(i, s.galaxy.twists.size) }; s.events.clear() } }
            assertTrue(took > 5)
        }
    }
    @Test fun owningEveryPowerNeverStopsTheJourney() {
        val s = Sim(3); for (p in Power.values()) repeat(p.most) { s.powers += p }; val b = Bot(3, Thumb.SHARP)
        while (!s.dead && s.time < 200f && s.depth < 2) { s.step(b.press(s)); s.events.clear(); assertTrue(s.offer?.isEmpty() != true) }
        assertTrue(s.depth >= 1)
    }
}
