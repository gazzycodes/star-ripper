package com.uruj.starripper.meta

import com.uruj.starripper.sim.Cause
import com.uruj.starripper.sim.Ev
import com.uruj.starripper.sim.Event
import com.uruj.starripper.sim.Galaxies
import com.uruj.starripper.sim.Kind
import com.uruj.starripper.sim.Power
import com.uruj.starripper.sim.Sim
import kotlin.math.max
import kotlin.math.min

/** Where numbers are kept. The phone's own storage in the game, a map in tests. */
interface Store {
    fun num(k: String): Long
    fun num(k: String, v: Long)
    /** Everything there is a number for. */
    fun keys(): Set<String> = emptySet()
    fun flush() {}
}

/** Everything one run can count toward a mission or a rank. */
enum class Count { STARS, ARMORED, TWINS, PULSARS, GHOSTS, PERFECT, GREAT, CLOSE, GIANTS, WILD, CLEAN, HOLE_SECONDS, SECONDS, CHAIN, ROW, MASS, SCORE, GALAXY, DAILY, HUNTERS, DODGES, DANGER, WONDERS, GOLD, FINISH, HARD }

/** Counts while you play. Never touches storage. */
class Tally(val daily: Boolean = false, /** The missions this run was asked for. New ones wait for the next run. */ private val asked: Set<String>? = null, val hard: Boolean = false) {
    fun counts(m: Mission) = asked == null || m.id in asked
    val n = LongArray(Count.values().size)
    /** What of it was already written down, so leaving the app and coming back never counts twice. */
    val banked = LongArray(n.size)
    private var row = 0; private var hole = 0f
    operator fun get(c: Count) = n[c.ordinal]
    private fun add(c: Count, k: Long = 1) { n[c.ordinal] += k }
    private fun top(c: Count, v: Long) { n[c.ordinal] = max(n[c.ordinal], v) }

    fun on(e: Event) {
        when (e.type) {
            Ev.BURST -> e.star?.let { s ->
                if (s.kind != Kind.GIANT) { add(Count.STARS); if (s.dense) add(Count.ARMORED); if (s.kind == Kind.PULSAR) add(Count.PULSARS); if (s.ghost) add(Count.GHOSTS) }
            }
            Ev.TWINS -> add(Count.TWINS)
            Ev.TIMED -> { if (e.value >= 3f) { add(Count.PERFECT); row++; top(Count.ROW, row.toLong()) } else row = 0; if (e.value >= 2f) add(Count.GREAT) }
            Ev.HIT -> row = 0
            Ev.NERVE -> add(Count.CLOSE)
            Ev.HUNTER_DOWN -> add(Count.HUNTERS)
            Ev.DODGE -> add(Count.DODGES)
            Ev.WONDER -> add(Count.WONDERS)
            Ev.GOLD -> add(Count.GOLD)
            Ev.FINISH -> { add(Count.FINISH); if (hard) add(Count.HARD) }
            Ev.BITE -> row = 0
            else -> {}
        }
    }

    fun look(s: Sim, dt: Float) {
        if (s.blackHole) hole += dt
        n[Count.HOLE_SECONDS.ordinal] = hole.toLong(); n[Count.SECONDS.ordinal] = s.time.toLong()
        n[Count.GIANTS.ordinal] = s.giantsKilled.toLong(); n[Count.WILD.ordinal] = s.wildsBeaten.toLong(); n[Count.CLEAN.ordinal] = s.cleanGiants.toLong()
        top(Count.CHAIN, s.bestChain.toLong()); top(Count.MASS, s.peakMass.toLong()); top(Count.SCORE, s.score.toLong()); top(Count.DANGER, s.peakLevel.toLong())
        if (daily) { if (s.giantsKilled > 0) n[Count.DAILY.ordinal] = 1 } else top(Count.GALAXY, s.depth + 1L)
    }
}

/** [oneRun] missions need it all in a single run, the others add up over many. [after] is the galaxy you must have reached to be asked. */
class Mission(val id: String, val text: String, val count: Count, val need: Long, val oneRun: Boolean, val points: Int, val after: Int = 0)

/** How your tail burns. Looks only, never strength. */
enum class Look(val title: String, val how: Unlock, val amount: Int) {
    FED("STAR FED", Unlock.RANK, 1), EMBER("EMBER", Unlock.RANK, 2), AURORA("AURORA", Unlock.RANK, 4), GOLD("GOLD LEAF", Unlock.GIANTS, 5),
    TWOFOLD("TWOFOLD", Unlock.RANK, 7), DAYBREAK("DAYBREAK", Unlock.SEALS, 1), SILK("PEARL SILK", Unlock.RANK, 9), BLUE("BLUE FLAME", Unlock.PERFECT, 100),
    PRISM("PRISM", Unlock.RANK, 12), FROST("FROSTBITE", Unlock.GALAXY, 4), WEEK("SEVEN SUNS", Unlock.SEALS, 7), VOID("VOID", Unlock.RANK, 20),
}
enum class Unlock { RANK, GIANTS, PERFECT, SEALS, GALAXY }

