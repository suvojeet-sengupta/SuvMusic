package com.suvojeet.suvmusic.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage

// ---------------------------------------------------------------------------
// Credits data. Every entry is backed by something in this repository: git
// history (contributors), source comments (ported code), Gradle dependencies
// (libraries) or network endpoints in the code (services and lyrics).
// ---------------------------------------------------------------------------

private data class CreditNode(
    val name: String,
    val role: String,
    val license: String? = null,
    val url: String? = null,
)

private data class CreditBranch(
    val key: String,
    val title: String,
    val icon: ImageVector,
    val nodes: List<CreditNode>,
    val expandedByDefault: Boolean = false,
)

private const val REPO_URL = "https://github.com/suvojeet-sengupta/SuvMusic"

private val CREDIT_BRANCHES = listOf(
    CreditBranch(
        key = "contributors",
        title = "Contributors",
        icon = Icons.Rounded.Groups,
        expandedByDefault = true,
        nodes = listOf(
            CreditNode(
                "SMH01",
                "SponsorBlock integration, swipe-to-dismiss player, floating mini player and light theme work on album, playlist and downloads",
            ),
            CreditNode(
                "jendermine",
                "Liquid glass navigation bar, home data saver and HQ audio download and playback fixes",
            ),
            CreditNode("MetalDroid", "Media button receiver"),
        ),
    ),
    CreditBranch(
        key = "projects",
        title = "Code from other projects",
        icon = Icons.Rounded.Code,
        expandedByDefault = true,
        nodes = listOf(
            CreditNode(
                "NewPipe Extractor",
                "Core engine for parsing YouTube data and resolving streams",
                "GPL-3.0",
                "https://github.com/TeamNewPipe/NewPipeExtractor",
            ),
            CreditNode(
                "Metrolist",
                "PoToken generator and the backup importer for other music apps are ported from Metrolist",
                "GPL-3.0",
                "https://github.com/MetrolistGroup/Metrolist",
            ),
        ),
    ),
    CreditBranch(
        key = "lyrics",
        title = "Lyrics sources",
        icon = Icons.Rounded.MusicNote,
        nodes = listOf(
            CreditNode("BetterLyrics", "Time-synced lyrics from Apple Music", url = "https://github.com/BetterLyrics"),
            CreditNode("SimpMusic", "Synced lyrics from the SimpMusic lyrics API", "GPL-3.0", "https://github.com/maxrave-dev/SimpMusic"),
            CreditNode("LRCLIB", "Open, community-maintained synced lyrics database", url = "https://lrclib.net/"),
            CreditNode("KuGou", "Synced lyrics from the KuGou music service", url = "https://www.kugou.com/"),
        ),
    ),
    CreditBranch(
        key = "services",
        title = "Services",
        icon = Icons.Rounded.Cloud,
        nodes = listOf(
            CreditNode("YouTube Music", "Catalog, search, streaming and optional account sync", url = "https://music.youtube.com/"),
            CreditNode("SponsorBlock", "Crowd-sourced segments for skipping non-music parts", "CC BY-NC-SA 4.0", "https://sponsor.ajay.app/"),
            CreditNode("Last.fm", "Scrobbling of your listening history", url = "https://www.last.fm/"),
            CreditNode("Discord", "Rich Presence to show what you are listening to", url = "https://discord.com/"),
            CreditNode("Spotify", "Reading playlists for playlist import", url = "https://open.spotify.com/"),
            CreditNode("OpenAI, Gemini and Anthropic", "Optional AI equalizer, using your own API key"),
        ),
    ),
    CreditBranch(
        key = "playback",
        title = "Playback libraries",
        icon = Icons.Rounded.PlayCircle,
        nodes = listOf(
            CreditNode("AndroidX Media3", "ExoPlayer, media session, DASH and transformer", "Apache-2.0", "https://github.com/androidx/media"),
            CreditNode("Cronet", "Chromium network stack used as a Media3 data source", "BSD-3-Clause", "https://developer.android.com/develop/connectivity/cronet"),
            CreditNode("AndroidX MediaRouter", "Output and cast device routing", "Apache-2.0", "https://developer.android.com/jetpack/androidx/releases/mediarouter"),
            CreditNode("jaudiotagger", "Reading and writing audio file tags", "LGPL-2.1", "https://www.jthink.net/jaudiotagger/"),
        ),
    ),
    CreditBranch(
        key = "ui",
        title = "Interface libraries",
        icon = Icons.Rounded.Palette,
        nodes = listOf(
            CreditNode("Jetpack Compose", "Declarative UI toolkit", "Apache-2.0", "https://developer.android.com/jetpack/compose"),
            CreditNode("Material 3", "Design system and components", "Apache-2.0", "https://m3.material.io/"),
            CreditNode("Navigation Compose", "Screen navigation", "Apache-2.0", "https://developer.android.com/jetpack/compose/navigation"),
            CreditNode("Glance", "Home screen widget", "Apache-2.0", "https://developer.android.com/jetpack/compose/glance"),
            CreditNode("Coil 3", "Image loading", "Apache-2.0", "https://coil-kt.github.io/coil/"),
            CreditNode("Miuix", "Backdrop blur effects", "Apache-2.0", "https://github.com/compose-miuix-ui/miuix"),
        ),
    ),
    CreditBranch(
        key = "network",
        title = "Networking libraries",
        icon = Icons.Rounded.Public,
        nodes = listOf(
            CreditNode("OkHttp", "HTTP client", "Apache-2.0", "https://square.github.io/okhttp/"),
            CreditNode("Retrofit", "Type-safe HTTP APIs", "Apache-2.0", "https://square.github.io/retrofit/"),
            CreditNode("Ktor client", "HTTP and WebSocket client", "Apache-2.0", "https://ktor.io/"),
            CreditNode("kotlinx.serialization", "JSON serialization", "Apache-2.0", "https://github.com/Kotlin/kotlinx.serialization"),
            CreditNode("Gson", "JSON parsing", "Apache-2.0", "https://github.com/google/gson"),
            CreditNode("Protocol Buffers", "Compact binary data format", "BSD-3-Clause", "https://protobuf.dev/"),
            CreditNode("jsoup", "HTML parsing", "MIT", "https://jsoup.org/"),
        ),
    ),
    CreditBranch(
        key = "data",
        title = "Data and storage",
        icon = Icons.Rounded.Storage,
        nodes = listOf(
            CreditNode("Room", "Local database", "Apache-2.0", "https://developer.android.com/training/data-storage/room"),
            CreditNode("DataStore", "Settings storage", "Apache-2.0", "https://developer.android.com/topic/libraries/architecture/datastore"),
            CreditNode("WorkManager", "Background downloads and tasks", "Apache-2.0", "https://developer.android.com/topic/libraries/architecture/workmanager"),
            CreditNode("Security Crypto", "Encrypted preferences", "Apache-2.0", "https://developer.android.com/jetpack/androidx/releases/security"),
        ),
    ),
    CreditBranch(
        key = "platform",
        title = "Platform and tooling",
        icon = Icons.Rounded.Build,
        nodes = listOf(
            CreditNode("Kotlin and coroutines", "Language and concurrency", "Apache-2.0", "https://kotlinlang.org/"),
            CreditNode("Koin", "Dependency injection", "Apache-2.0", "https://insert-koin.io/"),
            CreditNode("Hilt", "Dependency injection", "Apache-2.0", "https://dagger.dev/hilt/"),
            CreditNode("ACRA", "Crash reporting", "Apache-2.0", "https://www.acra.ch/"),
            CreditNode("Android NDK", "Native C++ audio processing", url = "https://developer.android.com/ndk"),
        ),
    ),
)

