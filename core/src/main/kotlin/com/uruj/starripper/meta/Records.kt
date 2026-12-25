package com.uruj.starripper.meta

import com.uruj.starripper.sim.Galaxies
import com.uruj.starripper.sim.Sim
import kotlin.math.max

/** Your own marks: the best of everything one flight can show, the quickest win over each giant, the last flights, and all of it together. */
class Records(private val st: Store) {
    enum class Mark(val key: String, val title: String, val from: Count, /** Said when it falls. */ val news: String) {
        TIME("bestTime", "Longest flight", Count.SECONDS, "Your longest flight"), CHAIN("bestChain", "Longest chain", Count.CHAIN, "Your longest chain"),
        STARS("r_stars", "Most stars", Count.STARS, "Most stars in one flight"), GIANTS("r_giants", "Most giants", Count.GIANTS, "Most giants in one flight"),
        PERFECT("r_perfect", "Most PERFECTs", Count.PERFECT, "Most PERFECTs in one flight"), ROW("r_row", "PERFECTs in a row", Count.ROW, "Most PERFECTs in a row"),
        MASS("r_mass", "Biggest mass", Count.MASS, "The biggest you have ever been"), DANGER("r_danger", "Highest danger", Count.DANGER, "The highest danger you have flown in"),
        HUNTERS("r_hunters", "Hunters broken", Count.HUNTERS, "Most hunters broken in one flight"),
    }
    companion object { const val FLIGHTS = 12; private const val TOP = 1_000_000L }

    fun best(m: Mark) = st.num(m.key)
    val giants = Galaxies.all.size + 1          // the last one is every giant behind the map
    /** Tenths of a second the quickest win took, or 0. Kept so that a larger number is the better one, like everything else that lasts. */
    fun quick(i: Int): Long = st.num("q_$i").let { if (it == 0L) 0L else TOP - it }
    fun beaten(i: Int) = st.num("n_$i")
    /** Everyone's giants from before these were counted are still in the total. */
    val seconds get() = st.num("t_seconds")
    val hunters get() = st.num("t_hunters")
    /** The scores of the last flights, the oldest first. */
    val flights: List<Long> get() { val n = st.num("h_n").toInt(); return (max(0, n - FLIGHTS) until n).map { st.num("h_${it % FLIGHTS}") } }

    /** Writes down what is new. Safe to call again and again in one flight. */
    fun write(t: Tally) {
        for (m in Mark.values()) if (t[m.from] > best(m)) st.num(m.key, t[m.from])
        fun fresh(c: Count) = t[c] - t.banked[c.ordinal]
        st.num("t_seconds", st.num("t_seconds") + fresh(Count.SECONDS)); st.num("t_hunters", st.num("t_hunters") + fresh(Count.HUNTERS))
    }

    /** A giant fell. True when none in this galaxy ever fell faster, and one did before. */
    fun felled(depth: Int, secs: Float): Boolean {
        val i = minOf(depth, giants - 1); val was = quick(i); val now = (secs * 10).toLong().coerceIn(1, TOP - 1)
        st.num("n_$i", st.num("n_$i") + 1)
        if (was != 0L && now >= was) return false
        st.num("q_$i", TOP - now); return was != 0L
    }

    /** The flight is over. */
    fun landed(score: Long) { val n = st.num("h_n"); st.num("h_${n % FLIGHTS}", score); st.num("h_n", n + 1) }

    /** What this flight beat, the biggest step first. [before] is what stood when it began. */
    fun news(before: LongArray): Mark? = Mark.values().filter { before[it.ordinal] > 0 && best(it) > before[it.ordinal] }.maxByOrNull { best(it).toDouble() / before[it.ordinal] }
    fun now() = LongArray(Mark.values().size) { best(Mark.values()[it]) }
}
