package com.uruj.starripper.gfx

import com.uruj.starripper.sim.Ev
import com.uruj.starripper.sim.Event
import com.uruj.starripper.sim.Galaxies
import com.uruj.starripper.sim.Kind
import com.uruj.starripper.sim.Rgb
import com.uruj.starripper.sim.Sim
import com.uruj.starripper.sim.Star
import com.uruj.starripper.sim.Tuning
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Everything between the simulation and the picture: camera, slow motion, shake, shock waves, matter. */
class Fx(val particles: Particles) {
    class Shock { var x = 0f; var y = 0f; var r = 0f; var speed = 0f; var k = 0f; var decay = 1f }

    private val rnd = Random(99)
    var camX = 0f; var camY = 0f
    private var camVX = 0f; private var camVY = 0f
    var viewW = 22f
    private var punch = 0f
    private var shake = 0f
    var shakeX = 0f; var shakeY = 0f
    var shakeOn = true
    var time = 0f                         // picture time, runs with slow motion

    /** 1 is normal speed. The sim runs on this clock; the frame-rate meter never looks at it. */
    var speed = 1f; private set
    private var freeze = 0f
    private var slow = 1f; private var slowBack = 3f

    val shocks = Array(4) { Shock() }
    private var nextShock = 0
    var flash = 0f; var flashColor = Rgb(1f, 1f, 1f)
    var fringe = 0f
    var hole = 0f                         // 0 comet, 1 full black hole
    private var holeKick = 0f
    var dense = 0f                        // toward a neutron star
    var disk = 0f
    var presence = 1f                     // fades you out on death
    var pulse = 0f
    var danger = 0f                       // red creeping in from the edges when you are nearly gone
    var sky = 1f
    /** The colours you chose for your tail. */
    var look = com.uruj.starripper.meta.Look.FED
    /** Lights out: only what is near you glows. */
    var dark = 0f
    /** The danger level as the sky shows it: 0 calm, 1 burning. */
    var heat = 0f
    var eclipse = 0f
    /** The closing ring, smoothed so it never jumps. */
    var ringTime = 9f; private set
    var gradeK = 0f; private set
    var gradeSize = 0f; private set
    var gradeColor = Rgb(1f, 1f, 1f); private set
    /** 1 slows the world to about half: the first lessons, and the power that senses danger. */
    var sense = 0f
    /** 1 all but stops it: something new is being explained. */
    var meet = 0f
    /** 1 when the sky stands still because words are waiting to be read. */
    var still = 0f

    // the tail: where you were, newest last
    companion object { const val TAIL = 300 }
    val tx = FloatArray(TAIL); val ty = FloatArray(TAIL); val tr = FloatArray(TAIL); val tg = FloatArray(TAIL); val tb = FloatArray(TAIL)
    val tw = FloatArray(TAIL); val tk = FloatArray(TAIL); val tl = FloatArray(TAIL)
    var tailHead = 0; var tailCount = 0
    private var along = 0f
    private var emit = 0f; private var shed = 0f; private var dust = 0f

    fun reset(s: Sim) {
        particles.clear()
        for (k in shocks) k.k = 0f
        camX = s.x; camY = s.y + 5f; camVX = 0f; camVY = 0f
        viewW = Tuning.viewWidth(s.mass)
        punch = 0f; shake = 0f; speed = 1f; freeze = 0f; slow = 1f; flash = 0f; fringe = 0f
        hole = 0f; holeKick = 0f; dense = 0f; disk = 0f; presence = 1f; tailHead = 0; tailCount = 0; along = 0f; sky = 1f; ringTime = 9f; gradeK = 0f; sense = 0f; meet = 0f; still = 0f; dark = 0f
        heat = warmth(s); eclipse = 0f
        for (i in 0 until 90) mote(s, false)
    }

    /** Called once per sim step so the tail is exact however low the frame rate goes. */
    fun afterStep(s: Sim) {
        val i = tailHead
        tx[i] = s.x; ty[i] = s.y
        val heat = 1f + 0.9f * s.ripping
        tr[i] = s.cr * heat; tg[i] = s.cg * heat; tb[i] = s.cb * heat
        tw[i] = s.radius * (1.15f + 0.9f * s.ripping)
        tk[i] = 0.75f + 0.6f * s.ripping
        along += hypot(s.x - s.px, s.y - s.py)
        tl[i] = along
        tailHead = (tailHead + 1) % TAIL
        tailCount = min(TAIL, tailCount + 1)
    }

    fun shock(x: Float, y: Float, k: Float, speed: Float, decay: Float) {
        val s = shocks[nextShock]; nextShock = (nextShock + 1) % shocks.size
        s.x = x; s.y = y; s.r = 0.4f; s.k = k; s.speed = speed; s.decay = decay
    }

    fun slowMo(to: Float, hold: Float, back: Float) { slow = min(slow, to); freeze = max(freeze, hold); slowBack = back }
    fun bump(k: Float) { shake = min(1.5f, shake + k) }

