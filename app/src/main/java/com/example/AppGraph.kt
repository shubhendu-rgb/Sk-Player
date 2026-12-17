package com.example

import android.app.Application
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.example.core.Backup
import com.example.core.Repository
import com.example.core.db.AppDb
import com.example.core.media.Thumbs
import com.example.core.playback.PlaybackViewModel
import com.example.core.section.HiddenViewModel
import com.example.core.section.LibraryViewModel
import com.example.core.section.PlaylistViewModel
import com.example.core.section.StatusViewModel
import com.example.core.settings.SettingsStore

/** Everything is created lazily: a part of the app that is never opened is never built. */
class AppGraph(private val app: Application) {
    val settings by lazy { SettingsStore(app) }
    val db by lazy { AppDb.create(app) }
    val repository by lazy { Repository(app, db, settings) }
    val backup by lazy { Backup(app, repository) }
    val channelLoader by lazy { com.example.core.network.ChannelLoader(app) }
}

class SkApplication : Application(), ImageLoaderFactory {
    val graph by lazy { AppGraph(this) }
    override fun newImageLoader(): ImageLoader = Thumbs.imageLoader(this)
}

val Context.graph: AppGraph get() = (applicationContext as SkApplication).graph

/** One factory for every screen-level view model. */
class VmFactory(private val g: AppGraph) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when (modelClass) {
        LibraryViewModel::class.java -> LibraryViewModel(g.repository)
        StatusViewModel::class.java -> StatusViewModel(g.repository)
        PlaylistViewModel::class.java -> PlaylistViewModel(g.repository, g.channelLoader)
        HiddenViewModel::class.java -> HiddenViewModel(g.repository)
        PlaybackViewModel::class.java -> PlaybackViewModel(g.repository)
        else -> error("Unknown ViewModel ${modelClass.name}")
    } as T
}
