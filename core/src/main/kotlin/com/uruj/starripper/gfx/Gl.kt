package com.uruj.starripper.gfx

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.GL30
import com.badlogic.gdx.graphics.Mesh
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.TextureData
import com.badlogic.gdx.graphics.VertexAttribute
import com.badlogic.gdx.graphics.VertexAttributes.Usage
import com.badlogic.gdx.graphics.glutils.FrameBuffer
import com.badlogic.gdx.graphics.glutils.GLFrameBuffer
import com.badlogic.gdx.graphics.glutils.ShaderProgram
import com.badlogic.gdx.utils.Disposable

object Gl {
    /** Best colour format this GPU can draw into: small float, big float, or plain bytes. */
    var hdrFormat = 0
        private set

    private fun head(): String =
        if (Gdx.graphics.glVersion.type == com.badlogic.gdx.graphics.glutils.GLVersion.Type.GLES)
            "#version 300 es\nprecision highp float;\nprecision highp int;\nprecision highp sampler2D;\n"
        else "#version 330 core\n"

    fun shader(vert: String, frag: String): ShaderProgram {
        // Drivers may drop an input they find unused. By default libGDX then throws when we set it, so a harmless difference becomes a crash.
        ShaderProgram.pedantic = false
        val h = head() + "#define NOISE ${Noise.N}.0\n"
        val p = ShaderProgram(h + Gdx.files.internal("shaders/$vert.vert").readString(), h + Gdx.files.internal("shaders/$frag.frag").readString())
        if (!p.isCompiled) throw IllegalStateException("shader $vert/$frag: ${p.log}")
        return p
    }

    fun target(w: Int, h: Int): FrameBuffer {
        val formats = if (hdrFormat != 0) intArrayOf(hdrFormat) else intArrayOf(GL30.GL_R11F_G11F_B10F, GL30.GL_RGBA16F, GL30.GL_RGBA8)
        var last: Throwable? = null
        for (f in formats) {
            try {
                val b = GLFrameBuffer.FrameBufferBuilder(w.coerceAtLeast(2), h.coerceAtLeast(2))
                when (f) {
                    GL30.GL_R11F_G11F_B10F -> b.addColorTextureAttachment(f, GL20.GL_RGB, GL20.GL_FLOAT)
                    GL30.GL_RGBA16F -> b.addColorTextureAttachment(f, GL20.GL_RGBA, GL30.GL_HALF_FLOAT)
                    else -> b.addColorTextureAttachment(f, GL20.GL_RGBA, GL20.GL_UNSIGNED_BYTE)
                }
                val fb = b.build()
                fb.colorBufferTexture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
                fb.colorBufferTexture.setWrap(Texture.TextureWrap.ClampToEdge, Texture.TextureWrap.ClampToEdge)
                hdrFormat = f
                return ours(fb)
            } catch (e: Throwable) { last = e }
        }
        throw IllegalStateException("no usable render target", last)
    }

    /** A plain target in bytes, for pictures that are shown or saved. */
    fun plain(w: Int, h: Int) = ours(FrameBuffer(Pixmap.Format.RGBA8888, w, h, false))
    /**
     * When Android hands out new graphics, libGDX makes every target again by itself. Each new one joins the end of the list it is working through,
     * so it never finishes and the screen stays black. The game makes its own targets again, so they leave that list as soon as they exist.
     */
    private fun ours(b: FrameBuffer): FrameBuffer { GLFrameBuffer.clearAllFrameBuffers(Gdx.app); return b }

    fun attr(n: Int, name: String) = VertexAttribute(Usage.Generic, n, name)

