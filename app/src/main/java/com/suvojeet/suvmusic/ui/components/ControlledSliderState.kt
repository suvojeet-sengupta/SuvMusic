package com.suvojeet.suvmusic.ui.components

import androidx.compose.material3.RangeSliderState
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

/** [RangeSliderState] that follows [start]..[end] from the caller, like the old value-based RangeSlider. */
@Composable
fun rememberControlledRangeSliderState(
    start: Float,
    end: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
): RangeSliderState {
    val state = remember(steps, valueRange) { RangeSliderState(start, end, steps, valueRange) }
    // The setters clamp each thumb against the other, so move them in an order that never crosses.
    if (start > state.endValue) {
        state.endValue = end
        state.startValue = start
    } else {
        state.startValue = start
        state.endValue = end
    }
    return state
}
