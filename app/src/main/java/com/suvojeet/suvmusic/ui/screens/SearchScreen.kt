package com.suvojeet.suvmusic.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.suvojeet.suvmusic.core.model.Album
import com.suvojeet.suvmusic.core.model.Artist
import com.suvojeet.suvmusic.core.model.Playlist
import com.suvojeet.suvmusic.core.model.Song
import com.suvojeet.suvmusic.core.model.MusicSource
import com.suvojeet.suvmusic.core.model.RecentSearchItem
import com.suvojeet.suvmusic.ui.components.AddToPlaylistSheet
import com.suvojeet.suvmusic.ui.components.CreatePlaylistDialog
import com.suvojeet.suvmusic.ui.components.SearchResultsSkeleton
import com.suvojeet.suvmusic.ui.components.SongMenuBottomSheet
import com.suvojeet.suvmusic.ui.viewmodel.PlaylistManagementViewModel
import com.suvojeet.suvmusic.ui.viewmodel.ResultFilter
import com.suvojeet.suvmusic.ui.viewmodel.SearchTab
import com.suvojeet.suvmusic.ui.viewmodel.SearchUiState
import com.suvojeet.suvmusic.ui.viewmodel.SearchViewModel
import com.suvojeet.suvmusic.ui.theme.SquircleShape
import com.suvojeet.suvmusic.util.dpadFocusable

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    onSongClick: (List<Song>, Int) -> Unit,
    onArtistClick: (String) -> Unit = {},
    onPlaylistClick: (String) -> Unit = {},
    onAlbumClick: (Album) -> Unit = {},
    currentSong: Song? = null,
    viewModel: SearchViewModel = koinViewModel(),
    playlistViewModel: PlaylistManagementViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current
    var isSearchActive by remember { mutableStateOf(false) }

    var showSongMenu by remember { mutableStateOf(false) }
    var selectedSong: Song? by remember { mutableStateOf(null) }
    
    // The content grid. Hoisted so header/focus logic can observe the list that
    // actually scrolls (this used to watch an unattached LazyListState).
    val gridState = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    
    // Scroll tracking for hiding headers
    var isHeaderVisible by remember { mutableStateOf(true) }
    
    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                val delta = available.y
                if (delta < -20 && isHeaderVisible) {
                    isHeaderVisible = false
                } else if (delta > 20 && !isHeaderVisible) {
                    isHeaderVisible = true
                }
                return Offset.Zero
            }
        }
    }

    // Always show header at the very top. derivedStateOf so scrolling only
    // invalidates when the at-top flag flips, not on every scroll frame.
    val isAtTop by remember {
        derivedStateOf { gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0 }
    }
    LaunchedEffect(isAtTop) {
        if (isAtTop) isHeaderVisible = true
    }
    
    // Always show headers when search is expanded/active
    val effectiveHeaderVisibility = isHeaderVisible || isSearchActive
    
    // Observed off-composition so scroll start/stop doesn't recompose the screen.
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.isScrollInProgress }.collect { scrolling ->
            if (scrolling) focusManager.clearFocus()
        }
    }
    
    
    androidx.compose.runtime.LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is com.suvojeet.suvmusic.ui.viewmodel.SearchEvent.ShowAddToPlaylistSheet -> {
                    playlistViewModel.showAddToPlaylistSheet(event.song)
                }
            }
        }
    }
    
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            val voiceContext = androidx.compose.ui.platform.LocalContext.current
            var showVoiceSearch by remember { mutableStateOf(false) }
            val voiceSearchLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                contract = androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
            ) { result ->
                if (result.resultCode == android.app.Activity.RESULT_OK) {
                    val spokenText = result.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.get(0)
                    if (!spokenText.isNullOrBlank()) {
                        viewModel.onQueryChange(spokenText)
                        viewModel.search()
                    }
                }
            }

            val systemVoiceSearch: () -> Unit = {
                val intent = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Say a song or artist")
                }
                try { voiceSearchLauncher.launch(intent) }
                catch (e: Exception) {
                    com.suvojeet.suvmusic.util.SnackbarUtil.showWarning("Voice search isn't available on this phone")
                }
            }
            val micPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                contract = androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) showVoiceSearch = true else systemVoiceSearch()
            }
            val startVoiceSearch: () -> Unit = {
                val hasMic = androidx.core.content.ContextCompat.checkSelfPermission(
                    voiceContext, android.Manifest.permission.RECORD_AUDIO
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                when {
                    !android.speech.SpeechRecognizer.isRecognitionAvailable(voiceContext) -> systemVoiceSearch()
                    hasMic -> showVoiceSearch = true
                    else -> micPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                }
            }
            if (showVoiceSearch) {
                com.suvojeet.suvmusic.ui.components.VoiceSearchSheet(
                    onResult = { spokenText ->
                        showVoiceSearch = false
                        viewModel.onQueryChange(spokenText)
                        viewModel.search()
                    },
                    onDismiss = { showVoiceSearch = false }
                )
            }

            AnimatedVisibility(
                visible = effectiveHeaderVisibility,
                enter = fadeIn(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) +
                        expandVertically(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)),
                exit = fadeOut(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) +
                       shrinkVertically(animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
            ) {
                Column {
                    // Large page title, like the other tabs. Hidden while the search
                    // field is expanded so the suggestions get the whole screen.
                    AnimatedVisibility(
                        visible = !isSearchActive,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Text(
                            text = "Search",
                            style = MaterialTheme.typography.headlineMedium.copy(letterSpacing = (-0.5).sp),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp)
                        )
                    }

                    // Expanded, the bar should fill the screen edge to edge; the 16dp inset
                    // used for the collapsed pill left odd gutters around the suggestions.
                    val barInset by animateDpAsState(
                        targetValue = if (isSearchActive) 0.dp else 16.dp,
                        label = "searchBarInset"
                    )
                    val runSearch: () -> Unit = {
                        viewModel.search()
                        isSearchActive = false
                        focusManager.clearFocus()
                    }
                    // Deprecated in favour of SearchBarState + TextFieldState; the query and
                    // expanded flag live in the ViewModel, so that migration is a separate change.
                    @Suppress("DEPRECATION")
                    SearchBar(
                        inputField = {
                            SearchBarDefaults.InputField(
                                query = uiState.query,
                                onQueryChange = { viewModel.onQueryChange(it) },
                                onSearch = { runSearch() },
                                expanded = isSearchActive,
                                onExpandedChange = { isSearchActive = it },
                                placeholder = {
                                    Text(
                                        "What do you want to hear?",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = {
                                    if (isSearchActive) {
                                        IconButton(onClick = {
                                            isSearchActive = false
                                            viewModel.onBackPressed()
                                            focusManager.clearFocus()
                                        }) {
                                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                                        }
                                    } else {
                                        Icon(Icons.Default.Search, "Search")
                                    }
                                },
                                trailingIcon = {
                                    if (uiState.query.isNotEmpty()) {
                                        IconButton(onClick = { viewModel.onQueryChange("") }) {
                                            Icon(Icons.Default.Clear, "Clear")
                                        }
                                    } else {
                                        IconButton(onClick = startVoiceSearch) {
                                            Icon(Icons.Default.Mic, "Voice Search")
                                        }
                                    }
                                }
                            )
                        },
                        expanded = isSearchActive,
                        onExpandedChange = { isSearchActive = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = barInset, vertical = 8.dp),
                        colors = SearchBarDefaults.colors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ),
                        shape = SquircleShape
                    ) {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(bottom = 16.dp)
                        ) {
                            // Always offer the typed text itself as the first row, so the
                            // panel is never blank while suggestions load (or when there are none).
                            if (uiState.query.isNotBlank()) {
                                item(key = "search_typed", contentType = "typed") {
                                    TypedQueryRow(query = uiState.query.trim(), onClick = runSearch)
                                }
                            }
                            if (uiState.showSuggestions && uiState.query.isNotBlank() && uiState.suggestions.isNotEmpty()) {
                                items(
                                    items = uiState.suggestions
                                        .filter { !it.equals(uiState.query.trim(), ignoreCase = true) }
                                        .take(6),
                                    key = { it },
                                    contentType = { "suggestion" }
                                ) { suggestion ->
                                    SuggestionItem(
                                        suggestion = suggestion,
                                        typed = uiState.query,
                                        onClick = {
                                            viewModel.onSuggestionClick(suggestion)
                                            isSearchActive = false
                                            focusManager.clearFocus()
                                        },
                                        onFill = { viewModel.onQueryChange("$suggestion ") }
                                    )
                                }
                            }

                            // Zero-state mood row — fills the blank pre-typing screen with
                            // one-tap searches instead of leaving it empty.
                            if (uiState.query.isBlank() && uiState.selectedTab == SearchTab.YOUTUBE_MUSIC) {
                                item {
                                    Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                                        com.suvojeet.suvmusic.ui.components.SearchSectionHeader(
                                            title = androidx.compose.ui.res.stringResource(com.suvojeet.suvmusic.R.string.label_browse_by_mood),
                                            ruleAbove = false
                                        )
                                        MoodChipsSection(
                                            selectedMood = null,
                                            onMoodSelected = { mood ->
                                                viewModel.onQueryChange("$mood songs")
                                                viewModel.search(saveToHistory = false)
                                                isSearchActive = false
                                                focusManager.clearFocus()
                                            }
                                        )
                                    }
                                }
                            }

                            if (uiState.query.isBlank() && uiState.recentSearches.isNotEmpty()) {
                                item {
                                    com.suvojeet.suvmusic.ui.components.SearchSectionHeader(
                                        title = "Recent searches",
                                        actionLabel = "Clear all",
                                        onAction = { viewModel.clearRecentSearches() },
                                        modifier = Modifier.padding(top = 12.dp),
                                        ruleAbove = false
                                    )
                                }

                                items(
                                    items = uiState.recentSearches,
                                    key = { it.id },
                                    contentType = { it.javaClass.simpleName }
                                ) { item ->
                                    com.suvojeet.suvmusic.ui.components.RecentSearchRow(
                                        item = item,
                                        onClick = {
                                            viewModel.onRecentSearchClick(item)
                                            when (item) {
                                                is RecentSearchItem.SongItem -> onSongClick(listOf(item.song), 0)
                                                is RecentSearchItem.AlbumItem -> onAlbumClick(item.album)
                                                is RecentSearchItem.PlaylistItem -> onPlaylistClick(item.playlist.id)
                                                is RecentSearchItem.QueryItem -> {
                                                    isSearchActive = false
                                                    focusManager.clearFocus()
                                                }
                                            }
                                        },
                                        onRemove = { viewModel.removeRecentSearch(item) },
                                        modifier = Modifier.animateItem()
                                    )
                                }
                            }
                        }
                    }

                    // Source switch (YouTube Music / HQ Audio). Both are always available
                    // regardless of the active source, so the user can cross-search.
                    val visibleTabs = remember(uiState.currentSource) {
                        if (uiState.currentSource == MusicSource.REMOTE) {
                            listOf(SearchTab.REMOTE, SearchTab.YOUTUBE_MUSIC)
                        } else {
                            listOf(SearchTab.YOUTUBE_MUSIC, SearchTab.REMOTE)
                        }
                    }
                    SourceToggle(
                        tabs = visibleTabs,
                        selected = uiState.selectedTab,
                        onSelect = { viewModel.onTabChange(it) },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )

                    AnimatedVisibility(
                        visible = uiState.query.isNotBlank(),
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        val filters = if (uiState.selectedTab == SearchTab.REMOTE) {
                            listOf(
                                ResultFilter.ALL to "All",
                                ResultFilter.SONGS to "Songs",
                                ResultFilter.ALBUMS to "Albums",
                                ResultFilter.ARTISTS to "Artists",
                                ResultFilter.COMMUNITY_PLAYLISTS to "Playlists"
                            )
                        } else {
                            listOf(
                                ResultFilter.ALL to "All",
                                ResultFilter.SONGS to "Songs",
                                ResultFilter.VIDEOS to "Videos",
                                ResultFilter.ALBUMS to "Albums",
                                ResultFilter.ARTISTS to "Artists",
                                ResultFilter.COMMUNITY_PLAYLISTS to "Community",
                                ResultFilter.FEATURED_PLAYLISTS to "Featured"
                            )
                        }

                        com.suvojeet.suvmusic.ui.components.SearchFilterPills(
                            options = filters,
                            selected = uiState.resultFilter,
                            onSelect = { viewModel.setResultFilter(it) },
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                }
            }

            // Content Area
            val windowSize = com.suvojeet.suvmusic.ui.utils.rememberWindowSize()
            val gridColumns = when (windowSize) {
                com.suvojeet.suvmusic.ui.utils.WindowSize.Compact -> 1
                else -> 2
            }
            // Pair categories up once per list change, not on every recomposition.
            val browseRows = remember(uiState.browseCategories) { uiState.browseCategories.chunked(2) }
            // New results should start at the top, not wherever the last list was scrolled.
            LaunchedEffect(uiState.query, uiState.resultFilter, uiState.selectedTab, uiState.isLoading) {
                if (uiState.isLoading) gridState.scrollToItem(0)
            }

            androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                state = gridState,
                columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(gridColumns),
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(nestedScrollConnection),
                contentPadding = PaddingValues(top = 4.dp, bottom = 160.dp)
            ) {
                if (uiState.isLoading) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "search_loading", contentType = "loading") {
                        // Skeleton rows instead of a bare spinner: the list doesn't
                        // jump when results land, and perceived load time drops.
                        SearchResultsSkeleton(modifier = Modifier.padding(top = 8.dp))
                    }
                }

                if (!uiState.isLoading && uiState.query.isNotBlank()) {
                    searchResults(
                        uiState = uiState,
                        currentSongId = currentSong?.id,
                        isHq = uiState.selectedTab == SearchTab.REMOTE,
                        onSongClick = { index ->
                            viewModel.addToRecentSearches(uiState.results[index])
                            onSongClick(uiState.results, index)
                        },
                        onSongMore = { song -> selectedSong = song; showSongMenu = true },
                        onArtistClick = onArtistClick,
                        onAlbumClick = { album -> viewModel.addToRecentSearches(album); onAlbumClick(album) },
                        onPlaylistClick = { playlist -> viewModel.addToRecentSearches(playlist); onPlaylistClick(playlist.id) },
                        onSeeAll = { filter -> viewModel.setResultFilter(filter) },
                        onRetry = { viewModel.search(saveToHistory = false) }
                    )
                }

                if (uiState.query.isBlank()) {
                    // Trending first, as a compact chip row: it used to sit below ~30 genre
                    // tiles, and only appeared when there were no recent searches at all.
                    if (uiState.trendingSearches.isNotEmpty()) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "trending", contentType = "trending") {
                            Column(modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                                com.suvojeet.suvmusic.ui.components.SearchSectionHeader(
                                    title = "Trending searches",
                                    ruleAbove = false
                                )
                                TrendingChips(
                                    terms = uiState.trendingSearches,
                                    onClick = { viewModel.onTrendingSearchClick(it) }
                                )
                            }
                        }
                    }

                    if (uiState.selectedTab == SearchTab.REMOTE) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "hq_intro", contentType = "hq_intro") {
                            HqAudioIntroCard(modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp))
                        }
                    }

                    // "Start browsing" — colored category tiles laid out two per row.
                    // Categories come from getMoodsAndGenres() (see SearchViewModel), so
                    // nothing here is hardcoded; clicking one runs onCategoryClick().
                    if (uiState.selectedTab == SearchTab.YOUTUBE_MUSIC && browseRows.isNotEmpty()) {
                        // One lazy item per row of tiles: this used to be a single item holding
                        // a Column of ~15 rows (30 tiles, 60 shadowed layers), all composed and
                        // measured at once, which is what made the browse grid stutter.
                        item(span = { GridItemSpan(maxLineSpan) }, key = "browse_header", contentType = "browse_header") {
                            com.suvojeet.suvmusic.ui.components.SearchSectionHeader(
                                title = "Start browsing",
                                ruleAbove = false,
                                modifier = Modifier.padding(top = 24.dp)
                            )
                        }
                        itemsIndexed(
                            items = browseRows,
                            key = { index, row -> "browse_${index}_${row.first().browseId}_${row.first().title}" },
                            span = { _, _ -> GridItemSpan(maxLineSpan) },
                            contentType = { _, _ -> "browse_row" }
                        ) { _, rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowItems.forEach { category ->
                                    com.suvojeet.suvmusic.ui.components.BrowseMoodTile(
                                        category = category,
                                        onClick = { viewModel.onCategoryClick(category) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                // Keep a lone trailing tile half-width instead of stretched.
                                if (rowItems.size == 1) Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        if (showSongMenu && selectedSong != null) {
            val song = selectedSong!!
            SongMenuBottomSheet(
                isVisible = showSongMenu, onDismiss = { showSongMenu = false }, song = song,
                isCurrentlyPlaying = song.id == currentSong?.id,
                onPlayNext = { viewModel.playNext(song) }, onAddToQueue = { viewModel.addToQueue(song) },
                onAddToPlaylist = { viewModel.addToPlaylist(song) }, onDownload = { viewModel.downloadSong(song) },
                onShare = {
                    val shareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(android.content.Intent.EXTRA_TEXT, "Check out this song: ${song.title} by ${song.artist}\n\nhttps://music.youtube.com/watch?v=${song.id}")
                    }
                    context.startActivity(android.content.Intent.createChooser(shareIntent, "Share Song"))
                },
                onViewArtist = song.artistId?.let { id -> { onArtistClick(id) } }, onViewAlbum = null
            )
        }
        
        // Add to playlist: sheet, create dialog, duplicate prompt and messages.
        com.suvojeet.suvmusic.ui.components.PlaylistManagementHost(viewModel = playlistViewModel)
    }
}

/** Songs shown under "All" before "See all"; the full list is one tap away. */
private const val ALL_SONG_PREVIEW = 5

/**
 * Results for the current query, shared by the YouTube Music and HQ Audio tabs (they used to
 * be two copies of the same ~90 lines). "All" leads with a top result and a short song list,
 * so songs are no longer buried under three carousels.
 */
private fun LazyGridScope.searchResults(
    uiState: SearchUiState,
    currentSongId: String?,
    isHq: Boolean,
    onSongClick: (Int) -> Unit,
    onSongMore: (Song) -> Unit,
    onArtistClick: (String) -> Unit,
    onAlbumClick: (Album) -> Unit,
    onPlaylistClick: (Playlist) -> Unit,
    onSeeAll: (ResultFilter) -> Unit,
    onRetry: () -> Unit
) {
    val results = uiState.results
    val emptyState: () -> Unit = {
        item(span = { GridItemSpan(maxLineSpan) }, key = "search_empty") {
            SearchEmptyState(query = uiState.query.trim(), error = uiState.error, isHq = isHq, onRetry = onRetry)
        }
    }

    if (uiState.resultFilter != ResultFilter.ALL) {
        val isEmpty = when (uiState.resultFilter) {
            ResultFilter.SONGS, ResultFilter.VIDEOS -> results.isEmpty()
            ResultFilter.ARTISTS -> uiState.artistResults.isEmpty()
            ResultFilter.ALBUMS -> uiState.albumResults.isEmpty()
            ResultFilter.COMMUNITY_PLAYLISTS, ResultFilter.FEATURED_PLAYLISTS -> uiState.playlistResults.isEmpty()
        }
        if (isEmpty) { emptyState(); return }
        when (uiState.resultFilter) {
            ResultFilter.SONGS, ResultFilter.VIDEOS -> {
                itemsIndexed(results, key = { index, song -> "song_${index}_${song.id}" }) { index, song ->
                    SearchResultItem(
                        song = song,
                        isPlaying = song.id == currentSongId,
                        onClick = { onSongClick(index) },
                        onMoreClick = { onSongMore(song) }
                    )
                }
            }
            ResultFilter.ARTISTS -> items(uiState.artistResults, key = { it.id }) { artist ->
                ArtistSearchListItem(artist = artist, onClick = { onArtistClick(artist.id) })
            }
            ResultFilter.ALBUMS -> items(uiState.albumResults, key = { it.id }) { album ->
                AlbumSearchListItem(album = album, onClick = { onAlbumClick(album) })
            }
            ResultFilter.COMMUNITY_PLAYLISTS, ResultFilter.FEATURED_PLAYLISTS -> items(uiState.playlistResults, key = { it.id }) { playlist ->
                PlaylistSearchListItem(playlist = playlist, onClick = { onPlaylistClick(playlist) })
            }
        }
        return
    }

    if (results.isEmpty() && uiState.artistResults.isEmpty() &&
        uiState.albumResults.isEmpty() && uiState.playlistResults.isEmpty()
    ) {
        emptyState()
        return
    }

    // Top result: an artist whose name is exactly what was typed, otherwise the best song.
    val query = uiState.query.trim()
    val topArtist = uiState.artistResults.firstOrNull { it.name.trim().equals(query, ignoreCase = true) }
    val topSongIndex = if (topArtist == null && results.isNotEmpty()) 0 else -1

    if (topArtist != null || topSongIndex >= 0) {
        item(span = { GridItemSpan(maxLineSpan) }, key = "top_result") {
            Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                com.suvojeet.suvmusic.ui.components.SearchSectionHeader(title = "Top result", ruleAbove = false)
                if (topArtist != null) {
                    TopResultCard(
                        title = topArtist.name,
                        subtitle = listOfNotNull("Artist", topArtist.subscribers?.takeIf { it.isNotBlank() }).joinToString(" • "),
                        imageUrl = topArtist.thumbnailUrl,
                        circleImage = true,
                        onClick = { onArtistClick(topArtist.id) },
                        onPlay = null
                    )
                } else {
                    val song = results[topSongIndex]
                    TopResultCard(
                        title = song.title,
                        subtitle = listOf(if (song.isVideo) "Video" else "Song", song.artist)
                            .filter { it.isNotBlank() }.joinToString(" • "),
                        imageUrl = song.thumbnailUrl,
                        circleImage = false,
                        isPlaying = song.id == currentSongId,
                        onClick = { onSongClick(topSongIndex) },
                        onPlay = { onSongClick(topSongIndex) }
                    )
                }
            }
        }
    }

    val songStart = if (topSongIndex == 0) 1 else 0
    val songEnd = minOf(results.size, songStart + ALL_SONG_PREVIEW)
    if (songEnd > songStart) {
        item(span = { GridItemSpan(maxLineSpan) }, key = "songs_header") {
            com.suvojeet.suvmusic.ui.components.SearchSectionHeader(
                title = if (isHq) "Songs · HQ" else "Songs",
                actionLabel = if (results.size > songEnd) "See all" else null,
                onAction = { onSeeAll(ResultFilter.SONGS) },
                ruleAbove = false,
                modifier = Modifier.padding(top = 24.dp)
            )
        }
        for (index in songStart until songEnd) {
            val song = results[index]
            item(key = "all_song_${index}_${song.id}") {
                SearchResultItem(
                    song = song,
                    isPlaying = song.id == currentSongId,
                    onClick = { onSongClick(index) },
                    onMoreClick = { onSongMore(song) }
                )
            }
        }
    }

    val otherArtists = uiState.artistResults.filter { it.id != topArtist?.id }
    if (otherArtists.isNotEmpty()) {
        carouselSection("artists", "Artists", onSeeAll = { onSeeAll(ResultFilter.ARTISTS) }) {
            items(otherArtists, key = { it.id }) { artist ->
                ArtistSearchCard(artist = artist, onClick = { onArtistClick(artist.id) })
            }
        }
    }
    if (uiState.albumResults.isNotEmpty()) {
        carouselSection("albums", "Albums", onSeeAll = { onSeeAll(ResultFilter.ALBUMS) }) {
            items(uiState.albumResults, key = { it.id }) { album ->
                AlbumSearchCard(album = album, onClick = { onAlbumClick(album) })
            }
        }
    }
    if (uiState.playlistResults.isNotEmpty()) {
        carouselSection("playlists", "Playlists", onSeeAll = { onSeeAll(ResultFilter.COMMUNITY_PLAYLISTS) }) {
            items(uiState.playlistResults, key = { it.id }) { playlist ->
                PlaylistSearchCard(playlist = playlist, onClick = { onPlaylistClick(playlist) })
            }
        }
    }
}

private fun LazyGridScope.carouselSection(
    key: String,
    title: String,
    onSeeAll: () -> Unit,
    content: LazyListScope.() -> Unit
) {
    item(span = { GridItemSpan(maxLineSpan) }, key = "carousel_$key") {
        Column(modifier = Modifier.fillMaxWidth().padding(top = 24.dp)) {
            com.suvojeet.suvmusic.ui.components.SearchSectionHeader(
                title = title,
                actionLabel = "See all",
                onAction = onSeeAll,
                ruleAbove = false
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                content = content
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TopResultCard(
    title: String,
    subtitle: String,
    imageUrl: String?,
    circleImage: Boolean,
    onClick: () -> Unit,
    onPlay: (() -> Unit)?,
    isPlaying: Boolean = false
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(88.dp)
                    .clip(if (circleImage) CircleShape else RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (onPlay != null) {
                Spacer(modifier = Modifier.width(12.dp))
                FilledIconButton(onClick = onPlay, modifier = Modifier.size(52.dp)) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Play", modifier = Modifier.size(28.dp))
                }
            }
        }
    }
}

/** Pill-style switch between the two catalogues; replaces an underlined TabRow. */
@Composable
private fun SourceToggle(
    tabs: List<SearchTab>,
    selected: SearchTab,
    onSelect: (SearchTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(4.dp)
    ) {
        tabs.forEach { tab ->
            val isSelected = tab == selected
            val container by animateColorAsState(
                if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                label = "sourceTabBg"
            )
            val content by animateColorAsState(
                if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                label = "sourceTabFg"
            )
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(container)
                    .dpadFocusable(onClick = { onSelect(tab) }, shape = CircleShape)
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (tab == SearchTab.REMOTE) Icons.Default.HighQuality else Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = content,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (tab == SearchTab.REMOTE) "HQ Audio" else "YouTube Music",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = content,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun TrendingChips(terms: List<String>, onClick: (String) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(terms, key = { it }) { term ->
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .dpadFocusable(onClick = { onClick(term) }, shape = CircleShape)
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.TrendingUp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(term, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
    }
}

/** HQ Audio had a completely blank page before typing. */
@Composable
private fun HqAudioIntroCard(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Default.GraphicEq,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(32.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column {
            Text(
                "High-quality audio",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Text(
                "Search songs, albums and artists in 320 kbps.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
            )
        }
    }
}

@Composable
private fun SearchEmptyState(query: String, error: String?, isHq: Boolean, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (error != null) Icons.Default.CloudOff else Icons.Default.SearchOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(34.dp)
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = if (error != null) "Couldn't search right now" else "No results for “$query”",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = error ?: if (isHq) "Try another spelling, or search on YouTube Music."
                            else "Check the spelling or try different words.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (error != null) {
            Spacer(modifier = Modifier.height(16.dp))
            FilledTonalButton(onClick = onRetry) {
                Text(androidx.compose.ui.res.stringResource(com.suvojeet.suvmusic.R.string.action_retry))
            }
        }
    }
}

@Composable
private fun TypedQueryRow(query: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .dpadFocusable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = "Search “$query”",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SuggestionItem(suggestion: String, typed: String, onClick: () -> Unit, onFill: () -> Unit) {
    val typedTrim = typed.trim()
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    // Like YouTube Music: what you typed stays plain, the completion is bold.
    val label = remember(suggestion, typedTrim, dim) {
        buildAnnotatedString {
            if (typedTrim.isNotEmpty() && suggestion.startsWith(typedTrim, ignoreCase = true)) {
                withStyle(SpanStyle(color = dim)) { append(suggestion.substring(0, typedTrim.length)) }
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(suggestion.substring(typedTrim.length)) }
            } else {
                append(suggestion)
            }
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth().dpadFocusable(onClick = onClick).padding(start = 20.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.Search, null, tint = dim, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        // Put the suggestion in the box to keep typing, without searching yet.
        IconButton(onClick = onFill) {
            Icon(Icons.Default.NorthWest, contentDescription = "Use “$suggestion”", tint = dim, modifier = Modifier.size(20.dp))
        }
    }
}

private fun formatSongDuration(ms: Long): String? {
    if (ms <= 0) return null
    val totalSec = ms / 1000
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

@Composable
private fun SearchResultItem(song: Song, isPlaying: Boolean, onClick: () -> Unit, onMoreClick: () -> Unit) {
    val meta = remember(song.id, song.artist, song.duration, song.isVideo) {
        listOfNotNull(
            if (song.isVideo) "Video" else null,
            song.artist.takeIf { it.isNotBlank() },
            formatSongDuration(song.duration)
        ).joinToString(" • ")
    }
    Row(
        modifier = Modifier.fillMaxWidth().dpadFocusable(onClick = onClick, shape = SquircleShape).padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(54.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
            AsyncImage(model = song.thumbnailUrl, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            if (isPlaying) {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.GraphicEq, contentDescription = "Now playing", tint = Color.White, modifier = Modifier.size(24.dp))
                }
            }
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                song.title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.SemiBold,
                color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
            if (meta.isNotEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(meta, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Box(modifier = Modifier.dpadFocusable(onClick = onMoreClick, shape = CircleShape).padding(12.dp)) {
            Icon(Icons.Default.MoreVert, "More options", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun ArtistSearchListItem(artist: Artist, onClick: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().dpadFocusable(onClick = onClick, shape = SquircleShape).padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        AsyncImage(model = artist.thumbnailUrl, contentDescription = null, modifier = Modifier.size(50.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentScale = ContentScale.Crop)
        Spacer(modifier = Modifier.width(16.dp))
        Column {
            Text(artist.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
            artist.subscribers?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
fun AlbumSearchListItem(album: Album, onClick: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().dpadFocusable(onClick = onClick, shape = SquircleShape).padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        AsyncImage(model = album.thumbnailUrl, contentDescription = null, modifier = Modifier.size(50.dp).clip(SquircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentScale = ContentScale.Crop)
        Spacer(modifier = Modifier.width(16.dp))
        Column {
            Text(album.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
            Text("Album • ${album.artist}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun PlaylistSearchListItem(playlist: Playlist, onClick: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().dpadFocusable(onClick = onClick, shape = SquircleShape).padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        AsyncImage(model = playlist.thumbnailUrl, contentDescription = null, modifier = Modifier.size(50.dp).clip(SquircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentScale = ContentScale.Crop)
        Spacer(modifier = Modifier.width(16.dp))
        Column {
            Text(playlist.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
            Text("Playlist • ${playlist.author}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ArtistSearchCard(artist: Artist, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(112.dp).dpadFocusable(onClick = onClick, shape = SquircleShape)) {
        AsyncImage(model = artist.thumbnailUrl, contentDescription = artist.name, modifier = Modifier.size(104.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentScale = ContentScale.Crop)
        Spacer(modifier = Modifier.height(8.dp))
        Text(artist.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        Text(artist.subscribers ?: "Artist", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

@Composable
private fun PlaylistSearchCard(playlist: Playlist, onClick: () -> Unit) {
    Column(modifier = Modifier.width(140.dp).dpadFocusable(onClick = onClick, shape = SquircleShape)) {
        AsyncImage(model = playlist.thumbnailUrl, contentDescription = playlist.title, modifier = Modifier.size(140.dp).clip(SquircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentScale = ContentScale.Crop)
        Spacer(modifier = Modifier.height(8.dp))
        Text(playlist.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (playlist.author.isNotBlank()) Text(playlist.author, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AlbumSearchCard(album: Album, onClick: () -> Unit) {
    Column(modifier = Modifier.width(140.dp).dpadFocusable(onClick = onClick, shape = SquircleShape)) {
        AsyncImage(model = album.thumbnailUrl, contentDescription = album.title, modifier = Modifier.size(140.dp).clip(SquircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentScale = ContentScale.Crop)
        Spacer(modifier = Modifier.height(8.dp))
        Text(album.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val subtitle = (if (album.artist.isNotBlank()) album.artist else "") + (if (album.year != null) " • ${album.year}" else "")
        if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
