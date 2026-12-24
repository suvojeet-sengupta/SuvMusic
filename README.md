<p align="center">
  <img src="screenshots/v3/banner.jpg" alt="SuvMusic 3.0" width="100%">
</p>

<h1 align="center">SuvMusic</h1>

<p align="center">
  <b>A focused music player for listeners who care about sound, control, and a calm interface.</b>
</p>

<p align="center">
  <a href="https://github.com/suvojeet-sengupta/SuvMusic/releases/latest"><img src="https://img.shields.io/github/v/release/suvojeet-sengupta/SuvMusic?display_name=tag&style=flat-square&label=latest%20release&color=FF5A74" alt="Latest release"></a>
  <a href="https://github.com/suvojeet-sengupta/SuvMusic/releases"><img src="https://img.shields.io/github/downloads/suvojeet-sengupta/SuvMusic/total?style=flat-square&color=E9A25B" alt="Downloads"></a>
  <a href="https://developer.android.com/about/versions/oreo"><img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-4C8BF5?style=flat-square" alt="License"></a>
  <a href="https://kotlinlang.org/"><img src="https://img.shields.io/badge/Kotlin-Android-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin"></a>
  <a href="https://developer.android.com/compose"><img src="https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose"></a>
</p>

<p align="center">
  <a href="https://github.com/suvojeet-sengupta/SuvMusic/releases/latest"><b>Download the latest APK</b></a>
  &nbsp;·&nbsp;
  <a href="#screenshots">Screenshots</a>
  &nbsp;·&nbsp;
  <a href="CHANGELOG.md">Changelog</a>
  &nbsp;·&nbsp;
  <a href="https://t.me/TechToli">Telegram</a>
</p>

SuvMusic is an open-source Android music application developed by **Suvojeet Sengupta**. It brings streaming, local playback, synchronized lyrics, downloads, personalization, and detailed audio controls into one thoughtful listening experience. The project combines a modern Compose interface with a native C++ audio layer, while keeping the application modular enough to evolve across Android and desktop targets.

## What's new in 3.0

- **Two new player styles.** Orbit wraps the seek bar around a round cover, and Frost puts frosted glass over the album art. Both play videos and let you swipe the cover to skip.
- **Endless autoplay.** When the queue runs out, similar songs keep playing, from your YouTube Music taste or, when signed out, from what you play.
- **Video that just works.** Songs find their music video more reliably, and switching to video is one tap.
- **Artists without login.** Artist pages load without signing in and combine YouTube Music and HQ Audio.
- **A refreshed look.** A redesigned Home, Search, Song info, Queue and Recap, a refined logo and a new welcome screen.
- **Playlists everywhere.** Create playlists and add songs with or without a YouTube login, plus a more reliable ringtone maker and radio.

See the full list in the [changelog](CHANGELOG.md).

## Screenshots

<table>
  <tr>
    <td align="center" width="33%"><img src="screenshots/v3/home.jpg" alt="SuvMusic home screen" width="100%"></td>
    <td align="center" width="33%"><img src="screenshots/v3/player.jpg" alt="SuvMusic player" width="100%"></td>
    <td align="center" width="33%"><img src="screenshots/v3/video.jpg" alt="Video mode" width="100%"></td>
  </tr>
  <tr>
    <td align="center" width="33%"><img src="screenshots/v3/orbit.jpg" alt="Orbit player style" width="100%"></td>
    <td align="center" width="33%"><img src="screenshots/v3/frost.jpg" alt="Frost player style" width="100%"></td>
    <td align="center" width="33%"><img src="screenshots/v3/queue.jpg" alt="Queue with endless autoplay" width="100%"></td>
  </tr>
  <tr>
    <td align="center" width="33%"><img src="screenshots/v3/search.jpg" alt="Search" width="100%"></td>
    <td align="center" width="33%"><img src="screenshots/v3/artist.jpg" alt="Artist page" width="100%"></td>
    <td align="center" width="33%"><img src="screenshots/v3/library.jpg" alt="Library" width="100%"></td>
  </tr>
  <tr>
    <td align="center" width="33%"><img src="screenshots/v3/settings.jpg" alt="Settings" width="100%"></td>
    <td align="center" width="33%"><img src="screenshots/v3/credits.jpg" alt="Credits" width="100%"></td>
    <td></td>
  </tr>
