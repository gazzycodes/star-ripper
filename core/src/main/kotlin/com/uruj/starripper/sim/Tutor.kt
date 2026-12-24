package com.uruj.starripper.sim

/** The playable tutorial: a safe sky, one thing at a time, and each thing is learned by doing it. No screen in here, so bots can take the lessons too. */
class Tutor(seed: Long) {
    class Lesson(val title: String, val line: String, val need: Int, val word: String, val drill: Drill, val layers: Int = 0, val mass: Float = Tuning.START_MASS)

    companion object {
        val lessons = listOf(
            Lesson("HOLD", "Put your thumb down anywhere and keep it there. You swing around the marked star, fall closer and tear it apart.", 1, "star", Drill()),
            Lesson("FLING", "When a star breaks, lift your thumb and you fly on along the dots. Hold again as soon as the next star gets its ring.", 3, "stars", Drill()),
            Lesson("LET GO ON THE RING", "Orange ring: this star is armored. Never hold on to the end. Let go when the closing ring meets yours.", 2, "times", Drill(armored = 1f)),
            Lesson("LATER IS BETTER", "The later you let go, the more you tear off. Wait for the ring to turn red, then let go for a GREAT or a PERFECT.", 2, "times", Drill(armored = 1f)),
            Lesson("BEAT A GIANT", "The same thing, only bigger. Dive in, let go on the ring, turn back and dive again until its layers are gone.", 1, "giant", Drill(), layers = 2, mass = 30f),
            Lesson("STAY FED", "The bar below is your mass. It shrinks all the time, and at nothing the run is over. Eat until you are big again.", 1, "", Drill(hungry = true), mass = 8f),
            Lesson("KNOW WHAT HURTS", "Dark stars with red cracks are never food. A crash costs half your mass. Rip bright stars and stay off the dark ones.", 3, "stars", Drill(armored = 0.15f, cinders = 0.42f)),
            Lesson("THE HUNTER", "It circles you, stops and shows its line. Burst a star beside it, or let it crash into one. When the line turns solid, change what you are doing.", 1, "hunter", Drill(hunter = true), mass = 24f),
        )
    }

    val sim = Sim(Setup(seed, training = true, first = Galaxies.training))
    var at = 0; private set
    var have = 0; private set
    var done = false; private set
    /** Seconds since the last lesson was finished: the cheer before the next one. */
    var cheer = 9f; private set
    var time = 0f; private set
    /** What you just did that didn't count, and what to do instead. */
    var hint = ""; private set
    private var misses = 0
    val lesson get() = lessons[at.coerceAtMost(lessons.size - 1)]
    /** The world slows while the ring closes. */
    val slow get() = at in 2..4

    init { start() }

    private fun start() { val l = lesson; have = 0; time = 0f; hint = ""; misses = 0; sim.mass = maxOf(l.mass, if (at == 5) 0f else sim.mass.coerceAtMost(30f)); if (at == 5) sim.mass = l.mass; sim.teach(l.drill, l.layers) }

    fun step(press: Boolean) {
        cheer += Tuning.DT
        if (done) { sim.step(press); return }
        time += Tuning.DT
        sim.step(press)
        for (e in sim.events) on(e)
        if (at == 5) { have = 0; if (sim.mass >= 22f) next() }
        else if (have >= lesson.need) next()
    }

    private fun on(e: Event) {
        when (at) {
            0, 1 -> {
                if (e.type == Ev.BURST) have++
                if (e.type == Ev.RELEASE && e.star?.dead == false && ++misses >= 2) hint = "Hold longer. Don't lift until the star breaks."
            }
            2 -> { if (e.type == Ev.TIMED) have++; if (e.type == Ev.HIT) hint = "Too late. Let go a little sooner."; if (e.type == Ev.RELEASE && sim.time > 1f && e.star?.dense == true) hint = "Too early. Wait until the rings are close." ; if (e.type == Ev.TIMED) hint = "" }
            3 -> { if (e.type == Ev.TIMED && e.value >= 2f) { have++; hint = "" } else if (e.type == Ev.TIMED) hint = "Good, but early. Hold a little longer."; if (e.type == Ev.HIT) hint = "Too late. Let go a little sooner." }
            4 -> { if (e.type == Ev.BURST && e.star?.kind == Kind.GIANT) have++; if (e.type == Ev.HIT) hint = "Let go when the rings meet, then turn back to it." }
            6 -> { if (e.type == Ev.BURST) have++; if (e.type == Ev.HIT) hint = "That one hurt. In a real run it costs half your mass." }
            7 -> { if (e.type == Ev.HUNTER_DOWN) have++; if (e.type == Ev.BITE) hint = "It got you. Move when its line turns solid."; if (e.type == Ev.DODGE) hint = "Well dodged. Now burst a star right beside it." }
        }
    }

    fun next() {
        if (done) return
        cheer = 0f
        if (at + 1 >= lessons.size) { at = lessons.size; done = true; return }
        at++; start()
    }

    /** 0 to 1 inside this lesson. */
    val part get() = if (at == 5) ((sim.mass - 8f) / 14f).coerceIn(0f, 1f) else have.toFloat() / lesson.need
}
