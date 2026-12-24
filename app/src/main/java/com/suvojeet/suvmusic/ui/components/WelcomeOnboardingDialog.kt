package com.suvojeet.suvmusic.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Recommend
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.suvojeet.suvmusic.ui.theme.PillShape

/**
 * First-run flow, three short steps:
 *  1. Welcome — what SuvMusic is, in plain words.
 *  2. Languages — seeds the first Home feed (skippable).
 *  3. Account — optional YouTube Music sign-in, with what it adds.
 *
 * Back goes to the previous step; the flow can't be dismissed by tapping outside.
 * Both exits hand back the chosen languages so the caller can save them.
 */
@Composable
fun WelcomeOnboardingDialog(
    onLoginClick: (Set<String>) -> Unit,
    onContinueAsGuest: (Set<String>) -> Unit
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var selected by rememberSaveable { mutableStateOf(arrayListOf<String>()) }

    Dialog(
        onDismissRequest = { },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler(enabled = step > 0) { step-- }

        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp)
            ) {
                StepHeader(
                    step = step,
                    onSkip = if (step == 1) ({ step = 2 }) else null
                )

                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        val forward = targetState > initialState
                        (slideInHorizontally(tween(280)) { if (forward) it / 6 else -it / 6 } + fadeIn(tween(280))) togetherWith
                            (slideOutHorizontally(tween(200)) { if (forward) -it / 6 else it / 6 } + fadeOut(tween(200)))
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    label = "OnboardingStep"
                ) { current ->
                    when (current) {
                        0 -> WelcomeStep(onNext = { step = 1 })
                        1 -> LanguageStep(
                            selected = selected.toSet(),
                            onToggle = { lang ->
                                selected = ArrayList(if (lang in selected) selected - lang else selected + lang)
                            },
                            onNext = { step = 2 }
                        )
                        else -> AccountStep(
                            onSignIn = { onLoginClick(selected.toSet()) },
                            onNotNow = { onContinueAsGuest(selected.toSet()) }
                        )
                    }
                }
            }
        }
    }
}

private const val STEP_COUNT = 3

@Composable
private fun StepHeader(step: Int, onSkip: (() -> Unit)?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            repeat(STEP_COUNT) { i ->
                val fill by animateFloatAsState(if (i <= step) 1f else 0f, tween(300), label = "StepFill")
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(PillShape)
                        .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.12f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(fill)
                            .clip(PillShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }
        }
        Box(modifier = Modifier.width(88.dp), contentAlignment = Alignment.CenterEnd) {
            if (onSkip != null) {
                TextButton(onClick = onSkip) {
                    Text("Skip", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f))
                }
            }
        }
    }
}

@Composable
private fun StepTitle(title: String, body: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
        text = body,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun PrimaryAction(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = PillShape,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun WelcomeStep(onNext: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            Spacer(modifier = Modifier.height(32.dp))
            AppLogo(size = 64.dp)
            Spacer(modifier = Modifier.height(24.dp))
            StepTitle(
                title = "Welcome to SuvMusic",
                body = "A music player for YouTube Music and the songs on your phone."
            )
            Spacer(modifier = Modifier.height(32.dp))
            FeatureRow(
                icon = Icons.Outlined.LibraryMusic,
                title = "Search and play anything",
                body = "Browse YouTube Music, open artists, albums and playlists."
            )
            FeatureRow(
                icon = Icons.Outlined.GraphicEq,
                title = "Better sound",
                body = "HQ Audio when it's available, plus an equalizer."
            )
            FeatureRow(
                icon = Icons.Outlined.CloudDownload,
                title = "Listen offline",
                body = "Download songs, or play the music already on your device."
            )
        }
        PrimaryAction(text = "Get started", onClick = onNext)
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun FeatureRow(icon: ImageVector, title: String, body: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onBackground)
            Spacer(modifier = Modifier.height(2.dp))
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// Same list (and ordering rationale) as LanguageSelectionDialog: major South
// Asian languages first because that's the app's primary user base.
private val TASTE_LANGUAGES = listOf(
    "Hindi", "English", "Bengali", "Punjabi", "Marathi", "Gujarati",
    "Tamil", "Telugu", "Kannada", "Malayalam", "Urdu", "Bhojpuri",
    "Korean", "Spanish", "Japanese"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LanguageStep(
    selected: Set<String>,
    onToggle: (String) -> Unit,
    onNext: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            Spacer(modifier = Modifier.height(24.dp))
            StepTitle(
                title = "What do you listen to?",
                body = "Pick a few languages so Home has something for you from the start. You can change this later in Playback settings."
            )
            Spacer(modifier = Modifier.height(24.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TASTE_LANGUAGES.forEach { lang ->
                    FilterChip(
                        selected = lang in selected,
                        onClick = { onToggle(lang) },
                        label = { Text(lang, modifier = Modifier.padding(vertical = 6.dp)) },
                        shape = PillShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }
        }
        PrimaryAction(
            text = when (selected.size) {
                0 -> "Continue"
                1 -> "Continue with 1 language"
                else -> "Continue with ${selected.size} languages"
            },
            onClick = onNext
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun AccountStep(onSignIn: () -> Unit, onNotNow: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            Spacer(modifier = Modifier.height(24.dp))
            StepTitle(
                title = "Bring your YouTube Music library",
                body = "Signing in is optional. Everything else works without an account."
            )
            Spacer(modifier = Modifier.height(32.dp))
            FeatureRow(
                icon = Icons.Outlined.Favorite,
                title = "Liked songs and playlists",
                body = "Your library shows up here and stays in sync."
            )
            FeatureRow(
                icon = Icons.Outlined.Recommend,
                title = "Recommendations that know you",
                body = "Home, radio and autoplay follow your listening taste."
            )
            FeatureRow(
                icon = Icons.AutoMirrored.Outlined.QueueMusic,
                title = "Save to your account",
                body = "New playlists and likes go back to YouTube Music."
            )
        }
        PrimaryAction(text = "Sign in to YouTube Music", onClick = onSignIn)
        Spacer(modifier = Modifier.height(4.dp))
        TextButton(
            onClick = onNotNow,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Text("Not now", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f))
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}
