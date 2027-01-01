package com.example.quizapp.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 每道题的作答记录（一题一行，累加统计）。
 *
 * - 错题本 = [lastCorrect] 为 false 的题目：某次做错就进入，之后重做答对自动移出
 * - 分类进度 = 按 subject 汇总 answeredCount / lastCorrect
 */
@Entity(tableName = "question_progress")
data class QuestionProgressEntity(
    @PrimaryKey val questionId: Long,
    val subject: String,
    /** 累计作答次数 */
    val answeredCount: Int,
    /** 累计答错次数 */
    val wrongCount: Int,
    /** 最近一次选的选项下标（0..3） */
    val lastChosen: Int,
    /** 最近一次是否答对 */
    val lastCorrect: Boolean,
    val updatedAt: Long,
)