// ---------------------------------------------------------------------------
// Tree geometry. The trunk runs through the creator avatar's centre; each
// branch icon sits at the end of an elbow off the trunk, and its children
// hang off a second vertical line dropped from the branch icon's centre.
// ---------------------------------------------------------------------------

private val AvatarSize = 40.dp
private val TrunkX = AvatarSize / 2
private val ElbowLength = 14.dp
private val BranchIconSize = 36.dp
private val BranchIconStart = TrunkX + ElbowLength
private val ChildLineX = BranchIconStart + BranchIconSize / 2
private val ChildStart = ChildLineX + ElbowLength
private val LineWidth = 1.5.dp
private val CornerRadius = 8.dp
private val JointRadius = 3.dp

/** Draws a joint: a small solid dot where a line meets the trunk or a node. */
private fun DrawScope.drawJoint(center: Offset, color: Color) {
    drawCircle(color, radius = JointRadius.toPx(), center = center)
}

/**
 * Draws one connector segment at [x]. When [continues] the vertical line runs
 * the full height with a T off to [endX]; otherwise it stops with a rounded
 * elbow at [centerY].
 */
private fun DrawScope.drawConnector(
    x: Float,
    endX: Float,
    centerY: Float,
    continues: Boolean,
    color: Color,
) {
    val stroke = LineWidth.toPx()
    if (continues) {
        drawLine(color, Offset(x, 0f), Offset(x, size.height), stroke)
        drawLine(color, Offset(x, centerY), Offset(endX, centerY), stroke)
    } else {
        val r = CornerRadius.toPx()
        val path = Path().apply {
            moveTo(x, 0f)
            lineTo(x, centerY - r)
            cubicTo(x, centerY - r * 0.45f, x + r * 0.45f, centerY, x + r, centerY)
            lineTo(endX, centerY)
        }
        drawPath(path, color, style = Stroke(width = stroke, cap = StrokeCap.Butt))
    }
    drawJoint(Offset(endX, centerY), color)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreditsScreen(onBackClick: () -> Unit) {
    val context = LocalContext.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val openUri: (String) -> Unit = { uri ->
        val _ = runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    // Opaque line colour so overlapping segments never show darker joints.
    val lineColor = MaterialTheme.colorScheme.onSurfaceVariant
        .copy(alpha = 0.35f)
        .compositeOver(MaterialTheme.colorScheme.surface)

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text("Credits") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 120.dp),
        ) {
            item(key = "about") {
                AboutCard(onOpenUri = openUri)
                Spacer(Modifier.height(24.dp))
            }
            item(key = "root") {
                CreatorRoot(lineColor = lineColor, onOpenUri = openUri)
            }
            itemsIndexed(CREDIT_BRANCHES, key = { _, branch -> branch.key }) { index, branch ->
                CreditBranchItem(
                    branch = branch,
                    isLast = index == CREDIT_BRANCHES.lastIndex,
                    lineColor = lineColor,
                    onOpenUri = openUri,
                )
            }
            item(key = "footer") {
                Text(
                    text = "Tap an entry to open its project page. Names and trademarks belong to their respective owners.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 28.dp, start = 16.dp, end = 16.dp),
                )
            }
        }
    }
}

