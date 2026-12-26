package com.example.data.dev

import com.android.tools.smali.baksmali.Adaptors.ClassDefinition
import com.android.tools.smali.baksmali.Baksmali
import com.android.tools.smali.baksmali.BaksmaliOptions
import com.android.tools.smali.baksmali.formatter.BaksmaliWriter
import com.android.tools.smali.dexlib2.DexFileFactory
import com.android.tools.smali.dexlib2.Opcodes
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.writer.builder.DexBuilder
import com.android.tools.smali.dexlib2.writer.io.FileDataStore
import com.android.tools.smali.smali.Smali
import com.android.tools.smali.smali.SmaliOptions
import com.android.tools.smali.smali.smaliFlexLexer
import com.android.tools.smali.smali.smaliParser
import com.android.tools.smali.smali.smaliTreeWalker
import com.example.data.ops.OperationLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.antlr.runtime.CommonTokenStream
import org.antlr.runtime.RecognitionException
import org.antlr.runtime.tree.CommonTree
import org.antlr.runtime.tree.CommonTreeNodeStream
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.StringReader
import java.io.StringWriter
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

data class DexEntryInfo(
    val name: String,
    val sizeBytes: Long
)

data class DexClassSummary(
    val descriptor: String,
    val displayName: String,
    val packageName: String,
    val superClass: String,
    val methodCount: Int,
    val fieldCount: Int,
    val accessFlags: Int
)

data class DexInspectionReport(
    val sourceFile: File,
    val dexEntryName: String,
    val apiLevel: Int,
    val classCount: Int,
    val methodTotal: Int,
    val fieldTotal: Int,
    val classes: List<DexClassSummary>
)

data class SmaliDiagnostic(
    val line: Int,
    val column: Int,
    val message: String,
    val isError: Boolean = true
)

data class SmaliBuildResult(
    val success: Boolean,
    val outputFile: File? = null,
    val diagnostics: List<SmaliDiagnostic> = emptyList(),
    val summary: String = ""
)

/**
 * Genuine DEX bytecode inspection, baksmali disassembly (decompilation),
 * and smali assembly (recompilation) engine backed by Google's smali/baksmali/dexlib2.
 */
object DexSmaliEngine {

    fun descriptorToDisplayName(descriptor: String): String =
        descriptor.removePrefix("L").removeSuffix(";").replace('/', '.')

    fun descriptorToPackage(descriptor: String): String {
        val full = descriptorToDisplayName(descriptor)
        return if (full.contains('.')) full.substringBeforeLast('.') else "(default)"
    }

