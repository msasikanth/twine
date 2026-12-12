## Features

- **Feed Health Dashboard**: Monitor the status of all your subscriptions from the navigation drawer, filter by failing, inactive, paused, or healthy feeds, retry failed feeds individually or all at once, and pause updates or edit feed URLs directly.
- **Halftone App Icons**: Added four new halftone app icon options in appearance settings.
- **Miniflux Authentication Options**: Choose between API key and username/password authentication (with HTTP Basic Auth support) when signing in to Miniflux.

## Changes

- **Smooth Rounded Corners**: Updated cards, feed icons, sheets, dialogs, and floating panes across the app to use smoother continuous rounded corners.
- **Unread Feed Stability**: Posts marked as read while scrolling in Unread mode now stay in place until you refresh, preventing the list from jumping as you read.
- **Free Parchment Theme**: Made the Parchment theme variant available for free.
- **Redesigned Cloud Sync Login**: Refreshed the Miniflux, FreshRSS, and BazQux sign-in screens with clearer hints, a password visibility toggle, autofill support, and inline error banners, while storing auth tokens in secure device storage.
- **Redesigned Feed Info Sheet**: Updated the feed info sheet to surface feed health status, error details, and quick actions to retry, pause updates, or edit the feed URL.
- **Performance Improvements**: Smoother scrolling, faster tap feedback, optimized navigation drawer animations, and quicker reader view loading on iOS.

## Fixes

- Fixed YouTube embed links not normalizing to standard watch URLs before opening.
- Fixed Insights top feeds not reflecting updated feed names or icons.
- Fixed scroll-read tracking stopping when featured posts updated on Home.
- Fixed ISO-8601 dates with variable fractional seconds failing to parse in some feeds.
- Fixed text field colors, stale error messages, and duplicate sign-in submissions on cloud sync login screens.
- Fixed paywall top bar button contrast over the halftone backdrop.
