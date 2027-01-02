package com.example.quizapp

import com.example.quizapp.model.Question
import com.example.quizapp.model.Subjects
import com.example.quizapp.ui.AppViewModel
import com.example.quizapp.ui.Screen
import com.example.quizapp.ui.quiz.QuestionAnswer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private lateinit var repository: FakeQuizRepository
    private lateinit var aiClient: FakeQuizAiClient
    private lateinit var aiSettingsStore: InMemoryAiSettingsStore
    private lateinit var backendClient: FakeQuizBackendClient
    private lateinit var backendSessionStore: InMemoryBackendSessionStore

    private val dsQ1 = question(202501L, 2025, 1, Subjects.DATA_STRUCTURE, answer = 1)
    private val dsQ2 = question(201002L, 2010, 2, Subjects.DATA_STRUCTURE, answer = 0)
    private val cnQ35 = question(202535L, 2025, 35, Subjects.COMPUTER_NETWORK, answer = 2)

    private val dsKey = "subject:${Subjects.DATA_STRUCTURE}"
    private val cnKey = "subject:${Subjects.COMPUTER_NETWORK}"

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        repository = FakeQuizRepository()
        repository.seed(dsQ1, dsQ2, cnQ35)
        aiClient = FakeQuizAiClient()
        aiSettingsStore = InMemoryAiSettingsStore()
        backendClient = FakeQuizBackendClient()
        backendSessionStore = InMemoryBackendSessionStore()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun question(id: Long, year: Int, number: Int, subject: String, answer: Int) = Question(
        id = id,
        year = year,
        number = number,
        subject = subject,
        stem = "示例题干 $year-$number",
        options = listOf("选项A", "选项B", "选项C", "选项D"),
        answerIndex = answer,
    )

    private fun TestScope.createViewModel(): AppViewModel = AppViewModel(repository, aiClient, aiSettingsStore, backendClient, backendSessionStore)

    /** 选中并点确定：完成一道题的完整作答 */
    private fun TestScope.answer(viewModel: AppViewModel, optionIndex: Int) {
        viewModel.selectOption(optionIndex)
        viewModel.confirmAnswer()
        advanceUntilIdle()
    }

    // ---------- 题库导入与首页 ----------

    @Test
    fun init_seedsBank_andPublishesHomeStats() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals(1, repository.seedCalls)
        val home = viewModel.home.value
        assertFalse(home.loading)
        assertNull(home.error)
        assertEquals(3, home.totalQuestions)
        assertEquals(0, home.answeredQuestions)
        assertNull(home.accuracy)
        assertEquals(0, home.wrongCount)
        assertEquals(0, home.favoriteCount)
        // 科目顺序固定为 数据结构 / 计组 / 操作系统 / 计网
        assertEquals(Subjects.ALL, home.subjects.map { it.subject })
        assertEquals(2, home.subjects.first { it.subject == Subjects.DATA_STRUCTURE }.total)
        assertEquals(1, home.subjects.first { it.subject == Subjects.COMPUTER_NETWORK }.total)
        assertEquals(0, home.subjects.first { it.subject == Subjects.OPERATING_SYSTEM }.total)
    }

    @Test
    fun seedFailure_showsError_andRetryRecovers() = runTest(dispatcher) {
        repository.seedError = IllegalStateException("题库文件损坏")
        val viewModel = createViewModel()
        advanceUntilIdle()

        assertFalse(viewModel.home.value.loading)
        assertEquals("题库文件损坏", viewModel.home.value.error)

        repository.seedError = null
        viewModel.retryLoading()
        advanceUntilIdle()

        assertNull(viewModel.home.value.error)
        assertFalse(viewModel.home.value.loading)
        assertEquals(3, viewModel.home.value.totalQuestions)
    }

    // ---------- 开始练习 ----------

    @Test
    fun openSubject_loadsOnlyThatSubject_andNavigatesToQuiz() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()

        assertEquals(Screen.Quiz, viewModel.screen.value)
        assertEquals("数据结构", viewModel.sessionTitle.value)
        assertEquals(listOf(dsQ1, dsQ2), viewModel.session.value?.questions)
        assertEquals(0, viewModel.session.value?.currentIndex)
        assertTrue(viewModel.session.value!!.answers.isEmpty())
    }

    @Test
    fun openSubject_withNoQuestions_staysOnPractice() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.openSubject(Subjects.OPERATING_SYSTEM)
        advanceUntilIdle()

        assertEquals(Screen.Practice, viewModel.screen.value)
        assertNull(viewModel.session.value)
    }

    // ---------- 选选项：先选后确定 ----------

    @Test
    fun selectOption_onlySelects_withoutJudgingOrRecording() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()

        viewModel.selectOption(dsQ1.answerIndex)
        advanceUntilIdle()

        val state = viewModel.session.value!!
        assertEquals(dsQ1.answerIndex, state.selectedOption)
        assertFalse(state.answered)
        assertTrue(state.canConfirm)
        assertEquals(0, state.correctCount)
        assertTrue(repository.recordedAnswers.isEmpty())
        assertEquals(0, viewModel.home.value.answeredQuestions)
        assertEquals(0, viewModel.home.value.wrongCount)
    }

    @Test
    fun selectOption_canChangeSelectionBeforeConfirm() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()

        viewModel.selectOption(0)
        viewModel.selectOption(dsQ1.answerIndex)
        advanceUntilIdle()

        assertEquals(dsQ1.answerIndex, viewModel.session.value?.selectedOption)
        assertFalse(viewModel.session.value!!.answered)

        viewModel.confirmAnswer()
        advanceUntilIdle()

        val state = viewModel.session.value!!
        assertTrue(state.answered)
        assertEquals(1, state.correctCount)
        assertEquals(listOf(dsQ1.id to dsQ1.answerIndex), repository.recordedAnswers)
    }

    @Test
    fun confirmWithoutSelection_doesNothing() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()

        viewModel.confirmAnswer()
        advanceUntilIdle()

        val state = viewModel.session.value!!
        assertFalse(state.answered)
        assertFalse(state.canConfirm)
        assertEquals(0, state.correctCount)
        assertTrue(repository.recordedAnswers.isEmpty())
    }

    @Test
    fun confirmCorrectAnswer_judgesOnce_andIncrementsScore() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()

        answer(viewModel, dsQ1.answerIndex)

        val state = viewModel.session.value!!
        assertTrue(state.answered)
        assertFalse(state.canConfirm)
        assertEquals(dsQ1.answerIndex, state.selectedOption)
        assertEquals(1, state.correctCount)
        assertEquals(1, viewModel.home.value.answeredQuestions)
        assertEquals(1, viewModel.home.value.correctQuestions)

        // 再点一次确定不应重复计分、重复写库
        viewModel.confirmAnswer()
        advanceUntilIdle()
        assertEquals(1, viewModel.session.value!!.correctCount)
        assertEquals(1, repository.recordedAnswers.size)
    }

    @Test
    fun confirmWrongAnswer_marksAnswered_withoutScore_andEntersWrongBook() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()

        answer(viewModel, 0) // dsQ1 正确答案是 1

        val state = viewModel.session.value!!
        assertTrue(state.answered)
        assertEquals(0, state.selectedOption)
        assertEquals(0, state.correctCount)

        val home = viewModel.home.value
        assertEquals(1, home.answeredQuestions)
        assertEquals(0, home.correctQuestions)
        assertEquals(1, home.wrongCount)
        assertEquals(listOf(dsQ1.id to 0), repository.recordedAnswers)
    }

    @Test
    fun selectingAfterConfirmed_isIgnored() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()

        answer(viewModel, 0)
        viewModel.selectOption(dsQ1.answerIndex)
        advanceUntilIdle()

        val state = viewModel.session.value!!
        assertEquals(0, state.selectedOption)
        assertEquals(0, state.correctCount)
    }

    @Test
    fun nextAfterSelectingButNotConfirming_doesNothing() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()

        viewModel.selectOption(0)
        viewModel.nextQuestion()
        advanceUntilIdle()

        val state = viewModel.session.value!!
        assertEquals(0, state.currentIndex)
        assertFalse(state.answered)
    }

    @Test
    fun nextWithoutSelecting_doesNothing() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()

        viewModel.nextQuestion()
        advanceUntilIdle()

        assertEquals(0, viewModel.session.value!!.currentIndex)
    }

    @Test
    fun answeringAllQuestions_advancesToNext_andFinishesWithResult() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()

        answer(viewModel, dsQ1.answerIndex)
        viewModel.nextQuestion()
        advanceUntilIdle()

        val second = viewModel.session.value!!
        assertEquals(1, second.currentIndex)
        assertFalse(second.answered)
        assertNull(second.selectedOption)

        answer(viewModel, dsQ2.answerIndex)
        viewModel.nextQuestion()
        advanceUntilIdle()

        val finished = viewModel.session.value!!
        assertTrue(finished.finished)
        assertEquals(2, finished.correctCount)
        assertEquals(2, finished.judgedCount)
        assertEquals(2, viewModel.home.value.correctQuestions)
        assertEquals(0, viewModel.home.value.wrongCount)
    }

    @Test
    fun restartSession_resetsProgressOfCurrentQuestions() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()

        answer(viewModel, 0)
        viewModel.nextQuestion()
        advanceUntilIdle()
        viewModel.restartSession()
        advanceUntilIdle()

        val state = viewModel.session.value!!
        assertEquals(0, state.currentIndex)
        assertEquals(0, state.judgedCount)
        assertEquals(0, state.correctCount)
        assertFalse(state.answered)
        assertNull(state.selectedOption)
    }

    // ---------- 续做位置 ----------

    @Test
    fun reopeningSubject_resumesFromLastPosition() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()

        answer(viewModel, dsQ1.answerIndex)
        viewModel.nextQuestion() // 进入第 2 题，位置写入 dsQ2
        advanceUntilIdle()
        viewModel.goHome()
        advanceUntilIdle()

        assertEquals(dsQ2.id, repository.positions[dsKey])

        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()

        val state = viewModel.session.value!!
        assertEquals(1, state.currentIndex)
        // 第 1 题上次答对了：重进后仍然保持已判（恢复成绿色），当前的第 2 题还没答
        assertEquals(1, state.judgedCount)
        assertEquals(1, state.correctCount)
        assertEquals(QuestionAnswer(dsQ1.answerIndex, judged = true, correct = true), state.answerAt(0))
        assertNull(state.selectedOption)
        assertFalse(state.answered)
    }

    @Test
    fun exitingMidQuestion_resumesAtThatQuestion_withoutKeepingSelection() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()
        answer(viewModel, dsQ1.answerIndex)
        viewModel.nextQuestion()
        advanceUntilIdle()

        // 第 2 题只选了 B，没点确定就退出
        viewModel.selectOption(1)
        viewModel.goHome()
        advanceUntilIdle()
        assertEquals(dsQ2.id, repository.positions[dsKey])

        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()
        val resumed = viewModel.session.value!!
        assertEquals(1, resumed.currentIndex)
        // 第 2 题没点「确定」就退出：选择不保存，仍是未答；第 1 题上次的作答恢复成已判
        assertNull(resumed.selectedOption)
        assertFalse(resumed.answered)
        assertEquals(QuestionAnswer(dsQ1.answerIndex, judged = true, correct = true), resumed.answerAt(0))
        assertEquals(1, resumed.judgedCount)

        // 续做后答对最后一题 → 结算统计两道已判（恢复的第 1 题 + 本题）
        answer(viewModel, dsQ2.answerIndex)
        viewModel.nextQuestion()
        advanceUntilIdle()

        val finished = viewModel.session.value!!
        assertTrue(finished.finished)
        assertEquals(2, finished.judgedCount)
        assertEquals(2, finished.correctCount)
    }

    @Test
    fun finishingSubject_clearsSavedPosition_andNextOpenStartsFromFirst() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()

        answer(viewModel, dsQ1.answerIndex)
        viewModel.nextQuestion()
        advanceUntilIdle()
        answer(viewModel, dsQ2.answerIndex)
        viewModel.nextQuestion()
        advanceUntilIdle()
        assertTrue(viewModel.session.value!!.finished)
        assertNull(repository.positions[dsKey])

        viewModel.goHome()
        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()

        val reopened = viewModel.session.value!!
        assertEquals(0, reopened.currentIndex)
        // 已完成的作答仍保留红绿标记（直到重置学习进度）
        assertEquals(2, reopened.judgedCount)
        assertEquals(2, reopened.correctCount)
        assertEquals(2, reopened.total)
    }

    @Test
    fun eachSubjectKeepsItsOwnPosition() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        // 数据结构停在 dsQ2
        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()
        answer(viewModel, dsQ1.answerIndex)
        viewModel.nextQuestion()
        advanceUntilIdle()
        viewModel.goHome()
        advanceUntilIdle()

        // 计网没有记录，从第一题开始
        viewModel.openSubject(Subjects.COMPUTER_NETWORK)
        advanceUntilIdle()
        val cn = viewModel.session.value!!
        assertEquals(0, cn.currentIndex)
        assertEquals(0, cn.judgedCount)
        viewModel.goHome()
        advanceUntilIdle()

        // 再回数据结构，仍从上次的第 2 题开始，且第 1 题恢复为已答对
        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()
        assertEquals(1, viewModel.session.value!!.currentIndex)
        assertEquals(1, viewModel.session.value!!.judgedCount)
        assertTrue(viewModel.session.value!!.answerAt(0).correct)
    }

    // ---------- 跳题 / 回看（滑动与题目抽屉） ----------

    @Test
    fun goToQuestion_jumpsToAnyQuestion_andPersistsPosition() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()

        viewModel.goToQuestion(1)
        advanceUntilIdle()

        val state = viewModel.session.value!!
        assertEquals(1, state.currentIndex)
        assertEquals(dsQ2, state.currentQuestion)
        assertEquals(dsQ2.id, repository.positions[dsKey])

        // 跳回第 1 题
        viewModel.goToQuestion(0)
        advanceUntilIdle()
        assertEquals(dsQ1, viewModel.session.value!!.currentQuestion)
        assertEquals(dsQ1.id, repository.positions[dsKey])
    }

    @Test
    fun goToQuestion_outOfRangeOrSameIndex_isIgnored() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()

        viewModel.goToQuestion(-1)
        viewModel.goToQuestion(2)
        viewModel.goToQuestion(0)
        advanceUntilIdle()

        val state = viewModel.session.value!!
        assertEquals(0, state.currentIndex)
        assertNull(repository.positions[dsKey])
    }

    @Test
    fun eachQuestionKeepsItsOwnSelectionAndJudgement() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()

        // 第 1 题选 B（未确定）；跳到第 2 题选 A 并确定
        viewModel.selectOption(1)
        viewModel.goToQuestion(1)
        advanceUntilIdle()
        answer(viewModel, 0)

        // 回到第 1 题：之前选中的 B 还在，且仍未判；第 2 题的判定仍计入本轮统计
        viewModel.goToQuestion(0)
        advanceUntilIdle()
        val first = viewModel.session.value!!
        assertEquals(1, first.selectedOption)
        assertFalse(first.answered)
        assertEquals(1, first.judgedCount)
        assertEquals(1, first.correctCount)

        // 第 1 题确定为正确答案 B → 两题都答对，各计一次
        viewModel.confirmAnswer()
        advanceUntilIdle()
        val done = viewModel.session.value!!
        assertEquals(2, done.judgedCount)
        assertEquals(2, done.correctCount)
        assertEquals(listOf(dsQ2.id to 0, dsQ1.id to 1), repository.recordedAnswers)
    }

    @Test
    fun revisitingJudgedQuestion_keepsResult_andDoesNotRescoreOrRewrite() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()

        answer(viewModel, 1) // 第 1 题答对
        viewModel.goToQuestion(1)
        viewModel.goToQuestion(0)
        advanceUntilIdle()

        // 回看第 1 题：仍显示已判对，选项锁定
        val revisited = viewModel.session.value!!
        assertEquals(1, revisited.selectedOption)
        assertTrue(revisited.answered)
        assertEquals(1, revisited.correctCount)
        assertEquals(1, revisited.judgedCount)

        // 改选、再点确定都无效，也不会重复写库
        viewModel.selectOption(0)
        viewModel.confirmAnswer()
        advanceUntilIdle()
        assertEquals(1, viewModel.session.value!!.selectedOption)
        assertEquals(1, viewModel.session.value!!.correctCount)
        assertEquals(1, repository.recordedAnswers.size)
    }

    @Test
    fun nextAfterJumpingToJudgedQuestion_stillAdvances() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()

        answer(viewModel, 1) // 第 1 题答对（正确答案 B）
        viewModel.nextQuestion()
        advanceUntilIdle()
        answer(viewModel, dsQ2.answerIndex) // 第 2 题答对
        viewModel.goToQuestion(0)
        advanceUntilIdle()

        // 回看已判的第 1 题时点「下一题」，直接进到第 2 题
        viewModel.nextQuestion()
        advanceUntilIdle()
        val state = viewModel.session.value!!
        assertEquals(1, state.currentIndex)
        assertEquals(2, state.judgedCount)
        assertEquals(2, state.correctCount)
        assertFalse(state.finished)

        // 最后一题已判，点「查看结果」进入结算
        viewModel.nextQuestion()
        advanceUntilIdle()
        assertTrue(viewModel.session.value!!.finished)
        assertNull(repository.positions[dsKey])
    }

    @Test
    fun goToQuestion_afterFinished_isIgnored() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()
        answer(viewModel, 1)
        viewModel.nextQuestion()
        advanceUntilIdle()
        answer(viewModel, dsQ2.answerIndex)
        viewModel.nextQuestion()
        advanceUntilIdle()
        assertTrue(viewModel.session.value!!.finished)

        viewModel.goToQuestion(0)
        advanceUntilIdle()
        assertEquals(1, viewModel.session.value!!.currentIndex)
        assertTrue(viewModel.session.value!!.finished)
    }

    // ---------- 错题本 ----------

    @Test
    fun wrongPractice_loadsWrongQuestions_andCorrectAnswerRemovesIt() = runTest(dispatcher) {
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.wrongQuestions.collect { } }
        advanceUntilIdle()

        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()
        answer(viewModel, 0) // 答错 dsQ1
        viewModel.goHome()
        advanceUntilIdle()

        assertEquals(1, viewModel.home.value.wrongCount)
        assertEquals(listOf(dsQ1), viewModel.wrongQuestions.value)

        viewModel.startWrongPractice()
        advanceUntilIdle()

        assertEquals(Screen.Quiz, viewModel.screen.value)
        assertEquals("错题重做", viewModel.sessionTitle.value)
        assertEquals(listOf(dsQ1), viewModel.session.value?.questions)

        // 进入错题重做时，上次答错的记录直接标出来（红：所选错误 / 绿：正确答案）
        val preloaded = viewModel.session.value!!
        assertEquals(QuestionAnswer(selectedOption = 0, judged = true, correct = false), preloaded.answerAt(0))

        // 点「重做本题」后重新作答，答对 → 自动移出错题本
        viewModel.redoCurrentQuestion()
        advanceUntilIdle()
        assertFalse(viewModel.session.value!!.answered)
        answer(viewModel, dsQ1.answerIndex)

        assertEquals(0, viewModel.home.value.wrongCount)
        assertTrue(viewModel.wrongQuestions.value.isEmpty())
    }

    @Test
    fun wrongPractice_withEmptyWrongBook_staysOnCurrentScreen() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.startWrongPractice()
        advanceUntilIdle()

        assertEquals(Screen.Practice, viewModel.screen.value)
        assertNull(viewModel.session.value)
    }

    // ---------- 收藏 ----------

    @Test
    fun toggleFavorite_addsAndRemovesQuestion() = runTest(dispatcher) {
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.favoriteIds.collect { } }
        backgroundScope.launch { viewModel.favoriteQuestions.collect { } }
        advanceUntilIdle()

        viewModel.toggleFavorite(dsQ1.id)
        advanceUntilIdle()

        assertTrue(dsQ1.id in viewModel.favoriteIds.value)
        assertEquals(listOf(dsQ1), viewModel.favoriteQuestions.value)
        assertEquals(1, viewModel.home.value.favoriteCount)

        viewModel.toggleFavorite(dsQ1.id)
        advanceUntilIdle()

        assertTrue(viewModel.favoriteIds.value.isEmpty())
        assertTrue(viewModel.favoriteQuestions.value.isEmpty())
        assertEquals(0, viewModel.home.value.favoriteCount)
    }

    @Test
    fun startFavoritePractice_loadsOnlyFavorites() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.toggleFavorite(cnQ35.id)
        advanceUntilIdle()

        viewModel.startFavoritePractice()
        advanceUntilIdle()

        assertEquals(Screen.Quiz, viewModel.screen.value)
        assertEquals("收藏练习", viewModel.sessionTitle.value)
        assertEquals(listOf(cnQ35), viewModel.session.value?.questions)
    }

    // ---------- 重置学习进度 ----------

    @Test
    fun resetProgress_clearsRecordsWrongBookAndPositions_butKeepsFavorites() = runTest(dispatcher) {
        val viewModel = createViewModel()
        backgroundScope.launch { viewModel.favoriteIds.collect { } }
        advanceUntilIdle()

        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()
        answer(viewModel, 0) // 答错 dsQ1
        viewModel.nextQuestion() // 在 dsQ2，写入续做位置
        advanceUntilIdle()
        viewModel.goHome()
        advanceUntilIdle()
        viewModel.toggleFavorite(cnQ35.id)
        advanceUntilIdle()

        assertEquals(1, viewModel.home.value.answeredQuestions)
        assertEquals(1, viewModel.home.value.wrongCount)
        assertEquals(1, viewModel.home.value.favoriteCount)
        assertEquals(dsQ2.id, repository.positions[dsKey])

        viewModel.resetProgress()
        advanceUntilIdle()

        val home = viewModel.home.value
        assertEquals(0, home.answeredQuestions)
        assertEquals(0, home.correctQuestions)
        assertNull(home.accuracy)
        assertEquals(0, home.wrongCount)
        assertEquals(1, home.favoriteCount) // 收藏保留
        assertTrue(repository.positions.isEmpty())
        assertTrue(repository.recordedAnswers.isEmpty())

        // 重置后再进科目，从第一题重新开始
        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()
        val reopened = viewModel.session.value!!
        assertEquals(0, reopened.currentIndex)
        assertEquals(0, reopened.judgedCount)
        assertEquals(2, reopened.total)
        assertFalse(reopened.answered)
    }

    // ---------- 已答答案的保存与恢复（红绿标记） ----------

    @Test
    fun reopeningSubject_restoresSavedAnswers_andRedoUnlocksQuestion() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()

        answer(viewModel, 0) // 第 1 题答错（正确答案 B）
        viewModel.nextQuestion()
        advanceUntilIdle()
        answer(viewModel, dsQ2.answerIndex) // 第 2 题答对
        viewModel.goHome()
        advanceUntilIdle()

        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()
        val state = viewModel.session.value!!

        // 重进后两题都是已判状态：错的红、对/正确的绿
        assertEquals(QuestionAnswer(selectedOption = 0, judged = true, correct = false), state.answerAt(0))
        assertEquals(
            QuestionAnswer(selectedOption = dsQ2.answerIndex, judged = true, correct = true),
            state.answerAt(1),
        )
        assertEquals(2, state.judgedCount)
        assertEquals(1, state.correctCount)

        // 已判的题（含恢复出来的）不能直接改选
        viewModel.goToQuestion(0)
        advanceUntilIdle()
        viewModel.selectOption(dsQ1.answerIndex)
        advanceUntilIdle()
        assertEquals(0, viewModel.session.value!!.selectedOption)

        // 重做本题 → 只清掉这一题的状态，可重新选择并判定
        viewModel.redoCurrentQuestion()
        advanceUntilIdle()
        assertEquals(QuestionAnswer(), viewModel.session.value!!.answerAt(0))
        assertEquals(1, viewModel.session.value!!.judgedCount)
        assertNull(viewModel.session.value!!.selectedOption)

        answer(viewModel, dsQ1.answerIndex)
        assertEquals(QuestionAnswer(dsQ1.answerIndex, judged = true, correct = true), viewModel.session.value!!.answerAt(0))
        assertEquals(2, viewModel.home.value.correctQuestions)
        // 新结果覆盖保存：第 1 题最后一条记录是答对
        assertEquals(dsQ1.id to dsQ1.answerIndex, repository.recordedAnswers.last())

        // 再退出重进，读到的是覆盖后的新结果
        viewModel.goHome()
        advanceUntilIdle()
        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()
        assertEquals(
            QuestionAnswer(dsQ1.answerIndex, judged = true, correct = true),
            viewModel.session.value!!.answerAt(0),
        )
    }

    @Test
    fun redoCurrentQuestion_onUnansweredOrAfterFinish_isIgnored() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()

        viewModel.selectOption(0) // 只选未确定
        viewModel.redoCurrentQuestion()
        assertEquals(0, viewModel.session.value!!.selectedOption)

        answer(viewModel, dsQ1.answerIndex)
        viewModel.nextQuestion()
        advanceUntilIdle()
        answer(viewModel, dsQ2.answerIndex)
        viewModel.nextQuestion()
        advanceUntilIdle()
        assertTrue(viewModel.session.value!!.finished)

        viewModel.redoCurrentQuestion()
        assertEquals(2, viewModel.session.value!!.judgedCount)
        assertTrue(viewModel.session.value!!.finished)
    }

    @Test
    fun restartSession_startsFreshRound_withoutRestoredMarks() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()
        answer(viewModel, 0)
        viewModel.goHome()
        advanceUntilIdle()

        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()
        assertEquals(1, viewModel.session.value!!.judgedCount)

        // 「再刷一遍」：本轮清空、全部可重新作答；保存的历史记录仍在（退出重进又会出现）
        viewModel.restartSession()
        advanceUntilIdle()
        val fresh = viewModel.session.value!!
        assertEquals(0, fresh.judgedCount)
        assertEquals(QuestionAnswer(), fresh.answerAt(0))
        assertTrue(repository.lastChoices().containsKey(dsQ1.id))

        answer(viewModel, dsQ1.answerIndex)
        assertEquals(QuestionAnswer(dsQ1.answerIndex, judged = true, correct = true), viewModel.session.value!!.answerAt(0))
    }

    @Test
    fun favoritePractice_alsoRestoresSavedAnswer() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.toggleFavorite(dsQ1.id)
        advanceUntilIdle()

        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()
        answer(viewModel, 0) // 答错
        viewModel.goHome()
        advanceUntilIdle()

        viewModel.startFavoritePractice()
        advanceUntilIdle()
        assertEquals("收藏练习", viewModel.sessionTitle.value)
        assertEquals(
            QuestionAnswer(selectedOption = 0, judged = true, correct = false),
            viewModel.session.value!!.answerAt(0),
        )
    }

    // ---------- 导航 ----------

    @Test
    fun navigation_betweenPracticeListsQuizAndHomeTab() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        // App 启动默认停在「刷题」页（408 统考真题主页面），主页（登录）是另一个 Dock Tab
        assertEquals(Screen.Practice, viewModel.screen.value)

        viewModel.openWrongBook()
        assertEquals(Screen.WrongBook, viewModel.screen.value)
        viewModel.openFavorites()
        assertEquals(Screen.Favorites, viewModel.screen.value)

        viewModel.openSubject(Subjects.COMPUTER_NETWORK)
        advanceUntilIdle()
        assertEquals(Screen.Quiz, viewModel.screen.value)
        assertEquals(cnKey, "subject:${Subjects.COMPUTER_NETWORK}")
        assertEquals(cnQ35.id, viewModel.session.value?.currentQuestion?.id)

        // Dock「刷题」回到刷题页；Dock「主页」切到主页（目前只放登录）
        viewModel.goPractice()
        assertEquals(Screen.Practice, viewModel.screen.value)
        viewModel.goHome()
        assertEquals(Screen.Home, viewModel.screen.value)
    }
}
