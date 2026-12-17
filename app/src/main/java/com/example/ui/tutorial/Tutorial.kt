package com.example.ui.tutorial

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.common.Icon
import com.example.ui.permissions.PermissionState
import kotlin.math.absoluteValue
import kotlinx.coroutines.launch

private class Point(val icon: ImageVector, val title: String, val text: String)

private class Step(val icon: ImageVector, val title: String, val lead: String, val points: List<Point> = emptyList(), val permissions: Boolean = false)

private val Steps = listOf(
    Step(
        Icons.Rounded.PlayCircle, "Welcome to SK Player",
        "A quick tour of everything that matters. It takes about a minute, and at the end we ask for the permissions the app needs. While you read, the app is already getting your library ready in the background.",
        listOf(
            Point(Icons.Rounded.VideoLibrary, "Your videos, found automatically", "Every video on the phone shows up without any set-up."),
            Point(Icons.Rounded.BatterySaver, "Made to be light", "Nothing runs in the background while the app is closed, and heavy work waits while you scroll."),
        ),
    ),
    Step(
        Icons.Rounded.VideoLibrary, "Your library",
        "The Local tab lists all your videos, newest first.",
        listOf(
            Point(Icons.Rounded.AutoAwesome, "The dot means new", "A small dot on a video, or on a folder, means it came to the phone recently and you have not played it yet. It disappears after you open it."),
            Point(Icons.Rounded.PlayCircle, "Resume where you stopped", "A thin line under a thumbnail shows how far you watched. Videos longer than 5 minutes continue from that point."),
            Point(Icons.Rounded.Tune, "The three dots on a video", "Play, add to a playlist, extract the audio, rename, hide, share, details or delete."),
        ),
    ),
    Step(
        Icons.Rounded.Folder, "Folders, Favourites and Playlists",
        "The Folders tab groups your videos by folder. A small bar above the bottom bar switches between Folders, Playlists and Network.",
        listOf(
            Point(Icons.Rounded.Favorite, "Favourites folder", "It is the first folder in the list. Tap the heart in the player to add a video to it."),
            Point(Icons.Rounded.Folder, "Rearrange and sort", "Use Rearrange to put folders in your own order. Inside a folder, the sort button in the top bar sorts by date, title or size."),
            Point(Icons.Rounded.Wifi, "Network streams", "Play a link from the internet, save channels to a playlist, or let the app find series and make playlists for you."),
        ),
    ),
    Step(
        Icons.Rounded.SelectAll, "Select many videos",
        "Press and hold a video to start selecting.",
        listOf(
            Point(Icons.Rounded.SelectAll, "The top bar changes", "While you select, the top bar shows close, how many are selected, select all, and the actions button."),
            Point(Icons.Rounded.Tune, "Actions for all at once", "Add to a playlist, extract audio, hide, share or delete every selected video in one go. Tap close or press back to stop."),
        ),
    ),
    Step(
        Icons.Rounded.Search, "The glass top bar",
        "The top bar floats like glass above your videos, with the same look as the bottom bar.",
        listOf(
            Point(Icons.Rounded.Search, "Search", "Tap the magnifier to search video names on the Local tab, or folders and videos on the Folders tab."),
            Point(Icons.Rounded.History, "History and streams", "History shows what you played recently. The Wi-Fi icon opens a network link."),
            Point(Icons.Rounded.Folder, "Inside a folder", "The bar turns into a back arrow, the folder name and a sort button."),
        ),
    ),
    Step(
        Icons.Rounded.LinearScale, "The floating bottom bar",
        "Local, Folders, Statuses, and Settings at the right end.",
        listOf(
            Point(Icons.Rounded.Settings, "Settings", "They are grouped into clear categories. Open one to see only what belongs to it."),
            Point(Icons.Rounded.BlurOn, "Make the bar yours", "In Settings, Navigation bar, change blur, transparency, distance from the bottom and width."),
            Point(Icons.Rounded.TouchApp, "Swipe between tabs", "Swipe left or right on the screen to move between tabs. You can turn this off in Settings."),
        ),
    ),
    Step(
        Icons.Rounded.TouchApp, "Player gestures",
        "Everything you can do with your fingers while a video plays.",
        listOf(
            Point(Icons.Rounded.TouchApp, "Swipe up or down", "Left side: brightness. Keep swiping down at 0% and it switches to automatic brightness. Right side: volume."),
            Point(Icons.Rounded.PlayCircle, "Seek", "Swipe sideways to move through the video, or double tap the left or right side to jump."),
            Point(Icons.Rounded.AutoAwesome, "Hold and pinch", "Hold your finger on the screen to play faster until you let go. Pinch to zoom the picture."),
        ),
    ),
    Step(
        Icons.Rounded.Tune, "Player controls",
        "Tap the screen to show the controls.",
        listOf(
            Point(Icons.Rounded.Tune, "Top row", "Audio and subtitle tracks, the equalizer, the heart for favourites, and More."),
            Point(Icons.Rounded.PlayCircle, "Bottom row", "Lock the screen, speed, filters, the queue and auto play next, rotate, resize and picture in picture."),
            Point(Icons.Rounded.Search, "Preview while you scrub", "Drag the seek bar to see a small picture of that moment. Streams have no preview."),
        ),
    ),
    Step(
        Icons.Rounded.Subtitles, "Find subtitles",
        "In the player: More, then Subtitles.",
        listOf(
            Point(Icons.Rounded.Search, "Search bar", "The video's name is already typed in. Tap the magnifier button at the end of the bar to search for subtitles."),
            Point(Icons.Rounded.TouchApp, "Press and hold to search the web", "Press and hold the magnifier button to search the whole web for a subtitle file instead."),
            Point(Icons.Rounded.Tune, "Choose a language first", "Tap the Language row to open the list. If you search before choosing one, the list opens by itself and a message reminds you."),
            Point(Icons.Rounded.Lock, "Your own API key", "You get 10 free searches a day. For unlimited searches paste your own free SubDL key in the box at the bottom and tap send. Your key stays visible there so you can check or change it."),
        ),
    ),
    Step(
        Icons.Rounded.Palette, "Make it look yours",
        "Settings, then Appearance.",
        listOf(
            Point(Icons.Rounded.Palette, "Theme type", "Day, Dark or AMOLED. AMOLED uses true black and saves battery on OLED screens."),
            Point(Icons.Rounded.AutoAwesome, "Colours", "Use the app colours, Material You (from your phone wallpaper), or colours taken from the photo you choose as app background."),
            Point(Icons.Rounded.BlurOn, "Glass pop-ups", "Menus and settings blur the app behind them. You can change the strength or turn it off."),
        ),
    ),
    Step(
        Icons.Rounded.Lock, "Privacy and extras",
        "Keep some things to yourself.",
        listOf(
            Point(Icons.Rounded.VisibilityOff, "Hidden videos", "Hide a video from its menu. Swipe down with two fingers on the main screen to see hidden videos."),
            Point(Icons.Rounded.Lock, "App lock", "Set a code, a secret key and fingerprint in Settings, Security."),
            Point(Icons.Rounded.Storage, "Statuses", "The Statuses tab shows WhatsApp statuses so you can save the ones you like."),
        ),
    ),
    Step(
        Icons.Rounded.BatterySaver, "Light on your battery",
        "SK Player is built to use as little power as possible.",
        listOf(
            Point(Icons.Rounded.BlurOn, "Blur only when needed", "Pop-up blur works only while a pop-up is open. The bottom bar blur pauses by itself in battery saver."),
            Point(Icons.Rounded.Storage, "Work in quiet moments", "Scanning and thumbnails wait until you stop scrolling, and run one at a time."),
            Point(Icons.Rounded.Palette, "Tip", "AMOLED theme and a low blur setting save the most power."),
        ),
    ),
    Step(
        Icons.Rounded.Lock, "Allow access",
        "SK Player needs your permission to work. You can change these later in the phone settings.",
        permissions = true,
    ),
)

