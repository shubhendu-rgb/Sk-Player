package com.example.core.section

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.Repository
import com.example.core.db.HiddenVideo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Created only when the Hidden Videos screen opens, so it costs nothing the rest of the time. */
class HiddenViewModel(private val repo: Repository) : ViewModel() {
    private val _items = MutableStateFlow<List<HiddenVideo>>(emptyList())
    val items: StateFlow<List<HiddenVideo>> = _items.asStateFlow()

    init { reload() }

    fun reload() { viewModelScope.launch { _items.value = repo.hiddenVideos() } }

    fun unhide(h: HiddenVideo, done: (Boolean) -> Unit = {}) {
        viewModelScope.launch { val ok = repo.files.unhide(h); reload(); done(ok) }
    }
}
