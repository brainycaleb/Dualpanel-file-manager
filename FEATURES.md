# PaneVault (`com.aistudio.panevault.xktqrm`) — Functions & Capabilities

**PaneVault** (v4.0) is a dual-pane Android file manager, archive workstation, multimedia suite, remote storage client, and developer utility built with Kotlin and Jetpack Compose (Material Design 3). It is optimized for small screens, standard phones, foldables, flips, tablets, ChromeOS, and Android Desktop (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`).

---

## 1. Dual-Pane File Management, Tabs & Navigation
- **Three Layout Modes:**
  - **Vertical Split** (side-by-side dual panes with draggable split divider)
  - **Horizontal Split** (top/bottom dual panes with draggable split divider)
  - **Single Expanded** (focused single pane with instant switching)
- **Three Per-Pane View Modes:**
  - **Tree View** (hierarchical expandable folder & archive tree with guide lines, active working-folder highlights, and drive space bars)
  - **List View** (compact file rows with metadata, permissions, and timestamps)
  - **Grid View** (card grid with thumbnails and quick badges)
- **Browser-Style Folder Tabs:**
  - Independent tab strips inside both panes (`+` to open a tab, tap to switch, close button per tab)
  - Toggleable in Settings for a minimal chrome setup
- **Pinned Bookmarks:**
  - One-tap pin/unpin for the active folder in either pane
  - Accessible directly from the Command Palette and storage shortcuts with atomic JSON persistence
- **Multi-Backend Storage Access:**
  - **Local / Internal Storage** (`MANAGE_EXTERNAL_STORAGE` + scoped workspace sandbox)
  - **Storage Access Framework (SAF)** with persistent folder mounting, USB/external drive detection (`StorageVolumeMonitor`), and an `Android/data` SAF mounting shortcut
  - **Root Mode (`su`)** with automatic root binary detection (`RootShellManager`) and elevated read/write/shell execution
- **Navigation, Highlighting & Inline High-Density Info:**
  - Clickable breadcrumb path segments, back-stack history, parent-directory Up button, and quick pane swap / path sync
  - **Right-to-Left Swipe Back:** Swipe from right to left anywhere inside Tree, List, or Grid views to revert cleanly to the previous folder, using width-scaled swipe thresholds for comfortable one-handed control on both compact and wide panes
  - **Single-Pane Quick Switcher:** One-tap `Pane A | Pane B | QuickFlip` switcher bar whenever dual-pane collapses to a single focused pane
  - Clear working-folder highlight across browsing views so current location and selection remain obvious
  - **Inline High-Density Information Toggle:** Precision micro-toggle before every storage drive, folder, and file across Tree, List, Grid, and Storage Locations that slides down a compact monospace strip directly underneath displaying size, modification date, permissions, file type, `SHA-256`, and `MD5` checksums (with tap-to-copy hashes)
  - Multi-select, Select All, range selection (`Shift+Click`), toggle selection (`Ctrl/Cmd+Click`), and drag-and-drop between panes or from external desktop windows
  - Sorting by **Name**, **Size**, **Date**, or **Type** (ascending/descending), hidden-file toggle, and inline quick filter search
- **Anchored Context Menu:**
  - Compact floating popup anchored near the pointer right-click or touch long-press position with screen-edge clamping
  - Quick command ribbon (Open, Copy, Cut, Paste, Rename, Share, Delete) plus automatic **View or Edit as Text** action for files with no extension or uncommon extensions, and collapsible submenus (**View As ▸**, **Create Here ▸**, **Archive & ISO Options ▸**, **Pane Tools ▸**)

---

## 2. Foldable, Flip, Small-Screen & Multi-Form-Factor Optimization
- **Live Hardware Posture Detection (`FoldableSupport`):**
  - Uses Jetpack WindowManager (`WindowInfoTracker` + `FoldingFeature`) to react instantaneously when devices fold, unfold, or rotate without losing pane state
  - Displays a tappable posture badge pill (**`BOOK`**, **`FLEX`**, **`DUAL`**, **`DUAL-H`**, **`COVER`**) to toggle automatic posture adaptation on or off at any time
- **Book Posture (Foldable Half-Opened Vertical Hinge):**
  - Automatically switches to **Vertical Split**, snaps the pane divider directly onto the physical hinge axis, widens the hinge gutter (`16.dp`–`48.dp`), highlights the crease seam, and locks dragging while hinge-snapped
- **Tabletop / Flex Mode (Foldable & Flip Half-Opened Horizontal Hinge):**
  - **Dual-Pane Workspace:** Automatically switches to **Horizontal Split** aligned with the horizontal fold crease
  - **Video Player Flex Mode:** Automatically docks the video surface into the top half above the crease and pins a hands-free transport control deck (`FLEX MODE • HANDS-FREE DECK`) in the bottom half with hinge-safe padding
- **Flip Cover Screen & Small-Screen Responsiveness:**
  - Detects compact outer displays, narrow phones (`widthDp < 400dp` / `< 350dp`), and short viewports (`heightDp < 600dp`), automatically collapsing side-by-side `Vertical Split` below `340dp` into **Single Expanded** with a 1-tap `Pane A | Pane B | QuickFlip` bar while preserving `Horizontal Split`
  - Adapts the top Commander Bar, per-pane headers, text editor toolbar, and bottom `TransferActionBar` into priority actions + `MoreVert` overflow menus while maintaining `48.dp` accessible touch targets
  - Scales grid tile minimum widths dynamically (`64.dp`–`108.dp`), tightens Tree/List row indents, overlays inline telemetry toggles inside compact grid thumbnails, and hides non-essential HUD/footer strips on short screens
  - Adapts **Music Player** (bounded artwork sizing + scrollable short-screen layout), **Video Player** (5-button compact transport + overflow top menu + audio/loop utility chips), **Music & Video Libraries** (compact cards with overflow actions), and **Settings** (tighter compact margins)
- **Display Cutout & Two-Pane Adaptive Settings:**
  - Applies horizontal `WindowInsets.displayCutout` padding across the main workspace
  - **Settings** expands into a side-by-side category rail (`210.dp`) + hinge-safe gap + detail view on unfolded foldables, tablets, and Book posture

---

## 3. Seamless Archive & Disk Image Workstation
- **Virtual Folder Browsing Inside Archives:**
  - Open and browse directly inside archives and disk images (`<archive>!/<subpath>`) inline across **Tree**, **List**, and **Grid** views instead of forcing a separate popup
  - Copy/move files into and out of archives, create folders/files inside archives, rename, delete, and edit archived files seamlessly (read-only containers offer sibling `.zip` conversion on edit)
- **Supported Formats:**
  - **Archive + Compression:** `.zip`, `.zipx`, `.7z`, `.tar.gz` / `.tgz`, `.tar.bz2` / `.tbz` / `.tbz2`, `.tar.xz` / `.txz`, `.tar.lzma` / `.tlz`, `.rar`, `.jar`, `.war`, `.ear`, `.cbz`, `.cbr`, `.epub`, `.pvaddon`, `.pvtheme`
  - **Archival Containers (No Compression):** `.tar`, `.zip` (Store), `.iso` (ISO-9660), `.img` (FAT12/FAT16/FAT32 disk images), `.cpio`, `.ar`, `.deb`
  - **Single-Stream Compression:** `.gz` / `.gzip`, `.bz2` / `.bzip2`, `.xz`, `.lzma`, `.br` (Brotli), `.z` / `.tar.z`, `.lz4` / `.tar.lz4`, `.sz` / `.snappy` / `.tar.sz`
- **Archive Studio Tools:**
  - **Create Archives:** Compression presets (`Store` through `Ultra`), format switching, optional password encryption (`AES-256` / `ZipCrypto` for ZIP; password support for 7z), and `.sha256` checksum sidecar generation
  - **Split Archives:** Create and extract multi-volume archives (native ZIP `.z01`/`.zip` splits, generic numeric `.001`/`.002` splits, and RAR `.partN` extraction)
  - **Inspect, Edit & Convert:** View entry table, ratios, CRC/encryption flags, add/remove entries, or convert between container formats
  - **Test & Repair Damaged Archives:** Integrity checker (`ArchiveRepairEngine`) and recovery builder capable of salvaging intact and partial entries from corrupt ZIP/stream containers

---

## 4. Workspace Utilities, Command Palette, Recycle Bin & Analysis Tools
- **Command Palette (`Ctrl+Shift+P` / Top Bar):**
  - Fast fuzzy action launcher across storage tools, bookmarks, folder tabs, media libraries, remote storage, layout cycling, Theme Studio, and Settings — dynamically respects disabled Feature Toggles
- **Local Recycle Bin (`RecycleBinSheet`):**
  - Safe soft-delete with one-tap restore to original path, individual permanent delete, or Empty Trash
  - Enforces canonical containment checks and blocks self-trashing the Recycle Bin directory or its descendants
- **Unified Create Dialog (`CreateItemDialog`):**
  - Create **New Folders**, **New Text/Code Files** (with preset extensions like `.txt`, `.md`, `.json`, `.kt`, `.py`, `.sh`, `.lrc`), or **New Empty/Seeded Archives & ISOs** in the active folder or inside virtual archives
- **Disk Map Space Analyzer (`DiskMapSheet`):**
  - Interactive proportional treemap canvas with category color-coding, category filter chips, recursive folder drill-down, sorted size breakdown, and direct item actions
- **Advanced Search (`AdvancedSearchSheet`):**
  - Recursive search across the active directory, mounted drive, or virtual archive
  - Supports **Regex** matching, **Search Inside Text Files**, category filters, minimum file size filters, modified date windows, and hidden/folder toggles
- **Duplicate Finder & Fixer (`DuplicateFinderSheet`):**
  - 3-stage scanner (file size bucketing → partial head/mid/tail hash → full `SHA-256` verification) with symlink-loop protection
  - Grouped duplicate sets with wasted-space totals, smart selection presets (**Keep Oldest**, **Keep Newest**, **Keep Shortest Path**, **Clear**), **Quarantine** to `Workspace/DuplicateQuarantine`, and confirmed permanent deletion
- **Advanced File & Folder Properties (`FilePropertiesSheet`):**
  - Displays permissions, owner, symlink status, binary **Magic Signature** detection, `CRC-32`, `MD5`, `SHA-1`, and `SHA-256` hashes, hex header preview, and recursive folder breakdowns with one-tap **Edit in Hex** and **Browse Archive** actions
- **"View or Edit as Text" & "View As…" Override (`OpenAsMode`):**
  - Surfaces a direct **View or Edit as Text** operation in the file menu whenever a file has no extension or an uncommon/unrecognized extension
  - Force-open any file as **Text / Source Code**, **Hex Binary Editor**, **Archive Container**, **Image Viewer**, **Video Player**, **Audio Player**, **PDF Document**, **Android Package**, or **Open With System App**

---

## 5. Remote Storage (WebDAV & FTP)
- **Built-In Remote Connections (`RemoteConnectionsSheet`, `RemoteStorageClient`):**
  - Save and manage **WebDAV / WebDAVS** and **FTP (passive)** profiles with atomic JSON persistence
  - **Session-Only Passwords:** Passwords are held only in memory for the active session and never written to disk
- **Protocol Capabilities:**
  - Raw HTTP/1.1 socket & TLS client supporting `PROPFIND`, `MKCOL`, `GET`, `PUT`, and `DELETE` with SNI/hostname verification, chunked transfer decoding, and safe redirect handling
  - Upload the selected local file from the active pane, browse remote directories, create remote folders, delete items, and download safely into the active local directory

---

## 6. Background Operations, Queue & Diagnostics
- **Interactive Operation Progress Dialog & Background Pill:**
  - Every file operation displays a progress menu with **Hide to Background**, **Pause / Resume**, and **Cancel** controls
  - Hiding collapses work into a non-blocking floating pill (`BackgroundProgressPill`) so browsing continues uninterrupted
- **Operation Queue & Diagnostics Center (`OperationCenterSheet`, `OperationQueueManager`):**
  - Live queue tracker for active, paused, completed, failed, and cancelled jobs with per-job Pause/Resume/Cancel controls and clear-finished cleanup
  - Diagnostic operation log with timestamps and status reporting
- **Foreground Transfer Service (`FileOperationService`):**
  - Android `dataSync` foreground service keeping long transfers alive in the background with notification **Pause / Resume** and **Cancel** actions, plus Android 12+ startup fallback safety

---

## 7. Text, Code & Paged Hex Editing
- **Multi-Tab Text & Code Editor (`NotepadEditorViewer`):**
  - Multi-tab editing with dirty-state indicators, read-only lock detection, line numbers, word wrap toggle, and `LF` / `CRLF` line-ending toggling
  - Syntax highlighting (`TextEditorSyntax`) across common languages/configs (Kotlin, Java, Python, JS/TS, JSON, XML/HTML, Markdown, Shell, SQL, INI/YAML/TOML, etc.)
  - Find & Replace, Go to Line, Undo/Redo stack, pinch-to-zoom & toolbar font zoom, and hardware keyboard shortcuts (`Ctrl+S`, `Ctrl+Z`, `Ctrl+Y`, `Ctrl+F`, `Ctrl+G`)
- **64 KiB Paged Random-Access Binary Hex Editor (`HexEditorViewer`):**
  - Loads large files in **64 KiB** random-access windows (`RandomAccessFile`) for smooth editing without exhausting memory
  - Adaptive 8 or 16 bytes-per-row Hex + ASCII offset grid, **Overwrite** and **Insert** edit modes, interactive Hex Nibble Keypad (`0–F`, `INS+`, `DEL`), ASCII/UTF-8 byte writer, and hardware hex key input
  - Live **Data Inspector** (`Off`, `Hex`, `U8`, `Bin`, `I16`, `I32`, `F32`), Hex or ASCII byte search, **Go to Offset** (`0x...`), Undo/Redo, and save back to Local, SAF, Root, or Virtual Archive files

---

## 8. Built-In Multimedia Suite & System Integration
- **System Default Media Player Integration:**
  - Registered Android `VIEW` intent filters for `audio/*`, `video/*`, and `.m3u` / `.m3u8` playlists so PaneVault can act as a default music or video player
  - Optional automatic background storage scanning for music and video libraries
- **Full Theme Engine Integration Across Media Libraries & Players:**
  - **Music Library & Audio Player** (`MusicLibraryScreen`, `EnhancedAudioPlayer`) and **Video Library & Video Player** (`VideoLibrarySheet`, `EnhancedVideoPlayer`) honor active Theme Studio palettes, wallpapers (`ThemedWallpaperBackdrop`), glass card opacity & borders, custom corner radii, UI/monospace font families, and dedicated `musicPlayerAccent` / `videoControlsAccent` / `progressAccent` tokens with automatic foreground contrast
- **Music Player (`EnhancedAudioPlayer`, `MusicLibraryScreen`, `PaneVaultAudioService`):**
  - Background foreground-service playback with media session/notification controls and persistent mini-player bar
  - **Music Library:** Auto-scanned library with **Tracks**, **Albums**, **Artists**, **Folders**, **Favorites**, and **Playlists** (create, rename, reorder, import/export `.m3u`)
  - **10-Band Equalizer & DSP:** Built-in presets, preamp gain (`-12` to `+12 dB`), crossfade (`0–30s`), sleep timer, shuffle, repeat modes, and a dedicated enable/disable toggle in Settings
  - **Synchronized Lyrics:** Displays embedded/LRC synced lyrics with live line highlighting
- **Video Player (`EnhancedVideoPlayer`, `VideoLibrarySheet`):**
  - ExoPlayer-powered playback with auto-scanned Video Library (with real frame thumbnails), folder playlists, queue reordering, Picture-in-Picture (PiP), and **Tabletop / Flex Mode** split deck
  - **Refined Controls:** Screen keep-awake toggle, swipe gestures for seek / brightness / volume, touch lock, orientation & aspect-ratio cycling, playback speed (`0.25x`–`3.0x`), and A–B loop / trim range tools
  - **Tracks & Subtitles:** Select embedded audio and subtitle tracks, load external subtitles, and finely scale subtitle font size (`0.5x` to `3.0x`)
  - **Media Export / Transform Tools:** On-device Media3 trimming/transcoding support
- **Image, PDF & Lyric/Metadata Tools:**
  - **Image Gallery Viewer (`MultimediaViewers`):** Smooth double-tap zoom, pinch-to-zoom, pan, rotation, gallery swiping, and touch-and-hold quick actions menu
  - **PDF Document Viewer:** Multi-page `PdfRenderer` viewer with pinch-to-zoom scaling and page navigation
  - **Audio/Media Metadata & Lyric Editor (`MetadataEditorSheet`):** Edit ID3v2/EXIF tags (title, artist, album, genre, mood, BPM, year, comment, copyright) plus tap-to-timestamp **Sync Lyrics (`.lrc`) Editor** synced live with audio playback

---

## 9. Android Package & App Manager (`AppManagerSheet`)
- **APK & Split Bundle Support:**
  - Inspect metadata, permissions, version info, signing/package details, and install `.apk`, `.apkm`, `.xapk`, `.apks`, and `.aab` packages
- **Installed App Management:**
  - Browse and filter installed user/split apps, open Android App Info, uninstall packages, and clear app cache/data (when Root Mode is enabled)
  - **Export / Backup Installed Apps:** Export standard apps as `.apk` or bundle split-APK apps directly into `.apkm` or `.xapk` archives saved into the active pane

---

## 10. Settings, Feature Toggles, Theme Engine, Add-ons & Desktop Shortcuts
- **Adaptive Settings (`Windows11SettingsOverlay`):**
  - Organized across **Features**, **System**, **Display & Scale**, **Personalization**, **Workspace UI**, **Sound & Video**, **Storage**, **Apps & Packages**, **Privacy & Root**, and **About**
  - Independent scaling sliders for **UI Display Size** (`0.80x`–`1.45x`) and **File List Font Size** (`0.75x`–`1.60x`)
  - Workspace modularity toggles for top quick actions, HUD badges, path/breadcrumb bar, pane footer, mini-player bar, and bottom action bar (gesture-only mode)
- **Per-Feature Enable / Disable Toggles (`Features` Tab):**
  - Searchable catalog of **26 module toggles** plus **10-Band Equalizer**, allowing users to disable or re-enable every major subsystem independently (Dual Pane, Folder Tabs, Bookmarks, Recycle Bin, Drag & Drop, Desktop Shortcuts, Command Palette, Inline High-Density Info, Inline Archive Browse, Archive Studio, Disk Map, Advanced Search, Duplicate Finder, Hex Editor, Text Editor, PDF Viewer, Properties & Hashes, Music Library, Video Library, Image Gallery, App Manager, Add-ons, Remote Storage, Background Operations Service, Operation Queue, Theme Studio)
  - One-tap **Enable All** and **Core Only** presets immediately update menus, HUD actions, Command Palette entries, keyboard shortcuts, and ViewModel guards
- **Theme Studio (`ThemeStudioOverlay`):**
  - Create, import, export (`.pvtheme`), and live-preview custom color palettes covering workspace highlights, chrome glass opacity, HUD accents, tree lines, and custom UI/monospace fonts
- **Sandboxed Add-on System (`AddonManagerSheet` & `.pvaddon`):**
  - Install declarative ZIP add-on packages (executable binaries blocked) supporting `text_transform`, `file_report`, `batch_rename`, `generate_file`, `metadata_preset`, and `audio_eq_preset` actions
  - Pre-bundled starter packs: **Text Toolkit Pro**, **Audio Mastering Pack**, and **Vault Auditor**
- **Desktop, ChromeOS & x86_64 Ergonomics (`DesktopSupport`):**
  - Adaptive `NavigationRail` on expanded screens, mouse hover states & resize cursors, freeform window support, and comprehensive keyboard shortcuts (`Ctrl+Shift+P`, `F1`–`F11`, `Ctrl+A/C/X/V/F/R`, `Alt+Up`, `Del`, etc.)

---

## 11. Low-RAM Optimization, Reliability & Security Hardening
- **Low-RAM & Memory-Pressure Engineering:**
  - Configures Coil globally with `RGB_565` bitmap decoding, bounded decoder parallelism (`bitmapFactoryMaxParallelism(2)`), a `10%` heap memory-cache cap, and a `32 MiB` disk thumbnail cache
  - Responds to Android `onTrimMemory` callbacks (`MainActivity` + `FileManagerViewModel.trimMemory`) by clearing closed overlay datasets (libraries, Disk Map, search results, duplicate finder reports, recycle bin), trimming Coil's memory cache, and pruning unexpanded directory & inline telemetry caches while preserving open tabs and active pane state
- **Atomic Configuration Persistence:** Bookmark and remote connection JSON stores write to temporary files before atomic rename to prevent corruption on interrupted writes
- **Remote Protocol & XML Safety:** WebDAV XML parsing disables `DOCTYPE` and external entities (XXE defense), headers/FTP arguments strip control characters (`CRLF`/null injection defense), and downloaded filenames are sanitized against path traversal
- **Safe File & Trash Operations:** Recycle Bin enforces canonical containment checks and rejects self-trashing; duplicate cleanup tracks canonical directories to avoid symlink loops and verifies copy byte counts before deleting originals; split-archive writers close streams safely in `finally` blocks
- **Lifecycle-Safe Background Transfers:** Operation queue pause/cancel callbacks isolate exceptions, transfer teardown always updates queue status cleanly, and foreground service startup gracefully falls back on Android 12+ restrictions
