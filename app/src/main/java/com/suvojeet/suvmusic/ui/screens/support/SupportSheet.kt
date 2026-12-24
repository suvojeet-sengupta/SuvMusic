package com.suvojeet.suvmusic.ui.screens.support

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.suvojeet.suvmusic.BuildConfig
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.ui.components.AppLogo
import com.suvojeet.suvmusic.ui.components.glass.ArtGlassSheet
import com.suvojeet.suvmusic.ui.components.glass.GlassArtwork
import com.suvojeet.suvmusic.ui.components.glass.LocalGlassArtwork
import com.suvojeet.suvmusic.ui.components.rememberDominantColors
import com.suvojeet.suvmusic.ui.utils.rememberHaptics
import org.koin.compose.viewmodel.koinViewModel
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val COINDROP_URL = "https://coindrop.to/suvojeet_sengupta"
private const val UPI_ID = "suvojitsengupta21-3@okicici"
private const val GITHUB_URL = "https://github.com/suvojeet-sengupta/SuvMusic"
private const val WEBSITE_URL = "https://suvojeet-sengupta.github.io/SuvMusic-Website/"
private val UPI_AMOUNTS = listOf(49, 99, 199, 499)
private const val UPI_MAX_AMOUNT = 100_000

enum class SupportSheetOrigin { Reminder, Manual }

private enum class SupportStep { Pitch, Ways, Confirm, Thanks }

private data class SupportPalette(val ink: Color, val muted: Color, val accent: Color, val onAccent: Color)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SupportSheet(
    origin: SupportSheetOrigin,
    onDismiss: () -> Unit,
    viewModel: SupportViewModel = koinViewModel()
) {
    val song by viewModel.currentSong.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val supporterSince by viewModel.supporterSince.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.refreshStats() }

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val artwork = song?.thumbnailUrl?.takeIf { it.isNotBlank() }
    val colors = rememberDominantColors(artwork, isDark)
    val accent = if (artwork != null) colors.accent else MaterialTheme.colorScheme.primary
    val ink = if (artwork != null) colors.onBackground else MaterialTheme.colorScheme.onSurface
    val palette = SupportPalette(
        ink = ink,
        muted = ink.copy(alpha = 0.68f),
        accent = accent,
        onAccent = if (accent.luminance() > 0.5f) Color.Black else Color.White
    )

    var acted by remember { mutableStateOf(false) }
    val close: () -> Unit = {
        if (origin == SupportSheetOrigin.Reminder) viewModel.snooze(if (acted) 90 else 30)
        onDismiss()
    }

    CompositionLocalProvider(
        LocalGlassArtwork provides artwork?.let { GlassArtwork(it, colors, isDark) }
    ) {
        ArtGlassSheet(
            onDismissRequest = close,
            contentColor = ink,
            fallbackContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            showDragHandle = true
        ) {
            SupportSheetBody(
                origin = origin,
                song = song,
                stats = stats,
                supporterSince = supporterSince,
                palette = palette,
                onActed = { acted = true },
                onMarkSupporter = viewModel::markSupporter,
                onNotNow = close,
                onDone = onDismiss,
                onNeverAsk = {
                    viewModel.setPromptEnabled(false)
                    onDismiss()
                }
            )
        }
    }
}

@Composable
private fun SupportSheetBody(
    origin: SupportSheetOrigin,
    song: Song?,
    stats: SupportStats,
    supporterSince: Long?,
    palette: SupportPalette,
    onActed: () -> Unit,
    onMarkSupporter: () -> Unit,
    onNotNow: () -> Unit,
    onDone: () -> Unit,
    onNeverAsk: () -> Unit
) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    var step by rememberSaveable { mutableStateOf(SupportStep.Pitch) }
    var awaitingReturn by rememberSaveable { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    val isSupporter by rememberUpdatedState(supporterSince != null)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && awaitingReturn) {
                awaitingReturn = false
                if (!isSupporter) step = SupportStep.Confirm
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val launchPayment: (() -> Boolean) -> Unit = { launch ->
        onActed()
        if (launch()) awaitingReturn = true
    }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(bottom = 12.dp)
    ) {
        MarqueeBand(palette.accent, palette.onAccent)
        NowPlayingTicket(
            song = song,
            modifier = Modifier
                .padding(horizontal = 32.dp)
                .offset(y = (-22).dp)
        )

        AnimatedContent(
            targetState = step,
            transitionSpec = {
                val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                (slideInHorizontally(spring(stiffness = 500f)) { it / 4 * dir } + fadeIn()) togetherWith
                    (slideOutHorizontally(spring(stiffness = 500f)) { -it / 4 * dir } + fadeOut())
            },
            label = "supportStep",
            modifier = Modifier.padding(horizontal = 24.dp)
        ) { current ->
            when (current) {
                SupportStep.Pitch -> PitchStep(
                    origin = origin,
                    stats = stats,
                    supporterSince = supporterSince,
                    palette = palette,
                    onChipIn = { haptics.tick(); step = SupportStep.Ways },
                    onStar = {
                        onActed()
                        context.openUri(GITHUB_URL)
                    },
                    onNotNow = onNotNow,
                    onNeverAsk = onNeverAsk
                )
                SupportStep.Ways -> WaysStep(
                    palette = palette,
                    onPayUpi = { amount ->
                        haptics.thump()
                        launchPayment { context.payWithUpi(amount) }
                    },
                    onCoindrop = { launchPayment { context.openUri(COINDROP_URL) } },
                    onShare = {
                        onActed()
                        context.shareText(
                            "I've been listening on SuvMusic, a free and ad-free YouTube Music player for Android. $WEBSITE_URL"
                        )
                    },
                    onStar = {
                        onActed()
                        context.openUri(GITHUB_URL)
                    },
                    onBack = { step = SupportStep.Pitch }
                )
                SupportStep.Confirm -> ConfirmStep(
                    palette = palette,
                    onYes = {
                        haptics.thump()
                        onMarkSupporter()
                        step = SupportStep.Thanks
                    },
                    onNo = { step = SupportStep.Ways }
                )
                SupportStep.Thanks -> ThanksStep(palette = palette, onDone = onDone)
            }
        }
    }
}

