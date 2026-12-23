# Sift — Handoff Roadmap

This document is written for a future agent that continues development of the
Sift Android app (repository folder `~/git/android/photoz`, display name
“Sift”, application id still `org.pianojockl.photoz`). It describes the state
of the app as of **v0.18.1**, the UI/UX problems that are still worth fixing,
and a prioritized feature backlog.

The goal is not to turn Sift into a general-purpose gallery. Sift is a
**culling and review tool for JPEGs stored on a home SMB share**. Everything on
this roadmap should make that workflow faster, clearer, or more pleasant.

---

## 0. Ground rules for the next agent

- **No Android SDK is installed on this machine.** Never run `./gradlew`
  locally. Push to GitHub and let CI build; inspect failures with
  `gh run view <run> --log-failed`.
- Keep the current CI pattern:
  `./gradlew assembleDebug testDebugUnitTest lintDebug`, debug APK artifact on
  every push, GitHub release on `v*` tags.
- Keep commits small and verify CI is green before starting the next task.
- Before a release:
  1. bump `versionCode` / `versionName` in `app/build.gradle.kts`,
  2. update `README.md`,
  3. commit and push, wait for a green run,
  4. tag `vX.Y.Z`, push the tag,
  5. verify `photoz-<version>-debug.apk` in the release.
- Current versions: Kotlin 2.2.10, AGP 9.5.3, Compose BOM 2026.12.00,
  Room 2.8.5 + KSP, minSdk 33, target/compileSdk 37.2.
- The app is officially “Sift” with application id `org.pianojockl.sift` since
  v1.0.0. Migrating from the old `org.pianojockl.photoz` build is done through
  Settings → Backup & restore (passphrase-protected backup v2 includes passwords).

### Explicitly out of scope (do not resurrect)

- Automatic “done” detection from a Snapseed output folder — the user removed
  this requirement.
- A seen/unseen workflow — removed in v0.12; ratings (keeper/reject) and
  filters (all/keepers/rejects) are the intended model.
- NEF/raw support for v1 — out of scope.
- Cloud storage, destructive operations on the SMB share, or photo editing.
  Sift reads and copies; it does not modify the server.

---

## 1. Where the app stands today (v0.18.1)

### Core architecture

| Area | Files |
|---|---|
| Home screen (shares, recents, offline shelf, pinned) | `app/src/main/java/org/pianojockl/photoz/ui/shares/` |
| Gallery (folder browser, grid, selection, filters, archive) | `app/src/main/java/org/pianojockl/photoz/ui/browser/` |
| Viewer (zoom, filmstrip, EXIF strip) | `app/src/main/java/org/pianojockl/photoz/ui/viewer/PhotoViewer.kt` |
| Compare mode | `app/src/main/java/org/pianojockl/photoz/ui/viewer/PhotoCompare.kt` |
| Settings, backup, storage, archive housekeeping | `ui/settings/`, `ui/storage/`, `ui/archive/`, `data/backup/` |
| Theming | `ui/theme/Theme.kt` (Catppuccin palettes, accents, shapes) |
| SMB access and loaders | `data/smb/`, `data/media/` (thumbnail, full image, EXIF) |
| Offline data | `data/offline/`, `data/db/OfflineEntryEntity.kt`, `data/db/WorkspaceDao.kt` |
| Review state | `data/repo/PhotoStore.kt`, `data/db/PhotoEntity.kt` |
| Backup/restore | `data/backup/ConfigBackup.kt`, `data/settings/SettingsRepository.kt` |
| App container | `AppContainer.kt` |

### Current feature summary

- Multiple SMB shares with individual credentials, recursive folder browsing,
  sorting, archive with divider/hiding.
- Thumbnail grid using embedded JPEG previews; cached previews keep folders
  fast after first visit.
- Grid modes: 2–5 columns (pinch to change), square, 3:2, whole-photo,
  mixed-orientation masonry.
- Folder covers, recent folders, pinned folders, archive housekeeping,
  offline shelf on home.
