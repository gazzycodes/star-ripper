package com.uruj.starripper.audio

import com.badlogic.gdx.Gdx
import com.uruj.starripper.PcmOut
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

/**
 * One mixer thread. Four music layers run in lockstep and fade in as you grow, effects are played in the key of the music,
 * and the ripping sound is made live so it follows your hand exactly. Slow motion muffles the whole world.
 */
class AudioEngine(private val out: PcmOut) {
    private class Clip(val rate: Int, val channels: Int, val left: ShortArray, val right: ShortArray) { val frames get() = left.size }
    private class Voice { var clip: Clip? = null; var pos = 0.0; var step = 1.0; var gl = 0f; var gr = 0f }

    private val clips = java.util.concurrent.ConcurrentHashMap<String, Clip>()
    private val voices = Array(20) { Voice() }
    private val queue = java.util.concurrent.ConcurrentLinkedQueue<Array<Any>>()
    private var thread: Thread? = null
    @Volatile private var alive = false
    @Volatile private var asleep = false
    private val lock = Object()

    @Volatile var musicOn = true
    @Volatile var soundOn = true
    /** 0 to 1 for each layer. */
    @Volatile var pulse = 0f; @Volatile var drums = 0f; @Volatile var sky = 0f; @Volatile var pad = 1f
    @Volatile var rip = 0f; @Volatile var spin = 0f; @Volatile var wind = 0f; @Volatile var rumble = 0f
    /** 1 is normal; lower closes a filter over everything. */
    @Volatile var speed = 1f
    @Volatile var key = 0

    fun start() {
        if (alive) return
        alive = true
        thread = Thread({ loadAll(); run() }, "starripper-audio").apply { isDaemon = true; priority = Thread.MAX_PRIORITY; start() }
    }

    fun sleep() { asleep = true }
    fun wake() { synchronized(lock) { asleep = false; lock.notifyAll() } }
    fun close() { alive = false; wake(); thread?.join(600); out.close() }

    /** [semis] shifts the pitch in semitones, [pan] -1 to 1. */
    fun play(name: String, gain: Float = 1f, semis: Float = 0f, pan: Float = 0f) { if (soundOn && !asleep) queue.add(arrayOf(name, gain, semis, pan)) }

    private val scale = intArrayOf(0, 3, 5, 7, 10)
    /** The bell for the nth rip in a chain: climbs the scale the music is in. */
    fun bell(chain: Int, gain: Float, pan: Float) {
        val n = (chain - 1).coerceIn(0, 14)
        play("bell", gain, (scale[n % 5] + 12 * (n / 5) - 12 + key).toFloat(), pan)
    }

    private fun loadAll() {
        for (n in listOf("tap", "latch", "fling", "bell", "boom", "hit", "skim", "pad", "death", "crumble", "evolve", "wake", "giant", "warp", "count", "tick", "now", "perfect", "layer", "zap", "power", "howl", "aim", "snap", "rise", "wonder", "clang", "smack", "slither", "hiss", "slice", "pulse", "drums", "sky")) {
            try { clips[n] = read(n) } catch (e: Throwable) { Gdx.app.error("StarRipper", "sound $n: $e") }
            if (!alive) return
        }
    }

    private fun read(n: String): Clip {
        val b = java.nio.ByteBuffer.wrap(Gdx.files.internal("audio/$n.sra").readBytes()).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        b.int; val ch = b.int; val rate = b.int; val frames = b.int
        val c = Array(ch) { decode(b, frames) }
        return Clip(rate, ch, c[0], c[ch - 1])
    }

    private fun decode(b: java.nio.ByteBuffer, frames: Int): ShortArray {
        val o = ShortArray(frames); var p = 0; var ix = 0; var i = 0
        while (i < frames) {
            val by = b.get().toInt()
            for (k in 0..1) {
                if (i >= frames) break
                val c = (by shr (4 * k)) and 15
                val st = STEP[ix]
                var v = st shr 3
                if (c and 4 != 0) v += st
                if (c and 2 != 0) v += st shr 1
                if (c and 1 != 0) v += st shr 2
                p = (if (c and 8 != 0) p - v else p + v).coerceIn(-32768, 32767)
                ix = (ix + IDX[c and 7]).coerceIn(0, 88)
                o[i++] = p.toShort()
            }
        }
        return o
    }

