package com.example.quizapp

import androidx.compose.ui.graphics.Color
import com.example.quizapp.ui.ai.MarkdownBlock
import com.example.quizapp.ui.ai.markdownAnnotated
import com.example.quizapp.ui.ai.parseMarkdown
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiMarkdownTest {

    @Test
    fun parseMarkdown_splitsTextAndFencedCodeWithLanguage() {
        val md = "先看结论：\n\n**答案 B**。\n\n```kotlin\nfor (i in 0 until n) {\n    sum += i\n}\n```\n\n所以选 B。"
        val blocks = parseMarkdown(md)
        assertEquals(3, blocks.size)
        assertEquals(MarkdownBlock.Text("先看结论：\n\n**答案 B**。"), blocks[0])
        assertEquals(
            MarkdownBlock.Code("for (i in 0 until n) {\n    sum += i\n}", "kotlin"),
            blocks[1],
        )
        assertEquals(MarkdownBlock.Text("所以选 B。"), blocks[2])
    }

    @Test
    fun parseMarkdown_unclosedFenceStillShowsCode() {
        // 流式输出时代码块还没闭合
        val blocks = parseMarkdown("看这段代码：\n```c\nint x = 0;\n    x++;")
        assertEquals(2, blocks.size)
        assertEquals(MarkdownBlock.Text("看这段代码："), blocks[0])
        assertEquals(MarkdownBlock.Code("int x = 0;\n    x++;", "c"), blocks[1])
    }

    @Test
    fun parseMarkdown_plainTextWithoutCodeIsSingleBlock() {
        assertEquals(listOf(MarkdownBlock.Text("第一行\n第二行")), parseMarkdown("第一行\n第二行"))
        assertTrue(parseMarkdown("   \n\n  ").isEmpty())
    }

    @Test
    fun markdownAnnotated_stripsBoldMarkersAndKeepsContent() {
        val annotated = markdownAnnotated("先看**循环次数**：总共 n 次。", Color.LightGray, Color.Black)
        assertEquals("先看循环次数：总共 n 次。", annotated.text)
        val bold = annotated.spanStyles.single()
        assertEquals("循环次数", annotated.text.substring(bold.start, bold.end))
    }

    @Test
    fun markdownAnnotated_rendersInlineCodeAndBulletsAndHeadings() {
        val md = "### 关键点\n- 时间复杂度 `O(n log n)`\n* 空间复杂度 `O(1)`"
        val annotated = markdownAnnotated(md, Color.LightGray, Color.Black)
        assertEquals("关键点\n• 时间复杂度 O(n log n)\n• 空间复杂度 O(1)", annotated.text)
        // 代码片段 + 标题加粗共 3 个 span
        val codeSpans = annotated.spanStyles.filter { it.item.background != Color.Unspecified }
        assertEquals(listOf("O(n log n)", "O(1)"), codeSpans.map { annotated.text.substring(it.start, it.end) })
        val title = annotated.spanStyles.first()
        assertEquals("关键点", annotated.text.substring(title.start, title.end))
    }

    @Test
    fun markdownAnnotated_unclosedMarkersStayLiteral() {
        val annotated = markdownAnnotated("只有一个 ** 星号和 ` 反引号", Color.LightGray, Color.Black)
        assertEquals("只有一个 ** 星号和 ` 反引号", annotated.text)
        assertTrue(annotated.spanStyles.isEmpty())
    }
}
