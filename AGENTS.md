# Twine - Project Context

## Overview
Twine is a modern cross-platform RSS reader app built using Kotlin and Compose Multiplatform. It supports RDF, RSS, Atom, and JSON feeds and features Material 3 dynamic theming.

## Project Structure
The project follows a modular Kotlin Multiplatform structure:
- `androidApp`: Android-specific application code and entry point.
- `iosApp`: iOS-specific application code (Swift/Xcode project).
- `shared`: Contains the core UI logic using Compose Multiplatform, ViewModels (using `kotlin-inject`), and shared presentation logic.
- `core/`: Modularized business logic.
    - `base`: Base utilities, common interfaces, and platform abstractions (e.g., notifications).
    - `data`: Data layer containing repositories, local database (SQLDelight), and sync logic.
    - `model`: Domain models used across the project.
    - `network`: Network layer using Ktor for fetching feeds and parsing.
- `resources/icons`: Shared icon resources.
- `desktopApp`: Desktop-specific application code (Compose for Desktop).

## Tech Stack
- **Kotlin Multiplatform (KMP)**: Shared logic across Android, iOS, and Desktop.
- **Compose Multiplatform**: UI framework for shared screens.
- **SQLDelight**: Local database management.
- **Ktor**: HTTP client for network requests.
- **Kotlin-inject**: Dependency injection.
- **Coroutines & Flow**: For asynchronous programming.
- **Coil**: Image loading.
- **Multiplatform Markdown Renderer**: For rendering article content.

## Development Guidelines
- **JDK**: Requires JDK 21 or higher.
- **Code Style**: Uses `ktfmt` with Google style for formatting.
- **Spotless**: Managed via the Spotless Gradle plugin.
- **Formatting**: Always run `./gradlew spotlessApply` before committing changes.
- **Compose Lint**: Run `./gradlew detekt` (configured with `mrmans0n/compose-rules` in `config/detekt/detekt.yml`; any new `CompositionLocal` must be allowlisted there).
- **Build**: Run `./gradlew buildFullDebug` for Android, and `gradle :shared:linkDebugFrameworkIosArm64` for iOS to compile the project for debug variant
- **Testing**: Tests are primarily located in `commonTest` directories within each module. Run tests using `./gradlew test`.
- **License**: GNU GPLv3 as specified in `LICENSE.txt`.

## Performance Verification
- For any performance-related change, always measure **before and after** on an optimized release or staging build to produce concrete numbers.
- Use apples-to-apples scenarios and platform profiling tools (`xcrun xctrace` with `Animation Hitches`, `Time Profiler`, or `App Launch` on iOS; `adb shell dumpsys gfxinfo` or Perfetto traces on Android) to record metrics such as launch/transition latency, frame times, hitch duration/count, or janky frame percentage.
- Report the before-and-after numbers alongside the device, build variant, and scenario tested.

## Shared UI & Cross-Platform Guidelines
- **Modifier preservation in gated wrappers**: Any composable gated by platform or input capability (e.g. `LocalHasPointer`, `platform is Platform.Desktop`) that accepts `modifier: Modifier = Modifier` must apply `modifier` on every branch, including touch/no-pointer fast-paths.
- **Stable composition slots for interactive children**: Never toggle a wrapper around stateful or `pointerInput` children with `if/else` (which disposes children and cancels active gestures); pass an `enabled` parameter and keep the wrapper in a single composition slot.
- **Audit callers when lifting shared behavior**: When moving a wrapper (such as `ActionTooltip`) into a shared primitive (such as `Button.kt`), grep all call sites of that wrapper to remove duplicates.
- **Scrollbar overlays in shrink-wrapping containers**: Desktop `VerticalScrollbar` / `HorizontalScrollbar` overloads must skip composition when the target state cannot scroll so `fillMaxHeight()` / `fillMaxWidth()` does not stretch `weight(..., fill = false)` sheets.
- **Verify both touch and pointer modes**: Whenever modifying shared UI primitives or layouts—even for desktop-only features—verify visually on a touch device/emulator (`LocalHasPointer = false`) in addition to Desktop.
- **Top-down Compose file ordering (AndroidX style)**: In Compose UI `.kt` files, order declarations top-down after `package`/`import`s: (1) primary public/`internal` `@Composable` entry point(s), (2) private helper `@Composable`s in call order, (3) `*Defaults`, `@Immutable`/state classes, `ModifierNodeElement`/`Modifier.Node` classes, and non-composable helpers, (4) file-private constants/tokens (preserving initializer dependency order), and (5) `private @Preview`s at the bottom (or in sibling `*Previews.kt`).
- **Composable parameter hygiene**: Keep leaf composables flat (≤ 10 parameters). Once a composable grows past ~12 parameters, group cohesive fields or callbacks into small `@Immutable` domain slices or `remember`ed action bundles (4–8 related members, e.g., `MediaPlaybackActions`, `PostSourceSummary`, `ReaderCustomizationsState`) rather than passing 20+ raw parameters or creating a single "God state" bag.
- **Compose file size**: Keep Compose UI files focused and under ~800 lines. When a file grows past ~800–1,000 lines, split cohesive sub-components, sheets, helpers, or previews into same-package sibling files rather than accumulating everything in one file.
- **`compositionLocalOf` vs `staticCompositionLocalOf`**: Reserve `staticCompositionLocalOf` strictly for app-lifetime singletons that never change (e.g., DI-provided handlers). Use `compositionLocalOf` for any value that can change at runtime (theme/dark mode, font/font scale, window size class, pane state, callbacks).
- **Private previews**: Always mark `@Preview` composables `private` (Detekt's `PreviewPublic` only flags `public`, not `internal`).

## Key Features
- Supports **RDF**, **RSS**, **Atom**, and **JSON** feeds.
- Feed management: Add, edit, delete, pin, and group feeds.
- Dynamic theming: Content based dynamic theming.
- Smart fetching: Discovers feeds from website homepages.
- Reader view: Article shortcut to fetch full article content.
- Audio player: For podcast feeds and HTML audio tags
- Bookmarks and Search.
- Content filtering: Blocked words based on keywords.
- Background sync and Cloud sync (FreshRSS, Miniflux, Dropbox).
- OPML import and export.

## Changelog
- Changelogs live under `shared/src/commonMain/composeResources/files/changelog/` split into `common.md`, `android.md`, `ios.md`, and `desktop.md`.
- `ChangelogLoader` merges `common.md` with the active platform's file under canonical `## Features`, `## Changes`, and `## Fixes` headings (omitting blank sections/files).
- Put cross-platform entries in `common.md`, platform-specific entries in their respective file, and mobile-only entries (Android + iOS, not Desktop) in both `android.md` and `ios.md`.
- Keep entries concise and user-facing, and verify with `./gradlew :shared:jvmTest --tests "dev.sasikanth.rss.reader.changelog.ChangelogLoaderTest"`.

## PR instructions
- Title format: <Title>. Title should not include any emojis
- Always run `./gradlew spotlessApply detekt` before committing.

## Commenting Policy
- Do NOT add redundant, obvious, or unnecessary code comments.
- Keep comments strictly to high-level architectural documentation when requested.
