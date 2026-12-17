package com.example.core

import android.content.Context
import android.net.Uri
import com.example.core.db.Playlist
import com.example.core.db.PlaylistItem
import com.example.core.db.Recent
import com.example.core.db.SavedLink
import com.example.core.db.SavedStream
import com.example.core.settings.Settings
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Export / import of settings, playlists, recents and streams as one JSON file. Lock code and secret word are never exported. */
class Backup(private val context: Context, private val repo: Repository) {
    private val gson = Gson()
    private val dao get() = repo.db.dao()

    private class Bundle(
        val version: Int = 1,
        val settings: Settings,
        val playlists: List<Playlist>,
        val items: List<PlaylistItem>,
        val recents: List<Recent>,
        val streams: List<SavedStream>,
        val links: List<SavedLink>? = null,   // older backups do not have it
    )

    suspend fun export(target: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            repo.settings.flush()
            val safe = repo.settings.current.copy(lockHash = "", lockSalt = "", secretHash = "", secretSalt = "", wrongAttempts = 0, fingerprint = false, subdlKey = "")
            val bundle = Bundle(1, safe, dao.allPlaylists(), dao.allItems(), dao.allRecents(), dao.allStreams(), dao.allLinks())
            context.contentResolver.openOutputStream(target, "wt")!!.bufferedWriter().use { it.write(gson.toJson(bundle)) }
            true
        }.getOrDefault(false)
    }

    suspend fun import(source: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val text = context.contentResolver.openInputStream(source)!!.bufferedReader().use { it.readText() }
            val b = gson.fromJson(text, Bundle::class.java) ?: return@runCatching false
            val keepSecurity = repo.settings.current
            repo.settings.update {
                b.settings.copy(
                    lockHash = keepSecurity.lockHash, lockSalt = keepSecurity.lockSalt,
                    secretHash = keepSecurity.secretHash, secretSalt = keepSecurity.secretSalt,
                    wrongAttempts = keepSecurity.wrongAttempts, fingerprint = keepSecurity.fingerprint, subdlKey = keepSecurity.subdlKey,
                )
            }
            val existing = dao.allPlaylists()
            for (p in b.playlists.filter { it.kind != 1 }) { // kind 1 was the removed TV playlist
                val mine = existing.firstOrNull { it.name.equals(p.name, true) && it.kind == p.kind }
                val id = mine?.id ?: dao.insertPlaylist(p.copy(id = 0))
                dao.addItems(id, b.items.filter { it.playlistId == p.id })
            }
            dao.putRecents(b.recents)
            repo.reloadProgress()
            dao.putStreams(b.streams)
            b.links?.let { dao.putLinks(it) }
            true
        }.getOrDefault(false)
    }
}
