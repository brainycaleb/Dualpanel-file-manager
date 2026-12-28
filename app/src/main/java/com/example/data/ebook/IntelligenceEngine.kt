package com.example.data.ebook

import android.content.Context
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Intelligence Engine:
 * - Multiple selectable dictionary providers (DictionaryAPI.dev, Wiktionary, built-in offline lexicon)
 * - Word pronunciation via Android TTS
 * - Translation (MyMemory free API across 14+ languages)
 * - Lightweight language detection (script & stopword heuristic)
 * - Real Android TextToSpeech with voice selection, rate/pitch, background narration,
 *   and sentence-level follow-along highlighting + auto-advance callback
 * - Offline on-device ML Kit Text Recognition OCR for PDF / CBZ / scanned documents
 */
class IntelligenceEngine(private val context: Context) {

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var onPageFinishedCallback: (() -> Unit)? = null
    private var sentenceQueue: List<String> = emptyList()
    private var currentSpeakRate = 1.0f
    private var currentSpeakPitch = 1.0f
    private var currentVoiceName = ""

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _ttsStatus = MutableStateFlow("Ready")
    val ttsStatus: StateFlow<String> = _ttsStatus.asStateFlow()

    private val _activeSentenceText = MutableStateFlow("")
    val activeSentenceText: StateFlow<String> = _activeSentenceText.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<String>>(emptyList())
    val availableVoices: StateFlow<List<String>> = _availableVoices.asStateFlow()

    private val ocrRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    val supportedLanguages: List<Pair<String, String>> = listOf(
        "en" to "English",
        "es" to "Spanish",
        "fr" to "French",
        "de" to "German",
        "it" to "Italian",
        "pt" to "Portuguese",
        "ru" to "Russian",
        "ja" to "Japanese",
        "ko" to "Korean",
        "zh" to "Chinese",
        "ar" to "Arabic",
        "hi" to "Hindi",
        "sw" to "Swahili",
        "nl" to "Dutch"
    )

    // Compact built-in offline dictionary for instant offline lookups & fallback
    private val offlineLexicon: Map<String, Pair<String, List<String>>> = mapOf(
        "ubiquitous" to ("adj." to listOf("Present, appearing, or found everywhere.")),
        "ephemeral" to ("adj." to listOf("Lasting for a very short time; fleeting.")),
        "resilient" to ("adj." to listOf("Able to withstand or recover quickly from difficult conditions.")),
        "lucid" to ("adj." to listOf("Expressed clearly; easy to understand; bright or luminous.")),
        "pragmatic" to ("adj." to listOf("Dealing with things sensibly and realistically.")),
        "alacrity" to ("n." to listOf("Brisk and cheerful readiness.")),
        "melancholy" to ("n./adj." to listOf("A feeling of pensive sadness, typically with no obvious cause.")),
        "serendipity" to ("n." to listOf("The occurrence of finding valuable or pleasant things by chance.")),
        "quintessential" to ("adj." to listOf("Representing the most perfect or typical example of a quality or class.")),
        "solitude" to ("n." to listOf("The state or situation of being alone, often peacefully.")),
        "labyrinth" to ("n." to listOf("A complicated irregular network of passages or paths.")),
        "parchment" to ("n." to listOf("A stiff, flat, thin material made from prepared skin or heavy cream paper for writing.")),
        "chronicle" to ("n./v." to listOf("A factual written account of important or historical events in order.")),
        "verisimilitude" to ("n." to listOf("The appearance of being true or real.")),
        "luminous" to ("adj." to listOf("Full of or shedding light; bright or shining, especially in the dark.")),
        "ambivalent" to ("adj." to listOf("Having mixed feelings or contradictory ideas about someone or something.")),
        "eloquent" to ("adj." to listOf("Fluent or persuasive in speaking or writing.")),
        "nostalgia" to ("n." to listOf("A sentimental longing or wistful affection for the past.")),
        "epiphany" to ("n." to listOf("A moment of sudden and great revelation or realization.")),
        "synthesis" to ("n." to listOf("The combination of ideas or components to form a connected whole."))
    )