/**
 * The first-run tour. Full screen, swipeable, with a Skip button; the last page asks for the permissions.
 * The app builds its library behind it, so it is ready when the tour ends.
 */
@Composable
fun TutorialOverlay(perms: PermissionState, requestRuntime: () -> Unit, onFinish: () -> Unit) {
    val pager = rememberPagerState { Steps.size }
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val last = pager.currentPage == Steps.lastIndex
    BackHandler { if (pager.currentPage > 0) scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } else onFinish() }

    Box(
        Modifier.fillMaxSize().background(scheme.background)
            .background(Brush.verticalGradient(listOf(scheme.primary.copy(alpha = 0.28f), Color.Transparent, scheme.tertiary.copy(alpha = 0.16f))))
            .pointerInput(Unit) { detectTapGestures { } }   // nothing behind the tour can be touched
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("${pager.currentPage + 1} / ${Steps.size}", Modifier.padding(start = 8.dp), color = scheme.onSurfaceVariant, fontSize = 13.sp)
                if (!last) TextButton(onFinish) { Text("Skip") }
            }
            HorizontalPager(pager, Modifier.weight(1f)) { page ->
                val offset = ((pager.currentPage - page) + pager.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
                Column(
                    Modifier.fillMaxSize().graphicsLayer { alpha = 1f - offset * 0.6f; translationX = 0f }
                        .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val step = Steps[page]
                    Spacer(Modifier.height(12.dp))
                    GlassBadge(step.icon, Modifier.graphicsLayer { scaleX = 1f - offset * 0.25f; scaleY = 1f - offset * 0.25f })
                    Text(step.title, Modifier.padding(top = 20.dp), fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Text(step.lead, Modifier.padding(top = 10.dp), fontSize = 15.sp, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(18.dp))
                    if (step.permissions) PermissionCards(perms, requestRuntime)
                    else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { step.points.forEach { PointCard(it) } }
                    Spacer(Modifier.height(16.dp))
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    repeat(Steps.size) { i ->
                        Box(
                            Modifier.size(if (i == pager.currentPage) 18.dp else 7.dp, 7.dp).clip(CircleShape)
                                .background(if (i == pager.currentPage) scheme.primary else scheme.onSurface.copy(alpha = 0.25f))
                        )
                    }
                }
                Button({ if (last) onFinish() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }) { Text(if (last) "Start" else "Next") }
            }
        }
    }
}

