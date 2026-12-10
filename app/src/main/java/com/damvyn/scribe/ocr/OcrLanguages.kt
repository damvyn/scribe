package com.damvyn.scribe.ocr

/**
 * A text recognition language pack from tesseract-ocr/tessdata_fast 4.1.0 (Apache 2.0): Tesseract's
 * code ("ukr"), the matching phone language (ISO 639-1, "uk"), and the file's exact size and git
 * blob SHA-1, so a downloaded pack is only used if it is exactly that file.
 */
data class Pack(val code: String, val iso: String, val size: Long, val gitSha1: String)

/**
 * Text recognition languages, by Tesseract's codes. English, Ukrainian, German and Polish come
 * with the app (assets/tessdata); the others can be downloaded in Settings.
 */
object OcrLanguages {
    /** Shipped inside the APK, so they work offline from the first start. */
    val BUNDLED = listOf("eng", "ukr", "deu", "pol")

    /** Where packs are downloaded from: pinned to the 4.1.0 tag, so the files never change. */
    const val SOURCE = "https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/4.1.0/"

    /** A short, useful list of languages rather than all 100+ packs. */
    val PACKS: List<Pack> = listOf(
        Pack("eng", "en", 4113088, "bbef4675053b5b468cdb477053e28b1c698ba08e"),
        Pack("ukr", "uk", 3825102, "d02cf90b2911a3da66dac6ae380bcefb18dd7663"),
        Pack("deu", "de", 1525436, "97ed7b2b60f2771c07040660ef0f6daf596dc7bf"),
        Pack("pol", "pl", 4765518, "2382f568f0ce0c4c0a7f4380a291255514e5e97f"),
        Pack("fra", "fr", 1130365, "d9e2b2160be0d1ca3b8f1bf2730fae476ef3b4a6"),
        Pack("spa", "es", 2294433, "72e901f13ca52cfe34cf239a368b9ed3c0ddaf26"),
        Pack("ita", "it", 2701314, "edbffbe0e51892b240630b5eeabededa7e7c9c4f"),
        Pack("por", "pt", 1982756, "e9f373e95c66b4bf557c263721ef31f78e5bc301"),
        Pack("nld", "nl", 6050296, "53ce95a9c2488a9a0228939944a184157373d0ae"),
        Pack("ces", "cs", 3795684, "dd6fc79a62f9fcd1c7c6da06b31bb4fdb10dc173"),
        Pack("slk", "sk", 4427661, "ca99e3e82f69a0e16b48cdfec3c4e706758269f2"),
        Pack("ron", "ro", 2376323, "04cd2bc7b471431354e9446e973f3472f442e189"),
        Pack("hun", "hu", 5296273, "5d24fa8e922d6b57853dcb0cc490060c76643cab"),
        Pack("bul", "bg", 1675212, "1e65588d127d918ef3ba95b785b446f15827d60f"),
        Pack("rus", "ru", 3861738, "b146cb2263acbc6383f8e92ea0ce759537687bb8"),
        Pack("bel", "be", 3692098, "65d83dad535f876de31847f5fa2ff1bdd57c7bab"),
        Pack("lit", "lt", 3154896, "af9e2b3cd6a65650206b7d89f1b93b51683b9692"),
        Pack("lav", "lv", 2717247, "71d925c8b6c73980157fd0128412b46e6e8396b5"),
        Pack("est", "et", 4458101, "a2b52c3388358e6dfc4eb8d64d8fc6afbb3630ea"),
        Pack("swe", "sv", 4167034, "684e1fa66e4a55b983febf5f9ed04f26ad946e59"),
        Pack("nor", "nb", 3610079, "9209df2c9904c127437c07e16c287cdefd024e7c"),
        Pack("dan", "da", 2580059, "85501b582937493f9ae6a64ccd0a6bb0a2ea33d5"),
        Pack("fin", "fi", 7865732, "73f92402f1891b9066e0e145f245145a2402105c"),
        Pack("tur", "tr", 4550554, "1f0b331ef29f50ceb7c44da58e38c7ec42314d0a"),
        Pack("ell", "el", 1419514, "ed98ae1a88d84414da316e6eeab3232f2c68639b"),
        Pack("srp", "sr", 2149931, "530fb4b1cb27f369bbee7eb0add89bfd73d6f15c"),
        Pack("hrv", "hr", 4103348, "6dd4f8638a58eb0663e8f9a80a355c505dcf01a6"),
        Pack("slv", "sl", 3003829, "835954e891897d3c8b63db48cb5c2712ef2e6b11"),
    )

    /** Tesseract code → phone language, in the order of [PACKS]. */
    val AVAILABLE: Map<String, String> = PACKS.associate { it.code to it.iso }

    fun pack(code: String): Pack? = PACKS.firstOrNull { it.code == code }

    /** The download address of a pack. */
    fun url(pack: Pack) = "$SOURCE${pack.code}.traineddata"

    /** Tesseract code for a phone language ("uk" → "ukr"), or null if not offered. */
    fun forLocale(language: String): String? =
        AVAILABLE.entries.firstOrNull { it.value == language.lowercase() }?.key

    /**
     * The languages to recognise when the user hasn't chosen: the phone's languages that are
     * [installed], in the phone's order, plus English (most documents have some).
     */
    fun defaults(phoneLanguages: List<String>, installed: Set<String>): List<String> {
        val fromPhone = phoneLanguages.mapNotNull(::forLocale).filter { it in installed }
        return (fromPhone + "eng").filter { it in installed }.distinct()
    }

    /**
     * Tesseract's language argument ("ukr+eng"): known codes only, installed only, in the given
     * order, no repeats. Empty if none is usable.
     */
    fun argument(codes: List<String>, installed: Set<String>): String =
        codes.filter { it in AVAILABLE && it in installed }.distinct().joinToString("+")

    /** Stored as a comma list in Settings. */
    fun encode(codes: List<String>): String = codes.joinToString(",")

    fun decode(text: String?): List<String> =
        text.orEmpty().split(',').map { it.trim() }.filter { it in AVAILABLE }.distinct()
}