    suspend fun listDexEntries(file: File): Result<List<DexEntryInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            require(file.exists() && file.canRead()) { "File not accessible: ${file.name}" }
            when {
                file.extension.equals("dex", ignoreCase = true) -> {
                    listOf(DexEntryInfo(file.name, file.length()))
                }
                else -> {
                    ZipFile(file).use { zf ->
                        zf.entries().asSequence()
                            .filter { !it.isDirectory && it.name.endsWith(".dex", ignoreCase = true) }
                            .map { DexEntryInfo(it.name, it.size.coerceAtLeast(0L)) }
                            .sortedBy { it.name }
                            .toList()
                    }
                }
            }
        }
    }

    private fun loadDexFile(sourceFile: File, dexEntryName: String, apiLevel: Int): DexBackedDexFile {
        val opcodes = Opcodes.forApi(apiLevel)
        return if (sourceFile.extension.equals("dex", ignoreCase = true)) {
            DexFileFactory.loadDexFile(sourceFile, opcodes)
        } else {
            val container = DexFileFactory.loadDexContainer(sourceFile, opcodes)
            val entry = container.getEntry(dexEntryName)
                ?: throw IllegalArgumentException("DEX entry '$dexEntryName' not found in ${sourceFile.name}")
            entry.dexFile as DexBackedDexFile
        }
    }

    suspend fun inspectDex(
        sourceFile: File,
        dexEntryName: String,
        apiLevel: Int = 34
    ): Result<DexInspectionReport> = withContext(Dispatchers.IO) {
        runCatching {
            val dex = loadDexFile(sourceFile, dexEntryName, apiLevel)
            var methods = 0
            var fields = 0
            val classes = dex.classes.map { cls ->
                val mc = cls.methods.count()
                val fc = cls.fields.count()
                methods += mc
                fields += fc
                DexClassSummary(
                    descriptor = cls.type,
                    displayName = descriptorToDisplayName(cls.type),
                    packageName = descriptorToPackage(cls.type),
                    superClass = cls.superclass?.let { descriptorToDisplayName(it) }.orEmpty(),
                    methodCount = mc,
                    fieldCount = fc,
                    accessFlags = cls.accessFlags
                )
            }.sortedBy { it.displayName }

            DexInspectionReport(
                sourceFile = sourceFile,
                dexEntryName = dexEntryName,
                apiLevel = apiLevel,
                classCount = classes.size,
                methodTotal = methods,
                fieldTotal = fields,
                classes = classes
            )
        }
    }

    suspend fun decompileClassToSmali(
        sourceFile: File,
        dexEntryName: String,
        classDescriptor: String,
        apiLevel: Int = 34
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val dex = loadDexFile(sourceFile, dexEntryName, apiLevel)
            val target: ClassDef = dex.classes.firstOrNull { it.type == classDescriptor }
                ?: throw IllegalArgumentException("Class not found: $classDescriptor")
            val opts = BaksmaliOptions().apply {
                this.apiLevel = apiLevel
                debugInfo = true
                parameterRegisters = true
                localsDirective = true
                sequentialLabels = true
                codeOffsets = false
            }
            val sw = StringWriter()
            val bw = BaksmaliWriter(sw)
            try {
                val classDef = ClassDefinition(opts, target)
                classDef.writeTo(bw)
            } finally {
                runCatching { bw.close() }
            }
            OperationLog.debug("DexSmali", "Decompiled class $classDescriptor", detail = "dex=$dexEntryName, api=$apiLevel")
            sw.toString()
        }.onFailure { err ->
            OperationLog.error("DexSmali", "Decompile failed: $classDescriptor", err)
        }
    }

    suspend fun decompileDexToDirectory(
        sourceFile: File,
        dexEntryName: String,
        outputDir: File,
        apiLevel: Int = 34,
        maxJobs: Int = 2
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            if (!outputDir.exists()) outputDir.mkdirs()
            val dex = loadDexFile(sourceFile, dexEntryName, apiLevel)
            val opts = BaksmaliOptions().apply {
                this.apiLevel = apiLevel
                debugInfo = true
                parameterRegisters = true
                localsDirective = true
                sequentialLabels = true
            }
            val ok = Baksmali.disassembleDexFile(dex, outputDir, maxJobs, opts)
            require(ok) { "baksmali completed with errors." }
            dex.classes.size
        }
    }

    fun validateSmaliSource(smaliSource: String, apiLevel: Int = 34): List<SmaliDiagnostic> {
        val diagnostics = mutableListOf<SmaliDiagnostic>()
        runCatching {
            val lexer = smaliFlexLexer(StringReader(smaliSource), apiLevel)
            val tokens = CommonTokenStream(lexer)
            val parser = smaliParser(tokens).apply {
                setApiLevel(apiLevel)
                setVerboseErrors(true)
            }
            val result = parser.smali_file()
            if (parser.numberOfSyntaxErrors > 0 || lexer.numberOfSyntaxErrors > 0) {
                diagnostics.add(
                    SmaliDiagnostic(
                        line = 1,
                        column = 0,
                        message = "Smali syntax errors detected (parser: ${parser.numberOfSyntaxErrors}, lexer: ${lexer.numberOfSyntaxErrors})."
                    )
                )
            } else {
                val tree = result.tree as? CommonTree
                if (tree != null) {
                    val treeStream = CommonTreeNodeStream(tree).apply { setTokenStream(tokens) }
                    val builder = DexBuilder(Opcodes.forApi(apiLevel))
                    val walker = smaliTreeWalker(treeStream).apply {
                        setApiLevel(apiLevel)
                        setDexBuilder(builder)
                    }
                    walker.smali_file()
                    if (walker.numberOfSyntaxErrors > 0) {
                        diagnostics.add(
                            SmaliDiagnostic(1, 0, "Tree walker found ${walker.numberOfSyntaxErrors} bytecode error(s).")
                        )
                    }
                }
            }
        }.onFailure { err ->
            val rec = err as? RecognitionException
            diagnostics.add(
                SmaliDiagnostic(
                    line = (rec?.line ?: 1).coerceAtLeast(1),
                    column = (rec?.charPositionInLine ?: 0).coerceAtLeast(0),
                    message = err.message ?: err.javaClass.simpleName
                )
            )
        }
        return diagnostics
    }

    suspend fun assembleSingleSmaliToDex(
        smaliSource: String,
        outputDexFile: File,
        apiLevel: Int = 34
    ): SmaliBuildResult = withContext(Dispatchers.IO) {
        try {
            val tempSmaliDir = File(outputDexFile.parentFile ?: outputDexFile.absoluteFile.parentFile, ".pv_smali_tmp_${System.currentTimeMillis()}")
            tempSmaliDir.mkdirs()
            try {
                File(tempSmaliDir, "Edited.smali").writeText(smaliSource)
                val opts = SmaliOptions().apply {
                    this.apiLevel = apiLevel
                    this.outputDexFile = outputDexFile.absolutePath
                }
                val ok = Smali.assemble(
                    opts,
                    listOf(File(tempSmaliDir, "Edited.smali").absolutePath)
                )
                if (!ok) {
                    val diags = validateSmaliSource(smaliSource, apiLevel)
                    SmaliBuildResult(
                        success = false,
                        diagnostics = diags.ifEmpty { listOf(SmaliDiagnostic(1, 0, "Assembly failed. Check Smali directives and registers.")) },
                        summary = "Smali assembly failed."
                    )
                } else {
                    SmaliBuildResult(
                        success = true,
                        outputFile = outputDexFile,
                        summary = "Assembled ${outputDexFile.name} (${outputDexFile.length()} bytes)"
                    )
                }
            } finally {
                tempSmaliDir.deleteRecursively()
            }
        } catch (e: Exception) {
            SmaliBuildResult(
                success = false,
                diagnostics = listOf(SmaliDiagnostic(1, 0, e.message ?: "Assembly error")),
                summary = e.message ?: "Assembly error"
            )
        }
    }

    suspend fun recompileSmaliDirToDex(
        smaliDir: File,
        outputDexFile: File,
        apiLevel: Int = 34,
        jobs: Int = 2
    ): SmaliBuildResult = withContext(Dispatchers.IO) {
        try {
            require(smaliDir.exists() && smaliDir.isDirectory) { "Smali directory not found: ${smaliDir.absolutePath}" }
            val opts = SmaliOptions().apply {
                this.apiLevel = apiLevel
                this.outputDexFile = outputDexFile.absolutePath
                this.jobs = jobs
                this.verboseErrors = true
            }
            val ok = Smali.assemble(opts, listOf(smaliDir.absolutePath))
            if (!ok) {
                SmaliBuildResult(
                    success = false,
                    diagnostics = listOf(SmaliDiagnostic(1, 0, "One or more .smali files failed to assemble.")),
                    summary = "DEX recompilation failed."
                )
            } else {
                SmaliBuildResult(
                    success = true,
                    outputFile = outputDexFile,
                    summary = "Recompiled ${outputDexFile.name} (${outputDexFile.length()} bytes)"
                )
            }
        } catch (e: Exception) {
            SmaliBuildResult(
                success = false,
                diagnostics = listOf(SmaliDiagnostic(1, 0, e.message ?: "Recompilation error")),
                summary = e.message ?: "Recompilation error"
            )
        }
    }

    /**
     * Replaces a specific .dex entry inside a NEW copy of the APK.
     * Never modifies the original APK. Output must be signed by the developer before device install.
     */
    suspend fun rebuildApkWithDex(
        sourceApk: File,
        dexEntryName: String,
        newDexFile: File,
        outputApk: File
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(sourceApk.exists() && newDexFile.exists()) { "Source APK or DEX file missing." }
            require(sourceApk.canonicalPath != outputApk.canonicalPath) { "Output APK must be a separate file." }
            val outParent = outputApk.absoluteFile.parentFile ?: error("Invalid output path")
            outParent.mkdirs()
            val tmpApk = File(outParent, ".pv_rebuild_${System.currentTimeMillis()}.apk")
            try {
                ZipFile(sourceApk).use { zf ->
                    ZipOutputStream(BufferedOutputStream(FileOutputStream(tmpApk))).use { zos ->
                        var replaced = false
                        val entries = zf.entries()
                        while (entries.hasMoreElements()) {
                            val entry = entries.nextElement()
                            if (entry.name == dexEntryName) {
                                val newEntry = ZipEntry(dexEntryName)
                                zos.putNextEntry(newEntry)
                                BufferedInputStream(FileInputStream(newDexFile)).use { it.copyTo(zos) }
                                zos.closeEntry()
                                replaced = true
                            } else {
                                val copy = ZipEntry(entry.name).apply {
                                    if (entry.time > 0L) time = entry.time
                                    if (!entry.isDirectory && entry.method == ZipEntry.STORED && entry.size >= 0L && entry.crc >= 0L) {
                                        method = ZipEntry.STORED
                                        size = entry.size
                                        compressedSize = entry.size
                                        crc = entry.crc
                                    }
                                }
                                zos.putNextEntry(copy)
                                if (!entry.isDirectory) {
                                    zf.getInputStream(entry).use { it.copyTo(zos) }
                                }
                                zos.closeEntry()
                            }
                        }
                        if (!replaced) {
                            val newEntry = ZipEntry(dexEntryName)
                            zos.putNextEntry(newEntry)
                            BufferedInputStream(FileInputStream(newDexFile)).use { it.copyTo(zos) }
                            zos.closeEntry()
                        }
                    }
                }
                if (!tmpApk.renameTo(outputApk)) {
                    if (outputApk.exists()) outputApk.delete()
                    if (!tmpApk.renameTo(outputApk)) {
                        tmpApk.copyTo(outputApk, overwrite = true)
                        tmpApk.delete()
                    }
                }
            } finally {
                if (tmpApk.exists()) runCatching { tmpApk.delete() }
            }
            OperationLog.action("DexSmali", "Rebuilt APK copy", target = outputApk.name, detail = "replaced=$dexEntryName")
            outputApk
        }.onFailure { err ->
            OperationLog.error("DexSmali", "APK rebuild failed: ${sourceApk.name}", err)
        }
    }

    /**
     * Helper to replace a single Smali class inside an existing DEX file by disassembling to a
     * temporary workspace, replacing the class's .smali file, and reassembling with smali.
     */
    suspend fun patchSingleClassInDex(
        sourceFile: File,
        dexEntryName: String,
        classDescriptor: String,
        updatedSmaliSource: String,
        outputDexFile: File,
        apiLevel: Int = 34
    ): SmaliBuildResult = withContext(Dispatchers.IO) {
        val workDir = File(outputDexFile.parentFile ?: File("."), ".pv_dex_patch_${System.currentTimeMillis()}")
        try {
            val preDiags = validateSmaliSource(updatedSmaliSource, apiLevel)
            if (preDiags.isNotEmpty()) {
                return@withContext SmaliBuildResult(false, diagnostics = preDiags, summary = "Syntax validation failed.")
            }
            decompileDexToDirectory(sourceFile, dexEntryName, workDir, apiLevel).getOrThrow()
            val relPath = classDescriptor.removePrefix("L").removeSuffix(";") + ".smali"
            val targetSmaliFile = File(workDir, relPath)
            targetSmaliFile.parentFile?.mkdirs()
            targetSmaliFile.writeText(updatedSmaliSource)
            recompileSmaliDirToDex(workDir, outputDexFile, apiLevel)
        } catch (e: Exception) {
            SmaliBuildResult(false, diagnostics = listOf(SmaliDiagnostic(1, 0, e.message ?: "Patch failed")), summary = e.message ?: "Patch failed")
        } finally {
            workDir.deleteRecursively()
        }
    }
}
