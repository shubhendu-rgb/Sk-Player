package com.example.core.network

import java.io.BufferedReader
import java.net.URI

/** One entry of an IPTV playlist (.m3u / .m3u8 channel list). [index] is its place in the file and is unique. */
data class Channel(
    val index: Int,
    val name: String,
    val url: String,
    val logo: String,
    val group: String,
) {
    /** Lower-case name, made once, so searching 10,000 channels does not allocate a string per channel per key press. */
    val key: String = name.lowercase()
}

/** What a playlist link turned out to be. */
sealed interface Parsed {
    /** A channel list, like the ones in IPTV repositories on GitHub. */
    class Channels(val list: List<Channel>) : Parsed
    /** Not a channel list: a single HLS stream, a web page, or anything else. The link is simply played. */
    object NotAList : Parsed
}

/**
 * Reads IPTV playlists the way VLC does: "#EXTINF" lines (with tvg-logo / group-title) followed by the stream address.
 * Works line by line, so a playlist with tens of thousands of channels does not need a second copy in memory.
 * Plain Kotlin on purpose (no Android classes) so it can be tested on its own.
 */
object M3uParser {
    private const val MAX_CHANNELS = 200_000
    private val hasScheme = Regex("""^[A-Za-z][A-Za-z0-9+.\-]*://.*""")

    /** Tags that only a single HLS stream uses. A channel list never contains them. */
    private val hlsTags = listOf("#EXT-X-STREAM-INF", "#EXT-X-TARGETDURATION", "#EXT-X-MEDIA-SEQUENCE", "#EXT-X-VERSION", "#EXT-X-ENDLIST")

    fun parse(reader: BufferedReader, baseUrl: String? = null): Parsed {
        val out = ArrayList<Channel>()
        var header = false          // saw #EXTM3U
        var seenInfo = false        // saw at least one #EXTINF
        var first = true
        var name = ""; var logo = ""; var group = ""; var extGroup = ""
        var pending = false         // an #EXTINF is waiting for its address

        while (true) {
            var line = reader.readLine() ?: break
            if (first) { line = line.removePrefix("\uFEFF"); }
            val l = line.trim()
            if (l.isEmpty()) continue
            if (first) { first = false; if (l.startsWith("<")) return Parsed.NotAList } // a web page, not a playlist

            if (l.startsWith("#")) {
                when {
                    l.startsWith("#EXTM3U") -> header = true
                    hlsTags.any { l.startsWith(it) } -> return Parsed.NotAList
                    l.startsWith("#EXTINF") -> {
                        seenInfo = true; pending = true
                        val body = l.substringAfter(':', "")
                        val lastQuote = body.lastIndexOf('"')
                        val comma = body.indexOf(',', if (lastQuote >= 0) lastQuote else 0)
                        val attrs = if (comma >= 0) body.substring(0, comma) else body
                        name = if (comma >= 0) body.substring(comma + 1).trim() else ""
                        logo = attrValue(attrs, "tvg-logo=\"")
                        group = attrValue(attrs, "group-title=\"")
                        if (name.isEmpty()) name = attrValue(attrs, "tvg-name=\"")
                    }
                    l.startsWith("#EXTGRP:") -> extGroup = l.substringAfter(':').trim()
                }
                continue
            }

            // an address line
            if (!header && !seenInfo) return Parsed.NotAList   // plain text that is not a playlist
            val url = absolute(l, baseUrl) ?: continue
            val g = group.ifEmpty { extGroup }
            val n = if (pending && name.isNotEmpty()) name else url.substringBefore('?').substringAfterLast('/').ifEmpty { url }
            out.add(Channel(out.size, n, url, logo, g))
            pending = false; name = ""; logo = ""; group = ""
            if (out.size >= MAX_CHANNELS) break
        }
        return if (out.isEmpty()) Parsed.NotAList else Parsed.Channels(out)
    }

    fun parse(text: String, baseUrl: String? = null): Parsed = parse(text.reader().buffered(), baseUrl)

    /** The text between the quotes after [key] (for example `tvg-logo="`), or "". Plain indexOf: much faster than a regex on 50,000 lines. */
    private fun attrValue(attrs: String, key: String): String {
        val i = attrs.indexOf(key)
        if (i < 0) return ""
        val start = i + key.length
        val end = attrs.indexOf('"', start)
        return if (end < 0) "" else attrs.substring(start, end).trim()
    }

    private fun absolute(line: String, base: String?): String? {
        if (hasScheme.matches(line)) return line
        if (base == null) return null
        return runCatching { URI(base).resolve(line.replace(" ", "%20")).toString() }.getOrNull()?.takeIf { hasScheme.matches(it) }
    }

    /** The groups of a list with their channel counts, sorted by name. Built once when a list is loaded. */
    fun groups(list: List<Channel>): List<Pair<String, Int>> =
        list.groupingBy { it.group }.eachCount().filterKeys { it.isNotEmpty() }.toList().sortedBy { it.first.lowercase() }
}

/** Small helpers for links. */
object ChannelUrls {
    private val github = Regex("""^https?://github\.com/([^/]+)/([^/]+)/blob/([^?#]+)(?:[?#].*)?$""")
    private val mediaFile = Regex(""".*\.(mp4|mkv|avi|mov|webm|flv|wmv|m4v|ts|mp3|m4a|aac|flac|ogg|opus|wav|mpd)$""")
    private val vodFile = Regex(""".*\.(mp4|mkv|avi|mov|webm|flv|wmv|m4v|mp3|m4a|aac|flac|ogg|opus|wav)$""")

    /**
     * A github.com page link (".../blob/main/list.m3u") shows a web page, not the file. Turn it into the raw file link,
     * so a link copied from the GitHub page just works.
     */
    fun direct(url: String): String {
        val u = url.trim()
        val m = github.find(u) ?: return u
        return "https://raw.githubusercontent.com/${m.groupValues[1]}/${m.groupValues[2]}/${m.groupValues[3]}"
    }

    private fun path(url: String) = url.substringBefore('#').substringBefore('?').lowercase()

    /** Worth downloading to look inside? Not for rtsp/rtmp, YouTube, or direct video/audio files. */
    fun mayBeList(url: String): Boolean {
        val u = url.lowercase()
        if (!(u.startsWith("http://") || u.startsWith("https://"))) return false
        if ("youtube.com/" in u || "youtu.be/" in u) return false
        return !mediaFile.matches(path(url))
    }

    /** A link that names a playlist file. If it cannot be loaded the person should be told, not sent to the player. */
    fun looksLikeListFile(url: String): Boolean = path(url).let { it.endsWith(".m3u") || it.endsWith(".txt") }

    /** Live TV unless the link is a plain video or music file (those get a seek bar and resume). */
    fun isLive(url: String): Boolean = !vodFile.matches(path(url))

    fun nameFor(url: String): String {
        val last = path(url).trimEnd('/').substringAfterLast('/')
        val base = last.substringBeforeLast('.', last).ifEmpty { url.substringAfter("://").substringBefore('/') }
        return base.replace('_', ' ').replace('-', ' ').trim().ifEmpty { url }
    }
}
