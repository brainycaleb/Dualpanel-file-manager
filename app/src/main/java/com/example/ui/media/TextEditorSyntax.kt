package com.example.ui.media

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import java.util.Locale

data class SyntaxPalette(
    val normal: Color,
    val keyword: Color,
    val stringLiteral: Color,
    val number: Color,
    val comment: Color,
    val tagOrType: Color,
    val punctuation: Color,
    val searchMatchBg: Color,
    val activeMatchBg: Color
)

data class TextSearchMatch(
    val start: Int,
    val endExclusive: Int
)

private val CODE_KEYWORDS = setOf(
    "package", "import", "class", "interface", "object", "fun", "val", "var", "return",
    "if", "else", "when", "for", "while", "do", "break", "continue", "try", "catch",
    "finally", "throw", "private", "public", "internal", "protected", "override",
    "open", "abstract", "sealed", "data", "enum", "suspend", "inline", "companion",
    "const", "true", "false", "null", "void", "def", "lambda", "async", "await",
    "export", "function", "let", "switch", "case", "default", "extends", "implements",
    "select", "from", "where", "insert", "into", "update", "delete", "create", "table",
    "join", "order", "group", "by", "limit", "as", "and", "or", "not", "in", "is"
)

fun detectLanguageLabel(extension: String): String {
    return when (extension.lowercase(Locale.ROOT)) {
        "kt", "kts" -> "Kotlin"
        "java" -> "Java"
        "py" -> "Python"
        "js", "mjs", "jsx" -> "JavaScript"
        "ts", "tsx" -> "TypeScript"
        "json" -> "JSON"
        "xml", "html", "htm", "svg" -> "XML / HTML"
        "css", "scss" -> "CSS"
        "md", "markdown" -> "Markdown"
        "sql" -> "SQL"
        "sh", "bash", "zsh" -> "Shell"
        "yaml", "yml" -> "YAML"
        "smali" -> "Smali"
        "asm", "s" -> "Assembly"
        "c", "h" -> "C"
        "cpp", "cc", "cxx", "hpp" -> "C++"
        "rs" -> "Rust"
        "go" -> "Go"
        "php" -> "PHP"
        "lrc" -> "Lyrics (LRC)"
        "ini", "cfg", "conf", "toml", "properties" -> "Config"
        else -> extension.uppercase(Locale.ROOT).ifBlank { "Plain Text" }
    }
}

fun findTextMatches(
    content: String,
    query: String,
    matchCase: Boolean,
    useRegex: Boolean
): List<TextSearchMatch> {
    if (query.isEmpty()) return emptyList()
    return runCatching {
        val regex = if (useRegex) {
            val opts = if (matchCase) emptySet() else setOf(RegexOption.IGNORE_CASE)
            Regex(query, opts)
        } else {
            val opts = if (matchCase) emptySet() else setOf(RegexOption.IGNORE_CASE)
            Regex(Regex.escape(query), opts)
        }
        regex.findAll(content)
            .take(500)
            .map { TextSearchMatch(it.range.first, it.range.last + 1) }
            .filter { it.endExclusive > it.start }
            .toList()
    }.getOrDefault(emptyList())
}

fun computeLineAndColumn(content: String, cursorIndex: Int): Pair<Int, Int> {
    val clamped = cursorIndex.coerceIn(0, content.length)
    var line = 1
    var lastBreak = -1
    for (i in 0 until clamped) {
        if (content[i] == '\n') {
            line++
            lastBreak = i
        }
    }
    return line to (clamped - lastBreak)
}

fun indexForLineNumber(content: String, targetLineOneBased: Int): Int {
    if (targetLineOneBased <= 1) return 0
    var currentLine = 1
    for (i in content.indices) {
        if (content[i] == '\n') {
            currentLine++
            if (currentLine >= targetLineOneBased) {
                return (i + 1).coerceAtMost(content.length)
            }
        }
    }
    return content.length
}

