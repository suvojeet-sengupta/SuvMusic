package com.suvojeet.suvmusic.ui.screens.support

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import org.koin.compose.viewmodel.koinViewModel

private const val PLAYTIME_STEP_MS = 15_000L

/**
 * Counts listening time and opens [SupportSheet] when a reminder comes due.
 * [canShow] holds the sheet back while onboarding, What's New or an update dialog is up.
 */
@Composable
fun SupportReminderHost(canShow: Boolean, viewModel: SupportViewModel = koinViewModel()) {
    var due by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(viewModel) {
        combine(viewModel.playingFlow, viewModel.promptEnabled) { playing, enabled -> playing && enabled }
            .collectLatest { counting ->
                if (!counting) return@collectLatest
                while (true) {
                    delay(PLAYTIME_STEP_MS)
                    if (viewModel.addPlaytime(PLAYTIME_STEP_MS)) due = true
                }
            }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateFlow.collectAsState()
    if (due && canShow && lifecycleState.isAtLeast(Lifecycle.State.RESUMED)) {
        SupportSheet(
            origin = SupportSheetOrigin.Reminder,
            onDismiss = { due = false },
            viewModel = viewModel
        )
    }
}
