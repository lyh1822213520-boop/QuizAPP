package com.example.quizapp.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 题库表：由 assets/questions.json 首次启动时导入。
 * id 规则：year * 100 + number，例如 2025 年第 12 题 → 202512。
 */
@Entity(tableName = "questions")
data class QuestionEntity(
    @PrimaryKey val id: Long,
    val year: Int,
    val number: Int,
    val subject: String,
    val stem: String,
    val optionA: String,
    val optionB: String,
    val optionC: String,
    val optionD: String,
    val answer: Int,
    val hasFigure: Boolean,
    val explanation: String,
)