@Composable
private fun PitchStep(
    origin: SupportSheetOrigin,
    stats: SupportStats,
    supporterSince: Long?,
    palette: SupportPalette,
    onChipIn: () -> Unit,
    onStar: () -> Unit,
    onNotNow: () -> Unit,
    onNeverAsk: () -> Unit
) {
    Column {
        MonoLabel(if (supporterSince != null) "SUPPORTER SINCE ${formatMonth(supporterSince)}" else "A NOTE FROM SUVOJEET", palette.muted)
        Spacer(Modifier.height(6.dp))
        Headline(
            when {
                supporterSince != null -> "Thanks for backing SuvMusic"
                origin == SupportSheetOrigin.Reminder -> "Enjoying SuvMusic?"
                else -> "Keep SuvMusic going"
            },
            palette.ink
        )
        Spacer(Modifier.height(10.dp))
        Text(personalLine(stats), fontFamily = FontFamily.Serif, fontSize = 18.sp, lineHeight = 25.sp, color = palette.muted)
        if (stats.songs > 0) {
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth()) {
                StatFigure(formatCount(stats.songs), if (stats.songs == 1) "song" else "songs", palette, Modifier.weight(1f))
                StatFigure(formatCount(stats.hours), if (stats.hours == 1L) "hour" else "hours", palette, Modifier.weight(1f))
                StatFigure("0", "ads", palette, Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(
            if (supporterSince != null) {
                "You already chipped in, and SuvMusic will never nag you again. If you'd like to give " +
                    "a little more, or pass it on to a friend, everything is one tap below."
            } else {
                "SuvMusic is free, has no ads and never will. It is built by one person in late " +
                    "nights and spare weekends. If it has earned a spot on your phone, a small tip " +
                    "keeps it going, and a star on GitHub helps more than you'd think."
            },
            style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp),
            color = palette.muted
        )
        Spacer(Modifier.height(22.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AccentButton(if (supporterSince != null) "Chip in again" else "Chip in", Icons.Default.Favorite, palette, onChipIn)
            OutlinedButton(
                onClick = onStar,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.ink),
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) {
                Icon(Icons.Default.Star, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Star on GitHub", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = onNotNow) { Text("Not now", color = palette.muted) }
                if (origin == SupportSheetOrigin.Reminder) {
                    TextButton(onClick = onNeverAsk) { Text("Don't ask again", color = palette.muted) }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun WaysStep(
    palette: SupportPalette,
    onPayUpi: (Int?) -> Unit,
    onCoindrop: () -> Unit,
    onShare: () -> Unit,
    onStar: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var selected by rememberSaveable { mutableStateOf<Int?>(99) }
    var custom by rememberSaveable { mutableStateOf(false) }
    var customText by rememberSaveable { mutableStateOf("") }
    var showWhere by rememberSaveable { mutableStateOf(false) }

    val amount: Int? = if (custom) customText.toIntOrNull()?.takeIf { it in 1..UPI_MAX_AMOUNT } else selected

    Column {
        MonoLabel("PAY WITH UPI", palette.muted)
        Spacer(Modifier.height(10.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(palette.ink.copy(alpha = 0.07f))
                .padding(16.dp)
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                UPI_AMOUNTS.forEach { value ->
                    AmountChip("₹$value", selected = !custom && selected == value, palette = palette) {
                        custom = false
                        selected = value
                    }
                }
                AmountChip("Other", selected = custom, palette = palette) { custom = true }
            }
            AnimatedVisibility(visible = custom, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                OutlinedTextField(
                    value = customText,
                    onValueChange = { text -> customText = text.filter { it.isDigit() }.take(6) },
                    singleLine = true,
                    prefix = { Text("₹ ", color = palette.ink) },
                    placeholder = { Text("Any amount", color = palette.muted) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = palette.ink,
                        unfocusedTextColor = palette.ink,
                        focusedBorderColor = palette.accent,
                        unfocusedBorderColor = palette.ink.copy(alpha = 0.3f),
                        cursorColor = palette.accent
                    ),
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                )
            }
            Spacer(Modifier.height(14.dp))
            AccentButton(
                text = amount?.let { "Pay ₹${formatCount(it)}" } ?: "Open UPI app",
                icon = null,
                palette = palette,
                onClick = { onPayUpi(amount) }
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    UPI_ID,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    color = palette.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { context.copyText(UPI_ID, "UPI ID") }) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy UPI ID", tint = palette.muted, modifier = Modifier.size(18.dp))
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        WayRow(Icons.Default.Public, "Coindrop", "Outside India, or prefer a card", palette, onCoindrop)

        Spacer(Modifier.height(22.dp))
        MonoLabel("FREE WAYS TO HELP", palette.muted)
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            WayRow(Icons.Default.Share, "Tell a friend", "Share SuvMusic with someone who'd like it", palette, onShare)
            WayRow(Icons.Default.Star, "Star the repo", "It helps more people find SuvMusic", palette, onStar)
        }

        Spacer(Modifier.height(14.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { showWhere = !showWhere }
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Where your support goes", style = MaterialTheme.typography.titleSmall, color = palette.ink, modifier = Modifier.weight(1f))
            Icon(if (showWhere) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null, tint = palette.muted)
        }
        AnimatedVisibility(visible = showWhere, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                WhereLine("Servers", "Listen Together rooms and in-app feedback run on servers that cost money every month.", palette)
                WhereLine("Website", "The domain and the site where releases and the privacy policy live.", palette)
                WhereLine("Devices", "Test phones, so updates work on more than one brand of Android.", palette)
                WhereLine("Time", "Every feature is built after hours. Support buys more of them.", palette)
            }
        }

        TextButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = palette.muted, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Back", color = palette.muted)
        }
    }
}

@Composable
private fun ConfirmStep(palette: SupportPalette, onYes: () -> Unit, onNo: () -> Unit) {
    Column {
        MonoLabel("WELCOME BACK", palette.muted)
        Spacer(Modifier.height(6.dp))
        Headline("Did it go through?", palette.ink)
        Spacer(Modifier.height(10.dp))
        Text(
            "There are no receipts or accounts here. Just say so, and SuvMusic will stop asking for good.",
            style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp),
            color = palette.muted
        )
        Spacer(Modifier.height(22.dp))
        AccentButton("Yes, I chipped in", Icons.Default.Favorite, palette, onYes)
        Spacer(Modifier.height(6.dp))
        TextButton(onClick = onNo, modifier = Modifier.fillMaxWidth()) {
            Text("Not this time", color = palette.muted)
        }
    }
}

@Composable
private fun ThanksStep(palette: SupportPalette, onDone: () -> Unit) {
    val pop = remember { Animatable(0.4f) }
    LaunchedEffect(Unit) {
        pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioHighBouncy, stiffness = Spring.StiffnessLow))
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .size(72.dp)
                .graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                .clip(CircleShape)
                .background(palette.accent),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Favorite, contentDescription = null, tint = palette.onAccent, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(16.dp))
        Headline("Thank you.", palette.ink)
        Spacer(Modifier.height(10.dp))
        Text(
            "You're a SuvMusic supporter now. Reminders are off for good, and this genuinely keeps the app alive.",
            style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp),
            color = palette.muted
        )
        Text(
            "— Suvojeet",
            fontFamily = FontFamily.Serif,
            fontSize = 18.sp,
            color = palette.ink,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
        )
        Spacer(Modifier.height(22.dp))
        AccentButton("Back to the music", null, palette, onDone)
    }
}

@Composable
private fun MarqueeBand(accent: Color, onAccent: Color) {
    Column(
        Modifier
            .padding(horizontal = 16.dp)
            .padding(top = 4.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(accent)
            .padding(top = 14.dp, bottom = 34.dp)
    ) {
        Text(
            "SUVMUSIC  ✦  ".repeat(6),
            fontFamily = FontFamily.Serif,
            fontSize = 46.sp,
            lineHeight = 50.sp,
            color = onAccent,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.basicMarquee(
                iterations = Int.MAX_VALUE,
                repeatDelayMillis = 0,
                initialDelayMillis = 0,
                spacing = MarqueeSpacing(0.dp),
                velocity = 28.dp
            )
        )
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Text(
                "FREE · NO ADS · NO TRACKING · OPEN SOURCE · MADE BY ONE PERSON · ".repeat(3),
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                letterSpacing = 2.sp,
                color = onAccent.copy(alpha = 0.75f),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.basicMarquee(
                    iterations = Int.MAX_VALUE,
                    repeatDelayMillis = 0,
                    initialDelayMillis = 0,
                    spacing = MarqueeSpacing(0.dp),
                    velocity = 18.dp
                )
            )
        }
    }
}

@Composable
private fun NowPlayingTicket(song: Song?, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 6.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            val art = song?.thumbnailUrl?.takeIf { it.isNotBlank() }
            if (art != null) {
                AsyncImage(
                    model = art,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp))
                )
            } else {
                AppLogo(modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (song != null) "PLAYING NOW, ON THE HOUSE" else "VERSION ${BuildConfig.VERSION_NAME}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    letterSpacing = 1.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    song?.title ?: "SuvMusic",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    song?.artist ?: "Free forever",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MonoLabel(text: String, color: Color) {
    Text(text, fontFamily = FontFamily.Monospace, fontSize = 11.sp, letterSpacing = 2.sp, color = color)
}

@Composable
private fun Headline(text: String, color: Color) {
    Text(text, fontFamily = FontFamily.Serif, fontSize = 34.sp, lineHeight = 38.sp, color = color, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun AccentButton(text: String, icon: ImageVector?, palette: SupportPalette, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.onAccent),
        modifier = Modifier.fillMaxWidth().height(54.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AmountChip(label: String, selected: Boolean, palette: SupportPalette, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, fontWeight = FontWeight.SemiBold) },
        shape = CircleShape,
        colors = FilterChipDefaults.filterChipColors(
            labelColor = palette.ink,
            selectedContainerColor = palette.accent,
            selectedLabelColor = palette.onAccent
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = palette.ink.copy(alpha = 0.3f),
            selectedBorderColor = palette.accent
        )
    )
}

@Composable
private fun StatFigure(value: String, label: String, palette: SupportPalette, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(value, fontFamily = FontFamily.Serif, fontSize = 30.sp, lineHeight = 34.sp, color = palette.ink)
        Text(label, style = MaterialTheme.typography.bodySmall, color = palette.muted)
    }
}

