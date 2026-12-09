package com.pdfmaker.app.pdf

import java.io.BufferedOutputStream
import java.io.FilterOutputStream
import java.io.OutputStream
import java.util.Locale
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream

/** One page image, already compressed. */
class PdfImage private constructor(
    val width: Int,
    val height: Int,
    val colorSpace: String,
    val bitsPerComponent: Int,
    val filter: String,
    val data: ByteArray,
) {
    companion object {
        /** A baseline RGB JPEG (as written by Bitmap.compress). */
        fun jpeg(bytes: ByteArray, width: Int, height: Int) =
            PdfImage(width, height, "DeviceRGB", 8, "DCTDecode", bytes)

        /** 1 bit per pixel, rows padded to whole bytes, 1 = white. Compressed here. */
        fun bilevel(packed: ByteArray, width: Int, height: Int): PdfImage {
            val buffer = java.io.ByteArrayOutputStream()
            DeflaterOutputStream(buffer, Deflater(Deflater.BEST_COMPRESSION)).use { it.write(packed) }
            return PdfImage(width, height, "DeviceGray", 1, "FlateDecode", buffer.toByteArray())
        }
    }
}

/**
 * Packs a grayscale image (one byte per pixel, 0–255) into 1-bit rows for [PdfImage.bilevel]:
 * values of 128 and above become white (1), below become black (0).
 */
fun packBits(gray: ByteArray, width: Int, height: Int): ByteArray {
    require(gray.size >= width * height)
    val rowBytes = (width + 7) / 8
    val out = ByteArray(rowBytes * height)
    for (y in 0 until height) {
        for (x in 0 until width) {
            if ((gray[y * width + x].toInt() and 0xFF) >= 128) {
                val i = y * rowBytes + x / 8
                out[i] = (out[i].toInt() or (0x80 ushr (x % 8))).toByte()
            }
        }
    }
    return out
}

/**
 * A minimal PDF 1.4 writer: one full-page image per page. Streams objects as pages are added,
 * so only one page image is in memory at a time.
 *
 * Objects: 1 = catalog, 2 = page tree (written last), then image/content/page per page, then info.
 */
class PdfWriter(output: OutputStream) {
    private val out = CountingStream(BufferedOutputStream(output, 64 * 1024))
    private val offsets = HashMap<Int, Long>()
    private val pageObjects = ArrayList<Int>()
    private var nextObject = 3
    private var finished = false

    init {
        out.write("%PDF-1.4\n".toByteArray(Charsets.US_ASCII))
        // Binary marker so tools treat the file as binary.
        out.write(byteArrayOf(0x25, 0xE2.toByte(), 0xE3.toByte(), 0xCF.toByte(), 0xD3.toByte(), 0x0A))
    }

    val pageCount: Int get() = pageObjects.size

    fun addPage(image: PdfImage, place: Placement) {
        check(!finished)
        val imageObj = nextObject++
        val contentObj = nextObject++
        val pageObj = nextObject++

        begin(imageObj)
        text(
            "<< /Type /XObject /Subtype /Image /Width ${image.width} /Height ${image.height} " +
                "/ColorSpace /${image.colorSpace} /BitsPerComponent ${image.bitsPerComponent} " +
                "/Filter /${image.filter} /Length ${image.data.size} >>\nstream\n",
        )
        out.write(image.data)
        text("\nendstream\nendobj\n")

        val content = "q ${n(place.w)} 0 0 ${n(place.h)} ${n(place.x)} ${n(place.y)} cm /Im0 Do Q\n"
            .toByteArray(Charsets.US_ASCII)
        begin(contentObj)
        text("<< /Length ${content.size} >>\nstream\n")
        out.write(content)
        text("\nendstream\nendobj\n")

        begin(pageObj)
        text(
            "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${n(place.pageW)} ${n(place.pageH)}] " +
                "/Resources << /XObject << /Im0 $imageObj 0 R >> >> /Contents $contentObj 0 R >>\nendobj\n",
        )
        pageObjects += pageObj
    }

    /** Writes the page tree, document info and cross-reference table. Does not close [output]. */
    fun finish(title: String) {
        check(!finished && pageObjects.isNotEmpty()) { "A PDF needs at least one page" }
        finished = true
        begin(1)
        text("<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")
        begin(2)
        text("<< /Type /Pages /Kids [${pageObjects.joinToString(" ") { "$it 0 R" }}] /Count ${pageObjects.size} >>\nendobj\n")
        val info = nextObject++
        begin(info)
        text("<< /Producer (PDF Maker) /Title ${utf16Hex(title)} >>\nendobj\n")

        val xref = out.count
        val size = nextObject
        text("xref\n0 $size\n0000000000 65535 f \n")
        for (i in 1 until size) text(String.format(Locale.US, "%010d 00000 n \n", offsets.getValue(i)))
        text("trailer\n<< /Size $size /Root 1 0 R /Info $info 0 R >>\nstartxref\n$xref\n%%EOF\n")
        out.flush()
    }

    private fun begin(obj: Int) {
        offsets[obj] = out.count
        text("$obj 0 obj\n")
    }

    private fun text(s: String) = out.write(s.toByteArray(Charsets.US_ASCII))

    private class CountingStream(stream: OutputStream) : FilterOutputStream(stream) {
        var count = 0L
            private set

        override fun write(b: Int) {
            out.write(b); count++
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            out.write(b, off, len); count += len
        }
    }

    companion object {
        /** Number with at most 2 decimals, always with a dot (PDF syntax, whatever the phone's language). */
        internal fun n(v: Float): String = String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')

        /** Any text (e.g. a Ukrainian title) as a UTF-16 hex string, which PDF readers all understand. */
        internal fun utf16Hex(s: String): String =
            "<FEFF" + s.toByteArray(Charsets.UTF_16BE).joinToString("") { "%02X".format(it) } + ">"
    }
}
