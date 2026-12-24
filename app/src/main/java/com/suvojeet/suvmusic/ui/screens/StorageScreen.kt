package com.suvojeet.suvmusic.ui.screens

import android.net.Uri
import android.os.StatFs
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.documentfile.provider.DocumentFile
import com.suvojeet.suvmusic.data.repository.DownloadRepository
import com.suvojeet.suvmusic.ui.viewmodel.SettingsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class Slice(val label: String, val bytes: Long, val color: Color)

private enum class ClearTarget(val title: String, val body: String) {
    IMAGES("Clear image cache?", "Covers and artist photos are fetched again the next time you see them."),
    THUMBNAILS("Clear saved artwork?", "Artwork saved for your downloads is fetched again when you are online."),
    OTHER("Clear leftover files?", "Removes old update installers, exported Recap videos, logs and temporary share files."),
    DOWNLOADS("Delete all downloads?", "Every downloaded song is removed from this phone. This can't be undone.")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageScreen(
    downloadRepository: DownloadRepository,
    settingsViewModel: SettingsViewModel,
    onBackClick: () -> Unit,
    onPlayerCacheClick: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val uiState by settingsViewModel.uiState.collectAsState()

    var info by remember { mutableStateOf<DownloadRepository.StorageInfo?>(null) }
    var device by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<ClearTarget?>(null) }

    suspend fun reload() {
        val (fresh, phone) = withContext(Dispatchers.IO) {
            val stat = runCatching { StatFs(context.filesDir.path) }.getOrNull()
            downloadRepository.getStorageInfo() to stat?.let { it.availableBytes to it.totalBytes }
        }
        info = fresh
        device = phone
    }