- Offline folders store a local photo manifest (`offline_entries`), so
  browsing works without LAN; existing downloads fall back to the EXIF index.
- Full-screen viewer with pinch/double-tap zoom, pan, immersive chrome toggle,
  EXIF strip, filmstrip.
- Compare mode with synced zoom and independent per-photo pan.
- Keeper/reject ratings, multi-select, export originals through SAF, share
  originals to Snapseed with metadata intact.
- Storage screen with per-part cache deletion.
- Settings backup/restore as JSON (preferences, shares without passwords,
  ratings, covers, recents).
- Catppuccin theming: Latte/Mocha follow-system, Macchiato, Frappé, nine
  accents, adaptive icon, splash colors.

### Known housekeeping issues already visible in the code/docs

- `README.md` still claims a “gallery scrollbar”; the draggable scrollbar was
  removed in v0.17. Update the wording (jump-to-group remains).
- In `SettingsScreen`, the **Storage** row still uses a “Download” icon. Use a
  storage/database icon so it cannot be confused with offline downloads.
- `SharesScreen` and `ArchiveScreen` contain small inconsistencies in chip
  wording (`Offline available`, `offline`, `Previews · N`). Standardize one
  chip component and one string set.
- The offline shelf only shows completed (`DONE`) folders. A folder that is
  currently downloading is invisible until it finishes; it would be more
  useful to show it with progress and let the user jump to it.
- Offline fallback currently uses `photo_exif` as a legacy manifest. That is
  fragile if the user clears the EXIF index; a proper manifest already exists,
  so any new offline feature should always write/read `offline_entries` first.
- Backups intentionally omit share passwords. This is documented, but restore
  on a new device requires re-entering passwords. A future backup v2 with
  optional passphrase encryption would close this gap before any package-id
  migration.
- The icon is now a stylized Catppuccin mesh sieve. Do not redesign it again
  unless the user asks; only minor polish is acceptable.

---

# Part I — UI/UX improvements

The app already has a lot of functionality, but several screens still feel
like an engineering tool rather than a polished product. The next agent should
treat the following as the main design workstream.

## A. Home screen (`ui/shares/SharesScreen.kt`)

### Current pain points
- The screen is a long list of similar rows: Recent, Offline available,
  Pinned, Shares. Nothing tells a returning user where to continue.
- Share rows and folder rows still read like settings items, not photo
  destinations.
- Offline state is shown as small text; the important information (previews
  vs originals, size, progress) is easy to miss.
- Storage and Settings icons sit in the top bar, but there is no global sense
  of “how much is on the device”.

### Recommended redesign
1. Add a **“Continue” hero card** at the top:
   - large cover thumbnail of the most recently opened folder,
   - folder name and share name,
   - chips: photo count, offline state, last opened time,
   - one tap opens that folder.
2. Convert Recent / Offline / Pinned sections into **cover cards**, not list
   rows. Cards should be horizontal, 4:3 or 16:10 cover images with a compact
   text overlay or caption underneath.
3. Keep a **single folder-card component** reused for recent, offline, pinned
   and archive rows. It should accept:
   - cover image or fallback tile,
   - title,
   - share label,
   - status chips (offline mode, size/count, progress ring, archived),
   - click and long-press actions.
4. Add a small **device usage summary** row or chip (for example
   `1.8 GB offline · 420 MB cache`) that opens the Storage screen.
5. Standardize section headers:
   - “Continue” (optional, if implemented),
   - “Offline available”,
   - “Recent folders”,
   - “Pinned folders”,
   - “SMB shares”.
6. Add friendly empty states:
   - no shares yet → existing empty state is fine, but restyle in
     Catppuccin with a short first-run hint,
   - no offline folders → “Save a folder for offline use from its menu”,
   - no recents/pins → hide rather than show empty headers.
7. If the folder is currently downloading, show a progress ring on its card
   and allow opening it immediately.

### Acceptance criteria
- A returning user can identify the last folder they worked on in one glance
  and open it with one tap.
- No two sections use different visual languages for the same concept.
- Every offline folder is reachable from home without navigating into the
  share tree.
