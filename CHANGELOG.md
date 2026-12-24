# Changelog

## [3.0.0.0] - 2026-12-25

### Changed
- **Two New Player Styles**: Orbit, with a round cover and the seek bar around its rim, and Frost, with frosted glass. Both play videos, switch between song and video, let you swipe the cover to skip with a short mix into the next song, and show a heart when you double-tap to like.
- **YT Music Style**: The YT Music player style now looks and behaves much closer to YouTube Music.
- **Video**: Songs find their music video more reliably, fullscreen controls are full size, and video mode no longer gets stuck on loading.
- **Endless Autoplay**: When the queue runs out, similar songs keep playing, based on your YouTube Music taste or, when signed out, on what you play. Switch it in the queue.
- **Playback**: Recovers from playback errors on its own much more often, and streamed songs no longer speed up and slow down slightly.
- **Double-tap Seek**: Double-tap the left or right side of the player to skip back or forward, with an animation that shows how far.
- **Artists**: Artist pages load without signing in and combine YouTube Music and HQ Audio. Songs with several artists open a picker to choose one.
- **Song Info**: A redesigned song info page with a large cover, details from both YouTube Music and HQ Audio, credits and stats.
- **Home**: A cleaner Home with a greeting, plain mood pills and recently played songs. Long-press any album, song or playlist to remove it.
- **Search**: A modernized search screen. The YouTube Music tab no longer jumps back to HQ Audio.
- **Queue**: The queue now has the same design as Related.
- **Recap**: Recap was redesigned in a YouTube Music style, with fixed numbers.
- **History**: Synced YouTube history shows real dates.
- **Playlists**: Create playlists and add songs to them with or without a YouTube login. Playlist, album, library and import screens were polished, and importing no longer crashes.
- **Set as Ringtone**: A more reliable ringtone flow with a new trimmer, and Create your own mix works again.
- **Start Radio**: Start radio from any song is faster and more reliable.
- **Equalizer and Volume**: A new equalizer screen and an improved in-app volume panel.
- **Lyrics**: The lyrics screen now matches the rest of the app.
- **New Look**: A refined SuvMusic logo, a new first-time welcome screen and a credits tree that names everyone the app builds on.
- **Likes**: Liked songs stay in sync on your phone, and likes count more in suggestions when you are signed out.
- **Support**: A new support sheet if you want to help keep SuvMusic going.
- **Listen Together**: Hidden for now while its server is rebuilt.
- **Under the Hood**: Built on the latest Android media libraries and Android 17 tools, with many small fixes.

## [2.7.0.0] - 2026-12-03

### Changed
- **Recap**: Every year on 3 December you get your year in music as a story: top songs, artists, genres and the hours you listen most. Your songs play as you go, and you can save it as a video or share a card.
- **Listening Stats**: Rebuilt from scratch. Pick 7 days, 30 days, this year or all time and see how it compares with the period before, plus streaks, skip rate, your busiest day and a 24-hour listening clock. Artwork is now sharp.
- **Exact Play Counts**: Every play is now saved on its own, so stats and Recap count each period exactly. Older plays are estimated from your history.
- **Replay Mix**: A new playlist in Library with the songs you played most this week, then this month.
- **History**: Every play from the last 90 days, grouped into Today, Yesterday, This week and by month, with play counts. Select songs to remove them from history.
- **Import From Another App**: Bring your likes, playlists and play history from your old music app's backup, from Misc settings.
- **Lyrics**: Stray HTML like <br> no longer shows up, the lyrics scroll in one smooth glide like YouTube Music, and you can turn on romanized lyrics to read Hindi, Bangla, Korean and other scripts in English letters.
- **AutoMix**: Songs now overlap at the end instead of fading out and back in. On by default.
- **Shuffle**: Fixed songs skipping one after another in shuffle. If songs ever keep ending on their own, playback now pauses instead of racing through the queue.
- **Video**: The inline video is bigger with less empty space, the ambient glow no longer flickers, and the video keeps its full size when you come back to the player.
- **Sleep Timer**: Every timer now fades out over its last 30 seconds, and the volume is back to normal the next time you play.
- **Storage**: A clearer Storage screen: what uses space, how much is free on your phone, one tap to free up cache, and leftover update files are cleaned too.
- **Glass Navigation**: A floating liquid glass bar and matching mini player, on by default on Android 13 and newer. You can switch back in Customize.
- **Recently Played**: Your last songs show under the mood chips on Home, and quick picks follow what you just played.
- **Home Data Saver**: On mobile data, Home can load only the main feed and quick picks. Off by default, in Playback settings.
- **HQ Downloads**: Downloads use the same strict matching as playback, and there is a switch to download in HQ audio.
- **About and How It Works**: Both pages were rewritten: the story of SuvMusic so far, and what happens when you press play.
- **Settings**: Removed Last.fm Send Likes, which never did anything. The double-tap seek setting now changes how far a double tap skips.
- **Fixes**: HQ audio no longer replays a wrong match from cache, big download lists no longer stall, and links and notifications open the right screen when the app is already open.

## [2.6.9.0] - 2026-11-04

