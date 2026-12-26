## Features

- **Highlights & Notes**: Select text in articles, podcast show notes, or video descriptions to highlight passages in four colors and attach notes to highlights or articles. Browse everything in the new Highlights screen, export to Markdown (Obsidian or Logseq formats, as a single file, `.zip`, or copied to clipboard), and sync annotations with cloud file sync.
- **Content Filters**: Blocked words have been expanded into Content Filters. Match words or phrases in titles, article bodies, or authors, optionally require whole-word matches, and apply rules globally or to specific feeds and groups, or manage them directly from a feed's details sheet.
- **Find in Article**: Search inside the open article, podcast show notes, or video description from the Reader top bar or with Cmd+F / Ctrl+F. Global search is now Cmd+Shift+F / Ctrl+Shift+F.
- **App Icon Badge & Background Sync**: Show your unread article count as a badge on the app icon from Appearance settings, stay up to date with improved background refreshes and new-article notifications, and optionally keep Twine running in the background to continue syncing and playing audio.

## Changes

- **Free Custom Fonts & Small Unread Widget**: All reading fonts and the small unread home screen widget are now free for everyone.
- **Faster, More Reliable Syncing**: Feed refreshes now skip unchanged feeds, initial and ongoing syncing with FreshRSS, Miniflux, and Nextcloud News is faster, read changes sync promptly when you mark articles read or leave the app, and the manual "Refresh all" cooldown is capped at five minutes.
- **Clearer Sync Errors & Retry**: When a refresh or sync fails, a floating error pill appears on Home so you can view details, spot expired sessions, or retry right away.
- **Refreshed Pull-to-Refresh**: Replaced the woven pull-to-refresh indicator with a new shoelace indicator that unfolds smoothly as you pull.
- **Expandable Drawer Overflow & Drag-to-Hide**: Hidden navigation destinations stay accessible under a collapsible More section in the drawer and a popover menu in the rail, and you can drag items to show or hide them directly in the drawer.
- **Expanded Video Descriptions**: Video descriptions now open expanded by default with a refreshed header that matches the article reader.
- **Refreshed Unread Widgets**: Improved unread widget previews and default sizing, kept widget contents more reliably up to date, and linked Pro widgets directly to the upgrade screen.
- **Aligned Controls & Surfaces**: Updated audio player controls, navigation drawer selection indicators, and inline buttons to match Twine's visual style, with subtler elevation and crisp borders on floating surfaces and dropdown menus.
- **Organized Account Setup**: Account selection now groups sync providers into Cloud storage and Feed services.
- **Streamlined Navigation Toggle**: Moved the sidebar toggle into the navigation rail and drawer for easier access.
- **Subtler Reader Haptics**: Refined page-change haptic feedback to feel lighter and less intrusive.
- **Performance Improvements**: Faster app startup, smoother scrolling, quicker search and reading statistics, and more reliable OPML imports.

## Fixes

- Fixed selecting a feed or group from the navigation drawer not navigating back to Home.
- Fixed split-pane layouts briefly showing an empty pane while content reloads.
- Fixed signing in to a sync service in Settings not starting an initial sync right away or losing sync progress when switching screens.
- Fixed fetching full-article content hiding the article you are currently reading when it matches a content filter, and excluded page navigation, sidebars, and footers from filter matching and reading time estimates.
- Fixed changing the app icon interrupting your current session; icon changes now apply smoothly when leaving the app.
- Fixed bookmark sync conflicts and feeds getting stuck during refreshes or OPML imports.
