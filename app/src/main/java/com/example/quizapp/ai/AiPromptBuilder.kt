package com.example.quizapp.ai

import com.example.quizapp.model.Question

/**
 * 构造发给 AI 的提示词：
 * - [systemPrompt]：把题干、选项、正确答案、学生作答、参考解析拼成老师视角的 system 消息
 * - [quickPrompts]：面板空会话时展示的快捷提问 chips
 */
object AiPromptBuilder {

    fun systemPrompt(
        question: Question,
        selectedOption: Int?,
        judged: Boolean,
        correct: Boolean,
    ): String = buildString {
        appendLine("你是一位耐心、严谨的计算机考研「408 统考」辅导老师，熟悉数据结构、计算机组成原理、操作系统和计算机网络。现在学生正在刷题，向你请教下面这道真题。请用简体中文回答。")
        appendLine()
        appendLine("【题目】${question.year} 年 · 第 ${question.number} 题（${question.subject} · 单项选择题）")
        appendLine("【题干】")
        appendLine(displayStem(question.stem))
        appendLine("【选项】")
        question.options.forEachIndexed { index, option ->
            appendLine("${Question.letterOf(index)}. $option")
        }
        appendLine("【正确答案】${question.answerLetter}")
        appendLine("【学生作答】${describeAnswer(selectedOption, judged, correct)}")
        val explanation = question.explanation.trim()
        appendLine("【参考解析】${explanation.ifEmpty { "（暂无）" }}")
        if (question.hasFigure) {
            appendLine("【配图】本题配有图表，但当前对话无法附带图片。若题目依赖图中信息，请提醒学生对照原图，并基于题干能确定的信息作答。")
        }
        appendLine()
        appendLine("回答要求：")
        appendLine("1. 先给结论再分步解释；涉及计算或推导时一步一步写清楚，不要跳步。")
        appendLine("2. 如果【学生作答】是「未作答」，先用简短提示引导思路，不要直接公布正确选项；学生明确要求完整讲解时再完整讲解。")
        appendLine("3. 学生答错时，先指出他所选选项错在哪里，再讲清正确选项为什么对。")
        appendLine("4. 只讲与本题相关的知识点，可以补充一个易错点或记忆口诀；不要大段重复题干原文。")
        appendLine("5. 公式和复杂度用普通文本或行内代码（例如 `O(n log n)`），不要使用 LaTeX 的 \$ 符号；代码放进 ``` 代码块并保持正确缩进。")
        appendLine("6. 【参考解析】由 AI 预先自动生成，可能存在不够严谨或笔误之处；请以你自己的推导为准，若发现解析有误可向学生指出。")
    }

    fun describeAnswer(selectedOption: Int?, judged: Boolean, correct: Boolean): String = when {
        selectedOption == null -> "未作答"
        !judged -> "已选 ${Question.letterOf(selectedOption)}，还没有点「确定」判题"
        correct -> "选了 ${Question.letterOf(selectedOption)}，回答正确"
        else -> "选了 ${Question.letterOf(selectedOption)}，回答错误"
    }

    /** 空会话时的快捷提问（随作答状态变化） */
    fun quickPrompts(selectedOption: Int?, judged: Boolean, correct: Boolean): List<String> = when {
        !judged -> listOf(
            "先别公布答案，给我一点提示",
            "完整讲解这道题",
            "这道题考的是哪个知识点？",
        )

        !correct -> listOf(
            "我选的 ${selectedOption?.let { Question.letterOf(it) } ?: "选项"} 为什么不对？",
            "完整讲解这道题",
            "帮我总结这道题的易错点",
        )

        else -> listOf(
            "我答对了，帮我总结关键考点",
            "这道题还有哪些易错点？",
            "把相关知识点串一串",
        )
    }

    /** 题干给 AI 看的纯文本：去掉图形占位符和代码围栏标记，保留换行与缩进，多余空行压成一个空行 */
    fun displayStem(stem: String): String = stem.lines()
        .filter { line ->
            val trimmed = line.trim()
            trimmed != "{{figure}}" && trimmed != "```"
        }
        .joinToString("\n")
        .replace(MULTI_BLANK_LINES, "\n\n")
        .trim()

    private val MULTI_BLANK_LINES = Regex("\n{3,}")
}
