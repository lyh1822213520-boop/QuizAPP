package com.example.quizapp.data

import android.content.SharedPreferences
import android.content.res.AssetManager
import com.example.quizapp.data.db.FavoriteEntity
import com.example.quizapp.data.db.QuestionEntity
import com.example.quizapp.data.db.QuestionProgressEntity
import com.example.quizapp.data.db.QuizDao
import com.example.quizapp.data.db.SessionPositionEntity
import com.example.quizapp.model.Question
import com.example.quizapp.model.SubjectProgress
import com.example.quizapp.model.Subjects
import org.json.JSONObject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** 数据访问入口，界面层只依赖这个接口（单元测试可替换为内存实现） */
interface QuizRepository {

    /** 首次启动时把 assets/questions.json 导入 Room */
    suspend fun ensureSeeded()

    suspend fun questionsOfSubject(subject: String): List<Question>
    suspend fun wrongQuestionsOnce(): List<Question>
    suspend fun favoriteQuestionsOnce(): List<Question>

    /** 记录一次作答：更新分类进度，答错自动进错题本、答对自动移出 */
    suspend fun recordAnswer(question: Question, chosenIndex: Int)

    /** 已作答题目的最近一次所选（题目 id → 选项下标）；没做过的题不在结果里 */
    suspend fun lastChoices(): Map<Long, Int>

    suspend fun toggleFavorite(questionId: Long)

    // ---------- 续做位置 ----------

    /** 某个练习入口上次停在哪道题；没有记录返回 null */
    suspend fun lastPosition(sessionKey: String): Long?

    suspend fun savePosition(sessionKey: String, questionId: Long)

    suspend fun clearPosition(sessionKey: String)

    /** 清空全部答题记录（含错题本）与续做位置，收藏保留 */
    suspend fun resetProgress()

    fun observeSubjectProgress(): Flow<List<SubjectProgress>>
    fun observeWrongQuestions(): Flow<List<Question>>
    fun observeFavoriteQuestions(): Flow<List<Question>>
    fun observeFavoriteIds(): Flow<Set<Long>>
}

