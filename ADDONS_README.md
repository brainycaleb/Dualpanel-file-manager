# PaneVault Add-on Package Developer Guide

PaneVault supports loadable **`.pvaddon`** add-on packages so you can add new tools,
batch workflows, file generators, 10-band EQ presets, and metadata taggers **without
rebuilding or rewriting the app**.

> **Security & Policy Model**: Add-ons are **declarative, sandboxed data packages**
> (ZIP archives containing JSON + optional text templates). Executable code files
> (`.dex`, `.jar`, `.so`, `.apk`, `.aab`, `.class`, `.exe`, `.bat`, `.cmd`, `.ps1`, `.sh`)
> are automatically blocked at install time.

---

## 1. Package Structure

Create a folder with a `manifest.json` (plus optional `README.md` and `assets/` templates)
and zip it with the **`.pvaddon`** or **`.pvaddon.zip`** extension:

```text
my_addon/
├── manifest.json       # Required — metadata + action definitions
├── README.md           # Optional — shown inside the Add-on Manager
└── assets/             # Optional — templates referenced by templateAsset
    └── brief_template.md
```

You can also import a standalone **`my_addon.pvaddon.json`** manifest directly.

### Packaging Command
```bash
cd my_addon && zip -r ../my_addon.pvaddon manifest.json README.md assets/
```

---

## 2. How to Load an Add-on into PaneVault

1. Place your `.pvaddon` file in any folder visible in PaneVault (such as the **`Addons`** drive root).
2. **Either**:
   - **Tap** the `.pvaddon` / `.pvaddon.zip` / `.pvaddon.json` file directly in either pane to install it, **or**
   - Tap **Add-ons** in the bottom toolbar (or **Settings → Add-on Packages**) and press **Import Package**.
3. Use the **Add-on Manager** to:
   - Enable or disable installed add-ons
   - Inspect declared permissions, actions, and bundled `README.md`
   - Run actions globally (or on your currently selected files/folders)
   - Generate a starter `my_custom_addon_template.pvaddon` package in `Addons/`
   - Uninstall packages cleanly

---

## 3. Complete `manifest.json` Example

```json
{
  "id": "com.example.my_custom_addon",
  "name": "My Custom Add-on",
  "version": "1.0.0",
  "author": "Your Name",
  "apiVersion": 1,
  "category": "Utility",
  "icon": "auto_fix",
  "accentColor": "#2BB673",
  "description": "Adds a Markdown brief generator and line-cleanup pipeline.",
  "permissions": ["read_selected", "create_files"],
  "actions": [
    {
      "id": "create_brief",
      "name": "New Project Brief",
      "description": "Generates a Markdown brief from a bundled template.",
      "type": "generate_file",
      "targets": ["none", "directory"],
      "outputMode": "save_as_new",
      "outputFileName": "brief_{{slug}}.md",
      "templateAsset": "assets/brief_template.md",
      "inputs": [
        { "key": "title", "label": "Project Title", "defaultValue": "Launch Plan" },
        { "key": "slug", "label": "File Slug", "defaultValue": "launch_plan" },
        { "key": "status", "label": "Status", "defaultValue": "Draft", "options": ["Draft", "In Review", "Approved"] }
      ]
    },
    {
      "id": "clean_notes",
      "name": "Clean & Sort Lines",
      "description": "Trims whitespace, removes blank and duplicate lines, and sorts A→Z.",
      "type": "text_transform",
      "targets": ["text"],
      "outputMode": "preview",
      "outputSuffix": "_cleaned",
      "steps": [
        { "op": "trim_lines" },
        { "op": "strip_blank_lines" },
        { "op": "unique_lines" },
        { "op": "sort_lines" }
      ]
    }
  ]
}
```

### Top-level Fields
| Field | Required | Description |
| --- | :---: | --- |
| `id` | Yes | Unique ID (`3–80` chars: letters, digits, `.`, `_`, `-`). |
| `name` | Yes | Display name in Add-on Manager. |
| `version` | No | Version string (default `"1.0.0"`). |
| `author` | No | Author or team name. |
| `apiVersion` | No | Manifest schema version (currently `1`). |
| `category` | No | Grouping label (e.g. `"Text & Code"`, `"Audio & DSP"`, `"Utility"`). |
| `icon` | No | `extension`, `code`, `equalizer`, `verified`, `auto_fix`, `bolt`, `description`, `palette`, `folder`. |
| `accentColor` | No | Hex color string (e.g. `"#4F7CFF"`). |
| `permissions` | No | Human-readable capability badges shown before running (`read_selected`, `create_files`, `rename_files`, `write_metadata`, `audio_eq`). |
| `actions` | Yes | Array of 1–32 executable declarative actions. |

