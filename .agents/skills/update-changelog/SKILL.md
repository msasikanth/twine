---
name: update-changelog
description: >-
  Updates Twine's release changelogs across common and platform-specific markdown
  files (common.md, android.md, ios.md, desktop.md) from git history. Use when the
  user asks to update, write, or prepare the changelog or release notes for an
  upcoming release.
---

# Update Twine Changelogs

Twine renders release notes in `ChangelogSheet` by loading
`shared/src/commonMain/composeResources/files/changelog/common.md` and merging it
with the active platform's file (`android.md`, `ios.md`, or `desktop.md`) via
`ChangelogLoader`.

## Steps

1. **Determine the commit range**
   - If the user specified a tag, branch, or commit, inspect commits since that ref.
   - Otherwise, find the last changelog commit via:
     `git log -n 5 --oneline -- shared/src/commonMain/composeResources/files/changelog/ shared/src/commonMain/composeResources/files/changelog.md`
   - Run `git log --oneline <base>..HEAD` (and inspect touched paths for ambiguous commits) to identify all user-facing changes.

2. **Classify each user-facing change by platform**
   - **`common.md`**: Features, changes, and fixes that apply across Android, iOS, and Desktop.
   - **`android.md`**: Android-only changes (e.g., Glance widgets, `androidApp/`, Android app icon switching, Android-specific haptics).
   - **`ios.md`**: iOS-only changes (e.g., WidgetKit widgets, `iosApp/`, iOS notifications/unread badge, iOS-specific haptics).
   - **`desktop.md`**: Desktop-only changes (e.g., `desktopApp/`, system tray/background running, desktop app icon badge, macOS/Windows/Linux fixes).
   - **Mobile-only changes** (Android + iOS, not Desktop—such as home screen widgets or reader haptics): Add tailored entries to both `android.md` and `ios.md`, not `common.md`.
   - Exclude purely internal refactors, CI/lint/formatting changes, dependency bumps, and test-only commits unless they have a clear user-visible effect.

3. **Write or update the markdown files**
   Update files under `shared/src/commonMain/composeResources/files/changelog/`:
   - `common.md`
   - `android.md`
   - `ios.md`
   - `desktop.md`

   Formatting rules:
   - Use only `## Features`, `## Changes`, and `## Fixes` as section headings (`ChangelogLoader` merges matching `##` headings in that canonical order without duplicates).
   - Write concise, user-facing bullet points:
     - `## Features` and `## Changes`: `- **Short Title**: Plain-language description of the user benefit.`
     - `## Fixes`: `- Fixed ...`
   - Avoid internal class names, module names, or implementation details.
   - Omit empty headings; if a platform has no platform-specific entries for a release, leave its file empty (`ChangelogLoader` skips blank sections and files automatically).

4. **Verify**
   - Run `./gradlew :shared:jvmTest --tests "dev.sasikanth.rss.reader.changelog.ChangelogLoaderTest"` to confirm all bundled platform changelogs load and merge with no duplicate headings.
   - Present a brief per-platform summary of what was added or updated so the user can review the copy before committing.