    fun additive() { Gdx.gl.glEnable(GL20.GL_BLEND); Gdx.gl.glBlendFunc(GL20.GL_ONE, GL20.GL_ONE) }
    /** Colour already multiplied by alpha: alpha 0 adds light, alpha 1 covers. */
    fun premultiplied() { Gdx.gl.glEnable(GL20.GL_BLEND); Gdx.gl.glBlendFunc(GL20.GL_ONE, GL20.GL_ONE_MINUS_SRC_ALPHA) }
    /** Start of a pass that paints every pixel. Saying so saves a phone from loading the old picture first. */
    fun fresh() { Gdx.gl.glClearColor(0f, 0f, 0f, 1f); Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT) }
    fun opaque() { Gdx.gl.glDisable(GL20.GL_BLEND) }
}

/**
 * Knows when the phone has handed out new graphics. The number Android gives them can be the same as before, so that proves nothing.
 * But libGDX then loads every picture again, and this one counts how often it was asked.
 */
class Witness : Disposable {
    @Volatile var births = 0; private set
    private val seen = Texture(object : TextureData {
        override fun getType() = TextureData.TextureDataType.Custom
        override fun isPrepared() = true
        override fun prepare() {}
        override fun consumePixmap(): Pixmap? = null
        override fun disposePixmap() = false
        override fun consumeCustomData(target: Int) { births++ }
        override fun getWidth() = 1
        override fun getHeight() = 1
        override fun getFormat() = Pixmap.Format.RGBA8888
        override fun useMipMaps() = false
        override fun isManaged() = true
    })
    override fun dispose() = seen.dispose()
}

/** One triangle that covers the screen. */
class FullScreen : Disposable {
    private val mesh = Mesh(true, 3, 0, VertexAttribute(Usage.Position, 2, "a_position")).apply {
        setVertices(floatArrayOf(-1f, -1f, 3f, -1f, -1f, 3f))
    }
    fun draw(s: ShaderProgram) = mesh.render(s, GL20.GL_TRIANGLES)
    override fun dispose() = mesh.dispose()
}

/** Glow: shrink the picture step by step, then add the steps back up. Wide, soft, and cheap. */
class Bloom(private val full: FullScreen) : Disposable {
    private val down = Gl.shader("full", "down")
    private val up = Gl.shader("full", "up")
    private var levels: Array<FrameBuffer> = emptyArray()
    val result: Texture get() = levels[0].colorBufferTexture

    fun resize(w: Int, h: Int, count: Int = 6) {
        levels.forEach { it.dispose() }
        levels = Array(count) { Gl.target(w shr (it + 1), h shr (it + 1)) }
    }

    fun run(src: Texture) {
        Gl.opaque()
        var from = src
        down.bind(); down.setUniformi("u_tex", 0)
        for (i in levels.indices) {
            val t = levels[i]
            t.begin(); Gl.fresh()
            from.bind(0)
            down.setUniformf("u_px", 1f / from.width, 1f / from.height)
            down.setUniformf("u_first", if (i == 0) 1f else 0f)
            full.draw(down)
            t.end()
            from = t.colorBufferTexture
        }
        Gl.additive()
        up.bind(); up.setUniformi("u_tex", 0)
        for (i in levels.size - 2 downTo 0) {
            val s = levels[i + 1].colorBufferTexture
            levels[i].begin()
            s.bind(0)
            up.setUniformf("u_px", 1f / s.width, 1f / s.height)
            up.setUniformf("u_gain", 0.92f)
            full.draw(up)
            levels[i].end()
        }
        Gl.opaque()
    }

    override fun dispose() { levels.forEach { it.dispose() }; levels = emptyArray(); down.dispose(); up.dispose() }
}

/** Textures of tileable noise, made once at start so there is nothing to download or ship. */
object Noise {
    const val N = 512

    /** The finished picture, kept outside the game's own memory: after a screen lock it may be needed again, and working it out takes time and many times its size. */
    private var kept: java.nio.ByteBuffer? = null

