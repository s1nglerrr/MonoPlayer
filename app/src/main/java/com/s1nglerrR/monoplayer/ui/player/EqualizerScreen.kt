package com.s1nglerrR.monoplayer.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.s1nglerrR.monoplayer.R
import com.s1nglerrR.monoplayer.domain.EQ_BAND_FREQS
import com.s1nglerrR.monoplayer.domain.EQ_MAX_DB
import com.s1nglerrR.monoplayer.domain.EqSettings
import com.s1nglerrR.monoplayer.ui.library.LibraryViewModel
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun EqualizerScreen(vm: LibraryViewModel) {
    BackHandler { vm.closeEq() }

    val settings by vm.settings.collectAsStateWithLifecycle()
    var eq by remember { mutableStateOf(settings.eq) }

    /** Применяет параметры сразу (в плеер); на диск пишем только когда save = true (конец жеста). */
    fun apply(new: EqSettings, save: Boolean) {
        eq = new
        vm.setEq(new, save)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton(onClick = vm::closeEq) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = stringResource(R.string.back))
            }
            Spacer(Modifier.width(16.dp))
            Text(
                stringResource(R.string.equalizer),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = eq.enabled,
                onCheckedChange = { apply(eq.copy(enabled = it), true) },
            )
        }
        Spacer(Modifier.height(20.dp))

        // ---- 10 полос ----
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth().alpha(if (eq.enabled) 1f else 0.4f),
        ) {
            Row(Modifier.padding(horizontal = 8.dp, vertical = 16.dp)) {
                EQ_BAND_FREQS.forEachIndexed { i, hz ->
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            gainLabel(eq.gains[i]),
                            fontSize = 10.sp,
                            maxLines = 1,
                            softWrap = false,
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelSmall,
                        )
                        Spacer(Modifier.height(8.dp))
                        GainSlider(
                            value = eq.gains[i],
                            enabled = eq.enabled,
                            onChange = { db ->
                                if (db != eq.gains[i]) {
                                    val g = eq.gains.toMutableList().also { it[i] = db }
                                    apply(eq.copy(gains = g), false)
                                }
                            },
                            onFinished = { vm.setEq(eq, true) },
                            modifier = Modifier.fillMaxWidth().height(200.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            bandLabel(hz),
                            fontSize = 10.sp,
                            maxLines = 1,
                            softWrap = false,
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))

        // ---- Ширина стерео и виртуализатор ----
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LabeledSlider(
                label = stringResource(R.string.stereo_width),
                valueText = String.format(Locale.getDefault(), "%d%%", (eq.stereoWidth * 100).roundToInt()),
                value = eq.stereoWidth,
                range = 0f..2f,
                steps = 19,
                enabled = eq.enabled,
                onValue = { apply(eq.copy(stereoWidth = (it * 10).roundToInt() / 10f), false) },
                onFinished = { vm.setEq(eq, true) },
            )
            LabeledSlider(
                label = stringResource(R.string.virtualizer),
                valueText = String.format(Locale.getDefault(), "%d%%", (eq.virtualizer * 100).roundToInt()),
                value = eq.virtualizer,
                range = 0f..1f,
                steps = 9,
                enabled = eq.enabled,
                onValue = { apply(eq.copy(virtualizer = (it * 10).roundToInt() / 10f), false) },
                onFinished = { vm.setEq(eq, true) },
            )
        }
        Spacer(Modifier.height(16.dp))

        OutlinedButton(
            onClick = { apply(EqSettings(enabled = eq.enabled), true) },
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.reset))
        }
        Spacer(Modifier.height(24.dp))
    }
}

private fun bandLabel(hz: Int) = if (hz >= 1000) "${hz / 1000}k" else "$hz"

private fun gainLabel(db: Float): String {
    val v = db.roundToInt()
    return if (v > 0) "+$v" else "$v"
}

/**
 * Вертикальный ползунок усиления −EQ_MAX_DB..+EQ_MAX_DB с шагом 1 дБ.
 * Нарисован вручную: штатный Slider в повёрнутом виде занимает минимум 48dp в ширину,
 * а десять таких не помещаются на экране.
 */
@Composable
private fun GainSlider(
    value: Float,
    enabled: Boolean,
    onChange: (Float) -> Unit,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeColor = MaterialTheme.colorScheme.onSurface
    val trackColor = MaterialTheme.colorScheme.outline
    val currentOnChange by rememberUpdatedState(onChange)
    val currentOnFinished by rememberUpdatedState(onFinished)
    val padPx = with(LocalDensity.current) { 10.dp.toPx() }

    Canvas(
        modifier.pointerInput(enabled) {
            if (!enabled) return@pointerInput
            awaitEachGesture {
                fun update(y: Float) {
                    val h = (size.height - 2 * padPx).coerceAtLeast(1f)
                    val frac = 1f - ((y - padPx) / h).coerceIn(0f, 1f) // 1 = верх
                    val db = (-EQ_MAX_DB + frac * 2 * EQ_MAX_DB).roundToInt().toFloat()
                    currentOnChange(db)
                }
                val down = awaitFirstDown()
                down.consume()
                update(down.position.y)
                drag(down.id) { change ->
                    update(change.position.y)
                    change.consume()
                }
                currentOnFinished()
            }
        },
    ) {
        val cx = size.width / 2f
        val top = padPx
        val bottom = size.height - padPx
        val mid = (top + bottom) / 2f
        val frac = ((value + EQ_MAX_DB) / (2 * EQ_MAX_DB)).coerceIn(0f, 1f)
        val thumbY = bottom - frac * (bottom - top)
        val stroke = 4.dp.toPx()

        drawLine(trackColor, Offset(cx, top), Offset(cx, bottom), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(activeColor, Offset(cx, mid), Offset(cx, thumbY), strokeWidth = stroke, cap = StrokeCap.Round)
        // отметка 0 дБ
        drawLine(trackColor, Offset(cx - 9.dp.toPx(), mid), Offset(cx + 9.dp.toPx(), mid), strokeWidth = 2.dp.toPx())
        drawCircle(activeColor, radius = 9.dp.toPx(), center = Offset(cx, thumbY))
    }
}
