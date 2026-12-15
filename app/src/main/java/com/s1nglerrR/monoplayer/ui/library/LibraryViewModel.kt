package com.s1nglerrR.monoplayer.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.s1nglerrR.monoplayer.data.MetadataReader
import com.s1nglerrR.monoplayer.data.SettingsStore
import com.s1nglerrR.monoplayer.data.TrackDetails
import com.s1nglerrR.monoplayer.data.TrackRepository
import com.s1nglerrR.monoplayer.domain.AppSettings
import com.s1nglerrR.monoplayer.domain.EqSettings
import com.s1nglerrR.monoplayer.domain.SortField
import com.s1nglerrR.monoplayer.domain.SortOption
import com.s1nglerrR.monoplayer.domain.ThemeMode
import com.s1nglerrR.monoplayer.domain.Track
import com.s1nglerrR.monoplayer.player.PlayerController
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.Collator
import javax.inject.Inject
import kotlin.math.pow

@OptIn(FlowPreview::class)
@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val repo: TrackRepository,
    private val settingsStore: SettingsStore,
    private val player: PlayerController,
    private val metadata: MetadataReader,
) : ViewModel() {

    val settings: StateFlow<AppSettings> =
        settingsStore.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val allTracks: StateFlow<List<Track>> = repo.tracks
    val loaded: StateFlow<Boolean> = repo.loaded
    val playerState = player.state
    val position = player.position

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val collator = Collator.getInstance().apply { strength = Collator.PRIMARY }

    companion object {
        /** Сколько треков показываем в ленте сразу; остальные подгружаются при прокрутке. */
        const val PAGE_SIZE = 20
    }

    private val _visibleCount = MutableStateFlow(PAGE_SIZE)

    /**
     * Полный отфильтрованный и отсортированный список.
     * Пересчитывается ТОЛЬКО когда изменилась библиотека, сортировка или поисковый запрос
     * — при прокрутке не трогается, иначе на слабых устройствах скролл лагал бы на полной сортировке.
     */
    private val _sorted: StateFlow<List<Track>> = combine(
        repo.tracks,
        settingsStore.settings.map { it.sort }.distinctUntilChanged(),
        _query.debounce { if (it.isEmpty()) 0L else 200L }.distinctUntilChanged(),
    ) { all, sort, q ->
        val filtered = if (q.isBlank()) all else all.filter { it.title.contains(q.trim(), ignoreCase = true) }
        filtered.sortedWith(comparator(sort))
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /**
     * Лента: отдаёт в UI только [_visibleCount] треков из уже отсортированного списка,
     * которые увеличиваются по мере прокрутки — cheap-операция, без фильтрации и сортировки.
     */
    val tracks: StateFlow<List<Track>> = combine(_sorted, _visibleCount) { all, visible ->
        if (all.size <= visible) all else all.subList(0, visible)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Есть ли ещё треки за пределами загруженной пачки. */
    val hasMore: StateFlow<Boolean> = combine(_sorted, _visibleCount) { all, visible ->
        all.size > visible
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** При прокрутке ленты открывает следующую пачку по [PAGE_SIZE] треков. */
    fun onItemsAppended(lastLoadedIndex: Int) {
        val all = _sorted.value
        if (all.isEmpty()) return
        if (lastLoadedIndex + 1 >= all.size) return
        val target = ((lastLoadedIndex / PAGE_SIZE) + 2) * PAGE_SIZE
        if (target > _visibleCount.value) _visibleCount.value = target.coerceAtMost(all.size)
    }

    val currentTrack: StateFlow<Track?> = combine(player.state, _sorted) { s, list ->
        s.currentId?.let { id -> list.firstOrNull { it.id == id } }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _detailId = MutableStateFlow<Long?>(null)
    val detailTrack: StateFlow<Track?> = combine(_detailId, _sorted) { id, list ->
        id?.let { i -> list.firstOrNull { it.id == i } }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Открытая страница следует за реально играющим треком (кнопки «дальше»/«назад» и автопереход). */
    init {
        viewModelScope.launch {
            player.state.collect { s ->
                if (_detailId.value != null && s.currentId != null && s.currentId != _detailId.value) {
                    _detailId.value = s.currentId
                }
            }
        }
    }

    init {
        viewModelScope.launch {
            player.state.first { it.connected }
            val s = settingsStore.settings.first()
            // Ждём пока отсортированный список наполнится (первый эмит stateIn приходит сразу, поэтому
            // ждём именно непустой — если библиотека уже загружена, это произойдёт мгновенно)
            val all = _sorted.first { it.isNotEmpty() }
            player.restoreIfEmpty(all, s.lastTrackId, s.lastPositionMs)
        }
    }

    private fun comparator(sort: SortOption): Comparator<Track> {
        val byTitle = Comparator<Track> { a, b -> collator.compare(a.title, b.title) }
        val base: Comparator<Track> = when (sort.field) {
            SortField.DATE_ADDED -> compareBy<Track> { it.dateAddedSec }
            SortField.DURATION -> compareBy<Track> { it.durationMs }
            SortField.TITLE -> byTitle
            SortField.ARTIST -> Comparator<Track> { a, b -> collator.compare(a.artist, b.artist) }
                .thenComparing(byTitle)
        }
        return if (sort.ascending) base else base.reversed()
    }

    // ---- действия ----
    fun refresh() = repo.refresh()

    fun setQuery(q: String) { _query.value = q }

    fun setTheme(mode: ThemeMode) {
        viewModelScope.launch { settingsStore.setTheme(mode) }
    }

    fun cycleTheme() {
        val next = when (settings.value.theme) {
            ThemeMode.SYSTEM -> ThemeMode.LIGHT
            ThemeMode.LIGHT -> ThemeMode.DARK
            ThemeMode.DARK -> ThemeMode.SYSTEM
        }
        setTheme(next)
    }

    fun onSortSelected(field: SortField) {
        val cur = settings.value.sort
        val new = if (cur.field == field) cur.copy(ascending = !cur.ascending)
        else SortOption(field, ascending = field == SortField.TITLE || field == SortField.ARTIST)
        viewModelScope.launch { settingsStore.setSort(new) }
    }

    fun onTrackClick(track: Track) {
        if (player.state.value.currentId == track.id) {
            player.togglePlay()
        } else {
            val list = _sorted.value.ifEmpty { tracks.value }
            player.playQueue(list, list.indexOfFirst { it.id == track.id }.coerceAtLeast(0))
        }
    }

    fun openDetail(id: Long) { _detailId.value = id }
    fun closeDetail() {
        _detailId.value = null
        _eqOpen.value = false
    }

    private val _eqOpen = MutableStateFlow(false)
    val eqOpen: StateFlow<Boolean> = _eqOpen.asStateFlow()
    fun openEq() { _eqOpen.value = true }
    fun closeEq() { _eqOpen.value = false }

    /** Вызывается после успешного удаления файла с устройства. */
    fun onTrackDeleted(track: Track) {
        closeDetail()
        player.removeTrack(track.id)
        repo.refresh()
    }

    fun togglePlay() = player.togglePlay()
    fun next() = player.next()
    fun previous() = player.previous()
    fun seekTo(ms: Long) = player.seekTo(ms)
    fun toggleShuffle() = player.toggleShuffle()
    fun cycleRepeat() = player.cycleRepeat()

    /** Включает/выключает игнорирование кнопок наушников. */
    fun toggleIgnoreHeadset() {
        val new = !settings.value.ignoreHeadsetButtons
        player.setIgnoreHeadsetButtons(new)
        viewModelScope.launch { settingsStore.setIgnoreHeadsetButtons(new) }
    }

    suspend fun readDetails(track: Track): TrackDetails = metadata.read(track)

    fun setTempoPitch(tempo: Float, semitones: Float, linked: Boolean, save: Boolean) {
        applyParams(tempo, semitones, linked)
        if (save) viewModelScope.launch { settingsStore.setTempoPitch(tempo, semitones, linked) }
    }

    fun setEq(eq: EqSettings, save: Boolean) {
        player.setEq(eq)
        if (save) viewModelScope.launch { settingsStore.setEq(eq) }
    }

    private fun applyParams(tempo: Float, semitones: Float, linked: Boolean) {
        val pitch = if (linked) tempo else 2f.pow(semitones / 12f)
        player.setTempoPitch(tempo, pitch)
    }
}
