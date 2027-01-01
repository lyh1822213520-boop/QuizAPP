package com.example.quizapp.ui.ai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** AI 回复里的一段内容：普通文字（可能多行）或代码块 */
sealed interface MarkdownBlock {
    data class Text(val text: String) : MarkdownBlock
    data class Code(val code: String, val language: String? = null) : MarkdownBlock
}

/**
 * 把模型输出的轻量 Markdown 拆成文字块与代码块。
 * 支持 ``` 围栏（可带语言名，如 ```kotlin）；流式输出中围栏还没闭合时，已收到的代码照常显示。
 */
fun parseMarkdown(markdown: String): List<MarkdownBlock> {
    val blocks = ArrayList<MarkdownBlock>()
    val text = StringBuilder()
    val code = StringBuilder()
    var inCode = false
    var language: String? = null

    fun flushText() {
        val content = text.toString().trim('\n')
        if (content.isNotBlank()) blocks += MarkdownBlock.Text(content)
        text.clear()
    }

    for (rawLine in markdown.lines()) {
        val trimmed = rawLine.trim()
        if (trimmed.startsWith("```")) {
            if (inCode) {
                blocks += MarkdownBlock.Code(code.toString().trimEnd('\n'), language)
                code.clear()
                language = null
                inCode = false
            } else {
                flushText()
                inCode = true
                language = trimmed.removePrefix("```").trim().ifEmpty { null }
            }
            continue
        }
        if (inCode) {
            code.append(rawLine.trimEnd()).append('\n')
        } else {
            text.append(rawLine.trimEnd()).append('\n')
        }
    }
    if (inCode && code.isNotEmpty()) {
        blocks += MarkdownBlock.Code(code.toString().trimEnd('\n'), language)
    }
    flushText()
    return blocks
}

/**
 * 渲染文字块里的轻量 Markdown：
 * - `**加粗**` → 粗体（去掉星号）
 * - `` `行内代码` `` → 等宽字体 + 浅底色
 * - 行首 `# / ## / ###` 标题 → 去掉井号整行加粗
 * - 行首 `- ` / `* ` 列表 → 换成 `• `
 * - 其它原样输出（不处理表格、链接、图片，模型通常不会在题目讲解里用）
 */
fun markdownAnnotated(text: String, codeBackground: Color, codeColor: Color): AnnotatedString =
    buildAnnotatedString {
        text.lines().forEachIndexed { lineIndex, rawLine ->
            if (lineIndex > 0) append('\n')
            var line = rawLine.trim()
            val hashes = line.takeWhile { it == '#' }
            if (hashes.isNotEmpty() && line.getOrNull(hashes.length) == ' ') {
                line = line.substring(hashes.length + 1).trim()
                appendInline(line, codeBackground, codeColor, forceBold = true)
            } else {
                if (line.startsWith("- ") || line.startsWith("* ")) {
                    line = "• " + line.substring(2)
                }
                appendInline(line, codeBackground, codeColor, forceBold = false)
            }
        }
    }

private fun AnnotatedString.Builder.appendInline(
    line: String,
    codeBackground: Color,
    codeColor: Color,
    forceBold: Boolean,
) {
    val pending = StringBuilder()
    fun flushPlain() {
        if (pending.isEmpty()) return
        val chunk = pending.toString()
        pending.clear()
        if (forceBold) {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(chunk) }
        } else {
            append(chunk)
        }
    }

    var i = 0
    while (i < line.length) {
        if (line.startsWith("**", i)) {
            val end = line.indexOf("**", i + 2)
            if (end > i + 2) {
                flushPlain()
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(line.substring(i + 2, end)) }
                i = end + 2
                continue
            }
        }
        if (line[i] == '`') {
            val end = line.indexOf('`', i + 1)
            if (end > i + 1) {
                flushPlain()
                withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        background = codeBackground,
                        color = codeColor,
                    )
                ) { append(line.substring(i + 1, end)) }
                i = end + 1
                continue
            }
        }
        pending.append(line[i])
        i++
    }
    flushPlain()
}

/** 渲染 AI 回复：文字块 + 代码块（等宽、保留缩进、超长横向滚动） */
@Composable
fun AiMarkdown(
    text: String,
    modifier: Modifier = Modifier,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    val scheme = MaterialTheme.colorScheme
    val blocks = remember(text) { parseMarkdown(text) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Text -> Text(
                    text = markdownAnnotated(block.text, scheme.surfaceVariant, scheme.onSurface),
                    style = MaterialTheme.typography.bodyMedium,
                    lineHeight = 22.sp,
                    color = textColor,
                )

                is MarkdownBlock.Code -> Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = scheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f)),
                ) {
                    Text(
                        text = block.code,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = scheme.onSurface,
                        softWrap = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}
