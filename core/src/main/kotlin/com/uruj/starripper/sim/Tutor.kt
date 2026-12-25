package com.uruj.starripper.sim

/** The playable lessons: a safe sky, one thing at a time, and each thing is learned by doing it. No screen in here, so bots can take the lessons too.
 *  With one lesson from [practice] it is the practice sky of the guide. */
class Tutor(seed: Long, private val course: List<Lesson> = lessons, /** The guide entry being practised, or -1 for the tutorial. */ val entry: Int = -1) {
    /** What counts as done in a lesson. */
    enum class Aim { BURST, TIMED, GREAT, GIANT, FULL, HUNTER, TWINS, PULSAR, GHOST, NERVE, BURNING, DODGE, CUT }
    class Lesson(val title: String, val line: String, val need: Int, val word: String, val drill: Drill, val aim: Aim = Aim.BURST, val layers: Int = 0, val mass: Float = Tuning.START_MASS,
                 /** Said after something hurt you. */ val hurt: String = "", /** Shows your mass. */ val bar: Boolean = false, /** The world slows while the ring closes. */ val slow: Boolean = false)

    companion object {
        val lessons = listOf(
            Lesson("HOLD", "Put your thumb down anywhere and keep it there. You swing around the marked star, fall closer and tear it apart.", 1, "star", Drill()),
            Lesson("FLING", "When a star breaks, lift your thumb and you fly on along the dots. Hold again as soon as the next star gets its ring.", 3, "stars", Drill()),
            Lesson("LET GO ON THE RING", "Orange ring: this star is armored. Never hold on to the end. Let go when the closing ring meets yours.", 2, "times", Drill(armored = 1f), Aim.TIMED, hurt = "Too late. Let go a little sooner.", slow = true),
            Lesson("LATER IS BETTER", "The later you let go, the more you tear off. Wait for the ring to turn red, then let go for a GREAT or a PERFECT.", 2, "times", Drill(armored = 1f), Aim.GREAT, hurt = "Too late. Let go a little sooner.", slow = true),
            Lesson("BEAT A GIANT", "The same thing, only bigger. Dive in, let go on the ring, turn back and dive again until its layers are gone.", 1, "giant", Drill(), Aim.GIANT, 2, 30f, "Let go when the rings meet, then turn back to it.", slow = true),
            Lesson("STAY FED", "The bar below is your mass. It shrinks all the time, and at nothing the run is over. Eat until you are big again.", 1, "", Drill(hungry = true), Aim.FULL, mass = 8f, bar = true),
            Lesson("KNOW WHAT HURTS", "Dark stars with red cracks are never food. A crash costs you mass: red number, red flash. Rip bright stars, stay off dark ones.", 3, "stars", Drill(armored = 0.15f, cinders = 0.42f), hurt = "That one hurt. In a real run it costs half your mass.", bar = true),
            Lesson("THE HUNTER ATTACKS", "First a line, then it lunges along it. When the line turns solid, change what you are doing: grab a star, or let one go.", 2, "dodged", Drill(hunter = true), Aim.DODGE, mass = 24f, hurt = "It got you. Red always means that it cost you. Watch its line."),
            Lesson("NOW HIT IT BACK", "After a lunge it lies open, with a blue ring: fly right into it. Or burst a star beside it. At any other time your touch does nothing.", 1, "hunter", Drill(hunter = true), Aim.HUNTER, mass = 24f, hurt = "It got you. Move when its line turns solid.", bar = true),
        )

        private fun sky(i: Int) = Galaxies.all[i].with(quota = 9999)
        private fun giant(i: Int, line: String, hurt: String) = Lesson("GIANT OF " + Galaxies.all[i].name, line, 1, "giant", Drill(cinders = Galaxies.all[i].cinders, sky = sky(i)), Aim.GIANT, 3, 34f, hurt)
        /** One safe sky for each guide entry that can be practised. Nothing in here costs you anything. */
        val practice: Map<Int, Lesson> = mapOf(
            0 to Lesson("STAR", "Hold until it breaks, let go, and grab the next one before your chain runs out.", 6, "stars", Drill()),
            1 to Lesson("ARMORED STAR", "Let go when the closing ring meets yours. Go for the red moment: GREAT or PERFECT.", 4, "times", Drill(armored = 1f), Aim.GREAT, hurt = "Too late. Let go a little sooner."),
            2 to Lesson("TWIN STARS", "Break one, then go straight for the other. You have 3 seconds.", 1, "pair", Drill(sky = sky(1).copy(twins = 0.85f)), Aim.TWINS, hurt = "Let go before the other one swings round to you."),
            3 to Lesson("PULSAR", "Grab it right after it has fired. That is your quiet moment.", 3, "pulsars", Drill(sky = sky(2).copy(pulsars = 0.75f)), Aim.PULSAR, hurt = "That was its beam. Look for the thin dashed line first."),
            4 to Lesson("GHOST STAR", "Grab it as soon as it lights up, so you are done before it fades.", 4, "ghosts", Drill(sky = sky(5).copy(ghosts = 1f)), Aim.GHOST),
            5 to Lesson("BLACK HOLE", "You are big now. Small stars burst when you just fly past them. Eat your way through.", 10, "stars", Drill(cinders = 0.1f), Aim.BURST, mass = 90f, bar = true, hurt = "That one was bigger than you."),
            6 to Lesson("HUNGER", "You are starving. Rip as fast as you can until the bar is safe again.", 1, "", Drill(hungry = true), Aim.FULL, mass = 8f, bar = true),
            7 to Lesson("DEAD STAR", "Many dark ones here. Rip the bright ones between them. A dead star may hold you for one swing.", 6, "stars", Drill(cinders = 0.60f), hurt = "You flew into it. Watch where the dots point before you let go."),
            8 to Lesson("MOON", "Two things to time: the ring, and the moon on its red line.", 4, "times", Drill(armored = 1f, moons = true), Aim.TIMED, hurt = "The moon or the ring caught you. Leave a little sooner."),
            9 to Lesson("BEAM", "A dashed line shows where the beam comes. Be somewhere else when it does.", 4, "pulsars", Drill(sky = sky(2).copy(pulsars = 0.90f)), Aim.PULSAR, hurt = "That was a beam. Let go when the dashed line sweeps toward you."),
            10 to Lesson("COMET", "They fly straight along their dashes. Let some pass close to you, that pays.", 2, "close ones", Drill(comets = 3.4f), Aim.NERVE, hurt = "Look along the dashes. It never turns."),
            11 to Lesson("ROGUE HOLE", "It bends your path. Hold a star to stay safe, or swing wide around it.", 6, "stars", Drill(sky = sky(4).copy(wells = 0.50f)), hurt = "It pulled you in. Grab a star before you pass one."),
            12 to giant(5, "Dark plates circle it. The ring counts them in, so trust the ring.", "That was a plate, or too late. Trust the ring."),
            13 to Lesson("THE HUNTER", "When its line turns solid, change what you are doing. After the lunge it lies open: fly right into it. A star that bursts beside it hurts it too.", 2, "hunters", Drill(hunter = true), Aim.HUNTER, mass = 24f, hurt = "It got you. Move the moment its line turns solid."),
            14 to Lesson("BURNING STAR", "Red heat grows until it fills the circle, then it blows. Hold it and the clock stops: rip it, or leave the circle.", 4, "stars", Drill(burning = 1f), Aim.BURNING, hurt = "It blew up on you. Rip it sooner, or get out of the circle."),
            19 to Lesson("THE SERPENT", "It swims along your own path. Hold a star for one full circle, and you cut right through its body. Do it twice.", 2, "cuts", Drill(serpent = true, sky = sky(0)), Aim.CUT, mass = 24f, hurt = "It caught you. Break stars to throw it back, or turn sooner."),
            20 to giant(0, "Dive in, let go on the ring, turn back and dive again.", "Let go when the rings meet, then turn back to it."),
            21 to giant(1, "Dive just after its moon has passed you.", "Watch the moon as well as the ring."),
            22 to giant(2, "It fires from both ends. The dashed line comes first.", "Leave when its dashed line sweeps toward you."),
            23 to giant(3, "It hurls comets. The dashes show their path.", "Look along the dashes, and let go on the ring."),
            24 to giant(4, "While it glows it pulls you in much faster. The ring knows.", "Trust the ring, also while it glows."),
            25 to giant(5, "Two plates circle it. The ring counts them in.", "Trust the ring. It counts the plates."),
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
    val size get() = course.size
    val lesson get() = course[at.coerceAtMost(course.size - 1)]
    val slow get() = lesson.slow

    init { start() }

    private fun start() { val l = lesson; have = 0; time = 0f; hint = ""; misses = 0; sim.mass = if (l.aim == Aim.FULL) l.mass else maxOf(l.mass, sim.mass.coerceAtMost(30f)); sim.teach(l.drill, l.layers) }

    fun step(press: Boolean) {
        cheer += Tuning.DT
        if (done) { sim.step(press); return }
        time += Tuning.DT
        sim.step(press)
        for (e in sim.events) on(e)
        if (lesson.aim == Aim.FULL) { have = 0; if (sim.mass >= 22f) next() }
        else if (have >= lesson.need) next()
    }

    private fun on(e: Event) {
        val l = lesson; val s = e.star
        when (l.aim) {
            Aim.BURST -> { if (e.type == Ev.BURST) have++; if (at < 2 && entry < 0 && e.type == Ev.RELEASE && s?.dead == false && ++misses >= 2) hint = "Hold longer. Don't lift until the star breaks." }
            Aim.TIMED -> { if (e.type == Ev.RELEASE && sim.time > 1f && s?.dense == true) hint = "Too early. Wait until the rings are close."; if (e.type == Ev.TIMED) { have++; hint = "" } }
            Aim.GREAT -> if (e.type == Ev.TIMED) { if (e.value >= 2f) { have++; hint = "" } else hint = "Good, but early. Hold a little longer." }
            Aim.GIANT -> if (e.type == Ev.BURST && s?.kind == Kind.GIANT) have++
            Aim.HUNTER -> { if (e.type == Ev.HUNTER_DOWN) have++; if (e.type == Ev.DODGE) hint = "It missed! Now fly into it while the ring is blue."; if (e.type == Ev.CLANG) hint = "Not yet. It is only open right after a lunge." }
            Aim.DODGE -> { if (e.type == Ev.DODGE) { have++; hint = "" }; if (e.type == Ev.CLANG) hint = "Pale blue means that this touch did nothing." }
            Aim.TWINS -> { if (e.type == Ev.TWINS) { have++; hint = "" } else if (e.type == Ev.BURST && s?.twin == null) hint = "One down. Now the other, quickly." }
            Aim.PULSAR -> if (e.type == Ev.BURST && s?.kind == Kind.PULSAR) { have++; hint = "" }
            Aim.GHOST -> { if (e.type == Ev.BURST && s?.ghost == true) { have++; hint = "" }; if (e.type == Ev.FADED) hint = "It faded. Grab one that has just lit up." }
            Aim.NERVE -> if (e.type == Ev.NERVE) { have++; hint = "" }
            Aim.BURNING -> if (e.type == Ev.BURST && s != null && s.fuse < 90f) { have++; hint = "" }
            Aim.CUT -> { if (e.type == Ev.SERPENT_CUT) { have++; hint = "" }; if (e.type == Ev.SERPENT_NEAR) hint = "Its jaws are right behind you. Break a star, or hold on and swing round." }
            Aim.FULL -> {}
        }
        if (l.hurt.isNotEmpty() && (e.type == Ev.HIT || e.type == Ev.BEAM || e.type == Ev.COMET || e.type == Ev.BITE || (e.type == Ev.NOVA && sim.cause == Cause.NOVA && sim.safe > 0.98f))) hint = l.hurt
    }

    fun next() {
        if (done) return
        cheer = 0f
        if (at + 1 >= course.size) { at = course.size; done = true; return }
        at++; start()
    }

    /** 0 to 1 inside this lesson. */
    val part get() = if (lesson.aim == Aim.FULL) ((sim.mass - 8f) / 14f).coerceIn(0f, 1f) else have.toFloat() / lesson.need
}