    fun fields(): Texture {
        val p = Pixmap(N, N, Pixmap.Format.RGBA8888); val buf = p.pixels
        val had = kept ?: java.nio.ByteBuffer.allocateDirect(N * N * 4).also { work(it); kept = it }
        (had as java.nio.Buffer).position(0); buf.put(had)
        (buf as java.nio.Buffer).position(0)      // plain Buffer: older Androids lack the newer return type
        val t = Texture(p, true)
        t.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear)
        t.setWrap(Texture.TextureWrap.Repeat, Texture.TextureWrap.Repeat)
        p.dispose()
        return t
    }

    private fun work(to: java.nio.ByteBuffer) {
        // four pictures at once, or a slow phone would wait for them
        val all = arrayOfNulls<FloatArray>(4); val jobs = arrayOf({ fbm(4, 7, 11, false) }, { fbm(5, 6, 57, true) }, { fbm(4, 7, 93, false) }, { fbm(9, 5, 171, true) }); var fault: Throwable? = null
        jobs.mapIndexed { i, j -> Thread { try { all[i] = j() } catch (e: Throwable) { fault = e } }.apply { start() } }.forEach { it.join() }
        fault?.let { throw it }          // here somebody can try again; in its own thread it would close the game
        val r = all[0]!!; val g = all[1]!!; val b = all[2]!!; val a = all[3]!!
        for (i in 0 until N * N) { to.put(byte(r[i])); to.put(byte(g[i])); to.put(byte(b[i])); to.put(byte(a[i])) }
    }

    fun white(): Texture {
        val n = 64
        val rnd = java.util.Random(4242)
        val p = Pixmap(n, n, Pixmap.Format.RGBA8888)
        val bytes = ByteArray(n * n * 4); rnd.nextBytes(bytes)
        val buf = p.pixels; buf.put(bytes); (buf as java.nio.Buffer).position(0)
        val t = Texture(p)
        t.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest)
        t.setWrap(Texture.TextureWrap.Repeat, Texture.TextureWrap.Repeat)
        p.dispose()
        return t
    }

    private fun byte(v: Float) = (v.coerceIn(0f, 1f) * 255f).toInt().toByte()

    private fun fbm(base: Int, octaves: Int, seed: Int, ridged: Boolean): FloatArray {
        val out = FloatArray(N * N)
        var amp = 1f; var f = base
        for (o in 0 until octaves) {
            val rnd = java.util.Random((seed * 31 + o).toLong())
            val gx = FloatArray(f * f); val gy = FloatArray(f * f)
            for (i in gx.indices) { val a = rnd.nextFloat() * 6.2831855f; gx[i] = kotlin.math.cos(a); gy[i] = kotlin.math.sin(a) }
            for (y in 0 until N) for (x in 0 until N) {
                val u = x * f.toFloat() / N; val v = y * f.toFloat() / N
                val x0 = u.toInt(); val y0 = v.toInt(); val fx = u - x0; val fy = v - y0
                val x1 = (x0 + 1) % f; val y1 = (y0 + 1) % f
                fun d(ix: Int, iy: Int, dx: Float, dy: Float) = gx[iy * f + ix] * dx + gy[iy * f + ix] * dy
                val sx = fx * fx * fx * (fx * (fx * 6 - 15) + 10); val sy = fy * fy * fy * (fy * (fy * 6 - 15) + 10)
                val a = d(x0, y0, fx, fy); val b = d(x1, y0, fx - 1, fy)
                val c = d(x0, y1, fx, fy - 1); val e = d(x1, y1, fx - 1, fy - 1)
                var n = (a + (b - a) * sx) + ((c + (e - c) * sx) - (a + (b - a) * sx)) * sy
                if (ridged) { n = 1f - kotlin.math.abs(n) * 2f; n *= n }
                out[y * N + x] += n * amp
            }
            amp *= 0.52f; f *= 2
        }
        val lo = out.min(); val hi = out.max()
        for (i in out.indices) out[i] = (out[i] - lo) / (hi - lo)
        return out
    }
}
