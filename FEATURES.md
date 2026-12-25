# PaneVault (`com.aistudio.panevault.xktqrm`) — Functions & Capabilities

**PaneVault** (v4.0) is a dual-pane Android file manager, archive workstation, multimedia suite, remote storage client, developer utility, and firmware/database IDE built with Kotlin and Jetpack Compose (Material Design 3). It is optimized for small screens, standard phones, foldables, flips, tablets, ChromeOS, and Android Desktop (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`).

---

## 1. Operating Modes
- **Everyday Mode:** Fast, clean, intuitive file management focused on daily folders, media, and quick operations.
- **Power-User Mode:** Root explorer, archives, networking, selection baskets, and advanced batch operations.
- **Workstation Mode:** Full IDE with syntax highlighting across 18+ languages, firmware/partition inspection, SQLite database explorer & comparison, APK engineering suite, and log analysis tools.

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
- **Pinned Bookmarks:**
  - One-tap pin/unpin for active folders with atomic JSON persistence
- **Multi-Backend Storage Access:**
  - **Local / Internal Storage** (`MANAGE_EXTERNAL_STORAGE` + workspace sandbox)
  - **Storage Access Framework (SAF)** with folder mounting, USB/external drive detection (`StorageVolumeMonitor`)
  - **Root Mode (`su`)** with automatic root binary detection (`RootShellManager`) and elevated read/write/shell execution
- **Navigation, Highlighting & Inline High-Density Info:**
  - Clickable breadcrumb path segments and back-stack history
  - **Right-to-Left Swipe Back:** Swipe from right to left anywhere inside view areas to revert cleanly to the previous folder
  - **Inline High-Density Information Toggle:** Precision micro-toggle before every storage drive, folder, and file that slides down a compact monospace strip directly underneath displaying size, modification date, permissions, file type, `SHA-256`, and `MD5` checksums
- **Selection Basket:**
  - Collect files from different directories into a temporary selection basket and perform batch copy, move, delete, zip, rename, or comparison operations on the entire collection

---

## 3. Reliability, Exceptionally Robust Operations & Conflict Resolution
- **Crash & Interruption Recovery:**
  - Detects abrupt storage disconnection, app termination, or device reboots during transfers, presenting an interactive recovery menu on next launch to resume or recover damaged files
- **Intelligent Conflict Resolution:**
  - When copying or moving folders with numerous conflicts, offers batch decisions: Replace all, Skip all, Keep both (with auto-generated safe filenames like `file (1).ext`), Compare, and Show only conflicts
- **Copy Verification & Smart Transfer:**
  - Smart copy detects identical source & destination files to avoid redundant I/O; smart move uses atomic rename where possible; optional SHA-256 copy verification guarantees data integrity

---

## 4. Workstation IDE & Advanced Code Editing
- **Multi-Language IDE & Syntax Highlighting:**
  - Full syntax highlighting, auto-indentation, bracket matching, code folding, minimap, undo history, line numbers, and multi-tab editing across **Java, Kotlin, JavaScript, TypeScript, Python, C/C++, Rust, Go, HTML/CSS, XML, JSON, YAML, TOML, Shell/Bash, PHP, SQL, Smali, and Assembly**
- **Find & Replace:** Regex and multi-file search capabilities
- **Diff Viewer:** Compare code revisions and merge changes side-by-side

---

## 5. Firmware, Partition & File Signature Analysis
- **File Signature Database (Magic Bytes):**
  - Identifies file types and correct extensions for files with missing or incorrect extensions (`ZIP`, `ELF`, `PNG`, `JPEG`, `PDF`, `GZIP`, `7Z`, `RAR`, `OGG`, `MP3`, `SQLite`, `DEX`, etc.)
- **Partition Image Inspector:**
  - Inspects raw disk and partition images without mounting or modifying them, parsing MBR partition tables, Android boot image headers (`ANDROID!`), and Android sparse images (`0xED26FF3A`), alongside MD5 and SHA-256 checksum calculation

---

## 6. Database & Structured Data Tools
- **SQLite Database Explorer:**
  - Browse SQLite databases, inspect table schemas and row counts, execute custom SQL queries, and view results in a scrollable table grid
- **Database Comparison:**
  - Compares two SQLite database files, identifying added, removed, and modified tables, records, and schemas
- **Structured Data Viewers:**
  - JSON, XML, YAML, CSV, and TOML validation, pretty-printing, and search/filtering

---

## 7. Log Analysis & Debugging Tools
- **Logcat & Crash Log Viewer:**
  - Inspect system logs, logcat captures, crash dumps, and ANR reports
- **Filtering & Search:**
  - Filter logs by severity (`V`, `D`, `I`, `W`, `E`), process ID, tag, or regex keyword search

---

## 8. Low-RAM Optimization & System Polish
- **Memory-Pressure Engineering:**
  - RGB_565 bitmap decoding, bounded memory caches, and responsive `onTrimMemory` cache pruning
- **Theme Studio:**
  - Custom color palettes, glass opacity, and dynamic typography tokens
