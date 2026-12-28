# Twine - RSS Reader

> **Encrypted WebDAV fork** · Start with [ENCRYPTED_SYNC.md](ENCRYPTED_SYNC.md) for build, setup and recovery. The official download links below refer to upstream Twine.

![CI-MAIN](https://github.com/msasikanth/twine/actions/workflows/ci_checks.yml/badge.svg?branch=main)
[![Crowdin](https://badges.crowdin.net/twine-rss-reader/localized.svg)](https://crowdin.com/project/twine-rss-reader)

<img src="readme_images/banner.png" alt="banner" />

Twine is a modern cross-platform RSS reader for Android, iOS, and Desktop (macOS, Windows, and Linux), built using Kotlin and Compose Multiplatform. It features a clean reading experience with [dynamic theming](https://m3.material.io/styles/color/dynamic-color/user-generated-color) that adapts the app's ambient color to your content.

Learn more at [twine.sasikanth.dev](https://twine.sasikanth.dev).

## Download

<a href='https://play.google.com/store/apps/details?id=dev.sasikanth.rss.reader&pcampaignid=pcampaignidMKT-Other-global-all-co-prtnr-py-PartBadge-Mar2515-1'><img alt='Get it on Google Play' src='https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png' width="200px"/></a>
<a href="https://apps.apple.com/us/app/twine-rss-reader/id6465694958?itsct=apps_box_badge&amp;itscg=30200" style="display: inline-block; overflow: hidden; border-radius: 13px;"><img src="https://tools.applemediaservices.com/api/badges/download-on-the-app-store/white/en-us;releaseDate=1694390400" alt="Download on the App Store" width="200px"></a>
<a href='https://apt.izzysoft.de/packages/dev.sasikanth.rss.reader'><img src="https://gitlab.com/IzzyOnDroid/repo/-/raw/master/assets/IzzyOnDroid.png" width="200" alt="Get it at IzzyOnDroid"></a>

For **Desktop** installers (macOS DMG, Windows MSI, Linux DEB & AppImage) and **Android FOSS** APKs, see [GitHub Releases](https://github.com/msasikanth/twine/releases).

## Features ✨

- Supports **RDF**, **RSS**, **Atom**, and **JSON** feeds
- **Smart feed fetching & Discover**: Find feeds from any website homepage, browse curated starter collections, preview feeds before subscribing, and organize with pins and collapsible groups
- **Feed Health**: Monitor failing, inactive, or paused feeds with quick retry and URL editing
- **Reader view**: Fetch full articles with customizable fonts, text scaling, and layouts, plus in-app video playback and YouTube support
- **Listen to Articles (On-device TTS)**: Offline text-to-speech across Android, iOS, and Desktop with selectable voices, playback speed control, and live sentence highlighting with auto-scroll
- **Podcast & audio player**: Built-in audio player for podcast feeds and HTML audio with chapters, offline episode downloads (with auto-delete), custom skip intervals, sleep timer, and an expandable Now Playing bar
- **Adaptive & Desktop UX**: Multi-pane layouts for tablets, foldables, and desktop, customizable navigation drawer/rail, home bottom bar for pinned feeds, Command Palette (`Cmd+K` / `Ctrl+K`), keyboard shortcuts, and a native macOS menu bar
- **Bookmarks, Search & Saved Searches**: Save posts to read later, search posts, save and sync searches, and filter content with blocked words
- **Reading Insights**: Reading streaks, daily reading goals, activity heatmap, active hours, and top feeds
- **Cloud sync**: Sync with **FreshRSS (GReader)**, **Miniflux**, **BazQux Reader**, **Nextcloud News**, **Google Drive**, and **Dropbox**, with background sync and support for self-hosted CA certificates
- **OPML & Widgets**: Import/export feeds with OPML and home screen widgets
- **Theming & App Icons**: Content and System adaptive themes alongside presets, light/dark/AMOLED modes, and custom app icons (including macOS)

## Project Structure 🏗️

The project follows a modular Kotlin Multiplatform structure:

- `androidApp`: Android-specific application code, widgets, and entry point (`full` and `foss` flavors).
- `iosApp`: iOS-specific application code (Swift/Xcode project).
- `desktopApp`: Compose for Desktop entry point and native packaging (macOS, Windows, Linux).
- `shared`: Core UI built with Compose Multiplatform, ViewModels (using `kotlin-inject`), and shared presentation logic.
- `feature/tts`: Android dynamic feature module for Play Feature Delivery of the on-device TTS runtime (FOSS builds exclude this dynamic feature and bundle TTS directly).
- `core/`:
    - `base`: Base utilities, common interfaces, and platform abstractions.
    - `data`: Data layer containing repositories, local database (SQLDelight), offline audio storage, and cloud sync logic.
    - `model`: Domain models used across the project.
    - `network`: Network layer using Ktor for fetching, parsing, and full-article extraction.
- `resources/icons`: Shared icon resources.

## Tech Stack 📚

- [Kotlin Multiplatform](https://kotlinlang.org/lp/multiplatform/)
- [Compose Multiplatform](https://www.jetbrains.com/lp/compose-multiplatform/)
- [Kotlin Coroutines](https://github.com/Kotlin/kotlinx.coroutines)
- [Ktor](https://ktor.io/)
- [SQLDelight](https://sqldelight.github.io/sqldelight/)
- [Kotlin-inject](https://github.com/evant/kotlin-inject)
- [Coil](https://coil-kt.github.io/coil/)
- [Multiplatform Markdown Renderer](https://github.com/mikepenz/multiplatform-markdown-renderer)
- [Navigation 3](https://developer.android.com/guide/navigation/navigation-3)
- [Material Kolor](https://github.com/jordond/MaterialKolor)
- [Media3](https://developer.android.com/media/media3) / [FFmpeg](https://github.com/bytedeco/javacpp-presets/tree/master/ffmpeg)
- [Sherpa-ONNX](https://github.com/k2-fsa/sherpa-onnx) (on-device text-to-speech)
- [Jetpack Glance](https://developer.android.com/develop/ui/compose/glance)
- [Jetpack Libraries](https://developer.android.com/kotlin/multiplatform)

For full list of dependencies used, please take a look at the [catalog](/gradle/libs.versions.toml) file.

## Development 🛠️

You can clone the repo and build it locally without requiring any changes.

The project requires JDK 21+. Use an Android Studio version compatible with the AGP version in [`libs.versions.toml`](/gradle/libs.versions.toml) (and Xcode to build `iosApp`).

```bash
# Android (Full and FOSS debug APKs)
./gradlew :androidApp:assembleFullDebug
./gradlew :androidApp:assembleFossDebug -Ptwine.isFoss=true

# Desktop
./gradlew :desktopApp:run

# iOS shared framework (or open iosApp/ in Xcode)
./gradlew :shared:linkDebugFrameworkIosArm64

# Formatting, tests, and DB migration check
./gradlew spotlessApply
./gradlew jvmTest testAndroidHostTest -x :shared:testAndroidHostTest
./gradlew verifySqlDelightMigration
```

## Contributing 🛠️

You can contribute bug fixes to the project via PRs, for anything else open an issue to start a conversation.

This project uses ktfmt, provided via the spotless gradle plugin, and the bundled project IntelliJ codestyle. Run
`./gradlew spotlessApply` to format the code before raising a PR.

### Translations

You can help translate project on [Crowdin](https://crowdin.com/project/twine-rss-reader). We use Compose resources
for strings, you can read more about it [here](https://www.jetbrains.com/help/kotlin-multiplatform-dev/compose-multiplatform-resources-usage.html#strings).

## Privacy Policy 🔒

You can read the privacy policy [here](https://www.sasikanth.dev/reader-privacy-policy/).

## Made with 💖 by

- [Sasikanth Miriyampalli](https://www.sasikanth.dev) / Development
- [Eduardo Pratti](https://twitter.com/edpratti) / Design

## Error Reporting by

<a href="https://www.bugsnag.com/">
  <img src="readme_images/bugsnag.png" width="250" alt="bugsnag logo"/>
</a>

## License

[![GNU GPLv3 Image](https://www.gnu.org/graphics/gplv3-127x51.png)](https://github.com/msasikanth/twine/blob/main/LICENSE.txt)
