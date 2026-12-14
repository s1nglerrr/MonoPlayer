package com.s1nglerrR.monoplayer.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.s1nglerrR.monoplayer.domain.EQ_BAND_FREQS
import com.s1nglerrR.monoplayer.domain.EQ_MAX_DB
import com.s1nglerrR.monoplayer.domain.EqSettings
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Аудио-эффекты прямо в цепочке ExoPlayer (до изменения темпа/питча):
 *  1. 10-полосный параметрический эквалайзер (каскад biquad-фильтров peaking, Q ≈ 1.4);
 *  2. ширина стерео (Mid/Side: 0 = моно, 1 = оригинал, 2 = вдвое шире);
 *  3. виртуализатор — добавляет в боковой канал две короткие задержки (≈0.6 и ≈11 мс),
 *     что расширяет и «объёмит» картину.
 *
 * Свой DSP выбран вместо android.media.audiofx: системный Equalizer на большинстве устройств
 * имеет всего 5 полос, а Virtualizer поддерживается далеко не везде.
 *
 * Параметры меняются из любого потока через [update]; применяются в потоке воспроизведения.
 */
@OptIn(UnstableApi::class)
class AudioFxProcessor : BaseAudioProcessor() {

    @Volatile private var target = EqSettings()
    private var applied: EqSettings? = null

    private val bands = EQ_BAND_FREQS.size
    private val b0 = DoubleArray(bands)
    private val b1 = DoubleArray(bands)
    private val b2 = DoubleArray(bands)
    private val a1 = DoubleArray(bands)
    private val a2 = DoubleArray(bands)
    private val active = IntArray(bands)
    private var activeCount = 0

    private val z1 = Array(2) { DoubleArray(bands) }
    private val z2 = Array(2) { DoubleArray(bands) }
    private val frame = DoubleArray(2)

    private var preamp = 1.0
    private var width = 1.0
    private var virt = 0.0
    private var bypass = true

    private var delay = FloatArray(2)
    private var dPos = 0
    private var n1 = 1
    private var n2 = 2

    fun update(eq: EqSettings) {
        target = eq
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val encodingOk = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        val channelsOk = inputAudioFormat.channelCount == 1 || inputAudioFormat.channelCount == 2
        // NOT_SET = процессор неактивен для этого формата (например, 24-bit или 5.1) — звук идёт как есть
        return if (encodingOk && channelsOk) inputAudioFormat else AudioProcessor.AudioFormat.NOT_SET
    }

    override fun onFlush() {
        clearState()
        applied = null
    }

    override fun onReset() {
        applied = null
    }

    private fun clearState() {
        for (c in 0..1) {
            z1[c].fill(0.0)
            z2[c].fill(0.0)
        }
        val sr = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        n1 = (sr * 0.0006).roundToInt().coerceAtLeast(1)
        n2 = (sr * 0.011).roundToInt().coerceAtLeast(n1 + 1)
        if (delay.size != n2 + 1) delay = FloatArray(n2 + 1) else delay.fill(0f)
        dPos = 0
    }

    /** Пересчёт коэффициентов, если пришли новые параметры. */
    private fun refresh() {
        val t = target
        if (t === applied) return
        applied = t

        val sr = inputAudioFormat.sampleRate.toDouble()
        var cnt = 0
        var maxBoost = 0f
        for (i in 0 until bands) {
            val g = t.gains.getOrElse(i) { 0f }.coerceIn(-EQ_MAX_DB, EQ_MAX_DB)
            val f = EQ_BAND_FREQS[i].toDouble()
            // плоская полоса или частота слишком близка к Найквисту — пропускаем
            if (abs(g) < 0.05f || f >= sr * 0.45) {
                z1[0][i] = 0.0; z2[0][i] = 0.0
                z1[1][i] = 0.0; z2[1][i] = 0.0
                continue
            }
            // RBJ Audio EQ Cookbook, peakingEQ
            val a = 10.0.pow(g / 40.0)
            val w0 = 2.0 * PI * f / sr
            val alpha = sin(w0) / (2.0 * Q)
            val cw = cos(w0)
            val a0 = 1.0 + alpha / a
            b0[i] = (1.0 + alpha * a) / a0
            b1[i] = (-2.0 * cw) / a0
            b2[i] = (1.0 - alpha * a) / a0
            a1[i] = (-2.0 * cw) / a0
            a2[i] = (1.0 - alpha / a) / a0
            active[cnt++] = i
            if (g > maxBoost) maxBoost = g
        }
        activeCount = cnt
        // запас по громкости: при подъёме полос слегка снижаем общий уровень, чтобы меньше клиппило
        preamp = 10.0.pow(-(maxBoost * 0.5) / 20.0)
        width = t.stereoWidth.coerceIn(0f, 2f).toDouble()
        virt = t.virtualizer.coerceIn(0f, 1f).toDouble()

        val flat = cnt == 0 && abs(width - 1.0) < 1e-3 && virt < 1e-3
        val newBypass = !t.enabled || flat
        if (newBypass && !bypass) clearState()
        bypass = newBypass
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        refresh()
        val size = inputBuffer.remaining()
        if (size == 0) return
        val out = replaceOutputBuffer(size)

        if (bypass) {
            out.put(inputBuffer)
            out.flip()
            return
        }

        val ch = inputAudioFormat.channelCount
        val isFloat = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        val frames = size / ((if (isFloat) 4 else 2) * ch)

        repeat(frames) {
            // 1) эквалайзер по каждому каналу
            for (c in 0 until ch) {
                var x = if (isFloat) inputBuffer.getFloat().toDouble() else inputBuffer.getShort() / 32768.0
                val s1 = z1[c]
                val s2 = z2[c]
                for (k in 0 until activeCount) {
                    val i = active[k]
                    val y = b0[i] * x + s1[i]
                    s1[i] = b1[i] * x - a1[i] * y + s2[i]
                    s2[i] = b2[i] * x - a2[i] * y
                    x = y
                }
                frame[c] = x
            }

            // 2) ширина стерео + виртуализатор (Mid/Side)
            if (ch == 2) {
                val l = frame[0]
                val r = frame[1]
                val mid = (l + r) * 0.5
                val sideIn = (l - r) * 0.5 * width
                val len = delay.size
                var side = sideIn
                if (virt > 0.0) {
                    val d1 = delay[(dPos - n1 + len) % len]
                    val d2 = delay[(dPos - n2 + len) % len]
                    side = sideIn + virt * (0.45 * d1 + 0.30 * d2)
                }
                delay[dPos] = sideIn.toFloat()
                dPos = (dPos + 1) % len
                frame[0] = mid + side
                frame[1] = mid - side
            }

            // 3) запас громкости + защита от клиппинга
            for (c in 0 until ch) {
                val y = (frame[c] * preamp).coerceIn(-1.0, 1.0)
                if (isFloat) out.putFloat(y.toFloat())
                else out.putShort((y * 32767.0).roundToInt().toShort())
            }
        }
        // на случай неполного фрейма в хвосте — копируем как есть
        if (inputBuffer.hasRemaining()) out.put(inputBuffer)
        out.flip()
    }

    private companion object {
        const val Q = 1.4
    }
}
