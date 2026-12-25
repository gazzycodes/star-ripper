package com.uruj.starripper

import com.uruj.starripper.meta.*
import com.uruj.starripper.sim.*
import org.junit.Assert.*
import org.junit.Test

class WeekAndSerpentTest {
    private class Phone : Store { val m = java.util.TreeMap<String, Long>(); override fun num(k: String) = m[k] ?: 0L; override fun num(k: String, v: Long) { m[k] = v }; override fun keys() = m.keys }
    // ---------------------------------------------------------------- the serpent, the second wind, the week
    @Test fun theSerpentAlwaysWarns() {
        var bites = 0
        for (i in 0 until 60) { val s = Sim(Setup(i * 91L + 4)); val b = Bot(i.toLong(), if (i % 2 == 0) Thumb.KEEN else Thumb.HOLDER); var near = -1f
            while (!s.dead && s.time < 260f) { s.step(b.press(s)); for (e in s.events) { if (e.type == Ev.SERPENT_NEAR) near = s.time; if (e.type == Ev.BITE && e.n == 1) { bites++; assertTrue("flight $i: bitten ${s.time - near} s after the hiss", near > 0f && s.time - near > 1.8f) }; if (e.type == Ev.SERPENT) near = -1f }; s.events.clear() } }
        assertTrue("it never bit anyone", bites > 3)
    }
    @Test fun aFullCircleCutsTheSerpent() {
        var done = 0; for (i in 0 until 12) { val q = Tutor(i * 77L + 1, listOf(Tutor.practice[19]!!), 19); val b = Bot(i.toLong(), Thumb.LATE); var n = 0; while (!q.done && n++ < 120 * 120) { q.step(b.press(q.sim)); q.sim.events.clear() }; if (q.done) done++ }
        assertTrue("$done of 12", done >= 8)
    }
    @Test fun aSecondWindComesOnceInAGalaxy() {
        var all = 0
        for (i in 0 until 40) { val s = Sim(Setup(i * 17L + 3)); val b = Bot(i.toLong(), Thumb.KEEN); val at = HashSet<Int>(); var left = 0
            while (!s.dead && s.time < 240f) { s.step(b.press(s)); for (e in s.events) { if (e.type == Ev.WIND) { all++; assertTrue("twice in galaxy ${s.depth}", at.add(s.depth)); left = 3 }; if (e.type == Ev.WIND_STAR) { assertEquals(--left, e.n); assertTrue(e.value > 0f) } }; s.events.clear() } }
        assertTrue("$all", all > 10)
    }
    @Test fun aWeekIsNeverLost() {
        val b = Phone(); val p = Progress(b); val k = p.week; val monday = 20000L - Math.floorMod(20000L + 3, 7L); assertEquals(7, Week.daysLeft(monday)); assertEquals(1, Week.daysLeft(monday + 6)); assertEquals(Week.of(monday) + 1, Week.of(monday + 7))
        fun fly(n: Long, day: Long): Progress.Gain { val t = Tally(); t.n[k.count.ordinal] = n; return p.bank(t, day) }
        assertNull(fly(100, monday).week); assertEquals(100L, k.have())
        // months later it is all still there, and so is the goal
        val third = fly(100, monday + 90); assertEquals(1, third.week!!.third); assertFalse(third.week!!.finished); assertEquals(200L, k.have())
        val end = fly(5000, monday + 91); assertTrue(end.week!!.finished); assertEquals(Week.pays[1] + Week.pays[2], end.week!!.points); assertEquals(1, k.done); assertTrue(p.open(Look.MOTES)); assertFalse(p.open(Look.CHART))
        assertTrue(k.resting(monday + 91)); assertNull(fly(5000, monday + 92).week); assertEquals(1, k.done)
        // from Monday on there is a new one, also for someone who comes back a year later
        assertFalse(k.resting(Week.of(monday + 91) * 7 + 7 - 3)); assertFalse(k.resting(monday + 400)); assertNotNull(fly(5000, monday + 400).week); assertEquals(2, k.done)
    }
    @Test fun theWeekSurvivesAMove() {
        val a = Phone(); val b = Phone(); val pa = Progress(a); val pb = Progress(b); fun fly(p: Progress, n: Long, day: Long) { val t = Tally(); t.n[p.week.count.ordinal] = n; p.bank(t, day) }
        fly(pa, 99999999, 20000); fly(pa, 5, 20010); fly(pb, 120, 20001); assertTrue(Ledger(b).merge(Ledger(a).pack())); assertEquals(1, pb.week.done); assertEquals(pa.week.have(), pb.week.have())
    }
    @Test fun everyWeeklyPictureCanBeFilled() {
        for (f in Week.figures) { assertEquals(f.x.size, f.y.size); assertTrue(f.lines.all { it in 0 until f.size }); assertEquals((0 until f.size).toSet(), f.lines.toSet()); assertTrue((f.x + f.y).all { it in 0f..1f }) }
        val b = Phone(); val k = Progress(b).week; for (i in 0 until 60) { b.m["wk_done"] = i.toLong(); val (f, lit) = k.figure(); assertTrue(lit < Week.figures[f % Week.figures.size].size); assertTrue(k.text, k.text.length < 40); assertTrue(k.need > 0) }
    }
}