/** A large round glass badge holding the icon of the page. */
@Composable
private fun GlassBadge(icon: ImageVector, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier.size(104.dp).clip(CircleShape)
            .background(Brush.linearGradient(listOf(scheme.primary.copy(alpha = 0.35f), scheme.primary.copy(alpha = 0.10f))))
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.08f))), CircleShape),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(52.dp), tint = scheme.onSurface) }
}

@Composable
private fun PointCard(p: Point) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(scheme.surfaceVariant.copy(alpha = 0.55f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(20.dp)).padding(14.dp),
        verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(scheme.primary.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) { Icon(p.icon, null, tint = scheme.primary) }
        Column(Modifier.weight(1f)) {
            Text(p.title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text(p.text, Modifier.padding(top = 2.dp), fontSize = 13.sp, color = scheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PermissionCards(perms: PermissionState, requestRuntime: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PermissionCard(
            Icons.Rounded.VideoLibrary, "Videos, photos and notifications",
            "Needed to find your videos and show their pictures. Notifications are used only for the playback notification.",
            perms.media, "Allow", requestRuntime,
        )
        PermissionCard(
            Icons.Rounded.Storage, "All files access",
            "Needed to rename, delete and hide your videos, and to read WhatsApp statuses. Android opens a settings page where you switch it on.",
            perms.allFiles, "Open settings", { perms.openAllFilesSettings() },
        )
        Text(
            if (perms.media) "Great. Your library is being prepared in the background." else "You can also allow these later. Without access the app cannot show your videos.",
            fontSize = 13.sp, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun PermissionCard(icon: ImageVector, title: String, text: String, granted: Boolean, action: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(scheme.surfaceVariant.copy(alpha = 0.55f))
            .border(1.dp, if (granted) scheme.primary.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.10f), RoundedCornerShape(20.dp)).padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null, Modifier.size(28.dp), tint = scheme.primary)
            Text(title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Icon(if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, if (granted) "Allowed" else "Not allowed yet", tint = if (granted) scheme.primary else scheme.onSurfaceVariant)
        }
        Text(text, Modifier.padding(top = 6.dp), fontSize = 13.sp, color = scheme.onSurfaceVariant)
        if (!granted) FilledTonalButton(onClick, Modifier.padding(top = 10.dp)) { Text(action) }
    }
}
