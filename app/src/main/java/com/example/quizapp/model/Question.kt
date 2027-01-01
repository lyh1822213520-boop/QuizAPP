package com.example.quizapp.model

/**
 * 一道单选题（领域模型，界面层直接使用）。
 *
 * 题目内容来自 assets/questions.json 预热进 Room 的 408 真题；
 * 答题记录（是否答错、是否收藏）保存在 Room 的进度表与收藏表里。
 */
data class Question(
    val id: Long,
    val year: Int,
    val number: Int,
    val subject: String,
    val stem: String,
    val options: List<String>,
    val answerIndex: Int,
    val hasFigure: Boolean = false,
    val explanation: String = "",
    /** 题目图形在 assets 下的路径（如 figures/2025_38.webp）；无图题为 null */
    val figure: String? = null,
) {
    /** 正确选项的字母（A/B/C/D） */
    val answerLetter: String get() = letterOf(answerIndex)

    /** 例：2025 年 · 第 12 题 */
    val label: String get() = "$year 年 · 第 $number 题"

    companion object {
        fun letterOf(index: Int): String = ('A' + index).toString()
    }
}
