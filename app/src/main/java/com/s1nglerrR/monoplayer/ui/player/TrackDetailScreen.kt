package com.s1nglerrR.monoplayer.ui.player

import android.app.Activity
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.s1nglerrR.monoplayer.R
import com.s1nglerrR.monoplayer.data.TrackDetails
import com.s1nglerrR.monoplayer.domain.Track
import com.s1nglerrR.monoplayer.player.PlayerState
import com.s1nglerrR.monoplayer.ui.components.Cover
import com.s1nglerrR.monoplayer.ui.formatDate
import com.s1nglerrR.monoplayer.ui.formatDuration
import com.s1nglerrR.monoplayer.ui.formatSize
import com.s1nglerrR.monoplayer.ui.library.LibraryViewModel
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun TrackDetailScreen(vm: LibraryViewModel, track: Track) {
    BackHandler { vm.closeDetail() }

    val state by vm.playerState.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val details by produceState<TrackDetails?>(null, track.id) { value = vm.readDetails(track) }
    var showTempo by remember { mutableStateOf(false) }
    val isCurrent = state.currentId == track.id

    val context = LocalContext.current
    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) vm.onTrackDeleted(track)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton(onClick = vm::closeDetail) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = stringResource(R.string.back))
            }
            Spacer(Modifier.width(16.dp))
            Text(
                stringResource(R.string.track_info),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.height(20.dp))
        Cover(track, Modifier.fillMaxWidth().aspectRatio(1f), targetPx = 512, corner = 28.dp)
        Spacer(Modifier.height(20.dp))
        Text(track.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            track.artist,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(20.dp))

        if (isCurrent) {
            PlaybackControls(vm, track, state)
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = { showTempo = true },
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Icon(Icons.Rounded.Tune, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.tempo_pitch))
            }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = vm::openEq,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Icon(Icons.Rounded.Equalizer, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.equalizer))
            }
        } else {
            Button(
                onClick = { vm.onTrackClick(track) },
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.play))
            }
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = {
                try {
                    // Системный диалог подтверждения удаления файла
                    val request = MediaStore.createDeleteRequest(context.contentResolver, listOf(track.uri))
                    deleteLauncher.launch(IntentSenderRequest.Builder(request.intentSender).build())
                } catch (_: Exception) {
                }
            },
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            Icon(Icons.Rounded.DeleteOutline, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.delete_track))
        }
        Spacer(Modifier.height(20.dp))
        MetaCard(track, details)
        Spacer(Modifier.height(24.dp))
    }

    if (showTempo) {
        TempoPitchSheet(
            tempo0 = settings.tempo,
            semitones0 = settings.semitones,
            linked0 = settings.linked,
            onChange = vm::setTempoPitch,
            onDismiss = { showTempo = false },
        )
    }
}

@Composable
private fun PlaybackControls(vm: LibraryViewModel, track: Track, state: PlayerState) {
    val position by vm.position.collectAsStateWithLifecycle()
    var drag by remember { mutableStateOf<Float?>(null) }
    val duration = track.durationMs.coerceAtLeast(1)
    val value = drag ?: (position.toFloat() / duration).coerceIn(0f, 1f)

    Column {
        Slider(
            value = value,
            onValueChange = { drag = it },
            onValueChangeFinished = {
                drag?.let { vm.seekTo((it * duration).toLong()) }
                drag = null
            },
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.onSurface,
                activeTrackColor = MaterialTheme.colorScheme.onSurface,
                inactiveTrackColor = MaterialTheme.colorScheme.outline,
            ),
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
            val shown = (value * duration).toLong()
            Text(formatDuration(shown), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text(formatDuration(duration), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val dim = MaterialTheme.colorScheme.onSurfaceVariant
            val on = MaterialTheme.colorScheme.onSurface
            IconButton(onClick = vm::toggleShuffle) {
                Icon(Icons.Rounded.Shuffle, stringResource(R.string.shuffle),
                    tint = if (state.shuffle) on else dim)
            }
            IconButton(onClick = vm::previous, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Rounded.SkipPrevious, stringResource(R.string.previous),
                    modifier = Modifier.size(36.dp))
            }
            FilledIconButton(onClick = vm::togglePlay, modifier = Modifier.size(72.dp)) {
                Icon(
                    if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    stringResource(if (state.isPlaying) R.string.pause else R.string.play),
                    modifier = Modifier.size(40.dp),
                )
            }
            IconButton(onClick = vm::next, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Rounded.SkipNext, stringResource(R.string.next),
                    modifier = Modifier.size(36.dp))
            }
            IconButton(onClick = vm::cycleRepeat) {
                Icon(
                    if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    stringResource(R.string.repeat),
                    tint = if (state.repeatMode != Player.REPEAT_MODE_OFF) on else dim,
                )
            }
        }
    }
}