@Composable
private fun AboutCard(onOpenUri: (String) -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = "SuvMusic",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "A free and open-source music player for Android, made possible by the people and projects below.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LinkPill("Source code") { onOpenUri(REPO_URL) }
                LinkPill("All contributors") { onOpenUri("$REPO_URL/graphs/contributors") }
                LinkPill("License: GPL-3.0") { onOpenUri("$REPO_URL/blob/main/LICENSE") }
            }
        }
    }
}

@Composable
private fun LinkPill(label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun CreatorRoot(lineColor: Color, onOpenUri: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                // Trunk starts at the avatar's centre and runs into the first branch.
                val x = TrunkX.toPx()
                drawLine(lineColor, Offset(x, AvatarSize.toPx() / 2), Offset(x, size.height), LineWidth.toPx())
            }
            .padding(bottom = 12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(AvatarSize)
                .border(LineWidth, lineColor, CircleShape)
                .padding(3.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "SS",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            AsyncImage(
                model = "https://avatars.githubusercontent.com/u/107928380?v=4",
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Suvojeet Sengupta",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Creator and lead developer",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LinkPill("GitHub") { onOpenUri("https://github.com/suvojeet-sengupta") }
                LinkPill("Website") { onOpenUri("https://suvojeet-sengupta.github.io/SuvMusic-Website/") }
                LinkPill("Telegram") { onOpenUri("https://t.me/suvojeet_sengupta") }
                LinkPill("Instagram") { onOpenUri("https://www.instagram.com/suvojeet__sengupta") }
                LinkPill("Email") { onOpenUri("mailto:suvojeet@suvojeetsengupta.in") }
            }
        }
    }
}