    private fun run() {
        val n = 384; val rate = out.rate.toFloat()
        val buf = ShortArray(n * 2)
        val names = arrayOf("pad", "pulse", "drums", "sky"); val gains = FloatArray(4)
        var song = 0.0; var shift = 0f
        var fl = 0f; var fr = 0f; var fl2 = 0f; var fr2 = 0f; var cut = 1f; var master = 0f
        var ripG = 0f; var windG = 0f; var rumG = 0f; var spinS = 0f
        var bp1 = 0f; var bp2 = 0f; var lw = 0f; var ph = 0.0; var ph2 = 0.0; var ph3 = 0.0; var seed = 12345
        while (alive) {
            if (asleep) {
                out.pause()
                synchronized(lock) { while (asleep && alive) lock.wait() }
                if (!alive) break
                out.resume(); master = 0f
            }
            while (true) {
                val q = queue.poll() ?: break
                val c = clips[q[0] as String] ?: continue
                var v = voices[0]; var far = -1.0
                for (o in voices) { if (o.clip == null) { v = o; break }; val f = o.pos / o.clip!!.frames; if (f > far) { far = f; v = o } }
                val pan = q[3] as Float; val g = q[1] as Float
                v.clip = c; v.pos = 0.0; v.step = c.rate / rate * 2.0.pow((q[2] as Float) / 12.0)
                v.gl = g * cos((pan + 1) * PI.toFloat() / 4) * 1.2f; v.gr = g * sin((pan + 1) * PI.toFloat() / 4) * 1.2f
            }
            val want = floatArrayOf(pad, pulse, drums, sky)
            val target = 0.045f + 0.955f * speed.coerceIn(0f, 1f).pow(1.6f)
            val slew = 1f - exp(-n / rate * 3f)
            for (k in 0..3) gains[k] += ((if (musicOn) want[k] else 0f) - gains[k]) * slew
            val stems = Array(4) { clips[names[it]] }
            val fast = 1f - exp(-n / rate * 28f)
            val on = if (soundOn) 1f else 0f
            ripG += (rip * on - ripG) * fast; windG += (wind * on - windG) * fast; rumG += (rumble * on - rumG) * slew; spinS += (spin - spinS) * fast
            val f0 = 340f + 2100f * ripG + 700f * spinS
            val w = (2f * sin(PI.toFloat() * min(f0, rate * 0.2f) / rate))
            // the whole band moves to the key of the galaxy, so bells and chords always agree
            shift += (key - shift) * slew * 0.5f
            val inc = 32000.0 / rate * 2.0.pow(shift / 12.0)
            for (i in 0 until n) {
                var l = 0f; var r = 0f
                val si = song.toInt(); val ff = (song - si).toFloat()
                for (k in 0..3) {
                    val c = stems[k] ?: continue
                    if (gains[k] < 0.001f) continue
                    val a = si % c.frames; val b = (a + 1) % c.frames
                    l += (c.left[a] + (c.left[b] - c.left[a]) * ff) * gains[k]
                    r += (c.right[a] + (c.right[b] - c.right[a]) * ff) * gains[k]
                }
                song += inc
                cut += (target - cut) * 0.0008f
                // two gentle poles: the world goes under water in slow motion
                fl += (l - fl) * cut; fr += (r - fr) * cut; fl2 += (fl - fl2) * cut; fr2 += (fr - fr2) * cut
                l = fl2; r = fr2
                for (v in voices) {
                    val c = v.clip ?: continue
                    val a = v.pos.toInt()
                    if (a + 1 >= c.frames) { v.clip = null; continue }
                    val s = c.left[a] + (c.left[a + 1] - c.left[a]) * (v.pos - a).toFloat()
                    l += s * v.gl; r += s * v.gr
                    v.pos += v.step * (0.55 + 0.45 * cut)
                }
                // live sounds: tearing, wind, and the low hum of the hole
                seed = seed * 1103515245 + 12345
                val nz = (seed shr 16).toShort() * 0.6f
                val h = nz - bp1 - 0.42f * bp2
                bp2 += w * h; bp1 += w * bp2
                ph += (92.0 + 60.0 * spinS + 90.0 * ripG) / rate; if (ph > 1) ph -= 1.0
                val growl = ((ph * 2 - 1) * 9000).toFloat()
                val tear = (bp2 * 0.55f + growl * 0.22f * ripG) * ripG * 0.62f
                lw += (nz - lw) * (0.02f + 0.05f * windG)
                ph2 += 41.0 / rate; if (ph2 > 1) ph2 -= 1.0
                ph3 += 0.7 / rate; if (ph3 > 1) ph3 -= 1.0
                val hum = (sin(ph2 * 2 * PI) * (0.75 + 0.25 * sin(ph3 * 2 * PI)) * 5200.0).toFloat() * rumG
                val live = tear + lw * windG * 0.9f + hum
                l += live; r += live
                if (master < 1f) master = min(1f, master + 1f / (rate * 0.4f))
                buf[i * 2] = (tanh(l * master / 27000f) * 30000f).toInt().toShort()
                buf[i * 2 + 1] = (tanh(r * master / 27000f) * 30000f).toInt().toShort()
            }
            out.write(buf, n * 2)
        }
    }

    private companion object {
        val STEP = intArrayOf(7,8,9,10,11,12,13,14,16,17,19,21,23,25,28,31,34,37,41,45,50,55,60,66,73,80,88,97,107,118,130,143,157,173,190,209,230,253,279,307,337,371,408,449,494,544,598,658,724,796,876,963,1060,1166,1282,1411,1552,1707,1878,2066,2272,2499,2749,3024,3327,3660,4026,4428,4871,5358,5894,6484,7132,7845,8630,9493,10442,11487,12635,13899,15289,16818,18500,20350,22385,24623,27086,29794,32767)
        val IDX = intArrayOf(-1, -1, -1, -1, 2, 4, 6, 8)
    }
}
