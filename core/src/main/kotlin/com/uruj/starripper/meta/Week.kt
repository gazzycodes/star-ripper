package com.uruj.starripper.meta

/**
 * One big thing to do in a week, a new one from Monday on. Nothing about it can be lost: a goal you don't finish stays until you do,
 * with all you have done for it, and a week you don't play costs nothing. Every finished goal lights a star for good.
 */
class Week(private val st: Store) {
    class Kind(val count: Count, val need: Long, val text: (String) -> String)
    /** A picture made of stars, in a field 1 wide and 1 high, and which of them are joined. */
    class Figure(val name: String, val x: FloatArray, val y: FloatArray, val lines: IntArray) { val size get() = x.size }

    companion object {
        /** About a dozen ordinary runs each. They come round again a little bigger, but never by more than half. */
        val kinds = listOf(
            Kind(Count.STARS, 500) { "Rip $it stars" }, Kind(Count.GIANTS, 15) { "Beat $it giants" }, Kind(Count.HUNTERS, 30) { "Break $it hunters" },
            Kind(Count.PERFECT, 100) { "Get $it PERFECTs" }, Kind(Count.CUTS, 16) { "Cut the serpent $it times" }, Kind(Count.SCORE, 1_200_000) { "Score $it points in all" },
            Kind(Count.GREAT, 200) { "Get $it GREATs or better" }, Kind(Count.ARMORED, 60) { "Rip $it armored stars" }, Kind(Count.HOLE_SECONDS, 1_000) { "Be a black hole for $it seconds" },
        )
        /** Rank points for each third of the way. */
        val pays = intArrayOf(60, 90, 150)
        val figures = listOf(
            Figure("THE SLINGSHOT", floatArrayOf(0.50f, 0.50f, 0.36f, 0.20f, 0.64f, 0.80f), floatArrayOf(0.06f, 0.42f, 0.62f, 0.92f, 0.62f, 0.92f), intArrayOf(0, 1, 1, 2, 2, 3, 1, 4, 4, 5)),
            Figure("THE SERPENT", floatArrayOf(0.10f, 0.26f, 0.42f, 0.52f, 0.62f, 0.76f, 0.92f), floatArrayOf(0.30f, 0.12f, 0.28f, 0.52f, 0.78f, 0.92f, 0.72f), intArrayOf(0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6)),
            Figure("THE CROWN", floatArrayOf(0.10f, 0.16f, 0.33f, 0.50f, 0.67f, 0.84f, 0.90f), floatArrayOf(0.88f, 0.20f, 0.55f, 0.95f, 0.55f, 0.20f, 0.88f), intArrayOf(0, 1, 0, 2, 2, 3, 3, 4, 4, 6, 6, 5, 5, 1)),
            Figure("THE HUNTER", floatArrayOf(0.12f, 0.30f, 0.50f, 0.70f, 0.88f, 0.62f, 0.50f, 0.38f), floatArrayOf(0.95f, 0.62f, 0.72f, 0.62f, 0.95f, 0.26f, 0.05f, 0.26f), intArrayOf(0, 1, 1, 2, 2, 3, 3, 4, 3, 5, 5, 6, 6, 7, 7, 1)),
        )
        /** Weeks since a Monday long ago. [day] is counted from 1970, which began on a Thursday. */
        fun of(day: Long) = Math.floorDiv(day + 3, 7L)
        fun daysLeft(day: Long) = (7 - Math.floorMod(day + 3, 7L)).toInt()
    }

    /** How many goals you ever finished. Each is a star in the sky. */
    val done get() = st.num("wk_done").toInt()
    private val round get() = done / kinds.size
    private val kind get() = kinds[done % kinds.size]
    /** Counted from what is finished, so the goal is the same on every phone you play on. */
    val need: Long get() { val n = kind.need * (100 + 10 * minOf(round, 5)) / 100; return if (n >= 100_000) n / 10_000 * 10_000 else n }
    val count get() = kind.count
    val text get() = kind.text("%,d".format(java.util.Locale.US, need))
    /** Resting: this week's goal is finished, and the next one comes on Monday. */
    fun resting(day: Long) = st.num("wk_at") == of(day) + 1
    fun have(t: Tally? = null) = minOf(need, st.num("wk_n" + done) + (t?.let { it[count] - it.banked[count.ordinal] } ?: 0L))
    /** Thirds already paid for. */
    val thirds get() = st.num("wk_t" + done).toInt()

    class Gain(val points: Int, val third: Int, val finished: Boolean, val text: String)

    /** Is there a goal the player hasn't looked at yet? */
    fun fresh(day: Long) = !resting(day) && st.num("wk_seen") < done + 1L
    fun look(day: Long) { if (fresh(day)) st.num("wk_seen", done + 1L) }

    /** Call before the run is marked as written down. Returns what it brought, or null. */
    fun bank(t: Tally, day: Long): Gain? {
        if (resting(day)) return null
        val h = have(t); val n = need; val what = text; val k = "wk_n$done"; val kt = "wk_t$done"
        st.num(k, h)
        val now = (h * 3 / n).toInt().coerceIn(0, 3); val was = thirds
        if (now <= was) return null
        val p = (was until now).sumOf { pays[it] }
        st.num(kt, now.toLong())
        if (now == 3) { st.num("wk_done", done + 1L); st.num("wk_at", of(day) + 1) }
        return Gain(p, now, now == 3, what)
    }

    // ---------------------------------------------------------------- the stars it lights

    /** Which picture is being filled now, and how many of its stars are lit. */
    fun figure(): Pair<Int, Int> { var left = done; var i = 0; while (left >= figures[i % figures.size].size) { left -= figures[i % figures.size].size; i++ }; return i to left }
}
