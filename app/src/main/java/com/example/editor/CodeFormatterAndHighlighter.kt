package com.example.editor

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import com.example.ui.theme.EditorSyntaxColors

object CodeFormatter {

    fun format(code: String, extension: String): String {
        return when (extension.lowercase()) {
            "html", "htm", "xml" -> formatMarkup(code)
            "css", "js", "json", "php" -> formatBraced(code)
            else -> code
        }
    }

    private fun formatMarkup(input: String): String {
        val lines = input.replace(">\n", ">\n").lines()
        val sb = StringBuilder()
        var indent = 0
        val voidTags = setOf("meta", "link", "br", "hr", "img", "input", "!doctype")
        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            val isClosing = line.startsWith("</")
            if (isClosing && indent > 0) indent--
            sb.append("    ".repeat(indent)).append(line).append("\n")
            val lower = line.lowercase()
            val opensTag = line.startsWith("<") &&
                !line.startsWith("</") &&
                !line.startsWith("<!") &&
                !line.endsWith("/>") &&
                !line.contains("</") &&
                voidTags.none { lower.startsWith("<$it") }
            if (opensTag) indent++
        }
        return sb.toString().trimEnd() + "\n"
    }

    private fun formatBraced(input: String): String {
        val sb = StringBuilder()
        var indent = 0
        for (raw in input.lines()) {
            val line = raw.trim()
            if (line.isEmpty()) {
                sb.append("\n")
                continue
            }
            if (line.startsWith("}") || line.startsWith("]")) {
                if (indent > 0) indent--
            }
            sb.append("    ".repeat(indent)).append(line).append("\n")
            if ((line.endsWith("{") || line.endsWith("[")) && !line.startsWith("//")) {
                indent++
            }
        }
        return sb.toString().trimEnd() + "\n"
    }
}

object SyntaxHighlighter {

    private val keywords = setOf(
        "function", "const", "let", "var", "return", "if", "else", "elseif", "for", "foreach",
        "while", "switch", "case", "break", "continue", "class", "new", "public", "private",
        "echo", "print", "require", "include", "require_once", "include_once", "true", "false",
        "null", "async", "await", "import", "export", "from", "try", "catch", "as", "doctype"
    )

    fun highlight(
        text: String,
        extension: String,
        isDark: Boolean,
        searchQuery: String = "",
        highlightBg: Color = Color(0x66F59E0B)
    ): AnnotatedString {
        val tagColor = if (isDark) EditorSyntaxColors.DarkTag else EditorSyntaxColors.LightTag
        val attrColor = if (isDark) EditorSyntaxColors.DarkAttr else EditorSyntaxColors.LightAttr
        val strColor = if (isDark) EditorSyntaxColors.DarkString else EditorSyntaxColors.LightString
        val kwColor = if (isDark) EditorSyntaxColors.DarkKeyword else EditorSyntaxColors.LightKeyword
        val cmtColor = if (isDark) EditorSyntaxColors.DarkComment else EditorSyntaxColors.LightComment
        val numColor = if (isDark) EditorSyntaxColors.DarkNumber else EditorSyntaxColors.LightNumber
        val varColor = if (isDark) EditorSyntaxColors.DarkVariable else EditorSyntaxColors.LightVariable
        val plainColor = if (isDark) EditorSyntaxColors.DarkPlain else EditorSyntaxColors.LightPlain

        return buildAnnotatedString {
            append(text)
            addStyle(SpanStyle(color = plainColor), 0, text.length)

            val ext = extension.lowercase()
            if (ext in setOf("html", "htm", "xml", "php")) {
                Regex("</?[a-zA-Z!][a-zA-Z0-9:-]*|\\?>|<\\?php|<\\?=|>|/?>").findAll(text).forEach { m ->
                    val color = if (m.value.startsWith("<?") || m.value == "?>") kwColor else tagColor
                    addStyle(SpanStyle(color = color, fontWeight = FontWeight.Medium), m.range.first, m.range.last + 1)
                }
                Regex("\\s([a-zA-Z-]+)=").findAll(text).forEach { m ->
                    val g = m.groups[1] ?: return@forEach
                    addStyle(SpanStyle(color = attrColor), g.range.first, g.range.last + 1)
                }
            }

            // Keywords
            Regex("\\b[A-Za-z_][A-Za-z0-9_]*\\b").findAll(text).forEach { m ->
                if (m.value.lowercase() in keywords) {
                    addStyle(SpanStyle(color = kwColor, fontWeight = FontWeight.Medium), m.range.first, m.range.last + 1)
                }
            }

            // PHP Variables
            Regex("\\$[A-Za-z_][A-Za-z0-9_]*").findAll(text).forEach { m ->
                addStyle(SpanStyle(color = varColor), m.range.first, m.range.last + 1)
            }

            // Numbers
            Regex("\\b\\d+(\\.\\d+)?\\b").findAll(text).forEach { m ->
                addStyle(SpanStyle(color = numColor), m.range.first, m.range.last + 1)
            }

            // Strings
            Regex("\"([^\"\\\\]|\\\\.)*\"|'([^'\\\\]|\\\\.)*'").findAll(text).forEach { m ->
                addStyle(SpanStyle(color = strColor), m.range.first, m.range.last + 1)
            }

            // Comments
            Regex("//[^\\n]*|/\\*[\\s\\S]*?\\*/|<!--([\\s\\S]*?)-->").findAll(text).forEach { m ->
                addStyle(SpanStyle(color = cmtColor), m.range.first, m.range.last + 1)
            }

            // Active Find & Replace query highlight
            if (searchQuery.isNotEmpty()) {
                var idx = text.indexOf(searchQuery, ignoreCase = true)
                while (idx >= 0) {
                    addStyle(SpanStyle(background = highlightBg), idx, idx + searchQuery.length)
                    idx = text.indexOf(searchQuery, idx + searchQuery.length, ignoreCase = true)
                }
            }
        }
    }
}