@Composable
private fun WhereLine(title: String, body: String, palette: SupportPalette) {
    Row {
        Box(
            Modifier
                .padding(top = 7.dp)
                .size(6.dp)
                .clip(CircleShape)
                .background(palette.accent)
        )
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, style = MaterialTheme.typography.labelLarge, color = palette.ink)
            Text(body, style = MaterialTheme.typography.bodySmall, color = palette.muted)
        }
    }
}

@Composable
private fun WayRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    palette: SupportPalette,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(palette.ink.copy(alpha = 0.07f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(palette.accent),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = palette.onAccent, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = palette.ink)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = palette.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun personalLine(stats: SupportStats): String {
    if (stats.songs <= 0) return "Thanks for giving it a spin."
    val songs = if (stats.songs == 1) "1 song" else "${formatCount(stats.songs)} songs"
    val time = when {
        stats.hours >= 2 -> " over ${formatCount(stats.hours)} hours"
        stats.hours == 1L -> " over an hour"
        else -> ""
    }
    val artist = stats.topArtist?.let { " Mostly $it." } ?: ""
    return "You've played $songs$time with SuvMusic.$artist"
}

private fun formatCount(n: Number): String = NumberFormat.getIntegerInstance().format(n)

private fun formatMonth(millis: Long): String =
    SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date(millis)).uppercase()

private fun upiUri(amount: Int?): Uri = Uri.Builder()
    .scheme("upi")
    .authority("pay")
    .appendQueryParameter("pa", UPI_ID)
    .appendQueryParameter("pn", "Suvojeet Sengupta")
    .appendQueryParameter("tn", "SuvMusic support")
    .appendQueryParameter("cu", "INR")
    .apply { if (amount != null) appendQueryParameter("am", "$amount.00") }
    .build()

private fun Context.payWithUpi(amount: Int?): Boolean = try {
    startActivity(Intent(Intent.ACTION_VIEW, upiUri(amount)))
    true
} catch (_: ActivityNotFoundException) {
    copyText(UPI_ID, "No UPI app found. UPI ID")
    false
}

private fun Context.openUri(uri: String): Boolean =
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri))) }.isSuccess

private fun Context.shareText(text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    val _ = runCatching { startActivity(Intent.createChooser(intent, "Share SuvMusic")) }
}

private fun Context.copyText(text: String, label: String) {
    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(this, "$label copied", Toast.LENGTH_SHORT).show()
}
