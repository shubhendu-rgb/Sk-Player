package com.example.player

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/**
 * "Find subtitles online". Uses SubDL (subdl.com): the person adds a free API key once, then the app can search by
 * title and language and download the file. Nothing runs until the person taps Search, so it costs no battery.
 */
object OnlineSubtitles {
    class Lang(val code: String, val label: String)
    class Result(val title: String, val language: String, val author: String, val downloadUrl: String)

    val languages = listOf(
        Lang("EN", "English"), Lang("HI", "Hindi"), Lang("TA", "Tamil"), Lang("TE", "Telugu"), Lang("ML", "Malayalam"),
        Lang("BN", "Bengali"), Lang("UR", "Urdu"), Lang("AR", "Arabic"), Lang("ES", "Spanish"), Lang("FR", "French"),
        Lang("PT", "Portuguese"), Lang("ID", "Indonesian"), Lang("TR", "Turkish"), Lang("RU", "Russian"), Lang("DE", "German"),
    )

    const val KEY_PAGE = "https://subdl.com/panel/api"
    private const val API = "https://api.subdl.com/api/v1/subtitles"
    private const val DL_HOST = "https://dl.subdl.com"
    private const val MAX_BYTES = 8L * 1024 * 1024

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder().connectTimeout(12, TimeUnit.SECONDS).readTimeout(25, TimeUnit.SECONDS).build()
    }

    private val noise = Regex(
        """(?i)\b(2160p|1080p|720p|480p|360p|4k|uhd|hdr|hdtv|webrip|web-dl|webdl|web|bluray|brrip|bdrip|dvdrip|hdrip|x264|x265|h264|h265|hevc|avc|aac|ac3|dts|10bit|remux|yify|yts|rarbg|amzn|nf|extended|unrated|repack|proper)\b"""
    )
    private val videoExtensions = setOf("mp4", "mkv", "avi", "mov", "wmv", "flv", "webm", "m4v", "ts", "3gp", "mpg", "mpeg")
    private val year = Regex("""\b(19|20)\d{2}\b""")
    private val episode = Regex("""(?i)\bS(\d{1,2})\s?E(\d{1,3})\b""")

    /** "Inception.2010.1080p.BluRay.x264.mkv" becomes "Inception". A TV episode keeps its S01E02 tag. */
    fun cleanTitle(raw: String): String {
        val ext = raw.substringAfterLast('.', "").lowercase()
        var t = if (ext in videoExtensions) raw.substringBeforeLast('.') else raw
        t = t.replace(Regex("""[\[(][^\])]*[\])]"""), " ").replace('.', ' ').replace('_', ' ').replace('-', ' ')
        val ep = episode.find(t)
        // a year or a quality word ends the title; an episode tag (S01E02) is kept when it comes first
        val stop = listOfNotNull(year.find(t)?.range?.first, noise.find(t)?.range?.first).minOrNull()
        val cut = if (ep != null && (stop == null || ep.range.first < stop)) ep.range.last + 1 else stop ?: t.length
        return t.substring(0, cut.coerceIn(0, t.length)).replace(Regex("""\s+"""), " ").trim()
    }

    suspend fun search(apiKey: String, query: String, langCode: String): kotlin.Result<List<Result>> = withContext(Dispatchers.IO) {
        runCatching {
            val ep = episode.find(query)
            val name = (if (ep != null) query.replace(ep.value, " ") else query).replace(Regex("""\s+"""), " ").trim()
            val url = API.toHttpUrl().newBuilder()
                .addQueryParameter("api_key", apiKey.trim())
                .addQueryParameter("film_name", name)
                .addQueryParameter("languages", langCode)
                .addQueryParameter("subs_per_page", "30")
                .apply {
                    if (ep != null) {
                        addQueryParameter("type", "tv")
                        addQueryParameter("season_number", ep.groupValues[1].toInt().toString())
                        addQueryParameter("episode_number", ep.groupValues[2].toInt().toString())
                    }
                }.build()
            client.newCall(Request.Builder().url(url).header("Accept", "application/json").build()).execute().use { r ->
                val body = r.body?.string().orEmpty()
                if (r.code == 401 || r.code == 403) throw Exception("The SubDL key was not accepted. Check it and try again.")
                if (r.code == 429) throw Exception("SubDL daily limit reached. Try again tomorrow.")
                if (!r.isSuccessful && body.isBlank()) throw Exception("Could not reach SubDL (HTTP ${r.code}).")
                val json = JSONObject(body)
                if (!json.optBoolean("status", false)) throw Exception(json.optString("error").ifBlank { "No subtitles found." })
                val arr = json.optJSONArray("subtitles") ?: return@use emptyList<Result>()
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val path = o.optString("url")
                        val link = o.optString("download_link").ifBlank { if (path.startsWith("http")) path else DL_HOST + path }
                        if (path.isBlank() && link.isBlank()) continue
                        add(Result(
                            title = o.optString("release_name").ifBlank { o.optString("name") }.ifBlank { name },
                            language = o.optString("lang").replaceFirstChar { it.uppercase() },
                            author = o.optString("author"),
                            downloadUrl = link,
                        ))
                    }
                }
            }
        }.mapCatching { if (it.isEmpty()) throw Exception("No subtitles found. Try the English title, or another language.") else it }
    }

    /** Downloads the zip, takes the best subtitle file inside and converts it to UTF-8. Returns the file name and its bytes. */
    suspend fun download(result: Result, langCode: String): kotlin.Result<Pair<String, ByteArray>> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = client.newCall(Request.Builder().url(result.downloadUrl).build()).execute().use { r ->
                if (!r.isSuccessful) throw Exception("Download failed (HTTP ${r.code}).")
                val body = r.body ?: throw Exception("Download failed.")
                if (body.contentLength() > MAX_BYTES) throw Exception("This subtitle file is too big.")
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                body.byteStream().use { i ->
                    while (true) {
                        val n = i.read(buf); if (n < 0) break
                        out.write(buf, 0, n)
                        if (out.size() > MAX_BYTES) throw Exception("This subtitle file is too big.")
                    }
                }
                out.toByteArray()
            }
            val isZip = raw.size > 4 && raw[0] == 'P'.code.toByte() && raw[1] == 'K'.code.toByte()
            var name = "subtitle.srt"
            var bytes = raw
            if (isZip) {
                val order = listOf("srt", "vtt", "ass", "ssa", "ttml")
                var best: Pair<String, ByteArray>? = null
                var bestRank = Int.MAX_VALUE
                ZipInputStream(ByteArrayInputStream(raw)).use { z ->
                    while (true) {
                        val e = z.nextEntry ?: break
                        if (e.isDirectory) continue
                        val rank = order.indexOf(e.name.substringAfterLast('.', "").lowercase())
                        if (rank < 0 || rank >= bestRank) continue
                        bestRank = rank
                        best = e.name.substringAfterLast('/') to z.readBytes()
                    }
                }
                val b = best ?: throw Exception("No subtitle file was found inside the download.")
                name = b.first; bytes = b.second
            }
            name to decodeToUtf8(bytes, langCode)
        }
    }

    /** ExoPlayer reads subtitles as UTF-8. Many old files are in a local code page, so they are converted here. */
    private fun decodeToUtf8(b: ByteArray, langCode: String): ByteArray {
        fun bom(vararg v: Int) = b.size >= v.size && v.indices.all { b[it] == v[it].toByte() }
        val text = when {
            bom(0xEF, 0xBB, 0xBF) -> String(b, 3, b.size - 3, Charsets.UTF_8)
            bom(0xFF, 0xFE) -> String(b, 2, b.size - 2, Charsets.UTF_16LE)
            bom(0xFE, 0xFF) -> String(b, 2, b.size - 2, Charsets.UTF_16BE)
            else -> try {
                Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(b)).toString()
            } catch (e: CharacterCodingException) {
                String(b, fallbackCharset(langCode))
            }
        }
        return text.toByteArray(Charsets.UTF_8)
    }

    private fun fallbackCharset(lang: String): Charset = runCatching {
        Charset.forName(when (lang.uppercase()) {
            "AR", "UR", "FA" -> "windows-1256"
            "RU", "UK", "BG", "SR" -> "windows-1251"
            "TR" -> "windows-1254"
            "EL" -> "windows-1253"
            "HE" -> "windows-1255"
            "TH" -> "windows-874"
            "PL", "CS", "SK", "HU", "RO", "HR" -> "windows-1250"
            "KO" -> "EUC-KR"
            "JA" -> "Shift_JIS"
            "ZH" -> "GBK"
            else -> "windows-1252"
        })
    }.getOrDefault(Charsets.ISO_8859_1)
}
