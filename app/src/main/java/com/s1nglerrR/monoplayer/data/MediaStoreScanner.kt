package com.s1nglerrR.monoplayer.data

import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.media.MediaScannerConnection
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.s1nglerrR.monoplayer.R
import com.s1nglerrR.monoplayer.domain.Track
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MediaStoreScanner @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

    /** Читает все музыкальные треки из MediaStore. */
    fun query(): List<Track> {
        val unknownArtist = context.getString(R.string.unknown_artist)
        val unknownAlbum = context.getString(R.string.unknown_album)
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.RELATIVE_PATH,
            MediaStore.Audio.Media.DISPLAY_NAME,
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= ?"
        val args = arrayOf(MIN_DURATION_MS.toString())
        return try {
            val cursor = context.contentResolver.query(collection, projection, selection, args, null)
                ?: return emptyList()
            cursor.use { c ->
                // заранее знаем сколько строк вернёт курсор — ArrayList не будет растягиваться копированием
                val result = ArrayList<Track>(c.count.coerceAtLeast(64))
                val iId = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val iTitle = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val iArtist = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val iAlbum = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val iDur = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val iDate = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val iSize = c.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val iPath = c.getColumnIndexOrThrow(MediaStore.Audio.Media.RELATIVE_PATH)
                val iName = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                while (c.moveToNext()) {
                    val id = c.getLong(iId)
                    val fileName = c.getString(iName).orEmpty()
                    result += Track(
                        id = id,
                        uri = ContentUris.withAppendedId(collection, id),
                        title = c.getString(iTitle).clean(fileName.substringBeforeLast('.')),
                        artist = c.getString(iArtist).clean(unknownArtist),
                        album = c.getString(iAlbum).clean(unknownAlbum),
                        durationMs = c.getLong(iDur),
                        dateAddedSec = c.getLong(iDate),
                        sizeBytes = c.getLong(iSize),
                        relativePath = c.getString(iPath).orEmpty(),
                        fileName = fileName,
                    )
                }
                result
            }
        } catch (_: SecurityException) {
            // нет разрешения — вернём пустой список
            return emptyList()
        }
    }

    /**
     * Ищет в Music и Download файлы, о которых MediaStore ещё не знает, и просит систему их проиндексировать.
     * После индексации сработает ContentObserver и лента обновится.
     */
    fun scanNewFiles(known: List<Track>) {
        try {
            val knownPaths = known.mapTo(HashSet()) { it.path.lowercase() }
            val root = Environment.getExternalStorageDirectory()
            val toScan = ArrayList<String>()
            for (dirName in listOf(Environment.DIRECTORY_MUSIC, Environment.DIRECTORY_DOWNLOADS)) {
                File(root, dirName).walkTopDown().maxDepth(8)
                    .filter { it.isFile && it.extension.lowercase() in AUDIO_EXT }
                    .forEach { f ->
                        val rel = f.relativeTo(root).path
                        if (rel.lowercase() !in knownPaths) toScan += f.absolutePath
                    }
            }
            if (toScan.isNotEmpty()) {
                MediaScannerConnection.scanFile(context, toScan.toTypedArray(), null, null)
            }
        } catch (_: Exception) {
            // обход папок — best effort
        }
    }

    /** Эмитит, когда MediaStore изменился (появился/удалён файл). */
    fun changes(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        context.contentResolver.registerContentObserver(collection, true, observer)
        awaitClose { context.contentResolver.unregisterContentObserver(observer) }
    }.conflate()

    private fun String?.clean(fallback: String): String =
        if (this.isNullOrBlank() || this == "<unknown>") fallback else this

    private companion object {
        const val MIN_DURATION_MS = 30_000L
        val AUDIO_EXT = setOf("mp3", "m4a", "aac", "flac", "ogg", "opus", "wav", "wma", "amr", "mka")
    }
}
