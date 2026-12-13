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
)