### Changed
- **Calls with Bluetooth**: Music pauses when a call starts and resumes if it ended within 2 minutes. Longer calls leave it paused.
- **Headphones Disconnected**: Music now pauses when you unplug wired earphones or disconnect Bluetooth earbuds.
- **Voice Search**: New built-in voice search that shows your words as you speak.
- **HQ Audio Search**: HQ search opens on Songs and loads faster. The All tab shows the top 20 songs first.
- **Search Results**: All search results now appear section by section instead of waiting for everything.
- **Long-press Menu**: Hold a song cover on the home screen to add it to a playlist or queue, see song info, go to its album or artist, or share it.
- **Queue Chips**: Familiar, Popular, Discover and Deep cuts now change your upcoming songs.
- **Cookie Login**: You can sign in to YouTube Music by pasting your cookies.
- **YouTube Music Sync**: Choose which playlists sync, or turn on YouTube Music to app only so nothing is sent back. Pull down on the sync screen to refresh it.
- **Playlist Fixes**: Synced playlists no longer include suggested songs, Unknown Playlist names are repaired, and playlists are tagged Synced or Local.
- **Listen Together**: Tighter sync between devices, and the host can hand the room to someone else.
- **Home Screen**: Album art no longer overlaps, tapping a card no longer flashes a box, mood chips show when they are loading, and scrolling is smoother on high refresh screens.
- **Logged-out Suggestions**: Better picks without an account, based on your plays, artists, languages and country.
- **Sound Tuner**: The AI Equalizer is now called Sound Tuner, with plainer wording across the app.
- **Player and Queue**: Added an auto black or light player background, the queue follows the player's theme, and dragging songs in the queue and playlists is steadier.
- **Playlist Import**: Public YouTube playlists import without login, and M3U imports are more reliable.

## [2.6.8.0] - 2026-10-04

### Changed
- **Smoother Player**: The player screen no longer redraws itself on every position update, and the seek bar wave and album art pulse animate without recomposing, so playback stays smooth on low-end phones.
- **Faster Startup**: Startup code is now precompiled on install, and the update check waits until the first screen has loaded.
- **Video Audio Fix**: Video mode no longer goes silent after skipping to the next song.
- **4K Video**: Added 1440p and 4K video quality; 60fps streams are now picked correctly.
- **Video Track Switch**: When the song changes in video mode, the next video's thumbnail and a spinner show until it starts, like YouTube.
- **Half-Playing Songs**: Fixed songs and downloads that played halfway and then turned to noise when YouTube served a different audio format.
- **YouTube Playlist Import**: Importing YouTube and YT Music playlist links works again, including long playlists.
- **Swipe to Expand**: The mini player opens the full player with a shorter swipe or a quick flick.
- **Android Auto**: Previous/next stay in place on car screens and steering wheel controls, with extra actions moved to the overflow menu.
- **App Updates**: Update downloads are more reliable: no duplicate downloads, cancel button, checksum and package verification, a clear Install button and readable error messages.
- **Album Art Pulse**: Pulse Intensity (100–150%) now produces a much stronger breathing glow.
- **Classic Seek Bar**: Restyled with a Material 3 Expressive pill thumb, track gap and end dot.
- **Lyrics Settings**: Redesigned lyrics settings sheet with accent colours, units, 0.1s sync steps and a Reset button.
- **Share Insights**: Listening stats can now be shared as an image.
- **Wrapped**: Duplicate tracks are merged and featured artists are grouped under the main artist.
- **Listen Together**: Paste the whole invite message to join; the room code is picked out automatically.

## [2.6.7.0] - 2026-09-25

### Changed
- **HQ Audio Server**: HQ Audio now always uses the main hqaudio server; the Asia edge and its routing/circuit breaker were removed.
- **Queue Reordering**: Dragging a song across the currently playing track no longer duplicates it; the playing index is kept in sync and rows stay within their section.
- **Queue Swipe-to-Delete**: Swiped rows no longer get stuck as blank red delete tiles.
- **Classic Player Layout**: Song title and artist are centred on their own row above the seek bar, with like/dislike, source and more actions in a row below.
- **YT Music Player**: The audio/video switch is now centred in the top bar, and the '(New)' tag was removed from the player style name.
- **Codec Info**: New Playback > Audio > Show Codec toggle displays the playing codec and bitrate (e.g. Opus · 160 kbps) on both player styles.
- **Adaptive Player Colours**: With the Ambient background, text and icons switch to white over dark artwork (and dark over bright artwork) based on the real backdrop brightness.
- **Album Art Pulse**: The pulse now uses the song's artwork colour, darkens on light backgrounds, and has a new Pulse Radius slider.
- **Settings Cleanup**: Player Style moved to Customization; Background Blur and Pulse Intensity only show when the Ambient background is selected.
- **Song Menu**: The song actions sheet uses a plain surface instead of the blurred ambient artwork.
- **Light Theme**: Light mode uses clean near-white surfaces with a matching accent instead of mismatched beige/lavender tones and muddy accents.
- **Listening Stats**: Weekly activity and time-of-day now use real listening time; added total plays, day streak, this-week vs last-week and peak listening hour.

## [2.6.6.0] - 2026-08-26

