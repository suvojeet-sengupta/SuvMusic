package com.suvojeet.suvmusic.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt

val EqPresets = mapOf(
    "Flat" to floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
    "Bass Boost" to floatArrayOf(6f, 5f, 4f, 2f, 0f, 0f, 0f, 0f, 0f, 0f),
    "Treble Boost" to floatArrayOf(0f, 0f, 0f, 0f, 0f, 2f, 4f, 5f, 6f, 7f),
    "Rock" to floatArrayOf(4f, 3f, 2f, -1f, -2f, -1f, 1f, 2f, 3f, 4f),
    "Pop" to floatArrayOf(-1f, 1f, 2f, 3f, 2f, 0f, -1f, -1f, -1f, -1f),
    "Jazz" to floatArrayOf(3f, 2f, 1f, 2f, -1f, -1f, 0f, 1f, 2f, 3f),
    "Classical" to floatArrayOf(4f, 3f, 2f, 1f, 0f, 0f, 1f, 2f, 3f, 4f),
    "Vocal" to floatArrayOf(-2f, -1f, 0f, 2f, 4f, 4f, 2f, 0f, -1f, -2f),
    "Electronic" to floatArrayOf(5f, 4f, 1f, 0f, -2f, 2f, 1f, 3f, 4f, 5f)
)

private val BandLabels = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")