    /** [real] is wall time, [dt] is game time after slow motion. */
    fun update(s: Sim, real: Float, dt: Float, dead: Boolean) {
        time += dt
        if (freeze > 0f) freeze -= real else slow += (1f - slow) * (1f - exp(-real * slowBack))
        if (slow > 0.985f) slow = 1f
        speed = slow * (1f - 0.55f * sense) * (1f - 0.955f * meet) * (1f - still)
        val d = if (s.tether == null) 9f else s.danger
        ringTime = if (d > 5f) 9f else if (ringTime > 5f) d else ringTime - dt + (d - (ringTime - dt)) * (1f - exp(-real * 22f))
        gradeK = max(0f, gradeK - real * 2.6f)

        // camera: leads you, settles between you and the star you swing on
        val t = s.tether
        var gx = s.x + s.vx * 0.30f; var gy = s.y + s.vy * 0.30f
        if (t != null) {
            val k = if (t.kind == Kind.GIANT) 0.42f else 0.55f
            gx = s.x + (t.x - s.x) * k + s.vx * 0.04f; gy = s.y + (t.y - s.y) * k + s.vy * 0.04f
        }
        if (dead) { gx = s.x; gy = s.y }
        val stiff = if (t != null) 26f else 20f
        val damp = 2f * sqrt(stiff) * 0.95f
        camVX += ((gx - camX) * stiff + (s.vx * (if (dead) 0f else 0.55f) - camVX) * damp) * dt
        camVY += ((gy - camY) * stiff + (s.vy * (if (dead) 0f else 0.55f) - camVY) * damp) * dt
        camX += camVX * dt; camY += camVY * dt
        var want = Tuning.viewWidth(s.mass) * (1f + 0.10f * ((hypot(s.vx, s.vy) - 20f) / 20f).coerceIn(-0.4f, 1f))
        s.giant?.let { if (!it.dead) { val d = hypot(it.x - s.x, it.y - s.y) - it.r; want *= 1f + 0.38f * (1f - (d / 26f).coerceIn(0f, 1f)) } }
        if (dead) want *= 0.72f
        viewW += (want - viewW) * (1f - exp(-dt * (if (dead) 1.6f else 2.4f)))
        punch *= exp(-real * 7f)

        shake *= exp(-real * 5.5f)
        val a = if (shakeOn) shake * shake * viewW * 0.045f else 0f
        shakeX = (sin(time * 71f) + sin(time * 113f + 1f)) * a * 0.6f; shakeY = (sin(time * 83f + 2f) + sin(time * 127f)) * a * 0.6f

        for (k in shocks) if (k.k > 0f) {
            k.r += k.speed * dt; k.speed *= exp(-dt * 1.1f); k.k *= exp(-dt * k.decay)
            if (k.k < 0.02f) k.k = 0f
        }
        heat += (warmth(s) - heat) * (1f - exp(-real * 0.9f)); eclipse += ((if (s.rare.eclipse) 1f else 0f) - eclipse) * (1f - exp(-real * 1.4f))
        dark += ((if (com.uruj.starripper.sim.Twist.DARK in s.galaxy.twists) 1f else 0f) - dark) * (1f - exp(-real * 1.5f))
        flash *= exp(-real * 6.5f); if (flash < 0.003f) flash = 0f
        fringe *= exp(-real * 4f)
        pulse *= exp(-real * 5f)
        val sm = 1f - exp(-dt * 4f)
        hole += ((if (s.blackHole && !dead) 1f else 0f) - hole) * (1f - exp(-dt * (if (s.blackHole) 3.2f else 5f)))
        holeKick *= exp(-dt * 2.6f)
        dense += (((s.mass - Tuning.NEUTRON_MASS * 0.7f) / (Tuning.NEUTRON_MASS * 0.6f)).coerceIn(0f, 1f) - dense) * sm
        disk += ((0.55f + 0.75f * s.ripping + min(0.5f, s.mass / 400f)) * hole - disk) * sm
        if (dead) presence *= exp(-real * 5f)

        if (!dead) feed(s, dt)
        s.current?.let { a ->          // you can see the way the whole sky flows
            gust += dt * 34f
            while (gust > 1f) { gust -= 1f; val c = s.galaxy.stars[rnd.nextInt(s.galaxy.stars.size)]; val v = 17f + 12f * rnd.nextFloat()
                particles.add(camX + (rnd.nextFloat() - 0.5f) * viewW * 1.5f - cos(a) * 8f, camY + (rnd.nextFloat() - 0.5f) * viewW * 2.8f - sin(a) * 8f, cos(a) * v, sin(a) * v, 0.8f + 0.7f * rnd.nextFloat(), 0.05f + 0.04f * rnd.nextFloat(), 0.5f + c.r * 0.6f, 0.5f + c.g * 0.6f, 0.5f + c.b * 0.6f, 0.75f, st = 0.13f, dr = 0f) }
        }
        particles.update(dt, s.x, s.y, s.vx, s.vy, s.radius * (1f + hole * 0.4f), if (dead) 0f else 0.15f + hole * (0.7f + s.mass / 160f))
    }

    private var gust = 0f
    private fun warmth(s: Sim) = if (s.training) 0f else ((s.heat - 1.6f) / 10f).coerceIn(0f, 1f) * (if (s.depth >= 6) 0.22f else 1f)          // behind the map the skies keep their own colours
    fun holeRadius(s: Sim) = s.radius * 0.70f * hole * (1f + holeKick) * presence
    fun half() = viewW * 0.5f * (1f - punch)

    private fun mote(s: Sim, edge: Boolean) {
        val a = rnd.nextFloat() * 2f * PI.toFloat()
        val d = if (edge) viewW * (0.7f + 0.6f * rnd.nextFloat()) else viewW * 1.2f * sqrt(rnd.nextFloat())
        val c = s.galaxy.stars[rnd.nextInt(s.galaxy.stars.size)]
        particles.add(camX + cos(a) * d + s.vx * (if (edge) 0.5f else 0f), camY + sin(a) * d + s.vy * (if (edge) 0.5f else 0f),
            (rnd.nextFloat() - 0.5f) * 2f, (rnd.nextFloat() - 0.5f) * 2f, 2.5f + rnd.nextFloat() * 3f, 0.045f + 0.05f * rnd.nextFloat(),
            0.5f + c.r * 0.5f, 0.5f + c.g * 0.5f, 0.5f + c.b * 0.5f, 0.35f + 0.5f * rnd.nextFloat(), st = 0.03f, dr = 0.3f)
    }

