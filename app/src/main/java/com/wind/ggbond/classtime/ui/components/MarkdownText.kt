package com.wind.ggbond.classtime.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp

/**
 * 轻量 Markdown 渲染（无额外依赖，保持弹窗原生文字风格）。
 * 支持：# / ## / ### 标题、**加粗**、[文字](链接) 可点击超链接、- 列表行。
 */
@Composable
fun MarkdownText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface
) {
    val linkColor = MaterialTheme.colorScheme.primary
    val annotated = remember(text, linkColor) { buildMarkdownAnnotatedString(text, linkColor) }
    Text(
        text = annotated,
        modifier = modifier,
        style = MaterialTheme.typography.bodyMedium,
        color = color
    )
}

internal fun buildMarkdownAnnotatedString(text: String, linkColor: Color): AnnotatedString {
    return buildAnnotatedString {
        val lines = text.split("\n")
        lines.forEachIndexed { index, rawLine ->
            val headingMatch = Regex("^(#{1,3})\\s+(.*)$").find(rawLine)
            if (headingMatch != null) {
                val level = headingMatch.groupValues[1].length
                val size = when (level) {
                    1 -> 17.sp
                    2 -> 16.sp
                    else -> 15.sp
                }
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = size)) {
                    appendInlineMarkdown(headingMatch.groupValues[2], linkColor)
                }
            } else {
                val trimmed = rawLine.trimStart()
                if (trimmed.startsWith("- ") || trimmed.startsWith("* ")) {
                    val indent = rawLine.take(rawLine.length - trimmed.length)
                    append(indent)
                    append("• ")
                    appendInlineMarkdown(trimmed.substring(2), linkColor)
                } else {
                    appendInlineMarkdown(rawLine, linkColor)
                }
            }
            if (index < lines.lastIndex) append("\n")
        }
    }
}

private fun AnnotatedString.Builder.appendInlineMarkdown(text: String, linkColor: Color) {
    val tokenRegex = Regex("(\\*\\*[^*]+\\*\\*|\\[[^\\]]+\\]\\([^)\\s]+\\))")
    var lastEnd = 0
    for (match in tokenRegex.findAll(text)) {
        if (match.range.first > lastEnd) {
            append(text.substring(lastEnd, match.range.first))
        }
        val token = match.value
        when {
            token.startsWith("**") && token.endsWith("**") -> {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(token.substring(2, token.length - 2))
                }
            }
            token.startsWith("[") -> {
                val closeBracket = token.indexOf("](")
                val label = token.substring(1, closeBracket)
                val url = token.substring(closeBracket + 2, token.length - 1)
                val start = length
                withStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)) {
                    append(label)
                }
                addLink(LinkAnnotation.Url(url), start, length)
            }
        }
        lastEnd = match.range.last + 1
    }
    if (lastEnd < text.length) {
        append(text.substring(lastEnd))
    }
}
