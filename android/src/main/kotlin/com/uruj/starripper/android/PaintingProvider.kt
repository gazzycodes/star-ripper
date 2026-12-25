package com.uruj.starripper.android

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.uruj.starripper.BuildConfig
import java.io.File
import java.io.FileNotFoundException

/** Hands exactly two files, the last light painting and the flight log, to the app you share one with. Read only, nothing else reachable. */
class PaintingProvider : ContentProvider() {
    companion object {
        const val NAME = "star-ripper.png"
        const val LOG = "star-ripper-flights.txt"
        fun file(c: Context, name: String = NAME) = File(c.filesDir, "shared/$name")
        fun uri(c: Context, name: String = NAME): Uri = Uri.parse("content://${c.packageName}.files/$name?t=${file(c, name).lastModified()}")
        private fun named(uri: Uri) = when (uri.path) { "/$NAME" -> NAME; "/$LOG" -> if (BuildConfig.FLIGHT_LOG) LOG else null; else -> null }
    }
    override fun onCreate() = true
    override fun getType(uri: Uri) = if (named(uri) == LOG) "text/plain" else "image/png"
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val name = named(uri); if (name == null || mode != "r") throw FileNotFoundException(uri.toString())
        return ParcelFileDescriptor.open(file(context!!, name), ParcelFileDescriptor.MODE_READ_ONLY)
    }
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor {
        val name = named(uri) ?: NAME; val cols = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        return MatrixCursor(cols).apply {
            addRow(cols.map { when (it) { OpenableColumns.DISPLAY_NAME -> name; OpenableColumns.SIZE -> file(context!!, name).length(); else -> null } })
        }
    }
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
}
