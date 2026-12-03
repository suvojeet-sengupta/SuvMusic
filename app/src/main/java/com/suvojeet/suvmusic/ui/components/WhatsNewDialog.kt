package com.suvojeet.suvmusic.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay

private data class ReleaseNote(val title: String, val body: String)

private val notes = listOf(
    ReleaseNote(
        "Recap",
        "Every year on 3 December you get your year in music as a story: top songs, artists, and the hours you listen most. Your songs play as you go, and you can save the whole thing as a video."
    ),
    ReleaseNote(
        "Your listening, rebuilt",
        "Stats now cover 7 days, 30 days, this year or all time, and compare each with the period before. Streaks, skips and your listening hours are in there too, and the artwork is sharp now."
    ),
    ReleaseNote(
        "Replay Mix",
        "A playlist in Library with what you played most this week, then this month."
    ),
    ReleaseNote(
        "History that counts every play",
        "Grouped into today, yesterday, this week and by month, with play counts. Remove songs you don't want there."
    ),
    ReleaseNote(
        "Bring your old library",
        "Import likes, playlists and play history from your old music app's backup, from Misc settings."
    ),
    ReleaseNote(
        "Smoother lyrics",
        "Lyrics glide line by line like YouTube Music, stray HTML is gone, and you can read other scripts in English letters."
    ),
    ReleaseNote(
        "AutoMix",
        "The end of one song now overlaps the start of the next instead of fading out and back in. It's on by default and you can change it in Playback."
    ),
    ReleaseNote(
        "Glass navigation",
        "A floating glass bar and mini player on Android 13 and newer. Prefer the classic bar? Switch it off in Customize."
    ),
    ReleaseNote(
        "Recently played on Home",
        "Your last few songs sit right under the mood chips, and quick picks now follow what you just played."
    ),
    ReleaseNote(
        "Videos that fit",
        "Videos keep their real shape with a soft glow taken from the picture, and the screen stays on while one plays."
    ),
    ReleaseNote(
        "Data saver for Home",
        "On mobile data, Home can load just the main feed and quick picks. It's off by default and lives in Playback settings."
    ),
    ReleaseNote(
        "Downloads get the right song",
        "HQ downloads now use the same strict matching as playback, so you no longer end up with a different version."
    )
)

/**
 * Release notes shown once after an update. Laid out like printed liner notes: the version
 * number set large, then each change numbered with a plain one-paragraph explanation.
 */
@Composable
fun WhatsNewDialog(
    versionLabel: String,
    onDismiss: () -> Unit,
    onSeeListening: (() -> Unit)? = null
) {
    val version = remember(versionLabel) {
        Regex("""(\d+)\.(\d+)""").find(versionLabel)?.let { "${it.groupValues[1]}.${it.groupValues[2]}" } ?: versionLabel
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 28.dp)
                ) {
                    Spacer(Modifier.height(28.dp))
                    Row {
                        Text(
                            "SUVMUSIC",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            letterSpacing = 2.sp,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "RELEASE NOTES",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            letterSpacing = 2.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.onBackground, thickness = 1.dp)

                    FadeIn(0) {
                        Text(
                            version,
                            fontFamily = FontFamily.Serif,
                            fontSize = 128.sp,
                            lineHeight = 128.sp,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(top = 20.dp)
                        )
                    }
                    FadeIn(120) {
                        Column {
                            Text(
                                "Our biggest update yet.",
                                fontFamily = FontFamily.Serif,
                                fontSize = 26.sp,
                                lineHeight = 32.sp,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "This one took a while. Here is everything that changed, in plain words.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                versionLabel,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(28.dp))
                    notes.forEachIndexed { i, note ->
                        FadeIn(220 + i * 70) {
                            Column {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Row(Modifier.padding(vertical = 18.dp)) {
                                    Text(
                                        (i + 1).toString().padStart(2, '0'),
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.width(40.dp).padding(top = 5.dp)
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            note.title,
                                            fontFamily = FontFamily.Serif,
                                            fontSize = 21.sp,
                                            lineHeight = 26.sp,
                                            color = MaterialTheme.colorScheme.onBackground
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            note.body,
                                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        "Thanks for listening with us.",
                        fontFamily = FontFamily.Serif,
                        fontSize = 17.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                Column(Modifier.padding(horizontal = 28.dp, vertical = 16.dp)) {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.onBackground,
                            contentColor = MaterialTheme.colorScheme.background
                        )
                    ) {
                        Text("Start listening", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    }
                    if (onSeeListening != null) {
                        TextButton(onClick = onSeeListening, modifier = Modifier.fillMaxWidth()) {
                            Text("See your listening stats", color = MaterialTheme.colorScheme.onBackground)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FadeIn(delayMs: Int, content: @Composable () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(delayMs.toLong())
        shown = true
    }
    val alpha by animateFloatAsState(if (shown) 1f else 0f, tween(500), label = "noteAlpha")
    val shift by animateFloatAsState(if (shown) 0f else 16f, tween(500), label = "noteShift")
    Column(
        Modifier.graphicsLayer {
            this.alpha = alpha
            translationY = shift * density
        }
    ) {
        content()
    }
}
