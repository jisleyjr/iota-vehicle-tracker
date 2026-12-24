package com.example.data.backup

import android.content.Context

class LastBackupPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun lastExportedAt(): Long? {
        if (!prefs.contains(KEY_LAST_EXPORTED_AT)) return null
        val value = prefs.getLong(KEY_LAST_EXPORTED_AT, 0L)
        return value.takeIf { it > 0L }
    }

    fun markExported(exportedAt: Long) {
        prefs.edit().putLong(KEY_LAST_EXPORTED_AT, exportedAt).apply()
    }

    companion object {
        const val PREFS_NAME = "vehicle_tracker_admin"
        const val KEY_LAST_EXPORTED_AT = "last_backup_exported_at"
    }
}
