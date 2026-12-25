package com.uruj.starripper

import com.badlogic.gdx.files.FileHandle

/** A place to write sound. Blocks while the device is busy, which paces the mixer. */
interface PcmOut {
    val rate: Int
    fun write(stereo: ShortArray, samples: Int)
    fun pause()
    fun resume()
    fun close()
}

/** What the game needs from the device it runs on. Later features (sign-in, leaderboards, a store) belong behind this too. */
interface Platform {
    fun openAudio(): PcmOut?
    /** A tap of the vibration motor. [strength] 0 to 1. */
    fun buzz(millis: Int, strength: Float)
    fun share(png: FileHandle, text: String)
    /** Screen updates per second right now. */
    val refresh: Float
    /** While someone flies the screen must not go dark. In menus and pauses it may, as with any other app. */
    fun stayLit(on: Boolean) {}
    /** 0 asks for the fastest the screen can do. */
    fun wantFps(fps: Int)
    val versionName: String
    /** The kind of phone and its system, for the flight log. No names, no numbers that point to anyone. */
    val device: String get() = "computer"
    /** The flight log is a tool for the time in which the game is being made. A build for the store has none: no recording, no buttons, no files. */
    val flightLog: Boolean get() = true
    /** How hot the phone says it is: 0 is cool, 3 and up slows it down. -1 when it doesn't say. */
    val heat: Int get() = -1
    /** Hands the flight log to the app the player picks. */
    fun shareFlights(file: FileHandle) {}
    /** Lets the player put the flight log in a folder. */
    fun keepFlights(file: FileHandle) {}
    /** Sign-in, cloud, tables, a shop: nobody there yet. */
    val services: com.uruj.starripper.meta.Services get() = com.uruj.starripper.meta.Services.None
    /** How far opening the game has got. An empty string means it is open and drawing. */
    fun step(s: String) {}
    /** Changes when Android throws the graphics context away while the app is in the background. */
    fun graphicsId(): Long = 0L
}
