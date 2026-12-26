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

data class SupportedCodeLanguage(
    val id: String,
    val label: String,
    val defaultExt: String,
    val extensions: Set<String>,
    val category: String,
    val starterTemplate: String
)

val SUPPORTED_CODE_LANGUAGES: List<SupportedCodeLanguage> = listOf(
    SupportedCodeLanguage(
        id = "kotlin",
        label = "Kotlin",
        defaultExt = "kt",
        extensions = setOf("kt", "kts"),
        category = "JVM & Mobile",
        starterTemplate = """
            package com.example.app

            fun main() {
                val message = "Hello from PaneVault IDE"
                println(message)
            }
        """.trimIndent()
    ),
    SupportedCodeLanguage(
        id = "java",
        label = "Java",
        defaultExt = "java",
        extensions = setOf("java"),
        category = "JVM & Mobile",
        starterTemplate = """
            public class Main {
                public static void main(String[] args) {
                    System.out.println("Hello from PaneVault IDE");
                }
            }
        """.trimIndent()
    ),
    SupportedCodeLanguage(
        id = "python",
        label = "Python",
        defaultExt = "py",
        extensions = setOf("py"),
        category = "Scripting",
        starterTemplate = """
            #!/usr/bin/env python3

            def greet(name: str) -> str:
                return f"Hello, {name}!"

            if __name__ == "__main__":
                print(greet("PaneVault"))
        """.trimIndent()
    ),
    SupportedCodeLanguage(
        id = "javascript",
        label = "JavaScript",
        defaultExt = "js",
        extensions = setOf("js", "mjs", "jsx"),
        category = "Web",
        starterTemplate = """
            // JavaScript module
            export function greet(name = "PaneVault") {
              console.log(`Hello, ${'$'}{name}!`);
            }

            greet();
        """.trimIndent()
    ),
    SupportedCodeLanguage(
        id = "typescript",
        label = "TypeScript",
        defaultExt = "ts",
        extensions = setOf("ts", "tsx"),
        category = "Web",
        starterTemplate = """
            interface User {
              id: number;
              name: string;
            }

            const greet = (user: User): string => `Hello, ${'$'}{user.name}`;
        """.trimIndent()
    ),
    SupportedCodeLanguage(
        id = "c",
        label = "C",
        defaultExt = "c",
        extensions = setOf("c", "h"),
        category = "Systems",
        starterTemplate = """
            #include <stdio.h>

            int main(void) {
                printf("Hello from C\n");
                return 0;
            }
        """.trimIndent()
    ),
    SupportedCodeLanguage(
        id = "cpp",
        label = "C++",
        defaultExt = "cpp",
        extensions = setOf("cpp", "cc", "cxx", "hpp"),
        category = "Systems",
        starterTemplate = """
            #include <iostream>
            #include <string>

            int main() {
                std::string msg = "Hello from C++";
                std::cout << msg << '\n';
                return 0;
            }
        """.trimIndent()
    ),
    SupportedCodeLanguage(
        id = "rust",
        label = "Rust",
        defaultExt = "rs",
        extensions = setOf("rs"),
        category = "Systems",
        starterTemplate = """
            fn main() {
                let target = "PaneVault";
                println!("Hello, {}!", target);
            }
        """.trimIndent()
    ),
    SupportedCodeLanguage(
        id = "go",
        label = "Go",
        defaultExt = "go",
        extensions = setOf("go"),
        category = "Systems",
        starterTemplate = """
            package main

            import "fmt"

            func main() {
                fmt.Println("Hello from Go")
            }
        """.trimIndent()
    ),
    SupportedCodeLanguage(
        id = "php",
        label = "PHP",
        defaultExt = "php",
        extensions = setOf("php"),
        category = "Web",
        starterTemplate = """
            <?php
            function greet(string ${'$'}name): string {
                return "Hello, " . ${'$'}name;
            }
            echo greet("PaneVault");
        """.trimIndent()
    ),
    SupportedCodeLanguage(
        id = "ruby",
        label = "Ruby",
        defaultExt = "rb",
        extensions = setOf("rb"),
        category = "Scripting",
        starterTemplate = """
            # Ruby script
            def greet(name)
              "Hello, #{name}!"
            end

            puts greet("PaneVault")
        """.trimIndent()
    ),
    SupportedCodeLanguage(
        id = "sql",
        label = "SQL",
        defaultExt = "sql",
        extensions = setOf("sql"),
        category = "Data",
        starterTemplate = """
            -- Query example
            SELECT id, name, updated_at
            FROM files
            WHERE size_bytes > 1024
            ORDER BY updated_at DESC
            LIMIT 50;
        """.trimIndent()
    ),
    SupportedCodeLanguage(
        id = "html",
        label = "HTML",
        defaultExt = "html",
        extensions = setOf("html", "htm"),
        category = "Web",
        starterTemplate = """
            <!DOCTYPE html>
            <html lang="en">
            <head>
              <meta charset="UTF-8" />
              <title>PaneVault Page</title>
            </head>
            <body>
              <h1>Hello World</h1>
            </body>
            </html>
        """.trimIndent()
    ),
    SupportedCodeLanguage(
        id = "xml",
        label = "XML / SVG",
        defaultExt = "xml",
        extensions = setOf("xml", "svg"),
        category = "Markup & Data",
        starterTemplate = """
            <?xml version="1.0" encoding="utf-8"?>
            <manifest package="com.example.app">
                <application android:label="App" />
            </manifest>
        """.trimIndent()
    ),
    SupportedCodeLanguage(
        id = "css",
        label = "CSS / SCSS",
        defaultExt = "css",
        extensions = setOf("css", "scss"),
        category = "Web",
        starterTemplate = """
            /* Stylesheet */
            :root {
              --accent: #38BDF8;
            }

            body {
              margin: 0;
              color: #0F172A;
            }
        """.trimIndent()
    ),
    SupportedCodeLanguage(
        id = "json",
        label = "JSON",
        defaultExt = "json",
        extensions = setOf("json"),
        category = "Markup & Data",
        starterTemplate = """
            {
              "name": "panevault-config",
              "version": 1,
              "enabled": true,
              "tags": ["android", "ide"]
            }
        """.trimIndent()
    ),
    SupportedCodeLanguage(
        id = "yaml",
        label = "YAML",
        defaultExt = "yaml",
        extensions = setOf("yaml", "yml"),
        category = "Markup & Data",
        starterTemplate = """
            # YAML configuration
            app:
              name: PaneVault
              debug: false
              ports:
                - 8080
        """.trimIndent()
    ),
    SupportedCodeLanguage(
        id = "toml",
        label = "TOML",
        defaultExt = "toml",
        extensions = setOf("toml"),
        category = "Markup & Data",
        starterTemplate = """
            # TOML configuration
            [package]
            name = "panevault"
            version = "1.0.0"
        """.trimIndent()
    ),
    SupportedCodeLanguage(
        id = "shell",
        label = "Shell / Bash",
        defaultExt = "sh",
        extensions = setOf("sh", "bash", "zsh"),
        category = "Scripting",
        starterTemplate = """
            #!/usr/bin/env bash
            set -euo pipefail

            echo "Running script on ${'$'}(date)"
        """.trimIndent()
    ),
    SupportedCodeLanguage(
        id = "smali",
        label = "Smali",
        defaultExt = "smali",
        extensions = setOf("smali"),
        category = "Reverse Eng.",
        starterTemplate = """
            .class public Lcom/example/Hello;
            .super Ljava/lang/Object;

            .method public static main()V
                .locals 1
                const-string v0, "Hello Smali"
                return-void
            .end method
        """.trimIndent()
    ),
    SupportedCodeLanguage(
        id = "assembly",
        label = "Assembly",
        defaultExt = "asm",
        extensions = setOf("asm", "s"),
        category = "Reverse Eng.",
        starterTemplate = """
            ; Assembly snippet
            .global _start
            .text
            _start:
                mov x0, #0
                svc #0
                ret
        """.trimIndent()
    ),
    SupportedCodeLanguage(
        id = "gradle",
        label = "Gradle",
        defaultExt = "gradle",
        extensions = setOf("gradle"),
        category = "JVM & Mobile",
        starterTemplate = """
            plugins {
                id 'com.android.application'
            }

            android {
                compileSdk 35
            }
        """.trimIndent()
    ),
    SupportedCodeLanguage(
        id = "markdown",
        label = "Markdown",
        defaultExt = "md",
        extensions = setOf("md", "markdown"),
        category = "Docs",
        starterTemplate = """
            # Title

            Write **Markdown** notes here.

            - Item 1
            - Item 2
        """.trimIndent()
    ),
    SupportedCodeLanguage(
        id = "config",
        label = "Config / INI",
        defaultExt = "ini",
        extensions = setOf("ini", "cfg", "conf", "properties", "prop", "env", "gitignore"),
        category = "Markup & Data",
        starterTemplate = """
            # Configuration
            [general]
            enabled=true
            timeout_ms=5000
        """.trimIndent()
    ),
    SupportedCodeLanguage(
        id = "lrc",
        label = "Lyrics (LRC)",
        defaultExt = "lrc",
        extensions = setOf("lrc"),
        category = "Docs",
        starterTemplate = """
            [ti:Track Title]
            [ar:Artist]
            [00:00.00]First synced lyric line
        """.trimIndent()
    ),
    SupportedCodeLanguage(
        id = "text",
        label = "Plain Text",
        defaultExt = "txt",
        extensions = setOf("txt", "log", "csv", "tsv"),
        category = "Docs",
        starterTemplate = ""
    )
)