    // -------------------------------------------------------------------------
    // Dictionary (Multi-Provider + Built-in Offline)
    // -------------------------------------------------------------------------
    suspend fun lookupWord(
        rawWord: String,
        provider: DictionaryProvider = DictionaryProvider.AUTO
    ): Result<DictionaryDefinition> = withContext(Dispatchers.IO) {
        val word = rawWord.trim().lowercase(Locale.ROOT).replace(Regex("[^a-zA-Z'\\-]"), "")
        if (word.isBlank()) return@withContext Result.failure(IllegalArgumentException("Enter a word to look up."))

        fun offlineLookup(): DictionaryDefinition? {
            val entry = offlineLexicon[word] ?: return null
            return DictionaryDefinition(
                word = word,
                partOfSpeech = entry.first,
                definitions = entry.second,
                source = "Built-in Offline Dictionary"
            )
        }

        if (provider == DictionaryProvider.OFFLINE_BUILTIN) {
            return@withContext offlineLookup()?.let { Result.success(it) }
                ?: Result.failure(IllegalStateException("\"$word\" is not in the compact offline lexicon. Switch provider to Auto or Online."))
        }

        if (provider == DictionaryProvider.DICTIONARY_API || provider == DictionaryProvider.AUTO) {
            val res = runCatching { lookupDictionaryApi(word) }
            if (res.isSuccess) return@withContext res
            if (provider == DictionaryProvider.DICTIONARY_API) return@withContext res
        }

        if (provider == DictionaryProvider.WIKTIONARY || provider == DictionaryProvider.AUTO) {
            val res = runCatching { lookupWiktionary(word) }
            if (res.isSuccess) return@withContext res
            if (provider == DictionaryProvider.WIKTIONARY) return@withContext res
        }

        offlineLookup()?.let { return@withContext Result.success(it) }
        Result.failure(IllegalStateException("No definition found for \"$word\" (check internet or try another word)."))
    }

    private fun lookupDictionaryApi(word: String): DictionaryDefinition {
        val encoded = URLEncoder.encode(word, "UTF-8")
        val conn = (URL("https://api.dictionaryapi.dev/api/v2/entries/en/$encoded").openConnection() as HttpURLConnection).apply {
            connectTimeout = 6000
            readTimeout = 7000
            requestMethod = "GET"
        }
        try {
            if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val root = JSONArray(body).optJSONObject(0) ?: error("No definition found")
            val phonetic = root.optString("phonetic")
                .ifBlank {
                    root.optJSONArray("phonetics")
                        ?.let { arr -> (0 until arr.length()).firstNotNullOfOrNull { arr.optJSONObject(it)?.optString("text")?.takeIf(String::isNotBlank) } }
                        .orEmpty()
                }
            val meanings = root.optJSONArray("meanings")
            val partOfSpeech = meanings?.optJSONObject(0)?.optString("partOfSpeech").orEmpty()
            val defs = mutableListOf<String>()
            if (meanings != null) {
                for (m in 0 until meanings.length().coerceAtMost(3)) {
                    val mo = meanings.optJSONObject(m) ?: continue
                    val pos = mo.optString("partOfSpeech")
                    val defArr = mo.optJSONArray("definitions") ?: continue
                    for (d in 0 until defArr.length().coerceAtMost(2)) {
                        val text = defArr.optJSONObject(d)?.optString("definition").orEmpty()
                        if (text.isNotBlank()) defs.add(if (pos.isNotBlank()) "($pos) $text" else text)
                    }
                }
            }
            if (defs.isEmpty()) error("No definitions returned")
            return DictionaryDefinition(
                word = root.optString("word", word),
                phonetic = phonetic,
                partOfSpeech = partOfSpeech,
                definitions = defs,
                source = "DictionaryAPI.dev"
            )
        } finally {
            conn.disconnect()
        }
    }

    private fun lookupWiktionary(word: String): DictionaryDefinition {
        val encoded = URLEncoder.encode(word, "UTF-8")
        val conn = (URL("https://en.wiktionary.org/api/rest_v1/page/definition/$encoded").openConnection() as HttpURLConnection).apply {
            connectTimeout = 6000
            readTimeout = 7000
            setRequestProperty("User-Agent", "PaneVaultReader/33.0")
            requestMethod = "GET"
        }
        try {
            if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val root = JSONObject(body)
            val enArr = root.optJSONArray("en") ?: error("No English entry")
            val defs = mutableListOf<String>()
            var pos = ""
            for (i in 0 until enArr.length().coerceAtMost(3)) {
                val item = enArr.optJSONObject(i) ?: continue
                val p = item.optString("partOfSpeech")
                if (pos.isBlank()) pos = p
                val list = item.optJSONArray("definitions") ?: continue
                for (d in 0 until list.length().coerceAtMost(2)) {
                    val raw = list.optJSONObject(d)?.optString("definition").orEmpty()
                        .replace(Regex("<[^>]+>"), "")
                        .trim()
                    if (raw.isNotBlank()) defs.add(if (p.isNotBlank()) "($p) $raw" else raw)
                }
            }
            if (defs.isEmpty()) error("Empty definition")
            return DictionaryDefinition(word = word, partOfSpeech = pos, definitions = defs, source = "Wiktionary")
        } finally {
            conn.disconnect()
        }
    }

