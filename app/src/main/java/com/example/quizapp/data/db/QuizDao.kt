package com.example.quizapp.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface QuizDao {

    // ---------- 题库 ----------

    @Query("SELECT COUNT(*) FROM questions")
    suspend fun countQuestions(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertQuestions(items: List<QuestionEntity>)

    @Query("DELETE FROM questions")
    suspend fun clearQuestions()

    /** 导入题库：先清空再整批写入，放在同一事务里避免半成品状态 */
    @Transaction
    suspend fun replaceQuestions(items: List<QuestionEntity>) {
        clearQuestions()
        insertQuestions(items)
    }

    @Query("SELECT * FROM questions WHERE subject = :subject ORDER BY year, number")
    suspend fun questionsBySubject(subject: String): List<QuestionEntity>

    // ---------- 分类进度 ----------

    @Query(
        """
        SELECT q.subject AS subject,
               COUNT(*) AS total,
               COALESCE(SUM(CASE WHEN p.questionId IS NOT NULL THEN 1 ELSE 0 END), 0) AS answered,
               COALESCE(SUM(CASE WHEN p.lastCorrect = 1 THEN 1 ELSE 0 END), 0) AS correct
        FROM questions q
        LEFT JOIN question_progress p ON p.questionId = q.id
        GROUP BY q.subject
        """
    )
    fun observeSubjectStats(): Flow<List<SubjectStatRow>>

    // ---------- 作答记录 ----------

    @Query("SELECT * FROM question_progress WHERE questionId = :questionId")
    suspend fun progressOf(questionId: Long): QuestionProgressEntity?

    /** 所有已作答题目的最近一次所选（用于重新进入练习时恢复题目上的红绿标记） */
    @Query("SELECT questionId, lastChosen FROM question_progress")
    suspend fun lastChoices(): List<LastChoiceRow>

    @Upsert
    suspend fun upsertProgress(progress: QuestionProgressEntity)

    // ---------- 错题本 ----------

    @Query(
        """
        SELECT q.* FROM questions q
        INNER JOIN question_progress p ON p.questionId = q.id
        WHERE p.lastCorrect = 0
        ORDER BY p.updatedAt DESC
        """
    )
    fun observeWrongQuestions(): Flow<List<QuestionEntity>>

    @Query(
        """
        SELECT q.* FROM questions q
        INNER JOIN question_progress p ON p.questionId = q.id
        WHERE p.lastCorrect = 0
        ORDER BY q.year, q.number
        """
    )
    suspend fun wrongQuestionsOnce(): List<QuestionEntity>

    // ---------- 收藏 ----------

    @Query(
        """
        SELECT q.* FROM questions q
        INNER JOIN favorites f ON f.questionId = q.id
        ORDER BY f.createdAt DESC
        """
    )
    fun observeFavoriteQuestions(): Flow<List<QuestionEntity>>

    @Query(
        """
        SELECT q.* FROM questions q
        INNER JOIN favorites f ON f.questionId = q.id
        ORDER BY q.year, q.number
        """
    )
    suspend fun favoriteQuestionsOnce(): List<QuestionEntity>

    @Query("SELECT questionId FROM favorites")
    fun observeFavoriteIds(): Flow<List<Long>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFavorite(favorite: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE questionId = :questionId")
    suspend fun deleteFavorite(questionId: Long)

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE questionId = :questionId)")
    suspend fun isFavorite(questionId: Long): Boolean

    // ---------- 续做位置 ----------

    @Query("SELECT questionId FROM session_positions WHERE sessionKey = :key")
    suspend fun lastPosition(key: String): Long?

    @Upsert
    suspend fun upsertPosition(position: SessionPositionEntity)

    @Query("DELETE FROM session_positions WHERE sessionKey = :key")
    suspend fun clearPosition(key: String)

    // ---------- 重置学习进度 ----------

    @Query("DELETE FROM question_progress")
    suspend fun clearProgress()

    @Query("DELETE FROM session_positions")
    suspend fun clearPositions()

    /** 清空答题记录（错题本随之清空）和续做位置；收藏不在此列 */
    @Transaction
    suspend fun resetProgress() {
        clearProgress()
        clearPositions()
    }
}
