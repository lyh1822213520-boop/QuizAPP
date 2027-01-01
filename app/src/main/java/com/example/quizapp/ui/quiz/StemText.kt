package com.example.quizapp.ui.quiz

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp

/**
 * 题干里的一段内容。
 *
 * 题库 JSON 的 stem 是「轻量排版文本」（由 tools/extract_bank.py 生成）：
 *   - 普通段落 / 列表项：每个自然行用 \n 分隔，空行分段；
 *   - 代码块：放在成对的 ``` 围栏之间，保留换行与 4 空格缩进；
 *   - 图形占位：单独一行的 {{figure}}，表示题目配图应插在这里；
 *   - 行内代码：用 `prev | data | next` 这类反引号包起来。
 */
sealed interface StemBlock {
    /** 普通文字块：可能是多行（列表每一项一行），保留 \n 由 Text 渲染 */
    data class Paragraph(val text: String) : StemBlock

    /** 代码块：等宽字体 + 保留缩进，不自动换行 */
    data class Code(val code: String) : StemBlock

    /** 题目图形占位 */
    data object Figure : StemBlock
}

const val STEM_FENCE = "```"
const val STEM_FIGURE_TOKEN = "{{figure}}"

/** 把轻量排版文本解析为按顺序渲染的块。 */
fun parseStem(stem: String): List<StemBlock> {
    val blocks = ArrayList<StemBlock>()
    val paragraph = StringBuilder()
    val code = StringBuilder()
    var inCode = false
    var pendingParagraph = false

    fun flushParagraph() {
        if (pendingParagraph) {
            blocks += StemBlock.Paragraph(paragraph.toString())
            paragraph.clear()
            pendingParagraph = false
        }
    }

    stem.lines().forEach { rawLine ->
        val trimmed = rawLine.trim()
        when {
            trimmed == STEM_FENCE -> {
                if (inCode) {
                    blocks += StemBlock.Code(code.toString().trimEnd('\n'))
                    code.clear()
                    inCode = false
                } else {
                    flushParagraph()
                    inCode = true
                }
            }

            inCode -> code.append(rawLine.trimEnd()).append('\n')

            trimmed == STEM_FIGURE_TOKEN -> {
                flushParagraph()
                blocks += StemBlock.Figure
            }

            trimmed.isEmpty() -> flushParagraph()

            else -> {
                if (pendingParagraph) paragraph.append('\n')
                paragraph.append(trimmed)
                pendingParagraph = true
            }
        }
    }
    // 容错：围栏漏配时也把已收集的代码显示出来，不吞内容
    if (inCode && code.isNotEmpty()) {
        blocks += StemBlock.Code(code.toString().trimEnd('\n'))
    }
    flushParagraph()
    return blocks
}

/**
 * 把段落里的 `行内代码` 渲染成等宽字体 + 浅底色的 [AnnotatedString]。
 * 未闭合的反引号按普通文字处理。
 */
fun inlineCodeAnnotated(text: String, codeBackground: Color, codeColor: Color): AnnotatedString {
    return buildAnnotatedString {
        var i = 0
        while (i < text.length) {
            val start = text.indexOf('`', i)
            if (start < 0) {
                append(text.substring(i))
                break
            }
            if (start > i) append(text.substring(i, start))
            val end = text.indexOf('`', start + 1)
            if (end < 0) {
                append(text.substring(start))
                break
            }
            val code = text.substring(start + 1, end)
            if (code.isNotEmpty()) {
                pushStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 15.sp,
                        background = codeBackground,
                        color = codeColor,
                    )
                )
                append(code)
                pop()
            }
            i = end + 1
        }
    }
}

/** 列表页摘要：去掉围栏、占位符、行内代码标记，压成一行纯文本。 */
fun stemPreview(stem: String): String {
    val sb = StringBuilder(stem.length)
    for (line in stem.lines()) {
        val trimmed = line.trim()
        if (trimmed == STEM_FENCE || trimmed == STEM_FIGURE_TOKEN) continue
        if (sb.isNotEmpty()) sb.append(' ')
        sb.append(trimmed.replace("`", ""))
    }
    return sb.toString().replace(Regex("\\s+"), " ").trim()
}
