package com.uruj.starripper.sim

/** Colours are linear light, so values above 1 are fine and simply glow harder. */
class Rgb(val r: Float, val g: Float, val b: Float) {
    fun mix(o: Rgb, t: Float) = Rgb(r + (o.r - r) * t, g + (o.g - g) * t, b + (o.b - b) * t)
}

/**
 * A galaxy is data: its colours, how hungry it is, and which dangers it brings.
 * New galaxies are added to [Galaxies.all]; nothing else has to change.
 */
class Galaxy(
    val name: String,
    /** The new danger in a few words, shown on arrival. */
    val danger: String,
    /** Deep space, two gas clouds and the hot filament colour. */
    val deep: Rgb, val gasA: Rgb, val gasB: Rgb, val hot: Rgb,
    /** Shape of the clouds: 0 torn veils, 1 long bands, 2 cells and rings. */
    val shape: Float,
    /** Star colours, picked at random. Your tail takes the colour of what you rip. */
    val stars: List<Rgb>,
    val giant: Rgb,
    /** Stars to rip before the giant wakes, and how many layers it has. */
    val quota: Int, val layers: Int,
    /** Share of spawns that are dead stars, twins and pulsars. */
    val cinders: Float, val twins: Float, val pulsars: Float,
    val giantMoon: Boolean = false, val giantBeams: Boolean = false,
    /** Comets cross the sky, holes that pull, stars that fade. The last three are how the giant fights. */
    val comets: Float = 0f, val wells: Float = 0f, val ghosts: Float = 0f,
    val giantHurls: Boolean = false, val giantBreathes: Boolean = false, val giantPlates: Boolean = false,
    /** How this giant fights, in a few words. */
    val fight: String = "Dive in, and let go when the rings meet",
    /** Semitones the whole soundtrack moves. */
    val key: Int = 0,
    val twists: List<Twist> = emptyList(),
) {
    fun with(quota: Int = this.quota, layers: Int = this.layers, more: List<Twist> = emptyList(), turn: Float = 0f): Galaxy {
        fun t(c: Rgb) = if (turn == 0f) c else Galaxies.turnHue(c, turn)
        val all = (twists + more).distinct()
        return Galaxy(name, danger, t(deep), t(gasA), t(gasB), t(hot), shape, stars, t(giant), quota, layers, cinders, twins, pulsars, giantMoon, giantBeams,
            if (Twist.COMETS in all) maxOf(comets, 0.8f) else comets, if (Twist.HOLES in all) maxOf(wells, 0.10f) else wells, ghosts, giantHurls, giantBreathes, giantPlates, fight, key, all)
    }
}

/** The same sky with other shares of its special stars, for practice. */
fun Galaxy.copy(twins: Float = this.twins, pulsars: Float = this.pulsars, wells: Float = this.wells, ghosts: Float = this.ghosts) =
    Galaxy(name, danger, deep, gasA, gasB, hot, shape, stars, giant, quota, layers, cinders, twins, pulsars, giantMoon, giantBeams, comets, wells, ghosts, giantHurls, giantBreathes, giantPlates, fight, key, twists)

/** What makes a sky harder in a new way: on the wild way, on the daily sky, and on every later lap. */
enum class Twist(val title: String, val line: String, /** Harder, so it can stand on the wild way. */ val wild: Boolean = true) {
    QUICK("FAST FALL", "Every dive is a third faster"),
    DRIFT("NOTHING STANDS STILL", "All stars drift"),
    ARMOR("HEAVY SKY", "Far more armored stars"),
    DARK("LIGHTS OUT", "You only see what is near"),
    REGROW("HEALING GIANT", "Its layers grow back if you leave it alone"),
    THIN("THIN AIR", "You get hungry a third faster"),
    COMETS("COMET RAIN", "Comets here too"),
    HOLES("ROGUE HOLES", "Holes that pull, here too"),
    CURRENT("THE CURRENT", "The whole sky flows one way, and takes you along"),
    TITANS("TITANS", "Fewer stars, and all of them enormous"),
    HUNTED("HUNTING GROUND", "One more hunter than anywhere else"),
    SWARM("STAR SWARM", "Small stars, close together. Build a long chain", false),
    WONDERS("SKY OF WONDERS", "Rare things happen three times as often", false),
}

