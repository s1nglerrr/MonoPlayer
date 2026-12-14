package com.s1nglerrR.monoplayer.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.s1nglerrR.monoplayer.domain.AppSettings
import com.s1nglerrR.monoplayer.domain.EqSettings
import com.s1nglerrR.monoplayer.domain.SortField
import com.s1nglerrR.monoplayer.domain.SortOption
import com.s1nglerrR.monoplayer.domain.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore by preferencesDataStore(name = "settings")

@Singleton
class SettingsStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private object K {
        val THEME = stringPreferencesKey("theme")
        val SORT_FIELD = stringPreferencesKey("sort_field")
        val SORT_ASC = booleanPreferencesKey("sort_asc")
        val TEMPO = floatPreferencesKey("tempo")
        val SEMITONES = floatPreferencesKey("semitones")
        val LINKED = booleanPreferencesKey("linked")
        val SHUFFLE = booleanPreferencesKey("shuffle")
        val REPEAT = intPreferencesKey("repeat")
        val LAST_ID = longPreferencesKey("last_id")
        val LAST_POS = longPreferencesKey("last_pos")
        val EQ_ON = booleanPreferencesKey("eq_on")
        val EQ_GAINS = stringPreferencesKey("eq_gains")
        val EQ_WIDTH = floatPreferencesKey("eq_width")
        val EQ_VIRT = floatPreferencesKey("eq_virt")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            theme = ThemeMode.entries.firstOrNull { it.name == p[K.THEME] } ?: ThemeMode.SYSTEM,
            sort = SortOption(
                field = SortField.entries.firstOrNull { it.name == p[K.SORT_FIELD] } ?: SortField.DATE_ADDED,
                ascending = p[K.SORT_ASC] ?: false,
            ),
            tempo = p[K.TEMPO] ?: 1f,
            semitones = p[K.SEMITONES] ?: 0f,
            linked = p[K.LINKED] ?: false,
            shuffle = p[K.SHUFFLE] ?: false,
            repeatMode = p[K.REPEAT] ?: 0,
            lastTrackId = p[K.LAST_ID] ?: -1L,
            lastPositionMs = p[K.LAST_POS] ?: 0L,
            eq = EqSettings(
                enabled = p[K.EQ_ON] ?: true,
                gains = parseGains(p[K.EQ_GAINS]),
                stereoWidth = p[K.EQ_WIDTH] ?: 1f,
                virtualizer = p[K.EQ_VIRT] ?: 0f,
            ),
        )
    }

    suspend fun setTheme(mode: ThemeMode) {
        context.dataStore.edit { it[K.THEME] = mode.name }
    }

    suspend fun setSort(sort: SortOption) {
        context.dataStore.edit {
            it[K.SORT_FIELD] = sort.field.name
            it[K.SORT_ASC] = sort.ascending
        }
    }

    suspend fun setTempoPitch(tempo: Float, semitones: Float, linked: Boolean) {
        context.dataStore.edit {
            it[K.TEMPO] = tempo
            it[K.SEMITONES] = semitones
            it[K.LINKED] = linked
        }
    }

    suspend fun saveShuffleRepeat(shuffle: Boolean, repeatMode: Int) {
        context.dataStore.edit {
            it[K.SHUFFLE] = shuffle
            it[K.REPEAT] = repeatMode
        }
    }

    suspend fun setEq(eq: EqSettings) {
        context.dataStore.edit {
            it[K.EQ_ON] = eq.enabled
            it[K.EQ_GAINS] = eq.gains.joinToString(",")
            it[K.EQ_WIDTH] = eq.stereoWidth
            it[K.EQ_VIRT] = eq.virtualizer
        }
    }

    private fun parseGains(s: String?): List<Float> {
        val default = EqSettings().gains
        val parsed = s?.split(',')?.mapNotNull { it.toFloatOrNull() } ?: return default
        return if (parsed.size == default.size) parsed else default
    }

    suspend fun saveLast(trackId: Long, positionMs: Long) {
        context.dataStore.edit {
            it[K.LAST_ID] = trackId
            it[K.LAST_POS] = positionMs
        }
    }
}
