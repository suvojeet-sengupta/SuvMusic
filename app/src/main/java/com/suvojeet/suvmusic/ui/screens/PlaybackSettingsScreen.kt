package com.suvojeet.suvmusic.ui.screens

import com.suvojeet.suvmusic.ui.components.rememberControlledSliderState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PhoneCallback
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.koin.compose.viewmodel.koinViewModel
import com.suvojeet.suvmusic.data.model.*
import com.suvojeet.suvmusic.core.model.AudioQuality
import com.suvojeet.suvmusic.core.model.DownloadQuality
import com.suvojeet.suvmusic.core.model.HapticsIntensity
import com.suvojeet.suvmusic.core.model.HapticsMode
import com.suvojeet.suvmusic.core.model.VideoQuality
import com.suvojeet.suvmusic.core.model.MusicSource
import com.suvojeet.suvmusic.ui.components.LanguageSelectionDialog
import com.suvojeet.suvmusic.ui.viewmodel.SettingsViewModel
import com.suvojeet.suvmusic.util.MusicHapticsManager
import com.suvojeet.suvmusic.ui.theme.SquircleShape
import com.suvojeet.suvmusic.ui.theme.PillShape
import com.suvojeet.suvmusic.util.dpadFocusable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import androidx.compose.material3.HorizontalDivider as M3HorizontalDivider
import com.suvojeet.suvmusic.ui.components.SettingsCard
import com.suvojeet.suvmusic.ui.components.SettingsSwitchRow