    fun run(action: suspend () -> Unit) {
        val before = info?.totalBytes ?: 0L
        busy = true
        scope.launch {
            withContext(Dispatchers.IO) { action() }
            reload()
            busy = false
            val freed = before - (info?.totalBytes ?: before)
            if (freed > 0L) {
                Toast.makeText(context, "Freed ${formatBytes(freed)}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        uri?.let {
            val _ = runCatching {
                context.contentResolver.takePersistableUriPermission(
                    it,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            settingsViewModel.setDownloadLocation(it.toString())
        }
    }

    LaunchedEffect(Unit) { reload() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Storage", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        val current = info
        if (current == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
            }
            return@Scaffold
        }

        val slices = listOf(
            Slice("Downloads", current.downloadedSongsBytes, MaterialTheme.colorScheme.primary),
            Slice("Player cache", current.progressiveCacheBytes, MaterialTheme.colorScheme.tertiary),
            Slice("Images", current.imageCacheBytes + current.thumbnailsBytes, MaterialTheme.colorScheme.secondary),
            Slice("Other", current.otherBytes, MaterialTheme.colorScheme.outline)
        )
        val clearable = current.imageCacheBytes + current.otherBytes + current.progressiveCacheBytes

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = com.suvojeet.suvmusic.ui.components.settingsBottomPadding())
        ) {
            item(key = "overview") {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                    Text(
                        formatBytes(current.totalBytes),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        device?.let { (free, _) -> "used by SuvMusic · ${formatBytes(free)} free on this phone" } ?: "used by SuvMusic",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(18.dp))
                    UsageBar(slices, current.totalBytes)
                    Spacer(Modifier.height(14.dp))
                    slices.forEach { slice -> LegendRow(slice) }
                    device?.let { (free, total) ->
                        if (total > 0L) {
                            Spacer(Modifier.height(16.dp))
                            PhoneBar(appBytes = current.totalBytes, free = free, total = total)
                        }
                    }
                    if (clearable > 1024L * 1024L) {
                        Spacer(Modifier.height(18.dp))
                        Button(
                            onClick = {
                                run {
                                    downloadRepository.clearProgressiveCache()
                                    downloadRepository.clearImageCache()
                                    downloadRepository.clearOtherFiles()
                                }
                            },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Free up ${formatBytes(clearable)}", fontWeight = FontWeight.SemiBold)
                        }
                        Text(
                            "Clears caches only. Your downloads, playlists and settings stay.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
            }

            item(key = "downloads") {
                Group("Downloads") {
                    Row2(
                        title = "${current.downloadedSongsCount} ${if (current.downloadedSongsCount == 1) "song" else "songs"}",
                        subtitle = "Saved for offline listening",
                        value = formatBytes(current.downloadedSongsBytes)
                    )
                    Divider()
                    val customFolder = uiState.downloadLocation
                    val folderName = remember(customFolder) {
                        customFolder?.let { runCatching { DocumentFile.fromTreeUri(context, Uri.parse(it))?.name }.getOrNull() }
                    }
                    Row2(
                        title = "Save to",
                        subtitle = when {
                            customFolder == null -> "Music/SuvMusic (default)"
                            folderName != null -> folderName
                            else -> "Custom folder"
                        },
                        action = "Change",
                        onAction = { folderPicker.launch(null) }
                    )
                    if (customFolder != null) {
                        TextButton(
                            onClick = { settingsViewModel.setDownloadLocation(null) },
                            modifier = Modifier.padding(start = 8.dp)
                        ) { Text("Use the default folder") }
                    }
                }
            }

            item(key = "cache") {
                Group("Cache") {
                    Row2(
                        title = "Player cache",
                        subtitle = "Songs kept so replays start instantly",
                        value = formatBytes(current.progressiveCacheBytes),
                        onClick = onPlayerCacheClick,
                        chevron = true
                    )
                    Divider()
                    Row2(
                        title = "Image cache",
                        subtitle = "Covers and artist photos",
                        value = formatBytes(current.imageCacheBytes),
                        action = "Clear".takeIf { current.imageCacheBytes > 0L },
                        onAction = { confirm = ClearTarget.IMAGES }
                    )
                    Divider()
                    Row2(
                        title = "Saved artwork",
                        subtitle = "Artwork for downloaded songs",
                        value = formatBytes(current.thumbnailsBytes),
                        action = "Clear".takeIf { current.thumbnailsBytes > 0L },
                        onAction = { confirm = ClearTarget.THUMBNAILS }
                    )
                    Divider()
                    Row2(
                        title = "Leftover files",
                        subtitle = "Old updates, Recap videos, logs",
                        value = formatBytes(current.otherBytes),
                        action = "Clear".takeIf { current.otherBytes > 0L },
                        onAction = { confirm = ClearTarget.OTHER }
                    )
                }
            }

            if (current.downloadedSongsCount > 0) {
                item(key = "danger") {
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                        OutlinedButton(
                            onClick = { confirm = ClearTarget.DOWNLOADS },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Delete all downloads", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }

    confirm?.let { target ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(target.title) },
            text = { Text(target.body) },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    run {
                        when (target) {
                            ClearTarget.IMAGES -> downloadRepository.clearImageCache()
                            ClearTarget.THUMBNAILS -> downloadRepository.clearThumbnails()
                            ClearTarget.OTHER -> downloadRepository.clearOtherFiles()
                            ClearTarget.DOWNLOADS -> downloadRepository.deleteAllDownloads()
                        }
                    }
                }) {
                    Text(
                        if (target == ClearTarget.DOWNLOADS) "Delete" else "Clear",
                        color = if (target == ClearTarget.DOWNLOADS) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun UsageBar(slices: List<Slice>, total: Long) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(14.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        if (total > 0L) {
            slices.filter { it.bytes > 0L }.forEach { slice ->
                val weight = (slice.bytes.toFloat() / total).coerceAtLeast(0.01f)
                Box(Modifier.weight(weight).fillMaxHeight().background(slice.color))
            }
            val usedWeight = slices.sumOf { it.bytes }.toFloat() / total
            if (usedWeight < 0.999f) Spacer(Modifier.weight(1f - usedWeight.coerceAtMost(1f) + 0.0001f))
        }
    }
}

@Composable
private fun LegendRow(slice: Slice) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(slice.color, CircleShape))
        Spacer(Modifier.width(10.dp))
        Text(slice.label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
        Text(formatBytes(slice.bytes), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PhoneBar(appBytes: Long, free: Long, total: Long) {
    val usedByOthers = (total - free - appBytes).coerceAtLeast(0L)
    Column {
        Text("Phone storage", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            if (usedByOthers > 0L) Box(Modifier.weight(usedByOthers.toFloat()).fillMaxHeight().background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)))
            if (appBytes > 0L) Box(Modifier.weight(appBytes.toFloat().coerceAtLeast(total * 0.005f)).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
            if (free > 0L) Spacer(Modifier.weight(free.toFloat()))
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "${formatBytes(total - free)} of ${formatBytes(total)} used · highlighted part is SuvMusic",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Column(Modifier.padding(top = 20.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
        )
        Column(
            Modifier
                .padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            content()
        }
    }
}

@Composable
private fun Divider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}

@Composable
private fun Row2(
    title: String,
    subtitle: String,
    value: String? = null,
    action: String? = null,
    onAction: () -> Unit = {},
    onClick: (() -> Unit)? = null,
    chevron: Boolean = false
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (value != null) {
            Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (action != null) {
            FilledTonalButton(onClick = onAction, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp), modifier = Modifier.height(34.dp)) {
                Text(action, style = MaterialTheme.typography.labelLarge)
            }
        }
        if (chevron) {
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> String.format("%.1f GB", bytes / (1024.0 * 1024 * 1024))
    bytes >= 1024L * 1024 -> String.format("%.0f MB", bytes / (1024.0 * 1024))
    bytes >= 1024L -> String.format("%.0f KB", bytes / 1024.0)
    else -> "$bytes B"
}