---

## 4. Supported Action Types

### `text_transform`
Runs an ordered pipeline of safe transforms on the selected text, code, JSON, CSV, or Markdown file.

Supported `steps[].op` values:
- Line ops: `trim_lines`, `strip_blank_lines`, `sort_lines`, `sort_lines_desc`, `unique_lines`, `reverse_lines`, `number_lines`
- Case ops: `uppercase`, `lowercase`, `titlecase`
- JSON ops: `prettify_json`, `minify_json`
- Search & wrap: `find_replace` (`arg1`, `arg2`, `ignoreCase`), `regex_replace` (`arg1`, `arg2`, `ignoreCase`), `add_prefix` (`arg1`), `add_suffix` (`arg1`), `wrap_template` (`arg1` containing `{{content}}`)
- Encoding: `base64_encode`, `base64_decode`, `url_encode`, `url_decode`

### `file_report`
Audits selected files or the active directory and generates a **Markdown**, **JSON**, or **CSV** report:
- `reportFormat`: `"markdown"`, `"json"`, or `"csv"`
- `includeHashes`: Computes SHA-256 checksums (capped at 25 MB per file)
- `includeDuplicates`: Groups files with identical SHA-256 hashes
- `includeTextStats`: Includes line and word counts for text files

### `batch_rename`
Renames selected items with a mandatory **before → after preview** before applying:
- Tokens: `{name}`, `{ext}`, `{index}`, `{index:02d}`, `{index:03d}`, `{date}`, `{parent}`, `{prefix}`, `{suffix}`
- `renameRule.case`: `"keep"`, `"lower"`, or `"upper"`
- `renameRule.find` / `renameRule.replace`: Optional literal replacement

### `generate_file`
Creates a new file from an inline `template` string or a bundled `templateAsset` (e.g. `"assets/note.md"`).
All interactive `inputs` are substituted using `{{input_key}}` alongside built-in `{{date}}` and `{{timestamp}}`.

### `metadata_preset`
Applies multimedia tags (`artist`, `album`, `genre`, `mood`, `bpm`, `year`, `comment`, `copyright`) to selected audio, video, or image files via PaneVault's EXIF/ID3v2/metadata index repository.

### `audio_eq_preset`
Pushes a custom 10-band equalizer curve (`31 Hz`–`16 kHz`, `-12..+12 dB`), preamp gain, and optional crossfade (`0..30s`) directly into PaneVault's real-time DSP audio player.

---

## 5. Interactive Inputs

Include `"inputs"` on any action to prompt the user with a typed form before running:
```json
"inputs": [
  { "key": "prefix", "label": "Prefix", "defaultValue": "PV_" },
  { "key": "case", "label": "Case", "defaultValue": "keep", "options": ["keep", "lower", "upper"] }
]
```
Substitute values inside `steps`, `template`, `outputFileName`, or `renameRule` using `{{key}}`.

---

## 6. Pre-bundled Starter Add-ons

PaneVault seeds three ready-to-use `.pvaddon` packages in `Addons/` on first launch:
1. **Text Toolkit Pro** (`text_toolkit.pvaddon`) — JSON prettify, trim/dedupe/sort, Base64 encode, Find & Replace, release checklist generator.
2. **Audio Mastering Pack** (`audio_mastering.pvaddon`) — `Club Punch`, `Podcast Warmth`, and `Late Night Vinyl` 10-band EQ presets + Lo-Fi BPM/Mood batch tagger.
3. **Vault Auditor** (`vault_auditor.pvaddon`) — SHA-256 & duplicate-hash audit reports + smart sequential batch rename.

---

## 7. Security & Size Limits
- Max files per archive: **64**
- Max single file uncompressed size: **2 MB**
- Max total uncompressed archive size: **8 MB**
- Path traversal (`../`) and escaping entries are blocked.
- Executable extensions (`.dex`, `.jar`, `.so`, `.apk`, `.aab`, `.class`, `.exe`, `.dll`, `.dylib`, `.elf`, `.bat`, `.cmd`, `.ps1`, `.sh`) are rejected.
