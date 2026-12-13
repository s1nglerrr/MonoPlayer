package com.s1nglerrR.monoplayer.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.CancellationSignal
import android.provider.MediaStore
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Collections
import com.s1nglerrR.monoplayer.domain.Track

/**
 * Обложка трека.
 *
 * Стратегия загрузки (по приоритету):
 *  1. MediaMetadataRetriever.getEmbeddedPicture() — обложка, вшитая в сам файл.
 *  2. MediaStore.Audio.Albums.ALBUM_ART — обложка альбома из мультимедийной базы
 *     базы (покрывает случай, когда картинка есть в галерее/рядом с файлами, но не
 *     вшита в mp3). Для этого MediaStore сам отдаёт content://uri, доступный
 *     при приложении без READ_MEDIA_IMAGES.
 *
 * Кэш: LruCache на ~1/16 кучи + thread-safe множество miss-ключей, чтобы не
 * пытаться декодировать один и тот же файл дважды. Ключ — полный trackId + px
 * (без усечения long -> int).
 */

private val coverMemoryCache = object : LruCache<String, Bitmap>(
    (Runtime.getRuntime().maxMemory() / 1024).toInt() / 16  // ~1/16 кучи, в килобайках
) {
    // Реальный вес битмапа в кэше: byteCount (API 12+) делится на 1024 -> KiB
    override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
}

// Thread-safe: вызывается concurrently с Dispatchers.IO
private val coverMissKeys =
    Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap<String, Boolean>())

/**
 * Декодирует обложку трека. Результат: null — обложки нет нигде.
 * Кэширует результат; повторные вызовы для того же ключа дёшевы.
 */
private suspend fun loadCover(
    context: Context,
    trackId: Long,
    uri: android.net.Uri,
    px: Int,
): Bitmap? {
    val key = "$trackId#$px"
    coverMemoryCache.get(key)?.let { return it }
    if (key in coverMissKeys) return null

    val bitmap = withContext(Dispatchers.IO) {
        decodeEmbeddedPicture(context, uri, px) ?: decodeAlbumArtwork(context, trackId, px)
    }

    if (bitmap != null) {
        coverMemoryCache.put(key, bitmap)
    } else {
        coverMissKeys.add(key)
    }
    return bitmap
}

/** Обложка, вшитая в сам файл (ID3 APIC / FLAC picture). */
private fun decodeEmbeddedPicture(context: Context, uri: android.net.Uri, px: Int): Bitmap? {
    var retriever: MediaMetadataRetriever? = null
    return try {
        retriever = MediaMetadataRetriever()
        // Правильный вариант для content://uri — setDataSource(context, uri).
        retriever.setDataSource(context, uri)
        downsample(retriever.embeddedPicture, px)
    } catch (_: Exception) {
        null
    } finally {
        try { retriever?.release() } catch (_: Exception) {}
    }
}

/**
 * Fallback: обложка альбома из MediaStore.
 * Запрашиваем по album id колонку ARTWORK_URI — MediaStore сам вернёт
 * валидный content://uri на artwork, к которому у приложения есть доступ.
 */
private fun decodeAlbumArtwork(context: Context, albumId: Long, px: Int): Bitmap? {
    if (albumId <= 0) return null
    var cursor: android.database.Cursor? = null
    return try {
        val signal = CancellationSignal()
        cursor = context.contentResolver.query(
            MediaStore.Audio.Albums.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Audio.Albums.ALBUM_ART),
            "${MediaStore.Audio.Albums._ID} = ?",
            arrayOf(albumId.toString()),
            null,
            signal,
        )
        val artworkUri = cursor?.takeIf { it.moveToFirst() }
            ?.getString(cursor.getColumnIndexOrThrow(MediaStore.Audio.Albums.ALBUM_ART))
            ?.let { android.net.Uri.parse(it) }
        artworkUri?.let {
            downsample(
                context.contentResolver.openInputStream(it)?.use { input -> input.readBytes() },
                px,
            )
        }
    } catch (_: Exception) {
        null
    } finally {
        try { cursor?.close() } catch (_: Exception) {}
    }
}

/** Битмап из byte-массива с downsampling до нужной стороны. */
private fun downsample(raw: ByteArray?, px: Int): Bitmap? {
    raw?.takeIf { it.isNotEmpty() } ?: return null
    return try {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(raw, 0, raw.size, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
        var sample = 1
        while (opts.outWidth / (sample * 2) >= px && opts.outHeight / (sample * 2) >= px) {
            sample *= 2
        }
        val opts2 = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeByteArray(raw, 0, raw.size, opts2)
    } catch (_: Exception) {
        null
    }
}

@Composable
fun Cover(
    track: Track,
    modifier: Modifier = Modifier,
    /** Максимальная сторона битмапа в пикселях; чем меньше — тем быстрее и экономнее. */
    targetPx: Int = 256,
    corner: Dp = 16.dp,
) {
    val context = LocalContext.current
    var bitmap by remember(track.id) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(track.id, track.uri) {
        bitmap = loadCover(context.applicationContext, track.id, track.uri, targetPx)
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        bitmap?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * Вспомогательная: загрузка обложки вне Compose (например, для пуша уведомления).
 * Возвращает null, если обложки нет.
 */
suspend fun loadCoverBitmap(context: Context, track: Track, px: Int = 512): Bitmap? =
    withContext(Dispatchers.IO) {
        loadCover(context.applicationContext, track.id, track.uri, px)
    }
