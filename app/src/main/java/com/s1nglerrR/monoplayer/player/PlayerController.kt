package com.s1nglerrR.monoplayer.player

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.s1nglerrR.monoplayer.data.SettingsStore
import com.s1nglerrR.monoplayer.domain.EqSettings
import com.s1nglerrR.monoplayer.domain.Track
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.pow

data class PlayerState(
    val connected: Boolean = false,
    val currentId: Long? = null,
    val isPlaying: Boolean = false,
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
)

/** Обёртка над MediaController: UI общается с сервисом воспроизведения только через неё. */
@Singleton
class PlayerController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controller: MediaController? = null

    // Текущие значения темпа/питча — переприменяются при каждой новой очереди
    private var desiredSpeed = 1f
    private var desiredPitch = 1f

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    private val _position = MutableStateFlow(0L)
    val position: StateFlow<Long> = _position.asStateFlow()

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            publish()
            if (events.containsAny(
                    Player.EVENT_MEDIA_ITEM_TRANSITION,
                    Player.EVENT_IS_PLAYING_CHANGED,
                )
            ) persist()
            if (events.containsAny(
                    Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                    Player.EVENT_REPEAT_MODE_CHANGED,
                )
            ) {
                val shuffle = player.shuffleModeEnabled
                val repeat = player.repeatMode
                scope.launch { settings.saveShuffleRepeat(shuffle, repeat) }
            }
        }
    }

    init {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            try {
                val c = future.get()
                controller = c
                scope.launch { restoreSavedState(c) }
            } catch (_: Exception) {
            }
        }, ContextCompat.getMainExecutor(context))

        // Тикер позиции + периодическое сохранение
        scope.launch {
            var tick = 0
            while (isActive) {
                delay(400)
                val c = controller
                if (c != null && c.isPlaying) {
                    _position.value = c.currentPosition
                    if (++tick % 25 == 0) persist()
                }
            }
        }
    }

    /** Применяет сохранённые темп, питч, shuffle и repeat; слушатель подключаем уже после этого. */
    private suspend fun restoreSavedState(c: MediaController) {
        val s = settings.settings.first()
        desiredSpeed = s.tempo
        desiredPitch = if (s.linked) s.tempo else 2f.pow(s.semitones / 12f)
        c.setPlaybackParameters(PlaybackParameters(desiredSpeed, desiredPitch))
        c.shuffleModeEnabled = s.shuffle
        c.repeatMode = s.repeatMode
        c.sendCustomCommand(AudioFxCommands.SET, AudioFxCommands.toBundle(s.eq))
        // Первичная синхронизация флага игнорирования кнопок наушников с сервисом
        SettingsStore.ignoreHeadsetButtonsStatic = s.ignoreHeadsetButtons
        c.addListener(listener)
        publish()
    }

    private fun publish() {
        val c = controller ?: return
        _state.value = PlayerState(
            connected = true,
            currentId = c.currentMediaItem?.mediaId?.toLongOrNull(),
            isPlaying = c.isPlaying,
            shuffle = c.shuffleModeEnabled,
            repeatMode = c.repeatMode,
        )
        _position.value = c.currentPosition
    }

    private fun persist() {
        val c = controller ?: return
        val id = c.currentMediaItem?.mediaId?.toLongOrNull() ?: return
        val pos = c.currentPosition
        scope.launch { settings.saveLast(id, pos) }
    }

    private fun Track.toMediaItem(): MediaItem = MediaItem.Builder()
        .setMediaId(id.toString())
        .setUri(uri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .build()
        )
        .build()

    private fun MediaController.applyDesiredParams() {
        setPlaybackParameters(PlaybackParameters(desiredSpeed, desiredPitch))
    }

    fun playQueue(queue: List<Track>, startIndex: Int) {
        val c = controller ?: return
        c.setMediaItems(queue.map { it.toMediaItem() }, startIndex, 0L)
        c.applyDesiredParams()
        c.prepare()
        c.play()
    }

    /** Восстанавливает последний трек без автоплея. */
    fun restoreIfEmpty(queue: List<Track>, trackId: Long, positionMs: Long) {
        val c = controller ?: return
        if (c.mediaItemCount > 0) return
        val index = queue.indexOfFirst { it.id == trackId }
        if (index < 0) return
        c.setMediaItems(queue.map { it.toMediaItem() }, index, positionMs)
        c.applyDesiredParams()
        c.prepare()
    }

    /** Убирает трек из очереди (после удаления файла). */
    fun removeTrack(id: Long) {
        val c = controller ?: return
        val key = id.toString()
        for (i in 0 until c.mediaItemCount) {
            if (c.getMediaItemAt(i).mediaId == key) {
                c.removeMediaItem(i)
                break
            }
        }
    }

    fun togglePlay() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else c.play()
    }

    fun next() { controller?.seekToNextMediaItem() }

    fun previous() {
        val c = controller ?: return
        // Как в большинстве плееров: сначала в начало трека, затем к предыдущему
        if (c.currentPosition > 3000) c.seekTo(0) else c.seekToPreviousMediaItem()
    }

    fun seekTo(ms: Long) {
        controller?.seekTo(ms)
        _position.value = ms
    }

    fun toggleShuffle() {
        val c = controller ?: return
        c.shuffleModeEnabled = !c.shuffleModeEnabled
    }

    fun cycleRepeat() {
        val c = controller ?: return
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    /** Передаёт параметры эквалайзера/стерео/виртуализатора в сервис воспроизведения. */
    fun setEq(eq: EqSettings) {
        controller?.sendCustomCommand(AudioFxCommands.SET, AudioFxCommands.toBundle(eq))
    }

    /**
     * Включает/выключает игнорирование кнопок наушников.
     * Значение читаётся [PlaybackService] напрямую из статического флага в [SettingsStore].
     */
    fun setIgnoreHeadsetButtons(ignore: Boolean) {
        SettingsStore.ignoreHeadsetButtonsStatic = ignore
    }

    fun setTempoPitch(speed: Float, pitch: Float) {
        desiredSpeed = speed
        desiredPitch = pitch
        controller?.setPlaybackParameters(PlaybackParameters(speed, pitch))
    }
}
