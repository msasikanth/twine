## Features

- **Highlights & Notes**: Select text in articles, podcast show notes, or video descriptions to highlight passages in four colors and attach notes to highlights or articles. Browse everything in the new Highlights screen, export to Markdown (Obsidian or Logseq formats, as a single file, `.zip`, or copied to clipboard), and sync annotations with cloud file sync.
- **Custom Feed & Group Ordering**: Organize your sidebar with a new Custom sort option and drag-and-drop reordering for feeds and groups, drag feeds or groups onto the Pinned section to pin them, create groups inline, and preserve your feed and group order across OPML imports and exports.
- **Content Filters**: Blocked words have been expanded into Content Filters. Match words or phrases in titles, article bodies, or authors, optionally require whole-word matches, and apply rules globally or to specific feeds and groups, or manage them directly from a feed's details sheet.
- **Find in Article**: Search inside the open article, podcast show notes, or video description from the Reader top bar or with Cmd+F / Ctrl+F. Global search is now Cmd+Shift+F / Ctrl+Shift+F.
- **Paper Mode**: Enable Paper mode in Appearance settings for a high-contrast, reduced-motion layout designed for e-ink and distraction-free reading, with optional Monochrome and Color print halftone image styles.
- **Focus Reading**: Turn on Focus reading from Reader customizations or the Command Palette to emphasize the start of words and help guide your eyes through long articles.
- **YouTube Playlist Feeds**: Subscribe to YouTube playlists directly by adding a playlist URL.

## Changes

- **Free Custom Fonts**: All reading fonts are now free for everyone.
- **Faster, More Reliable Syncing**: Feed refreshes now skip unchanged feeds, initial and ongoing syncing with FreshRSS, Miniflux, and Nextcloud News is faster, read changes sync promptly when you mark articles read or leave the app, and the manual "Refresh all" cooldown is capped at five minutes.
- **Clearer Sync Errors & Retry**: When a refresh or sync fails, a floating error pill appears on Home so you can view details, spot expired sessions, or retry right away.
- **Refreshed Pull-to-Refresh**: Replaced the woven pull-to-refresh indicator with a new shoelace indicator that unfolds smoothly as you pull.
- **Expandable Drawer Overflow & Drag-to-Hide**: Hidden navigation destinations stay accessible under a collapsible More section in the drawer and a popover menu in the rail, and you can drag items to show or hide them directly in the drawer.
- **Expanded Video Descriptions**: Video descriptions now open expanded by default with a refreshed header that matches the article reader.
- **Smooth Post Transitions & Reader Handoff**: Articles now animate smoothly out of lists when marked read, unbookmarked, or deleted across Home, Bookmarks, Search, and Downloads, and two-pane reader views automatically advance to the next post or close when the current post leaves the list.
- **Refined Large-Screen Layouts**: Seated the expanded navigation drawer directly on the canvas so the list pane stays steady as you expand or collapse it, added subtle shadows to floating panes, replaced automatic first-post selection with a woven empty-state placeholder and always-available close button in the reader pane, and kept two-pane reader articles at a comfortable reading width.
- **Aligned Controls & Surfaces**: Updated audio player controls, navigation drawer selection indicators, and inline buttons to match Twine's visual style, with subtler elevation and crisp borders on floating surfaces and dropdown menus.
- **Organized Account Setup**: Account selection now groups sync providers into Cloud storage and Feed services.
- **Streamlined Navigation Toggle**: Moved the sidebar toggle into the navigation rail and drawer for easier access.
- **Flexible Onboarding**: Skip feed discovery during onboarding or continue after adding just one feed instead of three.
- **Refreshed Empty States**: Updated empty states across Home, Bookmarks, Highlights, Downloads, Search, Statistics, Feed Health, and sheets with clearer messaging and context-aware actions.
- **Performance Improvements**: Faster app startup, smoother scrolling, quicker search and reading statistics, and more reliable OPML imports.

## Fixes

- Fixed selecting a feed or group from the navigation drawer not navigating back to Home.
- Fixed the Home feed jumping or losing its scroll position when returning from the Reader or Settings, and ensured tapping "New articles" resets the featured carousel.
- Fixed dropdown menu shadows getting clipped at the edges.
- Fixed signing in to a sync service in Settings not starting an initial sync right away or losing sync progress when switching screens.
- Fixed fetching full-article content hiding the article you are currently reading when it matches a content filter, and excluded page navigation, sidebars, and footers from filter matching and reading time estimates.
- Fixed full-article view showing a blank page when extraction returns empty content by automatically falling back to the feed's original content.
- Fixed bookmark sync conflicts and feeds getting stuck during refreshes or OPML imports.
- Fixed Dropbox and Google Drive sync getting stuck in progress after unexpected errors.
- Fixed the last synced time not displaying when sync is idle.
- Fixed brief empty-state flashes on Home and Highlights while content is still loading.
- Fixed feed refreshes failing on temporary HTTP 503 errors by automatically retrying transient responses.
- Fixed plain-text reader content and YouTube video descriptions losing line breaks and clickable links.
- Fixed inconsistent HTML entity decoding across platforms, preserving line breaks on Android and decoding HTML entities on Desktop.