fun findLanguageForExtension(extension: String): SupportedCodeLanguage {
    val clean = extension.lowercase(Locale.ROOT).trimStart('.')
    return SUPPORTED_CODE_LANGUAGES.firstOrNull { clean in it.extensions }
        ?: SUPPORTED_CODE_LANGUAGES.last()
}

fun detectLanguageLabel(extension: String): String {
    val clean = extension.lowercase(Locale.ROOT).trimStart('.')
    if (clean.isBlank()) return "Plain Text"
    val found = SUPPORTED_CODE_LANGUAGES.firstOrNull { clean in it.extensions }
    return found?.label ?: clean.uppercase(Locale.ROOT)
}

private val KOTLIN_KEYWORDS = setOf(
    "package", "import", "class", "interface", "object", "fun", "val", "var", "return",
    "if", "else", "when", "for", "while", "do", "break", "continue", "try", "catch",
    "finally", "throw", "private", "public", "internal", "protected", "override", "open",
    "abstract", "sealed", "data", "enum", "suspend", "inline", "noinline", "crossinline",
    "companion", "const", "lateinit", "by", "in", "out", "is", "as", "true", "false",
    "null", "this", "super", "typealias", "init", "constructor", "value", "operator", "infix"
)

private val JAVA_KEYWORDS = setOf(
    "package", "import", "class", "interface", "enum", "record", "extends", "implements",
    "public", "private", "protected", "static", "final", "abstract", "synchronized", "volatile",
    "transient", "native", "void", "boolean", "byte", "short", "char", "int", "long", "float",
    "double", "if", "else", "switch", "case", "default", "for", "while", "do", "break",
    "continue", "return", "try", "catch", "finally", "throw", "throws", "new", "this", "super",
    "instanceof", "true", "false", "null", "var"
)

