package com.example.player

/**
 * What a video (or a subtitle name) says about its show and episode.
 * [season] is null when the name has no season at all (most anime: "Show - 05"); [episode] is null for movies.
 */
class EpisodeInfo(val show: String, val season: Int?, val episode: Int?) {
    /** "S01E05", "E05", or "" for a movie. */
    val tag: String
        get() = when {
            episode == null -> ""
            season != null -> "S%02dE%02d".format(season, episode)
            else -> "E%02d".format(episode)
        }

    /** The text put in the search box: the show name and, for an episode, its tag. */
    val query: String get() = listOf(show, tag).filter { it.isNotBlank() }.joinToString(" ")

    val isEpisode: Boolean get() = episode != null
}

/**
 * Reads episode numbers out of file names the way people really name them:
 * Show.S01E05.1080p.mkv, Show 1x05, Show Episode 5, Show ep5, Show E05,
 * [SubsPlease] Show - 05 (1080p) [ABC123].mkv, Show [05][720p], Show Season 2 - 05, Show #5.
 * Everything is plain text matching, nothing runs until a subtitle search is made.
 */
object EpisodeParser {
    private val videoExtensions = setOf("mp4", "mkv", "avi", "mov", "wmv", "flv", "webm", "m4v", "ts", "3gp", "mpg", "mpeg", "srt", "ass", "ssa", "vtt", "zip")
    private val notEpisode = setOf(240, 360, 480, 576, 720, 1080, 1440, 2160, 4320)   // picture sizes, never episode numbers

    private val groupTags = Regex("""[\[(][^\])]*[\])]""")
    private val bareNumberTag = Regex("""(?i)[\[(]\s*(?:(?:episode|ep|e)\.?\s*)?(\d{1,3})(?:v\d)?\s*[\])]""")
    private val sxe = Regex("""(?i)(?<![a-z0-9])s(\d{1,2})[\s._-]?e(?:p)?(\d{1,4})(?!\d)""")
    private val nxm = Regex("""(?i)(?<![\dx])(\d{1,2})x(\d{2,3})(?![\dp])""")
    private val epWord = Regex("""(?i)(?<![a-z0-9])(?:(?:episode|ep)\.?\s*|e)(\d{1,4})(?!\d)""")
    private val dashNumber = Regex("""(?:^|\s)[-–]\s*(\d{1,4})(?:v\d)?(?=\s|$)""")
    private val hashNumber = Regex("""#\s*(\d{1,4})(?!\d)""")
    private val trailingNumber = Regex("""\s(\d{1,4})$""")
    private val seasonWord = Regex("""(?i)(?<![a-z0-9])(?:season|series)\s*(\d{1,2})(?![a-z0-9])|(?<![a-z0-9])(\d{1,2})(?:st|nd|rd|th)\s+season(?![a-z0-9])|(?<![a-z0-9])s(\d{1,2})(?![a-z0-9])""")
    private val year = Regex("""\b(19|20)\d{2}\b""")
    private val noise = Regex(
        """(?i)\b(2160p|1080p|720p|480p|360p|4k|uhd|hdr|hdtv|webrip|web-dl|webdl|web|bluray|brrip|bdrip|dvdrip|hdrip|x264|x265|h264|h265|hevc|avc|aac|ac3|dts|10bit|remux|yify|yts|rarbg|amzn|nf|extended|unrated|repack|proper|multi|dual|eng|engsub|subbed|dubbed)\b"""
    )
    private val spaces = Regex("""\s+""")

    private fun plausible(n: Int) = n > 0 && n !in notEpisode && n !in 1900..2099

    fun parse(raw: String): EpisodeInfo {
        val ext = raw.substringAfterLast('.', "").lowercase()
        var t = if (ext in videoExtensions) raw.substringBeforeLast('.') else raw
        val fansub = t.trimStart().startsWith("[")          // "[Group] Show - 05": a bare number at the end is an episode here
        // a number alone in brackets is the episode: "Show [05]" -> "Show - 05"
        t = bareNumberTag.replace(t) { m -> if (plausible(m.groupValues[1].toInt())) " - ${m.groupValues[1]} " else " " }
        t = groupTags.replace(t, " ").replace('.', ' ').replace('_', ' ')
        t = spaces.replace(t, " ").trim()

        var season: Int? = null
        var episode: Int? = null
        var mark = -1

        fun use(m: MatchResult, s: Int?, e: Int) { season = s; episode = e; mark = m.range.first }

        val a = sxe.find(t)
        val b = if (a == null) nxm.find(t)?.takeIf { it.groupValues[2].toInt() > 0 } else null
        val c = if (a == null && b == null) epWord.find(t) else null
        when {
            a != null -> use(a, a.groupValues[1].toInt(), a.groupValues[2].toInt())
            b != null -> use(b, b.groupValues[1].toInt(), b.groupValues[2].toInt())
            c != null -> use(c, null, c.groupValues[1].toInt())
            else -> {
                val d = dashNumber.findAll(t).firstOrNull { plausible(it.groupValues[1].toInt()) }
                    ?: hashNumber.findAll(t).firstOrNull { plausible(it.groupValues[1].toInt()) }
                    ?: (if (fansub) trailingNumber.find(t)?.takeIf { plausible(it.groupValues[1].toInt()) } else null)
                if (d != null) use(d, null, d.groupValues[1].toInt())
            }
        }

        val sw = seasonWord.find(t)
        if (season == null && sw != null && episode != null) {
            season = (sw.groups[1] ?: sw.groups[2] ?: sw.groups[3])?.value?.toIntOrNull()
        }

        // the show name ends where the first marker (season, episode, year, release word) starts
        val cut = listOfNotNull(
            mark.takeIf { it >= 0 }, sw?.range?.first, year.find(t)?.range?.first, noise.find(t)?.range?.first,
        ).filter { it > 0 }.minOrNull() ?: t.length
        val show = t.substring(0, cut.coerceIn(0, t.length)).trim().trimEnd('-', '–', ' ').trim()
        return EpisodeInfo(show.ifBlank { t }, season, episode)
    }

    /** True when [text] (a subtitle's release name, a file name inside a zip) is for the episode [target]. */
    fun matches(text: String, target: EpisodeInfo): Boolean {
        val want = target.episode ?: return false
        val p = parse(text)
        if (p.episode != null) {
            return p.episode == want && (target.season == null || p.season == null || p.season == target.season)
        }
        // no marker at all (for example "frieren.05.en"): a number on its own that equals the episode
        val cleaned = spaces.replace(groupTags.replace(text, " ").replace('.', ' ').replace('_', ' ').replace('-', ' '), " ")
        return cleaned.split(' ').any { tok -> tok.length in 1..4 && tok.all(Char::isDigit) && tok.toInt() == want && plausible(tok.toInt()) }
    }
}