</table>


## Why SuvMusic

SuvMusic is designed around a simple idea: music software should give listeners useful control without making the listening experience feel complicated. The app keeps playback close at hand, treats local and streamed music as part of the same library, and exposes advanced tools only when they are useful.

| Area | What SuvMusic provides |
| --- | --- |
| Listening | Stream from YouTube Music or HQ Audio, play files on your phone, manage queues, and keep playing in the background. |
| Video | Switch any song to its music video, watch it inline or full screen, and keep it going in Picture-in-Picture. |
| Sound | High-quality audio, Sound Tuner presets, a parametric equalizer, spatial audio, volume normalization, AutoMix and pitch or speed control. |
| Discovery | Mood-based Home, side-by-side search, artist pages, radio from any song, and endless autoplay. |
| Personal library | Playlists with or without a YouTube login, likes, downloads, history, backups and imports from Spotify, M3U, CSV and other apps. |
| Lyrics | Synchronized lyrics from LRCLIB, KuGou and SimpMusic, with romanized lyrics for non-Latin scripts. |
| Your year | Listening stats for any period and a yearly Recap you can save as a video. |
| Personalization | Four player styles, album-art colours, dark and pure-black themes, logo variants and a liquid glass navigation bar. |

## Highlights

### Playback and audio

- Media3 playback in a persistent media service, with Android Auto, media notifications and headset controls.
- Two sources for every song: YouTube Music and HQ Audio, with strict matching and automatic recovery when a stream fails.
- Native C++ DSP through JNI: parametric equalizer, spatial audio, bass boost, crossfeed, limiter and pitch shifting.
- AutoMix overlaps the end of one song with the start of the next, and sleep timers fade out over the last 30 seconds.
- Music pauses for calls and when headphones disconnect, and resumes after short calls.
- SponsorBlock skips non-music sections in music videos.

### Player and interface

- Four player styles: **YT Music**, **Classic**, **Orbit** with a round cover and rim seek bar, and **Frost** with frosted glass.
- Swipe the cover to skip, double-tap to like, and double-tap the sides to seek.
- Material 3 Expressive and Jetpack Compose, with layouts for phones, tablets, foldables and Android TV.
- Dynamic album-art colours, dark and pure-black themes, and a Home screen widget.

### Library and discovery

- Home with moods, recently played, speed dial and quick picks; long-press anything to remove it.
- Search across HQ Audio and YouTube Music, with voice search.
- Artist pages that work without signing in, combining YouTube Music and HQ Audio.
- Endless autoplay and radio, tuned to your YouTube Music taste or, when signed out, to what you play.
- Downloads in HQ audio, offline caching, set-as-ringtone with a trimmer, and backup and restore.

### Accounts and integrations

- Optional YouTube Music sign-in, by browser or cookies, with selective playlist sync.
- Last.fm scrobbling and Discord Rich Presence.
- Optional AI Sound Tuner that can use your own Gemini, OpenAI or Anthropic API key.
- Deep links, shared links and external audio files open in SuvMusic.
- Listen Together is hidden in 3.0 while its server is rebuilt.

## Installation

