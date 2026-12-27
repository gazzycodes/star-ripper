package com.uruj.starripper.desktop

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.graphics.GL30
import com.badlogic.gdx.graphics.Mesh
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.glutils.GLFrameBuffer
import com.badlogic.gdx.graphics.glutils.ShaderProgram
import com.uruj.starripper.PcmOut
import com.uruj.starripper.Platform
import com.uruj.starripper.StarRipper

class DesktopPlatform(private val sound: Boolean, override val flightLog: Boolean = true) : Platform {
    /** Tests change it to pretend that the phone handed out new graphics. */
    var graphics = 1L
    override fun graphicsId() = graphics
    /** What libGDX does on Android the moment there are new graphics. */
    fun handOut() { val a = Gdx.app; Mesh.invalidateAllMeshes(a); Texture.invalidateAllTextures(a); ShaderProgram.invalidateAllShaderPrograms(a); GLFrameBuffer.invalidateAllFrameBuffers(a) }
    /** Runs [what] the way it runs on a phone that has no graphics at that moment: every call is swallowed and answers nothing. */
    fun dark(what: () -> Unit) {
        val gl = Gdx.gl; val g2 = Gdx.gl20; val g3 = Gdx.gl30
        val none = java.lang.reflect.Proxy.newProxyInstance(GL30::class.java.classLoader, arrayOf(GL30::class.java)) { _, m, _ -> when (m.returnType) { Int::class.java -> 0; Boolean::class.java -> false; Float::class.java -> 0f; String::class.java -> ""; else -> null } } as GL30
        Gdx.gl = none; Gdx.gl20 = none; Gdx.gl30 = none; try { what() } finally { Gdx.gl = gl; Gdx.gl20 = g2; Gdx.gl30 = g3 }
    }
    override fun openAudio(): PcmOut? {
        if (!sound) return object : PcmOut {      // no speaker, but every sound is still made, so a test finds what breaks in it
            override val rate = 48000
            override fun write(stereo: ShortArray, samples: Int) = Thread.sleep(samples / 2 * 1000L / 48000)
            override fun pause() {}
            override fun resume() {}
            override fun close() {}
        }
        val d = Gdx.audio.newAudioDevice(48000, false)
        return object : PcmOut {
            override val rate = 48000
            override fun write(stereo: ShortArray, samples: Int) = d.writeSamples(stereo, 0, samples)
            override fun pause() {}
            override fun resume() {}
            override fun close() = d.dispose()
        }
    }
    override fun buzz(millis: Int, strength: Float) {}
    override fun share(png: FileHandle, text: String) { Gdx.app.log("share", "${png.file().absolutePath} $text") }
    override val refresh get() = 60f
    override fun wantFps(fps: Int) {}
    override val versionName = "desktop"
}

/** Play on a computer: mouse button or space bar. */
fun main() { Lwjgl3Application(StarRipper(DesktopPlatform(true)), Shots.config(486, 1080).apply { disableAudio(false); useVsync(true); setForegroundFPS(120) }) }
