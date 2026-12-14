package com.s1nglerrR.monoplayer.player

import android.os.Bundle
import androidx.media3.session.SessionCommand
import com.s1nglerrR.monoplayer.domain.EqSettings

/** Кастомная команда MediaSession: UI (MediaController) → PlaybackService → AudioFxProcessor. */
object AudioFxCommands {
    val SET = SessionCommand("com.s1nglerrR.monoplayer.FX_SET", Bundle.EMPTY)

    private const val K_ON = "on"
    private const val K_GAINS = "gains"
    private const val K_WIDTH = "width"
    private const val K_VIRT = "virt"

    fun toBundle(eq: EqSettings): Bundle = Bundle().apply {
        putBoolean(K_ON, eq.enabled)
        putFloatArray(K_GAINS, eq.gains.toFloatArray())
        putFloat(K_WIDTH, eq.stereoWidth)
        putFloat(K_VIRT, eq.virtualizer)
    }

    fun fromBundle(b: Bundle): EqSettings {
        val d = EqSettings()
        return EqSettings(
            enabled = b.getBoolean(K_ON, d.enabled),
            gains = b.getFloatArray(K_GAINS)?.toList() ?: d.gains,
            stereoWidth = b.getFloat(K_WIDTH, d.stereoWidth),
            virtualizer = b.getFloat(K_VIRT, d.virtualizer),
        )
    }
}
