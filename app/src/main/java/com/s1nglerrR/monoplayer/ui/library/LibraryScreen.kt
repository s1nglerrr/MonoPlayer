package com.s1nglerrR.monoplayer.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.s1nglerrR.monoplayer.R
import com.s1nglerrR.monoplayer.domain.SortField
import com.s1nglerrR.monoplayer.domain.ThemeMode
import com.s1nglerrR.monoplayer.domain.Track
import com.s1nglerrR.monoplayer.ui.components.Cover
import com.s1nglerrR.monoplayer.ui.formatDuration
import com.s1nglerrR.monoplayer.ui.player.MiniPlayer

@Composable
fun LibraryScreen(vm: LibraryViewModel) {
    val tracks by vm.tracks.collectAsStateWithLifecycle()
    val all by vm.allTracks.collectAsStateWithLifecycle()
    val loaded by vm.loaded.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val player by vm.playerState.collectAsStateWithLifecycle()
    val current by vm.currentTrack.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()

    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var showSort by remember { mutableStateOf(false) }

    BackHandler(enabled = searchOpen) {
        searchOpen = false
        vm.setQuery("")
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            LibraryTopBar(
                searchOpen = searchOpen,
                query = query,
                themeMode = settings.theme,
                onQuery = vm::setQuery,
                onToggleSearch = {
                    searchOpen = !searchOpen
                    if (!searchOpen) vm.setQuery("")
                },
                onSort = { showSort = true },
                onTheme = vm::cycleTheme,
                ignoreHeadset = settings.ignoreHeadsetButtons,
                onIgnoreHeadset = vm::toggleIgnoreHeadset,
            )
        },
        bottomBar = {
            current?.let { track ->
                // key = id трека: при переключении мини-плеер пересоздаётся,
                // иначе Cover и InternalState (прогресс) остаются от предыдущего трека
                key(track.id) {
                    MiniPlayer(
                        track = track,
                        isPlaying = player.isPlaying,
                        position = vm.position,
                        onClick = { vm.openDetail(track.id) },
                        onPlayPause = vm::togglePlay,
                        onPrevious = vm::previous,
                        onNext = vm::next,
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize()) {
            val listState = rememberLazyListState()
            // Подгрузка пачками по PAGE_SIZE: как только дотянулись до конца списка — открываем следующую пачку
            val lastLoadedIndex by remember {
                derivedStateOf { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            }
            LaunchedEffect(lastLoadedIndex, tracks.size) {
                vm.onItemsAppended(lastLoadedIndex)
            }
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    top = padding.calculateTopPadding() + 4.dp,
                    bottom = padding.calculateBottomPadding() + 8.dp,
                    start = 12.dp,
                    end = 12.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(tracks, key = { it.id }) { track ->
                    TrackItem(
                        track = track,
                        isCurrent = player.currentId == track.id,
                        isPlaying = player.isPlaying,
                        onClick = { vm.onTrackClick(track) },
                        onInfo = { vm.openDetail(track.id) },
                    )
                }
            }
            // Затемнение краёв: узкие градиентные полосы, наложенные НАД списком
            // только под topBar и mini-плеером — элементы плавно растворяются
            // в фоне темы (тьма в тёмной теме, свет в светлой).
            val bg = MaterialTheme.colorScheme.background
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(listOf(bg.copy(alpha = 0.9f), Color.Transparent))
                    ),
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, bg.copy(alpha = 0.9f)))
                    ),
            )
            if (loaded && tracks.isEmpty()) {
                if (all.isEmpty()) {
                    EmptyState(stringResource(R.string.empty_library), stringResource(R.string.empty_library_hint))
                } else {
                    EmptyState(stringResource(R.string.no_results), null)
                }
            }
        }
    }

    if (showSort) {
        SortSheet(
            field = settings.sort.field,
            ascending = settings.sort.ascending,
            onSelect = vm::onSortSelected,
            onDismiss = { showSort = false },
        )
    }
}

@Composable
private fun LibraryTopBar(
    searchOpen: Boolean,
    query: String,
    themeMode: ThemeMode,
    onQuery: (String) -> Unit,
    onToggleSearch: () -> Unit,
    onSort: () -> Unit,
    onTheme: () -> Unit,
    ignoreHeadset: Boolean,
    onIgnoreHeadset: () -> Unit,
) {
    Column(
        Modifier
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.library_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            FilledTonalIconButton(onClick = onToggleSearch) {
                Icon(
                    if (searchOpen) Icons.Rounded.Close else Icons.Rounded.Search,
                    contentDescription = stringResource(if (searchOpen) R.string.close else R.string.search),
                )
            }
            Spacer(Modifier.width(8.dp))
            FilledTonalIconButton(onClick = onSort) {
                Icon(Icons.Rounded.Sort, contentDescription = stringResource(R.string.sort))
            }
            Spacer(Modifier.width(8.dp))
            FilledTonalIconButton(onClick = onTheme) {
                val (icon, desc) = when (themeMode) {
                    ThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto to R.string.theme_system
                    ThemeMode.LIGHT -> Icons.Rounded.LightMode to R.string.theme_light
                    ThemeMode.DARK -> Icons.Rounded.DarkMode to R.string.theme_dark
                }
                Icon(icon, contentDescription = stringResource(desc))
            }
            Spacer(Modifier.width(8.dp))
            FilledTonalIconButton(onClick = onIgnoreHeadset) {
                Icon(
                    if (ignoreHeadset) Icons.Rounded.HeadsetOff else Icons.Rounded.Headphones,
                    contentDescription = stringResource(
                        if (ignoreHeadset) R.string.headset_ignore_on
                        else R.string.headset_ignore_off
                    ),
                    tint = if (ignoreHeadset) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        AnimatedVisibility(searchOpen) {
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.requestFocus() }
            TextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                placeholder = { Text(stringResource(R.string.search_hint)) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQuery("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close))
                        }
                    }
                },
                shape = CircleShape,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .focusRequester(focus),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrackItem(
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onInfo: () -> Unit,
) {
    val bg = if (isCurrent) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .combinedClickable(onClick = onClick, onLongClick = onInfo)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Cover(track, Modifier.size(52.dp), targetPx = 160, corner = 14.dp)
            if (isCurrent) {
                Box(
                    Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.Black.copy(alpha = 0.5f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.Pause,
                        contentDescription = null,
                        tint = Color.White,
                    )
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                track.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                track.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            formatDuration(track.durationMs),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SortSheet(
    field: SortField,
    ascending: Boolean,
    onSelect: (SortField) -> Unit,
    onDismiss: () -> Unit,
) {
    val options = listOf(
        SortField.DATE_ADDED to R.string.sort_date,
        SortField.DURATION to R.string.sort_duration,
        SortField.TITLE to R.string.sort_title,
        SortField.ARTIST to R.string.sort_artist,
    )
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Text(
                stringResource(R.string.sort),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            )
            options.forEach { (f, label) ->
                val selected = f == field
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                        .clickable { onSelect(f) }
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(label),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.weight(1f),
                    )
                    if (selected) {
                        Icon(
                            if (ascending) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                            contentDescription = null,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyState(title: String, hint: String?) {
    Column(
        Modifier.fillMaxSize().padding(40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Rounded.LibraryMusic,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        if (hint != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                hint,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
