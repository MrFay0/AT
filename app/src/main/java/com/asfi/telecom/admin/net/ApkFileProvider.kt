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
        const val BARCODE_PDF_NAME = "asfi_barcode_sheet.pdf"
        const val BARCODE_PDF_URI_PATH = "barcode_sheet.pdf"
        const val BACKUP_JSON_NAME = "asfi_backup.json"
        const val BACKUP_JSON_URI_PATH = "backup.json"

        fun getUpdateFile(context: Context): File {
            val dir = File(context.cacheDir, "updates")
            if (!dir.exists()) dir.mkdirs()
            return File(dir, UPDATE_FILE_NAME)
        }

        fun getBarcodePdfFile(context: Context): File {
            val dir = File(context.cacheDir, "exports")
            if (!dir.exists()) dir.mkdirs()
            return File(dir, BARCODE_PDF_NAME)
        }

        fun getBackupJsonFile(context: Context): File {
            val dir = File(context.cacheDir, "exports")
            if (!dir.exists()) dir.mkdirs()
            return File(dir, BACKUP_JSON_NAME)
        }

        fun getContentUri(): Uri =
            Uri.parse("content://${BuildConfig.APPLICATION_ID}.updateprovider/$UPDATE_URI_PATH")

        fun getExportUri(path: String): Uri =
            Uri.parse("content://${BuildConfig.APPLICATION_ID}.updateprovider/$path")
    }

    override fun onCreate(): Boolean = true

    override fun getType(uri: Uri): String? = when (resolveKind(uri)) {
        UPDATE_URI_PATH -> "application/vnd.android.package-archive"
        BARCODE_PDF_URI_PATH -> "application/pdf"
        BACKUP_JSON_URI_PATH -> "application/json"
        else -> null
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val kind = resolveKind(uri) ?: throw FileNotFoundException("Unauthorized URI")
        if (mode != "r") throw FileNotFoundException("Read-only provider")
        val ctx = context ?: throw FileNotFoundException("Missing context")
        val file = fileForKind(ctx, kind)
        if (!file.exists()) throw FileNotFoundException("File not found")
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? {
        val kind = resolveKind(uri) ?: return null
        val ctx = context ?: return null
        val file = fileForKind(ctx, kind)
        val displayName = when (kind) {
            BARCODE_PDF_URI_PATH -> BARCODE_PDF_NAME
            BACKUP_JSON_URI_PATH -> BACKUP_JSON_NAME
            else -> UPDATE_FILE_NAME
        }
        val cols = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val cursor = MatrixCursor(cols)
        val row = arrayOfNulls<Any>(cols.size)
        for (i in cols.indices) {
            row[i] = when (cols[i]) {
                OpenableColumns.DISPLAY_NAME -> displayName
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

    private fun fileForKind(ctx: Context, kind: String): File = when (kind) {
        BARCODE_PDF_URI_PATH -> getBarcodePdfFile(ctx)
        BACKUP_JSON_URI_PATH -> getBackupJsonFile(ctx)
        else -> getUpdateFile(ctx)
    }

    private fun resolveKind(uri: Uri): String? {
        if (uri.authority != "${BuildConfig.APPLICATION_ID}.updateprovider") return null
        return when (val seg = uri.lastPathSegment) {
            UPDATE_URI_PATH, BARCODE_PDF_URI_PATH, BACKUP_JSON_URI_PATH -> seg
            else -> null
        }
    }
}
