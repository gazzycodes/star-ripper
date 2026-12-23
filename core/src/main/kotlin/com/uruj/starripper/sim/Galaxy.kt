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
    /** Deep space, two gas clouds and the hot filament colour. */
    val deep: Rgb, val gasA: Rgb, val gasB: Rgb, val hot: Rgb,
    /** Star colours, picked at random. Your tail takes the colour of what you rip. */
    val stars: List<Rgb>,
    val giant: Rgb,
    /** Stars to rip before the giant wakes. */
    val quota: Int,
    /** Share of dead stars once you are past the first third of the galaxy. */
    val cinders: Float,
    /** Root note offset in semitones for the music and the rip notes. */
    val key: Int = 0,
)

object Galaxies {
    val all = listOf(
        Galaxy(
            name = "EMBERVEIL",
            deep = Rgb(0.006f, 0.004f, 0.022f),
            gasA = Rgb(0.26f, 0.022f, 0.20f),
            gasB = Rgb(0.010f, 0.13f, 0.36f),
            hot = Rgb(0.95f, 0.26f, 0.10f),
            stars = listOf(
                Rgb(1.0f, 0.42f, 0.10f),   // amber
                Rgb(1.0f, 0.13f, 0.20f),   // scarlet
                Rgb(0.16f, 0.55f, 1.0f),   // blue
                Rgb(0.10f, 1.0f, 0.72f),   // sea green
                Rgb(0.80f, 0.20f, 1.0f),   // violet
            ),
            giant = Rgb(1.0f, 0.24f, 0.05f),
            quota = 14,
            cinders = 0.13f,
        ),
    )

    /** Past the last galaxy the journey keeps going: same sky recipe, turned to new colours, and hungrier. */
    fun at(depth: Int): Galaxy {
        val base = all[depth % all.size]
        val lap = depth / all.size
        if (lap == 0) return base
        val turn = (lap * 0.37f) % 1f
        fun t(c: Rgb) = turnHue(c, turn)
        return Galaxy(base.name, t(base.deep), t(base.gasA), t(base.gasB), t(base.hot),
            base.stars, t(base.giant), base.quota + 4 * lap, (base.cinders + 0.05f * lap).coerceAtMost(0.32f), (base.key + 5 * lap) % 12)
    }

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
