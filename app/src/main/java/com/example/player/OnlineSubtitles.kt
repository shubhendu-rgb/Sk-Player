package com.example.player

import android.content.Context
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/**
 * "Find subtitles online". Uses SubDL (subdl.com): the person can add a free API key of their own for unlimited searches.
 * Without one, the app uses a built-in key, limited to [FREE_PER_DAY] searches a day on this phone. That built-in key is never
 * shown anywhere (not in the screens, messages, settings or backups). Nothing runs until the person taps Search.
 */
object OnlineSubtitles {
    class Lang(val code: String, val label: String)
    /** How a result relates to the episode the person is watching. PACK = a whole season (its zip holds the episode). */
    enum class Match { NONE, EXACT, PACK }

    /** [season] and [episode] are 0 when unknown. [match] is NONE for movies. */
    class Result(
        val title: String, val language: String, val author: String, val downloadUrl: String,
        val season: Int = 0, val episode: Int = 0, val match: Match = Match.NONE,
    ) {
        /** Short tag for the row, for example "Episode 5" or "S2 · Episode 5" or "Full season". */
        val label: String
            get() = when {
                episode > 0 -> (if (season > 0) "S$season · " else "") + "Episode $episode"
                match == Match.PACK || season > 0 -> if (season > 0) "Season $season pack" else "Season pack"
                else -> ""
            }
    }

    val languages = listOf(
        Lang("EN", "English"), Lang("HI", "Hindi"), Lang("TA", "Tamil"), Lang("TE", "Telugu"), Lang("ML", "Malayalam"),
        Lang("BN", "Bengali"), Lang("UR", "Urdu"), Lang("AR", "Arabic"), Lang("ES", "Spanish"), Lang("FR", "French"),
        Lang("PT", "Portuguese"), Lang("ID", "Indonesian"), Lang("TR", "Turkish"), Lang("RU", "Russian"), Lang("DE", "German"),
    )

    const val KEY_PAGE = "https://subdl.com/panel/api"
    /** Searches per day with the built-in key. A key the person adds themselves has no limit. */
    const val FREE_PER_DAY = 10

    // ---- the built-in key: kept scrambled (not readable in the source or as plain text in the app); never displayed or logged ----
    private val packedKey = listOf(
        "001e4c14006b2c1735550932",
        "07454632761c1a4c35113777",
        "1f58243e075356003d564f56",
        "35724b252d4405136c492963",
        "30",
    )
    private const val PACK_MASK = "sk.pl4yer-subs"

    /** The key as it was given, and the same key without a possible "subdl_" prefix (tried only if the first is refused). */
    private fun builtInKeys(): List<String> {
        val hex = packedKey.joinToString("")
        val bytes = ByteArray(hex.length / 2) { i -> (hex.substring(i * 2, i * 2 + 2).toInt(16) xor PACK_MASK[i % PACK_MASK.length].code).toByte() }
        val full = String(bytes, Charsets.UTF_8)
        return listOf(full, full.removePrefix("subdl_")).distinct()
    }

    private class AuthException : Exception("The SubDL key was not accepted. Check it and try again.")

