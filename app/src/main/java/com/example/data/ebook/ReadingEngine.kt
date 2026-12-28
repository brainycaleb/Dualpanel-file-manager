package com.example.data.ebook

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class PaginatedPage(
    val chapterIndex: Int,
    val pageInChapter: Int,
    val globalPageIndex: Int,
    val paragraphs: List<BookParagraph>
)

/**
 * Reading Engine:
 * - Global & per-book reading settings persistence
 * - Pagination respecting typography, scaling, paragraph spacing, indents, columns, and margins
 * - Reading state restoration & progress calculation
 * - Reading statistics: total reading time, daily reading minutes, WPM speed, goals, and streaks
 */
class ReadingEngine(context: Context) {

    private val storageDir: File = File(context.filesDir, "ebook_engine").apply { mkdirs() }
    private val settingsFile: File = File(storageDir, "reader_settings.json")
    private val perBookSettingsFile: File = File(storageDir, "per_book_settings.json")
    private val statesFile: File = File(storageDir, "reading_states.json")
    private val statsFile: File = File(storageDir, "reading_stats.json")

    private val _settings = MutableStateFlow(ReaderSettings())
    val settings: StateFlow<ReaderSettings> = _settings.asStateFlow()

    private val _perBookSettings = MutableStateFlow<Map<String, ReaderSettings>>(emptyMap())
    val perBookSettings: StateFlow<Map<String, ReaderSettings>> = _perBookSettings.asStateFlow()

    private val _readingStates = MutableStateFlow<Map<String, BookReadingState>>(emptyMap())
    val readingStates: StateFlow<Map<String, BookReadingState>> = _readingStates.asStateFlow()

    private val _stats = MutableStateFlow(ReadingStats())
    val stats: StateFlow<ReadingStats> = _stats.asStateFlow()

    private var loaded = false

    suspend fun ensureLoaded() = withContext(Dispatchers.IO) {
        if (loaded) return@withContext
        _settings.value = readSettingsFromDisk()
        _perBookSettings.value = readPerBookSettingsFromDisk()
        _readingStates.value = readStatesFromDisk()
        _stats.value = readStatsFromDisk()
        loaded = true
    }

    fun effectiveSettingsFor(bookId: String?): ReaderSettings {
        if (bookId.isNullOrBlank()) return _settings.value
        return _perBookSettings.value[bookId] ?: _settings.value
    }

    fun hasPerBookOverride(bookId: String): Boolean = bookId in _perBookSettings.value

    suspend fun updateSettings(
        bookId: String? = null,
        applyPerBook: Boolean = false,
        transform: (ReaderSettings) -> ReaderSettings
    ) = withContext(Dispatchers.IO) {
        ensureLoaded()
        if (applyPerBook && !bookId.isNullOrBlank()) {
            val base = _perBookSettings.value[bookId] ?: _settings.value
            val next = transform(base)
            val map = _perBookSettings.value + (bookId to next)
            _perBookSettings.value = map
            writePerBookSettingsToDisk(map)
        } else {
            val next = transform(_settings.value)
            _settings.value = next
            writeSettingsToDisk(next)
            // Keep active per-book copy updated only if caller explicitly chose global
        }
    }

    suspend fun setPerBookEnabled(bookId: String, enabled: Boolean) = withContext(Dispatchers.IO) {
        ensureLoaded()
        val map = if (enabled) {
            _perBookSettings.value + (bookId to (_perBookSettings.value[bookId] ?: _settings.value))
        } else {
            _perBookSettings.value - bookId
        }
        _perBookSettings.value = map
        writePerBookSettingsToDisk(map)
    }