- All rows/cards meet 48 dp touch targets and have content descriptions.

## B. Gallery / folder browser (`ui/browser/BrowserScreen.kt`)

### Current pain points
- The top area is still a stack of separate controls: breadcrumb line, filter
  chips, then folder rows, then a photo header. On large folders this wastes
  vertical space before the first photo.
- Folder rows are long and textual; offline/archive/index information is
  crammed into a single supporting line.
- The “Organize” options live in a bottom sheet, which is good, but there is
  no single visible summary of the current view (sort, group, columns).
- Loading is a lone spinner; after v0.17 the folder-back position is restored,
  but the initial load still feels like a hard cut.
- Archive divider exists, but archived rows are only visually separated by
  text; there is no way to jump directly to an archived folder from the
  current screen.
- Selection bars are functional but dense; on small screens the four
  photo-selection actions (keeper, reject, export, compare) can feel cramped.

### Recommended redesign
1. Introduce a **compact sticky header**:
   - current folder title and breadcrumb in one row,
   - filter chips and a small “view” summary chip,
   - collapse to a single line while scrolling and expand at rest.
2. Use **cover tiles for folders** in the browser as well:
   - 56–64 dp cover with the folder name beside it,
   - status chips instead of long supporting text.
3. Add **pull-to-refresh** to the grid. Refresh currently lives in the
   overflow menu; a pull gesture matches Android expectations.
4. Add **skeleton loading**:
   - show a grid of placeholder tiles with a subtle shimmer while a folder
     listing loads,
   - preserve the existing scroll restoration logic.
5. Standardize a **StatusChip** component:
   - offline previews / originals,
   - downloading progress,
   - indexed / not indexed,
   - archived.
6. Improve the **archive divider**:
   - small label plus divider is already there,
   - add an optional “Archived (N)” chip and a jump button on large screens.
7. Improve selection ergonomics:
   - keep the existing selection top bar,
   - in photo selection mode, show a bottom bar with icon + label actions
     and move destructive/rare actions (export, compare) into an overflow if
     the bar becomes too crowded on narrow screens.
8. Consider a **search field** in the sticky header:
   - filename search within the current folder,
   - when the folder is indexed, allow filtering by EXIF value
     (ISO, lens, date).
9. Keep group headers compact and show a small group thumbnail or count; the
   jump-to-group sheet already exists and should remain the primary navigation
   aid for grouped folders.

### Acceptance criteria
- First photo is visible without scrolling on a typical phone.
- The user can see at a glance which filter, sort, grouping and column mode
  are active.
- Loading a folder never feels like a hard reset: skeletons + scroll
  restoration should make it feel continuous.
- No row uses more than two lines of text.

## C. Viewer (`ui/viewer/PhotoViewer.kt`)

### Current pain points
- Opening a photo is a hard cut; there is no transition from the grid tile.
- Chrome show/hide is instant; no fade animation.
- The filmstrip is always visible while chrome is shown, even when the user
  only wants to inspect one photo.
- The EXIF strip is good, but full EXIF still opens a separate sheet and there
  is no quick “map” affordance for GPS photos.
- The viewer is usable but visually sparse: black background, white text, no
  status/quality hints when an offline preview is being shown instead of a
  full image.

### Recommended improvements
1. **Shared-element transition** from grid tile to viewer. If shared elements
   are too complex, at least animate scale/fade so opening feels intentional.
2. Animate chrome show/hide with a short fade/slide; keep the tap-to-toggle
   behavior.
3. Make the filmstrip **collapsible**:
   - hide it by default when only one or two photos are in the folder,
   - show it when the user swipes or taps the counter,
   - auto-hide in immersive mode (already true).
4. Add a small **offline/preview badge** when the full image could not be
   loaded and the cached preview is being shown:
   - text: “offline preview”,
   - explain why zoom quality is lower than usual.
5. Add a **swipe-down-to-dismiss** gesture with a translate/scale animation.
   Keep the existing back handling; do not make dismissal accidental during
   pan/zoom.
