package com.example.ui.status

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.PlayItem
import com.example.core.Status
import com.example.core.formatSize
import com.example.core.section.StatusFilter
import com.example.core.section.StatusViewModel
import com.example.core.settings.Settings
import com.example.ui.common.ActionRow
import com.example.ui.common.ConfirmDialog
import com.example.ui.common.EmptyState
import com.example.ui.common.TextInputDialog
import com.example.ui.common.combinedClickableCompat
import com.example.ui.common.Thumb
import com.example.ui.permissions.PermissionBanner
import com.example.ui.permissions.PermissionState

/** Scans only while this tab is on screen: the scan starts in LaunchedEffect and never runs in the background. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusTab(
    vm: StatusViewModel, settings: Settings, perms: PermissionState, requestRuntime: () -> Unit,
    reloadKey: Int, showInfo: Boolean, onInfoDismiss: () -> Unit,
    onPickFolder: (String) -> Unit, onPlayVideo: (PlayItem) -> Unit,
) {
    val context = LocalContext.current
    val list by vm.statuses.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    var menuFor by remember { mutableStateOf<Status?>(null) }
    var previewImage by remember { mutableStateOf<Status?>(null) }
    var renameFor by remember { mutableStateOf<Status?>(null) }
    var deleteFor by remember { mutableStateOf<Status?>(null) }

    LaunchedEffect(Unit) { vm.load() }
    // after the user returns from WhatsApp, look for the statuses they just viewed
    var openedWhatsApp by remember { mutableStateOf(false) }
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME && openedWhatsApp) { openedWhatsApp = false; vm.load(force = true) }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(reloadKey) { if (reloadKey > 0) vm.load(force = true) }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            onPickFolder(uri.toString()); vm.load(force = true)
        }
    }
    fun toast(t: String) = Toast.makeText(context, t, Toast.LENGTH_SHORT).show()
    fun open(s: Status) = if (s.isVideo) onPlayVideo(PlayItem("st${s.uri}", s.name, s.uri)) else previewImage = s

    Column(Modifier.fillMaxSize()) {
        PermissionBanner(perms, requestRuntime)
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(filter == StatusFilter.ALL, { vm.setFilter(StatusFilter.ALL) }, { Text("All Updates") })
            FilterChip(filter == StatusFilter.PHOTOS, { vm.setFilter(StatusFilter.PHOTOS) }, { Text("Photos") })
            FilterChip(filter == StatusFilter.VIDEOS, { vm.setFilter(StatusFilter.VIDEOS) }, { Text("Videos") })
        }
        when {
            list.isEmpty() && loading -> EmptyState(Icons.Rounded.PhotoLibrary, "Scanning statuses...")
            list.isEmpty() -> EmptyState(Icons.Rounded.PhotoLibrary, "No statuses found", "Open WhatsApp and view a status. Come back here and your statuses will show up.", "View statuses") {
                val pm = context.packageManager
                val launch = pm.getLaunchIntentForPackage("com.whatsapp") ?: pm.getLaunchIntentForPackage("com.whatsapp.w4b")
                if (launch != null) { openedWhatsApp = true; context.startActivity(launch.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                else toast("WhatsApp is not installed on this phone")
            }
            else -> LazyVerticalGrid(
                GridCells.Fixed(3), Modifier.fillMaxSize(), state = com.example.ui.common.rememberTrackedGridState(), contentPadding = PaddingValues(12.dp, 8.dp, 12.dp, com.example.ui.common.LocalBottomPad.current),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(list, key = { it.uri }) { s ->
                    Box(Modifier.aspectRatio(1f).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceVariant)
                        .combinedClick(onClick = { open(s) }, onLongClick = { menuFor = s })) {
                        if (s.isVideo) { Thumb(s.uri, Modifier.fillMaxSize()); Icon(Icons.Rounded.PlayCircle, null, Modifier.align(Alignment.Center).size(32.dp), tint = Color.White) }
                        else AsyncImage(s.uri, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        if (s.isSaved) Icon(Icons.Rounded.CheckCircle, "Saved", Modifier.align(Alignment.TopEnd).padding(4.dp).size(20.dp), tint = Color(0xFF66BB6A))
                        IconButton({ menuFor = s }, Modifier.align(Alignment.BottomEnd).size(32.dp)) { Icon(Icons.Rounded.Download, "Options", tint = Color.White) }
                    }
                }
            }
        }
    }

    menuFor?.let { s ->
        ModalBottomSheet({ menuFor = null }) {
            Column(Modifier.padding(horizontal = 12.dp).padding(bottom = 24.dp)) {
                Text(s.name, Modifier.padding(12.dp), maxLines = 1)
                ActionRow(Icons.Rounded.Download, if (s.isSaved) "Saved to Gallery" else "Download to Storage") {
                    menuFor = null
                    if (!s.isSaved) vm.save(s) { ok -> toast(if (ok) "Saved to Gallery" else "Could not save") }
                }
                ActionRow(Icons.Rounded.Edit, "Rename") { menuFor = null; renameFor = s }
                ActionRow(Icons.Rounded.Delete, "Delete") { menuFor = null; deleteFor = s }
            }
        }
    }
    renameFor?.let { s -> TextInputDialog("Rename", s.name.substringBeforeLast('.'), confirm = "Rename", onConfirm = { vm.rename(s, it) { ok -> if (!ok) toast("Could not rename") } }, onDismiss = { renameFor = null }) }
    deleteFor?.let { s -> ConfirmDialog("Delete status", "Delete \"${s.name}\"?", "Delete", { vm.delete(s) { ok -> if (ok) com.example.ui.common.DeleteFeedback.play(context, settings) else toast("Could not delete") } }, { deleteFor = null }) }

    previewImage?.let { s ->
        Dialog({ previewImage = null }, DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                AsyncImage(s.uri, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ previewImage = null }) { Icon(Icons.Rounded.FullscreenExit, "Minimize Screen", tint = Color.White) }
                    Text(formatSize(s.sizeBytes), Modifier.weight(1f), color = Color.White, fontSize = 13.sp)
                    IconButton({ if (!s.isSaved) vm.save(s) { ok -> toast(if (ok) "Saved to Gallery" else "Could not save") } }) { Icon(if (s.isSaved) Icons.Rounded.CheckCircle else Icons.Rounded.Download, "Download", tint = Color.White) }
                }
            }
        }
    }
    if (showInfo) AlertDialog(
        onDismissRequest = onInfoDismiss, title = { Text("Status Saver") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Status Saver Folder Location", fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                Text("Default scanning path: Android/media/com.whatsapp/WhatsApp/Media/.Statuses (also WhatsApp Business and older WhatsApp/Media/.Statuses).", fontSize = 13.sp)
                Text("Saved statuses go to Movies/SkPlayer and Pictures/SkPlayer.", fontSize = 13.sp)
                if (settings.statusFolderUri != null) Text("Custom folder is set.", fontSize = 13.sp)
            }
        },
        confirmButton = { TextButton(onInfoDismiss) { Text("Close") } },
        dismissButton = { TextButton({ onInfoDismiss(); folderPicker.launch(null) }) { Icon(Icons.Rounded.FolderOpen, null); Text(" Choose folder") } },
    )
}

private fun Modifier.combinedClick(onClick: () -> Unit, onLongClick: () -> Unit): Modifier = combinedClickableCompat(onClick, onLongClick)