    suspend fun saveReadingState(state: BookReadingState) = withContext(Dispatchers.IO) {
        ensureLoaded()
        val prev = _readingStates.value[state.bookId]
        val merged = state.copy(
            totalReadingSeconds = maxOf(state.totalReadingSeconds, prev?.totalReadingSeconds ?: 0L),
            wordsReadEstimate = maxOf(state.wordsReadEstimate, prev?.wordsReadEstimate ?: 0L),
            lastReadMillis = System.currentTimeMillis()
        )
        val updated = _readingStates.value + (state.bookId to merged)
        _readingStates.value = updated
        writeStatesToDisk(updated)
    }

    suspend fun recordReadingSession(bookId: String, deltaSeconds: Long, wordsReadDelta: Long) = withContext(Dispatchers.IO) {
        if (deltaSeconds <= 0L) return@withContext
        ensureLoaded()
        val curState = _readingStates.value[bookId]
        if (curState != null) {
            val nextState = curState.copy(
                totalReadingSeconds = curState.totalReadingSeconds + deltaSeconds,
                wordsReadEstimate = curState.wordsReadEstimate + wordsReadDelta.coerceAtLeast(0L),
                lastReadMillis = System.currentTimeMillis()
            )
            val updatedStates = _readingStates.value + (bookId to nextState)
            _readingStates.value = updatedStates
            writeStatesToDisk(updatedStates)
        }

        val todayKey = dateKeyFor(System.currentTimeMillis())
        val yesterdayKey = dateKeyYesterday()
        val curStats = _stats.value
        val newDaily = LinkedHashMap<String, Long>(curStats.dailySeconds)
        newDaily[todayKey] = (newDaily[todayKey] ?: 0L) + deltaSeconds
        // Keep last 90 days compact
        while (newDaily.size > 90) {
            val oldest = newDaily.keys.minOrNull() ?: break
            newDaily.remove(oldest)
        }
        val newStreak = when (curStats.lastActiveDateKey) {
            todayKey -> curStats.currentStreakDays.coerceAtLeast(1)
            yesterdayKey -> curStats.currentStreakDays + 1
            else -> 1
        }
        val updatedStats = curStats.copy(
            totalReadingSeconds = curStats.totalReadingSeconds + deltaSeconds,
            totalWordsRead = curStats.totalWordsRead + wordsReadDelta.coerceAtLeast(0L),
            currentStreakDays = newStreak,
            longestStreakDays = maxOf(curStats.longestStreakDays, newStreak),
            lastActiveDateKey = todayKey,
            dailySeconds = newDaily
        )
        _stats.value = updatedStats
        writeStatsToDisk(updatedStats)
    }

    suspend fun updateDailyGoalMinutes(minutes: Int) = withContext(Dispatchers.IO) {
        ensureLoaded()
        val updated = _stats.value.copy(dailyGoalMinutes = minutes.coerceIn(5, 360))
        _stats.value = updated
        writeStatsToDisk(updated)
    }

    fun getTodayReadingSeconds(): Long {
        val key = dateKeyFor(System.currentTimeMillis())
        return _stats.value.dailySeconds[key] ?: 0L
    }

    fun getReadingState(bookId: String): BookReadingState? = _readingStates.value[bookId]