fun detectLineEndingLabel(content: String): String {
    val crlf = content.contains("\r\n")
    val lf = content.indexOf('\n') >= 0
    return when {
        crlf -> "CRLF"
        lf -> "LF"
        else -> "LF"
    }
}

fun highlightSyntax(
    line: String,
    extension: String,
    palette: SyntaxPalette
): AnnotatedString {
    val ext = extension.lowercase(Locale.ROOT)
    val trimmed = line.trimStart()
    return buildAnnotatedString {
        when {
            ext == "smali" -> {
                return highlightSmaliLine(line, palette)
            }
            trimmed.startsWith("//") || (ext in setOf("py", "sh", "bash", "yaml", "yml", "properties", "conf", "toml", "ini") && trimmed.startsWith("#")) -> {
                withStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic)) {
                    append(line)
                }
                return@buildAnnotatedString
            }
            ext == "md" || ext == "markdown" -> {
                when {
                    trimmed.startsWith("#") -> {
                        withStyle(SpanStyle(color = palette.keyword, fontWeight = FontWeight.Bold)) { append(line) }
                        return@buildAnnotatedString
                    }
                    trimmed.startsWith("```") -> {
                        withStyle(SpanStyle(color = palette.tagOrType, fontWeight = FontWeight.SemiBold)) { append(line) }
                        return@buildAnnotatedString
                    }
                    trimmed.startsWith(">") -> {
                        withStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic)) { append(line) }
                        return@buildAnnotatedString
                    }
                }
            }
            ext == "lrc" && trimmed.startsWith("[") -> {
                val close = line.indexOf(']')
                if (close > 0) {
                    withStyle(SpanStyle(color = palette.tagOrType, fontWeight = FontWeight.Bold)) {
                        append(line.substring(0, close + 1))
                    }
                    withStyle(SpanStyle(color = palette.normal)) {
                        append(line.substring(close + 1))
                    }
                    return@buildAnnotatedString
                }
            }
        }

        // Tokenize general code / JSON / XML / HTML / SQL / YAML
        var i = 0
        val n = line.length
        while (i < n) {
            val ch = line[i]
            when {
                // Line comment inside code
                ch == '/' && i + 1 < n && line[i + 1] == '/' -> {
                    withStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic)) {
                        append(line.substring(i))
                    }
                    i = n
                }
                // String literals
                ch == '"' || ch == '\'' -> {
                    val quote = ch
                    var j = i + 1
                    while (j < n) {
                        if (line[j] == '\\' && j + 1 < n) {
                            j += 2
                        } else if (line[j] == quote) {
                            j++
                            break
                        } else {
                            j++
                        }
                    }
                    val token = line.substring(i, j)
                    val isJsonKey = ext == "json" && line.drop(j).trimStart().startsWith(":")
                    val col = if (isJsonKey) palette.tagOrType else palette.stringLiteral
                    withStyle(SpanStyle(color = col)) { append(token) }
                    i = j
                }
                // XML / HTML tags
                ch == '<' && ext in setOf("xml", "html", "htm", "svg") -> {
                    val close = line.indexOf('>', i)
                    if (close > i) {
                        withStyle(SpanStyle(color = palette.tagOrType)) {
                            append(line.substring(i, close + 1))
                        }
                        i = close + 1
                    } else {
                        withStyle(SpanStyle(color = palette.punctuation)) { append(ch) }
                        i++
                    }
                }
                // Annotations (@Composable, @OptIn, etc.)
                ch == '@' -> {
                    var j = i + 1
                    while (j < n && (line[j].isLetterOrDigit() || line[j] == '_')) j++
                    withStyle(SpanStyle(color = palette.tagOrType, fontWeight = FontWeight.Medium)) {
                        append(line.substring(i, j))
                    }
                    i = j
                }
                // Numbers
                ch.isDigit() -> {
                    var j = i + 1
                    while (j < n && (line[j].isLetterOrDigit() || line[j] == '.' || line[j] == '_')) j++
                    withStyle(SpanStyle(color = palette.number)) {
                        append(line.substring(i, j))
                    }
                    i = j
                }
                // Identifiers & keywords
                ch.isLetter() || ch == '_' -> {
                    var j = i + 1
                    while (j < n && (line[j].isLetterOrDigit() || line[j] == '_')) j++
                    val word = line.substring(i, j)
                    val lower = word.lowercase(Locale.ROOT)
                    when {
                        word in CODE_KEYWORDS || lower in CODE_KEYWORDS -> {
                            withStyle(SpanStyle(color = palette.keyword, fontWeight = FontWeight.SemiBold)) {
                                append(word)
                            }
                        }
                        word.first().isUpperCase() -> {
                            withStyle(SpanStyle(color = palette.tagOrType)) { append(word) }
                        }
                        else -> {
                            withStyle(SpanStyle(color = palette.normal)) { append(word) }
                        }
                    }
                    i = j
                }
                // Brackets & operators
                ch in "{}[]():;=+-*/<>!&|" -> {
                    withStyle(SpanStyle(color = palette.punctuation)) { append(ch) }
                    i++
                }
                else -> {
                    withStyle(SpanStyle(color = palette.normal)) { append(ch) }
                    i++
                }
            }
        }
    }
}

