package com.damvyn.scribe.settings

import android.content.Context
import androidx.core.content.edit

/** Keeps [AppSettings] in SharedPreferences, one text value per setting the user changed. */
class SettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun load(): AppSettings = AppSettings.fromMap(prefs.all.mapValues { it.value?.toString() })

    fun save(settings: AppSettings) {
        prefs.edit {
            clear()
            settings.changedMap().forEach { (k, v) -> putString(k, v) }
        }
    }
}
