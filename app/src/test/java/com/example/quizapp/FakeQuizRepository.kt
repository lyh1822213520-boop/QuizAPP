package com.example.quizapp

import com.example.quizapp.data.QuizRepository
import com.example.quizapp.model.Question
import com.example.quizapp.model.SubjectProgress
import com.example.quizapp.model.Subjects
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * 内存版仓库：行为与 DefaultQuizRepository + Room 保持一致，
 * 让 AppViewModel 的单元测试不依赖 Android/Room。
 */
class FakeQuizRepository : QuizRepository {

    val questions = mutableListOf<Question>()
    private val lastAnswers = mutableMapOf<Long, Int>()
    private val favorites = MutableStateFlow<Set<Long>>(emptySet())
    private val progressFlow = MutableStateFlow<List<SubjectProgress>>(emptyList())
    private val wrongFlow = MutableStateFlow<List<Question>>(emptyList())

    /** 各练习入口的续做位置，对应 Room 的 session_positions 表 */
    val positions = mutableMapOf<String, Long>()

    /** 记录 recordAnswer 的调用，用来断言「没点确定前不写库」 */
    val recordedAnswers = mutableListOf<Pair<Long, Int>>()

    var seedCalls = 0
        private set
    var seedError: Exception? = null

    override suspend fun ensureSeeded() {
        seedCalls++
        seedError?.let { throw it }
        refresh()
    }

    fun seed(vararg items: Question) {
        questions.clear()
        questions.addAll(items)
        lastAnswers.clear()
        recordedAnswers.clear()
        positions.clear()
        refresh()
    }

    override suspend fun questionsOfSubject(subject: String): List<Question> =
        questions.filter { it.subject == subject }

    override suspend fun wrongQuestionsOnce(): List<Question> =
        questions.filter { lastAnswers[it.id] != null && lastAnswers[it.id] != it.answerIndex }

    override suspend fun favoriteQuestionsOnce(): List<Question> =
        questions.filter { it.id in favorites.value }

    override suspend fun recordAnswer(question: Question, chosenIndex: Int) {
        lastAnswers[question.id] = chosenIndex
        recordedAnswers += question.id to chosenIndex
        refresh()
    }

    override suspend fun lastChoices(): Map<Long, Int> = lastAnswers.toMap()

    override suspend fun toggleFavorite(questionId: Long) {
        favorites.value = if (questionId in favorites.value) {
            favorites.value - questionId
        } else {
            favorites.value + questionId
        }
    }

    override suspend fun lastPosition(sessionKey: String): Long? = positions[sessionKey]

    override suspend fun savePosition(sessionKey: String, questionId: Long) {
        positions[sessionKey] = questionId
    }

    override suspend fun clearPosition(sessionKey: String) {
        positions.remove(sessionKey)
    }

    override suspend fun resetProgress() {
        lastAnswers.clear()
        recordedAnswers.clear()
        positions.clear()
        refresh()
    }

    override fun observeSubjectProgress(): Flow<List<SubjectProgress>> = progressFlow

    override fun observeWrongQuestions(): Flow<List<Question>> = wrongFlow

    override fun observeFavoriteQuestions(): Flow<List<Question>> =
        favorites.map { ids -> questions.filter { it.id in ids } }

    override fun observeFavoriteIds(): Flow<Set<Long>> = favorites

    private fun refresh() {
        progressFlow.value = Subjects.ALL.map { subject ->
            val items = questions.filter { it.subject == subject }
            val answered = items.count { it.id in lastAnswers }
            val correct = items.count { lastAnswers[it.id] == it.answerIndex }
            SubjectProgress(subject, total = items.size, answered = answered, correct = correct)
        }
        wrongFlow.value = questions.filter {
            lastAnswers[it.id] != null && lastAnswers[it.id] != it.answerIndex
        }
    }
}
