package com.uruj.starripper.sim

/** Every number that decides how the game feels, in one place. Distances are world units; the view is about 22 wide at the start. */
object Tuning {
    const val DT = 1f / 120f

    // --- you
    const val START_MASS = 14f
    /** Before your first star a crash costs nothing, but not for ever: this many seconds of flight or this many crashes, whichever comes first. */
    const val CALM_SECONDS = 30f
    const val CALM_CRASHES = 5
    const val STARVE_MASS = 3f
    const val HIT_KEEP = 0.5f
    const val HOLE_SHIELD = 0.80f         // a black hole loses only this much of what a crash would take
    const val HIT_KILL_MASS = 7f          // a hit that would leave less than this ends the run
    const val BLACK_HOLE_MASS = 46f
    const val BLACK_HOLE_LOST = 28f
    const val NEUTRON_MASS = 24f

    // --- free flight
    const val CRUISE = 15.5f
    const val FLING_KEEP = 0.85f          // how fast a fling settles back to cruise, per second
    const val FLING_BOOST = 1.14f
    const val BURST_BOOST = 1.22f
    const val MAX_SPEED = 46f
    const val PULL = 7.5f                 // how much stars bend your path when you aren't holding
    const val AIM_ASSIST = 0.21f          // radians a release may be nudged toward a star

    // --- the swing
    const val LATCH_RANGE = 9.8f          // gap to the star's surface
    const val SWING_BASE = 16f
    const val SWING_CLOSE = 13f           // extra speed when you skim the surface
    const val MAX_SPIN = 6.6f             // radians per second, keeps the release timeable
    const val SPIRAL = 2.3f               // how eagerly the swing falls inward
    const val SPIRAL_MAX = 15f
    const val SETTLE = 0.45f              // no grab can hit the surface sooner than this

    // --- the dive: a star too big to finish in one hold
    const val DIVE_ZONE = 3.9f            // from here down the fall is slow and even, so it can be read
    const val DIVE_SPEED = 3.1f           // about 1.25 s from the edge of the zone to the surface
    const val GRACE = 0.07f               // you may be this late: fingers and screens lag

    // seconds before the surface at which letting go counts as...
    const val PERFECT = 0.17f
    const val GREAT = 0.38f
    const val GOOD = 0.70f
    /** Seconds without hunger after a perfect one. Less in every galaxy, so nobody can live on timing alone. */
    fun feeds(depth: Int) = (FEEDS - FEEDS_DEPTH * depth).coerceAtLeast(0.7f)
    const val FEEDS = 2.2f
    const val FEEDS_DEPTH = 0.30f
    const val PACE_DEPTH = 0.06f          // dives get this much faster in every galaxy
    /** Free flight is played this far ahead, and what lies in the way lights up red. */
    const val FORESIGHT = 1.25f
    /** Whatever could hurt has been on the screen at least this long, or it slips aside. */
    const val NOTICE = 0.85f
    /** How much more than the plain view the camera may show when it is far out. */
    const val UNSEEN = 0.62f              // a crash is free with what was on the screen for less than this
    const val UNTOLD = 0.42f              // and with a moon or a twin that nothing warned you of for this long
    const val SIGHT = 1.12f
    /** How far your own path may bend to miss what you had no time to see, in radians a second. */
    const val BEND = 0.8f
    /** Moons, twins and beams come at you from the side: the ring or the dots have been telling you about them for at least this long. */
    const val TOLD = 0.62f
    /** What comes from the side needs room to get away from: its ring closes this much before the touch. */
    const val SIDE = 0.28f
    const val WARN = 1.0f                 // the ring appears
    /** The "let go" cue: a reaction from here lands in GREAT. A little less generous in every galaxy, never less than a person needs. */
    fun now(depth: Int) = (0.50f - 0.035f * depth).coerceAtLeast(0.36f)

    // --- ripping
    const val RIP_RANGE = 2.6f
    const val RIP_RATE = 1.9f

    // --- how fast it gets harder
    const val ARMORED = 0.16f             // share of armored stars at the start of a run
    const val ARMORED_LATE = 0.28f        // more by the time the giant wakes
    const val ARMORED_DEPTH = 0.05f       // more in each galaxy

    // --- hunger
    const val HUNGER_BASE = 0.70f
    const val HUNGER_SHARE = 0.032f
    const val HUNGER_LEVEL = 0.05f        // more with every danger level, and nothing on top: what you see is what you get

    // --- chain
    const val CHAIN_TIME = 4.2f
    const val CHAIN_TIME_MIN = 2.4f

    // --- beams (pulsars and the last giant)
    const val BEAM_LENGTH = 12f
    const val BEAM_HALF = 0.55f
    const val BEAM_FIRE = 0.72f           // share of its round after which a beam fires; the dashed line starts at 0.42
    // --- comets and rogue holes
    const val COMET_KEEP = 0.68f
    const val COMET_SPEED = 19f
    const val WELL_REACH = 15f
    const val WELL_PULL = 30f
    const val PLATE = 1.25f               // how far a plate stands above a giant's skin
    const val PLATE_HALF = 0.62f          // radians to each side
    const val GHOST_LIT = 3.4f            // seconds a ghost star glows, and the whole round
    const val GHOST_ROUND = 5.2f

    const val BEAM_KEEP = 0.80f           // mass left after a beam touches you

    fun playerRadius(mass: Float) = 0.42f * (mass / 10f).pow(0.45f)
    fun viewWidth(mass: Float): Float {
        val l = ln((mass / 10f).coerceAtLeast(1f)) * 1.442695f
        return 22f * (1f + 0.105f * l)
    }
    /** How many hits you live through from here. */
    fun afterHit(mass: Float, keep: Float, hole: Boolean) = mass * (if (hole) 1f - (1f - keep) * HOLE_SHIELD else keep)
    fun hitsLeft(mass: Float, keep: Float, hole: Boolean): Int { var m = mass; var h = hole; var n = 0; while (n < 9) { m = afterHit(m, keep, h); if (m < BLACK_HOLE_LOST) h = false; if (m < HIT_KILL_MASS) break; n++ }; return n }
    /** The mass under which the next hit ends the run. */
    fun fatalBelow(keep: Float, hole: Boolean) = HIT_KILL_MASS / (if (hole) 1f - (1f - keep) * HOLE_SHIELD else keep)
}

/** Length of a vector. The library's own guards against numbers no galaxy ever sees, and costs ten times as much. */
internal fun hypot(a: Float, b: Float) = kotlin.math.sqrt(a * a + b * b)
