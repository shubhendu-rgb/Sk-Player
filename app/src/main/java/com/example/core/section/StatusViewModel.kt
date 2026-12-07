package com.example.core.section

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.Repository
import com.example.core.Status
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class StatusFilter { ALL, PHOTOS, VIDEOS }

/** Scans only when the Statuses tab asks for it (see [load]); nothing runs in the background. */
class StatusViewModel(private val repo: Repository) : ViewModel() {
    private val _all = MutableStateFlow<List<Status>>(emptyList())
    private val _filter = MutableStateFlow(StatusFilter.ALL)
    private val _loading = MutableStateFlow(false)
    private val _visible = MutableStateFlow<List<Status>>(emptyList())

    val filter: StateFlow<StatusFilter> = _filter.asStateFlow()
    val loading: StateFlow<Boolean> = _loading.asStateFlow()
    val statuses: StateFlow<List<Status>> = _visible.asStateFlow()

    private var loadedOnce = false

    /** Call when the tab becomes visible. [force] is for the refresh button. */
    fun load(force: Boolean = false) {
        if (loadedOnce && !force) return
        loadedOnce = true
        viewModelScope.launch {
            _loading.value = true
            _all.value = repo.scanStatuses()
            applyFilter()
            _loading.value = false
        }
    }

    fun setFilter(f: StatusFilter) { _filter.value = f; applyFilter() }

    private fun applyFilter() {
        _visible.value = when (_filter.value) {
            StatusFilter.ALL -> _all.value
            StatusFilter.PHOTOS -> _all.value.filter { !it.isVideo }
            StatusFilter.VIDEOS -> _all.value.filter { it.isVideo }
        }
    }

    fun save(s: Status, done: (Boolean) -> Unit) = op(done) { repo.files.saveStatus(s) }
    fun rename(s: Status, name: String, done: (Boolean) -> Unit) = op(done) { repo.files.renameStatus(s, name) }
    fun delete(s: Status, done: (Boolean) -> Unit) = op(done) { repo.files.deleteStatus(s) }

    private fun op(done: (Boolean) -> Unit, block: suspend () -> Boolean) {
        viewModelScope.launch {
            val ok = block()
            if (ok) load(force = true)
            done(ok)
        }
    }
}