/**
 * Playback settings screen with Material 3 Expressive design.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackSettingsScreen(
    viewModel: SettingsViewModel = koinViewModel(),
    onBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    var showWifiAudioQualitySheet by remember { mutableStateOf(false) }
    var showMobileAudioQualitySheet by remember { mutableStateOf(false) }
    var showVideoQualitySheet by remember { mutableStateOf(false) }
    var showDownloadQualitySheet by remember { mutableStateOf(false) }
    var showMusicSourceSheet by remember { mutableStateOf(false) }
    var showDoubleTapSeekSheet by remember { mutableStateOf(false) }
    var showHapticsModeSheet by remember { mutableStateOf(false) }
    var showHapticsIntensitySheet by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    
    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden)
    val downloadSheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden)
    val videoSheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden)
    val musicSourceSheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden)
    val doubleTapSeekSheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden)
    val hapticsModeSheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden)
    val hapticsIntensitySheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden)

    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val sessionManager = remember { com.suvojeet.suvmusic.data.SessionManager(context) }
    val showCodecInfo by sessionManager.showCodecInfoFlow
        .collectAsStateWithLifecycle(initialValue = false)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Playback", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    Box(
                        modifier = Modifier
                            .dpadFocusable(
                                onClick = onBack,
                                shape = CircleShape,
                            )
                            .padding(8.dp)
                    ) {
                        Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(bottom = com.suvojeet.suvmusic.ui.components.settingsBottomPadding())
        ) {
            // Music Source
            item {
                PlaybackSectionTitle("Music Source")
                SettingsCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                    PlaybackNavigationItem(
                        icon = Icons.Default.MusicNote,
                        title = "Primary Source",
                        subtitle = when (uiState.musicSource) {
                            MusicSource.YOUTUBE -> "YouTube Music (256 kbps)"
                            MusicSource.REMOTE -> "HQ Audio (320 kbps)"
                        },
                        onClick = { showMusicSourceSheet = true }
                    )

                    HorizontalDivider()

                    SettingsSwitchRow(
                        icon = Icons.Default.Download,
                        title = "Download in HQ Audio",
                        subtitle = if (uiState.preferRemoteAudio) "Use HQ Audio when a matching track is found"
                                   else "Always download from YouTube Music",
                        checked = uiState.preferRemoteAudio,
                        onCheckedChange = { viewModel.setPreferRemoteAudio(it) }
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))
            }

            // Content Preferences
            item {
                PlaybackSectionTitle("Content Preferences")
                SettingsCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                    PlaybackNavigationItem(
                        icon = Icons.Default.Language,
                        title = "Music Languages",
                        subtitle = if (uiState.preferredLanguages.isEmpty()) "All languages"
                                   else uiState.preferredLanguages.joinToString(", "),
                        onClick = { showLanguageDialog = true }
                    )
                    
                    HorizontalDivider()

                    SettingsSwitchRow(
                        icon = Icons.Default.History,
                        title = "Sync with YouTube History",
                        subtitle = "Add played songs to your YouTube watch history",
                        checked = uiState.youtubeHistorySyncEnabled,
                        onCheckedChange = { viewModel.setYouTubeHistorySyncEnabled(it) }
                    )

                    HorizontalDivider()

                    SettingsSwitchRow(
                        icon = Icons.Default.DataSaverOn,
                        title = "Home Data Saver",
                        subtitle = "On mobile data, load only the main home feed",
                        checked = uiState.homeDataSaver,
                        onCheckedChange = { viewModel.setHomeDataSaver(it) }
                    )

                    val hiddenHomeCount = sessionManager.hiddenHomeItemsFlow
                        .collectAsState(initial = emptySet()).value.size
                    if (hiddenHomeCount > 0) {
                        HorizontalDivider()

                        PlaybackNavigationItem(
                            icon = Icons.Default.VisibilityOff,
                            title = "Removed from Home",
                            subtitle = "$hiddenHomeCount hidden · tap to show them again",
                            onClick = { scope.launch { sessionManager.clearHiddenHomeItems() } }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
            
            // Audio Section
            item {
                PlaybackSectionTitle("Audio")
                SettingsCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                    PlaybackNavigationItem(
                        icon = Icons.Default.HighQuality,
                        title = "Wi-Fi Streaming Quality",
                        subtitle = getAudioQualityLabel(uiState.wifiAudioQuality, uiState.musicSource),
                        onClick = { showWifiAudioQualitySheet = true }
                    )

                    HorizontalDivider()

                    PlaybackNavigationItem(
                        icon = Icons.Default.HighQuality,
                        title = "Mobile Streaming Quality",
                        subtitle = getAudioQualityLabel(uiState.mobileAudioQuality, uiState.musicSource),
                        onClick = { showMobileAudioQualitySheet = true }
                    )

                    HorizontalDivider()

                    PlaybackNavigationItem(
                        icon = Icons.Default.HighQuality,
                        title = "Video Quality",
                        subtitle = uiState.videoQuality.label,
                        onClick = { showVideoQualitySheet = true }
                    )
                    
                    HorizontalDivider()

                    PlaybackNavigationItem(
                        icon = Icons.Default.Download,
                        title = "Download Quality",
                        subtitle = getDownloadQualityLabel(uiState.downloadQuality, uiState.musicSource),
                        onClick = { showDownloadQualitySheet = true }
                    )

                    HorizontalDivider()

                    SettingsSwitchRow(
                        icon = Icons.Default.MusicNote,
                        title = "Headphone Crossfeed",
                        subtitle = "More natural stereo imaging for headphones",
                        checked = uiState.crossfeedEnabled,
                        onCheckedChange = { viewModel.setCrossfeedEnabled(it) }
                    )

                    HorizontalDivider()

                    SettingsSwitchRow(
                        icon = Icons.Default.Info,
                        title = "Show Codec",
                        subtitle = "Show the codec and bitrate of the playing song on the player",
                        checked = showCodecInfo,
                        onCheckedChange = { scope.launch { sessionManager.setShowCodecInfo(it) } }
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
            
            // Track Transitions
            item {
                PlaybackSectionTitle("Track Transitions")
                SettingsCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                    SettingsSwitchRow(
                        icon = Icons.Default.GraphicEq,
                        title = "Gapless Playback",
                        subtitle = "Seamlessly transitions between songs without any pause",
                        checked = uiState.gaplessPlaybackEnabled,
                        onCheckedChange = { viewModel.setGaplessPlayback(it) }
                    )
                    
                    HorizontalDivider()

                    SettingsSwitchRow(
                        icon = Icons.Default.FastForward,
                        title = "Preload Next Song",
                        subtitle = "Start loading the next song early for instant playback",
                        checked = uiState.nextSongPreloadingEnabled,
                        onCheckedChange = { viewModel.setNextSongPreloadingEnabled(it) }
                    )
                    
                    if (uiState.nextSongPreloadingEnabled) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Start Preloading After",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                Text(
                                    text = "${uiState.nextSongPreloadDelay}s",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            
                            Slider(
                                state = rememberControlledSliderState(value = uiState.nextSongPreloadDelay.toFloat(), valueRange = 0f..30f, steps = 29),
                                onValueChange = { viewModel.setNextSongPreloadDelay(it.toInt()) },)
                        }
                    }
                    
                    HorizontalDivider()

                    SettingsSwitchRow(
                        icon = Icons.Default.Refresh,
                        title = "Keep Playing",
                        subtitle = "Keep the queue playing by adding related songs when autoplay or radio is on",
                        checked = uiState.automixEnabled,
                        onCheckedChange = { viewModel.setAutomix(it) }
                    )

                    HorizontalDivider()

                    SettingsSwitchRow(
                        icon = Icons.Default.Shuffle,
                        title = "AutoMix",
                        subtitle = "Blend each song into the next, starting the mix when the current song fades out",
                        checked = uiState.smartMixEnabled,
                        onCheckedChange = { viewModel.setSmartMix(it) }
                    )

                    HorizontalDivider()

                    // Crossfade
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Crossfade",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            val crossLabel = when {
                                uiState.crossfadeMs > 0 -> "${uiState.crossfadeMs / 1000f}s"
                                uiState.smartMixEnabled -> "Auto (${com.suvojeet.suvmusic.player.CrossfadeController.DEFAULT_MIX_MS / 1000}s)"
                                else -> "Off"
                            }
                            Text(
                                text = crossLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Slider(
                            // 0, 500, 1000, ... 12000
                            state = rememberControlledSliderState(value = uiState.crossfadeMs.toFloat(), valueRange = 0f..12000f, steps = 23),
                            onValueChange = { viewModel.setCrossfadeMs(it.toInt()) },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }

            // Volume Controls
            item {
                PlaybackSectionTitle("Volume")
                SettingsCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                    SettingsSwitchRow(
                        icon = Icons.AutoMirrored.Filled.VolumeUp,
                        title = "In-App Volume Slider",
                        subtitle = "Show volume slider overlay when adjusting volume",
                        checked = uiState.volumeSliderEnabled,
                        onCheckedChange = { viewModel.setVolumeSliderEnabled(it) }
                    )

                    HorizontalDivider()

                    SettingsSwitchRow(
                        icon = Icons.Default.Equalizer,
                        title = "Volume Normalization",
                        subtitle = "Evens out loud and quiet tracks so every song plays at a similar volume. Off by default.",
                        checked = uiState.volumeNormalizationEnabled,
                        onCheckedChange = { viewModel.setVolumeNormalizationEnabled(it) }
                    )

                    HorizontalDivider()

                    SettingsSwitchRow(
                        icon = Icons.Default.MusicNote,
                        title = "Play During Calls",
                        subtitle = "Keep music playing during Google Meet or phone calls",
                        checked = uiState.ignoreAudioFocusDuringCalls,
                        onCheckedChange = { viewModel.setIgnoreAudioFocusDuringCalls(it) }
                    )

                    HorizontalDivider()

                    SettingsSwitchRow(
                        icon = Icons.AutoMirrored.Filled.PhoneCallback,
                        title = "Auto-resume After Calls",
                        subtitle = "Automatically resume playback when a call ends",
                        checked = uiState.autoResumeAfterCall,
                        onCheckedChange = { viewModel.setAutoResumeAfterCall(it) }
                    )

                    HorizontalDivider()

                    SettingsSwitchRow(
                        icon = Icons.AutoMirrored.Filled.VolumeUp,
                        title = "Volume Boost",
                        subtitle = "Boost volume beyond 100%. Use with caution.",
                        checked = uiState.volumeBoostEnabled,
                        onCheckedChange = { viewModel.setVolumeBoostEnabled(it) }
                    )

                    if (uiState.volumeBoostEnabled) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Boost Amount",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                Text(
                                    text = "+${(uiState.volumeBoostAmount * 0.15).toInt()} dB",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            
                            Slider(
                                state = rememberControlledSliderState(value = uiState.volumeBoostAmount.toFloat(), valueRange = 0f..100f, steps = 19),
                                onValueChange = { viewModel.setVolumeBoostAmount(it.toInt()) },)
                        }
                    }

                    HorizontalDivider()

                    SettingsSwitchRow(
                        icon = Icons.Default.HighQuality,
                        title = "Audio Offload",
                        subtitle = "Use specialized audio hardware for playback. Saves battery.",
                        checked = uiState.audioOffloadEnabled,
                        onCheckedChange = { viewModel.setAudioOffloadEnabled(it) }
                    )

                    HorizontalDivider()

                    SettingsSwitchRow(
                        icon = Icons.Default.Language,
                        title = "Spatial Audio (Audio AR)",
                        subtitle = "Rotate soundstage based on device rotation. Needs headphones.",
                        checked = uiState.audioArEnabled,
                        onCheckedChange = { viewModel.setAudioArEnabled(it) }
                    )

                    if (uiState.audioArEnabled) {
                        Column(modifier = Modifier.padding(bottom = 8.dp)) {
                            SettingsSwitchRow(
                                icon = Icons.Default.Refresh,
                                title = "Auto-Calibration",
                                subtitle = "Automatically adjust center point if head is stable",
                                checked = uiState.audioArAutoCalibrate,
                                onCheckedChange = { viewModel.setAudioArAutoCalibrate(it) }
                            )

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Soundstage Depth (Sensitivity)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.weight(1f))
                                    Text(
                                        text = String.format("%.1fx", uiState.audioArSensitivity),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                
                                Slider(
                                    state = rememberControlledSliderState(value = uiState.audioArSensitivity, valueRange = 0.5f..2.5f, steps = 19),
                                    onValueChange = { viewModel.setAudioArSensitivity(it) },)
                            }

                            PlaybackNavigationItem(
                                icon = Icons.Default.Refresh,
                                title = "Recenter Audio",
                                subtitle = "Set current direction as front",
                                onClick = { viewModel.calibrateAudioAr() }
                            )

                            // Spatial intensity — separate from head-tracking
                            // sensitivity. Drives the static azimuth sweep
                            // and crossfeed strength applied by the
                            // SpatialAudioProcessor, so users on speakers
                            // or wired headphones (where head tracking
                            // doesn't apply) still have a knob.
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Spatial Intensity",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.weight(1f))
                                    Text(
                                        text = "${uiState.spatialAudioStrength}%",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Slider(
                                    state = rememberControlledSliderState(value = uiState.spatialAudioStrength.toFloat(), valueRange = 0f..100f, steps = 19),
                                    onValueChange = { viewModel.setSpatialAudioStrength(it.toInt()) },)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }

            // Gestures
            item {
                PlaybackSectionTitle("Gestures")
                SettingsCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                    SettingsSwitchRow(
                        icon = Icons.Default.Gesture,
                        title = "Swipe Down to Dismiss",
                        subtitle = "Swipe down on mini player to stop and close",
                        checked = uiState.swipeDownToDismissEnabled,
                        onCheckedChange = { viewModel.setSwipeDownToDismissEnabled(it) }
                    )

                    HorizontalDivider()

                    PlaybackNavigationItem(
                        icon = Icons.Default.Gesture,
                        title = "Double Tap to Seek",
                        subtitle = "${uiState.doubleTapSeekSeconds} seconds",
                        onClick = { showDoubleTapSeekSheet = true }
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
            
            // Music Haptics Section
            item {
                PlaybackSectionTitle("Music Haptics")
                SettingsCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                    SettingsSwitchRow(
                        icon = Icons.Default.Vibration,
                        title = "Music Haptics",
                        subtitle = "Feel the music with taps & vibrations synced to the beat",
                        checked = uiState.musicHapticsEnabled,
                        onCheckedChange = { viewModel.setMusicHapticsEnabled(it) }
                    )
                    
                    if (uiState.musicHapticsEnabled) {
                        Column {
                            HorizontalDivider()
                            PlaybackNavigationItem(
                                icon = Icons.Default.Vibration,
                                title = "Haptics Mode",
                                subtitle = when (uiState.hapticsMode) {
                                    HapticsMode.OFF -> "Disabled"
                                    HapticsMode.BASIC -> "Basic (Strong beats only)"
                                    HapticsMode.ADVANCED -> "Advanced (Full analysis)"
                                    HapticsMode.CUSTOM -> "Custom"
                                },
                                onClick = { showHapticsModeSheet = true }
                            )
                            
                            HorizontalDivider()
                            PlaybackNavigationItem(
                                icon = Icons.Default.Vibration,
                                title = "Vibration Intensity",
                                subtitle = uiState.hapticsIntensity.displayName,
                                onClick = { showHapticsIntensitySheet = true }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(32.dp))
            }

            // TEMPORARY: HQ source diagnostics recorder. Remove this item together with
            // HqDiagnostics and its log() call sites once field debugging is done.
            item {
                val context = androidx.compose.ui.platform.LocalContext.current
                val diagRecording by com.suvojeet.suvmusic.util.HqDiagnostics.active.collectAsState()
                PlaybackSectionTitle("HQ Diagnostics (temporary)")
                SettingsCard(modifier = Modifier.padding(horizontal = 16.dp)) {
                    PlaybackNavigationItem(
                        icon = if (diagRecording) Icons.Default.StopCircle else Icons.Default.BugReport,
                        title = if (diagRecording) "Stop & share HQ log" else "Start HQ source logging",
                        subtitle = if (diagRecording)
                            "Recording… play a few songs, then tap here to stop and share"
                        else
                            "Records why songs play from HQ or fall back to YouTube",
                        onClick = {
                            if (!diagRecording) {
                                if (com.suvojeet.suvmusic.util.HqDiagnostics.start(context)) {
                                    com.suvojeet.suvmusic.util.SnackbarUtil.showMessage(
                                        "HQ logging started — play a few songs, then come back and stop it",
                                        com.suvojeet.suvmusic.util.SnackbarUtil.Duration.SHORT
                                    )
                                }
                            } else {
                                val logFile = com.suvojeet.suvmusic.util.HqDiagnostics.stop()
                                if (logFile != null) {
                                    try {
                                        val uri = androidx.core.content.FileProvider.getUriForFile(
                                            context, "${context.packageName}.provider", logFile
                                        )
                                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(android.content.Intent.EXTRA_STREAM, uri)
                                            putExtra(android.content.Intent.EXTRA_SUBJECT, "SuvMusic HQ diagnostics log")
                                            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(
                                            android.content.Intent.createChooser(send, "Share HQ diagnostics log").apply {
                                                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                        )
                                    } catch (e: Exception) {
                                        com.suvojeet.suvmusic.util.SnackbarUtil.showMessage(
                                            "Couldn't share log: ${e.message}",
                                            com.suvojeet.suvmusic.util.SnackbarUtil.Duration.SHORT
                                        )
                                    }
                                }
                            }
                        }
                    )
                }
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }

    // Wi-Fi Audio Quality Bottom Sheet
    if (showWifiAudioQualitySheet) {
        com.suvojeet.suvmusic.ui.components.glass.GlassModalBottomSheet(
            onDismissRequest = { showWifiAudioQualitySheet = false },
            sheetState = sheetState,
            fallbackContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(
                    text = "Wi-Fi Audio Quality",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 16.dp, start = 8.dp)
                )
                
                AudioQuality.entries.forEach { quality ->
                    ListItem(
                        content = { Text(getAudioQualityLabel(quality, uiState.musicSource)) },
                        leadingContent = {
                            RadioButton(
                                selected = uiState.wifiAudioQuality == quality,
                                onClick = null
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .dpadFocusable(
                                onClick = {
                                    viewModel.setWifiAudioQuality(quality)
                                    scope.launch {
                                        sheetState.hide()
                                        showWifiAudioQualitySheet = false
                                    }
                                },
                                shape = SquircleShape
                            )
                            .padding(horizontal = 8.dp),
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )
                }
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }

    // Mobile Audio Quality Bottom Sheet
    if (showMobileAudioQualitySheet) {
        com.suvojeet.suvmusic.ui.components.glass.GlassModalBottomSheet(
            onDismissRequest = { showMobileAudioQualitySheet = false },
            sheetState = sheetState,
            fallbackContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(
                    text = "Mobile Audio Quality",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 16.dp, start = 8.dp)
                )
                
                AudioQuality.entries.forEach { quality ->
                    ListItem(
                        content = { Text(getAudioQualityLabel(quality, uiState.musicSource)) },
                        leadingContent = {
                            RadioButton(
                                selected = uiState.mobileAudioQuality == quality,
                                onClick = null
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .dpadFocusable(
                                onClick = {
                                    viewModel.setMobileAudioQuality(quality)
                                    scope.launch {
                                        sheetState.hide()
                                        showMobileAudioQualitySheet = false
                                    }
                                },
                                shape = SquircleShape
                            )
                            .padding(horizontal = 8.dp),
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )
                }
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
    
    // Video Quality Bottom Sheet
    if (showVideoQualitySheet) {
        com.suvojeet.suvmusic.ui.components.glass.GlassModalBottomSheet(
            onDismissRequest = { showVideoQualitySheet = false },
            sheetState = videoSheetState,
            fallbackContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(
                    text = "Video Quality",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 16.dp, start = 8.dp)
                )

                VideoQuality.entries.forEach { quality ->
                    ListItem(
                        content = { Text(quality.label) },
                        leadingContent = {
                            RadioButton(
                                selected = uiState.videoQuality == quality,
                                onClick = null
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .dpadFocusable(
                                onClick = {
                                    viewModel.setVideoQuality(quality)
                                    scope.launch {
                                        videoSheetState.hide()
                                        showVideoQualitySheet = false
                                    }
                                },
                                shape = SquircleShape
                            )
                            .padding(horizontal = 8.dp),
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )
                }
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }

    if (showDownloadQualitySheet) {
        com.suvojeet.suvmusic.ui.components.glass.GlassModalBottomSheet(
            onDismissRequest = { showDownloadQualitySheet = false },
            sheetState = downloadSheetState,
            fallbackContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(
                    text = "Download Quality",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 8.dp, start = 8.dp)
                )
                
                Text(
                    text = "Lower quality = smaller file size",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 16.dp, start = 8.dp)
                )
                
                DownloadQuality.entries.forEach { quality ->
                    ListItem(
                        content = { Text(getDownloadQualityLabel(quality, uiState.musicSource)) },
                        leadingContent = {
                            RadioButton(
                                selected = uiState.downloadQuality == quality,
                                onClick = null
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .dpadFocusable(
                                onClick = {
                                    viewModel.setDownloadQuality(quality)
                                    scope.launch {
                                        downloadSheetState.hide()
                                        showDownloadQualitySheet = false
                                    }
                                },
                                shape = SquircleShape
                            )
                            .padding(horizontal = 8.dp),
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )
                }
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }

    // Music Source Bottom Sheet
    if (showMusicSourceSheet) {
        com.suvojeet.suvmusic.ui.components.glass.GlassModalBottomSheet(
            onDismissRequest = { showMusicSourceSheet = false },
            sheetState = musicSourceSheetState,
            fallbackContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(
                    text = "Primary Music Source",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 8.dp, start = 8.dp)
                )
                
                Text(
                    text = "Choose where SuvMusic streams from. HQ Audio (320 kbps) plays everywhere — " +
                        "home, search, queue and next/previous. If a track has no HQ match, " +
                        "SuvMusic tells you and falls back to YouTube automatically.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 16.dp, start = 8.dp)
                )

                val sourceOptions = buildList {
                    add(MusicSource.YOUTUBE to "YouTube Music (256 kbps max)")
                    add(MusicSource.REMOTE to "HQ Audio (320 kbps)")
                }
                
                sourceOptions.forEach { (source, label) ->
                    ListItem(
                        content = { Text(label) },
                        leadingContent = {
                            RadioButton(
                                selected = uiState.musicSource == source,
                                onClick = null
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .dpadFocusable(
                                onClick = {
                                    viewModel.setMusicSource(source)
                                    scope.launch {
                                        musicSourceSheetState.hide()
                                        showMusicSourceSheet = false
                                    }
                                },
                                shape = SquircleShape
                            )
                            .padding(horizontal = 8.dp),
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )
                }
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }

    // Double Tap Seek Sheet
    if (showDoubleTapSeekSheet) {
        com.suvojeet.suvmusic.ui.components.glass.GlassModalBottomSheet(
            onDismissRequest = { showDoubleTapSeekSheet = false },
            sheetState = doubleTapSeekSheetState,
            fallbackContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(
                    text = "Double Tap to Seek",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 16.dp, start = 8.dp)
                )
                
                val options = listOf(5, 10, 15, 30)
                
                options.forEach { seconds ->
                    ListItem(
                        content = { Text("$seconds seconds") },
                        leadingContent = {
                            RadioButton(
                                selected = uiState.doubleTapSeekSeconds == seconds,
                                onClick = null
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .dpadFocusable(
                                onClick = {
                                    viewModel.setDoubleTapSeekSeconds(seconds)
                                    scope.launch {
                                        doubleTapSeekSheetState.hide()
                                        showDoubleTapSeekSheet = false
                                    }
                                },
                                shape = SquircleShape
                            )
                            .padding(horizontal = 8.dp),
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )
                }
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
    
    // Haptics Mode Bottom Sheet
    if (showHapticsModeSheet) {
        com.suvojeet.suvmusic.ui.components.glass.GlassModalBottomSheet(
            onDismissRequest = { showHapticsModeSheet = false },
            sheetState = hapticsModeSheetState,
            fallbackContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(
                    text = "Haptics Mode",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 8.dp, start = 8.dp)
                )
                
                Text(
                    text = "Choose how sensitive the haptic feedback should be",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 16.dp, start = 8.dp)
                )
                
                HapticsMode.entries.filter { it != HapticsMode.OFF }.forEach { mode ->
                    val (label, description) = when (mode) {
                        HapticsMode.BASIC -> "Basic" to "Responds to strong beats only"
                        HapticsMode.ADVANCED -> "Advanced" to "Full audio spectrum analysis"
                        HapticsMode.CUSTOM -> "Custom" to "Fine-tuned for your preference"
                        else -> "" to ""
                    }
                    
                    ListItem(
                        content = { Text(label) },
                        supportingContent = { Text(description) },
                        leadingContent = {
                            RadioButton(
                                selected = uiState.hapticsMode == mode,
                                onClick = null
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .dpadFocusable(
                                onClick = {
                                    viewModel.setHapticsMode(mode)
                                    scope.launch {
                                        hapticsModeSheetState.hide()
                                        showHapticsModeSheet = false
                                    }
                                },
                                shape = SquircleShape
                            )
                            .padding(horizontal = 8.dp),
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )
                }
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }

    // Haptics Intensity Bottom Sheet
    if (showHapticsIntensitySheet) {
        com.suvojeet.suvmusic.ui.components.glass.GlassModalBottomSheet(
            onDismissRequest = { showHapticsIntensitySheet = false },
            sheetState = hapticsIntensitySheetState,
            fallbackContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(
                    text = "Vibration Intensity",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 8.dp, start = 8.dp)
                )
                
                Text(
                    text = "Adjust how strong the vibrations feel",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 16.dp, start = 8.dp)
                )
                
                HapticsIntensity.entries.forEach { intensity ->
                    ListItem(
                        content = { Text(intensity.displayName) },
                        leadingContent = {
                            RadioButton(
                                selected = uiState.hapticsIntensity == intensity,
                                onClick = null
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .dpadFocusable(
                                onClick = {
                                    viewModel.setHapticsIntensity(intensity)
                                    scope.launch {
                                        hapticsIntensitySheetState.hide()
                                        showHapticsIntensitySheet = false
                                    }
                                },
                                shape = SquircleShape
                            )
                            .padding(horizontal = 8.dp),
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )
                }
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }

    if (showLanguageDialog) {
        LanguageSelectionDialog(
            initialSelection = uiState.preferredLanguages,
            onDismiss = { showLanguageDialog = false },
            onSave = { languages ->
                viewModel.setPreferredLanguages(languages)
                showLanguageDialog = false
            }
        )
    }
}

@Composable
private fun PlaybackSectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
    )
}

@Composable
private fun HorizontalDivider() {
    M3HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)
    )
}

@Composable
private fun PlaybackNavigationItem(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    onClick: () -> Unit
) {
    ListItem(
        content = { Text(title, fontWeight = FontWeight.Medium) },
        supportingContent = subtitle?.let { { Text(it, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) } },
        leadingContent = {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(SquircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon, 
                    contentDescription = null, 
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        },
        trailingContent = {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            )
        },
        modifier = Modifier
            .dpadFocusable(onClick = onClick, shape = SquircleShape)
            .clip(SquircleShape),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
    )
}

private fun getAudioQualityLabel(quality: AudioQuality, source: MusicSource): String {
    return if (source == MusicSource.REMOTE) {
        when (quality) {
            AudioQuality.LOW -> "Low (96 kbps)"
            AudioQuality.MEDIUM -> "Standard (160 kbps)"
            AudioQuality.HIGH -> "High (320 kbps)"
            AudioQuality.AUTO -> "Auto (Adaptive)"
        }
    } else {
        when (quality) {
            AudioQuality.LOW -> "Low (48 kbps)"
            AudioQuality.MEDIUM -> "Normal (128 kbps)"
            AudioQuality.HIGH -> "High (256 kbps)"
            AudioQuality.AUTO -> "Auto (Adaptive)"
        }
    }
}

private fun getDownloadQualityLabel(quality: DownloadQuality, source: MusicSource): String {
    return if (source == MusicSource.REMOTE) {
        when (quality) {
            DownloadQuality.LOW -> "Low (96 kbps)"
            DownloadQuality.MEDIUM -> "Standard (160 kbps)"
            DownloadQuality.HIGH -> "High (320 kbps)"
        }
    } else {
        when (quality) {
            DownloadQuality.LOW -> "Low (48 kbps) • Saves data"
            DownloadQuality.MEDIUM -> "Medium (128 kbps)"
            DownloadQuality.HIGH -> "High (256 kbps)"
        }
    }
}
