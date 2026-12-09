package com.damvyn.scribe.pdf

import java.time.LocalDate

/** Default name offered on the Save PDF screen, e.g. "Scan_2026-12-09.pdf". */
fun defaultPdfFileName(date: LocalDate): String = "Scan_$date.pdf"

/**
 * Turns whatever the user typed into a safe file name: strips characters that
 * file systems reject, trims spaces and dots, and makes sure it ends in ".pdf".
 * Falls back to [fallback] when nothing usable is left.
 */
fun sanitizePdfFileName(input: String, fallback: String): String {
    val base = input.trim()
        .removeSuffix(".pdf").removeSuffix(".PDF")
        .replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_")
        .trim(' ', '.')
        .take(100)
    return if (base.isEmpty()) fallback else "$base.pdf"
}