private val SMALI_MODIFIERS = setOf(
    "public", "private", "protected", "static", "final", "synchronized", "bridge",
    "varargs", "native", "abstract", "strictfp", "synthetic", "constructor", "enum",
    "annotation", "interface", "volatile", "transient", "declared-synchronized"
)

private val SMALI_OPCODES = setOf(
    "nop", "move", "move/from16", "move/16", "move-wide", "move-object", "move-object/from16",
    "move-result", "move-result-wide", "move-result-object", "move-exception",
    "return-void", "return", "return-wide", "return-object",
    "const/4", "const/16", "const", "const/high16", "const-wide/16", "const-wide/32", "const-wide",
    "const-string", "const-string/jumbo", "const-class",
    "monitor-enter", "monitor-exit", "check-cast", "instance-of", "array-length",
    "new-instance", "new-array", "filled-new-array", "fill-array-data", "throw",
    "goto", "goto/16", "goto/32", "packed-switch", "sparse-switch",
    "cmpl-float", "cmpg-float", "cmpl-double", "cmpg-double", "cmp-long",
    "if-eq", "if-ne", "if-lt", "if-ge", "if-gt", "if-le",
    "if-eqz", "if-nez", "if-ltz", "if-gez", "if-gtz", "if-lez",
    "aget", "aget-object", "aget-boolean", "aget-byte", "aget-char", "aget-short", "aget-wide",
    "aput", "aput-object", "aput-boolean", "aput-byte", "aput-char", "aput-short", "aput-wide",
    "iget", "iget-object", "iget-boolean", "iget-byte", "iget-char", "iget-short", "iget-wide",
    "iput", "iput-object", "iput-boolean", "iput-byte", "iput-char", "iput-short", "iput-wide",
    "sget", "sget-object", "sget-boolean", "sget-byte", "sget-char", "sget-short", "sget-wide",
    "sput", "sput-object", "sput-boolean", "sput-byte", "sput-char", "sput-short", "sput-wide",
    "invoke-virtual", "invoke-super", "invoke-direct", "invoke-static", "invoke-interface",
    "invoke-virtual/range", "invoke-super/range", "invoke-direct/range", "invoke-static/range",
    "invoke-interface/range", "invoke-polymorphic", "invoke-custom",
    "neg-int", "not-int", "add-int", "sub-int", "mul-int", "div-int", "rem-int",
    "and-int", "or-int", "xor-int", "shl-int", "shr-int", "ushr-int",
    "add-int/lit8", "add-int/lit16", "add-int/2addr", "sub-int/2addr",
    "int-to-long", "int-to-float", "int-to-double", "long-to-int", "float-to-int", "double-to-int"
)

private val SMALI_REGISTER_REGEX = Regex("^[vp]\\d+$")

