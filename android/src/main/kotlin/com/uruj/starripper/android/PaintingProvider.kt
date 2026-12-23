package com.uruj.starripper.android

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException

/** Hands exactly one file, the last light painting, to the app you share it with. Read only, nothing else reachable. */
class PaintingProvider : ContentProvider() {
    companion object {
        const val NAME = "star-ripper.png"
        fun file(c: Context) = File(c.filesDir, "shared/$NAME")
        fun uri(c: Context): Uri = Uri.parse("content://${c.packageName}.files/$NAME?t=${file(c).lastModified()}")
    }
    override fun onCreate() = true
    override fun getType(uri: Uri) = "image/png"
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (uri.path != "/$NAME" || mode != "r") throw FileNotFoundException(uri.toString())
        return ParcelFileDescriptor.open(file(context!!), ParcelFileDescriptor.MODE_READ_ONLY)
    }
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor {
        val cols = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        return MatrixCursor(cols).apply {
            addRow(cols.map { when (it) { OpenableColumns.DISPLAY_NAME -> NAME; OpenableColumns.SIZE -> file(context!!).length(); else -> null } })
        }
    }
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?) = 0
    override fun delete(uri: Uri, s: String?, a: Array<out String>?) = 0
}
