package com.example.quizapp

import com.example.quizapp.ai.AiPromptBuilder
import com.example.quizapp.model.Question
import com.example.quizapp.model.Subjects
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiPromptBuilderTest {

    private val question = Question(
        id = 202501L,
        year = 2025,
        number = 1,
        subject = Subjects.DATA_STRUCTURE,
        stem = "如下表所示。\n\n{{figure}}\n\n下列程序段的时间复杂度是______。\n\n```\nint count = 0;\n```",
        options = listOf("O(log n)", "O(n)", "O(n log n)", "O(n^2)"),
        answerIndex = 1,
        hasFigure = true,
        explanation = "循环执行 n 次。",
    )

    @Test
    fun systemPrompt_containsQuestionOptionsAnswerAndHintRules() {
        val prompt = AiPromptBuilder.systemPrompt(
            question = question,
            selectedOption = null,
            judged = false,
            correct = false,
        )
        assertTrue(prompt.contains("【题目】2025 年 · 第 1 题（数据结构 · 单项选择题）"))
        assertTrue(prompt.contains("如下表所示。"))
        assertTrue(prompt.contains("int count = 0;"))
        assertTrue(prompt.contains("A. O(log n)"))
        assertTrue(prompt.contains("D. O(n^2)"))
        assertTrue(prompt.contains("【正确答案】B"))
        assertTrue(prompt.contains("【学生作答】未作答"))
        assertTrue(prompt.contains("【官方解析】循环执行 n 次。"))
        // 含图题带上「无法附图」的提醒；题干里的图形占位符不会发给模型（题干围栏由 displayStem 去掉，见下方用例）
        assertTrue(prompt.contains("【配图】"))
        assertFalse(prompt.contains("{{figure}}"))
        assertFalse(prompt.contains("int count = 0;\n```"))
        // 未作答时要求先提示，不直接公布答案
        assertTrue(prompt.contains("不要直接公布正确选项"))
        // 提示模型不要在回答里用 LaTeX 的美元符号
        assertTrue(prompt.contains("LaTeX"))
    }

    @Test
    fun systemPrompt_omitsFigureNoteAndUsesFallbackExplanation() {
        val noFigure = question.copy(hasFigure = false, explanation = "")
        val prompt = AiPromptBuilder.systemPrompt(noFigure, selectedOption = 1, judged = true, correct = true)
        assertFalse(prompt.contains("【配图】"))
        assertTrue(prompt.contains("【官方解析】（题库暂未收录）"))
        assertTrue(prompt.contains("【学生作答】选了 B，回答正确"))
    }

    @Test
    fun describeAnswer_coversAllStates() {
        assertEquals("未作答", AiPromptBuilder.describeAnswer(null, judged = false, correct = false))
        assertEquals("已选 C，还没有点「确定」判题", AiPromptBuilder.describeAnswer(2, judged = false, correct = false))
        assertEquals("选了 B，回答正确", AiPromptBuilder.describeAnswer(1, judged = true, correct = true))
        assertEquals("选了 C，回答错误", AiPromptBuilder.describeAnswer(2, judged = true, correct = false))
    }

    @Test
    fun quickPrompts_changeWithAnswerState() {
        val before = AiPromptBuilder.quickPrompts(selectedOption = 2, judged = false, correct = false)
        assertTrue(before.any { it.contains("提示") })

        val wrong = AiPromptBuilder.quickPrompts(selectedOption = 0, judged = true, correct = false)
        assertEquals("我选的 A 为什么不对？", wrong.first())
        assertEquals(3, wrong.size)

        val right = AiPromptBuilder.quickPrompts(selectedOption = 1, judged = true, correct = true)
        assertEquals(3, right.size)
        assertTrue(right.first().contains("答对"))
    }

    @Test
    fun displayStem_removesPlaceholdersAndFencesButKeepsIndent() {
        val text = AiPromptBuilder.displayStem(
            "第一段\n\n{{figure}}\n\n```\nfor(i=0; i<n; i++)\n    sum += i;\n```\n\n尾段"
        )
        assertEquals("第一段\n\nfor(i=0; i<n; i++)\n    sum += i;\n\n尾段", text)
        assertFalse(text.contains("{{figure}}"))
        assertFalse(text.contains("```"))
    }
}
