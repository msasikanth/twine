## Features

- **Listen to Articles**: Have articles read aloud with an on-device voice model, with selectable voices, playback speed control, live sentence highlighting with auto-scroll, and voice model management in settings.
- **Offline Podcast Downloads**: Download podcast episodes from your feed or the reader to listen offline, manage active and saved episodes in the new Downloads screen, and optionally auto-delete episodes once played.
- **Nextcloud News Support**: Connect your Nextcloud News server to sync feeds, folders, articles, and bookmarks.
- **Command Palette & Keyboard Navigation**: Press Cmd+K / Ctrl+K to jump to feeds, groups, saved searches, screens, and actions, backed by unified keyboard shortcuts.
- **Discovery Collections**: Browse curated starter collections in Discover, subscribe to multiple feeds at once from a preview sheet, and explore an expanded catalog of feeds.
- **Sync on App Launch**: Added an option in Services & sync settings to automatically fetch updates whenever Twine starts.
- **Customizable Navigation Drawer**: Reorder or hide items in the navigation drawer and rail from appearance settings.
- **Expandable Feed Groups**: Expand and collapse feed groups directly in the navigation drawer to browse and pick individual feeds inside them, or move, rename, and ungroup feeds right from their menus.
- **Looping Featured Carousel**: The featured posts carousel on Home now loops continuously when browsing multiple featured posts.
- **Custom Skip Intervals & Speed Picker**: Long-press or right-click the skip backward or forward buttons in the audio player to choose separate 5s, 10s, 15s, 20s, or 30s intervals (synced with lock screen and media controls), or the playback speed button to slide to any speed.
- **Content Theme on Large Screens**: Content dynamic theming now adapts the app across split-pane and floating-pane layouts to the open article, with smoother, flicker-free color transitions.
- **Woven & Classic App Icons**: Added five new Woven app icons and brought back four free Classic RSS icons in a new grouped grid picker in appearance settings.
- **Undo Unpinning**: Added an Undo option after unpinning feeds or groups so you can restore them to their previous spot.
- **Expanded Keyboard Navigation & Shortcuts**: Navigate post lists across Home, Bookmarks, Search, Downloads, and Discover with keyboard shortcuts, toggle full-article view from the reader, and zoom images in the image viewer with keyboard and toolbar controls.

## Changes

- **Refreshed Theme Picker**: Renamed Dynamic and Material You to Content and System, grouped adaptive themes separately from presets with updated cards and icons, and added short descriptions in appearance settings.
- **Expandable Home Audio Player**: Redesigned the Home now-playing bar so it expands in place with full playback, seek, speed, and sleep timer controls, added a Stop button to inline players, made tapping the reader now-playing strip jump straight to the playing episode, and hid duplicate Home controls when the reader is open side-by-side.
- **Redesigned Sleep Timer**: Updated the sleep timer button and sheet with a live countdown and quick -5/+5 minute adjustments while a timer is active.
- **Podcast Episode Durations**: Podcast items and headers now display episode durations from feeds instead of estimated reading times.
- **Self-Hosted Server Support**: Added support for user-installed CA certificates and on-demand local network permission prompts when connecting to self-hosted sync servers or local feeds.
- **Auto-Hiding Reader Top Bar**: The reader top bar now hides smoothly as you scroll down and reappears when you scroll up, reach the top or bottom, or switch posts, while keeping the bottom toolbar accessible.
- **Smoother Navigation Gestures**: Swipe horizontally to expand or collapse the sidebar on larger screens, with smoother rail animations and improved drawer swipe gestures on foldables.
- **Snappier Bottom Sheets**: Modal sheets now open and close more crisply and settle faster.
- **Simplified Feed Icon Settings**: Removed the global "Use website icons for new feeds" setting; new feeds now default to website icons automatically and can still be customized per feed.
- **Cleaner Screens & Sheets**: Simplified layouts across Discover, Feed Health, Insights (with a responsive heatmap on larger screens), Onboarding, Cloud Sync sign-in, Twine Pro, and bottom sheets for search filters, saved searches, OPML import, and daily goals, along with refreshed Show Notes and Chapters tabs in podcasts.
- **Cleaner Controls**: Moved podcast download actions in the reader into the post overflow menu, replaced the "Clear all" text button in Downloads with an icon button, and removed the redundant "All feeds" subtitle from the Home top bar.
- **Smarter Full-Article Loading**: Podcasts, videos, and pages without readable full articles are no longer auto-fetched, and the reader toolbar clearly shows when full-article view isn't available.
- **Performance Improvements**: Switching feeds, scrolling posts, preparing articles for Listen to Articles, and updating search results are faster and stay responsive during background syncs.
- **Updated Translations**: Updated translations for French, German, Hindi, Russian, Turkish, and Simplified Chinese.
- **Woven Pull-to-Refresh**: Replaced the pull-to-refresh indicator on Home and Discover with a custom woven swatch for pull gestures and a floating weave indicator for background refreshes.
- **Reorganized Settings**: Reorganized Settings into five sections by splitting Sync & notifications from a dedicated Data & storage section, moving post retention and app data reset into Data & storage, and inlining authors into About.
- **Swipe Haptic Feedback**: Added haptic feedback when swiping between featured posts and reader pages.
- **Smaller App Size**: Reduced app size by removing unused dependencies and optimizing bundled fonts.

## Fixes

- Fixed feeds failing to load or subscribe when websites block default feed reader requests.
- Fixed Dropbox and Google Drive sign-in failing across app restarts, browser preferences, or in-app browser dismissal, and surfaced expired sessions so you can sign in again.
- Fixed article and feed images failing to load from servers that reject default requests, and collapsed empty placeholders when thumbnails cannot be loaded.
- Fixed programmatic scrolling (such as restoring scroll position or loading new articles) unintentionally marking skipped posts as read.
- Fixed loading new articles in multi-pane mode unexpectedly jumping away from the top of Home or re-selecting an untouched article.
- Fixed reading heatmap month labels clipping or misaligning with week columns.
- Fixed cover images in the Expanded layout shrinking narrower than full width on wider screens.
- Fixed duplicate cover images and video embeds appearing at the top of some articles in the reader.
- Fixed video posts with blank descriptions showing empty cards or collapsing short descriptions.
- Fixed subscribing to some YouTube channels failing to find the right feed.
- Fixed newly added FreshRSS and Miniflux feeds only loading articles from the last 24 hours instead of fetching older posts.
- Fixed app icon changes occasionally getting out of sync if the system didn't apply the update.
- Fixed edge fade colors and top scrims in floating reader panes on larger screens.
- Fixed bottom sheets overlapping the status bar at the top and action labels clipping in narrow navigation drawers.
- Fixed feeds at the bottom of the navigation drawer getting hidden behind the bottom actions bar.
- Fixed the keyboard popping up before the Add Feed sheet finishes opening.
- Fixed cancelling a podcast download occasionally leaving behind temporary files or stale download state.
- Fixed adding or updating a feed sometimes triggering an unnecessary refresh right afterward.
- Fixed tapping the post deletion period row in Settings not opening the period picker unless you tapped the control directly.