    /**
     * Splits a chapter's paragraphs into crisp readable pages respecting typography settings,
     * font scaling, margins, max page width, paragraph spacing, column count, and indents.
     */
    fun paginateChapter(
        chapter: BookChapter,
        settings: ReaderSettings,
        viewportWidthDp: Float,
        viewportHeightDp: Float,
        globalOffset: Int = 0
    ): List<PaginatedPage> {
        val effectiveFontSize = (settings.fontSizeSp * settings.textScaleFactor).coerceIn(11f, 38f)
        val rawUsableW = (viewportWidthDp - settings.horizontalMarginDp * 2f)
            .coerceAtMost(settings.maxPageWidthDp.toFloat())
            .coerceAtLeast(180f)
        val columns = if (settings.columnCount >= 2 || settings.twoPageSpread) 2 else 1
        val usableW = if (columns == 2) (rawUsableW / 2f - 10f).coerceAtLeast(130f) else rawUsableW
        val usableH = (viewportHeightDp - settings.verticalMarginDp * 2f - 112f).coerceAtLeast(220f)
        val avgCharWidthDp = effectiveFontSize * 0.50f + settings.letterSpacingSp * 0.6f + settings.wordSpacingSp * 0.1f
        val lineHeightDp = effectiveFontSize * settings.lineHeightMultiplier
        val charsPerLine = (usableW / avgCharWidthDp).toInt().coerceIn(18, 130)
        val linesPerCol = (usableH / lineHeightDp).toInt().coerceIn(6, 65)
        val pageBudgetLines = (linesPerCol * columns).coerceAtLeast(8)
        val paraGapLines = (settings.paragraphSpacingDp / lineHeightDp).coerceIn(0.4f, 2.5f)

        val pages = mutableListOf<PaginatedPage>()
        var currentParas = mutableListOf<BookParagraph>()
        var usedLines = 0f

        fun flush() {
            if (currentParas.isNotEmpty()) {
                val pIdx = pages.size
                pages.add(
                    PaginatedPage(
                        chapterIndex = chapter.index,
                        pageInChapter = pIdx,
                        globalPageIndex = globalOffset + pIdx,
                        paragraphs = currentParas.toList()
                    )
                )
                currentParas = mutableListOf()
                usedLines = 0f
            }
        }

        for (para in chapter.paragraphs) {
            if (!para.imagePath.isNullOrBlank()) {
                val imgLines = (pageBudgetLines * 0.42f).coerceAtLeast(6f)
                if (usedLines > 0f && usedLines + imgLines > pageBudgetLines) flush()
                currentParas.add(para)
                usedLines += imgLines
                if (usedLines >= pageBudgetLines) flush()
                continue
            }

            val text = para.text
            if (text.isBlank()) continue
            val indentChars = ((settings.firstLineIndentDp + settings.paragraphIndentDp) / avgCharWidthDp).toInt()
            val estLines = ((text.length + indentChars + charsPerLine - 1) / charsPerLine).coerceAtLeast(1) +
                if (para.isHeading) 1.8f else paraGapLines

            if (estLines <= pageBudgetLines) {
                if (usedLines > 0f && usedLines + estLines > pageBudgetLines) flush()
                currentParas.add(para)
                usedLines += estLines
            } else {
                val maxCharsPerChunk = ((pageBudgetLines - 1).coerceAtLeast(4) * charsPerLine).coerceAtLeast(220)
                var start = 0
                while (start < text.length) {
                    val remainingBudgetLines = (pageBudgetLines - usedLines).coerceAtLeast(1f)
                    val targetChars = if (usedLines > 0f && remainingBudgetLines < 4f) {
                        flush()
                        maxCharsPerChunk
                    } else {
                        (remainingBudgetLines * charsPerLine).toInt().coerceAtLeast(150).coerceAtMost(maxCharsPerChunk)
                    }
                    var end = (start + targetChars).coerceAtMost(text.length)
                    if (end < text.length) {
                        val lastSentence = text.lastIndexOf(". ", end)
                        val lastSpace = text.lastIndexOf(' ', end)
                        end = when {
                            lastSentence > start + targetChars / 2 -> lastSentence + 1
                            lastSpace > start + targetChars / 3 -> lastSpace
                            else -> end
                        }
                    }
                    val slice = text.substring(start, end).trim()
                    if (slice.isNotEmpty()) {
                        val sliceLines = ((slice.length + charsPerLine - 1) / charsPerLine).coerceAtLeast(1) + paraGapLines
                        currentParas.add(para.copy(text = slice))
                        usedLines += sliceLines
                    }
                    start = end
                    if (start < text.length || usedLines >= pageBudgetLines) flush()
                }
            }
        }
        flush()

        if (pages.isEmpty()) {
            pages.add(PaginatedPage(chapter.index, 0, globalOffset, listOf(BookParagraph("(End of section)"))))
        }
        return pages
    }

