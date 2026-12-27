# PaneVault (`com.aistudio.panevault.xktqrm`) — Features & Capabilities

**PaneVault** (**v19.0**, `versionCode = 19`) is a self-sufficient dual-pane Android file manager, archive workstation, multimedia suite with **free-licensed FFmpeg 6.1.1 (LGPL-3.0)** video rendering, cloud & remote storage client, developer IDE, database workstation, and hardware flashing suite (**Valhalla Hall**) built with Kotlin and Jetpack Compose (Material Design 3). It is optimized for small screens, standard phones, foldables (including Flex/Tabletop posture), flips, tablets, ChromeOS, and Android Desktop (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`).

---

## 1. Operating Modes & Uncluttered Adaptive UI
- **Everyday Mode:** Fast, clean, intuitive file management focused on daily folders, media playback, quick sharing, and core file operations.
- **Power-User Mode:** Root explorer, archive studio, app & split-package manager, **Git Client**, **Workstation Studio**, cloud & remote networking, disk map, duplicate finder, add-ons, selection baskets, and advanced batch operations.
- **Workstation Mode:** Everything in Power-User Mode plus the full **Code & Text IDE** (26 languages), **Hex & Binary Editor**, **Valhalla Hall (Samsung Odin3 USB OTG Flasher & Advanced Mod)**, SQLite database explorer, DEX/Smali Studio, APK signer, and Logcat analyzer.
- **Mode-Gated Visibility (Zero Clutter):** Actions, shortcuts, menu entries, and panels unavailable in the active operating mode disappear completely from view across the entire app (rather than showing disabled controls).
- **Dynamic Telemetry HUD & Launcher Sync:**
  - Futuristic telemetry HUD strip displays `"STUDIO"` only when Workstation Mode is active.
  - **Open in Git Client** and **Open in Workstation Studio** are hidden in Everyday Mode.
  - **Valhalla Hall Launcher Shortcut** (`ValhallaHallLauncherAlias`) is dynamically shown in the Android app launcher **only** when Workstation Mode is enabled in PaneVault.

---

## 2. Self-Sufficient Dual-Pane File Management & Navigation
- **Untethered Built-In File Engine:** All internal file selection, picking, subtitle loading, theme import/export, IDE/Hex browsing, and Valhalla Hall firmware/image/PIT picking run directly through PaneVault's built-in file manager (`PaneVaultFileBrowserDialog` & PaneView) with zero reliance on the stock Android file manager.
- **Direct Pane Home Buttons:** Quick one-tap **Home** button at the top-right header of both **Pane A** and **Pane B** to jump straight back to the workspace root/home directory.
- **Complete Bottom File & Folder Bar:** Displays every active paneview app shortcut and contextual file/folder action button tailored to the active selection and operating mode.
- **Three Layout Modes:**
  - **Vertical Split** (side-by-side dual panes with draggable split divider)
  - **Horizontal Split** (top/bottom dual panes with draggable split divider)
  - **Single Expanded** (focused single pane with instant A/B switching)
- **Three Per-Pane View Modes:**
  - **Tree View** (hierarchical expandable folder & archive tree with guide lines, active working-folder highlights, inline telemetry, and drive space bars)
  - **List View** (compact file rows with metadata, permissions, and timestamps)
  - **Grid View** (card grid with thumbnails and quick badges)
- **Browser-Style Folder Tabs & Bookmarks:** Independent per-pane tabs, one-tap pinned bookmarks with atomic JSON persistence, and sanitized workspace locations.
- **Selection Basket & Floating Notification:** Multi-directory file collection with a persistent floating basket indicator.
- **Multi-Backend Storage & Root Mode (`su`):**
  - Local / Internal Storage, Storage Access Framework (SAF) mounted folders & USB drives (`StorageVolumeMonitor`), and **Root Mode** (`RootShellManager`) with safe shell escaping.
- **Productivity & Storage Analysis Tools:**
  - Batch Rename, Duplicate Finder, Smart Folder Analysis, interactive Disk Map, Advanced Search, Binary & Text Diff Comparison, Pane-to-Pane Comparison, Recycle Bin, and Transactional Operation Center with conflict resolution.

---

## 3. Synced Theming Engine & AMOLED Black Mode
- **Global Theme Sync (`PaneVaultSyncedTheme`):** Theme changes in **Theme Studio** apply seamlessly across **PaneVault**, **Valhalla Hall**, media players, editors, and secondary sheets/activities.
- **Built-In Curated Presets:**
  - **AMOLED True Black** (`#000000` pure black canvas/surface palette for OLED battery savings and zero glare)
  - **Cobalt Vault**, **Nordic Slate**, **Emerald Terminal**, and **Solarized Paper** (legacy iOS 27 theme removed)
- **Custom `.pvtheme` Studio:** Customize M3 & file-category palettes, solid or custom wallpaper backgrounds (with blur & scrim slider), liquid-glass chrome/surface opacity, corner radii, and bundled/custom TTF/OTF typography, with single-file portable `.pvtheme` import/export.

---

## 4. App & Split-Package Manager (`APK`, `APKM`, `XAPK`, `APKS`)
- **Full Package Inspection:** Parses AndroidManifest permissions, package ID, version name/code, `minSdk`/`targetSdk`, supported ABIs, SHA-256 signing certificates, and embedded split/OBB payloads across `.apk`, `.apkm`, `.xapk`, and `.apks` bundles.
- **APKM, XAPK & Split-APK Installation Workflow:** Safely extracts and verifies split APK bundles (with Zip-Slip path guards), checks ABI & SDK compatibility against the active device, and installs single APKs or unpacked split bundles via zero-permission Play-compliant `FileProvider` handoff (plus system App Info, Uninstall, and Root cache/data clearing when Root Mode is enabled).
- **Bundle Export:** Export installed apps directly as standalone `.apk` or portable `.apkm` / `.xapk` split bundles with embedded icons and metadata manifests.

---

## 5. Cloud & Remote Drives
- **15+ Cloud, WebDAV & NAS Providers:** Organized catalog across **Cloud Drives** (Google Drive, OneDrive, Dropbox, Box, MEGA), **WebDAV Clouds** (pCloud US/EU, Koofr, Yandex Disk, IONOS HiDrive, 4shared), **Nextcloud & NAS** (Nextcloud, ownCloud, Synology NAS, QNAP NAS), and **Custom WebDAV / FTP**.
- **Dedicated Provider Sign-In & Keystore Vault:** Username/password/token login with live connection verification, WebDAV Bridge support, hardware-backed **Android Keystore (`AES-256-GCM`)** encrypted session persistence, and SAF **Cloud App Drive** links.
- **Full Transfer Operations:** Breadcrumb navigation, multi-file uploads, **Save Copy As…**, **Download & Open**, progress tracking, and conflict handling.

---

## 6. Valhalla Hall — Samsung Odin3 Flasher, Custom Firmware & Advanced Mod
- **Odin3 v3.14.4 Interface & Protocol:** Authentic status banner (`PASS!`, `FAIL!`, `RESET!`, `FLASH!`, `SETUP!`, `GET PIT`, `MD5`), 8-slot `ID:COM` live USB OTG port monitor, and interactive startup battery/cable safety notice.
- **Stock & Custom / Non-Stock Firmware Support (`FirmwarePackageParser`):**
  - Parses standard `.tar` / `.tar.md5` stock packages alongside compressed `.tar.gz` / `.tgz` / `.tar.xz` / `.txz` archives and standalone partition images (`.img`, `.img.lz4`, `.bin`, `.lz4`, `.ext4`, `.mbn`, `.elf`, `.raw`).
  - Smart PIT alias auto-matching (e.g., `TWRP`/`OrangeFox` → `RECOVERY`, `Magisk`/`KernelSU`/`APatch` → `BOOT`/`INIT_BOOT`, `vbmeta` → `VBMETA`, `dtbo` → `DTBO`) and manual PIT target override.
- **Advanced Mod ("God-Mode" Switch):**
  - Dedicated **Advanced Mod** switch and full-screen modal sheet gating all non-official Odin capabilities:
    - **Direct `.IMG` Partition Flasher:** Pick any raw/LZ4 `.img` file, map it to any PIT partition (`BOOT`, `INIT_BOOT`, `RECOVERY`, `VBMETA`, `DTBO`, `SUPER`, `SYSTEM`, `USERDATA`, etc.), and flash directly or queue to `AP`.
    - **Unrestricted Odin Flags & Tools:** Enables **PIT Backup & Restore**, manual slot-to-partition remapping, **Re-Partition**, **NAND Erase**, **Flash Lock**, **T-Flash**, **Skip MD5 Check**, **Force Flash on MD5 Mismatch**, and **Native LZ4 Stream**. Turning Advanced Mod **OFF** resets restricted flags back to official Odin safety defaults.
- **PIT-Driven Partition Backup & Documentation Manifest:** Dumps device partitions over USB OTG to `DPF/Backups/` with transfer speed telemetry and automatic `_manifest.txt` device/partition documentation.

---

## 7. Multimedia Suite, Audio DSP & Free-Licensed FFmpeg 6.1 Video Engine
- **Enhanced Video Player (`Media3 ExoPlayer 1.5` + `FFmpeg 6.1.1 LGPL-3.0`, 16KB page-aligned):**
  - **FFprobe Deep Stream Inspection:** Automatically probes containers, video/audio codecs, pixel format, bit depth (8-bit / 10-bit), HDR/color transfer metadata, and progressive vs. interlaced scan order (`tt`/`bb`/`tb`/`bt`).
  - **Multi-Stage Decoder Fallback & FFmpeg Engine:** Automatic recovery cascade (`Hardware MediaCodec → Auto Fallback → Software → FFmpeg Compat Remux/Render`) handles containers and audio streams Android lacks natively (e.g., `.mkv`, `.avi`, `.flv`, `.ts`, `.vob`, `AC3`, `EAC3`, `DTS`, `TrueHD`) via fast lossless video stream-copy + AAC audio transcoding or LGPL software video rendering.
  - **FFmpeg Video Render Studio & Live GPU Effects:** Choose render presets (**Native Direct**, **FFmpeg Compat**, **Cinema Sharp** `unsharp`, **Deinterlace YADIF**, **Clean Denoise** `hqdn3d`, **10-bit → 8-bit** `yuv420p`), tune **Brightness, Contrast, and Saturation** live via Media3 GPU `VideoEffects`, render enhanced streams via FFmpeg with real-time progress and cancellation, capture exact **PNG Frame Snapshots**, and export clips with automatic **FFmpeg Clip Export Fallback** whenever Media3 Transformer encounters unsupported formats.
  - **Pro Playback Controls:** Frame-by-frame stepping, A-B looping, 0–2000 ms PCM audio sync delay, subtitle timing shift, online OpenSubtitles matching, Picture-in-Picture (PiP), and Foldable Tabletop Flex mode.
- **Immersive Music Player & Audio DSP:** Gapless crossfade playback, live waveform/bar visualizer, 10-band EQ (`TenBandEqAudioProcessor`), tube amplifier harmonics, spatial stereo widening, headphone crossfeed, ReplayGain, loudness normalization, embedded artwork/tag editor, lyrics editor, and Audio Studio trimming/conversion.

---

## 8. Code & Text IDE, Hex Editor & Engineering Workstation
- **Unified IDE Mode & File Chooser:** Switch seamlessly between the **26-Language Text & Code IDE** (regex Find & Replace, Go-to-Line, pinch-to-zoom, auto-indent, syntax switching, starter templates) and the **Hex & Binary Editor** (8/16-column grid, live multi-type Data Inspector, nibble keypad, 64 KiB random-access paging).
- **Developer & Diagnostics Suite:**
  - **Git Client (`JGit`):** Status, commits, branch switching, diffs, and remote sync.
  - **SQLite Browser:** Schema inspection, inline table editor, and SQL query runner.
  - **DEX / Smali Studio & APK Signer:** DEX inspection, Smali editing/recompilation, and v1/v2/v3 APK signing.
  - **Logcat Analyzer & Persistent Logging (`DPF/Logs/`):** Live logcat with crash highlights, `.log`/`.txt` import/export, and app-wide operational audit logs.