6. Consider a **zoom factor indicator** while pinching (for example “2.4×”)
   that fades out after the gesture ends.
7. Make the EXIF sheet richer:
   - show a small map link (“Open coordinates”) when GPS exists,
   - add file size and folder,
   - use the same EXIF formatting helpers as the strip.
8. Support **long-press on the photo** for a quick context menu:
   - set as folder cover,
   - share,
   - rate keeper/reject,
   - show info.
9. Ensure `LocalHapticFeedback` is used consistently on rating, zoom snap,
   selection and cover actions.

### Acceptance criteria
- Opening and closing the viewer feels smooth on a mid-range phone.
- The user can always tell whether they are looking at a full image or a
  lower-quality offline preview.
- Filmstrip never covers the rating actions.
- No gesture conflicts between pager swipes, pan and tap-to-toggle.

## D. Compare mode (`ui/viewer/PhotoCompare.kt`)

### Current state
- 2–4 selected photos are shown in a two-column layout.
- Zoom is synchronized; pan is independent per photo.
- Each pane clips its own image, so photos do not overlap.

### Remaining problems
- There is no way to toggle between **synced pan** and **independent pan**.
- For 3 or 4 photos, the current chunked layout leaves an odd half-empty row
  for 3 photos; it does not use screen space well.
- Full-size images for four photos can use a lot of memory on low-end devices.
- There is no EXIF information in compare mode, even though comparing shots
  usually means comparing exposure/lens data.

### Recommended improvements
1. Add a **“link pan” toggle**:
   - linked mode pans all photos together (useful for direct pixel
     comparison),
   - unlinked mode keeps today’s independent pan,
   - remember the last mode per session.
2. Improve layouts:
   - 2 photos → side by side,
   - 3 photos → 2 on top, 1 spanning bottom, or 3 columns on tablets,
   - 4 photos → 2×2,
   - tablets/landscape → up to 4 columns.
3. Add per-pane **EXIF chips** (ISO, aperture, shutter, focal length) below or
   above each photo.
4. Add an optional **blink/A-B mode** for two photos: a large single pane with
   a toggle button or tap-to-swap animation.
5. Use downsampled images for compare tiles by default:
   - 2048 px is enough for phones,
   - only load full resolution when the user zooms in beyond a threshold.
6. Show rating state more visibly in each pane; consider a combined
   “apply keeper to A” / “apply keeper to B” action row.

### Acceptance criteria
- Compare works with 2, 3 and 4 photos without wasted space.
- Memory usage stays reasonable on a mid-range phone with four 20 MP JPEGs.
- The user can choose between linked and independent panning in one tap.
- Ratings from compare mode immediately update the grid state.

## E. Settings, Storage, Archive and Backup

### Settings (`ui/settings/SettingsScreen.kt`)
- Replace the Download icon on the Storage row with a storage/database icon.
- Add short descriptions under Backup & restore, not only titles.
- Consider a **theme preview card**: small Latte/Mocha/Macchiato/Frappé swatch
  row with the selected accent applied, so users can see the theme before
  choosing.
- Add a “Reset app data” section with clear consequences, or at least link to
  the existing Storage screen; do not hide destructive actions in Settings.

### Storage (`ui/storage/StorageScreen.kt`)
- Convert the list into a **dashboard**:
  - a stacked usage bar by category (thumbnails, full images, shares, offline
    originals, database),
  - cards with icon, size, file count and a delete action,
  - an “Offline folders” list with covers and a per-folder delete button.
- Add optional **automatic cleanup**:
  - “Keep cache under N GB”,
  - evict oldest thumbnails first,
  - never delete offline originals automatically.
- Add a progress state while deleting large folders; the current linear
  indicator is easy to miss.

### Archive (`ui/archive/ArchiveScreen.kt`)
- Consider promoting Archived folders out of Settings into the home screen
  overflow/menu once the home redesign lands.
- Add search/filter by share and folder name.
- Add a “jump to parent folder” action in addition to opening the folder.

