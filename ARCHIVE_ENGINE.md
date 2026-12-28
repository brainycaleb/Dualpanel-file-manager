# PaneVault Archive Engine Reference

Version: **20.0** · Package: `com.example.data.archive`

PaneVault includes a self-contained, zero-native-binary archive, compression, disc-image, split-volume, and structural repair subsystem implemented across four coordinated Kotlin engines:

| Component | File | Responsibility |
| :--- | :--- | :--- |
| **Core Archive Engine** | `ArchiveEngine.kt` | Magic-byte sniffing, listing, guarded extraction, creation, live ZIP mutation, atomic copy-on-write mutation, format conversion, SHA-256 sidecar output |
| **Integrity & Repair Engine** | `ArchiveRepairEngine.kt` | Deep CRC-32/stream integrity verification, EOCD detection, raw ZIP `PK\x03\x04` signature carving, 512-byte POSIX/ustar TAR block resync, stream prefix salvage |
| **Split Volume Helper** | `SplitArchiveHelper.kt` | Detection, completeness checking, ordering, and streaming reassembly of `.z01/.zip`, `.001/.002`, and `.partN.rar` multi-volume sets |
| **Disc & Raw Image Engine** | `DiscImageEngine.kt` | ISO-9660 + Joliet UCS-2 inspection/extraction/creation; MBR partition table + FAT12/FAT16/FAT32 + VFAT LFN inspection/extraction |
| **Archive Models** | `ArchiveModels.kt` | `ArchiveFormat`, `ArchiveCategory`, `ArchiveCompressionLevel`, `ZipEncryptionMode`, `ArchiveCreateOptions`, `ArchiveDetails`, reports |

---

## 1. Format Detection Pipeline (`ArchiveEngine.detectFormat`)

Format resolution avoids trusting filenames blindly when inspecting unknown payloads:

1. **Split suffix stripping:** `SplitArchiveHelper.stripSplitSuffix()` strips `.001`, `.z01`, or `.part1` before analyzing extensions, while `SplitArchiveHelper.findVolumeSet()` locates sibling volumes.
2. **Compound TAR extensions:** Checks `.tar.gz`/`.tgz`, `.tar.bz2`/`.tbz2`/`.tbz`, `.tar.xz`/`.txz`, `.tar.lzma`/`.tlz`, `.tar.z`/`.taz`, `.tar.lz4`, and `.tar.sz`.
3. **Container & package extensions:** Identifies `.deb` (`AR` magic verified), `.iso` (ISO-9660 PVD verified), `.img`, and ZIP-backed packages (`.jar`, `.war`, `.ear`, `.apk`, `.apkm`, `.xapk`, `.apks`, `.aab`, `.cbz`, `.epub`, `.pvaddon`, `.pvtheme`).
4. **Magic-byte sniffing (`sniffMagic`):** Reads up to 512 header bytes to match binary signatures (`PK\x03\x04` ZIP, `7z\xBC\xAF\x27\x1C` 7z, `Rar!\x1A\x07` RAR, `1F 8B` GZIP, `BZh` BZIP2, `FD 37 7A 58 5A 00` XZ, `1F 9D`/`1F A0` Unix Z, `04 22 4D 18` LZ4 frame, `FF 06 00 00 sNaPpY` Snappy frame, `!<arch>\n` AR, `070701/02/07` CPIO, offset-257 `ustar` TAR).
5. **Compressed TAR stream peeking (`looksLikeCompressedTar`):** For GZIP/BZIP2/XZ streams without an explicit `.tar.*` name, decompresses the first 512 bytes in-memory to check for a `ustar` header at byte 257.

---

## 2. Comprehensive Format & Capability Matrix