    // -------------------------------------------------------------------------
    // Language Detection (Fast Local Heuristic)
    // -------------------------------------------------------------------------
    fun detectLanguage(text: String): String {
        val sample = text.trim().take(600)
        if (sample.isBlank()) return "en"
        return when {
            sample.any { it in '\u3040'..'\u30FF' } -> "ja"
            sample.any { it in '\uAC00'..'\uD7AF' } -> "ko"
            sample.any { it in '\u4E00'..'\u9FFF' } -> "zh"
            sample.any { it in '\u0600'..'\u06FF' } -> "ar"
            sample.any { it in '\u0400'..'\u04FF' } -> "ru"
            sample.any { it in '\u0900'..'\u097F' } -> "hi"
            else -> {
                val lower = " ${sample.lowercase(Locale.ROOT)} "
                val scores = mapOf(
                    "es" to listOf(" el ", " la ", " que ", " de ", " y ", " en ", " los ").count { lower.contains(it) },
                    "fr" to listOf(" le ", " la ", " les ", " des ", " est ", " que ", " une ").count { lower.contains(it) },
                    "de" to listOf(" der ", " die ", " das ", " und ", " ist ", " nicht ", " ein ").count { lower.contains(it) },
                    "it" to listOf(" il ", " la ", " che ", " di ", " non ", " per ", " una ").count { lower.contains(it) },
                    "pt" to listOf(" o ", " a ", " que ", " de ", " não ", " para ", " um ").count { lower.contains(it) },
                    "en" to listOf(" the ", " and ", " that ", " with ", " for ", " is ", " was ").count { lower.contains(it) }
                )
                scores.maxByOrNull { it.value }?.takeIf { it.value > 0 }?.key ?: "en"
            }
        }
    }