### Backup/restore (`data/backup/ConfigBackup.kt`)
- Add a **backup v2**:
  - version the file (already version 1),
  - optional passphrase encryption for share passwords using AES-GCM with a
    key derived via PBKDF2,
  - a “include passwords” toggle in the export dialog,
  - a dry-run summary before restore (“2 shares, 1 420 ratings, 8 covers”).
- Add a file integrity checksum (`SHA-256`) and validate on import.
- Keep the current no-password export as the safe default.
- This is the prerequisite for a possible future application-id migration to
  `org.pianojockl.sift`.

### Acceptance criteria
- No icon in Settings duplicates a different concept.
- Storage usage is understandable without reading numbers twice.
- Restore never silently overwrites data without a confirmation that states
  exactly what will change.

## F. Design system, motion and accessibility

### Theme
- `ui/theme/Theme.kt` already contains the Catppuccin palettes and Material 3
  color mapping. Improve it by:
  - adding a formal **typography scale** (optionally bundle a clean open font
    such as Plus Jakarta Sans or Inter for headings; keep system fonts for
    body),
  - documenting which Catppuccin colors map to which Material roles,
  - adding a small `SiftSemanticColors` usage guide (keeper = Yellow, reject =
    Red, offline-done = Green).
- Keep the viewer black/white on purpose; it is a photo surface, not a themed
  screen.

### Motion
- Use consistent durations:
  - 150–200 ms for fades,
  - 220–280 ms for sheets and viewer transitions.
- Prefer spring/spec-based animation for press and selection.
- Add subtle motion to:
  - viewer open/close,
  - chrome show/hide,
  - sheet enter/exit,
  - filter chip changes.

### Accessibility
- Audit every icon-only control for content descriptions.
- Ensure all touch targets are at least 48 dp.
- Verify Catppuccin text contrast for all accents in both Latte and Mocha.
- Support large font scaling; no fixed-height rows containing text.
- Add a short first-run onboarding sheet:
  1. long-press to select,
  2. filter chips,
  3. offline copies,
  4. backup location.
- Respect reduced-motion settings if animations become prominent.

---

# Part II — Feature backlog

The following features are ordered by value to the intended workflow. Treat
P0 as the next release, P1 as the following one or two releases, and P2/P3 as
optional polish or v1.x ideas.

## P0 — Next release (suggested v0.19.0)

1. **Home screen card redesign + Continue hero card**
   - Files: `ui/shares/SharesScreen.kt`, `SharesViewModel.kt`.
   - Implement the shared `FolderCard` component described in Part I.A.
   - Add “Continue reviewing” as the first item, using the most recent folder.

2. **Gallery sticky header and folder cover tiles**
   - Files: `ui/browser/BrowserScreen.kt`.
   - Compact header, folder rows with covers, status chips.
   - Preserve scroll restoration and selection behavior.

3. **Skeleton loading for folders**
   - Replace the lone spinner with a grid of shimmer placeholders.
   - Keep `state.loading` semantics and never block scroll restoration.

4. **Viewer transitions and chrome animation**
   - Animated open/close, fade for chrome, collapsible filmstrip.
   - Offline-preview badge when the full image is unavailable.

5. **Settings icon and copy cleanup**
   - Fix the storage icon.
   - Remove the stale “gallery scrollbar” README claim.
   - Standardize offline chip wording.

6. **Minor bug/UX audit**
   - Verify viewer return scroll positions the photo near the viewport rather
     than jumping to the top of the grid.
   - Show in-progress offline folders on the home shelf with a progress ring.
   - Ensure backup errors show a readable message, not just “failed”.

## P1 — High-value features (v0.20.0 / v0.21.0)

1. **In-folder search**
   - Filename search in the current folder.
   - If the folder is indexed, add EXIF search chips:
     - ISO range,
     - lens,
     - focal length,
     - date.
   - Suggested file: `ui/browser/SearchSheet.kt`; integrate into the sticky
     header or an `Organize` sheet tab.
   - Search should work offline when the folder manifest and EXIF index are
     present.