| Format (`ArchiveFormat`) | Extensions | Magic Signature | Read / Extract | Create | Edit (Add/Del/Ren) | Password / Encryption | Split Volumes | Integrity Verify | Automated Repair |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| **ZIP** | `.zip`, `.zipx` | `50 4B 03 04` | Yes | Yes (0–9) | Native in-place | AES-256 & ZipCrypto | `.z01/.zip` or `.001` | CRC-32 + EOCD | Raw LFH carve + CD rebuild |
| **ZIP (Store)** | `.zip` | `50 4B 03 04` | Yes | Yes (Level 0) | Native in-place | AES-256 & ZipCrypto | `.z01/.zip` or `.001` | CRC-32 + EOCD | Raw LFH carve + CD rebuild |
| **7-Zip** | `.7z` | `37 7A BC AF 27 1C` | Yes | Yes (LZMA2) | Atomic rebuild | AES-256 (read/repack) | Numeric `.001` | 7z CRC-32 | Entry salvage → clean ZIP |
| **TAR** | `.tar` | `ustar` @ +257 | Yes | Yes (POSIX) | Atomic rebuild | — | Numeric `.001` | Block EOF/CRC | 512B header resync |
| **TAR.GZ** | `.tar.gz`, `.tgz` | `1F 8B` → `ustar` | Yes | Yes (1–9) | Atomic rebuild | — | Numeric `.001` | Stream + TAR | Lenient GZIP + TAR resync |
| **TAR.BZ2** | `.tar.bz2`, `.tbz2` | `42 5A 68` → `ustar` | Yes | Yes (1–9) | Atomic rebuild | — | Numeric `.001` | Stream + TAR | Lenient BZIP2 + TAR resync |
| **TAR.XZ** | `.tar.xz`, `.txz` | `FD 37 7A 58 5A 00` | Yes | Yes (0–9) | Atomic rebuild | — | Numeric `.001` | Stream + TAR | Lenient XZ + TAR resync |
| **TAR.LZMA** | `.tar.lzma`, `.tlz` | LZMA → `ustar` | Yes | Yes | Atomic rebuild | — | Numeric `.001` | Stream + TAR | Lenient LZMA + TAR resync |
| **ISO-9660** | `.iso` | `CD001` @ 32769 | Yes (Joliet) | Yes (Joliet UCS-2) | Atomic rebuild | — | Numeric `.001` | Structure | — |
| **CPIO** | `.cpio` | `070701`/`02`/`07` | Yes | Yes (New ASCII) | Atomic rebuild | — | Numeric `.001` | Entry stream | — |
| **AR** | `.ar` | `!<arch>\n` | Yes | Yes (BSD long) | Atomic rebuild | — | Numeric `.001` | Entry stream | — |
| **GZIP** | `.gz`, `.gzip` | `1F 8B` | Yes | Yes (1–9) | Upgrades to `TAR.GZ` | — | Numeric `.001` | Trailer CRC | Lenient prefix salvage |
| **BZIP2** | `.bz2`, `.bzip2` | `42 5A 68` | Yes | Yes (1–9) | Upgrades to `TAR.BZ2` | — | Numeric `.001` | Block CRC | Lenient prefix salvage |
| **XZ** | `.xz` | `FD 37 7A 58 5A 00` | Yes | Yes (0–9) | Upgrades to `TAR.XZ` | — | Numeric `.001` | Checksum | Lenient prefix salvage |
| **LZMA** | `.lzma` | `5D 00 ...` | Yes | Yes | Upgrades to `TAR.LZMA` | — | Numeric `.001` | Stream EOF | Lenient prefix salvage |
| **RAR** | `.rar`, `.cbr` | `52 61 72 21 1A 07` | Read (RAR4) | Convert to ZIP/7Z | Read-only | Password (RAR4) | `.part1.rar` inspect | Stream/CRC | Entry salvage → clean ZIP |
| **Disk IMG** | `.img` | MBR + FAT BPB | Read (FAT12/16/32) | — | Read-only | — | — | Boot sector | — |
| **JAR / APK / XAPK** | `.jar`, `.apk`, `.xapk`, `.apkm`, `.pvaddon` | `50 4B 03 04` | Yes | Use ZIP | Native ZIP edit | Zip4j compatible | — | CRC-32 + EOCD | Raw LFH carve + CD rebuild |
| **DEB** | `.deb` | `!<arch>\n` | Read (`ar` + tar) | — | Read-only | — | — | AR header | — |
| **Brotli** | `.br` | Stream | Read / Extract | — | Read-only | — | — | Stream EOF | — |
| **LZ4 Framed** | `.lz4`, `.tar.lz4` | `04 22 4D 18` | Read / Extract | — | Read-only | — | — | Frame checksum | — |
| **Snappy Framed** | `.sz`, `.tar.sz` | `FF 06 00 00 sNaPpY` | Read / Extract | — | Read-only | — | — | Stream CRC | — |
| **Unix Compress** | `.Z`, `.tar.Z` | `1F 9D` / `1F A0` | Read / Extract | — | Read-only | — | — | LZW stream | — |

---

## 3. Split Volume Handling (`SplitArchiveHelper`)

PaneVault supports both creation and automatic extraction/inspection/verification of multi-part archives:

- **Native ZIP Split (`.z01`, `.z02`, …, `.zip`):** Created directly via `Zip4jFile.createSplitZipFile(..., splitLength)` (minimum part size 64 KB).
- **Generic Numeric Split (`.001`, `.002`, …):** Supported for **every** writable format (`7z`, `TAR`, `TAR.GZ/BZ2/XZ/LZMA`, `ISO`, `CPIO`, `AR`, `GZIP`, `BZIP2`, `XZ`, `LZMA`, and optional numeric ZIP split).
- **Missing-part Diagnostics:** When any volume is absent (`!volumeSet.isComplete`), `inspect()` and `verifyIntegrity()` report the exact missing part filenames before extraction fails.

---

## 4. Security & Anti-Corruption Guarantees

1. **Zip-Slip Traversal Defense (`resolveSafeChild` & `sanitizeEntryName`):**
   - Backslashes normalized to `/`; leading `/`, `./`, and null bytes stripped; any path segment equal to `..` fails canonical containment checks (`canonDest.startsWith(canonRoot + File.separator)`).
2. **Decompression Bomb & Resource Exhaustion Caps:**
   - Inspection limit: `MAX_ENTRIES_INSPECT = 2,000` entries (fast listing for multi-gigabyte archives without OOM).
   - Extraction entry limit: `MAX_ENTRIES_EXTRACT = 100,000` entries.
   - Extraction byte ceiling: `MAX_EXTRACT_BYTES = 20 GiB` running counter checked on every `64 KB` I/O chunk.
3. **Atomic Copy-on-Write Mutations (`rebuildArchiveWithMutation`):**
   - Non-ZIP edits extract into an isolated `.pv_edit_<ts>` directory, apply deletes/renames/new folders/additions, pack to `.pv_out_<ts>.<ext>`, and atomically swap over the target only after full success.
4. **Non-Destructive Structural Repair (`ArchiveRepairEngine`):**
   - Never overwrites the damaged input archive; always writes `<stem>_repaired.<ext>` (`.zip` or matching TAR/stream format) alongside detailed entry-by-entry recovery counts (`recoveredEntries`, `salvagedPartialEntries`, `skippedEntries`).
5. **Checksum Sidecar (`generateChecksumSidecar`):**
   - Optionally writes `<archive>.sha256` formatted as `<64-hex-sha256>  <filename>` compatible with standard Linux `sha256sum -c`.
