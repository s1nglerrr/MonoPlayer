package com.s1nglerrR.monoplayer.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.s1nglerrR.monoplayer.R
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/** mm:ss или h:mm:ss — цифры не зависят от языка, поэтому просто Locale.getDefault(). */
fun formatDuration(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) String.format(Locale.getDefault(), "%d:%02d:%02d", h, m, s)
    else String.format(Locale.getDefault(), "%d:%02d", m, s)
}

/**
 * Размер файла в единицах текущего языка: «12,4 МБ» / «12.4 MB» / «12,4 Mo».
 * Compose-функция, потому что единицы («МБ», «MB», «Mo») берутся из strings.xml.
 */
@Composable
fun formatSize(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1) stringResource(R.string.unit_size_mb, mb)
    else stringResource(R.string.unit_size_kb, bytes / 1024.0)
}

/** Дата в формате текущего языка (порядок дня/месяца, названия месяцев). */
fun formatDate(epochSec: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(epochSec * 1000))