    // ---- daily limit for the built-in key, kept on this phone ----
    private fun quotaPrefs(c: Context) = c.getSharedPreferences("sk_sub_quota", Context.MODE_PRIVATE)
    private fun today(): String = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())

    fun freeLeft(c: Context): Int {
        val p = quotaPrefs(c)
        val used = if (p.getString("day", "") == today()) p.getInt("used", 0) else 0
        return (FREE_PER_DAY - used).coerceAtLeast(0)
    }

    private fun useFree(c: Context) {
        val p = quotaPrefs(c)
        val used = if (p.getString("day", "") == today()) p.getInt("used", 0) else 0
        p.edit().putString("day", today()).putInt("used", used + 1).apply()
    }
    private const val API = "https://api.subdl.com/api/v1/subtitles"
    private const val DL_HOST = "https://dl.subdl.com"
    private const val MAX_BYTES = 8L * 1024 * 1024

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder().connectTimeout(12, TimeUnit.SECONDS).readTimeout(25, TimeUnit.SECONDS).build()
    }

    /**
     * "Inception.2010.1080p.BluRay.x264.mkv" becomes "Inception". An episode keeps its tag, whatever the naming style:
     * "[SubsPlease] Frieren - 05 (1080p).mkv" becomes "Frieren E05", "Show.S02E10.mkv" becomes "Show S02E10".
     */
    fun cleanTitle(raw: String): String = EpisodeParser.parse(raw).query

    /** [userKey] blank = use the built-in key (limited per day, counted only when SubDL really answered). */
    suspend fun search(context: Context, userKey: String, query: String, langCode: String): kotlin.Result<List<Result>> = withContext(Dispatchers.IO) {
        val useBuiltIn = userKey.isBlank()
        val keys = if (useBuiltIn) builtInKeys() else listOf(userKey.trim())
        if (useBuiltIn && freeLeft(context) <= 0) return@withContext kotlin.Result.failure(Exception("The free limit ($FREE_PER_DAY searches a day) is used up. Try again tomorrow or add your own free SubDL key."))
        var last: Throwable? = null
        for (key in keys) {
            val r = runCatching { searchWith(key, query, langCode) }
            if (r.isSuccess || r.exceptionOrNull() !is AuthException) {
                // SubDL answered (even with "nothing found"): that counts as one of today's free searches
                val e = r.exceptionOrNull()
                if (useBuiltIn && (r.isSuccess || e?.message?.startsWith("No subtitles found") == true)) useFree(context)
                return@withContext r
            }
            last = r.exceptionOrNull()
        }
        kotlin.Result.failure(if (useBuiltIn) Exception("Free subtitle search is not available right now. Add your own free SubDL key below.") else last ?: Exception("Search failed."))
    }

    private fun searchWith(apiKey: String, query: String, langCode: String): List<Result> {
        val target = EpisodeParser.parse(query)
        val name = (if (target.isEpisode) target.show else query).replace(Regex("""\s+"""), " ").trim()
        val season = target.season
        val ep = target.episode

        if (ep == null) {   // a movie (or a name without an episode): one plain search, as before
            val list = fetch(apiKey, name, langCode, tv = false, season = null, episode = null, target = target)
            if (list.isEmpty()) throw Exception("No subtitles found. Try the English title, or another language.")
            return list
        }

        // An episode: ask SubDL for exactly that episode first. Many entries have no season/episode filled in, so when nothing
        // exact comes back the whole show is searched too and the episode is found by reading the release names.
        val first = try { fetch(apiKey, name, langCode, tv = true, season = season, episode = ep, target = target) }
        catch (e: AuthException) { throw e } catch (e: Exception) { emptyList() }
        var all = first
        if (first.none { it.match == Match.EXACT }) {
            val wide = try { fetch(apiKey, name, langCode, tv = true, season = null, episode = null, target = target) }
            catch (e: AuthException) { throw e } catch (e: Exception) { if (first.isEmpty()) throw e else emptyList() }
            all = (first + wide).distinctBy { it.downloadUrl }
        }
        if (all.isEmpty()) throw Exception("No subtitles found. Try the English title, or another language.")
        // read like an episode list: by season, then episode; the ones that fit the video are marked in the panel
        return all.sortedWith(compareBy({ if (it.season > 0) it.season else Int.MAX_VALUE }, { if (it.episode > 0) it.episode else Int.MAX_VALUE }, { it.title }))
    }

    private fun fetch(apiKey: String, name: String, langCode: String, tv: Boolean, season: Int?, episode: Int?, target: EpisodeInfo): List<Result> {
        val url = API.toHttpUrl().newBuilder()
            .addQueryParameter("api_key", apiKey.trim())
            .addQueryParameter("film_name", name)
            .addQueryParameter("languages", langCode)
            .addQueryParameter("subs_per_page", "30")
            .apply {
                if (tv) addQueryParameter("type", "tv")
                if (season != null) addQueryParameter("season_number", season.toString())
                if (episode != null) addQueryParameter("episode_number", episode.toString())
            }.build()
        return client.newCall(Request.Builder().url(url).header("Accept", "application/json").build()).execute().use { r ->
            val body = r.body?.string().orEmpty()
            if (r.code == 401 || r.code == 403) throw AuthException()
            if (r.code == 429) throw Exception("SubDL daily limit reached. Try again tomorrow.")
            if (!r.isSuccessful && body.isBlank()) throw Exception("Could not reach SubDL (HTTP ${r.code}).")
            val json = JSONObject(body)
            if (!json.optBoolean("status", false)) {
                val msg = json.optString("error")
                if (Regex("""(?i)api.?key|unauthori|invalid key|forbidden""").containsMatchIn(msg)) throw AuthException()
                throw Exception(msg.ifBlank { "No subtitles found." })
            }
            val arr = json.optJSONArray("subtitles") ?: return@use emptyList<Result>()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val path = o.optString("url")
                    val link = o.optString("download_link").ifBlank { if (path.startsWith("http")) path else DL_HOST + path }
                    if (path.isBlank() && link.isBlank()) continue
                    val title = o.optString("release_name").ifBlank { o.optString("name") }.ifBlank { name }
                    add(rate(o, title, link, target))
                }
            }
        }
    }

    /**
     * Decides whether one search entry is the episode being watched.
     * An episode number written in the release name wins (SubDL's own season/episode fields are often 0 or wrong);
     * then the fields; a season-wide entry counts as a pack.
     */
    private fun rate(o: JSONObject, title: String, link: String, target: EpisodeInfo): Result {
        val apiSeason = o.optInt("season", 0).coerceAtLeast(0)
        val apiEpisode = o.optInt("episode", 0).coerceAtLeast(0)
        val language = o.optString("lang").replaceFirstChar { it.uppercase() }
        val author = o.optString("author")
        val want = target.episode
        val named = EpisodeParser.parse(title.ifBlank { o.optString("name") })
        val season = named.season ?: apiSeason
        val episode = named.episode ?: apiEpisode
        fun seasonOk() = target.season == null || season <= 0 || season == target.season
        val match = when {
            want == null -> Match.NONE
            named.episode != null -> if (named.episode == want && seasonOk()) Match.EXACT else Match.NONE
            apiEpisode > 0 -> if (apiEpisode == want && seasonOk()) Match.EXACT else Match.NONE
            EpisodeParser.matches(title, target) -> Match.EXACT
            (o.optBoolean("full_season", false) || apiSeason > 0 || Regex("""(?i)\bseason\b|\bcomplete\b""").containsMatchIn(title)) && seasonOk() -> Match.PACK
            else -> Match.NONE
        }
        return Result(title, language, author, link, season, episode, match)
    }

    /** Downloads the zip, takes the best subtitle file inside and converts it to UTF-8. Returns the file name and its bytes. */
    suspend fun download(result: Result, langCode: String, target: EpisodeInfo? = null): kotlin.Result<Pair<String, ByteArray>> = withContext(Dispatchers.IO) {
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
                val files = ArrayList<Pair<String, ByteArray>>()
                ZipInputStream(ByteArrayInputStream(raw)).use { z ->
                    while (true) {
                        val e = z.nextEntry ?: break
                        if (e.isDirectory || e.name.substringAfterLast('.', "").lowercase() !in order) continue
                        files += e.name.substringAfterLast('/') to z.readBytes()
                        if (files.size >= 400) break
                    }
                }
                fun rank(f: Pair<String, ByteArray>) = order.indexOf(f.first.substringAfterLast('.', "").lowercase())
                // a season pack holds one file per episode: take the file of the episode being watched
                val wanted = target?.takeIf { it.isEpisode }
                val pool = if (wanted != null && files.size > 1) files.filter { EpisodeParser.matches(it.first, wanted) } else files
                if (wanted != null && files.size > 1 && pool.isEmpty()) throw Exception("This pack has no file for episode ${wanted.episode}. Try another result.")
                val best = pool.minByOrNull { rank(it) }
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