fun highlightSmaliLine(line: String, palette: SyntaxPalette): AnnotatedString = buildAnnotatedString {
    val n = line.length
    var i = 0
    while (i < n) {
        val ch = line[i]
        when {
            ch == '#' -> {
                withStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic)) {
                    append(line.substring(i))
                }
                i = n
            }
            ch == '"' -> {
                var j = i + 1
                while (j < n) {
                    if (line[j] == '\\' && j + 1 < n) j += 2
                    else if (line[j] == '"') { j++; break }
                    else j++
                }
                withStyle(SpanStyle(color = palette.stringLiteral)) {
                    append(line.substring(i, j))
                }
                i = j
            }
            // Smali directive (.class, .method, .locals, .end ...)
            ch == '.' -> {
                var j = i + 1
                while (j < n && (line[j].isLetterOrDigit() || line[j] == '-' || line[j] == '_')) j++
                withStyle(SpanStyle(color = palette.keyword, fontWeight = FontWeight.Bold)) {
                    append(line.substring(i, j))
                }
                i = j
            }
            // Label (:cond_0, :goto_1, :try_start_0)
            ch == ':' -> {
                var j = i + 1
                while (j < n && (line[j].isLetterOrDigit() || line[j] == '_')) j++
                if (j > i + 1) {
                    withStyle(SpanStyle(color = palette.tagOrType, fontWeight = FontWeight.Bold)) {
                        append(line.substring(i, j))
                    }
                    i = j
                } else {
                    withStyle(SpanStyle(color = palette.punctuation)) { append(ch) }
                    i++
                }
            }
            // Class / type descriptor (Ljava/lang/String;)
            ch == 'L' && i + 1 < n && (line[i + 1].isLetter() || line[i + 1] == '_') -> {
                val semi = line.indexOf(';', i)
                val endCandidate = line.indexOfAny(charArrayOf(' ', '\t', ')', ',', '\n'), i)
                if (semi > i && (endCandidate == -1 || semi < endCandidate) && line.substring(i, semi).contains('/')) {
                    withStyle(SpanStyle(color = palette.tagOrType)) {
                        append(line.substring(i, semi + 1))
                    }
                    i = semi + 1
                } else {
                    var j = i + 1
                    while (j < n && (line[j].isLetterOrDigit() || line[j] == '_' || line[j] == '-' || line[j] == '/')) j++
                    val word = line.substring(i, j)
                    withStyle(SpanStyle(color = palette.normal)) { append(word) }
                    i = j
                }
            }
            // Numbers & hex literals (0x1a, -0x4, 12)
            ch.isDigit() || (ch == '-' && i + 1 < n && line[i + 1].isDigit()) -> {
                var j = i + 1
                while (j < n && (line[j].isLetterOrDigit() || line[j] == '.' || line[j] == '_')) j++
                withStyle(SpanStyle(color = palette.number)) {
                    append(line.substring(i, j))
                }
                i = j
            }
            // Words: opcodes, modifiers, registers
            ch.isLetter() || ch == '_' -> {
                var j = i + 1
                while (j < n && (line[j].isLetterOrDigit() || line[j] == '_' || line[j] == '-' || line[j] == '/')) j++
                val word = line.substring(i, j)
                when {
                    word in SMALI_OPCODES -> {
                        withStyle(SpanStyle(color = palette.keyword, fontWeight = FontWeight.SemiBold)) {
                            append(word)
                        }
                    }
                    word in SMALI_MODIFIERS -> {
                        withStyle(SpanStyle(color = palette.keyword)) {
                            append(word)
                        }
                    }
                    SMALI_REGISTER_REGEX.matches(word) -> {
                        withStyle(SpanStyle(color = palette.number, fontWeight = FontWeight.Medium)) {
                            append(word)
                        }
                    }
                    else -> {
                        withStyle(SpanStyle(color = palette.normal)) { append(word) }
                    }
                }
                i = j
            }
            ch in "{}[](),=->;" -> {
                withStyle(SpanStyle(color = palette.punctuation)) { append(ch) }
                i++
            }
            else -> {
                withStyle(SpanStyle(color = palette.normal)) { append(ch) }
                i++
            }
        }
    }
}

