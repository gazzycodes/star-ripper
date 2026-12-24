package com.uruj.starripper.sim

/**
 * The same run, a moment behind. It gets every input the real one got, so it does exactly the same things,
 * and when a run ends the last seconds are still ahead of it: that is the replay. Nothing is recorded but thumbs.
 */
class Echo(main: Sim) {
    companion object { const val LAG = 230; private const val SIZE = 512 }
    val sim = Sim(main.setup)
    private val code = ByteArray(SIZE); private val ax = FloatArray(SIZE); private val ay = FloatArray(SIZE)
    private var from = 0
    /** Steps and choices still to come. */
    var left = 0; private set
    /** It no longer does what the real one did. Only happens when a test reaches into the run. */
    var broken = false; private set

    init { main.tap = { c -> if (!broken) { if (left == SIZE) next(); val i = (from + left) % SIZE; code[i] = c.toByte(); ax[i] = main.x; ay[i] = main.y; left++; while (left > LAG && !broken) next() } } }

    /** Plays one more input. */
    fun next() {
        if (left == 0 || broken) return
        val i = from; from = (from + 1) % SIZE; left--
        if (sim.x != ax[i] || sim.y != ay[i]) { broken = true; return }
        when (val c = code[i].toInt()) { 0 -> sim.step(false); 1 -> sim.step(true); in 16..31 -> sim.choose(c - 16); in 32..47 -> sim.take(c - 32); 50 -> sim.shelter(); else -> sim.flyOn(c == 49) }
    }
}
