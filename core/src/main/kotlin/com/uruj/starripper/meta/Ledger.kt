package com.uruj.starripper.meta

import kotlin.math.max

/** The tables a score can stand on. Online tables later use these names. */
enum class Board(val key: String) { JOURNEY("best"), HARD("bestHard"), DAILY("dayBest") }

/** What one finished run amounts to, in plain numbers. The only thing the outside world ever needs to hear about a run. */
class Report(val board: Board, val score: Long, val seconds: Int, val stars: Int, val giants: Int, val galaxy: Int, val from: Int, val danger: Int, val finished: Boolean, val day: Long, val seed: Long)

/**
 * The one door to the world outside the phone. Nobody stands behind it yet: the game plays, saves and pays out without it.
 * Sign-in, cloud saves, online tables, a shop or ads each become one implementation of this, and the game itself stays as it is.
 */
interface Services {
    /** A run is over and already written down on the phone. */
    fun runEnded(r: Report) {}
    /** Something that lasts has changed. [Ledger.pack] is what a cloud save would send. */
    fun saved(l: Ledger) {}
    object None : Services
}

/**
 * Everything that lasts, in one place: scores, rank points, unlocks, seals, the journey, and room for a currency.
 * Screens read from here and from [Progress]; only [Progress] and this class write.
 */
class Ledger(private val st: Store) {
    fun best(b: Board): Long = st.num(b.key)
    /** True when it is a new best. */
    fun score(b: Board, v: Long): Boolean { if (v <= best(b)) return false; st.num(b.key, v); return true }

    // the journey
    /** The furthest galaxy you ever entered, counted from 0. */
    val reached get() = st.num("reached").toInt()
    /** How often you beat the last giant, and how often of that on hard. */
    val finishes get() = st.num("finishes").toInt()
    val hardFinishes get() = st.num("finishesHard").toInt()
    val hardOpen get() = finishes > 0
    fun finish(hard: Boolean) { st.num("finishes", st.num("finishes") + 1); if (hard) st.num("finishesHard", st.num("finishesHard") + 1) }

    // a purse: what came in and what went out are kept apart, so two phones can be brought together without losing or doubling anything
    val coins get() = st.num("coinsIn") - st.num("coinsOut")
    fun earn(n: Long) { if (n > 0) st.num("coinsIn", st.num("coinsIn") + n) }
    fun spend(n: Long): Boolean { if (n <= 0 || n > coins) return false; st.num("coinsOut", st.num("coinsOut") + n); return true }

    // things that are owned for good, whoever sold or gave them
    fun owns(what: String) = st.num("own_$what") == 1L
    fun grant(what: String) = st.num("own_$what", 1)

    // ---------------------------------------------------------------- moving to another phone

    /** All of it as text: one line for each thing, a version first. */
    fun pack(): String = "star-ripper 1\n" + st.keys().filter(::lasts).sorted().joinToString("\n") { it + "=" + st.num(it) }

    /**
     * Brings in what another phone wrote. Everything here only ever grows, so the larger number wins and nothing can be lost.
     * The three missions you have right now stay, unless the other side is further along.
     */
    fun merge(text: String): Boolean {
        val lines = text.trim().lines(); if (lines.firstOrNull() != "star-ripper 1") return false
        val theirs = HashMap<String, Long>()
        for (l in lines.drop(1)) { val i = l.indexOf('='); val v = l.substring(i + 1).toLongOrNull(); if (i <= 0 || v == null) return false; val k = l.substring(0, i); if (lasts(k)) theirs[k] = v }
        val ahead = (theirs["mdone"] ?: 0L) > st.num("mdone")
        val sameDay = theirs["day"] == st.num("day"); val newer = (theirs["day"] ?: 0L) > st.num("day")
        for ((k, v) in theirs) when {
            k == "dayBest" -> if (newer) st.num(k, v) else if (sameDay) st.num(k, max(v, st.num(k)))
            k.startsWith("slot") || k.startsWith("c_") -> if (ahead) st.num(k, v)
            k == "seen" || k == "opened" -> st.num(k, v or st.num(k))
            else -> st.num(k, max(v, st.num(k)))
        }
        st.flush()
        return true
    }

    /** Settings and what this phone learned about itself stay here. */
    private fun lasts(k: String) = k !in setOf("music", "sound", "buzz", "shake", "fps", "saver", "sharp4", "look", "opened", "hard") && !k.startsWith("h_")
}
