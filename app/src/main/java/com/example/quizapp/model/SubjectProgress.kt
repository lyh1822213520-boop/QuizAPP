package com.example.quizapp.model

/**
 * 某个科目的练习进度。
 * @param total 该科目题库总量
 * @param answered 已练过的题目数（去重按题）
 * @param correct 最近一次作答正确的题目数
 */
data class SubjectProgress(
    val subject: String,
    val total: Int,
    val answered: Int,
    val correct: Int,
) {
    /** 0f ~ 1f 的练习覆盖率 */
    val progress: Float get() = if (total == 0) 0f else answered.toFloat() / total

    /** 正确率百分比；还没做过题时为 null */
    val accuracy: Int? get() = if (answered == 0) null else correct * 100 / answered

    val wrong: Int get() = answered - correct
}