### Fixed
- **Shuffle Next Playback**: Fixed the Next action when shuffle is enabled so resolved shuffled tracks reliably start playing, improved placeholder detection, and removed stale audio/video preload cache-key state.
- **Source Switching Stability**: Prevented HQ Audio → YouTube playback failures from cascading into repeated automatic queue skips; the current song now remains selected with retry/source-switch feedback.
- **Playlist Persistence**: Preserved local and imported playlists across logout, retained cached remote playlist metadata, and refreshed the authenticated YouTube library automatically after login.
- **Backup & Restore**: Enabled supported Android Auto Backup and device-transfer recovery for local playlist data while excluding secure session and cookie stores.
- **Playlist Management**: Preserved duplicate CSV/import entries, improved strict song matching, added playlist search, and added local playlist cover editing.
- **Player & Queue Reliability**: Improved queue deletion, clear-queue behavior, radio transitions, player customization controls, and crash-report handling.

## [2.6.4.0] - 2026-08-19

### Added
- **Truth-Based Audio Source Toggle**: Replaced the previous single switch chip with a reactive two-state YouTube ⇄ HQ Audio toggle (in player controls and bottom capsule) showing real-time streaming CDN state with animated transition, smooth audio handover preserving playback position, and distinct cache keys per rendition.
- **Corroborated HQ Song Matching**: Upgraded HQ search matching engine (`HqSongMatcher`) with strict multi-factor corroboration across artists, composers, lyricists, labels, and album/film titles. Features transliteration-tolerant token matching, tag consistency checks, and comprehensive unit tests.
- **HQ Source Diagnostics Recorder**: Added temporary session-based diagnostics tool under Playback Settings with instant export to Android share sheet for troubleshooting hybrid playback decisions.

### Fixed & Improved
- **Regex Compatibility on Android**: Fixed ICU regex pattern syntax error on closing braces (`}`) that caused false rate-limit fallbacks on real Android devices.
- **API Fallback Rate-Limit Isolation**: Prevented fallback host 429 rate-limiting from falsely masking primary HQ server health, added 5-minute fallback cooldown, and isolated legacy/home feed backoff gates from HQ playback streams.
- **Snackbar Spam Prevention**: Debounced 'HQ source busy' snackbar notifications to once per 30 seconds and eliminated doomed queued API requests during active backoff windows.
- **CI/CD Workflow Optimization**: Refactored and improved GitHub Actions build workflow formatting and step execution.

## [2.6.3.0] - 2026-08-13

### Added
- **Artwork Size & Layout Polish**: Centered album artwork across all presets with new Extra Large (92%) and Full Width (100%) sizes (Full Width is now default). Left-aligned Now Playing layout with continuous margin.
- **Player Background Styles**: Added customizable player background styles (Ambient blurred artwork, solid Black, or Light) under Customization settings.
- **Per-Song Source Switching**: Quick toggle beside like/dislike buttons to switch audio source between YouTube and HQ Audio per song, keeping current playback position.
- **Download Status & Error Tracking**: Track failed downloads with clear failure reasons, one-tap retries from player snackbar and Downloads screen, offline fast-fail, and per-song notification tracking.
- **About Screen "The Story"**: Added "The Story" section detailing the project origin and development journey, and fixed section card layout stacking.

## [2.6.2.0] - 2026-07-25

### Added
- **HQ Audio Dynamic Routing & Circuit Breaker**: Introduced daily timezone-based HQ Audio API URL provider and per-request route interceptor with automated circuit breaker for regional edge failover.
- **Glassmorphism Sheet Styling**: Redesigned player sheets (Song Actions, Song Info, Sleep Timer, Output Device, Related Songs) using frosted artwork blur backdrop (`ArtworkBlurBackdrop`, `ArtGlassSheet`).

### Improved
- **YouTube Architecture**: Modularized `YouTubeRepository` into focused domain services (`YouTubePlaylistService`, `YouTubeBrowseService`, `YouTubeCatalogService`, `YouTubeLibraryActionService`, `YouTubeLyricsService`, `YouTubeAccountService`) and centralized model parsing into `YouTubeContentParser`.
- **Library Concurrent Loading**: Isolated remote fetches for library sections into concurrent tasks so single-section failures no longer blank the entire library.
- **Dependency Updates**: Upgraded NewPipeExtractor to v0.26.4 for improved YouTube playlist continuation handling.

### Fixed
- **YouTube Playlist Mutations**: Resolved silent playlist edit failures by verifying InnerTube status response bodies.
- **Editable Playlist Filtering**: Fixed `getUserEditablePlaylists` to use exclusion-based filtering so localized or track-count bylines don't prevent add-to-playlist display.
- **Playlist Creation**: Fixed `createPlaylist` to correctly append visitor data and auth signatures.
- **Library Leaks & Refresh**: Fixed collector leaks on filter selection, prevented double-fetching on refresh, and fixed playlist re-derivation in visible lists.

## [2.6.1.0] - 2026-07-23

### Added
- **Stability and Error Recovery**: Crash-loop safe mode, stuck-playback watchdog, lyrics circuit breaker, offline cache for artist/album/playlist search, and album error retry.
- **Listen Together Enhancements**: Song suggestions, leave-button fix, disband/kick feedback, live server stats over WebSocket, exact-sync toggle.
- **Jam Mode**: Guest participation, queue routing, control unblock, and attribution UI.
- **User Experience**: Settings search, taste onboarding, Hindi & Bengali translations, accessibility labels.
- **Player & Library Ergonomics**: Mini player swipe-to-skip, queue swipe-to-remove, library sort/search, sleep timer & speed chips, search mood row, and stream fallback for missing downloads.
- **Support**: Integrate feedback API with email and Telegram fallback support on failure.

