# PaneVault (`com.aistudio.panevault.xktqrm`) — Functions & Capabilities

**PaneVault** (v13.0) is a dual-pane Android file manager, archive workstation, multimedia suite, cloud & remote storage client, developer IDE, database workstation, and hardware flashing suite (**Valhalla Hall**) built with Kotlin and Jetpack Compose (Material Design 3). It is optimized for small screens, standard phones, foldables, flips, tablets, ChromeOS, and Android Desktop (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`).

---

## 1. Operating Modes
- **Everyday Mode:** Fast, clean, intuitive file management focused on daily folders, media, and quick operations.
- **Power-User Mode:** Root explorer, archives, cloud & remote networking, selection baskets, floating notifications, and advanced batch operations.
- **Workstation Mode:** Upgraded Code & Text IDE with syntax highlighting across 26 languages & Hex/Binary Editor, **Valhalla Hall (Samsung Odin3 USB OTG Flasher & Partition Backup/Restore)**, SQLite database explorer & comparison, APK engineering suite, Git client, Logcat analyzer with import/export, and operational logging tools.

---

## 2. Dual-Pane File Management, Tabs & Navigation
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
- **Pinned Bookmarks & Sanitized Workspace Location:**
  - One-tap pin/unpin for active folders with atomic JSON persistence
  - Sanitized workspace location showing Internal Storage, SAF storage volumes, Documents, Media files, Archives, and System (when root is granted)
- **Selection Basket & Floating Notification:**
  - Collect files across directories into a selection basket with a persistent aesthetic floating notification list showing selected items in real-time without affecting background processes
- **Multi-Backend Storage Access:**
  - **Local / Internal Storage** (`MANAGE_EXTERNAL_STORAGE` + workspace sandbox)
  - **Storage Access Framework (SAF)** with folder mounting and USB/external drive detection (`StorageVolumeMonitor`)
  - **Root Mode (`su`)** with automatic root binary detection (`RootShellManager`) and elevated read/write/shell execution

---

## 3. Cloud & Remote Drives
- **Popular Cloud Storage Providers Catalog:**
  - Built-in directory and setup presets for **Google Drive**, **Microsoft OneDrive**, **Dropbox**, **Box**, **pCloud**, **MEGA**, **Nextcloud**, **ownCloud**, **Yandex Disk**, **Koofr**, **4shared**, and **Custom WebDAV / FTP / NAS** servers
- **Persistent Login & Encrypted Credential Vault:**
  - **Cloud App Drive Links:** Link directly via Android's Storage Access Framework (`OpenDocumentTree`) with persisted URI permissions across app restarts
  - **Direct Cloud REST & WebDAV/FTP Logins:** Supports Google Drive REST v3, OneDrive Graph API v1.0, Dropbox API v2, Box API v2.0, HTTPS WebDAV, and Passive FTP with hardware-backed **Android Keystore (`AES-256-GCM`)** encrypted token/password persistence ("Keep me signed in") and explicit Sign Out control
- **Refined File Handling (Uploads, Downloads & Browsing):**
  - Multi-file upload from active pane selections (Local, SAF, or extracted archive items), active pane file picker, or Android device storage (`OpenMultipleDocuments`)
  - Download to active pane (supporting both Local and SAF panes), **Save Copy As…** to any device folder, **Download & Open** directly in PaneVault viewers, live byte/progress bars, filename sanitization, and overwrite vs. keep-both conflict resolution

---

## 4. Valhalla Hall — Samsung Odin3 USB OTG Flasher & Partition Backup/Restore
- **Exact Odin3 v3.14.4 Replica UI & Protocol:**
  - Iconic status banner (`PASS!`, `FAIL!`, `RESET!`, `FLASH!`, `SETUP!`, `GET PIT`, `MD5`), 8-slot `ID:COM` port bar supporting live USB OTG device detection and permission requests
- **Firmware & `.tar`/`.tar.md5` Streaming Analysis:**
  - Apache Commons Compress TAR parsing, auto-slot classification (`BL`, `AP`, `CP`, `CSC`/`HOME_CSC`, `USERDATA`), trailer MD5 verification, and LZ4 native stream support
- **Partition Backup & Restore Tool (PIT-Driven):**
  - Read live PIT table from connected Samsung devices or load local `.pit` files
  - **Backup Tool:** Dump partition contents (`boot`, `recovery`, `super`, `userdata`, `param`, etc.) over USB OTG to disk (`DPF/Backups/`) with live progress, speed (MB/s), and automatic **Device Documentation Manifest** generation (`_manifest.txt` recording make, model, software version, binary/bit revision, bootloader/PDA/CSC/CP details, USB path, VID/PID, partition ID, block count, file size, and timestamps)
  - **Restore Tool:** Flash/restore partition backup images directly back to the connected device with explicit **Unlocked Bootloader Safety Warnings**
- **Startup Safety Notice:**
  - Interactive startup warning advising users to ensure sufficient battery charge (or connect to a charger) and use high-quality certified USB cables before commencing critical operations

---

## 5. Code & Text IDE and Hex & Binary Editor
- **Unified IDE Mode & File Chooser:**
  - Selecting **Code & Text IDE** offers a chooser between the **Upgraded Text & Code IDE** and the **Hex & Binary Editor**, with options to open selected pane files, browse device storage, pick files from the active pane, or start a new file in any supported language
- **Upgraded Text & Code IDE (26 Languages):**
  - Multi-tab editing, regex Find & Replace, Go-to-Line, pinch-to-zoom font scaling, auto-indentation, accurate line numbers, on-the-fly **Language Syntax Switcher**, starter templates, and direct Hex switching across **Kotlin, Java, Python, JavaScript, TypeScript, C, C++, Rust, Go, PHP, Ruby, SQL, HTML, XML/SVG, CSS/SCSS, JSON, YAML, TOML, Shell/Bash, Smali, Assembly, Gradle, Markdown, Config/INI, Lyrics (LRC), and Plain Text**
- **Full-Featured Hex & Binary Editor:**
  - Adaptive 8/16-column hex + ASCII grid, live Data Inspector (`UInt8`, `Int16 LE`, `Int32 LE`, `Float32 LE`, Binary), Overwrite/Insert nibble keypad, hex/ASCII search, Go-to-Offset, random-access 64 KiB paging for huge files, direct user file loading (`OpenDocument` & active pane picker), **Save Copy As…**, and switching to the Text IDE

---

## 6. Multimedia Suite & DSP Simulation
- **Immersive Music Player:**
  - Bottom-anchored reachability controls, live audio visualizer, gapless playback, ReplayGain (up to 400x) and loudness normalization, advanced tag editing (disc number, composer, album artist), artwork replacement, and audio trimming/conversion presets
  - **High-End DSP Add-ons:** Simulate professional and premium audio DSPs (tube amplifier, spatial widening, multi-band limiter, bass boost)
- **Enhanced Video Player:**
  - Frame-by-frame navigation, audio delay adjustment, subtitle timing adjustment, online subtitle search & automatic matching, multi-decoder fallback strategies, codec & HDR information inspector, and hardware/software decoder selection

---

## 7. Engineering Tools, Logcat & Comprehensive Logging
- **Git Client, SQLite Browser & DEX/Smali Studio:**
  - Git repository client (branches, commits, diff, sync)
  - SQLite database explorer, table editor, and SQL query runner
  - DEX decompiler/recompiler and fine-tuned Smali editor
  - APK signer (v1/v2/v3 signing, custom keys, and verification)
- **Logcat Analyzer with Import & Export:**
  - Live and imported `.log`/`.txt` logcat inspection with severity filtering, search, automatic crash/issue highlights, **Import Logcat File** (from device storage or workspace), and **Export / Share** formatted logcat snapshots to `DPF/Logs/` or via Android share sheet
- **User-Operable Logging System (`DPF/Logs/`):**
  - Plain-text persistent logging of every action performed across the app, enabling problem tracking, debugging, and error handling with exportable `.txt` log reports
