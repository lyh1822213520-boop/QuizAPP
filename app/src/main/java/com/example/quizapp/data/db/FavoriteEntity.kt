package com.example.quizapp.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/** 收藏表：用户手动收藏的题目 */
@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val questionId: Long,
    val createdAt: Long,
)