    fun estimateMinutesRemaining(remainingWords: Int, wordsPerMinute: Int = _stats.value.averageWpm): Int =
        ((remainingWords + wordsPerMinute - 1) / wordsPerMinute).coerceAtLeast(if (remainingWords > 0) 1 else 0)

    fun exportSettingsJson(): String = settingsToJson(_settings.value).toString(2)
    fun exportPerBookSettingsJson(): String = JSONObject().apply {
        _perBookSettings.value.forEach { (id, s) -> put(id, settingsToJson(s)) }
    }.toString(2)
    fun exportStatesJson(): String = statesToJson(_readingStates.value.values.toList()).toString(2)
    fun exportStatsJson(): String = statsToJson(_stats.value).toString(2)

    suspend fun replaceSettingsAndStates(
        settings: ReaderSettings?,
        states: List<BookReadingState>,
        merge: Boolean,
        perBookJson: String? = null,
        statsJson: String? = null
    ) = withContext(Dispatchers.IO) {
        ensureLoaded()
        if (settings != null) {
            _settings.value = settings
            writeSettingsToDisk(settings)
        }
        if (!perBookJson.isNullOrBlank()) {
            runCatching {
                val obj = JSONObject(perBookJson)
                val incoming = LinkedHashMap<String, ReaderSettings>()
                obj.keys().forEach { k ->
                    obj.optJSONObject(k)?.let { incoming[k] = parseSettingsJson(it.toString()) }
                }
                val finalMap = if (merge) _perBookSettings.value + incoming else incoming
                _perBookSettings.value = finalMap
                writePerBookSettingsToDisk(finalMap)
            }
        }
        if (!statsJson.isNullOrBlank()) {
            runCatching {
                val incomingStats = parseStatsJson(statsJson)
                val finalStats = if (merge) {
                    val cur = _stats.value
                    val dailyMerged = LinkedHashMap<String, Long>(cur.dailySeconds)
                    incomingStats.dailySeconds.forEach { (d, s) ->
                        dailyMerged[d] = maxOf(dailyMerged[d] ?: 0L, s)
                    }
                    cur.copy(
                        totalReadingSeconds = maxOf(cur.totalReadingSeconds, incomingStats.totalReadingSeconds),
                        totalWordsRead = maxOf(cur.totalWordsRead, incomingStats.totalWordsRead),
                        dailyGoalMinutes = incomingStats.dailyGoalMinutes,
                        currentStreakDays = maxOf(cur.currentStreakDays, incomingStats.currentStreakDays),
                        longestStreakDays = maxOf(cur.longestStreakDays, incomingStats.longestStreakDays),
                        lastActiveDateKey = maxOf(cur.lastActiveDateKey, incomingStats.lastActiveDateKey),
                        dailySeconds = dailyMerged
                    )
                } else incomingStats
                _stats.value = finalStats
                writeStatsToDisk(finalStats)
            }
        }
        val finalStates = if (merge) {
            val map = LinkedHashMap<String, BookReadingState>(_readingStates.value)
            states.forEach { incoming ->
                val cur = map[incoming.bookId]
                if (cur == null || incoming.lastReadMillis >= cur.lastReadMillis) {
                    map[incoming.bookId] = incoming
                }
            }
            map
        } else {
            states.associateBy { it.bookId }
        }
        _readingStates.value = finalStates
        writeStatesToDisk(finalStates)
    }