The easiest way to install SuvMusic is to download the latest stable APK from the [GitHub Releases](https://github.com/suvojeet-sengupta/SuvMusic/releases) page.

1. Open the [latest release](https://github.com/suvojeet-sengupta/SuvMusic/releases/latest).
2. Download `SuvMusic-v3.0.0.0.apk`. One APK covers both 64-bit and 32-bit ARM phones.
3. Allow installation from your browser or file manager if Android asks.
4. Install the APK and open SuvMusic.

SuvMusic supports Android 8.0 and newer and targets Android 17 (API 37). Once installed, the app checks for updates by itself and can download and install new versions from Settings, with a checksum check on every download.

## Build from source

### Requirements

| Requirement | Version or note |
| --- | --- |
| Android Studio | A current stable version with Android SDK support for API 37 |
| JDK | Java 21 |
| Android SDK | Compile SDK 37.2, target SDK 37, minimum SDK 26 |
| NDK | 27.0.12077973 for the native audio module |
| CMake | 3.22.1 |
| Git | Required for cloning the repository and submodules |

Clone the repository and enter the project directory:

```bash
git clone https://github.com/suvojeet-sengupta/SuvMusic.git
cd SuvMusic
```

Create a `local.properties` file when you need optional service credentials that are not supplied through environment variables. Do not commit this file or any secret value.

Build the debug APK with the Gradle wrapper:

```bash
./gradlew :app:assembleDebug
```

Run the unit tests with:

```bash
./gradlew :app:testDebugUnitTest
```

The generated debug APK is placed under `app/build/outputs/apk/debug/`. For a release build, provide the signing and optional service values through the environment and run:

```bash
./gradlew :app:assembleRelease
```

## Project structure

SuvMusic uses a modular architecture so platform concerns, data access, domain logic, and user interface code can evolve independently.

| Module or area | Responsibility |
| --- | --- |
| `app` | Android application entry point, services, Android resources, launcher aliases, and platform integration. |
| `composeApp` | Shared Compose UI used by Android and desktop targets. |
| `core:model` | Shared domain models and enums, including logo variants and playback state. |
| `core:data` | Data access, persistence, and repository support. |
| `core:domain` | Application-level use cases and business rules. |
| `core:db` | Database definitions and local persistence. |
| `media-source` | Media-source and streaming integration support. |
| `extractor` | Metadata and stream extraction helpers. |
| `lyric-*` | Lyrics provider implementations. |
| `scrobbler` | Scrobbling integrations and listening history support. |
| `updater` | Update-checking and release-update workflows. |

The Android application follows a Compose-oriented MVVM structure, uses Kotlin coroutines and Flow for reactive state, and combines Hilt and Koin during the current modular migration. The native audio engine is connected through JNI and CMake.

### Tech stack

| Layer | Libraries and tools |
| --- | --- |
| Language and build | Kotlin 2.5, Android Gradle Plugin 9.5 with built-in Kotlin, Gradle 9.9, KSP |
| UI | Jetpack Compose (BOM 2026.12), Material 3 Expressive, Compose Multiplatform for desktop |
| Playback | Media3 1.11 (ExoPlayer, session, UI), native C++ DSP |
| Data | Room, DataStore, SQLDelight in shared modules, Protobuf |
| Networking | OkHttp 5, Ktor, Retrofit, Cronet, NewPipe Extractor |
| Images | Coil 3 |
| Dependency injection | Hilt and Koin |
| Stability | ACRA crash reports, R8 code and resource shrinking |

## Performance and stability

Performance work in SuvMusic focuses on reducing unnecessary UI work while preserving playback responsiveness. The application keeps rapidly changing playback position state close to the components that need it, uses lifecycle-aware Flow collection for screen state, provides stable list keys and content types, and reuses cached image and audio resources where possible. Native processing is used for the time-sensitive audio path, while lower-priority discovery work is staged to avoid concentrating network and memory load during startup.

Playback is built to recover on its own: failed streams are retried, matched again or moved to the other source, and the queue never races through songs that keep failing. Startup code is precompiled on install with a baseline profile, and the update check waits until the first screen has loaded.

For the deeper design notes, see [Performance Optimization](docs/Performance%20Optimization.md) and [Security and Stability Audit](docs/SECURITY_AND_STABILITY_AUDIT.md).

## Documentation

The repository contains focused documentation for contributors and maintainers.

| Topic | Guide |
| --- | --- |
| Getting started | [Getting Started](docs/Getting%20Started.md) |
| Project orientation | [Project Overview](docs/Project%20Overview.md) |
| Development conventions | [Developer Guidelines](docs/Developer%20Guidelines.md) |
| Architecture | [Clean Architecture](docs/Application%20Architecture/Clean%20Architecture%20Implementation.md), [MVVM with Compose](docs/Application%20Architecture/MVVM%20Pattern%20with%20Jetpack%20Compose.md), and [Modular Architecture](docs/Application%20Architecture/Modular%20Architecture%20Design.md) |
| Playback | [Music Playback System](docs/Music%20Playback%20System/Music%20Playback%20System.md) and [Media3 Integration](docs/Music%20Playback%20System/Media3%20ExoPlayer%20Integration.md) |
| Audio engine | [Audio Processing Engine](docs/Audio%20Processing%20Engine/Audio%20Processing%20Engine.md) and [Native Integration](docs/Native%20Integration/Native%20Integration.md) |
| Lyrics | [Lyrics System](docs/Lyrics%20System/Lyrics%20System.md) |
| Downloads | [Download Management](docs/Download%20Management/Download%20Management.md) |
| Listen Together | [Listen Together](docs/Social%20Features/Listen%20Together/Listen%20Together.md) |
| Testing | [Testing Strategy](docs/Testing%20Strategy.md) |
| Build and releases | [Build and Deployment](docs/Build%20and%20Deployment.md) |
| Security | [Security Considerations](docs/Security%20Considerations.md) |

## Privacy and third-party services

SuvMusic is transparent about the services it uses. Depending on the feature and the user's configuration, the application may communicate with third-party services such as YouTube, HQ Audio, Last.fm, Discord, SponsorBlock, lyrics providers (LRCLIB, KuGou, SimpMusic), and, only if you add your own key, AI providers for the Sound Tuner. These services have their own availability, privacy policies, and terms of use.

Crash diagnostics are provided through ACRA to help identify stability issues. Review the project's [Security Considerations](docs/Security%20Considerations.md) and the linked [privacy policy](https://suvojeet-sengupta.github.io/SuvMusic-Website/suvmusic-privacy.html) before enabling services that transmit data outside the device.

Users should only access, download, and share content in accordance with applicable law and the terms of the services they use.

## Contributing

Contributions are welcome when they improve the product for listeners and keep the codebase maintainable. Before opening a pull request, read the [Developer Guidelines](docs/Developer%20Guidelines.md), explain the motivation for the change, and include focused verification steps. For UI changes, screenshots or a short screen recording are helpful; for playback and native-audio changes, describe the device and audio path used for testing.

Please keep pull requests focused, avoid committing credentials or generated build output, and update the relevant documentation when behavior or setup changes.

## Support and project links

| Resource | Link |
| --- | --- |
| Releases | [Download the latest release](https://github.com/suvojeet-sengupta/SuvMusic/releases/latest) |
| Changelog | [What changed in each version](CHANGELOG.md) |
| Issue tracker | [Report a bug or request an improvement](https://github.com/suvojeet-sengupta/SuvMusic/issues) |
| Official website | [SuvMusic website](https://suvojeet-sengupta.github.io/SuvMusic-Website/) |
| Privacy policy | [Read the privacy policy](https://suvojeet-sengupta.github.io/SuvMusic-Website/suvmusic-privacy.html) |
| Developer | [Suvojeet Sengupta](https://suvojeet-sengupta.github.io/) |
| Telegram community | [Join the community](https://t.me/TechToli) |

## Acknowledgements

Everyone who contributed code, and every project SuvMusic borrows from, is listed in the app under **Settings → Credits**.

SuvMusic builds on the work of open-source projects and contributors, including [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor), [SimpMusic](https://github.com/maxrave-dev/SimpMusic), [LRCLIB](https://lrclib.net), [SponsorBlock](https://sponsor.ajay.app), and the maintainers of the libraries listed in the Gradle version catalog. Their work makes reliable media extraction, playback, lyrics, networking, and platform integration possible.

## License

SuvMusic is distributed under the [GNU General Public License v3.0](LICENSE).

Copyright © 2026 **Suvojeet Sengupta**.

Developed by **Suvojeet Sengupta** with a focus on thoughtful Android engineering, capable audio systems, and an approachable open-source codebase.
