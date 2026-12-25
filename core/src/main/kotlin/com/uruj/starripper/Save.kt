package com.uruj.starripper

import com.badlogic.gdx.Gdx
import com.uruj.starripper.meta.Store

/** Settings and records. Everything stays on the phone. */
class Save : Store {
    private val p = Gdx.app.getPreferences("starripper")
    /** On Android a value that was just written can't be read back before the next flush, so what was written is remembered here too. */
    private val now = HashMap<String, Any>()
    @Suppress("UNCHECKED_CAST") private inline fun <T : Any> read(k: String, from: () -> T): T = (now[k] as T?) ?: from()
    var best: Long by L("best"); var bestTime: Int by I("bestTime"); var bestChain: Int by I("bestChain")
    var runs: Int by I("runs"); var stars: Int by I("stars"); var reached: Int by I("reached")
    /** How many times you ever let go in time. The slow-motion lesson stops after a few. */
    var timed: Int by I("timed"); var perfect: Int by I("perfect"); var giants: Int by I("giants")
    var music: Boolean by B("music", true); var sound: Boolean by B("sound", true); var buzz: Boolean by B("buzz", true)
    var shake: Boolean by B("shake", true); var fps: Boolean by B("fps", false); var saver: Boolean by B("saver", false)
    /** Explain new things when they first show up, and show the last moment of a run again. */
    var hints: Boolean by B("hints", true); var replay: Boolean by B("replay", true)
    /** What was already explained, one bit for each first meeting. [vet]: played before these lessons existed. */
    var met: Long by L("met"); var metSet: Boolean by B("metSet", false); var vet: Boolean by B("vet", false)
    /** Practice skies finished, one bit for each guide entry. */
    var mastered: Long by L("mastered")
    /** Sharpness the frame-rate guard settled on for this phone, in percent. 0 means not learned yet. */
    var sharp: Int by I("sharp5")          // a new name when the picture costs something else than before: what an older build learned no longer counts
    /** The tutorial was finished or skipped. */
    var taught: Boolean by B("taught", false)
    /** ... and not left early. */
    var learned: Boolean by B("learned", false)
    /** What you have met so far, one bit for each guide entry. The rest stays a mystery. */
    var seen: Long by L("seen")
    var look: Int by I("look")
    /** The day your daily best belongs to, counted from 1970. */
    var day: Long by L("day"); var dayBest: Long by L("dayBest")
    /** Which of the sheets were opened at least once, one bit each. */
    var opened: Int by I("opened")

    /** Hard mode is chosen on the map and stays chosen. */
    var hard: Boolean by B("hard", false)

    override fun flush() = p.flush()
    override fun keys(): Set<String> = (p.get().keys + now.keys).map { it.removePrefix("p_") }.filter { it !in setOf("music", "sound", "buzz", "shake", "fps", "saver", "hard", "taught", "learned", "hints", "replay", "metSet", "vet") }.toSet()
    // older builds wrote some of these as whole numbers, and Android insists on reading back the same type
    override fun num(k: String): Long = when (k) { "stars" -> stars.toLong(); "giants" -> giants.toLong(); "perfect" -> perfect.toLong(); "reached" -> reached.toLong(); "best" -> best; "dayBest" -> dayBest; "day" -> day; "seen" -> seen; "met" -> met; "mastered" -> mastered
        "runs" -> runs.toLong(); "timed" -> timed.toLong(); "bestTime" -> bestTime.toLong(); "bestChain" -> bestChain.toLong(); "look" -> look.toLong(); "opened" -> opened.toLong(); "sharp5" -> sharp.toLong()
        else -> read("p_$k") { p.getLong("p_$k", 0L) } }
    override fun num(k: String, v: Long) { when (k) {
        "stars" -> stars = v.toInt(); "giants" -> giants = v.toInt(); "perfect" -> perfect = v.toInt(); "reached" -> reached = v.toInt(); "best" -> best = v; "dayBest" -> dayBest = v; "day" -> day = v; "seen" -> seen = v; "met" -> met = v; "mastered" -> mastered = v
        "runs" -> runs = v.toInt(); "timed" -> timed = v.toInt(); "bestTime" -> bestTime = v.toInt(); "bestChain" -> bestChain = v.toInt(); "look" -> look = v.toInt(); "opened" -> opened = v.toInt(); "sharp5" -> sharp = v.toInt()
        else -> { now["p_$k"] = v; p.putLong("p_$k", v) } } }

    private inner class L(val k: String) { operator fun getValue(t: Any?, q: Any?) = read(k) { p.getLong(k, 0L) }; operator fun setValue(t: Any?, q: Any?, v: Long) { now[k] = v; p.putLong(k, v) } }
    private inner class I(val k: String) { operator fun getValue(t: Any?, q: Any?) = read(k) { p.getInteger(k, 0) }; operator fun setValue(t: Any?, q: Any?, v: Int) { now[k] = v; p.putInteger(k, v) } }
    private inner class B(val k: String, val d: Boolean) { operator fun getValue(t: Any?, q: Any?) = read(k) { p.getBoolean(k, d) }; operator fun setValue(t: Any?, q: Any?, v: Boolean) { now[k] = v; p.putBoolean(k, v) } }
}
