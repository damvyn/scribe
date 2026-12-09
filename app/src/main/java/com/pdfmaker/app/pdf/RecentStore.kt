package com.pdfmaker.app.pdf

import android.content.Context

/** Remembers the PDFs the app saved (newest first) for "Recent PDFs" on Home. */
class RecentStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("recent_pdfs", Context.MODE_PRIVATE)

    fun load(): List<RecentPdf> = RecentPdf.decodeAll(prefs.getString(KEY, null))

    fun save(list: List<RecentPdf>) {
        prefs.edit().putString(KEY, RecentPdf.encodeAll(list)).apply()
    }

    private companion object {
        const val KEY = "list"
    }
}