/** One thing to chase, and how close it is. */
class Goal(val text: String, val have: Double, val need: Double, val kind: Int) { val part get() = (have / need).coerceIn(0.0, 1.0) }

/** What stays with you after a run: rank, missions, unlocks, the days you flew. All earned by playing, all kept on the phone. */
class Progress(private val st: Store) {
    companion object {
        /** Points needed to hold rank [r]. The first few come quickly, later ones take several good runs each. */
        fun at(r: Int): Long { val n = (r - 1).toLong(); return 30 * n + 9 * n * n }
        fun rankOf(points: Long): Int { var r = 1; while (points >= at(r + 1)) r++; return r }
        private val names = listOf(1 to "DRIFTER", 3 to "SPARK", 5 to "COMET", 8 to "STAR EATER", 11 to "GIANT SLAYER", 14 to "NIGHT MAKER", 18 to "BLACK HOLE", 23 to "GALAXY BREAKER", 30 to "STAR RIPPER")
        fun name(r: Int) = names.last { r >= it.first }.second

        val missions: List<Mission> = run {
            var i = 0
            fun m(t: String, c: Count, n: Int, one: Boolean, p: Int, after: Int = 0) = Mission("m${i++}", t, c, n.toLong(), one, p, after)
            listOf(
                m("Rip 10 stars in one run", Count.STARS, 10, true, 25), m("Get 5 GREATs or better", Count.GREAT, 5, false, 25), m("Reach a chain of 5", Count.CHAIN, 5, true, 25),
                m("Rip 40 stars", Count.STARS, 40, false, 30), m("Get 3 PERFECTs", Count.PERFECT, 3, false, 30), m("Beat a giant", Count.GIANTS, 1, false, 45),
                m("Become a black hole", Count.MASS, 46, true, 35), m("Score 10,000 in one run", Count.SCORE, 10000, true, 35), m("Rip 5 armored stars in one run", Count.ARMORED, 5, true, 35),
                m("Finish off both twins 3 times", Count.TWINS, 3, false, 40, 1), m("Reach a chain of 10", Count.CHAIN, 10, true, 40), m("Beat a giant without a crash", Count.CLEAN, 1, false, 55),
                m("Get 2 PERFECTs in a row", Count.ROW, 2, true, 40), m("Beat the giant of a daily sky", Count.DAILY, 1, false, 50), m("Rip 30 stars in one run", Count.STARS, 30, true, 45),
                m("Beat 2 giants in one run", Count.GIANTS, 2, true, 60), m("Reach mass 80", Count.MASS, 80, true, 50), m("Score 40,000 in one run", Count.SCORE, 40000, true, 55),
                m("Beat a giant on the wild way", Count.WILD, 1, false, 70, 1), m("Rip 5 pulsars", Count.PULSARS, 5, false, 50, 2), m("Stay a black hole for 40 seconds in one run", Count.HOLE_SECONDS, 40, true, 50),
                m("Get 8 PERFECTs in one run", Count.PERFECT, 8, true, 55), m("Rip 300 stars", Count.STARS, 300, false, 60), m("Reach galaxy 3", Count.GALAXY, 3, true, 60),
                m("Rip 12 armored stars in one run", Count.ARMORED, 12, true, 60), m("Get 3 PERFECTs in a row", Count.ROW, 3, true, 60), m("Beat 10 giants", Count.GIANTS, 10, false, 70),
                m("Score 100,000 in one run", Count.SCORE, 100000, true, 80), m("Finish off both twins 10 times", Count.TWINS, 10, false, 60, 1), m("Beat 3 giants in one run", Count.GIANTS, 3, true, 90),
                m("Slip past 8 comets or holes", Count.CLOSE, 8, false, 60, 3), m("Reach galaxy 4", Count.GALAXY, 4, true, 90), m("Win the giant on 3 daily skies", Count.DAILY, 3, false, 90),
                m("Reach a chain of 20", Count.CHAIN, 20, true, 80), m("Beat 5 giants without a crash", Count.CLEAN, 5, false, 90), m("Reach mass 150", Count.MASS, 150, true, 90),
                m("Beat 5 wild giants", Count.WILD, 5, false, 110, 1), m("Rip 15 ghosts", Count.GHOSTS, 15, false, 90, 5), m("Reach galaxy 5", Count.GALAXY, 5, true, 120),
                m("Get 5 PERFECTs in a row", Count.ROW, 5, true, 110), m("Score 250,000 in one run", Count.SCORE, 250000, true, 130), m("Reach galaxy 6", Count.GALAXY, 6, true, 150),
                m("Rip 1,500 stars", Count.STARS, 1500, false, 150), m("Reach galaxy 7", Count.GALAXY, 7, true, 200),
                // added later. New ones always go to the end, because the phone remembers missions by their number
                m("Break a hunter", Count.HUNTERS, 1, false, 35), m("Slip away from 3 lunges", Count.DODGES, 3, false, 35), m("Fly on at danger 6", Count.DANGER, 6, true, 40),
                m("See 2 rare events", Count.WONDERS, 2, false, 35), m("Break 3 hunters in one run", Count.HUNTERS, 3, true, 60), m("Rip a golden star", Count.GOLD, 1, false, 60),
                m("Fly on at danger 10", Count.DANGER, 10, true, 70), m("Break 25 hunters", Count.HUNTERS, 25, false, 90), m("Rip 5 golden stars", Count.GOLD, 5, false, 100),
                m("Fly on at danger 14", Count.DANGER, 14, true, 120), m("Finish the journey", Count.FINISH, 1, false, 250, 5), m("Finish the journey in hard mode", Count.HARD, 1, false, 500, 6),
            )
        }
        /** The order they are asked in: the later ones find their place between the first ones. */
        private val order: List<Int> = run {
            val at = mapOf(44 to 3, 45 to 6, 47 to 8, 46 to 10, 48 to 15, 49 to 18, 50 to 23, 51 to 28, 52 to 33, 53 to 36, 54 to 40, 55 to 43)
            val out = ArrayList<Int>(); for (i in 0 until 44) { at.entries.filter { it.value == i }.forEach { out += it.key }; out += i }; out        }
        /** After the list there is always one more, a step bigger each time. */
        fun mission(i: Int): Mission {
            if (i < missions.size) return missions[i]
            val k = i - missions.size; val step = k / 4 + 1
            return when (k % 4) {
                0 -> Mission("e$k", "Rip ${200 + 50 * step} stars", Count.STARS, 200L + 50 * step, false, 90)
                1 -> Mission("e$k", "Get ${40 + 10 * step} PERFECTs", Count.PERFECT, 40L + 10 * step, false, 90)
                2 -> Mission("e$k", "Beat ${8 + 2 * step} giants", Count.GIANTS, 8L + 2 * step, false, 110)
                else -> Mission("e$k", "Beat ${2 + step} giants without a crash", Count.CLEAN, 2L + step, false, 120)
            }
        }
    }

