# PaneVault (`com.aistudio.panevault.xktqrm`) — Functions & Capabilities

**PaneVault** (v9.0) is a dual-pane Android file manager, archive workstation, multimedia suite, remote storage client, developer utility, database IDE, and hardware flashing workstation (**Valhalla Hall**) built with Kotlin and Jetpack Compose (Material Design 3). It is optimized for small screens, standard phones, foldables, flips, tablets, ChromeOS, and Android Desktop (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`).

---

## 1. Operating Modes
- **Everyday Mode:** Fast, clean, intuitive file management focused on daily folders, media, and quick operations.
- **Power-User Mode:** Root explorer, archives, networking, selection baskets, floating notifications, and advanced batch operations.
- **Workstation Mode:** Full IDE with syntax highlighting across 18+ languages, **Valhalla Hall (Samsung Odin3 USB OTG Flasher & Partition Backup/Restore)**, SQLite database explorer & comparison, APK engineering suite, Git client, Logcat viewer, and operational logging tools.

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

## 3. Valhalla Hall — Samsung Odin3 USB OTG Flasher & Partition Backup/Restore
- **Exact Odin3 v3.14.4 Replica UI & Protocol:**
  - Iconic status banner (`PASS!`, `FAIL!`, `RESET!`, `FLASH!`, `SETUP!`, `GET PIT`, `MD5`), 8-slot `ID:COM` port bar supporting live USB OTG device detection and permission requests
- **Firmware & `.tar`/`.tar.md5` Streaming Analysis:**
  - Apache Commons Compress TAR parsing, auto-slot classification (`BL`, `AP`, `CP`, `CSC`/`HOME_CSC`, `USERDATA`), trailer MD5 verification, and LZ4 native stream support
- **Partition Backup & Restore Tool (PIT-Driven):**
  - Read live PIT table from connected Samsung devices or load local `.pit` files
  - **Backup Tool:** Dump partition contents (`boot`, `recovery`, `super`, `userdata`, `param`, etc.) over USB OTG to disk (`DPF/Backups/`) with live progress, speed (MB/s), and automatic **Device Documentation Manifest** generation (`_manifest.txt` recording make, model, USB path, VID/PID, partition ID, block count, file size, and timestamps)
  - **Restore Tool:** Flash/restore partition backup images directly back to the connected device with explicit **Unlocked Bootloader Safety Warnings**
- **Startup Safety Notice:**
  - Interactive startup warning advising users to ensure sufficient battery charge (or connect to a charger) and use high-quality certified USB cables before commencing critical operations

---

## 4. Multimedia Suite & DSP Simulation
- **Immersive Music Player:**
  - Bottom-anchored reachability controls, live audio visualizer, gapless playback, ReplayGain (up to 400x) and loudness normalization, advanced tag editing (disc number, composer, album artist), artwork replacement, and audio trimming/conversion presets
  - **High-End DSP Add-ons:** Simulate professional and premium audio DSPs (tube amplifier, spatial widening, multi-band limiter, bass boost)
- **Enhanced Video Player:**
  - Frame-by-frame navigation, audio delay adjustment, subtitle timing adjustment, online subtitle search & automatic matching, multi-decoder fallback strategies, codec & HDR information inspector, and hardware/software decoder selection

---

## 5. Workstation IDE & Engineering Tools
- **Multi-Language IDE & Syntax Highlighting:**
  - Full syntax highlighting, auto-indentation, bracket matching, code folding, minimap, undo history, line numbers with correct numbering irrespective of font/size, and multi-tab editing across **Java, Kotlin, JavaScript, TypeScript, Python, C/C++, Rust, Go, HTML/CSS, XML, JSON, YAML, TOML, Shell/Bash, PHP, SQL, Smali, and Assembly**
- **Git Client, SQLite Browser, Logcat Viewer & DEX/Smali Studio:**
  - Git repository client (branches, commits, diff, sync)
  - SQLite database explorer, table editor, and SQL query runner
  - Logcat analyzer with error highlighting and issue finder
  - DEX decompiler/recompiler and fine-tuned Smali editor
  - APK signer (v1/v2/v3 signing, custom keys, and verification)

---

## 6. Comprehensive Logging Mechanism
- **User-Operable Logging System (`DPF/Logs/`):**
  - Plain-text persistent logging of every action performed across the app, enabling problem tracking, debugging, and error handling with exportable `.txt` log reports
