## Features

- **Reading Insights, Streaks & Goals**: Insights now lives in the main navigation drawer with a live goal and streak badge, and includes time period filters, reading streaks, daily reading goals, an activity heatmap, active hours breakdown, and top feeds.
- **Redesigned Discover with Live Previews**: Filter feeds by category, look up any website or feed URL directly from search, and preview recent posts and posting frequency before subscribing.
- **In-App Video Playback**: Embedded HTML videos and video embeds now appear as preview cards in the reader, with native fullscreen playback for direct video streams on Android and iOS.
- **Expanded Home Layout**: Added a new "Expanded" layout in appearance settings with full-width 16:9 cover images in the post list.
- **App Typeface & Text Size**: Choose a custom font (including a new System font option) and text size (80%–130%) for the entire app in appearance settings, with the reader matching your app font by default.
- **Mark Above & Below as Read**: Quickly mark all posts above or below any item as read from the post menu or right-click menu, with an Undo option if you change your mind.
- **Author Bylines**: Post authors are now extracted from feeds, synced across cloud services, and shown across article, podcast, and video reader pages.
- **Aqua Theme & App Icon**: Added a new Aqua color theme and matching app icon.

## Changes

- **Floating Pane Layouts on Large Screens**: Foldables, tablets, and desktop now use rounded floating panes with a floating drawer deck on foldables, a floating expanded sidebar on wider screens, and a two-pane layout for Settings. Auto-selected posts in two-pane mode also wait for you to interact before being marked as read.
- **Smoother Transitions & Motion**: Refined transitions across the app with shared post-to-reader animations, smoothly animated image corners, radial wash and press effects, unified ambient backdrop blur, and subtle edge fades when scrolling lists, the drawer, and the changelog.
- **Streamlined Feed & Group Management**: Managing feed groups now opens in a multi-step bottom sheet, adding a feed handles group selection and creation inline, and deleting a feed or group confirms inline with the source's name.
- **Podcast Reading & Thumbnails**: Podcast episodes are now marked as read automatically when playback reaches your configured threshold, you can toggle a podcast's read status directly in the reader, and podcast items show cover art thumbnails in post lists.
- **Desktop Improvements**: Built-in audio playback on Desktop no longer requires an external VLC installation, background image blur is now enabled on Desktop, and hover tooltips, wheel scrolling, and right-click context menus work seamlessly with pointer devices.
- **Cleaner Interface**: Removed extra dividers across Search, Discover, Bookmarks, and Settings, hid unsupported layout, theme, and notification options per platform, and moved the reader sleep timer inline into the morphing bottom bar.
- **Removed Reddit Support**: Removed built-in Reddit URL resolution, Reddit post formatting, and the Subreddits category from Discover.
- **Performance Improvements**: Faster appearance settings and font loading, smoother rendering for very long articles and large code blocks, and GPU-accelerated floating shadows.

## Fixes

- Fixed the app freezing or becoming unresponsive when displaying posts with very long descriptions, massive paragraphs, or oversized code blocks.
- Fixed out-of-memory crashes when fetching very large full articles.
- Fixed a crash when swiping between reader pages with text selected.
- Fixed "Open Website" and "Share" actions from post menus and desktop context menus occasionally not triggering.
- Fixed missing thumbnails for feeds that nest thumbnail images inside media content elements.
- Fixed enter and exit animations for the scroll-to-top new articles button.
- Fixed the app occasionally becoming unresponsive on iOS after the view is recreated.
- Fixed navigation, back-button, and layout issues on foldables, tablets, and bottom sheets, including duplicate back buttons in expanded reader panes and returning cleanly to single-pane mode when resizing.
- Fixed safe area inset clipping and ambient backdrop leaks across featured carousels, reader pagers, and two-pane layouts.
- Fixed adding feeds to groups from the navigation drawer while on screens other than Home, and cancelled single-feed group actions interfering with multi-select.
- Fixed settings failing to load if an unrecognized theme preference was stored.
