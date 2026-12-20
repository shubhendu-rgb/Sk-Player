package com.example.ui.about

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import com.example.ui.common.GlassAlertDialog
import com.example.ui.common.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.widget.Toast
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val REPO = "shubhendu-rgb/Sk-Player"
private const val DEVELOPER = "shubhendu-rgb"

class UpdateInfo(val version: String, val url: String, val notes: String, val isNewer: Boolean)

fun currentVersionCode(context: Context): Int =
    runCatching { androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0)).toInt() }.getOrDefault(0)

fun currentVersion(context: Context): String =
    runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "0.0"

private fun newer(current: String, latest: String): Boolean {
    val a = current.split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
    val b = latest.split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
    for (i in 0 until maxOf(a.size, b.size)) {
        val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
        if (y != x) return y > x
    }
    return false
}

/** Asks GitHub for the latest release. Called once at launch, or when the user taps "Check for updates". */
/** Latest GitHub release, whether or not it is newer than this app. Null when it cannot be loaded. */
suspend fun fetchLatestRelease(context: Context): UpdateInfo? = withContext(Dispatchers.IO) {
    runCatching {
        val c = URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection
        c.connectTimeout = 6000; c.readTimeout = 6000
        c.setRequestProperty("Accept", "application/vnd.github.v3+json")
        if (c.responseCode != HttpURLConnection.HTTP_OK) return@runCatching null
        val json = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
        val tag = json.getString("tag_name").trim().trimStart('v', 'V')
        UpdateInfo(tag, json.getString("html_url"), cleanNotes(json.optString("body", "")), newer(currentVersion(context), tag))
    }.getOrNull()
}

/** Used at launch: only returns a release that is newer than the installed app. */
suspend fun checkForUpdate(context: Context): UpdateInfo? = fetchLatestRelease(context)?.takeIf { it.isNewer }

/** Release notes are Markdown; show them as plain readable text. */
private fun cleanNotes(raw: String): String {
    val lines = raw.replace("\r", "").lines().map { l ->
        l.trim().trimStart('#').trim().replace("**", "").replace("__", "").replace("`", "")
            .let { if (it.startsWith("- ") || it.startsWith("* ")) "•  " + it.drop(2) else it }
    }
    return lines.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim().ifEmpty { "Bug fixes and improvements." }
}

/** "Update Available" when a newer version exists, otherwise "What's new" with the latest release notes. */
@Composable
fun UpdateDialog(info: UpdateInfo, onLater: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    fun openPage() = context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    GlassAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (info.isNewer) "Update Available" else "What's new") },
        text = {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (info.isNewer) "Version ${info.version} is available. You have ${currentVersion(context)}."
                    else "You are on the latest version (${currentVersion(context)}).",
                    fontWeight = FontWeight.SemiBold, fontSize = 14.sp
                )
                Text("Changes in v${info.version}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(info.notes, fontSize = 13.sp)
            }
        },
        confirmButton = { TextButton({ openPage(); onDismiss() }) { Text(if (info.isNewer) "Download" else "View on GitHub") } },
        dismissButton = { TextButton({ if (info.isNewer) onLater(); onDismiss() }) { Text(if (info.isNewer) "Later" else "Close") } },
    )
}

/** Developer's GitHub picture, with the bundled photo shown first and when offline. */
@Composable
fun DeveloperAvatar(size: Dp, modifier: Modifier = Modifier) {
    val fallback = painterResource(R.drawable.img_dev_profile_circular_1780657862688)
    AsyncImage(
        model = "https://github.com/$DEVELOPER.png?size=256", contentDescription = "Developer", placeholder = fallback, error = fallback,
        contentScale = ContentScale.Crop, modifier = modifier.size(size).clip(CircleShape)
    )
}

private const val INSTAGRAM = "https://www.instagram.com/chintu_001.sk?srtk=ZDNlZDc0MzIxNw=="
private const val FACEBOOK = "https://www.facebook.com/profile.php?id=100073802618750"
private const val SUPPORT_EMAIL = "skyhelp12by7@gmail.com"
private const val GITHUB = "https://github.com/$DEVELOPER"

private fun openLink(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { Toast.makeText(context, "No app found to open this link", Toast.LENGTH_SHORT).show() }
}

private fun sendSupportMail(context: Context) {
    val mail = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$SUPPORT_EMAIL")).putExtra(Intent.EXTRA_SUBJECT, "Sk Player support").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(mail) }.onFailure { Toast.makeText(context, "No email app found. Write to $SUPPORT_EMAIL", Toast.LENGTH_LONG).show() }
}

@Composable
private fun LinkChip(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.2f)).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(18.dp))
        Text(label, color = Color.White, fontSize = 13.sp)
    }
}

/**
 * Developer card. The whole portrait is the card background: the card has exactly the photo's own
 * proportions (768 x 1376), so nothing is cropped. Text and links sit on a dark fade at the bottom.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AboutDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val aspect = 768f / 1376f
    val cfg = LocalConfiguration.current
    val widthDp = minOf(cfg.screenWidthDp * 0.92f, cfg.screenHeightDp * 0.9f * aspect)
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.width(widthDp.dp).aspectRatio(aspect).clip(RoundedCornerShape(24.dp)).background(Color.Black)) {
            Image(painterResource(R.drawable.dev_photo_1780656123513), "Developer portrait", Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color.Transparent, 0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.9f))))
            IconButton(onDismiss, Modifier.align(Alignment.TopEnd).padding(4.dp)) { Icon(Icons.Rounded.Close, "Close", tint = Color.White) }
            Column(Modifier.align(Alignment.BottomCenter).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Image(painterResource(R.drawable.sk_player_icon_1781932090269), null, Modifier.size(48.dp).clip(CircleShape))
                Text("Sk Player", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("Version ${currentVersion(context)}${if (com.example.BuildConfig.FLAVOR == "lite") " (Lite)" else ""}", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
                Text("Developed by $DEVELOPER", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("Support: $SUPPORT_EMAIL", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
                FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LinkChip(Icons.Rounded.PhotoCamera, "Instagram") { openLink(context, INSTAGRAM) }
                    LinkChip(Icons.Rounded.ThumbUp, "Facebook") { openLink(context, FACEBOOK) }
                    LinkChip(Icons.Rounded.Email, "Support Gmail") { sendSupportMail(context) }
                    LinkChip(Icons.Rounded.Code, "GitHub") { openLink(context, GITHUB) }
                }
            }
        }
    }
}
