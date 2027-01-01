package com.example.quizapp.ui.quiz

import com.example.quizapp.model.Question

/**
 * 一道题在本轮练习里的作答状态。
 * @param selectedOption 选中的选项下标；没选过为 null
 * @param judged 是否已点「确定」判定（判定后选项锁定，不能再改）
 * @param correct 判定结果是否答对
 */
data class QuestionAnswer(
    val selectedOption: Int? = null,
    val judged: Boolean = false,
    val correct: Boolean = false,
)

/**
 * 刷题页的完整界面状态。
 *
 * 状态全部是不可变数据，由 ViewModel 通过 [AppViewModel.session] 暴露，
 * 界面只负责渲染、不自己保存答题状态，旋转屏幕或配置变更后状态不丢。
 *
 * 每道题的作答状态按题下标存在 [answers] 里，因此可以自由左右滑动 / 抽屉跳题回看：
 * 已判过的题保持判定结果，不会重复计分。
 */
data class QuizUiState(
    val questions: List<Question>,
    val currentIndex: Int = 0,
    /** 每道题本轮的作答状态，key 为题在 [questions] 中的下标 */
    val answers: Map<Int, QuestionAnswer> = emptyMap(),
    /** 是否已进入结算页 */
    val finished: Boolean = false,
) {
    val total: Int get() = questions.size

    /** 当前题目；仅在未 finished 时调用 */
    val currentQuestion: Question get() = questions[currentIndex]

    /** 当前题的作答状态 */
    val currentAnswer: QuestionAnswer get() = answers[currentIndex] ?: QuestionAnswer()

    /** 当前题选中的选项；未选择时为 null */
    val selectedOption: Int? get() = currentAnswer.selectedOption

    /** 当前题是否已经点过「确定」判定 */
    val answered: Boolean get() = currentAnswer.judged

    val isLastQuestion: Boolean get() = currentIndex == total - 1

    /** 进度条比例：0f ~ 1f（表示在整套题中的位置） */
    val progress: Float get() = if (total == 0) 0f else (currentIndex + 1f) / total

    /** 已选好选项、还没点「确定」：此时「确定」按钮可点 */
    val canConfirm: Boolean get() = !answered && !finished && selectedOption != null

    /** 已判定的题数（含进入练习时从历史记录恢复的作答；按题去重，回看已判过的题不会重复计数） */
    val judgedCount: Int get() = answers.values.count { it.judged }

    /** 已答对的题数（含从历史记录恢复的作答） */
    val correctCount: Int get() = answers.values.count { it.judged && it.correct }

    fun answerAt(index: Int): QuestionAnswer = answers[index] ?: QuestionAnswer()
}
