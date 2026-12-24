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
    /** Semitones the whole soundtrack moves. */
    val key: Int = 0,
)

object Galaxies {
    val all = listOf(
        Galaxy(
            name = "EMBERVEIL", danger = "",
            deep = Rgb(0.006f, 0.004f, 0.022f), gasA = Rgb(0.26f, 0.022f, 0.20f), gasB = Rgb(0.010f, 0.13f, 0.36f), hot = Rgb(0.95f, 0.26f, 0.10f),
            shape = 0f,
            stars = listOf(Rgb(1.0f, 0.42f, 0.10f), Rgb(1.0f, 0.13f, 0.20f), Rgb(0.16f, 0.55f, 1.0f), Rgb(0.10f, 1.0f, 0.72f), Rgb(0.80f, 0.20f, 1.0f)),
            giant = Rgb(1.0f, 0.24f, 0.05f),
            quota = 12, layers = 4, cinders = 0.12f, twins = 0f, pulsars = 0f,
        ),
        Galaxy(
            name = "TWINFALL", danger = "Twin stars circle each other. Mind the other one.",
            deep = Rgb(0.003f, 0.012f, 0.016f), gasA = Rgb(0.012f, 0.20f, 0.17f), gasB = Rgb(0.30f, 0.13f, 0.018f), hot = Rgb(1.0f, 0.62f, 0.12f),
            shape = 1f,
            stars = listOf(Rgb(1.0f, 0.66f, 0.12f), Rgb(0.05f, 0.90f, 0.80f), Rgb(1.0f, 0.26f, 0.34f), Rgb(0.45f, 1.0f, 0.25f)),
            giant = Rgb(1.0f, 0.55f, 0.06f),
            quota = 14, layers = 5, cinders = 0.08f, twins = 0.42f, pulsars = 0f, giantMoon = true, key = 2,
        ),
        Galaxy(
            name = "PULSE DEEP", danger = "Pulsars fire beams. A thin line warns you first.",
            deep = Rgb(0.003f, 0.004f, 0.020f), gasA = Rgb(0.035f, 0.055f, 0.40f), gasB = Rgb(0.20f, 0.020f, 0.34f), hot = Rgb(0.22f, 0.52f, 0.86f),
            shape = 2f,
            stars = listOf(Rgb(0.30f, 0.62f, 1.0f), Rgb(1.0f, 0.16f, 0.62f), Rgb(0.52f, 0.30f, 1.0f), Rgb(0.20f, 0.95f, 1.0f)),
            giant = Rgb(0.42f, 0.36f, 1.0f),
            quota = 15, layers = 5, cinders = 0.06f, twins = 0f, pulsars = 0.30f, giantBeams = true, key = -2,
        ),
    )

    /** Past the last galaxy the journey keeps going: the same skies turned to new colours, with every danger at once. */
    fun at(depth: Int): Galaxy {
        val base = all[depth % all.size]
        val lap = depth / all.size
        if (lap == 0) return base
        val turn = (lap * 0.37f) % 1f
        fun t(c: Rgb) = turnHue(c, turn)
        return Galaxy(base.name, "Everything at once now.", t(base.deep), t(base.gasA), t(base.gasB), t(base.hot), base.shape,
            base.stars, t(base.giant), base.quota + 3 * lap, (base.layers + lap).coerceAtMost(8), 0.10f,
            max(base.twins, 0.16f), max(base.pulsars, 0.14f), base.giantMoon, base.giantBeams, (base.key + lap) % 5)
    }
    private fun max(a: Float, b: Float) = if (a > b) a else b

    fun label(depth: Int): String { val lap = depth / all.size; return at(depth).name + if (lap > 0) " " + (lap + 1) else "" }

    private fun turnHue(c: Rgb, turn: Float): Rgb {
        // rotate around the grey axis
        val a = turn * 2.0 * Math.PI
        val cs = Math.cos(a).toFloat(); val sn = Math.sin(a).toFloat() * 0.57735f; val k = (1f - cs) / 3f
        val r = c.r * (cs + k) + c.g * (k - sn) + c.b * (k + sn)
        val g = c.r * (k + sn) + c.g * (cs + k) + c.b * (k - sn)
        val b = c.r * (k - sn) + c.g * (k + sn) + c.b * (cs + k)
        return Rgb(r.coerceAtLeast(0f), g.coerceAtLeast(0f), b.coerceAtLeast(0f))
    }
}

/** What a beaten giant leaves you. One of three, for the rest of the run. Some can be taken again and add up. */
enum class Power(val title: String, val line: String, val most: Int) {
    MAW("WIDE MAW", "Every star feeds you 25% more", 2),
    REACH("LONG REACH", "Grab and tear from 35% further away", 2),
    CORE("IRON CORE", "A crash takes less of your mass", 2),
    FANG("COMET FANG", "Fling faster, and rip stars you fly past", 1),
    CALM("SLOW BURN", "You get hungry 30% slower", 2),
    BLAST("CHAIN BLAST", "Every star you burst tears its neighbors", 2),
    SENSE("DEEP SENSE", "Time slows while the ring closes", 1),
    SPARE("SECOND LIFE", "Heals you when a crash would end the run", 3),
}
