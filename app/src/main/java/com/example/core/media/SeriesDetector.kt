package com.example.core.media

import com.example.core.Video

/** Finds TV-show style videos (S01E02, 1x02, "Episode 3") and groups them by show name. */
object SeriesDetector {

    private val seasonEpisode = Regex("""(?i)(?:^|[\s._\-\[(])s(?:eason)?\s*(\d{1,2})[\s._\-]*(?:e|ep|episode|x)\s*(\d{1,3})(?=[\s._\-\])]|$)""")
    private val nxm = Regex("""(?i)(?:^|[\s._\-\[(])(\d{1,2})x(\d{1,3})(?=[\s._\-\])]|$)""")
    private val episodeWord = Regex("""(?i)(?:^|[\s._\-\[(])(?:episode|ep|chapter)\.?\s*(\d{1,3})(?=[\s._\-\])]|$)""")
    private val seasonWord = Regex("""(?i)\b(?:season|series)\s*\d{1,2}\b""")
    private val release = Regex(
        """(?i)\b(2160p|1080p|720p|480p|360p|4k|uhd|hdr10?|web-?dl|webrip|blu-?ray|bdrip|dvdrip|hdrip|hdtv|x26[45]|h26[45]|hevc|avc|10bit|8bit|aac|ac3|dts|atmos|esub|subs?|dub|complete|netflix|amzn|hotstar)\b"""
    )
    private val notSeries = setOf(
        "vid", "img", "pxl", "aud", "mov", "dsc", "gopr", "dji", "rec", "v", "whatsapp", "wa", "snapchat",
        "instagram", "telegram", "facebook", "tiktok", "status", "story", "reel", "shorts", "screenrecord",
        "screenrecording", "screen", "screencast", "bandicam", "obs", "recording", "camera", "clip", "vlog",
        "tutorial", "lecture", "draft", "edit", "sample", "test", "drone", "travel", "music", "audio", "video",
        "videos", "downloads", "download"
    )

    private class Parsed(val name: String, val season: Int, val episode: Int, val strong: Boolean, val video: Video)

    /** Returns show name to its episodes, sorted by season, episode, then title. */
    fun detect(videos: List<Video>): Map<String, List<Video>> {
        val groups = videos.mapNotNull(::parse).groupBy { it.name.lowercase() }
        val out = LinkedHashMap<String, List<Video>>()
        for ((_, eps) in groups) {
            val ok = eps.any { it.strong } || (eps.size >= 2 && eps.map { it.episode }.distinct().size >= 2)
            if (ok) out[eps.first().name] = eps.sortedWith(compareBy({ it.season }, { it.episode }, { it.video.title })).map { it.video }
        }
        return out
    }

    private fun parse(v: Video): Parsed? {
        val title = v.title.substringBeforeLast('.').replace('_', ' ').replace('.', ' ')
        val (m, season, episode, strong) = seasonEpisode.find(title)?.let { Quad(it, it.groupValues[1].toInt(), it.groupValues[2].toInt(), true) }
            ?: nxm.find(title)?.let { Quad(it, it.groupValues[1].toInt(), it.groupValues[2].toInt(), true) }
            ?: episodeWord.find(title)?.let { Quad(it, 1, it.groupValues[1].toInt(), false) }
            ?: return null
        val name = clean(title.substring(0, m.range.first))
        if (name.length < 2 || name.none { it.isLetter() } || name.lowercase() in notSeries) return null
        if (name.lowercase().split(' ').firstOrNull() in notSeries && name.split(' ').size == 1) return null
        return Parsed(name, season, episode, strong, v)
    }

    private data class Quad(val m: MatchResult, val season: Int, val episode: Int, val strong: Boolean)

    private fun clean(raw: String): String =
        raw.replace(seasonWord, " ").replace(release, " ")
            .replace(Regex("""[\[\](){}\-]"""), " ").replace(Regex("\\s+"), " ").trim()
            .split(' ').joinToString(" ") { w -> w.lowercase().replaceFirstChar { it.titlecase() } }
}
