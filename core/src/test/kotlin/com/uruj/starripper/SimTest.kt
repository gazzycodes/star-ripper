package com.uruj.starripper

import com.uruj.starripper.meta.*
import com.uruj.starripper.sim.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs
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
        var crashes = 0; var short = 0; var early = 0
        for (d in 0 until 14) for (i in 0 until 24) {
            var red = -1f; var held: Star? = null
            play(i.toLong(), Thumb.HOLDER, d) { s ->
                for (e in s.events) when (e.type) {
                    Ev.LATCH -> { held = e.star; red = -1f }
                    Ev.WARN -> if (red < 0f && e.value == 3f) red = s.time
                    Ev.RELEASE, Ev.CRUMBLE -> held = null
                    Ev.HIT, Ev.DEATH -> { if (held != null && s.cause != Cause.HUNGER && s.cause != Cause.COMET && s.cause != Cause.BEAM && s.cause != Cause.HUNTER && s.cause != Cause.SERPENT && s.cause != Cause.NOVA) { crashes++; if (red < 0f || s.time - red < 0.25f) { short++; if (d < 6) early++ } }; held = null }
                    else -> {}
                }
            }
        }
        assertTrue("$short of $crashes came without fair warning", crashes > 100 && short <= crashes / 60 && early <= 5)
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
            play(i.toLong(), Thumb.HOLDER, 0, max = 40f) { s -> if (s.depth == 0) assertTrue(s.stars.none { it.kind == Kind.PULSAR || it.twin != null || it.beams || it.ghost || (it.kind == Kind.COMET && s.peakLevel < Step.RAIN.level) || it.kind == Kind.WELL }) }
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

    /** A star on the screen never jumps aside and is never just gone. */
    @Test fun nothingOnTheScreenJumpsOrVanishes() {
        var jumps = 0; var gone = 0; var mins = 0f
        for (seed in 0 until 12) { val s = Sim(seed * 13L + 3, 0); val b = Bot(seed.toLong(), Thumb.KEEN); val was = java.util.IdentityHashMap<Star, FloatArray>()
            while (!s.dead && s.time < 120f && !s.waiting) {
                s.step(b.press(s)); val named = s.events.mapNotNull { it.star }; val jump = s.events.any { it.type == Ev.WARP || it.type == Ev.JUMP || it.type == Ev.OFFER }; s.events.clear()
                val now = java.util.IdentityHashMap<Star, FloatArray>(); val near = Tuning.viewWidth(s.mass) * 0.42f
                for (o in s.stars) if (o.kind == Kind.SUN && !o.dead && o.orbit == 0f && o.host == null && o.r > 1f && o.delay <= 0f && !o.golden) { val old = was[o]; now[o] = floatArrayOf(o.x, o.y)
                    if (old != null && hypot(o.x - s.x, o.y - s.y) < near && hypot(o.x - old[0] - o.vx / 120f, o.y - old[1] - o.vy / 120f) > 0.05f) jumps++ }
                if (!jump && !s.dead) for ((o, at) in was) if (o !in now && o.orbit == 0f && !o.dead && o !in named && hypot(at[0] - s.x, at[1] - s.y) < near && s.stars.none { it === o }) gone++
                was.clear(); was.putAll(now)
            }; mins += s.time / 60f }
        assertTrue("$jumps jumps and $gone gone in $mins minutes", jumps == 0 && gone == 0 && mins > 8f)
    }

    // ---------------------------------------------------------------- the frame guard

    /** A phone whose frames take [ms] at full sharpness, on a screen of [hz]. */
    private fun phone(g: FrameGuard, secs: Float, hz: Float = 120f, playing: Boolean = true, ms: (Float, Float) -> Float) {
        var t = 0f; var k = 0
        while (t < secs) { val need = ms(t, g.scale); val slot = 1000f / hz; val real = kotlin.math.ceil(need / slot - 0.02f).coerceAtLeast(1f) * slot / 1000f; g.frame(real, hz, playing, k++ % 200 < 60); t += real }
    }

    @Test fun aFastPhoneStaysSharp() { val g = FrameGuard(0.8f, 0.8f); phone(g, 120f) { _, _ -> 5f }; assertTrue("${g.scale}", g.scale >= 0.8f && !g.capped) }
    @Test fun aStutterNowAndThenChangesNothing() { val g = FrameGuard(0.8f, 0.8f); var n = 0; phone(g, 240f) { _, _ -> if (++n % 300 < 3) 40f else 6f }; assertTrue("${g.scale}", g.scale >= 0.8f) }
    @Test fun aSlowPhoneIsHelped() { val g = FrameGuard(0.8f, 0.8f); phone(g, 120f) { _, s -> 10.2f * s * s / 0.64f }; assertTrue("${g.scale}", g.scale < 0.8f) }
    @Test fun aPhoneThatCoolsDownGetsItsSharpnessBack() {
        val g = FrameGuard(0.8f, 0.8f); phone(g, 60f) { _, s -> 13f * s * s / 0.64f }; val low = g.scale
        g.fresh(); phone(g, 240f) { _, _ -> 5f }; assertTrue("$low then ${g.scale}", low < 0.8f && g.scale >= 0.8f)
    }
    /** A phone as it really behaves: frames of any length, each a little different, never faster than the screen. */
    private fun real(g: FrameGuard, secs: Float, hot: Boolean = false, ms: (Float) -> Float): Float {
        val r = java.util.Random(5); var t = 0f; var n = 0; var k = 0; var sum = 0f; var last = 0f
        while (t < secs) { val f = (ms(g.scale) * (1f + 0.10f * kotlin.math.sin(t * 0.7f) + 0.08f * r.nextGaussian().toFloat())).coerceAtLeast(8.33f) / 1000f; g.frame(f, 120f, true, k++ % 200 < 60, hot); t += f; if (t > secs - 20f) { n++; sum += f; last = n / sum } }
        return last
    }
    @Test fun aGoodPhoneIsDrawnSharpAndStaysSmooth() {          // his Moto in build 8: about 10 ms at 91%
        val g = FrameGuard(0.8f, 0.8f); val fps = real(g, 200f) { s -> 2.5f + 7.9f * s * s / 0.83f }; assertTrue("${g.scale} at $fps", g.scale >= 0.85f && fps > 84f)
        val h = FrameGuard(0.8f, 0.8f); val w = FrameGuard(0.8f, 0.8f); real(w, 200f) { s -> 2.5f + 8.6f * s * s / 0.64f }; val cool = real(h, 200f, hot = true) { s -> 2.5f + 8.6f * s * s / 0.64f }; assertTrue("${w.scale}, ${h.scale} at $cool when hot", h.scale <= w.scale && cool > 90f)
    }
    @Test fun sharpnessIsNotGivenAwayForNothing() {          // here the picture is not what takes the time
        val g = FrameGuard(0.8f, 0.8f); real(g, 120f) { 12.8f }; assertTrue("${g.scale}", g.scale >= 0.8f)
    }
    /** His Moto in build 10: a calm start, then a crowded sky. The calm must not set a sharpness that the crowd can't keep. */
    @Test fun aCrowdedSkyStaysSmooth() {
        val g = FrameGuard(0.79f, 0.79f); val r = java.util.Random(3); var t = 0f; var k = 0; var bad = 0f; var most = 0f
        while (t < 150f) { val busy = if (t % 50f < 25f) 0f else 1f; val ms = 1.1f * (4.4f + (5.6f + 5.4f * busy) * g.scale * g.scale) * (1f + 0.06f * r.nextGaussian().toFloat())
            val x = ms.coerceAtLeast(8.33f) / 1000f; g.frame(x, 120f, true, k++ % 200 < 60); t += x; if (x > 0.0135f) bad += x; most = maxOf(most, g.scale) }
        assertTrue("slow for $bad s, up to $most, now ${g.scale}", bad < 12f && g.scale >= 0.72f)
    }
    @Test fun aHotPhoneIsNeverSharpenedPastTheDesign() {
        for (hz in listOf(60f, 120f)) { val g = FrameGuard(0.79f, 0.91f); g.fresh(); var k = 0; repeat(12000) { g.frame(1f / hz, hz, true, k++ % 200 < 60, hot = true) }; assertEquals(0.79f, g.scale, 0.001f) }
    }
    @Test fun theSharpnessDoesNotSwingUpAndDown() {
        val g = FrameGuard(0.8f, 0.8f); var turns = 0; var was = g.scale; real(g, 300f) { s -> if (g.scale != was) { turns++; was = g.scale }; 2.5f + 10.5f * s * s / 0.64f }; assertTrue("$turns changes, ${g.scale}", turns <= 14)
    }
    /** Plays on a screen that follows the pace asked for. [work] is what a frame takes at the design. Returns every change of pace, and the frames a second of the last 40 s. */
    private fun paced(secs: Float, hot: (Float) -> Boolean = { false }, work: (Float) -> Float): Pair<List<String>, Float> {
        val g = FrameGuard(0.79f, 0.79f); val r = java.util.Random(9); var t = 0f; var k = 0; val said = ArrayList<String>(); var was = 0; var n = 0; var sum = 0f
        while (t < secs) {
            val hz = if (g.cap == 0) 120f else g.cap.toFloat(); val part = (0.34f + 0.66f * g.scale * g.scale) / (0.34f + 0.66f * 0.6241f)
            val x = (work(t) * part * (1f + 0.07f * r.nextGaussian().toFloat())).coerceAtLeast(1000f / hz) / 1000f
            g.frame(x, hz, true, k++ % 200 < 60, hot(t)); t += x; if (g.cap != was) { was = g.cap; said += "%.0f s: %d at %.2f".format(t, was, g.scale) }; if (t > secs - 40f) { n++; sum += x }
        }
        return said to n / sum
    }
    /** His Moto in build 11: warm, and the end of a giant is too much for a moment. That used to hold the rest of the run at 60. */
    @Test fun oneBusyMomentDoesNotSlowTheRestOfTheRun() {
        val (said, fps) = paced(180f, { it > 40f }) { t -> if (t < 40f) 9f else if (t < 57f) 12f else if (t < 61f) 17f else 10.2f }
        assertTrue("$said, then $fps", fps > 85f && said.none { ": 60" in it })
        val (cool, fast) = paced(180f) { t -> if (t < 40f) 9f else if (t < 57f) 12f else if (t < 64f) 19f else 8f }; assertTrue("$cool, then $fast", fast > 100f)
    }
    @Test fun aWeakPhoneFindsItsPaceAndKeepsIt() {
        for (ms in listOf(12.5f, 14f, 15.5f)) { val (said, fps) = paced(400f, { true }) { ms }; assertTrue("$ms: $said, then $fps", fps > 57f && said.size <= 7) }
        val (said, fps) = paced(400f) { 15.5f }; assertTrue("$said, then $fps", fps > 57f && said.size <= 8)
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
            for (k in 0 until Tutor.lessons.size) { val from = t.sim.time; while (t.sim.time - from < 15f) { t.step(b.press(t.sim)); t.sim.events.clear(); assertFalse(t.sim.dead); assertTrue(t.sim.mass > 3f) }; t.next() }
            assertTrue(t.done)
        }
    }

    // ---------------------------------------------------------------- the daily sky

    private fun daily(day: Long) = Sim(Setup(day * 7919L + 17, fixed = true, first = Galaxies.daily(day)))
    @Test fun aDayHasOneSkyAndTheNextDayAnother() {
        fun places(s: Sim) = s.stars.map { "%.3f %.3f".format(it.x, it.y) }.toSet()
        assertEquals(places(daily(20811)), places(daily(20811))); assertNotEquals(places(daily(20811)), places(daily(20812)))
        assertEquals(7, (0L until 14L).map { Galaxies.dailyTwist(it) }.toSet().size)
    }
    @Test fun theListOfDailySkiesGrowsOnAFixedDayAndChangesNoOlderDay() {
        val old = listOf(Twist.DRIFT, Twist.COMETS, Twist.ARMOR, Twist.DARK, Twist.QUICK, Twist.HOLES, Twist.REGROW)
        for (d in 20700L until 20814L) assertEquals(old[(d % 7).toInt()], Galaxies.dailyTwist(d))
        assertEquals(10, (20814L until 20840L).map { Galaxies.dailyTwist(it) }.toSet().size)
    }
    @Test fun behindTheMapEveryRunFindsItsOwnSkiesAndTheSameRunAlwaysTheSame() {
        val seen = HashSet<String>()
        for (seed in 0L until 300L) for (d in 6..20) { val a = Galaxies.at(d, seed); val b = Galaxies.at(d, seed); assertEquals(a.name + a.twists + a.shape + a.gasA.r, b.name + b.twists + b.shape + b.gasA.r)
            if (d == 6) seen += a.name + a.twists + a.danger + a.fight
            val c = Galaxies.at(d + 1, seed); assertTrue(a.name != c.name && a.twists[0] != c.twists[0] && a.shape != c.shape && a.danger != c.danger)
            assertEquals(2, listOf(a.twins, a.pulsars, a.comets, a.wells, a.ghosts).count { it > 0f }); assertEquals(2, listOf(a.giantMoon, a.giantBeams, a.giantHurls, a.giantBreathes, a.giantPlates).count { it }); assertFalse(a.giantMoon && a.giantPlates)
            assertTrue(a.name, a.name.length in 6..14); assertTrue(a.danger.length < 60 && a.fight.length < 60 && a.layers in 5..10 && a.quota in 14..24)
            for (q in a.stars + listOf(a.gasA, a.gasB, a.hot, a.deep)) assertTrue(q.r in 0f..2f && q.g in 0f..2f && q.b in 0f..2f && q.r + q.g + q.b > 0.005f) }
        assertTrue("${seen.size}", seen.size > 290)
    }
    @Test fun everySkyBehindTheMapPlaysAndItsGiantCanBeBeaten() {
        val won = java.util.concurrent.atomic.AtomicInteger()
        (0 until 48).toList().parallelStream().forEach { i ->
            val s = Sim(Setup(i * 131L, 6 + i % 9)); while (s.offer != null) s.choose(0); val b = Bot(i.toLong(), Thumb.SHARP); val g = s.giantsKilled
            while (s.time < 160f && s.giantsKilled == g) { if (s.dead) return@forEach; if (s.has(Power.SPARE) < 2) s.powers += Power.SPARE; s.mass = maxOf(s.mass, 30f); s.step(b.press(s)); s.events.clear(); assertTrue(s.x.isFinite() && s.mass.isFinite() && s.stars.size < 260) }
            if (s.giantsKilled > g) won.incrementAndGet()
        }
        assertTrue("$won", won.get() >= 40)
    }
    @Test fun someoneWhoOnlyTapsStillBreaksStarsAtFirst() {
        val stars = (0 until 40).map { i -> val s = Sim(Setup(i * 17L, gentle = true)); val b = Bot(i.toLong(), Thumb.TAPPER); while (!s.dead && s.time < 300f) { s.step(b.press(s)); s.events.clear() }; s.rippedTotal }.sorted()
        assertTrue("$stars", stars[4] >= 8)
        // and whoever holds by themselves gets no help at all
        for (i in 0 until 20) { val s = Sim(Setup(i * 17L, gentle = true)); val b = Bot(i.toLong(), Thumb.HOLDER); var n = 0; while (!s.dead && s.time < 60f) { s.step(b.press(s)); if (s.clinging) n++; s.events.clear() }; assertEquals(0, n) }
    }
    @Test fun recordsKeepTheBestAndNeverCountTwice() {
        val b = Box(); val r = Records(b); val p = Progress(b); val t = Tally(false, emptySet()); val s = Sim(5); val bot = Bot(5, Thumb.SHARP); var k = 0
        while (!s.dead && s.time < 90f) { s.step(bot.press(s)); for (e in s.events) t.on(e); s.events.clear(); t.look(s, Tuning.DT); if (++k % 1500 == 0) { r.write(t); p.bank(t) } }
        t.look(s, 0f); r.write(t); p.bank(t); assertEquals(t[Count.SECONDS], r.seconds); assertEquals(t[Count.STARS], r.best(Records.Mark.STARS)); assertEquals(s.bestChain.toLong(), r.best(Records.Mark.CHAIN))
        assertFalse(r.felled(0, 30f)); assertFalse(r.felled(0, 31f)); assertTrue(r.felled(0, 21.4f)); assertEquals(214L, r.quick(0)); assertEquals(3L, r.beaten(0)); r.felled(9, 50f); assertEquals(500L, r.quick(6))
        for (i in 1L..20L) r.landed(i); assertEquals((9L..20L).toList(), r.flights)
        // another phone with a quicker win: the quicker one stays
        val c = Box(); Records(c).felled(0, 19f); val l = Ledger(b); assertTrue(l.merge("star-ripper 1\n" + "q_0=" + c.m["q_0"])); assertEquals(190L, r.quick(0))
    }
    @Test fun lettingGoBeforeTheRingClosesSavesYouFromTheMoon() {
        var hits = 0; var saved = 0
        for (i in 0 until 60) { val s = Sim(Setup(i * 31L + 5, 1)); while (s.offer != null) s.choose(0); s.mass = 45f; s.ripped = s.galaxy.quota; val b = Bot(i.toLong(), Thumb.AVERAGE); var let = -9f
            while (!s.dead && s.time < 60f && s.giantsKilled == 0) { val th = s.threat; val d = s.danger; val on = s.tether; s.step(b.press(s))
                if (on != null && on.kind == Kind.GIANT && s.tether == null && th?.host === on && d in 0.06f..0.45f && s.events.none { it.type == Ev.HIT }) { let = s.time; saved++ }
                if (s.tether != null) let = -9f; if (s.events.any { it.type == Ev.HIT } && s.cause == Cause.MOON && s.time - let < 0.7f) hits++; s.events.clear() } }
        assertTrue("$hits of $saved", saved > 10 && hits * 12 <= saved)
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
    @Test fun theGuideKnowsEverything() { for (tab in 0..4) for (e in Guide.list(tab)) assertTrue(e.title + e.line, e.line.length in 20..125); assertEquals(Power.values().size, Guide.powers.size); assertEquals(Galaxies.all.size, Guide.giants.size) }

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

    // ---------------------------------------------------------------- danger you can see

    @Test fun everyNewDangerIsSaidOutLoudInOrderAndHungerIsNoLongerWhatEndsRuns() {
        var starved = 0
        (0 until 60).toList().parallelStream().map { i -> var last = 1; val s = play(i.toLong(), Thumb.KEEN, 0) { s -> for (e in s.events) if (e.type == Ev.DANGER) { assertEquals(last + 1, e.value.toInt()); last++ }; if (s.level < Step.DRIFT.level && s.depth == 0) assertTrue(s.stars.none { it.drifts && it.kind == Kind.SUN && !it.shard && !it.golden }); if (s.peakLevel < Step.HUNTER.level) assertTrue(s.pack.all.isEmpty()) }; s.cause }.toList().forEach { if (it == Cause.HUNGER) starved++ }
        assertTrue("$starved of 60 starved", starved <= 9)
    }
    @Test fun aHunterAlwaysShowsItsLineLongEnoughAndNeverBitesOutsideIt() {
        var bites = 0; var lunges = 0; var soon = 0; var stray = 0
        for (i in 0 until 60) { val lock = java.util.IdentityHashMap<Hunter, Float>(); val was = java.util.IdentityHashMap<Hunter, Hunter.Mood>(); val line = java.util.IdentityHashMap<Hunter, Float>()
            play(i.toLong(), Thumb.values()[1 + i % 5], i % 6, max = 200f) { s ->
                for (h in s.pack.all) {
                    if (h.locked && h !in lock) { lock[h] = s.time; line[h] = h.look }
                    if (h.mood == Hunter.Mood.LUNGE && was[h] == Hunter.Mood.AIM) { lunges++; if (h !in lock || s.time - lock[h]!! < 0.28f) soon++ else if (abs(Sim.wrap(h.look - line[h]!!)) > 0.05f) stray++ }
                    if (h.mood != Hunter.Mood.AIM) lock.remove(h)
                    was[h] = h.mood
                }
                bites += s.events.count { it.type == Ev.BITE }
                assertTrue(s.pack.all.size <= 5) } }
        assertTrue("$bites bites, $lunges lunges, $soon too soon, $stray off the line", bites > 20 && lunges > bites * 2 && soon == 0 && stray == 0)
    }
    @Test fun aHunterCanBeBroken() { var n = 0; for (i in 0 until 40) n += play(i.toLong(), Thumb.AVERAGE, 1, max = 120f).pack.broken; assertTrue("$n", n > 30) }
    @Test fun aBurningStarWarnsBeforeItGoes() {
        var n = 0
        for (i in 0 until 60) { val since = HashMap<Star, Float>()
            play(i.toLong(), Thumb.TAPPER, 3, max = 60f) { s -> for (o in s.stars) if (o.burning) since.putIfAbsent(o, s.time); for (e in s.events) if (e.type == Ev.NOVA && !e.star!!.golden) { n++; assertTrue(s.time - since[e.star]!! > 0.9f) } } }
        assertTrue("$n", n > 10)
    }
    // ---------------------------------------------------------------- fairness, first meetings, practice, the replay
    /** Nothing may crash into you that came out of nowhere: whatever hurt you was on the screen for a moment first. */
    @Test fun whatHurtsYouWasOnTheScreenFirst() {
        val hits = java.util.concurrent.atomic.AtomicInteger(); val blind = java.util.concurrent.atomic.AtomicInteger()
        (0 until 60).toList().parallelStream().forEach { i -> play(i.toLong(), listOf(Thumb.KEEN, Thumb.AVERAGE)[i % 2], i % 5, max = 200f) { s ->
            for (e in s.events) if (e.type == Ev.HIT || e.type == Ev.BEAM) { hits.incrementAndGet(); val o = e.star ?: continue; if (o.kind != Kind.GIANT && maxOf(o.shown, o.host?.shown ?: 0f) < 0.35f) blind.incrementAndGet() } } }
        assertTrue("${blind.get()} of ${hits.get()}", hits.get() > 300 && blind.get() < hits.get() * 0.03)
    }
    @Test fun theRunBehindDoesExactlyWhatTheRealOneDid() {
        var ends = 0
        for (i in 0 until 24) { val s = Sim(Setup(i.toLong(), i % 4)); val e = Echo(s); val b = Bot(i.toLong(), Thumb.values()[1 + i % 5])
            var k = 0; while (!s.dead && s.time < 200f) { if (++k % 900 == 0) s.shelter(); s.step(b.press(s)); s.events.clear(); assertFalse(e.broken) }
            if (!s.dead) continue
            assertFalse(e.sim.dead); while (e.left > 0) { e.next(); assertFalse(e.broken) }
            assertTrue(e.sim.dead); assertEquals(s.x, e.sim.x, 0f); assertEquals(s.score, e.sim.score, 0.0); assertEquals(s.cause, e.sim.cause); assertEquals(s.by?.seed, e.sim.by?.seed); ends++
            if (s.cause != Cause.HUNGER) assertTrue("${s.cause}", s.by != null || s.byBeast) }
        assertTrue("$ends", ends > 15)
    }
    @Test fun everyPracticeSkyCanBeFinishedAndNobodyDiesInIt() {
        for ((id, l) in Tutor.practice) { assertTrue(Guide.list(0).plus(Guide.list(1)).plus(Guide.list(2)).any { it.id == id })
            var done = 0; for (i in 0 until 8) { val t = Tutor(i * 31L + 5, listOf(l), id); val b = Bot(i.toLong(), listOf(Thumb.LATE, Thumb.KEEN, Thumb.AVERAGE)[i % 3]); while (!t.done && t.sim.time < 200f) { t.step(b.press(t.sim)); t.sim.events.clear(); assertFalse(t.sim.dead) }; if (t.done) done++ }
            assertTrue("${l.title}: $done of 8", done >= 6) }
    }
    @Test fun firstMeetingsAreOnePerThingAndCoverEveryDangerStep() {
        val ids = Meets.all.map { it.id }; assertEquals(ids.size, ids.toSet().size); assertTrue(ids.all { it in 0..62 }); assertTrue(Meets.all.all { it.line.length <= 125 && it.title.length <= 26 })
        for (p in Step.values()) assertTrue("$p", Meets.of(p) in ids); for (w in Wonder.values()) assertTrue("$w", Meets.of(w) in ids)
        // someone from an older build is not told what they have long known, but still hears what is newer
        val old = Meets.known((1L shl 2) or (1L shl 9) or (1L shl 13), 2); for (k in listOf(1, 7, 20, 21, 2, 9)) assertTrue("$k", old shr k and 1L == 1L); for (k in listOf(13, 14, 30, 34, 23, 11)) assertEquals("$k", 0L, old shr k and 1L)
        val met = java.util.concurrent.ConcurrentHashMap.newKeySet<Int>()
        (0 until 120).toList().parallelStream().forEach { i -> play(i.toLong(), if (i % 2 == 0) Thumb.AVERAGE else Thumb.SHARP, i % 6, max = 200f) { s -> if ((s.time * 120).toInt() % 24 == 0) for (m in Meets.all) if (m.id !in met && m.find(s) { _, _, _ -> true } != null) met += m.id } }
        assertEquals("never met: " + (ids - met), ids.toSet(), met.toSet())
    }

    @Test fun theJourneyHasAnEndAndAWayBeyondIt() {
        for (on in listOf(true, false)) {
            var done = false
            for (seed in 0L until 12L) { if (done) break
                val s = Sim(Setup(seed, 5)); val b = Bot(seed, Thumb.SHARP)
                while (!s.dead && s.time < 300f && !s.finale) { s.mass = maxOf(s.mass, 40f); s.step(b.press(s)); s.events.clear() }
                if (!s.finale) continue
                done = true; assertTrue(s.finished && s.waiting && s.giantsKilled == 1); val x = s.x; repeat(50) { s.step(true) }; assertEquals(x, s.x, 0f)
                s.flyOn(on); if (on) { assertNotNull(s.offer); s.choose(0); s.take(0); repeat(300) { s.step(it % 90 < 40) }; assertEquals(6, s.depth); assertFalse(s.finale) } else { assertTrue(s.dead && s.retired); assertEquals(Cause.NONE, s.cause) }
            }
            assertTrue(done)
        }
    }
    @Test fun rareThingsHappenAndDoWhatTheySay() {
        for (w in Wonder.values()) { val s = Sim(77); val b = Bot(77, Thumb.SHARP); while (s.time < 8f) { s.step(b.press(s)); s.events.clear() }
            s.rare.begin(w); val pay = s.worthNow; if (w == Wonder.ECLIPSE) assertTrue(pay >= 3.0)
            if (w == Wonder.WORMHOLE) { val was = s.ripped; s.rare.hx = s.x + s.vx * 1.2f; s.rare.hy = s.y + s.vy * 1.2f; for (k in 0 until 120) { s.x += (s.rare.hx - s.x) * 0.02f; s.y += (s.rare.hy - s.y) * 0.02f; s.step(false) }; assertTrue(s.events.any { it.type == Ev.JUMP }); assertEquals(minOf(s.galaxy.quota, was + 5), s.ripped) }
            if (w == Wonder.GOLDEN) { val g = s.rare.golden!!; g.h = 0.001f; g.x = s.x + 2.4f; g.y = s.y; val was = s.powers.size; repeat(40) { s.step(true) }; assertTrue(s.powers.size > was) }
            if (w == Wonder.STARFALL) { var n = 0; while (s.rare.now != null && !s.dead) { s.step(b.press(s)); n += s.events.count { it.type == Ev.SPARK }; s.events.clear() }; assertTrue("$n sparks", n >= 3) }
        }
        val met = (0 until 40).toList().parallelStream().mapToInt { play(it.toLong(), Thumb.AVERAGE, 0).rare.seen }.reduce(0) { a, b -> a or b }; assertEquals(15, met)
    }
    /** A star can break in the very step in which you crash. The game once closed on that. */
    @Test fun aStarThatBreaksWhileYouCrashStillCounts() {
        val same = (0 until 160).toList().parallelStream().mapToInt { i ->
            val s = Sim(Setup(i * 31L + 5)); val b = Bot(i * 7L, Thumb.AVERAGE); var n = 0
            while (!s.dead && s.time < 400f) { s.step(b.press(s)); while (s.offer != null) s.choose(0); if (s.routes != null) s.take(0); if (s.finale) s.flyOn(true)
                for (e in s.events) if (e.type == Ev.BURST || e.type == Ev.TWINS) { assertTrue(e.n >= 1); if (s.chain == 0) n++ }; s.events.clear() }
            n
        }.sum()
        assertTrue("never came up in the test", same > 0)
        val a = com.uruj.starripper.audio.AudioEngine(object : com.uruj.starripper.PcmOut { override val rate = 48000; override fun write(stereo: ShortArray, samples: Int) {}; override fun pause() {}; override fun resume() {}; override fun close() {} })
        for (n in -3..40) a.bell(n, 1f, 0f)
    }
    /** Our own sine and friends have to be as good as the system's, or the sky would feel different. */
    @Test fun ownMathsIsRight() {
        val r = java.util.Random(3); var worst = 0.0
        fun near(a: Float, b: Double) { val e = Math.abs(a - b) / Math.max(1e-3, Math.abs(b)); if (e > worst) worst = e }
        for (i in 0 until 200_000) {
            val x = (r.nextFloat() - 0.5f) * (if (i % 3 == 0) 6f else 4000f); val y = (r.nextFloat() - 0.5f) * 90f
            near(OwnMaths.sin(x), Math.sin(x.toDouble())); near(OwnMaths.cos(x), Math.cos(x.toDouble())); near(OwnMaths.atan2(y, x), Math.atan2(y.toDouble(), x.toDouble()))
            near(OwnMaths.exp(y), Math.exp(y.toDouble())); val b = r.nextFloat() * 40f + 1e-6f; near(OwnMaths.pow(b, y * 0.04f), Math.pow(b.toDouble(), (y * 0.04f).toDouble()))
        }
        assertTrue("$worst", worst < 2e-6)
        assertEquals(1f, OwnMaths.pow(3f, 0f)); assertEquals(0f, OwnMaths.atan2(0f, 0f)); assertEquals(Math.PI.toFloat(), OwnMaths.atan2(0f, -1f)); assertEquals(1f, OwnMaths.exp(0f)); assertEquals(0f, OwnMaths.exp(-900f))
    }
    @Test fun aWrittenDownFlightFliesTheSameAgain() {
        fun check(f: Flight) { val r = Flight.read("a head\n" + f.text() + "a tail\n").single(); var last: Sim? = null; assertEquals("${f.kind} ${f.extra}", -1, r.fly { s, _ -> last = s }); assertEquals(f.sim.score, last!!.score, 0.0); assertEquals(f.sim.dead, last!!.dead); assertEquals(f.step, r.steps); assertEquals(f.sim.rippedTotal, last!!.rippedTotal) }
        for (i in 0 until 24) {
            val daily = i % 4 == 3; val day = 20_800L + i; val s = Sim(if (daily) Setup(day * 7919L + 17, fixed = true, first = Galaxies.daily(day)) else Setup(i * 91L, i % 7, Power.values().toSet(), hard = i % 5 == 0, gentle = i % 6 == 0)); val f = Flight(s, if (daily) "daily" else "run", if (daily) day else 0L, "now")
            val b = Bot(i.toLong(), Thumb.values()[i % 6]); while (!s.dead && s.time < 150f) { if (s.time.toInt() % 20 == 7) s.shelter(); s.step(b.press(s)); for (e in s.events) f.on(e); s.events.clear(); if (f.step % 5000 == 0) f.text() }; check(f)
        }
        for (entry in listOf(-1, 13, 1, 22)) { val t = if (entry < 0) Tutor(5) else Tutor(5, listOf(Tutor.practice.getValue(entry)), entry); val f = Flight(t.sim, if (entry < 0) "tutorial" else "practice", entry.toLong(), "now"); val b = Bot(4, Thumb.LATE); var n = 0
            while (n++ < 120 * 60) { t.step(b.press(t.sim)); t.sim.events.clear(); if (entry < 0 && n % 1500 == 0) { f.skipped(); t.next() } }; check(f) }
    }
    /** Red, gold or pale blue: whatever you touch, the game says what came of it. */
    @Test fun noTouchIsSilent() {
        val signs = setOf(Ev.HIT, Ev.BEAM, Ev.COMET, Ev.BITE, Ev.SCORCH, Ev.SHELL, Ev.SAVED, Ev.DEATH, Ev.CLANG, Ev.GRAZE, Ev.SWALLOW, Ev.BURST, Ev.SPARK, Ev.HUNTER_HURT, Ev.HUNTER_DOWN, Ev.GIANT_LAYER, Ev.CRUMBLE, Ev.JUMP, Ev.WARP, Ev.LATCH, Ev.TIMED)
        val bad = (0 until 40).toList().parallelStream().map { i ->
            val s = Sim(Setup(i * 17L, i % 8, Power.values().toSet())); val b = Bot(i.toLong(), Thumb.values()[1 + i % 5]); var told = 0f; val since = HashMap<Any, Float>(); var out = ""
            while (!s.dead && s.time < 200f) { s.step(b.press(s)); if (s.events.any { it.type in signs }) told = s.time; s.events.clear()
                fun look(o: Any, on: Boolean) { if (!on) { since.remove(o); return }; val t = since.getOrPut(o) { s.time }; if (s.time - t > 0.3f && t - told > 0.3f) out = "$i at ${s.time}: $o" }
                for (o in s.stars) if (!o.dead && o.shown > 0.5f) look(o, kotlin.math.hypot(o.x - s.x, o.y - s.y) < o.r + s.radius * 0.6f)
                for (h in s.pack.all) if (h.mood != Hunter.Mood.LEAVE) look(h, kotlin.math.hypot(h.x - s.x, h.y - s.y) < h.r * 0.5f + s.radius * 0.5f) }
            out
        }.toList().filter { it.isNotEmpty() }
        assertTrue("$bad", bad.isEmpty())
    }
    @Test fun hardIsHarder() {
        fun far(hard: Boolean): Int = (0 until 40).toList().parallelStream().mapToInt { i ->
            val s = Sim(Setup(i.toLong(), hard = hard)); val b = Bot(i.toLong(), Thumb.AVERAGE)
            while (!s.dead && s.time < 300f) { s.step(b.press(s)); s.events.clear() }
            s.giantsKilled
        }.sum()
        val a = far(false); val b = far(true); assertTrue("$a $b", b < a * 0.8)
    }

    // ---------------------------------------------------------------- the ledger

    private class Phone : Store { val m = java.util.TreeMap<String, Long>(); override fun num(k: String) = m[k] ?: 0L; override fun num(k: String, v: Long) { m[k] = v }; override fun keys() = m.keys }
    @Test fun twoPhonesBecomeOneWithoutLosingAnything() {
        val a = Phone(); val b = Phone(); val pa = Progress(a); Progress(b); val la = Ledger(a); val lb = Ledger(b)
        la.score(Board.JOURNEY, 5000); lb.score(Board.JOURNEY, 9000); la.score(Board.HARD, 700); la.finish(true); la.earn(100); assertTrue(la.spend(30)); assertFalse(la.spend(1000)); lb.earn(40); la.grant("tail_x"); a.num("xp", 500); b.num("music", 0)
        val t = Tally(); t.n[Count.STARS.ordinal] = 400; pa.bank(t)
        assertTrue(lb.merge(la.pack())); assertTrue(la.merge(lb.pack()))
        assertEquals(la.pack(), lb.pack()); assertEquals(9000L, la.best(Board.JOURNEY)); assertEquals(700L, lb.best(Board.HARD)); assertTrue(lb.hardOpen && lb.owns("tail_x")); assertEquals(70L, lb.coins); assertEquals(Progress(a).points, Progress(b).points)
        val was = la.pack(); assertFalse(la.merge("nonsense")); assertFalse(la.merge("star-ripper 1\nbest=lots")); assertEquals(was, la.pack())
    }
    @Test fun missionNumbersFromEarlierBuildsStillMeanTheSame() { assertEquals("Rip 10 stars in one run", Progress.mission(0).text); assertEquals("m19", Progress.mission(19).id); assertEquals("Reach galaxy 7", Progress.mission(43).text); val b = Phone(); b.num("slot0", 4); b.num("slot1", 5); b.num("slot2", 6); assertEquals(listOf("m3", "m4", "m5"), Progress(b).active.map { it.id }) }
}
