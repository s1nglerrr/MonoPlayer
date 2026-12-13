package com.s1nglerrR.monoplayer.domain

import android.net.Uri

data class Track(
    val id: Long,
    val uri: Uri,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val dateAddedSec: Long,
    val sizeBytes: Long,
    val relativePath: String,
    val fileName: String,
) {
    val path: String get() = relativePath + fileName
    val extension: String get() = fileName.substringAfterLast('.', "").uppercase()
}
