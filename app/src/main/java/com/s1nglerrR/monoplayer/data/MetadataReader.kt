package com.s1nglerrR.monoplayer.data

import android.content.Context
import android.media.MediaMetadataRetriever
import com.s1nglerrR.monoplayer.domain.Track
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

data class TrackDetails(
    val genre: String?,
    val year: String?,
    val bitrateKbps: Int?,
    val sampleRateHz: Int?,
    val mime: String?,
)

@Singleton
class MetadataReader @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val cache = ConcurrentHashMap<Long, TrackDetails>()

    suspend fun read(track: Track): TrackDetails {
        cache[track.id]?.let { return it }
        val details = withContext(Dispatchers.IO) {
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(context, track.uri)
                TrackDetails(
                    genre = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE),
                    year = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)?.take(4),
                    bitrateKbps = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                        ?.toIntOrNull()?.div(1000),
                    sampleRateHz = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)
                        ?.toIntOrNull(),
                    mime = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE),
                )
            } catch (_: Exception) {
                TrackDetails(null, null, null, null, null)
            } finally {
                r.release()
            }
        }
        cache[track.id] = details
        return details
    }
}