    private val slots = 3

    init {
        // people who played before ranks existed start with what they already did
        if (st.num("xpSet") == 0L) { st.num("xp", st.num("stars") + st.num("giants") * 25 + st.num("perfect") * 2); st.num("rankSeen", rankOf(st.num("xp")).toLong()); st.num("xpSet", 1); st.flush() }
        refill()
    }

    val points get() = st.num("xp")
    val rank get() = rankOf(points)
    val name get() = name(rank)
    val seals get() = st.num("seals").toInt()
    /** How much of the way to the next rank is done. */
    val part get() = part(points)
    fun part(p: Long): Float { val r = rankOf(p); return ((p - at(r)).toFloat() / (at(r + 1) - at(r))).coerceIn(0f, 1f) }

    // ---------------------------------------------------------------- missions

    /** The three missions you have now. */
    val active: List<Mission> get() = (0 until slots).mapNotNull { val v = st.num("slot$it"); if (v > 0) mission((v - 1).toInt()) else null }
    fun have(m: Mission, t: Tally? = null): Long {
        val run = t?.get(m.count) ?: 0L
        return if (m.oneRun) run else st.num("c_" + m.id) + run - (t?.banked?.get(m.count.ordinal) ?: 0L)
    }
    /** The closest you came in one run, for missions that need it all at once. */
    fun closest(m: Mission) = if (m.oneRun) st.num("c_" + m.id) else have(m)
    val missionsDone get() = st.num("mdone").toInt()

    private fun refill() {
        val reached = st.num("reached").toInt()
        for (s in 0 until slots) if (st.num("slot$s") == 0L) {
            val taken = (0 until slots).map { st.num("slot$it") - 1 }.toSet()
            var k = 0; fun at() = if (k < missions.size) order[k] else k
            while (st.num("done${at()}") == 1L || at().toLong() in taken || mission(at()).after > reached) k++
            val i = at()
            st.num("slot$s", i + 1L); st.num("c_" + mission(i).id, 0)
        }
    }

    /** What one banking changed, for the result screen. */
    class Gain(val before: Long, val after: Long, val done: List<Mission>, val newSeal: Boolean) {
        val rankBefore get() = rankOf(before); val rankAfter get() = rankOf(after)
    }