@Composable
private fun MetaCard(track: Track, d: TrackDetails?) {
    val rows = listOfNotNull(
        stringResource(R.string.meta_title) to track.title,
        stringResource(R.string.meta_artist) to track.artist,
        stringResource(R.string.meta_album) to track.album,
        d?.genre?.let { stringResource(R.string.meta_genre) to it },
        d?.year?.let { stringResource(R.string.meta_year) to it },
        stringResource(R.string.meta_added) to formatDate(track.dateAddedSec),
        stringResource(R.string.meta_duration) to formatDuration(track.durationMs),
        stringResource(R.string.meta_format) to
            listOfNotNull(track.extension.ifBlank { null }, d?.mime).joinToString(" · "),
        d?.bitrateKbps?.let {
            stringResource(R.string.meta_bitrate) to stringResource(R.string.unit_bitrate, it)
        },
        d?.sampleRateHz?.let {
            stringResource(R.string.meta_samplerate) to stringResource(R.string.unit_samplerate, it)
        },
        stringResource(R.string.meta_size) to formatSize(track.sizeBytes),
        stringResource(R.string.meta_path) to track.path,
    )
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            rows.forEach { (label, value) ->
                Row {
                    Text(
                        label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(0.38f),
                    )
                    Text(
                        value,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(0.62f),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TempoPitchSheet(
    tempo0: Float,
    semitones0: Float,
    linked0: Boolean,
    onChange: (tempo: Float, semitones: Float, linked: Boolean, save: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var tempo by remember { mutableFloatStateOf(tempo0) }
    var semis by remember { mutableFloatStateOf(semitones0) }
    var linked by remember { mutableStateOf(linked0) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.padding(horizontal = 24.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(R.string.tempo_pitch),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(8.dp))

            LabeledSlider(
                label = stringResource(R.string.tempo),
                valueText = String.format(Locale.getDefault(), "%.2f×", tempo),
                value = tempo,
                range = 0.5f..2f,
                steps = 29,
                enabled = true,
                onValue = { tempo = (it * 20).roundToInt() / 20f; onChange(tempo, semis, linked, false) },
                onFinished = { onChange(tempo, semis, linked, true) },
            )
            LabeledSlider(
                label = stringResource(R.string.pitch),
                valueText = if (linked) "= ${String.format(Locale.getDefault(), "%.2f×", tempo)}"
                else String.format(Locale.getDefault(), "%+.1f", semis),
                value = semis,
                range = -6f..6f,
                steps = 23,
                enabled = !linked,
                onValue = { semis = (it * 2).roundToInt() / 2f; onChange(tempo, semis, linked, false) },
                onFinished = { onChange(tempo, semis, linked, true) },
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.linked), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.linked_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = linked,
                    onCheckedChange = {
                        linked = it
                        onChange(tempo, semis, linked, true)
                    },
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    tempo = 1f; semis = 0f; linked = false
                    onChange(1f, 0f, false, true)
                },
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.reset))
            }
        }
    }
}

@Composable
internal fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    enabled: Boolean,
    onValue: (Float) -> Unit,
    onFinished: () -> Unit,
) {
    Column {
        Row {
            Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(valueText, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = value,
            onValueChange = onValue,
            onValueChangeFinished = onFinished,
            valueRange = range,
            steps = steps,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.onSurface,
                activeTrackColor = MaterialTheme.colorScheme.onSurface,
                inactiveTrackColor = MaterialTheme.colorScheme.outline,
                activeTickColor = MaterialTheme.colorScheme.surface,
                inactiveTickColor = MaterialTheme.colorScheme.surface,
            ),
        )
    }
}