    private fun feed(s: Sim, dt: Float) {
        dust += dt * 34f
        while (dust > 1f) { dust -= 1f; mote(s, true) }

        val sp = hypot(s.vx, s.vy) + 0.001f
        // sparks shaken off your tail
        shed += dt * (26f + 60f * s.ripping + 2f * sp)
        while (shed > 1f) {
            shed -= 1f
            val o = (rnd.nextFloat() - 0.5f) * s.radius * 1.6f; val c = Looks.color(look, rnd.nextFloat() * 0.5f, along, time, s.cr, s.cg, s.cb)
            particles.add(s.x - s.vy / sp * o, s.y + s.vx / sp * o, s.vx * (0.25f + 0.3f * rnd.nextFloat()) + gauss() * 1.6f, s.vy * (0.25f + 0.3f * rnd.nextFloat()) + gauss() * 1.6f,
                0.35f + rnd.nextFloat() * 0.8f, 0.05f + 0.07f * rnd.nextFloat() * (1f + s.radius), c[0], c[1], c[2], 1.1f, dr = 2.4f)
        }

        // a star on its way into a giant leaves its light behind it
        for (i in s.stars.indices) { val o = s.stars[i]; if (o.eaten <= 0f || o.dead) continue
            for (k in 0 until 5) { val a = rnd.nextFloat() * 6.2831855f; val d = o.r * rnd.nextFloat().let { sqrt(it) }
                particles.add(o.x + cos(a) * d, o.y + sin(a) * d, o.vx * (0.15f + 0.45f * rnd.nextFloat()), o.vy * (0.15f + 0.45f * rnd.nextFloat()), 0.45f + 0.5f * rnd.nextFloat(), 0.07f + 0.12f * rnd.nextFloat(), o.color.r, o.color.g, o.color.b, 0.9f, dr = 1.8f) } }

        // matter torn off the star, falling toward you
        for (i in s.stars.indices) {
            val t = s.stars[i]
            if (t.tear < 0.04f || t.dead) continue
            emit += dt * t.tear * (if (t.kind == Kind.GIANT) 900f else 620f)
            while (emit > 1f) {
                emit -= 1f
                val a = t.tearAngle + gauss() * (0.34f - 0.12f * t.tear)
                val lift = 1f + 0.35f * t.tear * rnd.nextFloat()
                val ux = cos(a); val uy = sin(a)
                val out = 3f + 9f * rnd.nextFloat()
                val tan = (rnd.nextFloat() - 0.2f) * 7f * s.spin
                val hot = rnd.nextFloat(); val w = if (hot > 0.72f) 0.55f else 0.08f
                particles.add(t.x + ux * t.r * lift, t.y + uy * t.r * lift, ux * out - uy * tan, uy * out + ux * tan,
                    0.45f + 0.5f * rnd.nextFloat(), 0.035f + 0.055f * rnd.nextFloat() * (0.6f + 0.4f * s.radius),
                    t.color.r + w, t.color.g + w * 0.9f, t.color.b + w * 0.8f, 0.9f + 0.9f * hot, mv = Particles.FALL, st = 0.034f)
            }
        }
        if (s.stars.none { it.tear > 0.04f }) emit = 0f
    }

    private fun gauss() = rnd.nextGaussian().toFloat()

    private fun explode(x: Float, y: Float, r: Float, c: Rgb, vx: Float, vy: Float, k: Float, spin: Float) {
        val n = (190 * k * sqrt(r)).toInt().coerceAtMost(900)
        for (i in 0 until n) {
            val a = rnd.nextFloat() * 6.2831855f
            val sp = (3f + 22f * rnd.nextFloat() * rnd.nextFloat()) * (0.75f + 0.22f * r) * (0.8f + 0.2f * k)
            val d = r * 0.5f * rnd.nextFloat()
            val h = rnd.nextFloat(); val w = if (h > 0.8f) 0.8f else 0.10f * h
            particles.add(x + cos(a) * d, y + sin(a) * d, cos(a) * sp - sin(a) * sp * 0.45f * spin + vx * 0.12f, sin(a) * sp + cos(a) * sp * 0.45f * spin + vy * 0.12f,
                0.5f + 1.3f * rnd.nextFloat(), 0.035f + 0.065f * rnd.nextFloat() * sqrt(r), c.r + w, c.g + w, c.b + w, 1f + 1.6f * h, dr = 1.7f + rnd.nextFloat(), st = 0.045f)
        }
        // clouds as wide as the screen cost a phone far more than small ones, so a giant leaves fewer and brighter ones
        val clouds = if (r > 5f) 7 else 4 + (3 * k).toInt(); val thick = if (r > 5f) 1.5f else 1f
        for (i in 0 until clouds) {
            val a = rnd.nextFloat() * 6.2831855f
            particles.add(x + cos(a) * r * 0.5f, y + sin(a) * r * 0.5f, cos(a) * r * 1.3f, sin(a) * r * 1.3f, 2.2f + 1.6f * rnd.nextFloat(), r * (1.1f + rnd.nextFloat()),
                c.r * 0.8f + 0.03f, c.g * 0.8f + 0.02f, c.b * 0.8f + 0.05f, 0.34f * thick, Particles.CLOUD, gr = r * 0.9f, dr = 1.2f, sd = rnd.nextFloat())
        }
        particles.add(x, y, 0f, 0f, 0.62f, r * 0.9f, c.r, c.g, c.b, 2.0f, Particles.RING, Particles.STILL, gr = 11f + r * 5.5f * k, sd = rnd.nextFloat())
        particles.add(x, y, 0f, 0f, 0.42f, min(r * 4.2f * sqrt(k), 22f), c.r, c.g, c.b, if (k > 3f) 0.9f else 1.5f, Particles.FLASH, Particles.STILL)
    }