private val PYTHON_KEYWORDS = setOf(
    "False", "None", "True", "and", "as", "assert", "async", "await", "break", "class",
    "continue", "def", "del", "elif", "else", "except", "finally", "for", "from", "global",
    "if", "import", "in", "is", "lambda", "nonlocal", "not", "or", "pass", "raise", "return",
    "try", "while", "with", "yield", "match", "case", "self", "cls"
)

private val JS_TS_KEYWORDS = setOf(
    "import", "export", "from", "default", "function", "const", "let", "var", "return",
    "if", "else", "switch", "case", "for", "while", "do", "break", "continue", "try", "catch",
    "finally", "throw", "class", "extends", "implements", "interface", "type", "enum",
    "public", "private", "protected", "readonly", "async", "await", "yield", "new", "this",
    "super", "typeof", "instanceof", "in", "of", "as", "true", "false", "null", "undefined",
    "void", "never", "unknown", "any", "string", "number", "boolean"
)

private val C_CPP_KEYWORDS = setOf(
    "auto", "break", "case", "char", "const", "continue", "default", "do", "double", "else",
    "enum", "extern", "float", "for", "goto", "if", "inline", "int", "long", "register",
    "restrict", "return", "short", "signed", "sizeof", "static", "struct", "switch", "typedef",
    "union", "unsigned", "void", "volatile", "while", "class", "namespace", "using", "template",
    "typename", "public", "private", "protected", "virtual", "override", "final", "nullptr",
    "true", "false", "new", "delete", "this", "constexpr", "noexcept", "bool", "size_t",
    "uint8_t", "uint16_t", "uint32_t", "uint64_t", "int32_t", "int64_t", "std"
)

