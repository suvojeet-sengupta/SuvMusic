package com.suvojeet.suvmusic.ui.screens

import com.suvojeet.suvmusic.ui.components.rememberControlledSliderState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.animation.core.CubicBezierEasing
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.unit.Dp
import com.suvojeet.suvmusic.ui.theme.PillShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.input.pointer.pointerInput
import android.content.Intent
import com.suvojeet.suvmusic.providers.lyrics.Lyrics
import com.suvojeet.suvmusic.core.model.LyricsAnimationType
import com.suvojeet.suvmusic.providers.lyrics.LyricsProviderType
import com.suvojeet.suvmusic.core.model.LyricsTextPosition
import com.suvojeet.suvmusic.util.LyricsPdfGenerator
import com.suvojeet.suvmusic.util.MoodDetector
import com.suvojeet.suvmusic.ui.components.DynamicLyricsBackground
import com.suvojeet.suvmusic.ui.components.BounceButton
import com.suvojeet.suvmusic.ui.utils.LyricsImageGenerator
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsScreen(
    lyrics: Lyrics?,
    isFetching: Boolean,
    currentTimeProvider: () -> Long,
    artworkUrl: String?,
    onClose: () -> Unit,
    isDarkTheme: Boolean = true,
    onSeekTo: (Long) -> Unit = {},
    songTitle: String = "",
    artistName: String = "",
    songId: String = "",
    // New parameters
    duration: Long = 0L,
    isPlaying: Boolean = false,
    onPlayPause: () -> Unit = {},
    onNext: () -> Unit = {},
    onPrevious: () -> Unit = {},
    selectedProvider: com.suvojeet.suvmusic.providers.lyrics.LyricsProviderType = com.suvojeet.suvmusic.providers.lyrics.LyricsProviderType.AUTO,
    enabledProviders: Map<com.suvojeet.suvmusic.providers.lyrics.LyricsProviderType, Boolean> = emptyMap(),
    onProviderChange: (com.suvojeet.suvmusic.providers.lyrics.LyricsProviderType) -> Unit = {},
    onImportLyrics: (String) -> Unit = {},
    lyricsTextPosition: LyricsTextPosition = LyricsTextPosition.CENTER,
    lyricsAnimationType: LyricsAnimationType = LyricsAnimationType.WORD,
    lyricsLineSpacing: Float = 1.5f,
    lyricsFontSize: Float = 26f,
    lyricsBlur: Float = 2.5f,
    onLineSpacingChange: (Float) -> Unit = {},
    onFontSizeChange: (Float) -> Unit = {},
    onBlurChange: (Float) -> Unit = {},
    onTextPositionChange: (LyricsTextPosition) -> Unit = {},
    onAnimationTypeChange: (LyricsAnimationType) -> Unit = {},
    /** Artwork accent from the player's dominant colors; theme primary when unspecified. */
    accentColor: Color = Color.Unspecified,
    modifier: Modifier = Modifier
) {
    // The lyrics view paints its own artwork backdrop, so the ink is plain black/white by theme.
    val backgroundColor = if (isDarkTheme) Color.Black else Color.White
    val textColor = if (isDarkTheme) Color.White else Color.Black

    // M3E Fast Expressive color transitions
    val animatedBgColor: Color by animateColorAsState(
        targetValue = backgroundColor,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "bgColor"
    )
    val animatedTextColor: Color by animateColorAsState(
        targetValue = textColor,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "textColor"
    )

    // Accent follows the artwork's dominant color, like the player; theme primary otherwise.
    val accent = accentColor.takeOrElse { MaterialTheme.colorScheme.primary }
    val onAccent = if (accent.luminance() > 0.5f) Color.Black else Color.White

    val context = LocalContext.current
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showShareSheet by remember { mutableStateOf(false) }
    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden)
    val settingsSheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scope = rememberCoroutineScope()

    // Lyrics Settings State
    var syncOffset by remember { mutableStateOf(0L) }

    // File Picker for Lyrics
    val filePicker = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri: android.net.Uri? ->
        uri?.let {
            try {
                context.contentResolver.openInputStream(it)?.use { inputStream ->
                    val content = inputStream.bufferedReader().readText()
                    if (content.isNotBlank()) {
                        onImportLyrics(content)
                        // Switch to Local provider automatically
                        onProviderChange(com.suvojeet.suvmusic.providers.lyrics.LyricsProviderType.LOCAL)
                        com.suvojeet.suvmusic.util.SnackbarUtil.showSuccess("Lyrics imported")
                    }
                }
            } catch (e: Exception) {
                com.suvojeet.suvmusic.util.SnackbarUtil.showError("Couldn't import lyrics: ${e.message}")
            }
        }
    }

    // Detect Mood/Style
    val currentStyle = remember(songTitle, artistName, lyrics) {
        val text = lyrics?.lines?.joinToString(" ") { it.text } ?: ""
        MoodDetector.detectStyle(songTitle, artistName, text)
    }

    // Stable across position ticks, so LyricsList isn't recomposed by the playback clock.
    val effectiveTimeProvider = remember(currentTimeProvider, syncOffset) {
        { currentTimeProvider() + syncOffset }
    }
    val hasLyrics = lyrics != null && lyrics.lines.isNotEmpty()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(animatedBgColor)
            // Block volume gesture from parent by consuming vertical drags
            .pointerInput(Unit) {
                detectVerticalDragGestures { _, _ -> }
            }
    ) {
        // Dynamic Background
        DynamicLyricsBackground(
            artworkUrl = artworkUrl,
            style = currentStyle,
            isDarkTheme = isDarkTheme,
            animate = isPlaying
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Top bar: same layout as the player's (PlayerTopBar): collapse chevron on the
            // left, actions on the right, plain 44dp touch targets with no filled circles.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Same width as the two right-hand buttons so the title stays centered.
                Box(modifier = Modifier.width(88.dp), contentAlignment = Alignment.CenterStart) {
                    LyricsBarButton(
                        icon = Icons.Default.KeyboardArrowDown,
                        contentDescription = "Close lyrics",
                        tint = animatedTextColor,
                        onClick = onClose,
                        iconSize = 28.dp
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = songTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = animatedTextColor,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                    if (artistName.isNotBlank()) {
                        Text(
                            text = artistName,
                            style = MaterialTheme.typography.bodySmall,
                            color = animatedTextColor.copy(alpha = 0.7f),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                    }
                }

                LyricsBarButton(
                    icon = Icons.Default.Share,
                    contentDescription = "Share lyrics",
                    tint = animatedTextColor,
                    onClick = { showShareSheet = true },
                    enabled = hasLyrics
                )
                LyricsBarButton(
                    icon = Icons.Filled.Tune,
                    contentDescription = "Lyrics settings",
                    tint = animatedTextColor,
                    onClick = { showSettingsSheet = true }
                )
            }

            // Content
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                if (isFetching) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 32.dp)
                    ) {
                        LoadingIndicator(
                            color = accent,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Finding lyrics…",
                            style = MaterialTheme.typography.bodyLarge,
                            color = animatedTextColor.copy(alpha = 0.7f),
                            textAlign = TextAlign.Center
                        )
                    }
                } else if (lyrics == null || lyrics.lines.isEmpty()) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LibraryMusic,
                            contentDescription = null,
                            tint = animatedTextColor.copy(alpha = 0.5f),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "No lyrics for this song",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = animatedTextColor,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Try another source, or add your own .lrc or .txt file.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = animatedTextColor.copy(alpha = 0.7f),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LyricsPillButton(
                                text = "Change source",
                                icon = Icons.Filled.Tune,
                                containerColor = accent,
                                contentColor = onAccent,
                                onClick = { showSettingsSheet = true }
                            )
                            LyricsPillButton(
                                text = "Import file",
                                icon = Icons.Default.Description,
                                containerColor = animatedTextColor.copy(alpha = 0.12f),
                                contentColor = animatedTextColor,
                                onClick = { filePicker.launch("*/*") }
                            )
                        }
                    }
                } else {
                    LyricsList(
                        lyrics = lyrics,
                        currentTimeProvider = effectiveTimeProvider,
                        isDarkTheme = isDarkTheme,
                        onSeekTo = { pos -> onSeekTo(pos - syncOffset) }, // Adjust seek back
                        songTitle = songTitle,
                        artistName = artistName,
                        artworkUrl = artworkUrl,
                        textPosition = lyricsTextPosition,
                        animationType = lyricsAnimationType,
                        fontSize = lyricsFontSize,
                        lineSpacingMultiplier = lyricsLineSpacing,
                        blurIntensity = lyricsBlur,
                        accentColor = accent
                    )
                }
            }

            // Source credit: same pill shape as the rest of the app; tapping it opens the
            // source picker.
            val credit = lyrics?.sourceCredit
            if (credit != null && !isFetching) {
                Text(
                    text = credit,
                    style = MaterialTheme.typography.labelSmall,
                    color = animatedTextColor.copy(alpha = 0.7f),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 8.dp)
                        .clip(PillShape)
                        .background(animatedTextColor.copy(alpha = 0.08f))
                        .clickable { showSettingsSheet = true }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            // Bottom Controls and Seek Bar
            if (duration > 0) {
                LyricsPlaybackBar(
                    currentTimeProvider = currentTimeProvider,
                    duration = duration,
                    isPlaying = isPlaying,
                    contentColor = animatedTextColor,
                    iconOnContentColor = animatedBgColor,
                    onSeekTo = onSeekTo,
                    onPlayPause = onPlayPause,
                    onPrevious = onPrevious,
                    onNext = onNext,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                )
            } else {
                Spacer(modifier = Modifier.height(32.dp))
            }
        }

        // Settings sheet: regular app chrome (it isn't over the artwork), so it uses the
        // theme's surfaces like the share sheet and every other sheet in the app.
        if (showSettingsSheet) {
            ModalBottomSheet(
                onDismissRequest = { showSettingsSheet = false },
                sheetState = settingsSheetState,
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 32.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Lyrics settings",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Source: ${selectedProvider.displayName}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = {
                                onFontSizeChange(26f)
                                onLineSpacingChange(1.5f)
                                onBlurChange(2.5f)
                                onTextPositionChange(LyricsTextPosition.CENTER)
                                syncOffset = 0L
                            },
                            shape = PillShape
                        ) {
                            Text("Reset", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    // Appearance
                    SettingsSectionHeader(title = "Appearance")
                    SettingsCard {
                        SettingsSlider(
                            label = "Font size",
                            value = lyricsFontSize,
                            onValueChange = onFontSizeChange,
                            valueRange = 16f..50f,
                            icon = Icons.Default.FormatSize,
                            valueLabel = "${lyricsFontSize.toInt()} sp"
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        SettingsSlider(
                            label = "Line spacing",
                            value = lyricsLineSpacing,
                            onValueChange = onLineSpacingChange,
                            valueRange = 1.0f..2.5f,
                            icon = Icons.AutoMirrored.Filled.FormatAlignLeft,
                            valueLabel = "%.1f×".format(lyricsLineSpacing)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        SettingsSlider(
                            label = "Blur inactive lines",
                            value = lyricsBlur,
                            onValueChange = onBlurChange,
                            valueRange = 0f..12f,
                            icon = Icons.Default.BlurOn,
                            valueLabel = if (lyricsBlur < 0.1f) "Off" else "%.1f".format(lyricsBlur)
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        SettingsLabel("Alignment")
                        SettingsSegmented(
                            options = listOf(
                                LyricsTextPosition.LEFT to "Left",
                                LyricsTextPosition.CENTER to "Center",
                                LyricsTextPosition.RIGHT to "Right"
                            ),
                            selected = lyricsTextPosition,
                            onSelect = onTextPositionChange
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        SettingsLabel("Highlight")
                        SettingsSegmented(
                            options = listOf(
                                LyricsAnimationType.LINE to "Line",
                                LyricsAnimationType.WORD to "Word"
                            ),
                            selected = lyricsAnimationType,
                            onSelect = onAnimationTypeChange
                        )
                    }

                    // Sync
                    SettingsSectionHeader(title = "Sync offset")
                    SettingsCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SyncStepButton("−0.5s") { syncOffset -= 500L }
                            Spacer(modifier = Modifier.width(6.dp))
                            SyncStepButton("−0.1s") { syncOffset -= 100L }

                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "${if (syncOffset > 0) "+" else ""}${syncOffset} ms",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    color = if (syncOffset != 0L) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (syncOffset == 0L) "In sync" else "Tap to reset",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .clip(PillShape)
                                        .clickable(enabled = syncOffset != 0L) { syncOffset = 0L }
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }

                            SyncStepButton("+0.1s") { syncOffset += 100L }
                            Spacer(modifier = Modifier.width(6.dp))
                            SyncStepButton("+0.5s") { syncOffset += 500L }
                        }
                    }

                    // Source
                    SettingsSectionHeader(title = "Source")
                    SettingsCard(contentPadding = PaddingValues(vertical = 8.dp)) {
                        com.suvojeet.suvmusic.providers.lyrics.LyricsProviderType.entries.forEach { provider ->
                            val isEnabled = enabledProviders[provider] ?: true
                            val isSelected = provider == selectedProvider
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = isEnabled) { onProviderChange(provider) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .alpha(if (isEnabled) 1f else 0.38f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = null,
                                    enabled = isEnabled
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = provider.displayName,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // Local file
                    SettingsSectionHeader(title = "Your own lyrics")
                    SettingsCard {
                        Text(
                            text = "Add an .lrc or .txt file for this song.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        LyricsPillButton(
                            text = "Import file",
                            icon = Icons.Default.Description,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            onClick = { filePicker.launch("*/*") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        if (showShareSheet) {
            ModalBottomSheet(
                onDismissRequest = { showShareSheet = false },
                sheetState = sheetState,
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 32.dp)
                ) {
                    Text(
                        text = "Share lyrics",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                        fontWeight = FontWeight.Bold
                    )
                    
                    // Option 1: Share as Text
                    ListItem(
                        content = { Text("Share as text") },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { 
                            Icon(Icons.Default.Description, contentDescription = null) 
                        },
                        modifier = Modifier.clickable {
                            scope.launch {
                                sheetState.hide()
                                showShareSheet = false
                                
                                val shareText = buildString {
                                    append("$songTitle - $artistName\n\n")
                                    lyrics?.lines?.forEach { line ->
                                        append(line.text)
                                        append("\n")
                                    }
                                    append("\nShared via SuvMusic")
                                }
                                
                                val sendIntent = Intent().apply {
                                    action = Intent.ACTION_SEND
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                    type = "text/plain"
                                }
                                val shareIntent = Intent.createChooser(sendIntent, "Share Lyrics")
                                context.startActivity(shareIntent)
                            }
                        }
                    )
                    
                    // Option 2: Share as .lrc (Enhanced LRC / "LRC v2")
                    ListItem(
                        content = { Text("Share as .lrc file") },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = {
                            Icon(Icons.Default.LibraryMusic, contentDescription = null)
                        },
                        modifier = Modifier.clickable {
                            scope.launch {
                                sheetState.hide()
                                showShareSheet = false

                                if (lyrics != null) {
                                    val uri = com.suvojeet.suvmusic.util.LyricsLrcExporter.exportAndShareLrc(
                                        context = context,
                                        lines = lyrics.lines,
                                        songTitle = songTitle,
                                        artistName = artistName
                                    )

                                    if (uri != null) {
                                        com.suvojeet.suvmusic.util.SnackbarUtil.showSuccess(
                                            "Lyrics saved to Documents/SuvMusic"
                                        )

                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(
                                            Intent.createChooser(shareIntent, "Share Lyrics (.lrc)")
                                        )
                                    } else {
                                        com.suvojeet.suvmusic.util.SnackbarUtil.showError(
                                            "Could not export lyrics"
                                        )
                                    }
                                }
                            }
                        }
                    )

                    // Option 3: Export as PDF
                    ListItem(
                        content = { Text("Export as PDF") },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        leadingContent = { 
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null) 
                        },
                        modifier = Modifier.clickable {
                            scope.launch {
                                // Close sheet first
                                sheetState.hide()
                                showShareSheet = false
                                
                                if (lyrics != null) {
                                    val lines = lyrics.lines.map { it.text }
                                    val uri = LyricsPdfGenerator.generateAndSharePdf(
                                        context,
                                        lines,
                                        songTitle,
                                        artistName
                                    )
                                    
                                    if (uri != null) {
                                        com.suvojeet.suvmusic.util.SnackbarUtil.showSuccess(
                                            "Lyrics saved to Documents/SuvMusic"
                                        )

                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "application/pdf"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, "Share Lyrics PDF"))
                                    }
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

/** Header-bar icon button matching PlayerTopBar: 44dp circular target, no fill. */
@Composable
private fun LyricsBarButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
    iconSize: Dp = 24.dp,
    enabled: Boolean = true
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint.copy(alpha = if (enabled) 1f else 0.38f),
            modifier = Modifier.size(iconSize)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LyricsPillButton(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = PillShape,
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier.height(44.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

/**
 * Seek bar + transport controls. The playback clock is read only in here, so a position
 * tick recomposes this bar instead of the whole lyrics screen.
 */
@Composable
private fun LyricsPlaybackBar(
    currentTimeProvider: () -> Long,
    duration: Long,
    isPlaying: Boolean,
    contentColor: Color,
    iconOnContentColor: Color,
    onSeekTo: (Long) -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    var sliderPosition by remember { mutableStateOf<Float?>(null) }
    val position = currentTimeProvider()
    val progress = sliderPosition
        ?: if (duration > 0) (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f) else 0f

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(contentColor.copy(alpha = 0.06f))
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Slider(
            state = rememberControlledSliderState(value = progress),
            onValueChange = { sliderPosition = it },
            onValueChangeFinished = {
                sliderPosition?.let {
                    onSeekTo((it * duration).toLong())
                    sliderPosition = null
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(16.dp),
            colors = SliderDefaults.colors(
                thumbColor = contentColor,
                activeTrackColor = contentColor.copy(alpha = 0.85f),
                inactiveTrackColor = contentColor.copy(alpha = 0.15f)
            )
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val shown = sliderPosition?.let { (it * duration).toLong() } ?: position
            Text(
                text = com.suvojeet.suvmusic.util.TimeUtil.formatPosition(shown),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = contentColor.copy(alpha = 0.6f)
            )
            Text(
                text = com.suvojeet.suvmusic.util.TimeUtil.formatPosition(duration),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = contentColor.copy(alpha = 0.6f)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            BounceButton(
                onClick = onPrevious,
                modifier = Modifier.size(48.dp)
            ) { isPressed ->
                Icon(
                    imageVector = Icons.Default.SkipPrevious,
                    contentDescription = "Previous",
                    tint = contentColor.copy(alpha = if (isPressed) 0.6f else 0.9f),
                    modifier = Modifier.size(30.dp)
                )
            }

            Spacer(modifier = Modifier.width(28.dp))

            BounceButton(
                onClick = onPlayPause,
                modifier = Modifier.size(60.dp),
                shape = CircleShape
            ) { _ ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(contentColor, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = iconOnContentColor,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(28.dp))

            BounceButton(
                onClick = onNext,
                modifier = Modifier.size(48.dp)
            ) { isPressed ->
                Icon(
                    imageVector = Icons.Default.SkipNext,
                    contentDescription = "Next",
                    tint = contentColor.copy(alpha = if (isPressed) 0.6f else 0.9f),
                    modifier = Modifier.size(30.dp)
                )
            }
        }
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 8.dp)
    )
}

@Composable
private fun SettingsCard(
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(contentPadding),
        content = content
    )
}

@Composable
private fun SettingsLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(bottom = 8.dp)
    )
}

/** Pill segmented control, same look as the Search screen's source toggle. */
@Composable
private fun <T> SettingsSegmented(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(PillShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(4.dp)
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            val container by animateColorAsState(
                if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                label = "segmentBg"
            )
            val content by animateColorAsState(
                if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                label = "segmentFg"
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(PillShape)
                    .background(container)
                    .clickable { onSelect(value) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    color = content,
                    maxLines = 1
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SyncStepButton(label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = PillShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.height(40.dp)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
private fun SettingsSlider(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    valueLabel: String? = null
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = valueLabel ?: if (value % 1f == 0f) value.toInt().toString() else "%.1f".format(value),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            state = rememberControlledSliderState(value = value, valueRange = valueRange),
            onValueChange = onValueChange,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

private val LyricsGlideEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun LyricsList(
    lyrics: Lyrics,
    currentTimeProvider: () -> Long,
    isDarkTheme: Boolean = true,
    onSeekTo: (Long) -> Unit = {},
    songTitle: String,
    artistName: String,
    artworkUrl: String?,
    textPosition: LyricsTextPosition = LyricsTextPosition.CENTER,
    animationType: LyricsAnimationType = LyricsAnimationType.WORD,
    fontSize: Float = 24f,
    lineSpacingMultiplier: Float = 1.5f,
    blurIntensity: Float = 2.5f,
    accentColor: Color = Color.Unspecified
) {
    val accent = accentColor.takeOrElse { MaterialTheme.colorScheme.primary }
    val onAccent = if (accent.luminance() > 0.5f) Color.Black else Color.White
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val textColor = if (isDarkTheme) Color.White else Color.Black
    
    // M3E Fast Expressive text color transition
    val animatedTextColor: Color by animateColorAsState(
        targetValue = textColor,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "listTextColor"
    )
    
    // The playback clock is read only inside the active line (word highlighting), so a
    // position tick recomposes that one item instead of the whole list.

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    
    // Determine layout alignment from settings
    val alignment = when (textPosition) {
        LyricsTextPosition.CENTER -> Alignment.Center
        LyricsTextPosition.LEFT -> Alignment.CenterStart
        LyricsTextPosition.RIGHT -> Alignment.CenterEnd
    }
    
    val textAlign = when (textPosition) {
        LyricsTextPosition.CENTER -> TextAlign.Center
        LyricsTextPosition.LEFT -> TextAlign.Start
        LyricsTextPosition.RIGHT -> TextAlign.End
    }
    
    val flowArrangement = when (textPosition) {
        LyricsTextPosition.CENTER -> Arrangement.Center
        LyricsTextPosition.LEFT -> Arrangement.Start
        LyricsTextPosition.RIGHT -> Arrangement.End
    }

    // Scale the active line from its aligned edge so left/right-aligned text doesn't drift.
    val scaleOrigin = when (textPosition) {
        LyricsTextPosition.LEFT -> TransformOrigin(0f, 0.5f)
        LyricsTextPosition.RIGHT -> TransformOrigin(1f, 0.5f)
        else -> TransformOrigin.Center
    }

    // One text style for every line. The active line used to switch to a 5% larger font,
    // which re-measured the item (and shifted the list) on every line change; the emphasis
    // is now the graphicsLayer scale below, which doesn't touch layout.
    val baseStyle = MaterialTheme.typography.headlineMedium
    val lineStyle = remember(baseStyle, fontSize, lineSpacingMultiplier) {
        baseStyle.copy(
            fontSize = fontSize.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = (fontSize * (lineSpacingMultiplier * 1.1f)).sp
        )
    }
    val translationBaseStyle = MaterialTheme.typography.titleMedium
    val translationStyle = remember(translationBaseStyle, fontSize, lineSpacingMultiplier) {
        translationBaseStyle.copy(
            fontSize = (fontSize * 0.75f).sp,
            fontWeight = FontWeight.Medium,
            lineHeight = (fontSize * lineSpacingMultiplier * 0.85f).sp
        )
    }
    
    // Determine active line index
    var activeLineIndex by remember { mutableStateOf(-1) }
    
    // Selection Mode State
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedIndices by remember { mutableStateOf(setOf<Int>()) }
    var isSharing by remember { mutableStateOf(false) }
    
    // Reset selection when lyrics change
    LaunchedEffect(lyrics) {
        isSelectionMode = false
        selectedIndices = emptySet()
    }

    // Back leaves line selection instead of closing the lyrics screen.
    androidx.activity.compose.BackHandler(enabled = isSelectionMode) {
        isSelectionMode = false
        selectedIndices = emptySet()
    }
    
    val isDragged by listState.interactionSource.collectIsDraggedAsState()
    var lastUserInteractionTime by remember { mutableLongStateOf(0L) }
    var isAutoScrolling by remember { mutableStateOf(false) }
    var isReading by remember { mutableStateOf(false) }

    LaunchedEffect(isDragged, listState.isScrollInProgress) {
        if (isDragged || (listState.isScrollInProgress && !isAutoScrolling)) {
            lastUserInteractionTime = System.currentTimeMillis()
            isReading = true
        }
    }

    LaunchedEffect(lyrics) {
        lastUserInteractionTime = 0L
        isReading = false
        activeLineIndex = -1
        val _ = runCatching { listState.scrollToItem(0) }
    }

    val latestTimeProvider by rememberUpdatedState(currentTimeProvider)

    // Moves the line to a third of the way down with one eased glide. When the target is
    // already laid out this scrolls by the exact pixel distance, so it never jumps.
    suspend fun glideTo(index: Int) {
        val info = listState.layoutInfo
        val anchor = info.viewportSize.height / 3
        val target = info.visibleItemsInfo.firstOrNull { it.index == index }
        isAutoScrolling = true
        try {
            if (target != null) {
                val delta = (target.offset - anchor).toFloat()
                if (kotlin.math.abs(delta) > 1f) {
                    listState.animateScrollBy(delta, tween(durationMillis = 720, easing = LyricsGlideEasing))
                }
            } else {
                listState.animateScrollToItem(index = index, scrollOffset = -anchor)
            }
        } finally {
            isAutoScrolling = false
        }
    }

    // Driven by the active line, not by every position tick: a new line cancels the
    // previous glide and continues from wherever the list currently is.
    LaunchedEffect(lyrics, isSelectionMode) {
        if (!lyrics.isSynced || isSelectionMode) return@LaunchedEffect
        snapshotFlow { lyrics.lines.indexOfLast { it.startTimeMs <= latestTimeProvider() } }
            .distinctUntilChanged()
            .collectLatest { index ->
                activeLineIndex = index
                val sinceTouch = System.currentTimeMillis() - lastUserInteractionTime
                if (sinceTouch <= 4000) return@collectLatest
                isReading = false
                if (index < 0) {
                    if (lyrics.lines.isNotEmpty()) {
                        isAutoScrolling = true
                        try {
                            val _ = runCatching { listState.animateScrollToItem(0) }
                        } finally {
                            isAutoScrolling = false
                        }
                    }
                } else {
                    val _ = runCatching { glideTo(index) }
                }
            }
    }

    // Whether the currently-playing line is on screen. Drives the "Resume" pill so the user
    // can jump straight back after scrolling ahead to read.
    val isActiveLineVisible by remember {
        derivedStateOf {
            activeLineIndex < 0 || listState.layoutInfo.visibleItemsInfo.any { it.index == activeLineIndex }
        }
    }

    // Edge fade mask, built once instead of on every draw pass.
    val edgeFadeBrush = remember {
        Brush.verticalGradient(
            0f to Color.Transparent,
            0.15f to Color.Black,
            0.85f to Color.Black,
            1f to Color.Transparent
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                top = 120.dp, // Reduced top padding to allow sticking higher
                bottom = 450.dp // High bottom padding to ensure last lines can reach the top target
            ),
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = edgeFadeBrush,
                        blendMode = androidx.compose.ui.graphics.BlendMode.DstIn
                    )
                }
        ) {
            itemsIndexed(
                lyrics.lines,
                key = { index, _ -> index },
                contentType = { _, line -> if (line.words.isNullOrEmpty()) "line" else "words" }
            ) { index, line ->
                val isActive = if (lyrics.isSynced) index == activeLineIndex else true
                val isSelected = selectedIndices.contains(index)

                // One opacity rule for the whole line (text, words and translation), applied
                // on the layer. Previously word and line modes each dimmed differently
                // (0.3 / 0.25 / 0.2) and this value was computed but never used.
                val targetAlpha = when {
                    isSelectionMode -> if (isSelected) 1f else 0.35f
                    isActive -> 1f
                    else -> 0.35f
                }
                val alpha by animateFloatAsState(
                    targetValue = targetAlpha,
                    animationSpec = tween(durationMillis = 420, easing = LyricsGlideEasing),
                    label = "alpha"
                )

                val scale by animateFloatAsState(
                    targetValue = if (isActive && lyrics.isSynced && !isSelectionMode) 1.04f else 1f,
                    animationSpec = tween(durationMillis = 420, easing = LyricsGlideEasing),
                    label = "scale"
                )

                val blurRadius by animateFloatAsState(
                    targetValue = if (isActive || isSelectionMode || isReading || !lyrics.isSynced || activeLineIndex == -1) 0f else blurIntensity,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow),
                    label = "blur"
                )

                if (isSelectionMode) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val newSelection = selectedIndices.toMutableSet()
                                if (isSelected) {
                                    newSelection.remove(index)
                                    if (newSelection.isEmpty()) isSelectionMode = false
                                } else {
                                    if (newSelection.size < 5) newSelection.add(index)
                                }
                                selectedIndices = newSelection
                            }
                            .padding(horizontal = 32.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Outlined.Circle,
                            contentDescription = if (isSelected) "Selected" else "Not selected",
                            tint = if (isSelected) accent else animatedTextColor.copy(alpha = 0.4f),
                            // Padding outside the size: inside it shrank the icon to 8dp.
                            modifier = Modifier
                                .padding(end = 16.dp)
                                .size(24.dp)
                        )

                        Text(
                            text = line.text,
                            style = lineStyle,
                            color = animatedTextColor,
                            textAlign = TextAlign.Start,
                            modifier = Modifier
                                .weight(1f)
                                .graphicsLayer { this.alpha = alpha }
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                transformOrigin = scaleOrigin
                                this.alpha = alpha
                            }
                            .blur(blurRadius.dp)
                            .combinedClickable(
                                onClick = {
                                    if (lyrics.isSynced && line.startTimeMs > 0) {
                                        onSeekTo(line.startTimeMs)
                                    }
                                },
                                onLongClick = {
                                    if (!isSelectionMode) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        isSelectionMode = true
                                        selectedIndices = setOf(index)
                                    }
                                }
                            )
                            .padding(horizontal = 32.dp, vertical = 10.dp)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            // Use word-by-word ONLY if enabled and available
                            val words = line.words
                            if (words != null && words.isNotEmpty() && lyrics.isSynced && animationType == LyricsAnimationType.WORD) {
                                // Only the active line reads the clock (see note above).
                                val currentTime = if (isActive) currentTimeProvider() else 0L
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = flowArrangement,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    words.forEach { word ->
                                        val wordAlpha by animateFloatAsState(
                                            targetValue = if (!isActive || currentTime >= word.startTimeMs) 1f else 0.4f,
                                            animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
                                            label = "wordAlpha"
                                        )
                                        Text(
                                            text = word.text + " ",
                                            style = lineStyle,
                                            color = animatedTextColor.copy(alpha = wordAlpha),
                                            modifier = Modifier.padding(vertical = 2.dp)
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = line.text,
                                    style = lineStyle,
                                    color = animatedTextColor,
                                    textAlign = textAlign,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            // Bilingual translation rendered as a dimmer subtitle under the line.
                            val translation = line.translation
                            if (!translation.isNullOrBlank()) {
                                Text(
                                    text = translation,
                                    style = translationStyle,
                                    color = animatedTextColor.copy(alpha = 0.7f),
                                    textAlign = textAlign,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // "Resume" pill — floats up when the playing line scrolls off screen, so the user can
        // read ahead freely and jump back to the current line with one tap.
        AnimatedVisibility(
            visible = lyrics.isSynced && !isSelectionMode && activeLineIndex >= 0 && !isActiveLineVisible,
            enter = fadeIn() + scaleIn(initialScale = 0.85f),
            exit = fadeOut() + scaleOut(targetScale = 0.85f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(PillShape)
                    .background(accent)
                    .clickable {
                        coroutineScope.launch {
                            try {
                                glideTo(activeLineIndex.coerceAtLeast(0))
                            } catch (e: Exception) {
                                // Ignore transient layout races
                            } finally {
                                lastUserInteractionTime = 0L
                                isReading = false
                            }
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.KeyboardArrowDown,
                        contentDescription = null,
                        tint = onAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Back to current line",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = onAccent
                    )
                }
            }
        }

        // Share Bar Overlay
        if (isSelectionMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(16.dp)
                    .clip(PillShape)
                    .background(accent)
                    .clickable {
                        // Share Action
                        if (!isSharing && selectedIndices.isNotEmpty()) {
                            isSharing = true
                            coroutineScope.launch {
                                // Sort indices to keep lyrics in order
                                val sortedLines = selectedIndices.sorted().map { lyrics.lines[it].text }
                                
                                val uri = LyricsImageGenerator.generateAndShareImage(
                                    context = context,
                                    lyricsLines = sortedLines,
                                    songTitle = songTitle,
                                    artistName = artistName,
                                    artworkUrl = artworkUrl
                                )
                                
                                isSharing = false
                                
                                if (uri != null) {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "image/png"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share Lyrics"))
                                    
                                    // Optional: Exit mode after share?
                                    // isSelectionMode = false 
                                }
                            }
                        }
                    }
                    .padding(vertical = 16.dp, horizontal = 24.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isSharing) {
                        LoadingIndicator(
                            modifier = Modifier.size(24.dp),
                            color = onAccent
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Creating image…",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = onAccent
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = null,
                            tint = onAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Share as image (${selectedIndices.size}/5)",
                            style = MaterialTheme.typography.labelLarge,
                            color = onAccent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