    /** Missions finished by this run so far that aren't written down yet. */
    fun finished(t: Tally) = active.filter { t.counts(it) && have(it, t) >= it.need }

    /** Writes a run down. Safe to call again and again during one run: only what is new counts. */
    fun bank(t: Tally, day: Long = 0): Gain {
        val before = points; var p = before
        fun fresh(c: Count) = t[c] - t.banked[c.ordinal]
        p += fresh(Count.STARS) + fresh(Count.GIANTS) * 25 + fresh(Count.PERFECT) * 2 + fresh(Count.WILD) * 20
        val done = ArrayList<Mission>()
        for (s in 0 until slots) {
            val i = (st.num("slot$s") - 1).toInt(); if (i < 0) continue
            val m = mission(i); if (!t.counts(m)) continue; val h = have(m, t)
            if (h >= m.need) { done += m; p += m.points; st.num("done$i", 1); st.num("slot$s", 0); st.num("mdone", st.num("mdone") + 1) }
            else st.num("c_" + m.id, if (m.oneRun) max(st.num("c_" + m.id), h) else h)
        }
        var seal = false
        if (t.daily && t[Count.DAILY] > 0 && st.num("sealDay") != day) { st.num("sealDay", day); st.num("seals", st.num("seals") + 1); p += 60; seal = true }
        for (k in t.n.indices) t.banked[k] = t.n[k]
        st.num("xp", p)
        refill()
        st.flush()
        return Gain(before, p, done, seal)
    }

    // ---------------------------------------------------------------- unlocks

    fun open(l: Look): Boolean = have(l) >= l.amount
    fun have(l: Look): Long = when (l.how) { Unlock.RANK -> rank.toLong(); Unlock.GIANTS -> st.num("giants"); Unlock.PERFECT -> st.num("perfect"); Unlock.SEALS -> st.num("seals"); Unlock.GALAXY -> st.num("reached") + 1 }
    fun need(l: Look): String = when (l.how) {
        Unlock.RANK -> "Rank ${l.amount}"; Unlock.GIANTS -> "Beat ${l.amount} giants"; Unlock.PERFECT -> "${l.amount} PERFECTs"
        Unlock.SEALS -> if (l.amount == 1) "1 daily seal" else "${l.amount} daily seals"; Unlock.GALAXY -> "Reach " + Galaxies.label(l.amount - 1)
    }
    val pool: Set<Power> get() = rank.let { r -> Power.values().filter { it.rank <= r }.toSet() }
    /** What a rank brings, or null. */
    fun gift(r: Int): String? = Power.values().firstOrNull { it.rank == r }?.let { "new power " + it.title } ?: Look.values().firstOrNull { it.how == Unlock.RANK && it.amount == r }?.let { "new tail " + it.title }
    /** The next rank that brings something. */
    fun nextGift(): Pair<Int, String>? { val r = rank; for (k in r + 1..r + 12) gift(k)?.let { return k to it }; return null }

    // ---------------------------------------------------------------- the next thing to chase

    /** Everything within reach, the closest first. [best] is the best score to beat, 0 when there is none. */
    fun goals(s: Sim, t: Tally, best: Long, reached: Int, num: (Long) -> String): List<Goal> {
        val out = ArrayList<Goal>()
        val sc = s.score.toLong()
        if (best > sc) out += Goal("${num(best - sc)} points short of ${if (t.daily) "today's best" else "your best"}", s.score, best.toDouble(), 0)
        for (m in active) { val h = max(have(m), if (m.oneRun) t[m.count] else 0); if (h in 1 until m.need) out += Goal(m.text + ":  ${num(min(h, m.need))} of ${num(m.need)}", h.toDouble(), m.need.toDouble(), 1) }
        val p = points; val r = rankOf(p)
        out += Goal("${num(at(r + 1) - p)} rank points to rank ${r + 1}" + (gift(r + 1)?.let { ": $it" } ?: ""), (p - at(r)).toDouble(), (at(r + 1) - at(r)).toDouble(), 2)
        s.giant?.let { if (it.h < 0.75f) out += Goal(if (it.layersLeft == 1) "The giant was on its last layer" else "The giant had ${it.layersLeft} of ${it.layers} layers left", 1.0 - it.h, 1.0, 3) }
        if (s.giant == null && !t.daily && s.depth >= reached && s.ripped * 2 > s.galaxy.quota) out += Goal("${s.galaxy.quota - s.ripped} stars from the giant of ${Galaxies.label(s.depth)}", s.ripped.toDouble(), s.galaxy.quota.toDouble(), 3)
        // the rank bar stands right below anyway, so a rank only speaks up when nothing else does
        return out.sortedByDescending { if (it.kind == 2) -1.0 else it.part }
    }
}
