# PaneVault (`com.aistudio.panevault.xktqrm`) — Features & Capabilities

**PaneVault** (**v35.0**, `versionCode = 35`) is a self-sufficient dual-pane Android file manager, archive workstation, multimedia suite with **free-licensed FFmpeg 6.1.1 (LGPL-3.0)** video rendering, native **Documents & eBook Reader** (with customizable Reader Studio, per-book profiles, PDF Studio tools, physical volume-button page turn, tap/swipe gesture presets, follow-along TTS, multi-provider dictionary, translation, OCR reflow, and reading streaks/stats), cloud & remote storage client, developer IDE, database workstation, and hardware flashing/imaging suite (**Valhalla Hall**, **SP Flash Tool v5.2224**, and **Imager**) built with Kotlin and Jetpack Compose (Material Design 3). It is optimized for small screens, standard phones, foldables (including Flex/Tabletop posture), flips, tablets, ChromeOS, and Android Desktop (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`).

---

## What's New! (v35.0)
- **Imager — Recovery Media Creator, USB Drive Repair & Read-Only File Recovery:** Creates bootable USB recovery media over USB OTG (or local `.img`) for **Windows 95 through XP up to Windows 11** (official FAT16, FAT32 LBA, NTFS with `install.wim` > 4 GiB handling, and UDF Bridge/El Torito parsing) and **all Debian-based Linux distributions** (ISOHybrid raw `dd` + CRC32 verify), plus **Safe & Destructive USB Repair** with interactive confirmation warnings and a **Read-Only File Recovery** fallback for damaged or hardware write-protected drives.
- **SP Flash Tool v5.2224 (MediaTek BROM & Preloader):** Full MediaTek scatter/Download/Readback/Memory Test/Format workflow with **God-Mode** toggle (unlocks security restrictions and unsigned DA files), startup safety notice, and human-readable error diagnostics.
- **Workstation-Gated Tool Security & Launcher Icon Controls:** All flashing and imaging tools (**Valhalla Hall**, **SP Flash Tool**, and **Imager**) are strictly restricted to **Workstation Mode** and feature opt-in Home Screen launcher shortcut toggles inside **Settings → Apps & Packages**.
- **Updated About Section (`What's New!` & Credits):** Credits **Google Gemini Artificial Intelligence** for **ALL RUNNING CODES & Technical Maintenance**, credits **ChatGPT** as **Code Inspector & Quality Assurance**, displays **Chinoso Caleb Amechi** (`Brainycaleb@gmail.com`) as the fixed (non-editable) **Prompt Admin**, and keeps **What's New!** synced with all major updates and refinements for the current version.
- **Phase 3 — Architectural Refinement:**
  - **Subsystem Domain Interfaces & Modular Coordinators:** Decomposed major presentation and business logic responsibilities by introducing explicit subsystem interfaces and modular coordinators (`FileTransferSubsystem`, `ArchiveStudioSubsystem`, `RemoteCloudSubsystem`, and `SearchAnalyticsSubsystem`) for clean architectural separation and maintainability.
- **Phase 4 — Capability Expansion:**
  - **Full-Capacity Imager Recovery & Multi-Filesystem Catalog Support:** Lifted the 128 MiB scan ceiling with full-capacity carving (up to 64 MiB per carved file) and optional full-capacity rescue `.img` cloning, plus intact & deleted catalog parsers for **exFAT** (`0x85`/`0x05`, `0xC0`/`0x40`, `0xC1`/`0x41`), **NTFS `$MFT`** (`FILE` records, `$FILE_NAME`, resident & cluster-run `$DATA`), and **ext4 superblock** (`0xEF53`) inspection.
  - **USB Hardware Telemetry & Multi-LUN Detection:** Decodes SCSI peripheral device type & ANSI SPC version from `INQUIRY`, issues USB BOT `GET_MAX_LUN` (`0xA1, 0xFE`) for multi-LUN card readers, and reports USB 3.x / 2.0 / 1.1 link speed classifications.
  - **Cross-Module Workflows:** Added 1-tap intent navigation (`EXTRA_NAVIGATE_PATH`, `EXTRA_OPEN_HEX_PATH`) from Imager straight into PaneVault's dual-pane browser (for extracted recovery folders) and Hex Binary Editor (for inspecting rescued `.img` dumps).
- **UX & Performance Fine-Tuning:**
  - **Music Player Lyrics Zoom & Fullscreen Mode:** Added persistent font size controls (`A-` / `A+` / tap-to-reset, `12sp–36sp` stored in DataStore) inside both the inline lyrics deck and a new edge-to-edge **Fullscreen Lyrics Mode** with smooth auto-scrolling, tap-to-seek LRC lines, edit/sync access, and a compact transport bar.
  - **Text IDE Save to Current Working Folder:** New files created in the Text IDE stay as unsaved drafts (`Save` enabled immediately with a destination folder subtitle hint) and write directly into the active pane's current working directory only when the **Save** button is clicked.
  - **First-Launch Tour Skip Default:** Skipping, dismissing, or backing out of the first-launch introductory tour explicitly defaults PaneVault to **Everyday Mode** until the user chooses another mode.
  - **Smoother Playback & Lower Idle Overhead:** Removed an unused infinite rotation animation from `EnhancedAudioPlayerViewer`, gated `DancingWaveformVisualizer`, `VinylTurntableDisc`, and Audio Deck equalizer animations strictly on `isPlaying`, moved turntable rotation to GPU-layered `graphicsLayer`, and memoized track metadata strings so position ticks avoid unnecessary allocations.
  - **MediaTek Protocol Simulation Suite & Test-Kit Visibility Toggle:** Restored and activated `MtkProtocolSimulationTest` covering BROM handshake, SoC probe/watchdog disarm, Secure Boot Auth & God-Mode bypasses, unsigned DA blocking, checksum mismatch handling, Format All + Download, streaming writes/reboot, and NACK/echo failure guards. Added a persisted **Show Simulation Test Kits** toggle (in **Settings → Apps & Packages**, searchable, and accessible directly inside **SP Flash Tool Options** and **Valhalla Hall Options**) that cleanly hides/shows Dry-Run verification controls and simulation banners across flashing tools and automatically disables Dry-Run when hidden.

---

## 1. Operating Modes & Uncluttered Adaptive UI
- **Everyday Mode:** Fast, clean, intuitive file management focused on daily folders, media playback, quick sharing, and core file operations.
- **Power-User Mode:** Root explorer, archive studio, app & split-package manager, **Git Client**, **Workstation Studio**, cloud & remote networking, disk map, duplicate finder, add-ons, selection baskets, and advanced batch operations.
- **Workstation Mode:** Everything in Power-User Mode plus the full **Code & Text IDE** (26 languages), **Hex & Binary Editor**, **Valhalla Hall (Samsung Odin3 Flasher)**, **SP Flash Tool v5.2224 (MediaTek Flasher)**, **Imager (OS USB Creator, Repair & Recovery)**, SQLite database explorer, DEX/Smali Studio, APK signer, and Logcat analyzer.
- **Mode-Gated Visibility (Zero Clutter):** Actions, shortcuts, menu entries, and panels unavailable in the active operating mode disappear completely from view across the entire app (rather than showing disabled controls).
- **Dynamic Telemetry HUD & Launcher Sync:**
  - Futuristic telemetry HUD strip displays `"STUDIO"` only when Workstation Mode is active.
  - **Open in Git Client** and **Open in Workstation Studio** are hidden in Everyday Mode.
  - **Workstation Flashing & Imaging Launcher Shortcuts** (`ValhallaHallLauncherAlias`, `SpFlashLauncherAlias`, and `ImagerLauncherAlias`) are available **only** in Workstation Mode and can each be independently enabled or disabled in **Settings → Apps & Packages**.
  - **Video Player, Music Player & Documents Launcher Shortcuts:** Standalone launcher shortcuts for **PaneVault Video Player** (`VideoPlayerLauncherAlias`), **PaneVault Music Player** (`MusicPlayerLauncherAlias`), and **PaneVault Documents** (`DocumentsLauncherAlias`).
  - **System Default Player & All Native Android Actions Integration:** Full Android integration across **Share Sheet targets** (**Archive with PaneVault**, **Save to Storage**, **Open via Music Player**, **Open via Video Player**, **Read in PaneVault Documents**), **`ACTION_VIEW`** (media, playlists, EPUB/PDF/FB2/CBZ/MOBI, images, archives, APKs, text/code), **`ACTION_EDIT`**, **`ACTION_GET_CONTENT` / `ACTION_OPEN_DOCUMENT`** (returns files via FileProvider), and **`ACTION_PROCESS_TEXT`** (highlight text anywhere for Dictionary, Translation, Read-Aloud, or Save Note).
  - **Telemetry HUD Strip:** Quick-access pills for **Apps & Tools**, **Studio** (Workstation Mode), **Create**, **Music**, **Videos**, **Documents**, live RAM/storage metrics, and **Minimal UI**.
- **First-Launch Interactive App Tour & Strengths Showcase:**
  - Automatically launches once on first start after install (`hasCompletedIntroTour` persisted in DataStore, gated behind `preferencesLoaded` so returning users never see a flash).
  - 5-step interactive walkthrough covering PaneVault's **7 core architectural strengths** (expandable cards), an interactive **Dual-Pane Commander sandbox** with live vertical/horizontal layout switching, **Operating Mode** selection, **Glassy Subtitles & Standalone Launchers**, and **Google Play Store Updates**.
  - Replayable anytime from **Settings → About → Replay Interactive App Tour** or the **Command Palette (F10)**.
- **Account-Agnostic Google Play Store Update Links & Rich About Diagnostics:**
  - Accessible from the final step of the interactive tour, **Settings → About**, and the **Command Palette**.
  - **About Section** displays the current app version (`versionName` & `versionCode`), package ID, full **Device & Hardware** specs (model, brand/codename, hardware/board, CPU ABIs, live RAM, internal storage, display resolution/dpi), **Operating System** details (Android version/API, security patch, build number/ID, bootloader, kernel version, locale/time zone), and direct Play Store update links.
  - Launches the native Google Play Store client when available and automatically falls back to the direct HTTPS Play Store web page (`https://play.google.com/store/apps/details?id=com.aistudio.panevault.xktqrm`) so updates can always be checked regardless of whether a Google account is signed in on the device.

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
  - **Tree View** (hierarchical expandable folder & archive tree with guide lines, active working-folder highlights, inline telemetry, drive space bars, and **3 independent highlight states**: **Selected**, **Descendant** recursive subtree highlight without altering selection, and **Search Match** with warm substring highlighting & ancestor propagation from deep nested matches; selected folders containing items shift hue with a luminous glossy sheen and update dynamically on add, remove, rename, or move)
  - **List View** (compact file rows with metadata, permissions, and timestamps)
  - **Grid View** (card grid with thumbnails and quick badges)
- **Slimmer Enhanced Folder Tab Strip:** Compact capsule tabs with status dots, active bottom accent bars, smooth animated color transitions, tactile press scaling, hairline dividers, tab count badges, and pinned trailing **New Tab (`+`)** and **Favorite Folder (`☆/★`)** actions that stay visible while scrolling tabs.
- **Selection Basket & Floating Notification:** Multi-directory file collection with a persistent floating basket indicator.
- **Multi-Backend Storage & Root Mode (`su`):**
  - Local / Internal Storage, always-visible **Root (`/`)** directly next to Internal Storage (greyed out and read-only across all browsable files/folders with a **LOCKED / RO** indicator until Root permission is acquired, at which point it automatically ungreys with full read/write manipulation access), Storage Access Framework (SAF) mounted folders & USB drives (`StorageVolumeMonitor`), and **Root Mode** (`RootShellManager`) with safe shell escaping.
- **Productivity & Storage Analysis Tools:**
  - Batch Rename, Duplicate Finder, Smart Folder Analysis, interactive Disk Map, Advanced Search, Binary & Text Diff Comparison, Pane-to-Pane Comparison, Recycle Bin, and Transactional Operation Center with conflict resolution.

---

## 3. Synced Theming Engine & AMOLED Black Mode
- **Global Theme Sync (`PaneVaultSyncedTheme`):** Theme changes in **Theme Studio** apply seamlessly across **PaneVault**, **Valhalla Hall**, media players, editors, and secondary sheets/activities.
- **Built-In Curated Presets:**
  - **Wooden Study (Parchment):** Warm stock theme featuring a custom parchment study backdrop, walnut brown & aged oak wood tones, book-cloth sage accents, brass highlights, sepia ink typography, and softly translucent vellum panes tailored for calm, focused reading and stillness.
  - **Dark Wooden Study:** Matching dark walnut & mahogany counterpart with candlelit study backdrop, warm brass & copper accents, cream-parchment typography, leather outlines, and low-glare reading tint.
  - **AMOLED True Black** (`#000000` pure black canvas/surface palette for OLED battery savings and zero glare)
  - **Cobalt Vault**, **Nordic Slate**, **Emerald Terminal**, and **Solarized Paper** (legacy iOS 27 theme removed)
- **Theme Engine v4 & Sublime Motion:** Centralized GPU-accelerated spring physics (`PaneVaultMotion`), smooth animated crossfades when switching themes, customizable **Ambient Vignette** and **Warm Reading Tint** controls in Theme Studio, fluid view-mode transitions (Tree / List / Grid), directional tour choreography, animated tree highlight state shifts, tactile press scaling, and debounced background search scanning.
- **Custom `.pvtheme` Studio:** Customize M3 & file-category palettes, solid or custom wallpaper backgrounds (with blur, scrim, vignette & warm tint sliders), liquid-glass chrome/surface opacity, corner radii, and bundled/custom TTF/OTF typography, with single-file portable `.pvtheme` import/export.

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
  - **Fast-Decode Video Engine & UX-First Playback:** Prioritizes hardware MediaCodec decoders with seamless software fallback, enables asynchronous MediaCodec buffer queueing, uses a low-latency `DefaultLoadControl` (`500 ms` start buffer, `5 s` instant back-buffer), skips OpenGL `VideoEffects` initialization when no GPU color tuning is active, uses `CLOSEST_SYNC` seeking for instant scrubbing, adaptive playback polling, and multi-threaded FFmpeg command pipelines (`-threads 0`, fast probing, `-tag:v avc1`).
  - **Multi-Stage Decoder Fallback & FFmpeg Engine:** Automatic recovery cascade (`Hardware MediaCodec → Auto Fallback → Software → FFmpeg Compat Remux/Render`) handles containers and audio streams Android lacks natively (e.g., `.mkv`, `.avi`, `.flv`, `.ts`, `.vob`, `AC3`, `EAC3`, `DTS`, `TrueHD`) via fast lossless video stream-copy + AAC audio transcoding or LGPL software video rendering.
  - **FFmpeg Video Render Studio & Live GPU Effects:** Choose render presets (**Native Direct**, **FFmpeg Compat**, **Cinema Sharp** `unsharp`, **Deinterlace YADIF**, **Clean Denoise** `hqdn3d`, **10-bit → 8-bit** `yuv420p`), tune **Brightness, Contrast, and Saturation** live via Media3 GPU `VideoEffects`, render enhanced streams via FFmpeg with real-time progress and cancellation, capture exact **PNG Frame Snapshots**, and export clips with automatic **FFmpeg Clip Export Fallback** whenever Media3 Transformer encounters unsupported formats.
  - **Customizable & Glassy Subtitle Engine:** Fully customizable subtitle background rendering with Glassy Dark (semi-transparent frosted glass), Glassy Light, Glassy Cyan, Glassy Amber, Solid Black, 50% Translucent Black, and Transparent modes, customizable font colors (White, Yellow, Cyan, Green, Amber), adjustable font size scaling, subtitle timing nudges, and a real-time live preview box.
  - **Pro Playback Controls & Stay-Open Functions Menu:** Frame-by-frame stepping, A-B looping, 0–2000 ms PCM audio sync delay, subtitle timing shift, online OpenSubtitles matching, Picture-in-Picture (PiP), Foldable Tabletop Flex mode, and a pinned **Functions Menu** that stays visible while scrolling or using any tool/sheet until explicitly dismissed (even during active playback).
- **Immersive Music Player, Pro Queue & Audio DSP:** Gapless crossfade playback, live waveform/bar visualizer, 10-band EQ (`TenBandEqAudioProcessor`), tube amplifier harmonics, spatial stereo widening, headphone crossfeed, ReplayGain, loudness normalization, embedded artwork/tag editor, lyrics editor, Audio Studio trimming/conversion, dedicated **Albums** view, full **Now Playing Queue** operations (**Move Up/Down**, **Move to Top/Bottom**, **Play Next**, **Play Last / Add to Queue**, **Shuffle Upcoming**, **Deduplicate**, **Clear Upcoming**, **Save Queue as Playlist**), and per-track/album/folder/playlist queuing.
- **Connected Music Services & Self-Hosted Cloud Streaming:** Connect **Subsonic / Navidrome / Airsonic** and **Jellyfin / Emby** servers or direct HTTP/HTTPS audio streams (credentials stored in hardware-backed **Android Keystore `AES-256-GCM`** vault), jump directly to connected **Cloud & NAS** drives, and launch popular online music services (**Spotify**, **YouTube Music**, **Apple Music**, **SoundCloud**, **Deezer**, **TIDAL**, **Amazon Music**) via installed app or HTTPS web player.

---

## 8. Native Documents & eBook Reader Suite (6 Modular Engines)
- **Library Engine (`LibraryEngine`):** Auto-discovers and indexes **EPUB, PDF, FB2, CBZ, MOBI/AZW, Markdown, HTML, and TXT** files across device folders; extracts OPF metadata & covers, PDF page counts, shelves/collections, favorites, search, sorting, and live reading status.
- **Document Engine (`DocumentEngine`):** Dedicated, cleanly separated engines working harmoniously through one session interface — **EPUB Engine** (native ZIP/OPF/NCX/NAV/XHTML parser, embedded images, full-text search), **PDF Engine** (`PdfRenderer` with LRU bitmap cache & pinch zoom), and **Other Formats Engine** (FB2, CBZ comic archive, MOBI/AZW fallback, Markdown, HTML, TXT).
- **Reading Engine (`ReadingEngine`):** Dynamic **Paged** (tap-zone page turns) & **Scroll** modes, typography customization (Serif/Sans/Mono, font size, line spacing, margins, alignment), 7 calm reading themes (**Parchment**, **Dark Wood**, **Sepia**, **Paper**, **Night**, **AMOLED**, **App Theme**), keep-screen-on, and automatic progress persistence.
- **Annotation Engine (`AnnotationEngine`):** Multi-color highlights, pinned chapter/page bookmarks, margin notes with passages, jump-to-annotation, and one-tap **Export to Markdown**.
- **Intelligence Engine (`IntelligenceEngine`):** Live **Dictionary** lookup (`DictionaryAPI`), multi-language **Translation** (14 languages via `MyMemory`), real Android **Text-to-Speech (TTS)** read-aloud with speed control, and offline on-device **ML Kit Text Recognition (OCR)** for PDF & CBZ pages.
- **Synchronisation Engine (`SyncEngine`):** Portable SHA-256 verified **`.pvbooks.zip` backup & restore** covering reader settings, library index, shelves, reading progress, highlights, bookmarks, and notes with **Merge** or **Overwrite** modes.

---

## 9. Code & Text IDE, Hex Editor & Engineering Workstation
- **Unified IDE Mode & File Chooser:** Switch seamlessly between the **26-Language Text & Code IDE** (regex Find & Replace, Go-to-Line, pinch-to-zoom, auto-indent, syntax switching, starter templates) and the **Hex & Binary Editor** (8/16-column grid, live multi-type Data Inspector, nibble keypad, 64 KiB random-access paging).
- **Developer & Diagnostics Suite:**
  - **Git Client (`JGit`):** Status, commits, branch switching, diffs, and remote sync.
  - **SQLite Browser:** Schema inspection, inline table editor, and SQL query runner.
  - **DEX / Smali Studio & APK Signer:** DEX inspection, Smali editing/recompilation, and v1/v2/v3 APK signing.
  - **Logcat Analyzer & Persistent Logging (`DPF/Logs/`):** Live logcat with crash highlights, `.log`/`.txt` import/export, and app-wide operational audit logs.

---

## 10. SP Flash Tool v5.2224 — MediaTek BROM/Preloader Flasher
- **USB OTG BROM & Preloader Handshake (`0x0E8D`):** Real USB CDC/ACM serial handshake (`MTK_ALLInOne_DA`), chip hardware-code identification, and scatter file (`Android_scatter.txt` / `.xml`) parsing.
- **Download, Readback, Format & Memory Test:** Flash selected partitions, dump regions to `DPF/SPFlash_Readbacks/`, run DRAM/EMMC/NAND checks, or perform Auto/Manual format.
- **God-Mode & Human-Readable Diagnostics:** Dedicated **God-Mode** toggle disables security signature restrictions and permits **Unsigned DA** binaries; failure logs translate low-level BROM status codes into clear, human-readable remediation steps alongside startup power/cable warnings.

---

## 11. Imager — Recovery Media Creator, USB Drive Repair & File Recovery
- **Official-Doc OS USB Creation (Windows 95–11 & Debian-Based Linux):**
  - **Windows 95 / 98 / Me:** MBR Active (`0x80`) + FAT16 (Win95 RTM/OSR1 ≤ 2 GB) or FAT32 LBA (`0x0C`) with DOS boot files and setup folders.
  - **Windows NT 4 / 2000 / XP / Server 2003:** MBR Active NTFS (`0x07`) or FAT32 LBA with `NTLDR` VBR tagging and El Torito / `I386` staging.
  - **Windows Vista / 7 / 8 / 8.1 / 10 / 11:** Parses **ECMA-167 / UDF Bridge** payloads (`sources/install.wim` / `.esd`, `/efi/boot/bootx64.efi`), checks FAT32's 4 GiB single-file ceiling automatically, and formats **GPT / MBR + NTFS** (with dynamic MFT sizing & `BOOTMGR` VBR) or **FAT32** with VFAT Long File Names.
  - **All Debian-Based Linux Distros (Debian, Ubuntu, Mint, Kali, Pop!_OS, MX Linux, Proxmox, Tails):** Official **ISOHybrid raw `dd`** block write from LBA 0 with post-write CRC32 verification (plus FAT32 live-extract fallback and built-in **OS Guide** presets). Also supports offline **Local Bootable `.IMG` Output** in `DPF/Imager_Output/`.
- **Safe & Destructive USB Drive Repair (`DriveRepairEngine`):**
  - **Diagnostics:** Inspects MBR `0x55AA` signature & partition bounds, Primary & Backup GPT IEEE CRC32 headers, volume dirty bits, SCSI `MODE SENSE` Write-Protect flags, and 5-zone LBA read latency probes.
  - **Safe Repair (Non-Destructive):** Restores missing `0x55AA` signatures, repairs Primary GPT from Backup GPT (or vice versa), clears volume dirty flags, and sends USB Bulk Reset + SCSI `MODE SELECT` software unlock sequences.
  - **Destructive Repair (Explicit Interactive Warning & Checkbox):** Clean partition table re-initialization or surface zero-fill + bad-sector stress test followed by clean MBR/GPT reformat.
- **Read-Only File Recovery Fallback (`DriveRecoveryEngine`):** When a damaged drive cannot be repaired or unlocked (e.g., physical switch or NAND wear-out read-only mode), issues zero writes while recovering intact and deleted **FAT16/FAT32**, **exFAT**, and **NTFS `$MFT`** catalog entries, inspecting **ext4** superblocks (`0xEF53`), running a full-capacity sector-aligned deep signature carver (`JPG`, `PNG`, `GIF`, `PDF`, `ZIP`, `MP3`, `MP4`, `SQLite`, `WAV`, up to 64 MiB per file) that skips bad sectors, or cloning a bad-sector-padded rescue `.img` into `DPF/Imager_Recovery/`. Includes USB link-speed (`USB 3.x / 2.0 / 1.1`), SCSI version/device-type, and multi-LUN hardware telemetry plus 1-tap handoff to PaneVault's dual-pane browser and Hex Editor.

