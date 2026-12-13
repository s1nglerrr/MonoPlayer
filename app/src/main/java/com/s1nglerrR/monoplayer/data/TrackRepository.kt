package com.s1nglerrR.monoplayer.data

import com.s1nglerrR.monoplayer.domain.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

@OptIn(FlowPreview::class)
@Singleton
class TrackRepository @Inject constructor(
    private val scanner: MediaStoreScanner,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    private val _tracks = MutableStateFlow<List<Track>>(emptyList())
    val tracks: StateFlow<List<Track>> = _tracks.asStateFlow()

    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    init {
        scope.launch {
            scanner.changes().debounce(500).collect { reload() }
        }
    }

    /** Вызывается при каждом входе в приложение: перечитывает MediaStore и ищет новые файлы. */
    fun refresh() {
        scope.launch {
            reload()
            scanner.scanNewFiles(_tracks.value)
        }
    }

    private suspend fun reload() = mutex.withLock {
        _tracks.value = scanner.query()
        _loaded.value = true
    }
}
