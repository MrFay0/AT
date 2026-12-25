package com.asfi.telecom.admin.net

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.asfi.telecom.admin.BuildConfig
import java.io.File
import java.io.FileNotFoundException

/**
 * Minimal zero-dependency ContentProvider that exposes ONLY the downloaded update APK file
 * for Android 7.0+ (API 24+) package installer handoff without requiring AndroidX FileProvider.
 */
class ApkFileProvider : ContentProvider() {

    companion object {
        const val UPDATE_FILE_NAME = "asfi_update.apk"
        const val UPDATE_URI_PATH = "update.apk"

        fun getUpdateFile(context: Context): File {
            val dir = File(context.cacheDir, "updates")
            if (!dir.exists()) dir.mkdirs()
            return File(dir, UPDATE_FILE_NAME)
        }

        fun getContentUri(): Uri =
            Uri.parse("content://${BuildConfig.APPLICATION_ID}.updateprovider/$UPDATE_URI_PATH")
    }

    override fun onCreate(): Boolean = true

    override fun getType(uri: Uri): String? =
        if (isAllowedUri(uri)) "application/vnd.android.package-archive" else null

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (!isAllowedUri(uri)) throw FileNotFoundException("Unauthorized URI")
        if (mode != "r") throw FileNotFoundException("Read-only provider")
        val ctx = context ?: throw FileNotFoundException("Missing context")
        val file = getUpdateFile(ctx)
        if (!file.exists()) throw FileNotFoundException("Update APK not found")
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? {
        if (!isAllowedUri(uri)) return null
        val ctx = context ?: return null
        val file = getUpdateFile(ctx)
        val cols = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val cursor = MatrixCursor(cols)
        val row = arrayOfNulls<Any>(cols.size)
        for (i in cols.indices) {
            row[i] = when (cols[i]) {
                OpenableColumns.DISPLAY_NAME -> UPDATE_FILE_NAME
                OpenableColumns.SIZE -> file.length()
                else -> null
            }
        }
        cursor.addRow(row)
        return cursor
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    private fun isAllowedUri(uri: Uri): Boolean =
        uri.lastPathSegment == UPDATE_URI_PATH &&
            uri.authority == "${BuildConfig.APPLICATION_ID}.updateprovider"
}
