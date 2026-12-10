package com.damvyn.scribe.ocr

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection
import kotlin.coroutines.coroutineContext

/**
 * Downloads a language pack into [packDir] over HTTPS. The file is written next to its place as
 * ".part" and only moved in when its size and git blob SHA-1 match [Pack] exactly, so a broken or
 * altered download is never used. This is the only code in Scribe that touches the network.
 */
class PackDownloader(private val packDir: File) {
    /** True if the pack is now installed. [onProgress] gets 0..1. */
    suspend fun download(pack: Pack, onProgress: (Float) -> Unit): Boolean = withContext(Dispatchers.IO) {
        packDir.mkdirs()
        val part = File(packDir, "${pack.code}.traineddata.part")
        val target = File(packDir, "${pack.code}.traineddata")
        val connection = URL(OcrLanguages.url(pack)).openConnection() as HttpsURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        try {
            if (connection.responseCode != HttpsURLConnection.HTTP_OK) return@withContext false
            val sha = connection.inputStream.use { input -> copyChecked(input, part, pack.size, onProgress) }
            if (sha != pack.gitSha1) return@withContext false
            part.renameTo(target)
        } finally {
            connection.disconnect()
            part.delete()
        }
    }

    /** Copies at most [size] bytes into [file]; returns their git blob SHA-1, or null if the size is wrong. */
    private suspend fun copyChecked(input: InputStream, file: File, size: Long, onProgress: (Float) -> Unit): String? {
        val digest = gitBlobDigest(size)
        var total = 0L
        var percent = -1
        file.outputStream().use { out ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                coroutineContext.ensureActive()
                val n = input.read(buffer)
                if (n < 0) break
                total += n
                if (total > size) return null
                digest.update(buffer, 0, n)
                out.write(buffer, 0, n)
                val now = (total * 100 / size).toInt()
                if (now != percent) {
                    percent = now
                    onProgress(now / 100f)
                }
            }
        }
        return if (total == size) hex(digest.digest()) else null
    }

    companion object {
        /** SHA-1 as git computes it for a file ("blob <size>\0" + content): the hash GitHub shows. */
        fun gitBlobDigest(size: Long): MessageDigest =
            MessageDigest.getInstance("SHA-1").apply { update("blob $size\u0000".toByteArray(Charsets.US_ASCII)) }

        fun gitBlobSha1(data: ByteArray): String =
            hex(gitBlobDigest(data.size.toLong()).apply { update(data) }.digest())

        private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }
    }
}
