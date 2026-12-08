package com.suvojeet.suvmusic.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class Mood(val name: String)

private val MOODS = listOf(
    Mood("Sleep"),
    Mood("Relax"),
    Mood("Sad"),
    Mood("Romance"),
    Mood("Feel Good"),
    Mood("Party"),
    Mood("Focus"),
    Mood("Energize")
)

@Composable
fun MoodChipsSection(
    selectedMood: String?,
    onMoodSelected: (String) -> Unit,
    loadingMood: String? = null,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        itemsIndexed(MOODS, key = { _, m -> m.name }) { index, mood ->
            MoodChip(
                mood = mood,
                isSelected = mood.name == selectedMood,
                isLoading = mood.name == loadingMood,
                isOutlined = index % 2 == 1,
                onClick = { onMoodSelected(mood.name) }
            )
        }
    }
}

@Composable
private fun MoodChip(
    mood: Mood,
    isSelected: Boolean,
    isLoading: Boolean,
    isOutlined: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "moodChipPress"
    )

    val ink = MaterialTheme.colorScheme.onSurface
    val containerColor by animateColorAsState(
        if (isSelected) ink else ink.copy(alpha = 0.07f),
        label = "moodChipFill"
    )
    val labelColor by animateColorAsState(
        if (isSelected) MaterialTheme.colorScheme.surface else ink,
        label = "moodChipLabel"
    )

    Row(
        modifier = Modifier
            .scale(pressScale)
            .height(36.dp)
            .clip(CircleShape)
            .background(containerColor)
            .border(1.dp, if (isSelected) Color.Transparent else ink.copy(alpha = 0.12f), CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AnimatedVisibility(
            visible = isLoading,
            enter = fadeIn() + expandHorizontally(),
            exit = fadeOut() + shrinkHorizontally()
        ) {
            CircularProgressIndicator(
                modifier = Modifier
                    .padding(end = 8.dp)
                    .size(13.dp),
                color = labelColor,
                trackColor = labelColor.copy(alpha = 0.25f),
                strokeWidth = 2.dp
            )
        }
        Text(
            text = mood.name,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            color = labelColor
        )
    }
}
