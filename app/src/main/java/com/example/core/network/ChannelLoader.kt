package com.example.core.network

import android.content.Context
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** A loaded channel list with its groups (built once, not on every screen draw). */
@Immutable
class ChannelList(val channels: List<Channel>, val groups: List<Pair<String, Int>>)

sealed interface Loaded {
    class Ok(val list: ChannelList) : Loaded
    /** The link works but is not a channel list (a single stream): just play it. */
    object NotAList : Loaded
    class Failed(val message: String) : Loaded
}

/**
 * Downloads an IPTV playlist link and keeps a copy on the phone, so a saved playlist opens instantly and still opens offline.
 * Nothing runs until a link is opened. The copies live in the cache folder (the system may clear them; they are simply downloaded again).
 */
class ChannelLoader(context: Context) {
    private val dir = File(context.cacheDir, "iptv").apply { mkdirs() }
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).callTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true).followSslRedirects(true).build()

    private fun file(url: String): File {
        val h = MessageDigest.getInstance("SHA-1").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(dir, "$h.m3u")
    }

    /** How old the saved copy is, or Long.MAX_VALUE when there is none. */
    fun ageMs(url: String): Long = file(url).let { if (it.exists()) System.currentTimeMillis() - it.lastModified() else Long.MAX_VALUE }

    /** The saved copy, or null. */
    suspend fun cached(url: String): ChannelList? = withContext(Dispatchers.Default) {
        val f = file(url)
        if (!f.exists()) return@withContext null
        runCatching { f.bufferedReader().use { parseFile(it, url) } }.getOrNull()
    }

    suspend fun fetch(url: String): Loaded = try {
        runInterruptible(Dispatchers.IO) { download(url) }
    } catch (e: IOException) {
        Loaded.Failed(
            if (e is java.net.UnknownHostException || e is java.net.ConnectException || e is java.net.SocketTimeoutException)
                "Could not connect. Check your internet connection and the link."
            else "Could not load this link."
        )
    } catch (e: kotlinx.coroutines.CancellationException) { throw e
    } catch (e: Exception) { Loaded.Failed("Could not load this link.") }

    private fun download(url: String): Loaded {
        val req = Request.Builder().url(url)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/115.0.0.0 Safari/537.36")
            .header("Accept", "*/*").build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return Loaded.Failed(if (resp.code == 404) "Nothing was found at this link (404)." else "The server answered with error ${resp.code}.")
            val type = resp.header("Content-Type").orEmpty().lowercase()
            val isPlaylistType = "mpegurl" in type
            // a video or music file is not a list: never download it just to look inside
            if (!isPlaylistType && (type.startsWith("video/") || type.startsWith("audio/"))) return Loaded.NotAList
            val body = resp.body ?: return Loaded.Failed("The server sent nothing.")
            val tmp = File(dir, "dl.tmp")
            var total = 0L
            val buf = ByteArray(32 * 1024)
            body.byteStream().use { input ->
                tmp.outputStream().use { out ->
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        if (total == 0L) {                  // first chunk: a single HLS stream is recognised straight away, nothing more is downloaded
                            val head = String(buf, 0, n, Charsets.UTF_8)
                            if (hlsTagIn(head) || head.trimStart('\uFEFF', ' ', '\n', '\r', '\t').startsWith("<")) { tmp.delete(); return Loaded.NotAList }
                        }
                        out.write(buf, 0, n); total += n
                        if (total > MAX_BYTES) { tmp.delete(); return Loaded.Failed("This playlist is too big (over 60 MB).") }
                    }
                }
            }
            val list = tmp.bufferedReader().use { parseFile(it, url) }
            if (list == null) { tmp.delete(); return Loaded.NotAList }
            val f = file(url)
            f.delete(); tmp.renameTo(f)
            return Loaded.Ok(list)
        }
    }

    private fun hlsTagIn(head: String) =
        "#EXT-X-STREAM-INF" in head || "#EXT-X-TARGETDURATION" in head || "#EXT-X-MEDIA-SEQUENCE" in head

    private fun parseFile(reader: java.io.BufferedReader, url: String): ChannelList? =
        (M3uParser.parse(reader, url) as? Parsed.Channels)?.list?.let { ChannelList(it, M3uParser.groups(it)) }

    fun forget(url: String) { file(url).delete() }

    private companion object { const val MAX_BYTES = 60L * 1024 * 1024 }
}