private val RUST_KEYWORDS = setOf(
    "as", "async", "await", "break", "const", "continue", "crate", "dyn", "else", "enum",
    "extern", "false", "fn", "for", "if", "impl", "in", "let", "loop", "match", "mod",
    "move", "mut", "pub", "ref", "return", "self", "Self", "static", "struct", "super",
    "trait", "true", "type", "unsafe", "use", "where", "while", "i8", "i16", "i32", "i64",
    "u8", "u16", "u32", "u64", "usize", "isize", "f32", "f64", "bool", "str", "Some", "None", "Ok", "Err"
)

private val GO_KEYWORDS = setOf(
    "break", "case", "chan", "const", "continue", "default", "defer", "else", "fallthrough",
    "for", "func", "go", "goto", "if", "import", "interface", "map", "package", "range",
    "return", "select", "struct", "switch", "type", "var", "true", "false", "nil", "iota",
    "int", "int64", "uint", "uint32", "uint64", "string", "bool", "byte", "rune", "error",
    "make", "len", "cap", "append", "copy", "delete"
)

private val PHP_KEYWORDS = setOf(
    "abstract", "and", "array", "as", "break", "callable", "case", "catch", "class", "clone",
    "const", "continue", "declare", "default", "do", "echo", "else", "elseif", "empty",
    "enddeclare", "endfor", "endforeach", "endif", "endswitch", "endwhile", "enum", "extends",
    "final", "finally", "fn", "for", "foreach", "function", "global", "goto", "if",
    "implements", "include", "include_once", "instanceof", "interface", "isset", "list",
    "match", "namespace", "new", "or", "print", "private", "protected", "public", "readonly",
    "require", "require_once", "return", "static", "switch", "throw", "trait", "try",
    "unset", "use", "var", "while", "xor", "yield", "true", "false", "null", "string", "int"
)

private val RUBY_KEYWORDS = setOf(
    "BEGIN", "END", "alias", "and", "begin", "break", "case", "class", "def", "defined?",
    "do", "else", "elsif", "end", "ensure", "false", "for", "if", "in", "module", "next",
    "nil", "not", "or", "redo", "rescue", "retry", "return", "self", "super", "then", "true",
    "undef", "unless", "until", "when", "while", "yield", "require", "require_relative", "puts"
)

private val SQL_KEYWORDS = setOf(
    "select", "from", "where", "insert", "into", "values", "update", "set", "delete", "create",
    "alter", "drop", "table", "index", "view", "trigger", "database", "if", "exists", "not",
    "null", "primary", "key", "foreign", "references", "unique", "default", "join", "inner",
    "left", "right", "full", "outer", "on", "group", "by", "having", "order", "asc", "desc",
    "limit", "offset", "union", "all", "distinct", "as", "and", "or", "in", "is", "like",
    "between", "case", "when", "then", "else", "end", "count", "sum", "avg", "min", "max",
    "integer", "text", "real", "blob", "varchar", "boolean", "pragma", "begin", "commit", "rollback"
)

