package com.example.quizapp

import androidx.compose.ui.graphics.Color
import com.example.quizapp.ui.quiz.StemBlock
import com.example.quizapp.ui.quiz.inlineCodeAnnotated
import com.example.quizapp.ui.quiz.parseStem
import com.example.quizapp.ui.quiz.stemPreview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StemTextTest {

    @Test
    fun parseStem_splitsParagraphsByBlankLine() {
        val blocks = parseStem("第一段。\n\n第二段。")
        assertEquals(listOf(StemBlock.Paragraph("第一段。"), StemBlock.Paragraph("第二段。")), blocks)
    }

    @Test
    fun parseStem_keepsListItemsInOneParagraphWithLineBreaks() {
        val blocks = parseStem("下列说法正确的是______。\n\nI. 甲\nII. 乙\nIII. 丙")
        assertEquals(2, blocks.size)
        val list = blocks[1] as StemBlock.Paragraph
        assertEquals("I. 甲\nII. 乙\nIII. 丙", list.text)
    }

    @Test
    fun parseStem_extractsFencedCodeBlockKeepingIndent() {
        val stem = "下列程序段的时间复杂度是______。\n\n```\nfor(i=1; i<=n; i++)\n    sum += i;\n```"
        val blocks = parseStem(stem)
        assertEquals(2, blocks.size)
        assertEquals(StemBlock.Paragraph("下列程序段的时间复杂度是______。"), blocks[0])
        assertEquals(StemBlock.Code("for(i=1; i<=n; i++)\n    sum += i;"), blocks[1])
    }

    @Test
    fun parseStem_putsFigureBetweenParagraphs() {
        val blocks = parseStem("如下表所示。\n\n{{figure}}\n\n现将 f 插入。")
        assertEquals(
            listOf(
                StemBlock.Paragraph("如下表所示。"),
                StemBlock.Figure,
                StemBlock.Paragraph("现将 f 插入。"),
            ),
            blocks,
        )
    }

    @Test
    fun parseStem_unclosedFenceStillRendersCode() {
        val blocks = parseStem("题干\n\n```\nint x = 0;")
        assertEquals(listOf(StemBlock.Paragraph("题干"), StemBlock.Code("int x = 0;")), blocks)
    }

    @Test
    fun inlineCode_rendersBacktickSpanAsMonospace() {
        val annotated = inlineCodeAnnotated("结点结构为 `prev | data | next`，其中", Color.LightGray, Color.Black)
        assertEquals("结点结构为 prev | data | next，其中", annotated.text)
        val span = annotated.spanStyles.single()
        assertEquals("prev | data | next", annotated.text.substring(span.start, span.end))
    }

    @Test
    fun inlineCode_unclosedBacktickStaysPlainText() {
        val annotated = inlineCodeAnnotated("只有一个 ` 反引号", Color.LightGray, Color.Black)
        assertEquals("只有一个 ` 反引号", annotated.text)
        assertTrue(annotated.spanStyles.isEmpty())
    }

    @Test
    fun stemPreview_stripsMarkupIntoOneLine() {
        val stem = "如下表所示。\n\n{{figure}}\n\n```\nint x = 0;\n```\n\n结点结构为 `prev | data`。"
        assertEquals("如下表所示。 int x = 0; 结点结构为 prev | data。", stemPreview(stem))
    }
}
