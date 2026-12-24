package com.suvojeet.suvmusic.ui.components

import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/**
 * A [SliderState] whose value is owned by the caller, for the state-based `Slider` overload.
 *
 * This keeps the behaviour of Material 3's deprecated `Slider(value = …)` overload: the state is
 * recreated when [steps] or [valueRange] change, and [value] is pushed into it on every
 * recomposition, so the slider always shows what the caller passes in.
 */
@Composable
fun rememberControlledSliderState(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
): SliderState {
    val state = remember(steps, valueRange) { SliderState(value, steps, valueRange) }
    state.value = value
    return state
}
