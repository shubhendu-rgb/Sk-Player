package com.example.ui.about

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.common.GlassAlertDialog

/** What changed in one version. [code] is the versionCode of that build. */
class Release(val code: Int, val name: String, val notes: List<String>)

/**
 * The list behind the "What's new" window that opens once after the app was updated.
 * To announce a new version: raise versionCode / versionName in app/build.gradle.kts and add a Release here at the top.
 */
object Changelog {
    val releases = listOf(
        Release(
            20, "9.7", listOf(
                "New: switches stretch and squash as you toggle them.",
                "New: deleting videos, statuses and playlists is now hold to confirm, so one stray tap deletes nothing.",
                "New: the search bar opens out of the search button and closes back into it.",
                "New: the favourite heart in the player fills with liquid.",
                "New: the highlight on the bottom bars glides to the tab you tap.",
                "Fixed: when a video has an error, the player controls are hidden so only the error message shows.",
            )
        ),
        Release(
            19, "9.6", listOf(
                "New: the VLC engine (libVLC) as a second player engine. A video the normal player cannot play (WMV, RealMedia, old AVI / MPEG and other formats) opens in it by itself. You can also start it in player > More > Play with VLC engine.",
                "New: Audio sync in player > Tracks. Move the sound earlier or later when it does not match the picture.",
                "New: Default quality for online videos (Settings > Player). YouTube and web videos start at the quality you choose.",
                "New: Support the developer page in Settings, with a UPI QR code in the colours of the app.",
                "New: 7 built-in app backgrounds (Settings > Appearance). The Spider-Man picture is the new default; you can still use your own photo or none.",
                "Fixed: the press highlight of the three-dot button is round now, not a square box.",
                "Fixed: the screen turned off by itself while a video was playing. It now stays on during playback and uses the phone's normal timeout when paused.",
            )
        ),
        Release(
            18, "9.5", listOf(
                "More videos play: FFmpeg software decoders are built in. A video the phone cannot decode, or one with AC3 / EAC3 / DTS / TrueHD sound, now plays instead of staying black or silent.",
                "New setting: Settings > Player > Software decoding (software first, like MX Player's SW).",
                "Fixed: seeking or skipping 10 seconds in an MKV / WebM file saved from a browser started the video again from 0:00. Seeking and resume now work in these files.",
                "Under the hood: the player engine (Media3) is updated to 1.9.",
            )
        ),
        Release(
            17, "9.4", listOf(
                "YouTube: related videos now fill the Queue when you play a YouTube link.",
                "YouTube: playlist and mix links play their first video and list the rest in the Queue.",
                "YouTube: share a video from the YouTube app with Share > Sk Player and it plays straight away.",
                "New: \"Play as audio in background\" in Player > Tracks keeps the sound going when you leave the app or turn the screen off.",
                "Subtitles: shows of numbered episodes (anime) find your episode by themselves. It is highlighted in the results and the list scrolls to it.",
                "History now lists online streams and web videos too.",
                "Favourites now work for YouTube and web videos. They have their own tab in the Favourites folder.",
                "This \"What's new\" window opens after every update. You can open it again in Settings > About.",
            )
        ),
    ).sortedByDescending { it.code }

    /** Releases newer than [lastSeen] and not newer than the installed [current] build, newest first, at most [max]. */
    fun since(lastSeen: Int, current: Int, max: Int = 3): List<Release> =
        releases.filter { it.code > lastSeen && it.code <= current }.take(max)
}

@Composable
fun WhatsNewDialog(releases: List<Release>, onDismiss: () -> Unit) {
    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (releases.size == 1) "What's new in ${releases[0].name}" else "What's new") },
        text = {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                releases.forEach { r ->
                    if (releases.size > 1) Text("Version ${r.name}", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
                    r.notes.forEach { n ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("•", color = MaterialTheme.colorScheme.primary)
                            Text(n, fontSize = 13.sp)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Got it") } },
    )
}
