package com.example.quizapp.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * “继续上次进度”的位置记录。
 *
 * 每个练习入口一行：按科目练习用 `subject:科目名`，错题重做 / 收藏练习各用一个固定 key。
 * 行里存的是“上次停在哪道题的 id”，换题库或题目被移出错题本时按 id 找不到就从头开始。
 */
@Entity(tableName = "session_positions")
data class SessionPositionEntity(
    @PrimaryKey val sessionKey: String,
    val questionId: Long,
    val updatedAt: Long,
)
