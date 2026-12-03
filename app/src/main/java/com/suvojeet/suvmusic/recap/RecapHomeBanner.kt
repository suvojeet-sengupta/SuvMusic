package com.suvojeet.suvmusic.recap

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koin.compose.koinInject

private const val PREFS = "recap_prefs"
private const val KEY_DISMISSED_YEAR = "banner_dismissed_year"

@Stable
class RecapBannerState internal constructor(val year: Int, context: Context, private val inSeason: Boolean) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private var dismissed by mutableStateOf(prefs.getInt(KEY_DISMISSED_YEAR, 0) == year)
    internal var hasListening by mutableStateOf(false)

    val visible: Boolean get() = inSeason && !dismissed && hasListening

    fun dismiss() {
        dismissed = true
        prefs.edit().putInt(KEY_DISMISSED_YEAR, year).apply()
    }
}

@Composable
fun rememberRecapBannerState(): RecapBannerState {
    val context = LocalContext.current.applicationContext
    val generator = koinInject<RecapGenerator>()
    val state = remember {
        RecapBannerState(RecapSchedule.availableYear(), context, RecapSchedule.isRevealSeason())
    }
    LaunchedEffect(state.year) {
        state.hasListening = generator.hasListening(state.year)
    }
    return state
}

@Composable
fun RecapHomeBanner(
    year: Int,
    onClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier
            .fillMaxWidth()
            .height(132.dp)
            .clip(RoundedCornerShape(26.dp))
            .clickable(onClick = onClick)
    ) {
        RecapBackdrop(Palettes.banner, null)
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f).padding(top = 8.dp)) {
                Text(
                    "SUVMUSIC RECAP",
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 3.sp
                )
                Text(
                    "Your $year is here",
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Black
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "Top songs, artists, genres and more",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 13.sp
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = Color.White.copy(alpha = 0.8f))
                }
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier
                        .padding(end = 8.dp)
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.White),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = Color.Black)
                }
            }
        }
    }
}
