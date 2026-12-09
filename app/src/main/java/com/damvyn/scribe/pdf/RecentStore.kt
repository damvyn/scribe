package com.damvyn.scribe.pdf

import androidx.core.content.edit
import android.content.Context

/** Remembers the PDFs the app saved (newest first) for "Recent PDFs" on Home. */
class RecentStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("recent_pdfs", Context.MODE_PRIVATE)

    fun load(): List<RecentPdf> = RecentPdf.decodeAll(prefs.getString(LIST_PREF, null))

    fun save(list: List<RecentPdf>) {
        prefs.edit { putString(LIST_PREF, RecentPdf.encodeAll(list)) }
    }

    private companion object {
        const val LIST_PREF = "list"
    }
}
