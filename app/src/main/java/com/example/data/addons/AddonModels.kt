package com.example.data.addons

import androidx.compose.runtime.Immutable

enum class AddonActionType(val wireName: String, val displayLabel: String) {
    TEXT_TRANSFORM("text_transform", "Text Transform"),
    FILE_REPORT("file_report", "File Report"),
    BATCH_RENAME("batch_rename", "Batch Rename"),
    GENERATE_FILE("generate_file", "Generate File"),
    METADATA_PRESET("metadata_preset", "Metadata Preset"),
    AUDIO_EQ_PRESET("audio_eq_preset", "Audio EQ Preset");

    companion object {
        fun fromWire(raw: String): AddonActionType? =
            entries.firstOrNull { it.wireName.equals(raw.trim(), ignoreCase = true) }
    }
}

enum class AddonTargetType(val wireName: String) {
    ANY("any"),
    NONE("none"),
    TEXT("text"),
    AUDIO("audio"),
    VIDEO("video"),
    IMAGE("image"),
    MEDIA("media"),
    DIRECTORY("directory"),
    MULTI_FILE("multi_file");

    companion object {
        fun fromWire(raw: String?): AddonTargetType =
            entries.firstOrNull { it.wireName.equals(raw?.trim(), ignoreCase = true) } ?: ANY
    }
}

enum class AddonOutputMode(val wireName: String) {
    PREVIEW("preview"),
    SAVE_AS_NEW("save_as_new"),
    OVERWRITE("overwrite"),
    SAVE_TO_OPPOSITE("save_to_opposite");

    companion object {
        fun fromWire(raw: String?): AddonOutputMode =
            entries.firstOrNull { it.wireName.equals(raw?.trim(), ignoreCase = true) } ?: PREVIEW
    }
}

@Immutable
data class AddonInputField(
    val key: String,
    val label: String,
    val defaultValue: String = "",
    val placeholder: String = "",
    val options: List<String> = emptyList(),
    val multiline: Boolean = false
)

@Immutable
data class AddonStep(
    val op: String,
    val arg1: String = "",
    val arg2: String = "",
    val ignoreCase: Boolean = false
)

@Immutable
data class AddonEqPreset(
    val presetName: String,
    val preampDb: Float = 0f,
    val bandsDb: List<Float> = List(10) { 0f },
    val crossfadeSeconds: Int? = null
)

@Immutable
data class AddonMetadataPreset(
    val artist: String? = null,
    val album: String? = null,
    val genre: String? = null,
    val mood: String? = null,
    val bpm: Int? = null,
    val year: String? = null,
    val comment: String? = null,
    val copyright: String? = null
)

@Immutable
data class AddonAction(
    val id: String,
    val name: String,
    val description: String,
    val type: AddonActionType,
    val targets: List<AddonTargetType> = listOf(AddonTargetType.ANY),
    val extensions: List<String> = emptyList(),
    val outputMode: AddonOutputMode = AddonOutputMode.PREVIEW,
    val outputFileName: String = "",
    val outputSuffix: String = "_addon",
    val outputExtension: String = "",
    val inputs: List<AddonInputField> = emptyList(),
    val steps: List<AddonStep> = emptyList(),
    val template: String = "",
    val templateAsset: String = "",
    val reportFormat: String = "markdown",
    val includeHashes: Boolean = false,
    val includeDuplicates: Boolean = false,
    val includeTextStats: Boolean = true,
    val renamePattern: String = "{prefix}{name}{suffix}.{ext}",
    val renameFind: String = "",
    val renameReplace: String = "",
    val renameCase: String = "keep",
    val eqPreset: AddonEqPreset? = null,
    val metadataPreset: AddonMetadataPreset? = null
)

@Immutable
data class AddonPackage(
    val id: String,
    val name: String,
    val version: String,
    val author: String,
    val description: String,
    val apiVersion: Int = 1,
    val category: String = "Utility",
    val icon: String = "extension",
    val accentHex: String = "#4F7CFF",
    val permissions: List<String> = emptyList(),
    val actions: List<AddonAction> = emptyList(),
    val readmeContent: String = "",
    val installDirPath: String,
    val sourceFileName: String = "",
    val isEnabled: Boolean = true,
    val isBuiltInStarter: Boolean = false,
    val installedAtMillis: Long = 0L
)

@Immutable
data class RenamePreviewItem(
    val nodeId: String,
    val oldName: String,
    val newName: String,
    val path: String
)

sealed interface AddonExecutionResult {
    data class TextPreview(
        val title: String,
        val content: String,
        val suggestedFileName: String,
        val canSaveToActive: Boolean = true,
        val canSaveToOpposite: Boolean = true,
        val savedPath: String? = null
    ) : AddonExecutionResult

    data class RenamePreview(
        val title: String,
        val items: List<RenamePreviewItem>
    ) : AddonExecutionResult

    data class StatusMessage(
        val title: String,
        val message: String,
        val refreshPanes: Boolean = true
    ) : AddonExecutionResult
}