    /** For the end of the journey. */
    fun firework(s: Sim) {
        val c = s.galaxy.stars.let { Galaxies.all[rnd.nextInt(Galaxies.all.size)].stars[rnd.nextInt(3)] }
        val x = camX + (rnd.nextFloat() - 0.5f) * viewW * 0.9f; val y = camY + (rnd.nextFloat() - 0.2f) * viewW * 0.9f
        explode(x, y, 0.9f + rnd.nextFloat(), c, 0f, 0f, 1.2f, 0f); shock(x, y, 0.8f, 26f, 2.4f)
    }

    fun on(e: Event, s: Sim) {
        when (e.type) {
            Ev.LATCH -> { pulse = max(pulse, 0.3f) }
            Ev.RELEASE -> { punch = -0.02f }
            Ev.BURST -> {
                val st = e.star!!
                val big = st.kind == Kind.GIANT
                explode(e.x, e.y, st.r0 * (if (big) 0.9f else 0.75f), st.color, e.vx, e.vy, if (big) 4f else 1f + min(0.8f, s.chain * 0.05f), s.spin)
                shock(e.x, e.y, if (big) 5f else 0.9f + 0.22f * st.r0, if (big) 44f else 26f, if (big) 1.1f else 2.4f)
                bump(if (big) 1.5f else 0.30f + 0.06f * st.r0)
                slowMo(if (big) 0.08f else 0.30f, if (big) 0.55f else 0.05f, if (big) 1.5f else 9f)
                punch = max(punch, if (big) 0.10f else 0.035f)
                fringe = max(fringe, if (big) 0.25f else 0.03f); pulse = 1f
                if (big) { flash = 0.45f; flashColor = st.color.mix(Rgb(1f, 1f, 1f), 0.6f) }
            }
            Ev.SWALLOW -> { fringe = max(fringe, 0.08f); bump(0.25f) }
            Ev.CRUMBLE -> if (e.n == 1) {          // it fell into a giant or a wormhole: its own colour, thrown back from where it went in
                val c = e.star!!.color; val v = hypot(e.vx, e.vy).coerceAtLeast(0.01f)
                for (i in 0 until 90) { val a = kotlin.math.atan2(e.vy, e.vx) + gauss() * 0.75f; val sp = 5f + 16f * rnd.nextFloat()
                    particles.add(e.x + gauss() * e.value * 0.4f, e.y + gauss() * e.value * 0.4f, cos(a) * sp, sin(a) * sp, 0.5f + 0.8f * rnd.nextFloat(), 0.06f + 0.10f * rnd.nextFloat(), c.r, c.g, c.b, 0.9f, dr = 2.4f) }
                particles.add(e.x, e.y, 0f, 0f, 0.6f, e.value * 1.2f, c.r, c.g, c.b, 1.3f, Particles.RING, Particles.STILL, gr = 9f)
                shock(e.x - e.vx / v, e.y - e.vy / v, 0.8f, 24f, 2.6f); bump(0.22f)
            } else {
                for (i in 0 until 70) {
                    val a = rnd.nextFloat() * 6.2831855f; val sp = 2f + 9f * rnd.nextFloat()
                    particles.add(e.x + cos(a) * e.value * 0.7f, e.y + sin(a) * e.value * 0.7f, cos(a) * sp, sin(a) * sp, 0.6f + rnd.nextFloat(), 0.06f + 0.08f * rnd.nextFloat(),
                        1f, 0.30f, 0.12f, 0.35f + 0.5f * rnd.nextFloat(), dr = 2.2f)
                }
            }
            Ev.HIT -> if (e.n >= 2) {          // free: a bounce in pale blue, the colour of everything that costs nothing
                shock(e.x, e.y, 1.1f, 26f, 2.6f); bump(0.45f); slowMo(0.40f, 0.05f, 6f); particles.add(e.x, e.y, 0f, 0f, 0.45f, 3.2f, 0.72f, 0.88f, 1f, 1.2f, Particles.RING, Particles.STILL, gr = 7f)
            } else if (e.n == 0) {
                explode(e.x, e.y, 1.6f, Rgb(1f, 0.55f, 0.35f), e.vx, e.vy, 1.3f, s.spin)
                shock(e.x, e.y, 2.2f, 30f, 2.2f); bump(1.0f); slowMo(0.12f, 0.10f, 5f); fringe = 0.22f
                flash = 0.16f; flashColor = Rgb(1f, 0.16f, 0.10f); danger = 0.5f
            }
            Ev.TIMED -> {
                val g = e.value.toInt()
                gradeK = 1f; gradeSize = g.toFloat()
                gradeColor = when (g) { 3 -> Rgb(0.75f, 1.1f, 1.5f); 2 -> Rgb(1.4f, 1.0f, 0.35f); else -> Rgb(0.9f, 0.7f, 0.5f) }
                if (g >= 2) {
                    shock(e.x, e.y, if (g == 3) 1.3f else 0.6f, if (g == 3) 28f else 20f, 3.2f)
                    slowMo(if (g == 3) 0.22f else 0.5f, if (g == 3) 0.07f else 0.02f, 7f); fringe = max(fringe, if (g == 3) 0.13f else 0.06f); bump(if (g == 3) 0.45f else 0.2f); punch = max(punch, 0.03f * (g - 1))
                }
                // the piece that comes away with you
                val st = e.star
                if (st != null) {
                    val ux = (e.x - st.x); val uy = (e.y - st.y); val d = hypot(ux, uy) + 0.01f
                    for (i in 0 until 40 + 75 * g) {
                        val k = 0.3f + 0.9f * rnd.nextFloat(); val o = 1.5f + 6f * rnd.nextFloat()
                        particles.add(st.x + ux / d * st.r + gauss() * 0.5f, st.y + uy / d * st.r + gauss() * 0.5f, e.vx * k + ux / d * o + gauss() * 3f, e.vy * k + uy / d * o + gauss() * 3f,
                            0.35f + 0.6f * rnd.nextFloat(), 0.04f + 0.06f * rnd.nextFloat(), st.color.r + 0.25f * g, st.color.g + 0.25f * g, st.color.b + 0.25f * g, 1.3f, dr = 2f)
                    }
                }
            }
            Ev.WARN -> { if (e.value > 2.5f) { pulse = max(pulse, 0.6f); fringe = max(fringe, 0.04f) } }
            Ev.EVOLVE -> {
                holeKick = 1.3f
                shock(e.x, e.y, 3.6f, 38f, 1.5f); slowMo(0.10f, 0.30f, 2.4f); bump(0.9f); fringe = 0.18f
                flash = 0.20f; flashColor = Rgb(0.55f, 0.65f, 1f)
                for (i in 0 until 260) {      // everything near falls in
                    val a = rnd.nextFloat() * 6.2831855f; val d = 5f + 9f * rnd.nextFloat()
                    particles.add(e.x + cos(a) * d, e.y + sin(a) * d, -sin(a) * 16f + s.vx, cos(a) * 16f + s.vy, 1.1f, 0.05f + 0.08f * rnd.nextFloat(), s.cr + 0.2f, s.cg + 0.2f, s.cb + 0.2f, 1.5f, mv = Particles.FALL, st = 0.03f)
                }
            }
            Ev.DEVOLVE -> { shock(e.x, e.y, 1.0f, 20f, 3f); bump(0.3f) }
            Ev.GIANT_WAKES -> { pulse = 1.5f; bump(0.35f); flash = 0.12f; flashColor = s.galaxy.giant }
            Ev.GIANT_LAYER -> {
                val g = e.star!!
                explode(e.x, e.y, 2.6f, g.color, e.vx, e.vy, 1.6f, s.spin)
                // the whole shell goes at once
                for (i in 0 until 420) {
                    val a = i * 6.2831855f / 420f; val o = 6f + 13f * rnd.nextFloat(); val r = g.r + 0.6f + 0.42f * e.value
                    particles.add(g.x + cos(a) * r, g.y + sin(a) * r, cos(a) * o - sin(a) * 5f * s.spin, sin(a) * o + cos(a) * 5f * s.spin, 0.5f + 1.1f * rnd.nextFloat(), 0.05f + 0.10f * rnd.nextFloat(),
                        g.color.r + 0.25f, g.color.g + 0.2f, g.color.b + 0.2f, 1.2f + rnd.nextFloat(), dr = 1.6f, st = 0.05f)
                }
                particles.add(g.x, g.y, 0f, 0f, 0.8f, g.r + 1.2f, g.color.r + 0.2f, g.color.g + 0.15f, g.color.b + 0.15f, 1.8f, Particles.RING, Particles.STILL, gr = 24f, sd = rnd.nextFloat())
                shock(g.x, g.y, 2.8f, 38f, 1.5f); bump(1.1f); slowMo(0.16f, 0.13f, 4f); fringe = max(fringe, 0.18f); pulse = 1.2f; punch = max(punch, 0.06f)
                flash = max(flash, 0.16f); flashColor = g.color.mix(Rgb(1f, 1f, 1f), 0.5f)
            }
            Ev.BEAM -> {
                explode(e.x, e.y, 1.0f, Rgb(0.6f, 0.8f, 1.3f), e.vx, e.vy, 0.8f, s.spin)
                shock(e.x, e.y, 1.2f, 24f, 3f); bump(0.8f); slowMo(0.25f, 0.07f, 6f); fringe = max(fringe, 0.20f); danger = 0.5f; flash = max(flash, 0.14f); flashColor = Rgb(1f, 0.16f, 0.10f)
            }
            Ev.TWINS -> { shock(e.x, e.y, 2.0f, 32f, 2f); bump(0.5f); pulse = 1.2f }
            Ev.SAVED -> {
                explode(e.x, e.y, 2.4f, Rgb(0.7f, 1f, 1.2f), e.vx, e.vy, 2f, s.spin)
                shock(e.x, e.y, 3.4f, 34f, 1.6f); bump(1.1f); slowMo(0.10f, 0.25f, 3f); fringe = 0.2f; flash = 0.28f; flashColor = Rgb(0.6f, 0.9f, 1f)
            }
            Ev.OFFER -> {}
            Ev.POWER -> {
                shock(s.x, s.y, 2.4f, 30f, 2f); bump(0.5f); pulse = 1.2f; flash = 0.12f; flashColor = Rgb(0.7f, 0.85f, 1f)
                for (i in 0 until 240) {
                    val a = rnd.nextFloat() * 6.2831855f; val d = 4f + 8f * rnd.nextFloat()
                    particles.add(s.x + cos(a) * d, s.y + sin(a) * d, -sin(a) * 14f + s.vx, cos(a) * 14f + s.vy, 0.9f, 0.05f + 0.07f * rnd.nextFloat(), 0.7f, 0.95f, 1.2f, 1.4f, mv = Particles.FALL, st = 0.03f)
                }
            }
            Ev.WARP -> { sky = 0f }
            Ev.DEATH -> {
                val starved = e.value == 1f
                explode(e.x, e.y, if (starved) 1.4f else 2.6f, Rgb(s.cr, s.cg, s.cb), e.vx, e.vy, if (starved) 1f else 2.2f, s.spin)
                shock(e.x, e.y, if (starved) 1.4f else 3.4f, 30f, 1.4f)
                bump(if (starved) 0.3f else 1.4f); slowMo(0.14f, 0.35f, 1.3f); fringe = 0.2f
                if (!starved) { flash = 0.30f; flashColor = Rgb(1f, 0.75f, 0.6f) }
            }
            Ev.COMET -> {
                explode(e.x, e.y, 1.3f, Rgb(0.6f, 1.0f, 1.3f), e.vx, e.vy, 1.2f, s.spin)
                shock(e.x, e.y, 1.6f, 26f, 2.6f); bump(0.8f); slowMo(0.25f, 0.07f, 5f); fringe = max(fringe, 0.20f); danger = 0.5f; flash = max(flash, 0.14f); flashColor = Rgb(1f, 0.16f, 0.10f)
            }
            Ev.NERVE -> { shock(e.x, e.y, 0.5f, 22f, 3.5f); bump(0.15f); fringe = max(fringe, 0.05f) }
            Ev.SHELL -> { explode(e.x, e.y, 1.6f, Rgb(0.7f, 0.95f, 1.2f), e.vx, e.vy, 1.4f, s.spin); shock(e.x, e.y, 2.2f, 30f, 2.2f); flash = 0.14f; flashColor = Rgb(0.7f, 0.9f, 1f) }
            Ev.REGROW -> { val g = e.star!!; for (i in 0 until 160) { val a = i * 6.2831855f / 160f; val d = g.r + 6f + 3f * rnd.nextFloat(); particles.add(g.x + cos(a) * d, g.y + sin(a) * d, -cos(a) * 9f, -sin(a) * 9f, 0.6f, 0.06f + 0.05f * rnd.nextFloat(), g.color.r + 0.2f, g.color.g + 0.2f, g.color.b + 0.2f, 1.2f, dr = 0.4f) } }
            Ev.HURL -> { val g = e.star!!; explode(e.x, e.y, 0.9f, Rgb(0.6f, 1.0f, 1.3f), g.vx, g.vy, 0.6f, s.spin) }
            Ev.FADED -> { for (i in 0 until 60) { val a = rnd.nextFloat() * 6.2831855f; particles.add(e.x + cos(a) * 1.6f, e.y + sin(a) * 1.6f, cos(a) * 3f, sin(a) * 3f, 0.5f + 0.5f * rnd.nextFloat(), 0.05f, 1f, 0.8f, 1.1f, 0.7f, dr = 1.5f) } }
            Ev.ECHO -> { val o = e.star!!; explode(o.x, o.y, 1.4f, Rgb(0.8f, 1f, 1.2f), 0f, 0f, 1f, s.spin); shock(o.x, o.y, 0.9f, 24f, 3f) }
            Ev.ROUTE -> { sky = 0f; shock(s.x, s.y, 2.4f, 34f, 1.8f); if (e.value > 0.5f) { bump(0.6f); flash = 0.12f; flashColor = Rgb(1f, 0.4f, 0.25f) } }
            Ev.DANGER -> { pulse = 1.3f; bump(0.45f); shock(s.x, s.y, 2.6f, 40f, 1.6f); fringe = max(fringe, 0.14f); flash = max(flash, 0.14f); flashColor = Rgb(1f, 0.30f, 0.12f)
                particles.add(s.x, s.y, 0f, 0f, 0.9f, 1.5f, 1f, 0.30f, 0.10f, 1.6f, Particles.RING, Particles.STILL, gr = 34f, sd = rnd.nextFloat()) }
            Ev.HUNTER -> { pulse = max(pulse, 0.7f) }
            Ev.HUNTER_AIMS -> { pulse = max(pulse, 0.4f) }
            Ev.HUNTER_LOCKS -> { particles.add(e.x, e.y, 0f, 0f, 0.30f, 3.2f, 1f, 0.35f, 0.15f, 1.5f, Particles.RING, Particles.STILL, gr = -7f, sd = rnd.nextFloat()) }
            Ev.HUNTER_LUNGES -> { shock(e.x, e.y, 0.9f, 26f, 3f)
                for (i in 0 until 70) { val k = rnd.nextFloat(); particles.add(e.x + gauss() * 0.6f, e.y + gauss() * 0.6f, -e.vx * 0.25f * k + gauss() * 4f, -e.vy * 0.25f * k + gauss() * 4f, 0.4f + 0.5f * rnd.nextFloat(), 0.06f + 0.05f * rnd.nextFloat(), 1f, 0.22f, 0.08f, 1.2f, dr = 2f) } }
            Ev.HUNTER_HURT -> { explode(e.x, e.y, 1.9f, Rgb(1f, 0.45f, 0.20f), e.vx, e.vy, 1.7f, s.spin); shock(e.x, e.y, 2.4f, 32f, 2.1f); bump(0.80f); slowMo(0.10f, 0.11f, 5f); fringe = max(fringe, 0.13f); flash = max(flash, 0.12f); flashColor = Rgb(1f, 0.75f, 0.5f)
                particles.add(e.x, e.y, 0f, 0f, 0.42f, 1.2f, 1f, 0.80f, 0.45f, 1.9f, Particles.RING, Particles.STILL, gr = 24f, sd = rnd.nextFloat())
                for (i in 0 until 90) { val a = rnd.nextFloat() * 6.2831855f; val v = 9f + 20f * rnd.nextFloat(); particles.add(e.x, e.y, cos(a) * v, sin(a) * v, 0.35f + 0.35f * rnd.nextFloat(), 0.06f + 0.06f * rnd.nextFloat(), 1f, 0.70f, 0.35f, 1.8f, dr = 2.6f) } }
            Ev.CLANG -> { shock(e.x, e.y, 0.6f, 20f, 3.6f); bump(0.22f)          // cold sparks off its hide, back at you
                particles.add(e.x, e.y, 0f, 0f, 0.30f, 0.7f, 0.65f, 0.72f, 1f, 1.5f, Particles.RING, Particles.STILL, gr = 11f, sd = rnd.nextFloat())
                for (i in 0 until 46) { val k = gauss() * 0.9f; val v = 7f + 15f * rnd.nextFloat(); particles.add(e.x, e.y, (-e.vx * cos(k) + e.vy * sin(k)) * v, (-e.vy * cos(k) - e.vx * sin(k)) * v, 0.25f + 0.3f * rnd.nextFloat(), 0.05f + 0.04f * rnd.nextFloat(), 0.70f, 0.78f, 1f, 1.7f, dr = 3f) } }
            Ev.SCORCH -> { explode(e.x, e.y, 1.5f, Rgb(1f, 0.45f, 0.18f), e.vx, e.vy, 1.2f, s.spin); bump(1.0f); slowMo(0.12f, 0.10f, 5f); fringe = 0.22f; flash = 0.16f; flashColor = Rgb(1f, 0.16f, 0.10f); danger = 0.5f }
            Ev.GRAZE -> if (e.value > 1.5f) particles.add(e.star!!.x, e.star.y, 0f, 0f, 0.45f, e.star.r, 0.55f, 0.70f, 1f, 0.7f, Particles.RING, Particles.STILL, gr = 3f, sd = rnd.nextFloat())
                else for (i in 0 until (if (e.value > 0.5f) 60 else 26)) { val side = if (rnd.nextBoolean()) 1f else -1f; val v = side * (6f + 12f * rnd.nextFloat()); val c = e.star!!.color; particles.add(e.x, e.y, -e.vy * v + e.vx * 3f + gauss() * 2f, e.vx * v + e.vy * 3f + gauss() * 2f, 0.3f + 0.35f * rnd.nextFloat(), 0.05f + 0.04f * rnd.nextFloat(), c.r * 0.5f + 0.5f, c.g * 0.5f + 0.5f, c.b * 0.5f + 0.5f, 1.5f, dr = 2.5f) }
            Ev.HUNTER_DOWN -> {
                explode(e.x, e.y, 2.6f, Rgb(1f, 0.30f, 0.12f), e.vx, e.vy, 2.2f, s.spin); shock(e.x, e.y, 3.2f, 36f, 1.7f); bump(0.95f); slowMo(0.12f, 0.20f, 3f); fringe = max(fringe, 0.16f); flash = 0.20f; flashColor = Rgb(1f, 0.45f, 0.25f)
                for (i in 0 until 220) { val a = rnd.nextFloat() * 6.2831855f; val d = 1f + 3f * rnd.nextFloat(); particles.add(e.x + cos(a) * d, e.y + sin(a) * d, -sin(a) * 10f, cos(a) * 10f, 1.2f, 0.05f + 0.07f * rnd.nextFloat(), 1f, 0.45f, 0.20f, 1.5f, mv = Particles.FALL, st = 0.03f) }
            }
            Ev.BITE -> { explode(e.x, e.y, 1.8f, Rgb(1f, 0.20f, 0.08f), e.vx * 0.3f, e.vy * 0.3f, 1.5f, s.spin); shock(e.x, e.y, 2.4f, 30f, 2.2f); bump(1.1f); slowMo(0.12f, 0.12f, 4f); fringe = 0.24f; flash = 0.18f; flashColor = Rgb(1f, 0.10f, 0.05f); danger = 0.6f }
            Ev.DODGE -> { slowMo(0.45f, 0.05f, 6f); bump(0.2f); fringe = max(fringe, 0.07f) }
            Ev.NOVA -> { explode(e.x, e.y, e.star!!.r0, Rgb(1f, 0.45f, 0.18f), 0f, 0f, 1.3f, 0f); shock(e.x, e.y, 2.0f, 34f, 2.2f); bump(0.45f); fringe = max(fringe, 0.08f)
                particles.add(e.x, e.y, 0f, 0f, 0.5f, e.value * 0.5f, 1f, 0.40f, 0.15f, 1.9f, Particles.RING, Particles.STILL, gr = e.value * 1.4f, sd = rnd.nextFloat()) }
            Ev.WONDER -> { pulse = 1.2f; bump(0.25f); flash = 0.12f; flashColor = when (e.value.toInt()) { 1 -> Rgb(1f, 0.8f, 0.3f); 2 -> Rgb(0f, 0f, 0f); 3 -> Rgb(0.3f, 0.7f, 1f); else -> Rgb(0.8f, 0.8f, 1f) } }
            Ev.WONDER_ENDS -> {}
            Ev.SPARK -> { for (i in 0 until 9) particles.add(e.x, e.y, s.vx * 0.5f + gauss() * 5f, s.vy * 0.5f + gauss() * 5f, 0.35f + 0.3f * rnd.nextFloat(), 0.06f, e.star!!.color.r, e.star.color.g, e.star.color.b, 1.4f, dr = 2.4f); pulse = max(pulse, 0.25f) }
            Ev.GOLD -> { shock(e.x, e.y, 3.4f, 36f, 1.6f); bump(0.8f); slowMo(0.12f, 0.25f, 3f); flash = 0.30f; flashColor = Rgb(1f, 0.78f, 0.30f)
                for (i in 0 until 300) { val a = rnd.nextFloat() * 6.2831855f; val v = 6f + 16f * rnd.nextFloat(); particles.add(e.x, e.y, cos(a) * v, sin(a) * v, 0.9f + rnd.nextFloat(), 0.05f + 0.06f * rnd.nextFloat(), 1.2f, 0.80f, 0.25f, 1.7f, mv = if (i % 2 == 0) Particles.FALL else Particles.DRIFT, dr = 1.6f) } }
            Ev.JUMP -> { sky = 0f; camX = s.x; camY = s.y; shock(s.x, s.y, 5f, 46f, 1.2f); bump(1.0f); slowMo(0.25f, 0.20f, 3f); flash = 0.45f; flashColor = Rgb(0.45f, 0.75f, 1f); fringe = 0.3f }
            Ev.FINISH -> { shock(s.x, s.y, 5f, 40f, 0.9f); flash = 0.5f; flashColor = Rgb(1f, 0.95f, 0.85f); bump(1.2f); fringe = 0.25f; pulse = 1.5f }
            Ev.SERPENT -> { pulse = max(pulse, 0.8f); for (i in 0 until 150) { val a = rnd.nextFloat() * 6.2831855f; val d = 3f + 3f * rnd.nextFloat(); particles.add(e.x + cos(a) * d, e.y + sin(a) * d, -cos(a) * 7f - sin(a) * 9f, -sin(a) * 7f + cos(a) * 9f, 0.6f + 0.4f * rnd.nextFloat(), 0.06f + 0.06f * rnd.nextFloat(), 0.15f, 1f, 0.5f, 1.4f, dr = 1.2f) } }
            Ev.SERPENT_NEAR -> { pulse = max(pulse, 0.7f); fringe = max(fringe, 0.05f); particles.add(e.x, e.y, 0f, 0f, 0.35f, 4.2f, 1f, 0.35f, 0.15f, 1.6f, Particles.RING, Particles.STILL, gr = -9f, sd = rnd.nextFloat()) }
            Ev.SERPENT_BACK -> { shock(e.x, e.y, 0.7f, 22f, 3.2f); for (i in 0 until 40) { val a = rnd.nextFloat() * 6.2831855f; val v = 4f + 9f * rnd.nextFloat(); particles.add(e.x, e.y, cos(a) * v, sin(a) * v, 0.3f + 0.3f * rnd.nextFloat(), 0.06f, 0.3f, 1f, 0.6f, 1.3f, dr = 2.4f) } }
            Ev.SERPENT_CUT -> { explode(e.x, e.y, 1.7f, Rgb(1f, 0.80f, 0.35f), e.vx * 0.5f, e.vy * 0.5f, 1.6f, s.spin); shock(e.x, e.y, 2.0f, 30f, 2.3f); bump(0.65f); slowMo(0.14f, 0.09f, 5f); fringe = max(fringe, 0.10f); flash = max(flash, 0.10f); flashColor = Rgb(1f, 0.85f, 0.5f)
                particles.add(e.x, e.y, 0f, 0f, 0.42f, 1.2f, 1f, 0.80f, 0.45f, 1.9f, Particles.RING, Particles.STILL, gr = 22f, sd = rnd.nextFloat())
                for (i in 0 until 60 + 60 * e.value.toInt()) { val a = rnd.nextFloat() * 6.2831855f; val v = 3f + 12f * rnd.nextFloat(); particles.add(e.x, e.y, cos(a) * v, sin(a) * v, 0.8f + 0.5f * rnd.nextFloat(), 0.06f + 0.07f * rnd.nextFloat(), 0.2f, 1f, 0.55f, 1.5f, mv = if (i % 3 == 0) Particles.DRIFT else Particles.FALL, st = 0.03f, dr = 1.8f) } }
            Ev.SERPENT_DOWN -> { explode(e.x, e.y, 2.5f, Rgb(0.2f, 1f, 0.55f), e.vx * 0.3f, e.vy * 0.3f, 2.1f, s.spin); shock(e.x, e.y, 3.2f, 36f, 1.7f); bump(0.95f); slowMo(0.12f, 0.20f, 3f); fringe = max(fringe, 0.16f); flash = 0.18f; flashColor = Rgb(0.6f, 1f, 0.7f) }
            Ev.SERPENT_LOST -> { for (i in 0 until 60) { val a = rnd.nextFloat() * 6.2831855f; particles.add(e.x + cos(a), e.y + sin(a), cos(a) * 3f, sin(a) * 3f, 0.6f + 0.5f * rnd.nextFloat(), 0.05f, 0.25f, 0.9f, 0.55f, 0.8f, dr = 1.5f) } }
            Ev.WIND -> { pulse = 1f; for (i in 0 until 160) { val a = rnd.nextFloat() * 6.2831855f; val d = 6f + 5f * rnd.nextFloat(); particles.add(e.x + cos(a) * d, e.y + sin(a) * d, -cos(a) * 9f, -sin(a) * 9f, 0.7f + 0.3f * rnd.nextFloat(), 0.05f + 0.06f * rnd.nextFloat(), 0.35f, 1f, 0.65f, 1.5f, dr = 0.6f) } }
            Ev.WIND_STAR -> { shock(e.x, e.y, 1.1f, 26f, 2.4f); for (i in 0 until 130) { val a = rnd.nextFloat() * 6.2831855f; val v = 4f + 11f * rnd.nextFloat(); particles.add(e.x, e.y, cos(a) * v, sin(a) * v, 0.8f + 0.6f * rnd.nextFloat(), 0.06f + 0.06f * rnd.nextFloat(), 0.35f, 1f, 0.65f, 1.6f, mv = Particles.FALL, dr = 1.6f) } }
            Ev.WAYS, Ev.AHEAD, Ev.CHAIN_LOST, Ev.CLUNG, Ev.CALM_OVER -> {}
        }
    }
}
