package com.suvojeet.suvmusic.ui.components

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.RingVolume
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.suvojeet.suvmusic.ui.theme.PillShape
import com.suvojeet.suvmusic.ui.viewmodel.RingtonePermission

/**
 * Shared container for the ringtone dialogs so the permission, trim and progress
 * steps look like one flow: 20dp rounded surface, 16dp side margins, optional icon,
 * title, content and right-aligned actions.
 */
@Composable
internal fun RingtoneDialogFrame(
    title: String,
    onDismissRequest: () -> Unit,
    icon: ImageVector? = null,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    dismissible: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
    actions: @Composable RowScope.() -> Unit
) {
    Dialog(
        onDismissRequest = { if (dismissible) onDismissRequest() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = dismissible,
            dismissOnClickOutside = dismissible
        )
    ) {
        Surface(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .widthIn(max = 480.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface
        ) {
            Column(modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 16.dp)) {
                if (icon != null) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(iconTint.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(12.dp))
                content()
                Spacer(modifier = Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    content = actions
                )
            }
        }
    }
}

@Composable
private fun RingtoneBodyText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/**
 * Explains a missing permission and sends the user to grant it. For Modify system
 * settings the flow resumes on its own when the user comes back ([onResume]).
 */
@Composable
fun RingtonePermissionDialog(
    permission: RingtonePermission,
    denied: Boolean,
    onOpenSettings: () -> Unit,
    onStoragePermissionResult: (Boolean) -> Unit,
    onSaveOnly: () -> Unit,
    onResume: () -> Unit,
    onDismiss: () -> Unit
) {
    val currentOnResume by rememberUpdatedState(onResume)
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) currentOnResume()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val context = LocalContext.current
    val storageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> onStoragePermissionResult(granted) }

    when (permission) {
        RingtonePermission.WRITE_SETTINGS -> RingtoneDialogFrame(
            title = "Allow ringtone changes",
            onDismissRequest = onDismiss,
            icon = Icons.Default.Settings,
            content = {
                RingtoneBodyText(
                    if (denied) {
                        "The permission is still off. Turn on \"Modify system settings\" for SuvMusic, " +
                            "or save the clip and pick it yourself in sound settings."
                    } else {
                        "To set a ringtone, SuvMusic needs the \"Modify system settings\" permission. " +
                            "Turn it on, then come back here to continue."
                    }
                )
            },
            actions = {
                TextButton(onClick = onSaveOnly) { Text("Save only") }
                Button(onClick = onOpenSettings, shape = PillShape) { Text("Open settings") }
            }
        )

        RingtonePermission.STORAGE -> RingtoneDialogFrame(
            title = "Allow storage access",
            onDismissRequest = onDismiss,
            icon = Icons.Default.SdStorage,
            content = {
                RingtoneBodyText(
                    if (denied) {
                        "Storage access was denied. SuvMusic can't save the ringtone file without it. " +
                            "Allow it in the app's settings, then try again."
                    } else {
                        "SuvMusic needs storage access to save the ringtone file to your Ringtones folder."
                    }
                )
            },
            actions = {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Button(
                    onClick = {
                        if (denied) {
                            // Asking again does nothing once the user chose "Don't ask again".
                            val _ = runCatching {
                                context.startActivity(
                                    Intent(
                                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.parse("package:${context.packageName}")
                                    )
                                )
                            }
                        } else {
                            storageLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        }
                    },
                    shape = PillShape
                ) { Text(if (denied) "Open settings" else "Allow") }
            }
        )
    }
}

/**
 * Shows ringtone creation progress, then the result with the next action.
 */
@Composable
fun RingtoneProgressDialog(
    progress: Float,
    statusMessage: String,
    isComplete: Boolean,
    isSuccess: Boolean,
    isDefaultSet: Boolean,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        label = "ringtoneProgress"
    )

    val title = when {
        !isComplete -> "Creating ringtone"
        isSuccess && isDefaultSet -> "Ringtone set"
        isSuccess -> "Saved to ringtones"
        else -> "Couldn't create ringtone"
    }
    val icon = when {
        !isComplete -> Icons.Default.RingVolume
        isSuccess -> Icons.Default.CheckCircle
        else -> Icons.Default.ErrorOutline
    }
    val tint = if (isComplete && !isSuccess) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary

    RingtoneDialogFrame(
        title = title,
        onDismissRequest = onDismiss,
        icon = icon,
        iconTint = tint,
        dismissible = isComplete,
        content = {
            if (!isComplete) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RingtoneBodyText(statusMessage.ifBlank { "Starting" })
                    Text(
                        text = "${(animatedProgress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(PillShape),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )
            } else {
                RingtoneBodyText(statusMessage)
            }
        },
        actions = {
            when {
                !isComplete -> TextButton(onClick = onCancel) { Text("Cancel") }
                isSuccess && isDefaultSet -> {
                    TextButton(onClick = onOpenSettings) { Text("Sound settings") }
                    Button(onClick = onDismiss, shape = PillShape) { Text("Done") }
                }
                isSuccess -> {
                    TextButton(onClick = onDismiss) { Text("Done") }
                    Button(onClick = onOpenSettings, shape = PillShape) { Text("Open sound settings") }
                }
                else -> {
                    TextButton(onClick = onDismiss) { Text("Close") }
                    Button(onClick = onRetry, shape = PillShape) { Text("Try again") }
                }
            }
        }
    )
}
