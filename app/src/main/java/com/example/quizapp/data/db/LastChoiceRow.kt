package com.example.quizapp.data.db

/** 恢复题目红绿标记用的投影：某道题最近一次所选选项下标 */
data class LastChoiceRow(
    val questionId: Long,
    val lastChosen: Int,
)