class DefaultQuizRepository(
    private val dao: QuizDao,
    private val assets: AssetManager,
    private val prefs: SharedPreferences? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : QuizRepository {

    /** 题目 id → 图形资源路径（assets/figures/index.json，由 tools/extract_figures.py 生成） */
    @Volatile
    private var figureIndex: Map<Long, String> = emptyMap()
    private var figureIndexLoaded = false

    /**
     * 首次启动导入题库；题库 version 变化（题干重新排版、图形索引更新等）时
     * 重新导入 questions 表。答题记录 / 错题本 / 收藏 / 续做位置按题目 id 关联，不受影响。
     */
    override suspend fun ensureSeeded() = withContext(ioDispatcher) {
        loadFigureIndex()
        val json = assets.open(BANK_ASSET).bufferedReader().use { it.readText() }
        val version = JSONObject(json).optInt("version", 1)
        if (prefs == null) {
            if (dao.countQuestions() > 0) return@withContext
        } else if (dao.countQuestions() > 0 && prefs.getInt(KEY_BANK_VERSION, 0) == version) {
            return@withContext
        }
        val items = BankParser.parse(json)
        require(items.isNotEmpty()) { "题库文件为空" }
        dao.replaceQuestions(items)
        prefs?.edit()?.putInt(KEY_BANK_VERSION, version)?.apply()
    }

    private fun loadFigureIndex() {
        if (figureIndexLoaded) return
        figureIndexLoaded = true
        figureIndex = try {
            val json = assets.open(FIGURE_INDEX_ASSET).bufferedReader().use { it.readText() }
            val obj = JSONObject(json)
            buildMap {
                for (key in obj.keys()) {
                    key.toLongOrNull()?.let { put(it, obj.getString(key)) }
                }
            }
        } catch (e: Exception) {
            emptyMap()
        }
    }

    override suspend fun questionsOfSubject(subject: String): List<Question> =
        withContext(ioDispatcher) { dao.questionsBySubject(subject).map { it.toDomain() } }

    override suspend fun wrongQuestionsOnce(): List<Question> =
        withContext(ioDispatcher) { dao.wrongQuestionsOnce().map { it.toDomain() } }

    override suspend fun favoriteQuestionsOnce(): List<Question> =
        withContext(ioDispatcher) { dao.favoriteQuestionsOnce().map { it.toDomain() } }

    override suspend fun recordAnswer(question: Question, chosenIndex: Int) = withContext(ioDispatcher) {
        val now = System.currentTimeMillis()
        val correct = chosenIndex == question.answerIndex
        val old = dao.progressOf(question.id)
        val updated = if (old == null) {
            QuestionProgressEntity(
                questionId = question.id,
                subject = question.subject,
                answeredCount = 1,
                wrongCount = if (correct) 0 else 1,
                lastChosen = chosenIndex,
                lastCorrect = correct,
                updatedAt = now,
            )
        } else {
            old.copy(
                answeredCount = old.answeredCount + 1,
                wrongCount = old.wrongCount + if (correct) 0 else 1,
                lastChosen = chosenIndex,
                lastCorrect = correct,
                updatedAt = now,
            )
        }
        dao.upsertProgress(updated)
    }

    override suspend fun lastChoices(): Map<Long, Int> = withContext(ioDispatcher) {
        dao.lastChoices().associate { it.questionId to it.lastChosen }
    }

    override suspend fun toggleFavorite(questionId: Long) = withContext(ioDispatcher) {
        if (dao.isFavorite(questionId)) {
            dao.deleteFavorite(questionId)
        } else {
            dao.insertFavorite(FavoriteEntity(questionId, System.currentTimeMillis()))
        }
    }

    override suspend fun lastPosition(sessionKey: String): Long? =
        withContext(ioDispatcher) { dao.lastPosition(sessionKey) }

    override suspend fun savePosition(sessionKey: String, questionId: Long) = withContext(ioDispatcher) {
        dao.upsertPosition(
            SessionPositionEntity(
                sessionKey = sessionKey,
                questionId = questionId,
                updatedAt = System.currentTimeMillis(),
            ),
        )
    }

    override suspend fun clearPosition(sessionKey: String) = withContext(ioDispatcher) {
        dao.clearPosition(sessionKey)
    }

    override suspend fun resetProgress() = withContext(ioDispatcher) {
        dao.resetProgress()
    }

    override fun observeSubjectProgress(): Flow<List<SubjectProgress>> =
        dao.observeSubjectStats().map { rows ->
            val bySubject = rows.associateBy { it.subject }
            Subjects.ALL.map { name ->
                val row = bySubject[name]
                SubjectProgress(
                    subject = name,
                    total = row?.total ?: 0,
                    answered = row?.answered ?: 0,
                    correct = row?.correct ?: 0,
                )
            }
        }

    override fun observeWrongQuestions(): Flow<List<Question>> =
        dao.observeWrongQuestions().map { list -> list.map { it.toDomain() } }

    override fun observeFavoriteQuestions(): Flow<List<Question>> =
        dao.observeFavoriteQuestions().map { list -> list.map { it.toDomain() } }

    override fun observeFavoriteIds(): Flow<Set<Long>> =
        dao.observeFavoriteIds().map { it.toSet() }

    private fun QuestionEntity.toDomain(): Question {
        val figure = figureIndex[id]
        return Question(
            id = id,
            year = year,
            number = number,
            subject = subject,
            stem = stem,
            options = listOf(optionA, optionB, optionC, optionD),
            answerIndex = answer,
            // 以实际裁出的图形为准：有图才是「含图表」，不再用关键词猜测
            hasFigure = figure != null,
            explanation = explanation,
            figure = figure,
        )
    }

    companion object {
        const val BANK_ASSET = "questions.json"
        const val FIGURE_INDEX_ASSET = "figures/index.json"
        private const val KEY_BANK_VERSION = "bank_version"
    }
}