    // -------------------------------------------------------------------------
    // Translation (Free MyMemory API)
    // -------------------------------------------------------------------------
    suspend fun translate(
        text: String,
        sourceLang: String = "auto",
        targetLang: String = "es"
    ): Result<TranslationResult> = withContext(Dispatchers.IO) {
        val clean = text.trim().take(1200)
        if (clean.isBlank()) return@withContext Result.failure(IllegalArgumentException("Enter text to translate."))
        val resolvedSrc = if (sourceLang == "auto") detectLanguage(clean) else sourceLang
        runCatching {
            val encoded = URLEncoder.encode(clean, "UTF-8")
            val pair = URLEncoder.encode("$resolvedSrc|$targetLang", "UTF-8")
            val url = "https://api.mymemory.translated.net/get?q=$encoded&langpair=$pair"
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 7000
                readTimeout = 8000
                requestMethod = "GET"
            }
            try {
                if (conn.responseCode != 200) error("Translation failed (HTTP ${conn.responseCode}).")
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val root = JSONObject(body)
                val translated = root.optJSONObject("responseData")?.optString("translatedText").orEmpty()
                if (translated.isBlank()) error("No translation returned.")
                TranslationResult(
                    original = clean,
                    translated = translated,
                    sourceLang = resolvedSrc,
                    targetLang = targetLang,
                    source = "MyMemory"
                )
            } finally {
                conn.disconnect()
            }
        }
    }

    // -------------------------------------------------------------------------
    // Text-to-Speech (Voice Selection, Rate/Pitch, Follow-Along, Pronunciation)
    // -------------------------------------------------------------------------
    fun warmUpVoices() {
        ensureTtsInitialized {}
    }

    fun pronounceWord(word: String, rate: Float = 0.9f, pitch: Float = 1.0f) {
        speak(word.trim().take(60), rate = rate, pitch = pitch, voiceName = currentVoiceName, onComplete = null)
    }

    fun speak(
        text: String,
        rate: Float = 1.0f,
        pitch: Float = 1.0f,
        voiceName: String = "",
        onComplete: (() -> Unit)? = null
    ) {
        val clean = text.trim().take(4800)
        if (clean.isBlank()) return
        onPageFinishedCallback = onComplete
        currentSpeakRate = rate.coerceIn(0.5f, 2.2f)
        currentSpeakPitch = pitch.coerceIn(0.6f, 1.6f)
        currentVoiceName = voiceName

        // Split into sentences for smooth follow-along highlighting & auto-scroll
        sentenceQueue = clean
            .split(Regex("(?<=[.!?])\\s+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .ifEmpty { listOf(clean) }

        ensureTtsInitialized {
            speakSentenceAt(0)
        }
    }

    private fun ensureTtsInitialized(onReady: () -> Unit) {
        if (ttsReady && tts != null) {
            onReady()
            return
        }
        if (tts == null) {
            _ttsStatus.value = "Initializing speech…"
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    ttsReady = true
                    tts?.language = Locale.getDefault()
                    tts?.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    runCatching {
                        val voices = tts?.voices.orEmpty()
                            .filter { !it.isNetworkConnectionRequired }
                            .map { it.name }
                            .sorted()
                        _availableVoices.value = voices
                    }
                    attachTtsListener()
                    onReady()
                } else {
                    _ttsStatus.value = "TTS unavailable on device"
                    _isSpeaking.value = false
                }
            }
        }
    }

    private fun applyVoice(engine: TextToSpeech, voiceName: String) {
        if (voiceName.isBlank()) return
        runCatching {
            val match: Voice? = engine.voices?.firstOrNull { it.name == voiceName }
            if (match != null) engine.voice = match
        }
    }

    private fun speakSentenceAt(index: Int) {
        val engine = tts ?: return
        val sentence = sentenceQueue.getOrNull(index) ?: run {
            _isSpeaking.value = false
            _activeSentenceText.value = ""
            _ttsStatus.value = "Finished page"
            onPageFinishedCallback?.invoke()
            return
        }
        applyVoice(engine, currentVoiceName)
        engine.setSpeechRate(currentSpeakRate)
        engine.setPitch(currentSpeakPitch)
        _activeSentenceText.value = sentence
        _isSpeaking.value = true
        _ttsStatus.value = "Reading (${index + 1}/${sentenceQueue.size})…"
        engine.speak(sentence, TextToSpeech.QUEUE_FLUSH, null, "pv_s_$index")
    }

    private fun attachTtsListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _isSpeaking.value = true
            }

            override fun onDone(utteranceId: String?) {
                val idx = utteranceId?.removePrefix("pv_s_")?.toIntOrNull()
                if (idx != null && _isSpeaking.value) {
                    val nextIdx = idx + 1
                    if (nextIdx < sentenceQueue.size) {
                        speakSentenceAt(nextIdx)
                    } else {
                        _isSpeaking.value = false
                        _activeSentenceText.value = ""
                        _ttsStatus.value = "Finished page"
                        onPageFinishedCallback?.invoke()
                    }
                } else {
                    _isSpeaking.value = false
                    _activeSentenceText.value = ""
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                _isSpeaking.value = false
                _activeSentenceText.value = ""
                _ttsStatus.value = "Speech error"
            }
        })
    }

    fun stopSpeaking() {
        onPageFinishedCallback = null
        sentenceQueue = emptyList()
        runCatching { tts?.stop() }
        _isSpeaking.value = false
        _activeSentenceText.value = ""
        _ttsStatus.value = "Stopped"
    }

    // -------------------------------------------------------------------------
    // OCR (Real Offline On-Device ML Kit Text Recognition)
    // -------------------------------------------------------------------------
    suspend fun recognizeText(bitmap: Bitmap): Result<String> = suspendCancellableCoroutine { cont ->
        runCatching {
            val image = InputImage.fromBitmap(bitmap, 0)
            ocrRecognizer.process(image)
                .addOnSuccessListener { visionText ->
                    val text = visionText.text.trim()
                    if (cont.isActive) {
                        if (text.isBlank()) cont.resume(Result.success("(No readable text detected on this page)"))
                        else cont.resume(Result.success(text))
                    }
                }
                .addOnFailureListener { err ->
                    if (cont.isActive) cont.resume(Result.failure(err))
                }
        }.onFailure { err ->
            if (cont.isActive) cont.resume(Result.failure(err))
        }
    }

    fun release() {
        stopSpeaking()
        runCatching { tts?.shutdown() }
        tts = null
        ttsReady = false
    }
}