private val SHELL_KEYWORDS = setOf(
    "if", "then", "else", "elif", "fi", "case", "esac", "for", "select", "while", "until",
    "do", "done", "in", "function", "time", "return", "exit", "export", "local", "readonly",
    "declare", "typeset", "unset", "shift", "source", "echo", "printf", "read", "cd", "pwd",
    "set", "trap", "true", "false"
)

private val CSS_KEYWORDS = setOf(
    "important", "inherit", "initial", "unset", "none", "auto", "block", "inline", "flex",
    "grid", "absolute", "relative", "fixed", "sticky", "solid", "dashed", "dotted", "center",
    "left", "right", "top", "bottom", "bold", "normal", "italic", "px", "rem", "em", "vh", "vw"
)

private val DATA_LITERALS = setOf("true", "false", "null", "yes", "no", "on", "off")

private val ASM_OPCODES = setOf(
    "mov", "movz", "movk", "movn", "ldr", "ldrb", "ldrh", "str", "strb", "strh", "ldp", "stp",
    "add", "adds", "sub", "subs", "mul", "div", "sdiv", "udiv", "and", "orr", "eor", "bic",
    "lsl", "lsr", "asr", "cmp", "cmn", "tst", "b", "bl", "br", "blr", "bx", "blx", "ret",
    "beq", "bne", "blt", "ble", "bgt", "bge", "cbz", "cbnz", "tbz", "tbnz", "svc", "syscall",
    "int", "jmp", "je", "jne", "jz", "jnz", "jg", "jl", "call", "push", "pop", "lea", "xor",
    "inc", "dec", "nop", "adr", "adrp", "mvn", "swi", "hlt"
)

private val ASM_REGISTERS = Regex(
    "^([rxw](?:[0-9]|[12][0-9]|30)|sp|lr|pc|fp|xzr|wzr|e?[abcd]x|r?(?:[abcd]x|si|di|bp|sp|ip)|r(?:[89]|1[0-5]))$",
    RegexOption.IGNORE_CASE
)

