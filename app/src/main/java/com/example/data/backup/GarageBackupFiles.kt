package com.example.data.backup

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException

object GarageBackupFiles {
    fun writeToUri(context: Context, uri: Uri, json: String) {
        val stream = context.contentResolver.openOutputStream(uri)
            ?: throw IOException("Could not open the selected file.")
        stream.use { output ->
            output.write(json.toByteArray(Charsets.UTF_8))
        }
    }

    fun readFromUri(context: Context, uri: Uri): String {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Could not open the selected file.")
        return stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    fun shareIntent(context: Context, fileName: String, json: String): Intent {
        val safeName = safeFileName(fileName)
        val directory = File(context.cacheDir, "exports")
        if (!directory.exists() && !directory.mkdirs()) {
            throw IOException("Could not create the export folder.")
        }
        val file = File(directory, safeName)
        file.writeText(json, Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, safeName)
            putExtra(Intent.EXTRA_TITLE, safeName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newRawUri(safeName, uri)
        }
        return Intent.createChooser(send, "Share backup").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newRawUri(safeName, uri)
        }
    }

    private fun safeFileName(fileName: String): String {
        val base = File(fileName).name
        val cleaned = base.replace(Regex("[^A-Za-z0-9._-]"), "-").trim('-', '.')
        return cleaned.ifBlank { "vehicle-tracker-backup.json" }
    }
}