### Improved
- **Code Refactoring**: Shared settings cards, switch rows, icon boxes, section titles, thin dividers, playback duration, auto-mix, and stream-selection helpers across the app. Collapsed YouTube request boilerplate.
- **Listen Together Integrity**: Enforced permissions at the transport layer to prevent guest bypass.

### Fixed
- **HQ Audio**: Fixed null-safety, dead failover, inert backoff, leaks, and races.
- **Search**: Resolved blank search results for playlists and artists, removed albums from `searchAll`, and added `@SerializedName` to `PlaylistSearchItem` to fix empty playlist results.
- **Queue**: Swipe-to-delete affordance now reads correctly in both themes.

## [2.5.9.0] - 2026-07-06

### Added
- **Spotify-style 'Start browsing' category grid**: Added a category grid to the search screen to mirror Spotify's browse experience.
- **Library grid scrollbar**: Added a fading overlay scrollbar to the library grid.

### Changed
- **Translucent bottom navigation**: Made the bottom navigation bar Spotify-style translucent and darkened its top edge for better contrast.
- **Search screen cleanups**: Removed the redundant "Local Library" tab from the search screen.

### Improved
- **Lifecycle-aware Home screen**: Made the Home screen flow collection lifecycle-aware to optimize resource usage.
- **Robust Android Auto integration**: Paginated Android Auto browse/search results to prevent Binder transaction limit overflow.

### Fixed
- **Spotify playlist import limit**: Fixed Spotify playlist import capping at 100 tracks when using TOTP-based token authentication.
- **Tablet player layout**: Fixed player layout on tablet portrait orientation to ensure it does not use the landscape layout.

## [2.5.8.0] - 2026-07-01

### Added
- **Onboarding and What's New screens**: Redesigned the onboarding experience and added a "What's New" screen to showcase new updates.

### Improved
- **Jank-free UI performance**: Significantly optimized playback, the player screen, and scrolling to eliminate UI lag/jank.
- **M3 Expressive seekbar**: Set the Material 3 Expressive seekbar as the default, along with a professional UI pass.
- **Robust remote track matching**: Made the remote song matching algorithm more robust to reduce incorrect match results.

## [2.5.7.0] - 2026-06-27

### Changed
- **HQ Audio is now the default source**: New installs and users without a saved preference now stream 320 kbps HQ Audio (VPS-hosted) out of the box. Both Wi-Fi and mobile audio-quality defaults raised to HIGH (320 kbps). YouTube Music remains fully switchable in Playback settings. Existing users see a one-time HQ Audio announcement on update.
- **Unified liquid-glass player look**: The transparent frosted-glass backdrop (blurred album art behind a soft scrim) now applies to all player styles, including Classic. The standalone Liquid Glass (iOS) player/mini-player style was removed and existing users migrated to YT Music.

### Added
- **Cross-search YouTube Music in HQ mode**: The YouTube Music tab is always available in Search even when HQ Audio is the active source. Playback tries HQ first and falls back to YouTube with an on-screen notice.

### Improved
- **Smoother mini-player ↔ player transition**: Deferred the expand/collapse `Animatable` reads in `ExpandablePlayerSheet` to the layout/draw phase so the whole sheet (and the full `PlayerScreen`) no longer recomposes on every animation frame — eliminating per-frame recomposition jank during the transition.
- **Queue selection cleanup**: Removed the redundant "Add to Queue" action from the queue's long-press selection bar.

### Fixed
- Albums and playlists no longer show 0 songs under the HQ Audio source.
- Removed the NYX / Listen Together card from the Credits screen.
- General bug fixes and performance improvements.

## [2.5.4.0] - 2026-06-10

### Fixed
- Critical bug fixes and performance improvements.

## [2.5.3.0] - 2026-06-03

### Fixed
- General bug fixes and performance improvements.

## [2.5.2.0] - 2026-05-30

### Improved
- **High-Quality Audio Sources**: Enhanced HQ audio source selection and streaming stability.
- **Performance Optimization**: Significant reduction in UI recompositions and general performance tuning.

## [2.5.1.0] - 2026-05-28

### Fixed
- General bug fixes and performance improvements.

## [2.5.0.0] - 2026-05-17

### Fixed
- General bug fixes and performance improvements.

## [2.4.1.0] - 2026-05-09