object Galaxies {
    val all = listOf(
        Galaxy(
            name = "EMBERVEIL", danger = "",
            deep = Rgb(0.006f, 0.004f, 0.022f), gasA = Rgb(0.26f, 0.022f, 0.20f), gasB = Rgb(0.010f, 0.13f, 0.36f), hot = Rgb(0.95f, 0.26f, 0.10f),
            shape = 0f,
            stars = listOf(Rgb(1.0f, 0.42f, 0.10f), Rgb(1.0f, 0.13f, 0.20f), Rgb(0.16f, 0.55f, 1.0f), Rgb(0.10f, 1.0f, 0.72f), Rgb(0.80f, 0.20f, 1.0f)),
            giant = Rgb(1.0f, 0.24f, 0.05f),
            quota = 14, layers = 5, cinders = 0.14f, twins = 0f, pulsars = 0f,
        ),
        Galaxy(
            name = "TWINFALL", danger = "Twin stars circle each other. Mind the other one.",
            deep = Rgb(0.003f, 0.012f, 0.016f), gasA = Rgb(0.012f, 0.20f, 0.17f), gasB = Rgb(0.30f, 0.13f, 0.018f), hot = Rgb(1.0f, 0.62f, 0.12f),
            shape = 1f,
            stars = listOf(Rgb(1.0f, 0.66f, 0.12f), Rgb(0.05f, 0.90f, 0.80f), Rgb(1.0f, 0.26f, 0.34f), Rgb(0.45f, 1.0f, 0.25f)),
            giant = Rgb(1.0f, 0.55f, 0.06f),
            quota = 15, layers = 6, cinders = 0.10f, twins = 0.42f, pulsars = 0f, giantMoon = true, key = 2,
            fight = "A moon circles it. Let go before it comes round",
        ),
        Galaxy(
            name = "PULSE DEEP", danger = "Pulsars fire beams. A thin line warns you first.",
            deep = Rgb(0.003f, 0.004f, 0.020f), gasA = Rgb(0.035f, 0.055f, 0.40f), gasB = Rgb(0.20f, 0.020f, 0.34f), hot = Rgb(0.22f, 0.52f, 0.86f),
            shape = 2f,
            stars = listOf(Rgb(0.30f, 0.62f, 1.0f), Rgb(1.0f, 0.16f, 0.62f), Rgb(0.52f, 0.30f, 1.0f), Rgb(0.20f, 0.95f, 1.0f)),
            giant = Rgb(0.42f, 0.36f, 1.0f),
            quota = 16, layers = 6, cinders = 0.09f, twins = 0f, pulsars = 0.30f, giantBeams = true, key = -2,
            fight = "It fires too. A thin line shows where",
        ),
        Galaxy(
            name = "FROSTWAKE", danger = "Comets cross the sky. The dashes show their path.",
            deep = Rgb(0.002f, 0.009f, 0.020f), gasA = Rgb(0.010f, 0.26f, 0.16f), gasB = Rgb(0.03f, 0.10f, 0.32f), hot = Rgb(0.45f, 1.0f, 0.62f),
            shape = 3f,
            stars = listOf(Rgb(0.55f, 0.90f, 1.0f), Rgb(0.20f, 1.0f, 0.55f), Rgb(0.95f, 0.95f, 1.0f), Rgb(0.40f, 0.45f, 1.0f)),
            giant = Rgb(0.30f, 0.85f, 1.0f),
            quota = 16, layers = 7, cinders = 0.08f, twins = 0f, pulsars = 0f, comets = 1f, giantHurls = true, key = 3,
            fight = "It hurls comets. Watch the dashes",
        ),
        Galaxy(
            name = "HOLLOW SEA", danger = "Rogue holes pull you in. Swing wide.",
            deep = Rgb(0.012f, 0.002f, 0.004f), gasA = Rgb(0.30f, 0.015f, 0.020f), gasB = Rgb(0.20f, 0.075f, 0.010f), hot = Rgb(1.0f, 0.50f, 0.10f),
            shape = 4f,
            stars = listOf(Rgb(1.0f, 0.30f, 0.06f), Rgb(1.0f, 0.75f, 0.25f), Rgb(1.0f, 0.10f, 0.25f), Rgb(0.95f, 0.85f, 0.75f)),
            giant = Rgb(1.0f, 0.10f, 0.04f),
            quota = 17, layers = 7, cinders = 0.08f, twins = 0f, pulsars = 0f, wells = 0.24f, giantBreathes = true, key = -4,
            fight = "It breathes. When it glows, it pulls you in faster",
        ),
        Galaxy(
            name = "GHOSTLIGHT", danger = "Ghost stars fade. Grab them while they glow.",
            deep = Rgb(0.010f, 0.008f, 0.020f), gasA = Rgb(0.20f, 0.13f, 0.34f), gasB = Rgb(0.06f, 0.24f, 0.24f), hot = Rgb(1.0f, 0.72f, 0.90f),
            shape = 5f,
            stars = listOf(Rgb(1.0f, 0.62f, 0.85f), Rgb(0.62f, 0.70f, 1.0f), Rgb(0.60f, 1.0f, 0.85f), Rgb(1.0f, 0.85f, 0.62f)),
            giant = Rgb(0.85f, 0.55f, 1.0f),
            quota = 18, layers = 8, cinders = 0.10f, twins = 0f, pulsars = 0f, ghosts = 0.45f, giantPlates = true, key = 5,
            fight = "Two plates circle it. They stand higher than its skin",
        ),
    )