private const val BAND_RANGE = 12f
private const val PREAMP_RANGE = 15f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerSheet(
    isVisible: Boolean,
    onDismiss: () -> Unit,
    onBandChange: (Int, Float) -> Unit,
    onBandsChange: (FloatArray) -> Unit = {},
    onPreampChange: (Float) -> Unit = {},
    onBassBoostChange: (Float) -> Unit = {},
    onVirtualizerChange: (Float) -> Unit = {},
    onReset: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onAIEqualizerClick: () -> Unit = {},
    dominantColor: Color,
    initialEnabled: Boolean,
    initialBands: FloatArray,
    initialPreamp: Float = 0f,
    initialBassBoost: Float = 0f,
    initialVirtualizer: Float = 0f,
    dominantColors: DominantColors? = null,
    isDarkTheme: Boolean = androidx.compose.foundation.isSystemInDarkTheme()
) {
    if (!isVisible) return

    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))
    val haptic = LocalHapticFeedback.current

    val background = if (isDarkTheme) dominantColors?.secondary ?: MaterialTheme.colorScheme.surface
        else MaterialTheme.colorScheme.surface
    val ink = if (isDarkTheme) dominantColors?.onBackground ?: Color.White else Color.Black
    val accent = dominantColors?.accent ?: dominantColor

    var isEnabled by remember(initialEnabled) { mutableStateOf(initialEnabled) }
    var bands by remember(initialBands) { mutableStateOf(initialBands.copyOf()) }
    var preamp by remember { mutableFloatStateOf(initialPreamp) }
    var bassBoost by remember { mutableFloatStateOf(initialBassBoost) }
    var virtualizer by remember { mutableFloatStateOf(initialVirtualizer) }
    LaunchedEffect(initialPreamp) { preamp = initialPreamp }
    LaunchedEffect(initialBassBoost) { bassBoost = initialBassBoost }
    LaunchedEffect(initialVirtualizer) { virtualizer = initialVirtualizer }

    // The selected preset is derived from the bands, so it can never disagree with them.
    val selectedPreset = remember(bands) {
        EqPresets.entries.firstOrNull { (_, preset) ->
            preset.size == bands.size && preset.zip(bands).all { (a, b) -> abs(a - b) < 0.01f }
        }?.key ?: "Custom"
    }

    fun setBand(index: Int, value: Float) {
        val snapped = if (abs(value) < 0.5f) 0f else value
        if (snapped == bands[index]) return
        bands = bands.copyOf().also { it[index] = snapped }
        onBandChange(index, snapped)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = background,
        contentColor = ink,
        dragHandle = { BottomSheetDefaults.DragHandle(color = ink.copy(alpha = 0.3f)) },
        contentWindowInsets = { WindowInsets(0) }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 20.dp)
        ) {
            // Header: title and the master switch, nothing else competing with it.
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Equalizer", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = ink)
                    Text(
                        if (isEnabled) "$selectedPreset · preamp ${formatDb(preamp)}" else "Off",
                        fontSize = 13.sp,
                        color = ink.copy(alpha = 0.6f)
                    )
                }
                Switch(
                    checked = isEnabled,
                    onCheckedChange = {
                        isEnabled = it
                        onEnabledChange(it)
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = accent,
                        uncheckedThumbColor = ink.copy(alpha = 0.6f),
                        uncheckedTrackColor = ink.copy(alpha = 0.12f),
                        uncheckedBorderColor = ink.copy(alpha = 0.3f)
                    )
                )
            }

            Spacer(Modifier.height(16.dp))

            Column(Modifier.alpha(if (isEnabled) 1f else 0.45f)) {
                EqCurve(
                    bands = bands,
                    accent = accent,
                    ink = ink,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(84.dp)
                        .padding(horizontal = 24.dp)
                )

                Spacer(Modifier.height(16.dp))

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (selectedPreset == "Custom") {
                        item { PresetChip("Custom", selected = true, accent = accent, ink = ink, enabled = isEnabled) {} }
                    }
                    items(EqPresets.keys.toList()) { name ->
                        PresetChip(name, selected = name == selectedPreset, accent = accent, ink = ink, enabled = isEnabled) {
                            val preset = EqPresets[name] ?: return@PresetChip
                            bands = preset.copyOf()
                            onBandsChange(preset)
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))

                // Preamp + 10 bands, all on screen at once.
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(250.dp)
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    EqFader(
                        value = preamp,
                        range = PREAMP_RANGE,
                        label = "Pre",
                        accent = ink.copy(alpha = 0.85f),
                        ink = ink,
                        enabled = isEnabled,
                        onValueChange = {
                            preamp = if (abs(it) < 0.5f) 0f else it
                            onPreampChange(preamp)
                        },
                        onReset = { preamp = 0f; onPreampChange(0f) },
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        Modifier
                            .padding(vertical = 28.dp)
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(ink.copy(alpha = 0.12f))
                    )
                    bands.forEachIndexed { index, gain ->
                        EqFader(
                            value = gain,
                            range = BAND_RANGE,
                            label = BandLabels.getOrElse(index) { "" },
                            accent = accent,
                            ink = ink,
                            enabled = isEnabled,
                            onValueChange = { setBand(index, it) },
                            onReset = { setBand(index, 0f) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Text(
                    "Drag a band · double-tap to reset it · Hz",
                    fontSize = 11.sp,
                    color = ink.copy(alpha = 0.45f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                )

                Spacer(Modifier.height(20.dp))

                Column(
                    Modifier.padding(horizontal = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LevelBar("Bass boost", bassBoost, accent, ink, isEnabled) {
                        bassBoost = it
                        onBassBoostChange(it)
                    }
                    LevelBar("Virtualizer", virtualizer, accent, ink, isEnabled) {
                        virtualizer = it
                        onVirtualizerChange(it)
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            Row(
                Modifier.padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ActionPill(Icons.Default.Refresh, "Reset", ink, enabled = isEnabled, modifier = Modifier.weight(1f)) {
                    onReset()
                    onPreampChange(0f)
                    onBassBoostChange(0f)
                    onVirtualizerChange(0f)
                    bands = FloatArray(bands.size)
                    preamp = 0f
                    bassBoost = 0f
                    virtualizer = 0f
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                ActionPill(Icons.Default.Tune, "Sound Tuner · Beta", ink, enabled = isEnabled, modifier = Modifier.weight(1.4f)) {
                    onDismiss()
                    onAIEqualizerClick()
                }
            }
        }
    }
}

private fun formatDb(value: Float): String {
    val rounded = value.roundToInt()
    return when {
        rounded > 0 -> "+$rounded dB"
        rounded < 0 -> "$rounded dB"
        else -> "0 dB"
    }
}

/** Response curve across the 10 bands, filled above/below the 0 dB line. */
@Composable
private fun EqCurve(bands: FloatArray, accent: Color, ink: Color, modifier: Modifier) {
    Canvas(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(ink.copy(alpha = 0.06f))
    ) {
        if (bands.size < 2) return@Canvas
        val pad = 12.dp.toPx()
        val w = size.width - pad * 2
        val mid = size.height / 2
        val amp = size.height / 2 - 10.dp.toPx()
        val step = w / (bands.size - 1)
        fun y(g: Float) = mid - (g / BAND_RANGE) * amp

        val line = Path()
        bands.forEachIndexed { i, g ->
            val x = pad + i * step
            if (i == 0) line.moveTo(x, y(g)) else {
                val px = pad + (i - 1) * step
                val cx = (px + x) / 2
                line.cubicTo(cx, y(bands[i - 1]), cx, y(g), x, y(g))
            }
        }
        val fill = Path().apply {
            addPath(line)
            lineTo(pad + w, mid)
            lineTo(pad, mid)
            close()
        }
        drawLine(ink.copy(alpha = 0.15f), Offset(0f, mid), Offset(size.width, mid), 1.dp.toPx())
        drawPath(fill, Brush.verticalGradient(listOf(accent.copy(alpha = 0.35f), accent.copy(alpha = 0.05f), accent.copy(alpha = 0.35f))))
        drawPath(line, accent, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
    }
}

/**
 * A vertical fader whose fill grows from the 0 dB line toward the value, so a flat EQ
 * looks flat. Drag anywhere on the column; double-tap resets.
 */
@Composable
private fun EqFader(
    value: Float,
    range: Float,
    label: String,
    accent: Color,
    ink: Color,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val latestValue by rememberUpdatedState(value)
    val latestChange by rememberUpdatedState(onValueChange)
    val latestReset by rememberUpdatedState(onReset)
    val latestEnabled by rememberUpdatedState(enabled)

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            formatShort(value),
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (value == 0f) ink.copy(alpha = 0.45f) else accent,
            maxLines = 1
        )
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(range) {
                    detectTapGestures(onDoubleTap = {
                        if (latestEnabled) {
                            latestReset()
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    })
                }
                .pointerInput(range) {
                    var dragValue = 0f
                    detectDragGestures(
                        onDragStart = { dragValue = latestValue },
                        onDrag = { change, delta ->
                            if (!latestEnabled) return@detectDragGestures
                            change.consume()
                            val perPx = (range * 2) / size.height
                            val before = dragValue
                            dragValue = (dragValue - delta.y * perPx).coerceIn(-range, range)
                            val crossedZero = (before > 0f) != (dragValue > 0f) && before != 0f
                            if (crossedZero || (abs(dragValue) == range && abs(before) != range)) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            latestChange(dragValue)
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val trackW = 6.dp.toPx()
                val left = (size.width - trackW) / 2
                val mid = size.height / 2
                val usable = size.height / 2 - 6.dp.toPx()
                val y = mid - (value / range) * usable
                val r = CornerRadius(trackW / 2)
                drawRoundRect(ink.copy(alpha = 0.12f), Offset(left, 0f), Size(trackW, size.height), r)
                // Fill from 0 dB to the value.
                val top = minOf(mid, y)
                val h = abs(mid - y)
                if (h > 0.5f) drawRoundRect(accent, Offset(left, top), Size(trackW, h), r)
                drawLine(ink.copy(alpha = 0.3f), Offset(left - 4.dp.toPx(), mid), Offset(left + trackW + 4.dp.toPx(), mid), 1.dp.toPx())
                // Thumb.
                val thumbW = 22.dp.toPx().coerceAtMost(size.width)
                val thumbH = 8.dp.toPx()
                drawRoundRect(
                    color = if (value == 0f) ink.copy(alpha = 0.85f) else accent,
                    topLeft = Offset((size.width - thumbW) / 2, y - thumbH / 2),
                    size = Size(thumbW, thumbH),
                    cornerRadius = CornerRadius(thumbH / 2)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(label, fontSize = 10.sp, fontWeight = FontWeight.Medium, color = ink.copy(alpha = 0.7f), maxLines = 1)
    }
}

private fun formatShort(value: Float): String {
    val r = value.roundToInt()
    return if (r > 0) "+$r" else "$r"
}

/** Horizontal 0–100% control with its label and value inside the bar. */
@Composable
private fun LevelBar(
    label: String,
    value: Float,
    accent: Color,
    ink: Color,
    enabled: Boolean,
    onValueChange: (Float) -> Unit
) {
    val latestChange by rememberUpdatedState(onValueChange)
    val latestEnabled by rememberUpdatedState(enabled)
    Box(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(ink.copy(alpha = 0.08f))
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    if (latestEnabled) latestChange((offset.x / size.width).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    if (!latestEnabled) return@detectHorizontalDragGestures
                    change.consume()
                    latestChange((change.position.x / size.width).coerceIn(0f, 1f))
                }
            }
    ) {
        Box(
            Modifier
                .fillMaxWidth(value.coerceIn(0f, 1f))
                .height(48.dp)
                .background(accent.copy(alpha = 0.55f))
        )
        Row(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = ink, modifier = Modifier.weight(1f))
            Text("${(value * 100).roundToInt()}%", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = ink.copy(alpha = 0.8f))
        }
    }
}

@Composable
private fun PresetChip(
    name: String,
    selected: Boolean,
    accent: Color,
    ink: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(50),
        color = if (selected) accent else ink.copy(alpha = 0.08f),
        contentColor = if (selected) Color.White else ink
    ) {
        Text(
            name,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun ActionPill(
    icon: ImageVector,
    label: String,
    ink: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(50),
        color = ink.copy(alpha = 0.08f),
        contentColor = ink,
        modifier = modifier.alpha(if (enabled) 1f else 0.5f)
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
            Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}
