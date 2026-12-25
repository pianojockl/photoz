# Sift

Sift is an Android app for reviewing photos that live on an SMB share — built for one
specific workflow: browse JPEGs from a camera on a home NAS, pick the good
shots, and hand them to Snapseed with **all EXIF/GPS data intact**.

## Why

File managers like Material Files can open an SMB share, but they decode and
transfer the full image every time, so a 5–10 MB JPEG takes seconds to appear.
Sift is built around a thumbnail cache:

- The grid uses the JPEG's **embedded preview** (640×424, ~200 KB) read with
  SMB ranged reads instead of downloading the whole file (~25× less data).
- Previews are cached, so a folder stays instant after the first visit.
- A small pool of **pinned folders** keeps previews hot; whole folders can
  optionally be downloaded for offline use.

## Features (planned)

- [x] Project scaffold, CI, versioning
- [x] Multiple SMB shares, each with its own credentials
- [x] Recursive folder browser with sorting
- [x] Thumbnail grid using embedded-preview ranged reads
- [x] Grid layout: 2–5 columns (pinch to change), square / 3:2 / whole-photo / mixed-orientation tiles
- [x] Jump-to-group chooser and archive housekeeping screen
- [x] Full-screen viewer with pinch zoom, pan, double-tap zoom, immersive mode, EXIF strip and filmstrip
- [x] Share originals to Snapseed without re-encoding (metadata preserved)
- [x] Star (keeper) and reject marks
- [x] Multi-select with long press: rate or reject in bulk, export originals or compare 2–4 photos with synced zoom and independent pan
- [x] EXIF sheet (exposure, focus, camera, GPS)
- [x] Group a folder by ISO, aperture, shutter, focal length, lens or date
- [x] Pinned workspaces, recent folders and offline folders (previews or originals), with an Offline available shelf on the home screen that works without the LAN
- [x] Settings backup & restore (JSON via SAF: preferences, shares without passwords, ratings, folder covers)
- [x] Catppuccin theming (Latte / Mocha follow-system, Macchiato, Frappé) with selectable accents
- [x] Folder covers, archive undo, filter chips and bottom-sheet view options
- [x] Long-press a folder to choose previews, originals or remove its offline copy
- [x] Archive folders (multi-select or single, sorted below a labelled divider, optionally hidden)
- [x] Storage overview: cache sizes and per-part deletion (thumbnails, full-size, shares, EXIF index)
- [x] Filters: all photos, keepers, rejects; in-folder filename + EXIF search (lens/ISO/date)
- [x] Compare upgrades: linked/independent pan, EXIF chips, A/B blink mode
- [x] Folder summary and offline download cancel in Storage
- [x] Recursive offline downloads (optional subfolders), update/repair offline copy, offline subfolder browsing
- [x] Automatic thumbnail cache limit with oldest-first cleanup (Settings backup includes it)
- [x] Offline download progress/finished notifications (with runtime permission request)
- [x] Backup v2: checksum, restore preview, optional AES-GCM encrypted share passwords with passphrase
- [x] Smart lists for keeper/reject counts per share on home
- [x] Per-folder view memory (sort, grouping, columns, thumbnail shape) with global defaults
- [x] Optional RethinkDNS WireGuard bridge: home toggle button plus start/stop/pause/resume tests in Settings; uses RethinkDNS automation intents

## Roadmap

Detailed handoff plans for UI polish and future features live in
[ROADMAP.md](ROADMAP.md).

## APK herunterladen

Nach jedem grünen Build auf `main` wird ein minifizierter Release-Build
(R8 + Resource-Shrinking) als Rolling Release `latest` aktualisiert:

**[sift.apk herunterladen](https://github.com/pianojockl/photoz/releases/download/latest/sift.apk)**

- Signiert mit dem CI-Debug-Keystore, damit Test-APKs über bestehende
  Installationen aktualisieren.
- `sift-<version>.apk` und `mapping.txt.gz` liegen ebenfalls im Release.
- Installation: Datei aufs Gerät kopieren und öffnen, oder
  `adb install -r sift.apk`.

## Building

Builds run in CI (GitHub Actions, JDK 21, Android SDK 37.2). Every green
`main` build uploads `sift-<version>.apk`, `sift.apk` and `mapping.txt.gz`
and updates the rolling `latest` release; `v*` tags publish a versioned
release on the [releases page](https://github.com/pianojockl/photoz/releases).
With `gh`:

```sh
gh release download latest --repo pianojockl/photoz --pattern 'sift.apk'
adb install -r sift.apk
```

The signing key is cached in CI, so updates install over an existing build.

## Requirements and migration

- Android 13+ (API 33), developed against Android 17 / API 37
- Application id is now `org.pianojockl.sift`. To migrate from the old `org.pianojockl.photoz` build: export a backup in the old app (set a passphrase to include share passwords), install Sift 1.0, and restore the backup in Settings.
- SMB2/3 share (tested with Samba)

## License

Apache License 2.0 — see [LICENSE](LICENSE). Contributions are welcome under
the same license.