    /** Past the last galaxy the journey keeps going, and there no two journeys are alike: every run finds skies of its own. */
    fun at(depth: Int, seed: Long = 0L): Galaxy = if (depth < all.size) all[depth] else Beyond.sky(depth - all.size, seed)

    /** The sky of one day: the rules of the first galaxy with one twist, in the colours of any of them. */
    fun daily(day: Long): Galaxy {
        val look = all[((day * 5 + 2) % all.size).toInt()]; val one = all[0]
        return Galaxy("DAILY SKY", dailyTwist(day).line, look.deep, look.gasA, look.gasB, look.hot, look.shape, look.stars, look.giant,
            one.quota, one.layers, one.cinders, 0f, 0f, key = ((day * 3) % 9 - 4).toInt(), twists = listOf(dailyTwist(day)))
    }
    private val kind = listOf(Twist.DRIFT, Twist.COMETS, Twist.ARMOR, Twist.DARK, Twist.QUICK, Twist.HOLES, Twist.REGROW)
    /** From Dec 27, 2026 three more. A list that changes on a fixed day never changes a sky someone is in the middle of. */
    private val kinds = kind + listOf(Twist.CURRENT, Twist.TITANS, Twist.HUNTED)
    fun dailyTwist(day: Long) = if (day < 20814) kind[(day % kind.size).toInt()] else kinds[(day % kinds.size).toInt()]

    /** A calm place to learn in. */
    val training = all[0].with(quota = 9999, layers = 2)

    fun label(depth: Int): String = if (depth < all.size) all[depth].name else "BEYOND ${depth - all.size + 1}"

    fun turnHue(c: Rgb, turn: Float): Rgb {
        // rotate around the grey axis
        val a = turn * 2.0 * Math.PI
        val cs = Math.cos(a).toFloat(); val sn = Math.sin(a).toFloat() * 0.57735f; val k = (1f - cs) / 3f
        val r = c.r * (cs + k) + c.g * (k - sn) + c.b * (k + sn)
        val g = c.r * (k + sn) + c.g * (cs + k) + c.b * (k - sn)
        val b = c.r * (k - sn) + c.g * (k + sn) + c.b * (cs + k)
        return Rgb(r.coerceAtLeast(0f), g.coerceAtLeast(0f), b.coerceAtLeast(0f))
    }
}

/** Where to go after a giant. The wild way is harder and pays more. */
class Route(val wild: Boolean, val twist: Twist?)

/** What a beaten giant leaves you. One of three, for the rest of the run. Some can be taken again and add up. */
enum class Power(val title: String, val line: String, val most: Int, /** 0 is there from the start, others wait for this rank. */ val rank: Int = 0) {
    MAW("WIDE MAW", "Every star feeds you 25% more", 2),
    REACH("LONG REACH", "Grab and tear from 35% further away", 2),
    CORE("IRON CORE", "A crash takes less of your mass", 2),
    FANG("COMET FANG", "Fling faster, and rip stars you fly past", 1),
    CALM("SLOW BURN", "You get hungry 30% slower", 2),
    BLAST("CHAIN BLAST", "Every star you burst tears its neighbors", 2),
    SENSE("DEEP SENSE", "Time slows while the ring closes", 1),
    SPARE("SECOND LIFE", "Heals you when a crash would end the run", 3),
    FOCUS("STEADY HAND", "Perfect is half again as easy to hit", 1, 3),
    LINKS("LONG CHAIN", "Chains last 60% longer", 1, 5),
    ECHO("ECHO", "A Perfect also bursts the nearest star", 1, 8),
    COLD("COLD HEART", "Beams and comets take half as much", 1, 11),
    BANE("GIANT'S BANE", "Your dives wear giants down twice as fast", 1, 14),
    SHELL("HARD LIGHT", "Every 25 seconds a shell takes one crash", 1, 18),
}
