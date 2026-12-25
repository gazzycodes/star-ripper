package com.uruj.starripper.meta

import com.uruj.starripper.sim.Galaxies
import com.uruj.starripper.sim.Power

/** Every star, danger, giant and power in one line each. [galaxy] is where you first meet it. */
class Entry(val id: Int, val title: String, val line: String, val galaxy: Int, val power: Power? = null)

object Guide {
    val tabs = listOf("STARS", "DANGERS", "GIANTS", "RARE", "POWERS")
    val stars = listOf(
        Entry(0, "STAR", "Dashed white ring. Hold on until it breaks and feeds you.", 0),
        Entry(1, "ARMORED STAR", "Orange ring. Never hold to the end: let go when the closing ring meets yours, then come back for the rest.", 0),
        Entry(2, "TWIN STARS", "Two stars going round each other. Break one, then the other within 3 seconds, for a bonus.", 1),
        Entry(3, "PULSAR", "Small, white and quick. Worth three times the points, if you mind its beams.", 2),
        Entry(4, "GHOST STAR", "Fades in and out. You can only grab it while it glows, and it lets go of you when it fades.", 5),
        Entry(5, "BLACK HOLE", "This is you, from mass 46. Small stars become food you only have to touch, and crashes cost you less.", 0),
    )
    val dangers = listOf(
        Entry(13, "THE HUNTER", "Fly into it while its blue ring shows, burst a star beside it, or let it crash into one. Else your touch does nothing.", 0),
        Entry(19, "THE SERPENT", "From danger 6. Swims along the path you flew. Breaking stars throws it back, a full circle cuts it where you touch it.", 0),
        Entry(14, "BURNING STAR", "From danger 5. When a red ring closes on a star, rip it or leave the big circle: it explodes.", 0),
        Entry(6, "HUNGER", "You shrink all the time, faster with every danger level. At nothing the run is over. A PERFECT stops it for a moment.", 0),
        Entry(7, "DEAD STAR", "Dark, with red cracks. Never food. It holds you for one swing, then falls apart. Touching it is a crash.", 0),
        Entry(8, "MOON", "Circles a giant or an armored star along the thin red line. Let go before it comes round to you.", 1),
        Entry(9, "BEAM", "Pulsars fire from both ends. A thin dashed line shows where, a moment before.", 2),
        Entry(10, "COMET", "Flies straight along its dashes. A hit costs a third of your mass or more. Slip past closely for points.", 3),
        Entry(11, "ROGUE HOLE", "Pulls you in when you fly past, and touching it is a crash. Swing wide, or hold a star to stay safe.", 4),
        Entry(12, "PLATES", "Dark armor that circles the last giant and stands higher than its skin. Let go before one comes round.", 5),
    )
    val giants = Galaxies.all.mapIndexed { i, g -> Entry(20 + i, "GIANT OF " + g.name, (listOf(
        "${g.layers} layers. Dive in, let go when the rings meet, turn back and dive again. Brushing past costs nothing.",
        "${g.layers} layers and a dead moon that circles it. Dive just after the moon has passed.",
        "${g.layers} layers, and it fires a beam from both ends. The dashed line comes first.",
        "${g.layers} layers. It hurls comets. The dashes show their path a full second ahead.",
        "${g.layers} layers. It breathes: while it glows and rings run inward, it pulls you in much faster.",
        "${g.layers} layers and two plates that circle it. The ring already counts them in: trust the ring."))[i], i) }
    val rare = listOf(
        Entry(15, "STARFALL", "Sparks rain across the sky. Fly right into them: every one feeds you and keeps your chain alive.", 0),
        Entry(16, "GOLDEN STAR", "It crosses the sky once and holds a power. Rip it before it gets away.", 0),
        Entry(17, "ECLIPSE", "The sky goes dark, and every point counts three times until the light returns.", 0),
        Entry(18, "WORMHOLE", "Fly through the blue ring: you come out five stars closer to the giant, with nothing behind you.", 0),
    )
    val powers = Power.values().map { p -> Entry(40 + p.ordinal, p.title, p.line + (if (p.most > 1) ". Up to ${p.most} of them add up." else "."), 0, p) }
    fun list(tab: Int) = when (tab) { 0 -> stars; 1 -> dangers; 2 -> giants; 3 -> rare; else -> powers }
}