### Added
- **Spotify-Style Volume Normalization**: New `LoudnessAnalyzer` measures the running RMS of each song from the native engine, persists the per-track value, and applies a per-track gain offset on playback so back-to-back tracks land at the same perceived loudness instead of jumping.
- **Spatial Intensity Slider**: New independent control for the spatial sweep + crossfeed strength, so users on speakers or wired headphones (where head-tracking doesn't apply) finally have a knob.
- **Announce Songs Volume Controls**: Three new settings — TTS volume %, music duck volume %, and a Bluetooth-only switch — plus sliders in Settings.
- **Music Languages Dialog**: Wired up the previously orphaned `LanguageSelectionDialog`; expanded the supported language list to 23 with proper YouTube hl-code mapping.

### Improved
- **Volume Boost**: Capped the slider's max contribution at +12 dB (was +15) and clamped combined limiter makeup gain to [-8, +14] dB. Softer limiter params (threshold -0.3 dB, ratio 12, attack 1ms, release 80ms) so the limiter colours the signal less while still preventing clipping.
- **Music Haptics**: Driven by the native engine's real-time RMS instead of a synthetic 500ms sawtooth — beats now line up with the music. Adaptive threshold (max of absolute floor and 60% of running peak) so haptics fire on quiet tracks without spamming on loud ones. Toggle / mode / intensity now apply live without an app restart.
- **Swipe-Down-To-Dismiss**: Lower threshold (-5% of drag range, was -10%), 1:1 finger tracking with fade as you pull down, and the player animates offscreen before stopping playback so the dismiss reads as motion. Toggle now takes effect live.
- **Queue Reorder**: Threshold bumped 56dp → 64dp so the row that snaps under the finger lines up cleanly after each swap. `if`-step replaced with a `while` loop tracking the working index locally, so fast flicks walk through multiple rows instead of stalling on a stale captured index. Same fast-flick fix applied to the Playlist screen.
- **Robust Announce Songs**: Rewrote `TTSManager` around `UtteranceProgressListener` with media `AudioAttributes` and per-utterance audio focus so announcements actually route through Bluetooth/BLE headsets. Player volume reliably restores in onDone/onError; try/finally fallback ensures the player isn't stranded ducked if cancellation happens.
- **Bluetooth Autoplay**: Debounce duplicate connect events between `AudioDeviceCallback` and `ACL_CONNECTED`, then verify `play()` actually started — some BT stacks miss the first call while the route is still settling, so we retry up to three times with backoff.
- **High-Resolution Artwork on Home**: Threaded covers, song rows, and playlist headers through `ImageUtils.getHighResThumbnailUrl` with explicit Coil request sizes; previously several `AsyncImage` calls passed raw w120/w160 URLs that pixellated on mid/large surfaces.
- **Instant Settings Account Header**: Mirrored userName + avatar into encrypted prefs for synchronous read on entry; renders immediately instead of flashing blank while DataStore reads complete.

### Fixed
- **Audio Offload Toggle**: Now actually honoured. Previously the service auto-enabled offload regardless of the user's preference whenever no software effect was active.
- **AI Equalizer — OpenAI Client**: Was building a `JSONObject` and discarding it before sending a hand-templated string. Replaced with proper `JSONObject`/`JSONArray` construction.
- **AI Equalizer — Restored State**: Saved AI state was set on `_lastResult` but never pushed to the audio engine on app restart. Now applies on init and snapshots the pre-AI engine state so A/B Compare works after restart.
- **AI Equalizer — checkAndAutoApplyAIForSong**: Was taking the "before AI" snapshot AFTER `applySettings`, so Original and AI were identical. Snapshot is now captured first.
- **AI Equalizer — Auto Mode**: Was hardcoded to ChatProxy with empty key, ignoring the user's configured provider/model. Now resolves provider+key+model from settings with a graceful fallback to ChatProxy when no key is configured.
- **AI Equalizer — JSON Extraction**: Added an `extractJsonObject()` helper that strips ```` ```json ```` fences across all four AI clients so providers that ignore "no markdown" instructions still parse cleanly.

## [2.2.1.0] - 2026-04-05

### Added
- **Real-time Download Progress**: Experience a more native feel with live percentage and MB tracking during in-app updates.
- **Local Audio Duration Filter**: New setting to filter out short audio clips from your local library for a cleaner browsing experience.
- **Advanced Lyrics Customization**: Added blur intensity control and appearance settings for a personalized lyrics view.
- **Sticky Lyrics Header**: Redesigned lyrics screen with a sticky top layout for persistent access to playback controls.

### Improved
- **Premium Updater UI**: Completely redesigned the System Update screen using expressive gradients, Squircle shapes, and Material 3 Expressive components.
- **Performance Overhaul**: Reduced redundant UI recompositions by ~70% and offloaded LibraryRepository operations to background threads for instantaneous feedback.
- **UI Modernization**: Replaced legacy Toast notifications with modern, theme-aware Snackbars across 17+ core files.
- **Lyrics Animations**: Implemented Apple Music-style smooth animations for lyrics transitions.

### Fixed
- **Playlist Stability**: Resolved infinite loading loops in PlaylistScreen and improved playlist ownership detection.
- **Media Notifications**: Fixed notification thumbnails not showing due to corrupted URL resolution in `getHighResThumbnail`.
- **System Theme Support**: Switched to MaterialComponents base theme to resolve Snackbar inflation crashes.
- **Multimedia Reliability**: Optimized YouTube stream resolution recovery and fixed artwork fallbacks in the queue.

## [2.1.4.0] - 2026-03-29 (Hotfix)

### Fixed
- **Shuffle Integrity**: Resolved a critical issue where shuffle mode would cause rapid song skipping or "Source Errors."
- **Audio Output Switching**: Fixed playback failing to resume or becoming silent when switching between Bluetooth and speakers.
- **UI Transitions**: Eliminated artwork style flicker when expanding the Mini Player.

### Added
- **Visual Error Feedback**: Introduced a modern, expressive error overlay on the Player screen with "Copy Error" and "Retry" actions for easier troubleshooting.

### Improved
- **Intelligent Recovery**: Implemented exponential backoff for network retries and automatic search fallback for expired YouTube streams (403/410 errors).
- **Battery & Efficiency**: Optimized battery life with Dynamic Audio Offload and reduced memory usage for Android Auto thumbnails.
- **Safe Volume**: Added "Safe Volume Ducking" to prevent sudden loud volume when connecting Bluetooth devices.
- **Backup Efficiency**: Optimized cloud backup rules to exclude large cache files, ensuring faster and more reliable device transfers.

## [2.1.3.0] - 2026-03-25

### Added
- **Comprehensive Backup & Restore**: Securely back up your entire SuvMusic experience, including library cache and encrypted YouTube settings, using the new high-performance `.suv` format.
- **Lyrics Screen Overhaul**: Experience a completely redesigned, more immersive lyrics screen built with modern Material 3 Expressive components.
- **Home Screen Personalization**: Take control of your home feed with new layout customization options and a refined 4-row Quick Picks layout.
- **Enhanced Playlist Management**: Expanded playlist support with native `.suv` and standard `.m3u` export options, plus a new 'Queue to Playlist' action.
- **Visual Refinements**: Introduced the M3E wavy seekbar as the new default with smoother, more expressive animations and enabled rotating vinyl artwork by default.
- **Customization & Links**: New blur customization for iOS-style navigation bars and added official SuvMusic website and Privacy Policy links for quick access.

### Changed
- **Audio Stability**: Optimized audio output detection and fixed 'Auto-resume after calls' to ensure seamless playback transitions.
- **Under-the-Hood Fixes**: Resolved various UI state restoration issues, improved dynamic theme transitions, and filtered virtual devices for better audio switching.

## [2.1.2.0] - 2026-03-21

### Added
- **Modernized Credits**: Completely redesigned the Credits screen with expressive styling, TopAppBar scroll behavior, and unified developer profile visuals matching the About screen.
- **Universal Playlist Import**: Added direct native support for importing YouTube Music sources and universal support for `.m3u` playlist files.
- **MediaButtonReceiver**: Integrated support for better media hardware key control handling and peripheral stability.
- **Playlist Renaming**: Added the ability to rename local playlists directly from the app.

### Changed
- **Expressive UI Overhaul**: Redesigned Playlist and Import screens with Material 3 Expressive UI, including enhanced headers and sort menus.
- **UI Consistency**: Expanded the use of the 28.dp Squircle shape across all remaining components for complete brand uniformity.
- **TopAppBar Behavior**: Enabled dynamic scroll behavior for TopAppBars on all major screens, including the Credits screen.
- **Fab Menu Polish**: Renamed 'Import from Spotify' to 'Import Playlist' in the FAB menu to reflect universal import support.

### Fixed
- **Database Stability**: Incremented database version to 9 to resolve critical Room migration and data integrity crashes.
- **Playlist Management**: Resolved an issue where imported playlists would occasionally be duplicated or uneditable.
- **Player Layout**: Stabilized player layout during loading by using fixed-height seekbar containers to prevent UI jank.
- **Library Sorting**: Fixed an issue where the 'Date Added' sorting was not correctly applied in some library views.
- **Radio Logic**: Corrected an edge-case bug where the Radio queue logic would fail to trigger under specific conditions.
- **Auto-Skip Stability**: Eliminated auto-skip chains caused by parse errors during stream resolution.
- **Resolution Performance**: Optimized playback latency and fixed resolution race conditions during rapid track skipping.

## [2.1.1.0] - 2026-03-17

### Added
- **Instant Playback**: Reduced playback startup latency to 500ms for near-instant response.
- **Wavy Seekbar**: Introduced the Material 3 Expressive wavy seekbar style for a more dynamic playback experience.
- **Bouncy Animations**: YouTube-style scale and bounce animations for Like and Dislike buttons.
- **Adaptive UI**: Redesigned Credits and Song Info screens that adapt their background color to the current track's artwork.
- **Offline Enhancements**: Added folder browsing support and integrated local albums/artists into the search experience.
- **Embedded Lyrics**: Support for extracting and displaying lyrics directly from local audio files.
- **Track Sorting**: New sorting options (A-Z, Artist, Date) and mass reordering for playlists.
- **Playback Options**: Added 'Auto-resume after calls' setting and improved audio focus handling.

### Changed
- **Modern Infrastructure**: Fully migrated to Navigation 2.9.0 (Type-safe routes) and Coil 3 for improved performance and reliability.
- **Intelligent UI**: The 'Add to Queue' option is now context-aware and hidden for the currently playing song.
- **Marquee Effects**: Added smooth marquee scrolling for long song and artist titles in the player.
- **Optimized Caching**: Implemented a 24-hour auto-clear policy for temporary playlist data to optimize storage.
- **Performance Optimization**: Offloaded playback state saving to background threads and optimized service lookups.
- **Resource Management**: Optimized position updates to reduce main-thread CPU usage during playback.

### Fixed
- **Skip Stability**: Resolved orphaned resolution coroutines and auto-skip chains to ensure reliable track skipping.
- **Double Resolution**: Fixed race conditions between service and client when resolving placeholder URIs.
- **Audio Polish**: Resolved volume micro-toggle clicks and improved TTS ducking/restoration logic.
- **Android Auto Overhaul**: Comprehensive fixes for car-screen controls, skip buttons, auto-advance, and menu loading.
- **Sleep Timer Fix**: Resolved a critical issue where 'End of Song' timer wouldn't trigger when tracks were preloaded.
- **Stream Stability**: Improved fallback and recovery logic for high-latency or unstable network connections.
- **UI Refinements**: Fixed numerous small bugs in selection modes, loading indicators, and layout overflows.

### Performance
- **SDK 36**: Updated target SDK to 36 and optimized JNI-based recommendation scoring.

## [2.1.0.0] - 2026-03-14

### Added
- **Material 3 Expressive Redesign**: Massive UI overhaul across the entire app with unified expressive components.
- **Expressive Shapes**: Switched to modern `Squircle` shapes (28.dp) for all artwork, thumbnails, and action buttons.
- **Redesigned Core Screens**: Completely refreshed Settings, Album, Playlist, Artist, and Search screens for a more premium look and feel.
- **Enhanced Updater**: New M3E-styled Updater screen and dialog with custom pulse loading indicators.
- **Listen Together 3.0**: Redesigned sync screen with better visual feedback and expressive controls.

### Changed
- **Unified Icons**: Standardized setting items with icons enclosed in expressive squircle boxes.
- **Improved Hierarchy**: Standardized section titles and spacing across all configuration interfaces.

### Fixed
- **Robust Backup Restore**: Resolved critical Swift Backup restoration crashes by robustly handling encrypted preference corruption after OS re-installs.
- **Login Optimization**: Automatically enables 'Sync with YouTube History' for logged-in users to ensure a seamless experience from the first run.

### Performance
- **TV & D-pad Optimization**: Integrated `dpadFocusable` across all major UI elements for buttery-smooth remote navigation.

## [2.0.2.0] - 2026-03-10

### Added
- **High-Quality Thumbnails**: Enforced 544px high-resolution artwork across all UI components for a more premium visual experience.
- **YouTube Music Style Mini Player**: Refined the YT Music mini player with a top-aligned progress bar and classic control layout.

### Changed
- **Memory Optimization**: Optimized ImageLoader configuration with 30% heap usage and hardware acceleration to resolve decoding jank.
- **Resource Management**: Replaced all manual ImageLoader instances with singleton context.imageLoader to prevent potential memory leaks.
- **Mini Player Refinement**: Removed artist name click action to prevent accidental navigation while controlling playback.
- **Recommendations**: Significantly improved the recommendation engine for better track discovery.
- **Enhanced Media Controls**: Improved notification sync for shuffle and repeat states with better visual feedback.

### Fixed
- **Stability**: Fixed mini player swipe-down dismissal logic and optimized transitions.

## [2.0.1.0] - 2026-03-10

### Added
- **Modernized Update Mechanism**: Migrated to a standalone `:updater` module with structured JSON changelog support and a dedicated rich-UI Updater screen.

### Changed
- **Stability Fixes**: Minor UI refinements and code optimization.

## [2.0.0.0] - 2026-03-08

### Added
- **Spotify Pro Import**: Enhanced Spotify integration supporting albums, artists, and individual tracks with real-time fetching progress.
- **Next-Gen Personalization**: High-performance Recommendation Engine with JNI-based native scoring and deep YouTube Music integration.
- **Persistent Logging & Diagnostics**: Integrated a robust file-based logging system with 'Share App Logs' feature.
- **Cinematic Player Transitions**: Completely refactored Video Mode using AnimatedContent for seamless transitions.
- **Infinite Play (Radio Mode)**: New toggle in the Queue screen that automatically extends sessions with similar songs.
- **Listen Together 2.0**: Redesigned with Material 3 Expressive UI and ultra-low latency Protobuf-based transport.
- **Ringtone Engine**: Fully restored 'Set as Ringtone' feature with integrated audio trimmer.

### Changed
- **Performance Optimization**: Implemented explicit keys in all major lists to reduce UI re-composition.
- **App Health**: Optimized ACRA integration for Android 15/16 with more detailed system context.
- **Interactive Queue**: Added full context menus to every item in the queue for better management.
- **Adaptive Recommendations**: 'Made for You' banners now have a 7-day persistence logic.

## [1.3.1.2] - 2026-03-01

### Added
- **Crash Reporting**: Integrated ACRA for robust crash reporting and log sharing via Telegram or direct download.
- **Custom Download Location**: Users can now specify a custom storage path for downloads in Settings.
- **Liquid Glass Navigation**: New iOS-inspired liquid glass bottom navigation bar (toggleable in Settings).
- **Android TV Support**: Added initial feature declarations for better compatibility with Android TV devices.

### Changed
- **UI Refinements**: Set default navigation bar opacity to 90% for a sleeker look.
- **Dynamic TopBar**: The TopBar now hides on scroll in Album and Playlist screens to prevent status bar overlap.
- **Branding**: Restored the classic app logo and related branding elements.

### Fixed
- **Splash Screen**: Resolved splash background morphing on Xiaomi devices and corrected adaptive icon rendering.
- **Full-Screen Playback**: Fixed view height calculations to ensure a true full-screen player experience on Android 12+.
- **Stability**: Fixed conflicting declarations in SessionManager and resolved various compilation errors in services.
- **ACRA Configuration**: Corrected notification DSL property names for ACRA 5.13 compatibility.

### Performance
- **Startup Optimization**: Eliminated a 3-second startup hang in MainActivity and optimized splash screen transitions.
- **APK Size**: Reduced APK footprint and installation time using `abiFilters` and `resourceConfigs`.
- **Resource Efficiency**: Optimized app logo size to eliminate lag during installation.

## [1.0.4] - 2026-01-25

### Added
- **Music Haptics**: Beat-synchronized vibration engine for an immersive listening experience.
- **Word-by-Word Lyrics**: Precise, time-synced lyrics with active word highlighting and provider switcher.
- **Floating Player**: Draggable system-wide overlay (formerly Dynamic Island) for global playback control.
- **Pitch & Speed Control**: Real-time DSP for playback speed (up to 5x) and pitch adjustment.
- **Shared Element Transitions**: Cinematic animations when navigating between Mini Player and full Player screen.
- **Batch Downloads**: Queue multiple albums/playlists for background processing with notification support.
- **Instant Downloads**: Save buffered tracks instantly to local storage.
- **YouTube Integration**: Explore and Community sections from YouTube Music directly on the Home screen.
- **Glance Widgets**: Modern homescreen widgets with real-time state updates.
- **Support Screen**: Integrated options for "Buy Me a Coffee", GitHub starring, and community links.

### Changed
- **UI Redesign**: Complete Material 3 overhaul for Library, Settings, and Storage screens.
- **Pure Black Mode**: True OLED black background for Home screen and Player in dark mode.
- **Kotlin 2.3**: Upgraded to latest Kotlin compiler and Gradle 8.14.
- **Hilt 2.58**: Updated DI framework for Kotlin 2.3 compatibility.
- **Media3 1.9.0**: Upgraded media session and playback engine.
- **Marquee Text**: Added scrolling effect for long titles in Mini Player and widgets.

### Fixed
- Resolved session management race conditions and improved async data handling.
- Fixed memory leaks in MusicPlayer and receiver leaks in services.
- Corrected download reliability and persistent "Downloaded" indicators.
- Improved volume normalization parameters to eliminate stuttering.
- Fixed critical crashes related to image loading and vector drawable rendering.

## [1.0.3] - Previous Release

### New Features

### Dual Music Source & High-Fidelity Audio
- **Remote Audio Integration**: Added full support for Remote Audio as a music source, enabling 320kbps MP3 streaming capabilities.
- **Source Selection**: Implemented a new "Default Music Source" selection during onboarding (Welcome Screen) and in Settings, allowing users to prioritize between YouTube Music and Remote Audio.
- **Dynamic Content**: Search tabs and Home content now dynamically adapt based on the selected primary music source (e.g., Remote Audio tabs appear first if selected).
- **Audio Quality Indicators**: Added explicit quality badges in the player (e.g., "320kbps") and dynamic labels in Settings to reflect the active source's bitrate capabilities.
- **Smart Sharing**: Enhanced the sharing functionality to generate native Remote Audio links when sharing songs sourced from Remote Audio.

### OTA & Updates
- **In-App Updates (OTA)**: Integrated support for Over-The-Air updates, featuring a new scrollable update dialog to view release notes comfortably within the app.

### Artist & Credits Experience
- **Artist Screen Redesign**: Completely overhauled the Artist Screen with an Apple Music-inspired UI, featuring high-resolution imagery and improved navigation.
- **Enhanced Song Credits**: Redesigned the "View Credits" sheet to display detailed artist information, including profile photos sourced from YouTube Music/Remote Audio.

### Ringtone Management
- **Set as Ringtone**: Added native support to set the currently playing song as the device ringtone directly from the player menu.
- **Permission Handling**: Implemented robust system permission handling for modifying system settings (ringtones).

## Enhancements

### User Interface & Experience
- **Landscape Support**: Added full landscape mode support for the Player Screen, ensuring a seamless experience on tablets and rotated devices.
- **Adaptive Layouts**: Implemented width-based adaptive layouts for floating windows to improve multitasking on various screen sizes.
- **Visual Polish**: Fixed full-screen blur backgrounds in the player and normalized high-resolution artwork display across Notifications and Home screens.
- **About Screen**: Updated with comprehensive developer information, social media links (GitHub, Instagram, Telegram), and clear feature highlights.
- **Welcome Experience**: Expanded the onboarding flow to highlight new features and guide users through source selection.

### Performance
- **Instant Playback**: Optimized buffering logic to achieve near-instant playback start times (approx. 0.5s).
- **Concurrent Operations**: Improved threading to allow seamless downloading of tracks while simultaneously streaming music without interruptions.

## Bug Fixes

- **Home Screen Stability**: Resolved critical issues causing the Home Screen to appear blank or flicker after navigation gestures (swiping).
- **Playlist Management**: Fixed bugs related to incorrect playlist thumbnails and author attribution display.
- **Compatibility**: Enabled Java desugaring to prevent crashes on older Android versions and added package visibility queries for Android 11+ compliance.
- **Download Status**: Fixed an issue where the "Downloaded" indicator would fail to appear immediately after an app restart.

## Technical Updates

- **Architecture**: Refactored `AppModule` and Repositories to support dependency injection for the dual-source architecture.
- **Caching**: Implemented intelligent caching for Remote Audio home content to improve offline resilience and load times.