2. **Offline download manager**
   - A dedicated screen/sheet showing all offline folders:
     - queued / downloading / done / failed,
     - progress, mode, size,
     - pause/resume/cancel/remove.
   - Uses the existing `OfflineFolderWorker` and `OfflineFolderEntity`.
   - Add an Android notification for long-running downloads.
   - Accept partial resume: keep already downloaded originals and skip them on
     retry (the worker already skips matching file sizes).

3. **Recursive offline downloads**
   - Current downloads cover only the direct photos of one folder.
   - Add an optional “include subfolders” mode:
     - store entries per subfolder,
     - show a tree or list in the offline manager,
     - respect a size warning/limit.
   - This is a large feature; design the manifest and cancellation behavior
     first.

4. **Smart lists / collections**
   - Home screen shortcuts such as:
     - “Keepers in <share>”,
     - “Rejected”,
     - “Recently added” (requires capture date index).
   - These can be implemented as saved filters over the existing Room data,
     not as new storage models.
   - Keep the primary workflow unchanged; smart lists are secondary entries.

5. **Compare upgrades**
   - linked/independent pan toggle,
   - EXIF chips per pane,
   - blink/A-B mode for two photos,
   - responsive 3/4-photo layout.

6. **Backup v2**
   - Optional encrypted passwords,
   - dry-run restore summary,
   - checksum validation,
   - prepare for a potential application-id migration at v1.0.

7. **Storage policy**
   - “Keep thumbnails under N GB”,
   - LRU eviction,
   - never touch offline originals,
   - expose the policy in the Storage screen.

## P2 — Worth doing after the core is polished

1. **Slideshow / presentation mode**
   - full-screen auto-advance with optional EXIF overlay,
   - useful for showing keepers to family/friends,
   - can reuse the viewer with a timer and immersive chrome.

2. **Session summary**
   - after leaving a folder or ending a selection, show a small non-intrusive
     summary:
     “23 keepers · 9 rejects · 142 reviewed”.
   - Store nothing new; compute from current ratings.

3. **Per-folder view memory**
   - Remember sort order, grouping, columns and thumbnail shape per folder
     instead of globally.
   - Keep the global setting as the default for new folders.

4. **Improved group navigation**
   - group headers with photo counts and “select group” action,
   - long-press a group header to rate/export the whole group.

5. **Folder cover improvements**
   - automatic cover from the most recently viewed photo if the user has not
     chosen one,
   - cover picker pagination for very large folders,
   - optional cover for the share root.

6. **Photo metadata extras**
   - GPS “open in maps” action,
   - histogram overlay (optional),
   - side-by-side EXIF comparison in compare mode.

7. **Tablet and landscape layouts**
   - two-pane browsing: folder list on the left, grid on the right,
   - compare mode with up to four columns,
   - settings as a two-pane layout on wide screens.

8. **Performance hardening**
   - limit concurrent full-image loads,
   - cancel stale loads when the viewer pages quickly,
   - measure startup time and first-folder paint,
   - add a debug logging switch for SMB timings.

9. **Onboarding and help**
   - first-run sheet explaining selection, filters, offline and backup,
   - a short “What’s new” dialog after updates.

## P3 — Optional / long-term

1. **Release engineering**
   - add a release build (R8/minify) once the feature set is stable,
   - screenshot/UI tests,
   - an F-Droid or Play listing if the user ever wants public distribution.
2. **Application-id migration**
   - only after backup v2 with encrypted passwords exists,
   - provide an in-app migration path and explicit warning.
3. **NEF/raw preview support**
   - only if the user asks; it changes the data model and performance budget.
4. **Multi-user or multi-device sync**
   - not requested; likely unnecessary for a home workflow.

---

# Part III — Suggested release plan

## v0.19.0 — “Feels like a product”
Goal: UI overhaul without new storage/schema changes.

1. Home card redesign + Continue hero.
2. Shared `FolderCard` / `StatusChip` components.
3. Gallery sticky header and folder cover tiles.
4. Skeleton loading.
5. Viewer transitions, chrome animation, collapsible filmstrip,
   offline-preview badge.
6. Settings icon fix and copy cleanup.
7. Accessibility and content-description audit.

