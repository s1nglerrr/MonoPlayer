package com.s1nglerrR.monoplayer.domain

enum class SortField { DATE_ADDED, DURATION, TITLE, ARTIST }

data class SortOption(
    val field: SortField = SortField.DATE_ADDED,
    val ascending: Boolean = false,
)

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class AppSettings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val sort: SortOption = SortOption(),
    val tempo: Float = 1f,
    val semitones: Float = 0f,
    val linked: Boolean = false,
    val shuffle: Boolean = false,
    val repeatMode: Int = 0,
    val lastTrackId: Long = -1L,
    val lastPositionMs: Long = 0L,
    val eq: EqSettings = EqSettings(),
    /** Игнорировать кнопки наушников (не реагировать на play/pause/next на пульте гарнитуры). */
    val ignoreHeadsetButtons: Boolean = false,
)

/** Центральные частоты 10 полос эквалайзера, Гц. */
val EQ_BAND_FREQS = listOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)

/** Диапазон усиления одной полосы: от −EQ_MAX_DB до +EQ_MAX_DB децибел. */
const val EQ_MAX_DB = 12f

data class EqSettings(
    val enabled: Boolean = true,
    val gains: List<Float> = List(EQ_BAND_FREQS.size) { 0f },
    /** 0 = моно, 1 = как в оригинале, 2 = вдвое шире. */
    val stereoWidth: Float = 1f,
    /** 0..1 — сила виртуализатора. */
    val virtualizer: Float = 0f,
)
