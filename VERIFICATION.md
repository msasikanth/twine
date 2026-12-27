# Verification on 27 December 2026

## Automated tests

All 17 vault JVM tests passed on the upstream-main branch using JDK 21. They exercise the production protocol, database logic, network client, and vault manager with Twine's SQLDelight table definitions, SQLite JDBC, a local HTTPS server, and an in-memory key store.

| Test area | Observed result |
| --- | --- |
| Non-overlapping devices | The writer's database closed before the reader opened. A separate client joined, read the group and article state, and used a single listing for its next clean pass. |
| Encryption | An independent Python AES-GCM fixture opened correctly. Wrong keys, changed vault IDs, object renaming, tampering and oversize inputs were rejected. A sample of 256 seals had distinct IVs. |
| Offline conflict handling | Independent bookmarks, reads and playback position merged. Equal-counter edits on the same field converged. The local hidden bit survived. |
| Lifecycle | Feed and group deletion, explicit re-addition, retained bookmarks, re-fetched posts, enrollment after expiry and ownership of cleanup passed. |
| Failed writes | Dropped responses, truncated uploads, a newer local edit during upload, failed authentication and SQL rollback left changes recoverable. |
| Efficiency | No state echo on import. Adding one new headline published one partition. Bulk read and bulk unread of 501 posts converged. |
| Transport and access | HTTPS only, redirect refusal, conditional uploads, limited-depth listing, DTD rejection, HTTP 401 and 429 handling, locked secret storage and reconnect tests passed. |
| App integration | Koofr's staged upload does not overwrite existing ciphertext. Imported headlines respect local title filters, and a locked keyring prevents app reset from proceeding while the vault is connected. |

## Android, Linux and live Koofr

The Android FOSS debug APKs and Linux x86-64 distributable built on upstream `main` using JDK 21 and Android SDK 37.1. Spotless and Detekt passed. The v3.16.0-based ARM64 build also launched on a Pixel 8 Pro.

The live app test used an API 36 x86-64 Android emulator and a separate Linux profile on NixOS with its own Secret Service keyring. Linux created the vault and uploaded a synthetic unread bookmark from the v3.16.0-based build. With Linux stopped, the upstream-main Android app joined from **Settings → Sync & notifications → Encrypted WebDAV (Koofr and others)** and received the bookmark. After a restart, Android uploaded its read change using the saved credentials. With Android stopped, the upstream-main Linux app reopened the profile through `scripts/twine-linux.nix`, authenticated the incoming read update, and retained the bookmark. A second pass sent an explicit unread update from Android; the reopened Linux app changed the persisted flags from read and bookmarked to unread and bookmarked. Both queues cleared. The apps did not overlap during the exchanges.

A separate JVM integration run used the production WebDAV client, encryption and SQLDelight schema with a disposable Koofr vault. The first on-disk profile uploaded a bookmark and closed. The second joined, received the bookmark, marked the post read, uploaded its update and closed. The first reopened and received the read state without losing the bookmark. Remote objects did not contain the synthetic feed name in plaintext, the header rejected a wrong key, and Koofr refused a no-overwrite publish to the existing header. One run timed out on readback; the subsequent run passed without bypassing verification. The temporary vault was deleted.

Raw WebDAV probes reproduced two provider behaviors: `.bin` downloads could return headers but no bytes, and a repeated PUT with `If-None-Match: *` could overwrite its target. Koofr returned intact ciphertext under `.txt` filenames and rejected `MOVE` with `Overwrite: F` when the destination existed. Other providers retain the original conditional PUT path.

## Field checks still needed

- Repeat the live exchange with Linux Secret Service locked, then verify unlock and recovery. The live app test covered saved credentials across restarts with the keyring unlocked.
- Measure battery use, idle traffic and behavior with a real library. Screen-reader and touch interaction testing remain outstanding.
- Treat this as pre-release code. The protocol has no independent security audit. Keep a backup and test restoration before relying on it.

## Reusing the change

Build from this fork's Git checkout using [ENCRYPTED_SYNC.md](ENCRYPTED_SYNC.md).