private fun keywordsForExtension(ext: String): Set<String> = when (ext) {
    "kt", "kts", "gradle" -> KOTLIN_KEYWORDS
    "java" -> JAVA_KEYWORDS
    "py" -> PYTHON_KEYWORDS
    "js", "mjs", "jsx", "ts", "tsx" -> JS_TS_KEYWORDS
    "c", "h", "cpp", "cc", "cxx", "hpp" -> C_CPP_KEYWORDS
    "rs" -> RUST_KEYWORDS
    "go" -> GO_KEYWORDS
    "php" -> PHP_KEYWORDS
    "rb" -> RUBY_KEYWORDS
    "sql" -> SQL_KEYWORDS
    "sh", "bash", "zsh" -> SHELL_KEYWORDS
    "css", "scss" -> CSS_KEYWORDS
    "json", "yaml", "yml", "toml", "ini", "cfg", "conf", "properties", "prop", "env" -> DATA_LITERALS
    else -> emptySet()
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
    val ext = extension.lowercase(Locale.ROOT).trimStart('.')
    val trimmed = line.trimStart()
    if (ext == "smali") {
        return highlightSmaliLine(line, palette)
    }
    if (ext == "asm" || ext == "s") {
        return highlightAssemblyLine(line, palette)
    }

    val hashCommentLangs = setOf("py", "rb", "sh", "bash", "zsh", "yaml", "yml", "toml", "ini", "cfg", "conf", "properties", "prop", "env", "gitignore", "php")
    val slashCommentLangs = setOf("kt", "kts", "java", "js", "mjs", "jsx", "ts", "tsx", "c", "h", "cpp", "cc", "cxx", "hpp", "rs", "go", "php", "css", "scss", "gradle", "json")
    val isXmlOrHtml = ext in setOf("xml", "html", "htm", "svg")
    val isPlainText = ext in setOf("txt", "log", "csv", "tsv", "")

    return buildAnnotatedString {
        if (isPlainText) {
            withStyle(SpanStyle(color = palette.normal)) { append(line) }
            return@buildAnnotatedString
        }
        when {
            ext in slashCommentLangs && trimmed.startsWith("//") -> {
                withStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic)) { append(line) }
                return@buildAnnotatedString
            }
            ext in hashCommentLangs && trimmed.startsWith("#") -> {
                withStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic)) { append(line) }
                return@buildAnnotatedString
            }
            ext == "sql" && trimmed.startsWith("--") -> {
                withStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic)) { append(line) }
                return@buildAnnotatedString
            }
            (ext in setOf("ini", "cfg", "conf")) && trimmed.startsWith(";") -> {
                withStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic)) { append(line) }
                return@buildAnnotatedString
            }
            (ext in setOf("ini", "cfg", "conf", "toml")) && trimmed.startsWith("[") && trimmed.endsWith("]") -> {
                withStyle(SpanStyle(color = palette.tagOrType, fontWeight = FontWeight.Bold)) { append(line) }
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

        val keywords = keywordsForExtension(ext)
        val caseInsensitiveKeywords = ext == "sql"
        val lowerKeywords = if (caseInsensitiveKeywords) keywords else emptySet()

        var i = 0
        val n = line.length
        while (i < n) {
            val ch = line[i]
            when {
                // Inline // comment
                ext in slashCommentLangs && ch == '/' && i + 1 < n && line[i + 1] == '/' -> {
                    withStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic)) {
                        append(line.substring(i))
                    }
                    i = n
                }
                // Inline /* ... */ block comment
                ext in slashCommentLangs && ch == '/' && i + 1 < n && line[i + 1] == '*' -> {
                    val end = line.indexOf("*/", i + 2)
                    val stop = if (end >= 0) end + 2 else n
                    withStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic)) {
                        append(line.substring(i, stop))
                    }
                    i = stop
                }
                // Inline # comment
                ext in hashCommentLangs && ch == '#' -> {
                    withStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic)) {
                        append(line.substring(i))
                    }
                    i = n
                }
                // Inline -- SQL comment
                ext == "sql" && ch == '-' && i + 1 < n && line[i + 1] == '-' -> {
                    withStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic)) {
                        append(line.substring(i))
                    }
                    i = n
                }
                // C/C++ preprocessor directives (#include, #define, #ifdef, #pragma)
                ext in setOf("c", "h", "cpp", "cc", "cxx", "hpp") && ch == '#' -> {
                    var j = i + 1
                    while (j < n && (line[j].isLetterOrDigit() || line[j] == '_')) j++
                    withStyle(SpanStyle(color = palette.keyword, fontWeight = FontWeight.SemiBold)) {
                        append(line.substring(i, j))
                    }
                    i = j
                }
                // HTML/XML <!-- ... --> comment
                isXmlOrHtml && line.startsWith("<!--", i) -> {
                    val end = line.indexOf("-->", i + 4)
                    val stop = if (end >= 0) end + 3 else n
                    withStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic)) {
                        append(line.substring(i, stop))
                    }
                    i = stop
                }
                // String literals (including backticks for JS/TS/Markdown/Go)
                ch == '"' || ch == '\'' || ch == '`' -> {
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
                isXmlOrHtml && ch == '<' -> {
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
                // PHP variables ($var) or Shell $VAR
                (ext in setOf("php", "sh", "bash", "zsh")) && ch == '$' -> {
                    var j = i + 1
                    if (j < n && line[j] == '{') {
                        val close = line.indexOf('}', j + 1)
                        j = if (close > j) close + 1 else n
                    } else {
                        while (j < n && (line[j].isLetterOrDigit() || line[j] == '_')) j++
                    }
                    withStyle(SpanStyle(color = palette.tagOrType)) {
                        append(line.substring(i, j))
                    }
                    i = j
                }
                // Annotations / decorators / CSS at-rules (@Composable, @property, @media)
                ch == '@' -> {
                    var j = i + 1
                    while (j < n && (line[j].isLetterOrDigit() || line[j] == '_' || line[j] == '-')) j++
                    withStyle(SpanStyle(color = palette.tagOrType, fontWeight = FontWeight.Medium)) {
                        append(line.substring(i, j))
                    }
                    i = j
                }
                // CSS hex color (#38BDF8)
                ext in setOf("css", "scss") && ch == '#' -> {
                    var j = i + 1
                    while (j < n && (line[j].isDigit() || line[j] in 'a'..'f' || line[j] in 'A'..'F')) j++
                    withStyle(SpanStyle(color = palette.number)) {
                        append(line.substring(i, j))
                    }
                    i = j
                }
                // Numbers (decimal, hex, binary, float)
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
                    while (j < n && (line[j].isLetterOrDigit() || line[j] == '_' || (ext in setOf("css", "scss") && line[j] == '-'))) j++
                    val word = line.substring(i, j)
                    val lower = word.lowercase(Locale.ROOT)
                    val isKeyword = word in keywords || (caseInsensitiveKeywords && lower in lowerKeywords)
                    val isYamlOrConfigKey = ext in setOf("yaml", "yml", "toml", "ini", "cfg", "conf", "properties", "prop") &&
                        line.drop(j).trimStart().let { it.startsWith(":") || it.startsWith("=") }
                    val isCssProp = ext in setOf("css", "scss") && line.drop(j).trimStart().startsWith(":")
                    when {
                        isKeyword -> {
                            withStyle(SpanStyle(color = palette.keyword, fontWeight = FontWeight.SemiBold)) {
                                append(word)
                            }
                        }
                        isYamlOrConfigKey || isCssProp -> {
                            withStyle(SpanStyle(color = palette.tagOrType, fontWeight = FontWeight.Medium)) {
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

fun highlightAssemblyLine(line: String, palette: SyntaxPalette): AnnotatedString = buildAnnotatedString {
    val n = line.length
    var i = 0
    while (i < n) {
        val ch = line[i]
        when {
            ch == ';' || (ch == '/' && i + 1 < n && line[i + 1] == '/') -> {
                withStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic)) {
                    append(line.substring(i))
                }
                i = n
            }
            ch == '"' || ch == '\'' -> {
                val q = ch
                var j = i + 1
                while (j < n) {
                    if (line[j] == '\\' && j + 1 < n) j += 2
                    else if (line[j] == q) { j++; break }
                    else j++
                }
                withStyle(SpanStyle(color = palette.stringLiteral)) { append(line.substring(i, j)) }
                i = j
            }
            ch == '.' -> {
                var j = i + 1
                while (j < n && (line[j].isLetterOrDigit() || line[j] == '_')) j++
                withStyle(SpanStyle(color = palette.keyword, fontWeight = FontWeight.Bold)) {
                    append(line.substring(i, j))
                }
                i = j
            }
            ch == '#' || ch.isDigit() -> {
                var j = i + 1
                while (j < n && (line[j].isLetterOrDigit() || line[j] == '_' || line[j] == '-')) j++
                withStyle(SpanStyle(color = palette.number)) { append(line.substring(i, j)) }
                i = j
            }
            ch.isLetter() || ch == '_' -> {
                var j = i + 1
                while (j < n && (line[j].isLetterOrDigit() || line[j] == '_')) j++
                val word = line.substring(i, j)
                val lower = word.lowercase(Locale.ROOT)
                val isLabel = j < n && line[j] == ':'
                when {
                    isLabel -> {
                        withStyle(SpanStyle(color = palette.tagOrType, fontWeight = FontWeight.Bold)) { append(word) }
                    }
                    lower in ASM_OPCODES -> {
                        withStyle(SpanStyle(color = palette.keyword, fontWeight = FontWeight.SemiBold)) { append(word) }
                    }
                    ASM_REGISTERS.matches(word) -> {
                        withStyle(SpanStyle(color = palette.number, fontWeight = FontWeight.Medium)) { append(word) }
                    }
                    else -> {
                        withStyle(SpanStyle(color = palette.normal)) { append(word) }
                    }
                }
                i = j
            }
            ch in "[],:+-*()" -> {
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