    private fun dateKeyFor(millis: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))
    private fun dateKeyYesterday(): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -1)
        return dateKeyFor(cal.timeInMillis)
    }

    private fun readSettingsFromDisk(): ReaderSettings = runCatching {
        if (!settingsFile.exists()) return ReaderSettings()
        parseSettingsJson(settingsFile.readText())
    }.getOrDefault(ReaderSettings())

    private fun writeSettingsToDisk(s: ReaderSettings) {
        val tmp = File(storageDir, "reader_settings.json.tmp")
        tmp.writeText(settingsToJson(s).toString())
        tmp.renameTo(settingsFile)
    }

    private fun readPerBookSettingsFromDisk(): Map<String, ReaderSettings> = runCatching {
        if (!perBookSettingsFile.exists()) return emptyMap()
        val obj = JSONObject(perBookSettingsFile.readText())
        val map = LinkedHashMap<String, ReaderSettings>()
        obj.keys().forEach { k ->
            obj.optJSONObject(k)?.let { map[k] = parseSettingsJson(it.toString()) }
        }
        map
    }.getOrDefault(emptyMap())

    private fun writePerBookSettingsToDisk(map: Map<String, ReaderSettings>) {
        val obj = JSONObject()
        map.forEach { (id, s) -> obj.put(id, settingsToJson(s)) }
        val tmp = File(storageDir, "per_book_settings.json.tmp")
        tmp.writeText(obj.toString())
        tmp.renameTo(perBookSettingsFile)
    }

    private fun readStatesFromDisk(): Map<String, BookReadingState> = runCatching {
        if (!statesFile.exists()) return emptyMap()
        parseStatesJson(statesFile.readText()).associateBy { it.bookId }
    }.getOrDefault(emptyMap())

    private fun writeStatesToDisk(map: Map<String, BookReadingState>) {
        val tmp = File(storageDir, "reading_states.json.tmp")
        tmp.writeText(statesToJson(map.values.toList()).toString())
        tmp.renameTo(statesFile)
    }

    private fun readStatsFromDisk(): ReadingStats = runCatching {
        if (!statsFile.exists()) return ReadingStats()
        parseStatsJson(statsFile.readText())
    }.getOrDefault(ReadingStats())

    private fun writeStatsToDisk(stats: ReadingStats) {
        val tmp = File(storageDir, "reading_stats.json.tmp")
        tmp.writeText(statsToJson(stats).toString())
        tmp.renameTo(statsFile)
    }

    companion object {
        fun settingsToJson(s: ReaderSettings): JSONObject = JSONObject().apply {
            put("themeMode", s.themeMode.name)
            put("customBgColorHex", s.customBgColorHex)
            put("customTextColorHex", s.customTextColorHex)
            put("lowPowerMode", s.lowPowerMode)
            put("pageMode", s.pageMode.name)
            put("pageTransition", s.pageTransition.name)
            put("tapZonesEnabled", s.tapZonesEnabled)
            put("tapZonePreset", s.tapZonePreset.name)
            put("swipeTurnEnabled", s.swipeTurnEnabled)
            put("verticalSwipeAction", s.verticalSwipeAction.name)
            put("volumeKeyTurnPages", s.volumeKeyTurnPages)
            put("oneHandedSide", s.oneHandedSide.name)
            put("orientation", s.orientation.name)
            put("fullScreen", s.fullScreen)
            put("immersiveMode", s.immersiveMode)
            put("keepScreenOn", s.keepScreenOn)
            put("autoBrightness", s.autoBrightness)
            put("brightnessOverride", s.brightnessOverride.toDouble())
            put("showPageFooter", s.showPageFooter)
            put("autoBookmarkOnExit", s.autoBookmarkOnExit)
            put("uiScaleFactor", s.uiScaleFactor.toDouble())
            put("toolbarActions", JSONArray(s.toolbarActions.map { it.name }))
            put("fontFamily", s.fontFamily.name)
            put("fontSizeSp", s.fontSizeSp.toDouble())
            put("textScaleFactor", s.textScaleFactor.toDouble())
            put("fontWeight", s.fontWeight)
            put("lineHeightMultiplier", s.lineHeightMultiplier.toDouble())
            put("paragraphSpacingDp", s.paragraphSpacingDp)
            put("letterSpacingSp", s.letterSpacingSp.toDouble())
            put("wordSpacingSp", s.wordSpacingSp.toDouble())
            put("textAlign", s.textAlign.name)
            put("horizontalMarginDp", s.horizontalMarginDp)
            put("verticalMarginDp", s.verticalMarginDp)
            put("firstLineIndentDp", s.firstLineIndentDp)
            put("paragraphIndentDp", s.paragraphIndentDp)
            put("maxPageWidthDp", s.maxPageWidthDp)
            put("columnCount", s.columnCount)
            put("twoPageSpread", s.twoPageSpread)
            put("landscapeDualPage", s.landscapeDualPage)
            put("hyphenationEnabled", s.hyphenationEnabled)
            put("ligaturesEnabled", s.ligaturesEnabled)
            put("overridePublisherFormatting", s.overridePublisherFormatting)
            put("customEpubCss", s.customEpubCss)
            put("dictionaryProvider", s.dictionaryProvider.name)
            put("translateTargetLang", s.translateTargetLang)
            put("ttsRate", s.ttsRate.toDouble())
            put("ttsPitch", s.ttsPitch.toDouble())
            put("ttsVoiceName", s.ttsVoiceName)
            put("ttsBackgroundNarration", s.ttsBackgroundNarration)
            put("ttsFollowAlongHighlight", s.ttsFollowAlongHighlight)
            put("ttsAutoScroll", s.ttsAutoScroll)
            put("pdfFitMode", s.pdfFitMode.name)
            put("pdfNightMode", s.pdfNightMode)
            put("pdfRotationDegrees", s.pdfRotationDegrees)
            put("pdfCropMarginPercent", s.pdfCropMarginPercent.toDouble())
            put("pdfTwoPageView", s.pdfTwoPageView)
            put("pdfReflowMode", s.pdfReflowMode)
        }

        fun parseSettingsJson(json: String): ReaderSettings {
            val o = JSONObject(json)
            val toolbarList = mutableListOf<ReaderToolbarAction>()
            o.optJSONArray("toolbarActions")?.let { arr ->
                for (i in 0 until arr.length()) {
                    runCatching { ReaderToolbarAction.valueOf(arr.optString(i)) }.getOrNull()?.let(toolbarList::add)
                }
            }
            return ReaderSettings(
                themeMode = runCatching { ReaderThemeMode.valueOf(o.optString("themeMode")) }.getOrDefault(ReaderThemeMode.PARCHMENT),
                customBgColorHex = o.optLong("customBgColorHex", 0xFFF7F2E7),
                customTextColorHex = o.optLong("customTextColorHex", 0xFF2B2118),
                lowPowerMode = o.optBoolean("lowPowerMode", false),
                pageMode = runCatching { ReaderPageMode.valueOf(o.optString("pageMode")) }.getOrDefault(ReaderPageMode.PAGED),
                pageTransition = runCatching { ReaderPageTransition.valueOf(o.optString("pageTransition")) }.getOrDefault(ReaderPageTransition.CURL),
                tapZonesEnabled = o.optBoolean("tapZonesEnabled", true),
                tapZonePreset = runCatching { ReaderTapZonePreset.valueOf(o.optString("tapZonePreset")) }.getOrDefault(ReaderTapZonePreset.STANDARD),
                swipeTurnEnabled = o.optBoolean("swipeTurnEnabled", true),
                verticalSwipeAction = runCatching { ReaderSwipeAction.valueOf(o.optString("verticalSwipeAction")) }.getOrDefault(ReaderSwipeAction.BRIGHTNESS),
                volumeKeyTurnPages = o.optBoolean("volumeKeyTurnPages", false),
                oneHandedSide = runCatching { ReaderOneHandedSide.valueOf(o.optString("oneHandedSide")) }.getOrDefault(ReaderOneHandedSide.OFF),
                orientation = runCatching { ReaderOrientation.valueOf(o.optString("orientation")) }.getOrDefault(ReaderOrientation.AUTO),
                fullScreen = o.optBoolean("fullScreen", false),
                immersiveMode = o.optBoolean("immersiveMode", false),
                keepScreenOn = o.optBoolean("keepScreenOn", true),
                autoBrightness = o.optBoolean("autoBrightness", false),
                brightnessOverride = o.optDouble("brightnessOverride", -1.0).toFloat(),
                showPageFooter = o.optBoolean("showPageFooter", true),
                autoBookmarkOnExit = o.optBoolean("autoBookmarkOnExit", true),
                uiScaleFactor = o.optDouble("uiScaleFactor", 1.0).toFloat().coerceIn(0.85f, 1.35f),
                toolbarActions = toolbarList.ifEmpty {
                    listOf(ReaderToolbarAction.TOC, ReaderToolbarAction.STYLE, ReaderToolbarAction.NOTES, ReaderToolbarAction.INTEL, ReaderToolbarAction.TTS)
                },
                fontFamily = runCatching { ReaderFontFamily.valueOf(o.optString("fontFamily")) }.getOrDefault(ReaderFontFamily.SERIF),
                fontSizeSp = o.optDouble("fontSizeSp", 17.0).toFloat().coerceIn(11f, 34f),
                textScaleFactor = o.optDouble("textScaleFactor", 1.0).toFloat().coerceIn(0.8f, 1.5f),
                fontWeight = o.optInt("fontWeight", 400).coerceIn(300, 800),
                lineHeightMultiplier = o.optDouble("lineHeightMultiplier", 1.55).toFloat().coerceIn(1.15f, 2.3f),
                paragraphSpacingDp = o.optInt("paragraphSpacingDp", 10).coerceIn(0, 32),
                letterSpacingSp = o.optDouble("letterSpacingSp", 0.0).toFloat().coerceIn(-0.5f, 3.0f),
                wordSpacingSp = o.optDouble("wordSpacingSp", 0.0).toFloat().coerceIn(0f, 8.0f),
                textAlign = runCatching { ReaderTextAlign.valueOf(o.optString("textAlign")) }.getOrDefault(ReaderTextAlign.LEFT),
                horizontalMarginDp = o.optInt("horizontalMarginDp", 20).coerceIn(4, 56),
                verticalMarginDp = o.optInt("verticalMarginDp", 16).coerceIn(4, 48),
                firstLineIndentDp = o.optInt("firstLineIndentDp", 0).coerceIn(0, 48),
                paragraphIndentDp = o.optInt("paragraphIndentDp", 0).coerceIn(0, 40),
                maxPageWidthDp = o.optInt("maxPageWidthDp", 720).coerceIn(320, 1200),
                columnCount = o.optInt("columnCount", 1).coerceIn(1, 2),
                twoPageSpread = o.optBoolean("twoPageSpread", false),
                landscapeDualPage = o.optBoolean("landscapeDualPage", true),
                hyphenationEnabled = o.optBoolean("hyphenationEnabled", true),
                ligaturesEnabled = o.optBoolean("ligaturesEnabled", true),
                overridePublisherFormatting = o.optBoolean("overridePublisherFormatting", false),
                customEpubCss = o.optString("customEpubCss", ""),
                dictionaryProvider = runCatching { DictionaryProvider.valueOf(o.optString("dictionaryProvider")) }.getOrDefault(DictionaryProvider.AUTO),
                translateTargetLang = o.optString("translateTargetLang", "es"),
                ttsRate = o.optDouble("ttsRate", 1.0).toFloat().coerceIn(0.5f, 2.2f),
                ttsPitch = o.optDouble("ttsPitch", 1.0).toFloat().coerceIn(0.6f, 1.6f),
                ttsVoiceName = o.optString("ttsVoiceName", ""),
                ttsBackgroundNarration = o.optBoolean("ttsBackgroundNarration", true),
                ttsFollowAlongHighlight = o.optBoolean("ttsFollowAlongHighlight", true),
                ttsAutoScroll = o.optBoolean("ttsAutoScroll", true),
                pdfFitMode = runCatching { PdfFitMode.valueOf(o.optString("pdfFitMode")) }.getOrDefault(PdfFitMode.FIT_PAGE),
                pdfNightMode = o.optBoolean("pdfNightMode", false),
                pdfRotationDegrees = o.optInt("pdfRotationDegrees", 0),
                pdfCropMarginPercent = o.optDouble("pdfCropMarginPercent", 0.0).toFloat().coerceIn(0f, 0.2f),
                pdfTwoPageView = o.optBoolean("pdfTwoPageView", false),
                pdfReflowMode = o.optBoolean("pdfReflowMode", false)
            )
        }

        fun statesToJson(list: List<BookReadingState>): JSONArray {
            val arr = JSONArray()
            list.forEach { st ->
                arr.put(JSONObject().apply {
                    put("bookId", st.bookId)
                    put("chapterIndex", st.chapterIndex)
                    put("pageInChapter", st.pageInChapter)
                    put("globalPage", st.globalPage)
                    put("totalPages", st.totalPages)
                    put("scrollOffsetRatio", st.scrollOffsetRatio.toDouble())
                    put("progressPercent", st.progressPercent.toDouble())
                    put("totalReadingSeconds", st.totalReadingSeconds)
                    put("wordsReadEstimate", st.wordsReadEstimate)
                    put("lastReadMillis", st.lastReadMillis)
                })
            }
            return arr
        }

        fun parseStatesJson(json: String): List<BookReadingState> {
            val arr = JSONArray(json)
            return buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(BookReadingState(
                        bookId = o.optString("bookId"),
                        chapterIndex = o.optInt("chapterIndex"),
                        pageInChapter = o.optInt("pageInChapter"),
                        globalPage = o.optInt("globalPage"),
                        totalPages = o.optInt("totalPages", 1).coerceAtLeast(1),
                        scrollOffsetRatio = o.optDouble("scrollOffsetRatio", 0.0).toFloat().coerceIn(0f, 1f),
                        progressPercent = o.optDouble("progressPercent", 0.0).toFloat().coerceIn(0f, 1f),
                        totalReadingSeconds = o.optLong("totalReadingSeconds"),
                        wordsReadEstimate = o.optLong("wordsReadEstimate"),
                        lastReadMillis = o.optLong("lastReadMillis")
                    ))
                }
            }
        }

        fun statsToJson(st: ReadingStats): JSONObject = JSONObject().apply {
            put("totalReadingSeconds", st.totalReadingSeconds)
            put("totalWordsRead", st.totalWordsRead)
            put("dailyGoalMinutes", st.dailyGoalMinutes)
            put("currentStreakDays", st.currentStreakDays)
            put("longestStreakDays", st.longestStreakDays)
            put("lastActiveDateKey", st.lastActiveDateKey)
            put("dailySeconds", JSONObject().apply {
                st.dailySeconds.forEach { (k, v) -> put(k, v) }
            })
        }

        fun parseStatsJson(json: String): ReadingStats {
            val o = JSONObject(json)
            val daily = LinkedHashMap<String, Long>()
            o.optJSONObject("dailySeconds")?.let { d ->
                d.keys().forEach { k -> daily[k] = d.optLong(k, 0L) }
            }
            return ReadingStats(
                totalReadingSeconds = o.optLong("totalReadingSeconds", 0L),
                totalWordsRead = o.optLong("totalWordsRead", 0L),
                dailyGoalMinutes = o.optInt("dailyGoalMinutes", 30).coerceIn(5, 360),
                currentStreakDays = o.optInt("currentStreakDays", 0),
                longestStreakDays = o.optInt("longestStreakDays", 0),
                lastActiveDateKey = o.optString("lastActiveDateKey", ""),
                dailySeconds = daily
            )
        }
    }
}
