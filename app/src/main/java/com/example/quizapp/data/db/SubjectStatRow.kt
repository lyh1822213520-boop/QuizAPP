package com.example.quizapp.data.db

/** 首页分类进度用的聚合投影 */
data class SubjectStatRow(
    val subject: String,
    val total: Int,
    val answered: Int,
    val correct: Int,
)
