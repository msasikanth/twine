# Twine with encrypted sync

This fork adds an opt-in WebDAV vault to [Twine](https://github.com/msasikanth/twine) on Android and Linux. The change started on v3.16.0 and was ported to upstream `main`. Twine's reader, refresh jobs, and other sync providers still work without a vault. Encrypted sync is not available on iOS.

**Try it first with a test library.** This is an experimental fork. Export your feeds and make a backup before using it with an existing library. The Linux app uses Twine's usual `~/.twine` data location. Close any other copy of Twine first and use a separate user profile for an isolated test. A debug Android build has the upstream debug application ID.

## Build from the project root

Use JDK 21, the bundled Gradle wrapper, and a working Android SDK setup with API 37.1 for Android. Gradle downloads dependencies on the first run. For Linux, make sure native libsecret is visible to the JVM and an unlocked Secret Service keyring is available in the desktop session. On NixOS with Niri, verify both the D-Bus service and native library visibility before troubleshooting WebDAV.

```bash
# Run the desktop app
./gradlew :desktopApp:run -Ptwine.isFoss=true

# Build a Linux application image under desktopApp/build/compose/binaries/main/app/
./gradlew :desktopApp:createDistributable -Ptwine.isFoss=true

# Build an Android debug APK
./gradlew :androidApp:assembleFossDebug -Ptwine.isFoss=true

# Run the vault tests
./gradlew :core:data:jvmTest -Ptwine.isFoss=true --tests 'dev.sasikanth.rss.reader.data.vault.VaultTest'
```

Look for the Android output under `androidApp/build/outputs/apk/`. The upstream app store links in README.md point to the official app. They do not include this change.

On NixOS, put GNU `objcopy` on `PATH` for `jlink` and use an FHS-compatible environment for Google's native Android tools. The Linux app also needs the graphics libraries used by Skiko (including OpenGL and X11 libraries under Xwayland).

From the Twine source directory on NixOS, use the provided shell to build and launch:

```bash
nix-shell scripts/twine-linux.nix --run './gradlew :desktopApp:createDistributable -Ptwine.isFoss=true'
nix-shell scripts/twine-linux.nix --run './desktopApp/build/compose/binaries/main/app/Twine/bin/Twine'
```

If the app image is already built, run only the second command. Run it within your desktop session so the app can access your display and Secret Service. If Skiko cannot initialize graphics, retry the launch with `JAVA_TOOL_OPTIONS=-Dskiko.renderApi=SOFTWARE`.

## Connect two devices

1. Choose a WebDAV provider supporting HTTPS, Basic authentication with app passwords, MKCOL, Depth 1 PROPFIND, GET, conditional PUT and DELETE. For [Koofr](https://koofr.eu/help/koofr_with_webdav/how-do-i-connect-a-service-to-koofr-through-webdav/), use the final folder URL under `https://app.koofr.net/dav/Koofr/`. Twine uses a no-overwrite WebDAV MOVE for uploads on that endpoint. Create a private parent folder. Use a dedicated test account if possible. Each device should have its own revocable app password. Check the provider's account-wide access permissions.
2. On the first device, sign out of other Twine sync services. In the fork build, open **Settings → Sync & notifications → Encrypted WebDAV (Koofr and others) → Set up encrypted sync → Create vault**. Koofr uses this shared WebDAV form, not a separate sign-in button.
3. Enter the final HTTPS URL of the existing parent folder, username and app password. For example, a folder might be named `https://dav.example.org/private/News/`. Redirects are blocked. The app creates a randomly named subfolder there.
4. Save the **entire recovery code** in a password manager before choosing **Create and sync**. Treat the code like a secret key. Keep it separate from the remote files. Clear clipboard history if you use copy and paste. Wait for a successful sync.
5. On the second device, select **Join vault** and supply the same parent folder, its own credentials and the saved code. Joining merges the local library. A clean second profile is easiest to test. Creating another vault would make an independent library.
6. To test asynchronous delivery, bookmark a post on the phone and tap **Sync now**. After success, put the phone in airplane mode. Start Linux later and sync. Mark that post read and sync again. Close the desktop app, bring the phone online and sync. Both flags should now be set.

The devices can be online at different times. **A change must reach WebDAV before the other device can receive it.** Twine needs no custom server or open connection. It does need a persistent WebDAV account. This fork does not create accounts.

## What moves

| Synchronized | Stays on each device |
| --- | --- |
| Feed definitions, names and URLs, feed groups and membership, removals and re-adds | Account credentials, vault key, pinned layout, filters, settings and service tokens |
| Read or unread, bookmark or unbookmark, podcast position | Local hidden flag, detailed reading history and notification state |
| Recent headlines with links, dates and short descriptions, plus bookmarks retained beyond the headline window | Full article content, cached images and audio files |

The encrypted payload may contain private feed URLs and short excerpts. Normal feed and article downloads still contact publishers. Twine's existing offline download behavior is unchanged. This fork adds no recommendation engine, dashboard or launcher.

## Scheduling and recovery

- With automatic sync enabled, Twine's normal refresh and push paths also check the vault. Android reuses scheduled work. Linux checks while Twine is running. Automatic checks coalesce within one minute and skip remote polling for up to two hours after success when there is no pending work. System scheduling can delay a check further. **Sync now** forces an exchange even with auto sync off.
- For a password change, use **Reconnect** with the same vault code. The marker must authenticate before credentials are replaced. HTTP 401 and 403 pause automatic sync. HTTP 429 and 503 back off. Other errors retain pending changes for retry.
- A locked keyring prevents access. Unlock it, restart Twine, then retry. Android uses Twine's Android Keystore-backed storage. Linux will not write vault credentials to the file fallback.
- **Disconnect** deletes local credentials and sync bookkeeping, including pending versions. Local reading data and encrypted remote files remain. Sync first if possible. An old disconnected origin may leave files in the vault. Do not copy a live SQLite database to provision another device. Use Join to assign a fresh identity.
- **Delete app data** first disconnects this device from the vault so a local reset cannot remove subscriptions from other devices. If the keyring is locked, unlock it before retrying.
- If an upload failed during vault creation, try Join with the saved code if the header reached the server. If no valid header exists, start a new vault. The previous folder is left alone. Loss of the recovery code and all enrolled secret stores makes recovery impossible. There is no remote key reset or automatic revocation of a device that already knows the key.

## Protocol v1

The secret recovery code contains a random 128-bit vault ID and an independent 256-bit key. Each object is a bounded gzip stream sealed with AES-256-GCM using a fresh 96-bit random nonce and a 128-bit tag. The wire layout is nonce, ciphertext, tag. Authenticated data binds the format, vault ID and object name. The encrypted header is checked during enrollment. No app passwords or recovery codes are uploaded as sync data.

On Koofr, the transport uses `.txt` for physical filenames because `.bin` readback can return an empty body. The contents are still binary ciphertext, and authentication still uses the canonical `.bin` object names. An upload stages the ciphertext under a random name and publishes it with `MOVE` and `Overwrite: F`, since Koofr can ignore the conditional PUT header. Abandoned staging objects are not imported.

SQLite triggers capture local changes and pending generations in the same transaction. Each installation owns a durable partition and recent UTC day partitions. The durable partition retains explicit false states, deletion records and bookmark references. Recent headlines are retained for 30 observation days. Changes to different registers merge independently. The larger logical counter wins a concurrent edit to the same register, with the origin ID breaking ties. A feed's descriptive fields form one register. A separate deletion flag prevents renaming from implicitly restoring a feed.

Each exchange lists one directory, downloads unseen versions, authenticates them, validates records, and merges per partition inside a transaction. A clean pass needs only the listing. The writer freezes a changed partition, uses a new immutable filename and authenticates a byte readback before acknowledging that generation. A later local edit stays pending. On a subsequent listing, the writer can remove its superseded versions, keeping the latest and previous, plus unresolved duplicates. It never cleans another device's objects.

The client bounds directory listings to 2 MiB and 4,096 recognized names. The per-object limit is 8 MiB encrypted and 16 MiB uncompressed with up to 150,000 rows. Oversized partitions stop syncing and require intervention. There is no automatic repartitioning. Provider-side deletion, traffic analysis, malicious withholding of updates and replay to a fresh installation are outside the protection of this protocol. The storage provider can see opaque identifiers, days, generations, sizes and connection timing. The local reading database remains ordinary SQLite.

## Source map

- `core/data/src/androidJvmMain/` contains the shared Android and desktop cryptography, WebDAV, database and sync logic.
- `core/data/src/commonMain/` contains the public facade and normal coordinator integration.
- `shared/src/commonMain/` contains the settings entry and enrollment UI.
- `core/data/src/jvmTest/` contains the SQLite and HTTPS tests. See [VERIFICATION.md](VERIFICATION.md) for what was actually tested.

This fork retains upstream's [GPL license](LICENSE.txt). It is an independent modification, not an official Twine release.
