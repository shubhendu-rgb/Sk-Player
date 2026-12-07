package com.example.ui.local

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.core.Video
import com.example.core.db.PlaylistSummary
import com.example.core.formatDuration
import com.example.core.formatSize
import com.example.core.formatTag
import com.example.ui.common.ActionRow
import com.example.ui.common.InfoDialog
import com.example.ui.common.TextInputDialog

fun shareVideos(context: android.content.Context, videos: List<Video>) {
    if (videos.isEmpty()) return
    val intent = if (videos.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, Uri.parse(videos[0].uri))
    else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(videos.map { Uri.parse(it.uri) }))
    intent.type = "video/*"; intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(intent, "Share videos").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
fun VideoDetailsDialog(v: Video, onDismiss: () -> Unit) = InfoDialog(
    "Video Details",
    listOf("Name" to v.title, "Path" to v.path, "Duration" to formatDuration(v.durationMs), "Size" to formatSize(v.sizeBytes), "Format" to formatTag(v.path, v.mime)),
    onDismiss
)

/** Choose an existing playlist or create a new list. */
@Composable
fun AddToPlaylistDialog(playlists: List<PlaylistSummary>, onPick: (Long) -> Unit, onCreate: (String) -> Unit, onDismiss: () -> Unit) {
    var creating by remember { mutableStateOf(false) }
    if (creating) { TextInputDialog("New List", hint = "Playlist name", confirm = "Create", onConfirm = onCreate, onDismiss = onDismiss); return }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("Add to playlist") },
        text = {
            LazyColumn(Modifier.heightIn(max = 320.dp)) {
                items(playlists, key = { it.id }) { p -> ActionRow(Icons.Rounded.PlaylistAdd, "${p.name}  (${p.itemCount})") { onPick(p.id); onDismiss() } }
            }
        },
        confirmButton = { TextButton({ creating = true }) { Text("New List") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoOptionsSheet(
    video: Video, onDismiss: () -> Unit,
    onPlay: () -> Unit, onRename: () -> Unit, onHide: () -> Unit, onDelete: () -> Unit,
    onShare: () -> Unit, onDetails: () -> Unit, onAddToPlaylist: () -> Unit, onExtractAudio: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 12.dp).padding(bottom = 24.dp)) {
            Text(video.title, Modifier.padding(12.dp), maxLines = 1)
            ActionRow(Icons.Rounded.PlayArrow, "Play") { onDismiss(); onPlay() }
            ActionRow(Icons.Rounded.PlaylistAdd, "Add to playlist") { onDismiss(); onAddToPlaylist() }
            ActionRow(Icons.Rounded.AudioFile, "Extract audio") { onDismiss(); onExtractAudio() }
            ActionRow(Icons.Rounded.Edit, "Rename") { onDismiss(); onRename() }
            ActionRow(Icons.Rounded.VisibilityOff, "Hide") { onDismiss(); onHide() }
            ActionRow(Icons.Rounded.Share, "Share") { onDismiss(); onShare() }
            ActionRow(Icons.Rounded.Info, "Details") { onDismiss(); onDetails() }
            ActionRow(Icons.Rounded.Delete, "Delete") { onDismiss(); onDelete() }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchActionSheet(
    count: Int, onDismiss: () -> Unit,
    onHide: () -> Unit, onDelete: () -> Unit, onExtractAudio: () -> Unit, onAddToPlaylist: () -> Unit, onShare: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 12.dp).padding(bottom = 24.dp)) {
            Text("$count selected", Modifier.padding(12.dp))
            ActionRow(Icons.Rounded.PlaylistAdd, "Add to playlist") { onDismiss(); onAddToPlaylist() }
            ActionRow(Icons.Rounded.AudioFile, "Extract audio") { onDismiss(); onExtractAudio() }
            ActionRow(Icons.Rounded.VisibilityOff, "Hide") { onDismiss(); onHide() }
            ActionRow(Icons.Rounded.Share, "Share") { onDismiss(); onShare() }
            ActionRow(Icons.Rounded.Delete, "Delete") { onDismiss(); onDelete() }
        }
    }
}

@Composable
fun ProgressDialog(title: String, detail: String) {
    AlertDialog(
        onDismissRequest = {}, title = { Text(title) },
        text = { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) { CircularProgressIndicator(); Text(detail) } },
        confirmButton = {},
    )
}
