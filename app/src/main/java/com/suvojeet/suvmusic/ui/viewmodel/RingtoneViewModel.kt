package com.suvojeet.suvmusic.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.util.RingtoneHelper
import com.suvojeet.suvmusic.util.RingtoneResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Which permission the ringtone flow is waiting for. */
enum class RingtonePermission {
    /** Android 9 and below: write access to the public Ringtones folder. */
    STORAGE,

    /** "Modify system settings", needed to change the default ringtone. */
    WRITE_SETTINGS
}

data class RingtoneUiState(
    val targetSong: Song? = null,
    // Permission step
    val pendingPermission: RingtonePermission? = null,
    /** True after the user came back (or answered) without granting the permission. */
    val permissionDenied: Boolean = false,
    // Trim step
    val showTrimmer: Boolean = false,
    /** False when the clip can only be saved, not set as the default ringtone. */
    val canSetDefault: Boolean = true,
    // Progress / result step
    val showProgress: Boolean = false,
    val progress: Float = 0f,
    val statusMessage: String = "",
    val isComplete: Boolean = false,
    val isSuccess: Boolean = false,
    val isDefaultSet: Boolean = false,
    val ringtoneUri: Uri? = null
)

class RingtoneViewModel @Inject constructor(
    private val ringtoneHelper: RingtoneHelper
) : ViewModel() {

    private val _uiState = MutableStateFlow(RingtoneUiState())
    val uiState: StateFlow<RingtoneUiState> = _uiState.asStateFlow()

    private var job: Job? = null
    private var awaitingSettingsReturn = false
    private var lastRequest: Triple<Song, Long, Long>? = null

    /** Entry point from the song menu: checks permissions, then opens the trimmer. */
    fun start(song: Song) {
        if (job?.isActive == true) return
        awaitingSettingsReturn = false
        _uiState.value = RingtoneUiState(targetSong = song)
        advance()
    }

    /** Moves to the next step for the current song: missing permission prompt or the trimmer. */
    private fun advance(skipSettings: Boolean = false) {
        val song = _uiState.value.targetSong ?: return
        val missing = when {
            ringtoneHelper.needsStoragePermission() -> RingtonePermission.STORAGE
            !skipSettings && !ringtoneHelper.hasSettingsPermission() -> RingtonePermission.WRITE_SETTINGS
            else -> null
        }
        _uiState.update {
            if (missing != null) {
                it.copy(
                    targetSong = song,
                    pendingPermission = missing,
                    permissionDenied = it.pendingPermission == missing && it.permissionDenied,
                    showTrimmer = false
                )
            } else {
                it.copy(
                    targetSong = song,
                    pendingPermission = null,
                    permissionDenied = false,
                    showTrimmer = true,
                    canSetDefault = ringtoneHelper.hasSettingsPermission()
                )
            }
        }
    }

    /** Result of the runtime storage permission request (Android 9 and below). */
    fun onStoragePermissionResult(granted: Boolean) {
        if (granted) {
            advance()
        } else {
            _uiState.update { it.copy(permissionDenied = true) }
        }
    }

    /** Opens the system "Modify system settings" screen; [onResume] picks up the result. */
    fun openWriteSettings(activityContext: Context) {
        awaitingSettingsReturn = ringtoneHelper.requestSettingsPermission(activityContext)
        if (!awaitingSettingsReturn) {
            _uiState.update { it.copy(permissionDenied = true) }
        }
    }

    /** Call when the screen resumes, so the flow continues after the user returns from settings. */
    fun onResume() {
        if (!awaitingSettingsReturn) return
        awaitingSettingsReturn = false
        if (_uiState.value.pendingPermission != RingtonePermission.WRITE_SETTINGS) return
        if (ringtoneHelper.hasSettingsPermission()) {
            advance()
        } else {
            _uiState.update { it.copy(permissionDenied = true) }
        }
    }

    /** Continue without Modify system settings: the clip is saved, the user picks it later. */
    fun continueWithoutSettings() {
        awaitingSettingsReturn = false
        advance(skipSettings = true)
    }

    fun dismissPermissionPrompt() {
        awaitingSettingsReturn = false
        _uiState.update { it.copy(pendingPermission = null, permissionDenied = false) }
    }

    fun hideTrimmer() {
        _uiState.update { it.copy(showTrimmer = false) }
    }

    suspend fun resolvePreviewUri(song: Song): String? = ringtoneHelper.resolvePreviewUri(song)

    fun setAsRingtone(song: Song, startMs: Long, endMs: Long) {
        if (job?.isActive == true) return
        lastRequest = Triple(song, startMs, endMs)
        _uiState.update {
            it.copy(
                targetSong = song,
                showTrimmer = false,
                showProgress = true,
                progress = 0f,
                statusMessage = "Starting",
                isComplete = false,
                isSuccess = false,
                isDefaultSet = false,
                ringtoneUri = null
            )
        }

        job = viewModelScope.launch {
            try {
                val result = ringtoneHelper.createRingtone(song, startMs, endMs) { p, msg ->
                    _uiState.update { state ->
                        // Ignore late progress after completion and never move backwards.
                        if (state.isComplete) state
                        else state.copy(progress = maxOf(state.progress, p), statusMessage = msg)
                    }
                }
                _uiState.update {
                    when (result) {
                        is RingtoneResult.Success -> it.copy(
                            isComplete = true,
                            isSuccess = true,
                            isDefaultSet = result.isDefault,
                            progress = 1f,
                            statusMessage = result.message,
                            ringtoneUri = result.uri
                        )
                        is RingtoneResult.Failure -> it.copy(
                            isComplete = true,
                            isSuccess = false,
                            statusMessage = result.message
                        )
                    }
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(showProgress = false, isComplete = false) }
                throw e
            }
        }
    }

    /** Re-runs the last request after a failure. */
    fun retry() {
        val (song, start, end) = lastRequest ?: return
        setAsRingtone(song, start, end)
    }

    /** Stops a running job; the helper cleans up temp files and half-written entries. */
    fun cancel() {
        job?.cancel()
        job = null
        _uiState.update { it.copy(showProgress = false) }
    }

    fun dismissProgress() {
        if (job?.isActive == true) return
        _uiState.update { it.copy(showProgress = false) }
    }

    fun openSoundSettings(activityContext: Context) {
        ringtoneHelper.openRingtoneSettings(activityContext)
        dismissProgress()
    }
}