Expected size: medium-large UI change, no Room migration.

## v0.20.0 — “Power tools”
Goal: add the features that make culling faster.

1. In-folder filename and EXIF search.
2. Compare upgrades (linked pan, EXIF chips, blink mode).
3. Offline manager with progress and notifications.
4. In-progress offline folders on the home shelf.
5. Session summary.

Expected size: medium; likely new composables and a small ViewModel per
feature.

## v0.21.0 — “Offline, seriously”
Goal: make offline a first-class feature.

1. Recursive offline downloads.
2. Storage policy / automatic thumbnail eviction.
3. Offline manifest hardening:
   - never rely on `photo_exif` as a manifest,
   - verify offline folders after cache clears,
   - provide a “repair offline folder” action that re-downloads only missing
     items.
4. Optional: smart lists.

Expected size: large; new worker behavior and possibly schema changes.

## v1.0 — “Ship it”
Goal: stability, backup safety, final polish.

1. Backup v2 with optional encrypted passwords and restore dry-run.
2. Full accessibility pass.
3. Performance pass on a large library (tens of thousands of photos).
4. README and onboarding finalized.
5. Decide whether to migrate the application id to `org.pianojockl.sift`.
   Do not do this before backup v2 exists.

---

# Part IV — Technical notes and pitfalls

## SMB and offline
- jcifs-ng requires trailing slashes on directory URLs; keep the existing
  helpers.
- Thumbnail cache keys include size/mtime and a generation suffix. If the
  preview generation changes, bump the suffix rather than reusing keys.
- Offline originals live under `files/offline/<shareId>/<folderHash>/`.
- `OfflineFiles.original()` only accepts files whose size matches the
  manifest; do not weaken that check.
- The worker currently lists only direct photos. Any recursive offline feature
  must decide how to represent subfolders in `offline_entries`.
- Previews-only offline folders intentionally cannot share/export originals;
  keep UI copy honest about that.

## Room
- Current schema version is 6 (`photoz.db`). Add proper migrations; do not use
  `fallbackToDestructiveMigration`.
- New entities must be added to `PhotozDatabase` and `AppContainer`.
- Keep `photo_exif` as a derived cache; do not build features that break when
  it is cleared.

## Compose
- `LazyVerticalStaggeredGrid` had an upstream crash
  (“Negative lanes are not supported”); the cache window is disabled. Do not
  re-enable it without testing large folders.
- `combinedClickable` requires `ExperimentalFoundationApi`; the opt-in is at
  file level in `BrowserScreen.kt`.
- Pointer gesture scopes are restricted; avoid suspend calls inside
  `awaitEachGesture` blocks.
- Keep gesture state outside restricted pointer scopes when animation is
  needed.

## DataStore
- Settings, archived folders and recent folders use DataStore.
- Backups serialize these structures; keep the JSON format stable and versioned.
- Do not store passwords in DataStore; the existing credential cipher handles
  them.

## Release checklist
1. Update `README.md` feature list and install command version.
2. Bump `versionCode` and `versionName`.
3. Commit, push, watch CI.
4. Tag, push, verify release APK.
5. On the device, install over the previous build and smoke-test:
   - home → folder,
   - viewer → rate → back,
   - offline folder in airplane mode,
   - backup export/import.

---

# Part V — Quick task list for the next agent

If unsure where to start, do these in order:

1. Fix the Settings storage icon and stale README scrollbar wording.
2. Implement `FolderCard` + `StatusChip` components.
3. Redesign the home screen around those components, including a Continue
   hero card.
4. Redesign gallery folder rows and the sticky header.
5. Add skeleton loading.
6. Animate viewer open/close and chrome transitions.
7. Add the offline-preview badge and collapsible filmstrip.
8. Add in-progress offline folders to the home shelf.
9. Add filename search in the folder header.
10. Add compare linked-pan toggle and EXIF chips.
11. Build the offline download manager sheet.
12. Implement backup v2 with optional encrypted passwords.
13. Only then consider the v1.0 package-id migration.