@Composable
private fun CreditBranchItem(
    branch: CreditBranch,
    isLast: Boolean,
    lineColor: Color,
    onOpenUri: (String) -> Unit,
) {
    var expanded by rememberSaveable(branch.key) { mutableStateOf(branch.expandedByDefault) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "chevron",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                if (!isLast) {
                    val x = TrunkX.toPx()
                    drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), LineWidth.toPx())
                }
            },
    ) {
        // Branch header: elbow from the trunk into the branch icon.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val cy = size.height / 2
                    val trunk = TrunkX.toPx()
                    val iconStart = BranchIconStart.toPx()
                    if (isLast) {
                        drawConnector(trunk, iconStart, cy, continues = false, color = lineColor)
                    } else {
                        drawLine(lineColor, Offset(trunk, cy), Offset(iconStart, cy), LineWidth.toPx())
                    }
                    drawJoint(Offset(trunk, cy), lineColor)
                    if (expanded) {
                        // Start below the icon: its tonal container is translucent, so a line
                        // drawn from the centre would show through it.
                        val x = ChildLineX.toPx()
                        val iconBottom = cy + BranchIconSize.toPx() / 2
                        drawLine(lineColor, Offset(x, iconBottom), Offset(x, size.height), LineWidth.toPx())
                    }
                }
                .padding(start = BranchIconStart, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(BranchIconSize)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(LineWidth, lineColor, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = branch.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(
                        role = Role.Button,
                        onClickLabel = if (expanded) "Collapse" else "Expand",
                    ) { expanded = !expanded }
                    .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = branch.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = branch.nodes.size.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(24.dp)
                        .rotate(chevronRotation),
                )
            }
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                branch.nodes.forEachIndexed { index, node ->
                    CreditNodeRow(
                        node = node,
                        continues = index < branch.nodes.lastIndex,
                        lineColor = lineColor,
                        onOpenUri = onOpenUri,
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun CreditNodeRow(
    node: CreditNode,
    continues: Boolean,
    lineColor: Color,
    onOpenUri: (String) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                drawConnector(
                    x = ChildLineX.toPx(),
                    endX = ChildStart.toPx(),
                    centerY = size.height / 2,
                    continues = continues,
                    color = lineColor,
                )
            }
            .padding(start = ChildStart, top = 4.dp, bottom = 4.dp),
    ) {
        val url = node.url
        if (url != null) {
            Surface(
                onClick = { onOpenUri(url) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                CreditNodeContent(node)
            }
        } else {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                CreditNodeContent(node)
            }
        }
    }
}

@Composable
private fun CreditNodeContent(node: CreditNode) {
    Row(
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = initialsOf(node.name),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = node.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                node.license?.let { license ->
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = license,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            Text(
                text = node.role,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (node.url != null) {
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = "Open link",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

private fun initialsOf(name: String): String {
    val words = name
        .split(' ', '-', '.', '_', ',')
        .filter { it.isNotBlank() && it != "and" }
    return when {
        words.isEmpty() -> name.take(1).uppercase()
        words.size == 1 -> words[0].take(2).uppercase()
        else -> (words[0].take(1) + words[1].take(1)).uppercase()
    }
}
