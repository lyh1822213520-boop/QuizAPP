package com.example.quizapp

import com.example.quizapp.ai.AiSettings
import com.example.quizapp.ai.AiStreamEvent
import com.example.quizapp.model.Question
import com.example.quizapp.model.Subjects
import com.example.quizapp.ui.AppViewModel
import com.example.quizapp.ui.ai.AiChatUiState
import com.example.quizapp.ui.ai.AiConnectionState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModelAiTest {

    private val dispatcher = StandardTestDispatcher()
    private lateinit var repository: FakeQuizRepository
    private lateinit var aiClient: FakeQuizAiClient
    private lateinit var settingsStore: InMemoryAiSettingsStore
    private lateinit var backendClient: FakeQuizBackendClient
    private lateinit var backendSessionStore: InMemoryBackendSessionStore

    private val q1 = Question(
        id = 202501L,
        year = 2025,
        number = 1,
        subject = Subjects.DATA_STRUCTURE,
        stem = "下列程序段的时间复杂度是______。\n\n```\nfor(i=1; i<=n; i++) sum += i;\n```",
        options = listOf("O(log n)", "O(n)", "O(n log n)", "O(n^2)"),
        answerIndex = 1,
        explanation = "循环执行 n 次。",
    )
    private val q2 = Question(
        id = 202502L,
        year = 2025,
        number = 2,
        subject = Subjects.DATA_STRUCTURE,
        stem = "关于栈的说法正确的是______。",
        options = listOf("先进先出", "后进先出", "只能顺序存储", "不能为空"),
        answerIndex = 1,
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        repository = FakeQuizRepository()
        repository.seed(q1, q2)
        aiClient = FakeQuizAiClient()
        settingsStore = InMemoryAiSettingsStore()
        backendClient = FakeQuizBackendClient()
        backendSessionStore = InMemoryBackendSessionStore()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(): AppViewModel = AppViewModel(repository, aiClient, settingsStore, backendClient, backendSessionStore)

    private fun TestScope.enterQuiz(viewModel: AppViewModel) {
        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()
    }

    private fun TestScope.chatOf(viewModel: AppViewModel): AiChatUiState? = viewModel.aiChat.value

    private fun TestScope.connectionOf(viewModel: AppViewModel): AiConnectionState = viewModel.aiConnection.value

    // ---------- 打开 / 关闭 ----------

    @Test
    fun openAiChat_buildsPromptFromQuestionAndUnansweredState() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        enterQuiz(viewModel)

        viewModel.openAiChat()
        val chat = chatOf(viewModel)
        assertNotNull(chat)
        chat!!
        assertEquals(q1.id, chat.questionId)
        assertEquals("2025 年 · 第 1 题", chat.title)
        assertTrue(chat.messages.isEmpty())
        assertFalse(chat.streaming)
        assertNull(chat.error)

        // system prompt 带上了题干（去掉围栏）、选项、答案、作答情况与参考解析
        assertTrue(chat.systemPrompt.contains("for(i=1; i<=n; i++) sum += i;"))
        assertFalse(chat.systemPrompt.contains("for(i=1; i<=n; i++) sum += i;\n```"))
        assertTrue(chat.systemPrompt.contains("B. O(n)"))
        assertTrue(chat.systemPrompt.contains("【正确答案】B"))
        assertTrue(chat.systemPrompt.contains("【学生作答】未作答"))
        assertTrue(chat.systemPrompt.contains("【参考解析】循环执行 n 次。"))
        assertFalse(chat.systemPrompt.contains("【配图】"))

        // 未作答时给出「先提示、不公布答案」类的快捷提问
        assertEquals("先别公布答案，给我一点提示", chat.quickPrompts.first())
        assertEquals(3, chat.quickPrompts.size)
    }

    @Test
    fun openAiChat_isIgnoredOnResultPage_andClosingClearsChat() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        enterQuiz(viewModel)

        // 未进入练习时不能打开
        viewModel.goHome()
        viewModel.openAiChat()
        assertNull(chatOf(viewModel))

        // 重新进入并打开面板，再关闭
        enterQuiz(viewModel)
        viewModel.openAiChat()
        assertNotNull(chatOf(viewModel))
        viewModel.closeAiChat()
        assertNull(chatOf(viewModel))

        // 结算页（finished = true）不再允许打开
        viewModel.selectOption(1)
        viewModel.confirmAnswer()
        advanceUntilIdle()
        viewModel.nextQuestion() // q1 是倒数第二题 → 跳到 q2
        advanceUntilIdle()
        viewModel.selectOption(1)
        viewModel.confirmAnswer()
        advanceUntilIdle()
        viewModel.nextQuestion() // 最后一题 → 结算
        assertTrue(viewModel.session.value!!.finished)
        viewModel.openAiChat()
        assertNull(chatOf(viewModel))
    }

    // ---------- 流式对话 ----------

    @Test
    fun askAi_streamsDeltasIntoAssistantMessage_andIgnoresConcurrentAsks() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        enterQuiz(viewModel)
        viewModel.openAiChat()
        val systemPrompt = chatOf(viewModel)!!.systemPrompt

        val gate = CompletableDeferred<Unit>()
        aiClient.scripts += {
            emit(AiStreamEvent.Delta("第一段"))
            gate.await()
            emit(AiStreamEvent.Delta("第二段"))
            emit(AiStreamEvent.Done)
        }

        viewModel.askAi("  完整讲解这道题  ")
        runCurrent()

        // 流式进行中：用户消息 + 占位的助手消息（已收到第一段）
        var chat = chatOf(viewModel)!!
        assertTrue(chat.streaming)
        assertEquals(2, chat.messages.size)
        assertEquals("user", chat.messages[0].role)
        assertEquals("完整讲解这道题", chat.messages[0].content)
        assertEquals("assistant", chat.messages[1].role)
        assertEquals("第一段", chat.messages[1].content)

        // 流式期间再发提问、发空消息都被忽略
        viewModel.askAi("再问一句")
        viewModel.askAi("   ")
        runCurrent()
        assertEquals(1, aiClient.requests.size)

        gate.complete(Unit)
        advanceUntilIdle()

        chat = chatOf(viewModel)!!
        assertFalse(chat.streaming)
        assertNull(chat.error)
        assertEquals("第一段第二段", chat.messages[1].content)

        // 发给模型的请求：system prompt + 用户提问，使用当前保存的设置
        val request = aiClient.requests.single()
        assertEquals(settingsStore.saved, request.settings)
        assertEquals(2, request.messages.size)
        assertEquals("system", request.messages[0].role)
        assertEquals(systemPrompt, request.messages[0].content)
        assertEquals("user", request.messages[1].role)
        assertEquals("完整讲解这道题", request.messages[1].content)
    }

    @Test
    fun askAi_secondTurnSendsFullHistory() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        enterQuiz(viewModel)
        viewModel.openAiChat()

        aiClient.scripts += FakeQuizAiClient.replying("第一轮回答")
        viewModel.askAi("第一问")
        advanceUntilIdle()

        aiClient.scripts += FakeQuizAiClient.replying("第二轮回答")
        viewModel.askAi("第二问")
        advanceUntilIdle()

        val chat = chatOf(viewModel)!!
        assertEquals(
            listOf("user", "assistant", "user", "assistant"),
            chat.messages.map { it.role },
        )
        assertEquals("第二轮回答", chat.messages.last().content)

        val secondRequest = aiClient.requests.last().messages
        // system + 第一轮 user/assistant + 第二轮 user
        assertEquals(4, secondRequest.size)
        assertEquals("system", secondRequest[0].role)
        assertEquals("第一轮回答", secondRequest[2].content)
        assertEquals("第二问", secondRequest[3].content)
    }

    // ---------- 停止 / 出错 / 重试 ----------

    @Test
    fun stopAi_keepsReceivedContent_andEndsStreaming() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        enterQuiz(viewModel)
        viewModel.openAiChat()

        aiClient.scripts += {
            emit(AiStreamEvent.Delta("已经收到的内容"))
            awaitCancellation()
        }
        viewModel.askAi("给我一点提示")
        runCurrent()
        assertTrue(chatOf(viewModel)!!.streaming)

        viewModel.stopAi()
        advanceUntilIdle()

        val chat = chatOf(viewModel)!!
        assertFalse(chat.streaming)
        assertNull(chat.error)
        assertEquals(2, chat.messages.size)
        assertEquals("已经收到的内容", chat.messages[1].content)

        // 再点一次停止没有副作用
        viewModel.stopAi()
        assertFalse(chatOf(viewModel)!!.streaming)
    }

    @Test
    fun streamError_removesEmptyPlaceholder_andRetryResendsSameRequest() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        enterQuiz(viewModel)
        viewModel.openAiChat()

        aiClient.scripts += FakeQuizAiClient.failing(message = "AI 服务暂时不可用（502）：上游超时")
        viewModel.askAi("完整讲解这道题")
        advanceUntilIdle()

        var chat = chatOf(viewModel)!!
        assertFalse(chat.streaming)
        assertEquals("AI 服务暂时不可用（502）：上游超时", chat.error)
        assertTrue(chat.canRetry)
        // 空的助手占位被移除，只剩用户提问
        assertEquals(1, chat.messages.size)
        assertEquals("user", chat.messages.single().role)

        // 重试：用同样的消息重新请求，成功后错误消失
        aiClient.scripts += FakeQuizAiClient.replying("这次成功了")
        viewModel.retryAi()
        advanceUntilIdle()

        chat = chatOf(viewModel)!!
        assertFalse(chat.streaming)
        assertNull(chat.error)
        assertEquals(listOf("user", "assistant"), chat.messages.map { it.role })
        assertEquals("这次成功了", chat.messages[1].content)
        assertEquals(2, aiClient.requests.size)
        assertEquals(aiClient.requests[0].messages, aiClient.requests[1].messages)
    }

    @Test
    fun streamError_withPartialContent_keepsIt_andRetryDropsIt() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        enterQuiz(viewModel)
        viewModel.openAiChat()

        aiClient.scripts += FakeQuizAiClient.failing("说了一半", message = "网络中断：连接被关闭")
        viewModel.askAi("讲解一下")
        advanceUntilIdle()

        var chat = chatOf(viewModel)!!
        assertEquals("网络中断：连接被关闭", chat.error)
        assertEquals(2, chat.messages.size)
        assertEquals("说了一半", chat.messages[1].content)
        assertTrue(chat.canRetry)

        aiClient.scripts += FakeQuizAiClient.replying("重新完整回答")
        viewModel.retryAi()
        advanceUntilIdle()

        chat = chatOf(viewModel)!!
        assertNull(chat.error)
        assertEquals(2, chat.messages.size)
        assertEquals("重新完整回答", chat.messages[1].content)
        // 重试请求里不再包含上次半截的助手回复
        val retryMessages = aiClient.requests.last().messages
        assertEquals(listOf("system", "user"), retryMessages.map { it.role })
    }

    // ---------- 对话历史（每题各自保留） ----------

    @Test
    fun conversationIsKeptPerQuestion_inMemory() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        enterQuiz(viewModel)

        // 第 1 题问一轮
        viewModel.openAiChat()
        aiClient.scripts += FakeQuizAiClient.replying("第 1 题的回答")
        viewModel.askAi("讲讲第 1 题")
        advanceUntilIdle()
        viewModel.closeAiChat()
        assertNull(chatOf(viewModel))

        // 再打开第 1 题：对话恢复
        viewModel.openAiChat()
        var chat = chatOf(viewModel)!!
        assertEquals(q1.id, chat.questionId)
        assertEquals(listOf("user", "assistant"), chat.messages.map { it.role })
        assertEquals("第 1 题的回答", chat.messages[1].content)
        viewModel.closeAiChat()

        // 切到第 2 题：是独立的空对话
        viewModel.goToQuestion(1)
        advanceUntilIdle()
        viewModel.openAiChat()
        chat = chatOf(viewModel)!!
        assertEquals(q2.id, chat.questionId)
        assertEquals("2025 年 · 第 2 题", chat.title)
        assertTrue(chat.messages.isEmpty())
        assertTrue(chat.systemPrompt.contains("关于栈的说法正确的是"))

        aiClient.scripts += FakeQuizAiClient.replying("第 2 题的回答")
        viewModel.askAi("讲讲第 2 题")
        advanceUntilIdle()
        viewModel.closeAiChat()

        // 回到第 1 题：仍然是第 1 题自己的对话
        viewModel.goToQuestion(0)
        advanceUntilIdle()
        viewModel.openAiChat()
        chat = chatOf(viewModel)!!
        assertEquals(q1.id, chat.questionId)
        assertEquals("第 1 题的回答", chat.messages.last().content)

        // 新对话：清空当前题（第 1 题），关闭再打开也不会恢复
        viewModel.clearAiChat()
        chat = chatOf(viewModel)!!
        assertTrue(chat.messages.isEmpty())
        assertNull(chat.error)
        viewModel.closeAiChat()
        viewModel.openAiChat()
        assertTrue(chatOf(viewModel)!!.messages.isEmpty())
        viewModel.closeAiChat()

        // 第 2 题的对话不受影响
        viewModel.goToQuestion(1)
        advanceUntilIdle()
        viewModel.openAiChat()
        assertEquals("第 2 题的回答", chatOf(viewModel)!!.messages.last().content)
    }

    @Test
    fun closeAiChat_whileStreaming_cancelsAndStoresPartialContent() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        enterQuiz(viewModel)
        viewModel.openAiChat()

        aiClient.scripts += {
            emit(AiStreamEvent.Delta("说到一半"))
            awaitCancellation()
        }
        viewModel.askAi("提示一下")
        runCurrent()
        assertTrue(chatOf(viewModel)!!.streaming)

        viewModel.closeAiChat()
        advanceUntilIdle()
        assertNull(chatOf(viewModel))

        viewModel.openAiChat()
        val chat = chatOf(viewModel)!!
        assertFalse(chat.streaming)
        assertNull(chat.error)
        assertEquals(2, chat.messages.size)
        assertEquals("说到一半", chat.messages.last().content)
    }

    @Test
    fun openAiChat_afterAnswering_refreshesPromptAndQuickPrompts() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        enterQuiz(viewModel)

        // 未作答时打开再关闭（没有对话，不留历史）
        viewModel.openAiChat()
        viewModel.closeAiChat()

        // 选 A（错误）并点确定
        viewModel.selectOption(0)
        viewModel.confirmAnswer()
        advanceUntilIdle()

        viewModel.openAiChat()
        val chat = chatOf(viewModel)!!
        assertTrue(chat.systemPrompt.contains("【学生作答】选了 A，回答错误"))
        assertEquals("我选的 A 为什么不对？", chat.quickPrompts.first())
    }

    @Test
    fun goHomeAndReset_closeAiChat() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        enterQuiz(viewModel)

        viewModel.openAiChat()
        assertNotNull(chatOf(viewModel))
        viewModel.goHome()
        assertNull(chatOf(viewModel))

        enterQuiz(viewModel)
        viewModel.openAiChat()
        assertNotNull(chatOf(viewModel))
        viewModel.resetProgress()
        assertNull(chatOf(viewModel))
    }

    // ---------- 设置与连接测试 ----------

    @Test
    fun testAiConnection_publishesTestingThenResult_andIgnoresDuplicateClicks() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        aiClient.checkResult = Result.success("连接成功（模拟模式 · 测试模型）")
        val draft = AiSettings(baseUrl = "http://192.168.1.5:8787", model = "", accessToken = "")
        viewModel.testAiConnection(draft)
        assertEquals(AiConnectionState.Testing, connectionOf(viewModel))
        // 测试中重复点击无效
        viewModel.testAiConnection(draft)
        advanceUntilIdle()
        assertEquals(AiConnectionState.Success("连接成功（模拟模式 · 测试模型）"), connectionOf(viewModel))
        assertEquals(1, aiClient.checkCalls)

        aiClient.checkResult = Result.failure(IllegalStateException("连接失败：Connection refused"))
        viewModel.testAiConnection(draft)
        advanceUntilIdle()
        assertEquals(AiConnectionState.Failure("连接失败：Connection refused"), connectionOf(viewModel))

        viewModel.resetAiConnection()
        assertEquals(AiConnectionState.Idle, connectionOf(viewModel))
    }

    @Test
    fun saveAiSettings_normalizesPersists_andIsUsedByLaterRequests() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        enterQuiz(viewModel)

        // 先测一次连接（产生结果），保存设置后结果被重置
        viewModel.testAiConnection(AiSettings())
        advanceUntilIdle()
        assertTrue(connectionOf(viewModel) is AiConnectionState.Success)

        viewModel.saveAiSettings(
            AiSettings(
                baseUrl = "  http://10.0.2.2:8787/  ",
                model = "  doubao-pro  ",
                accessToken = "  secret  ",
            ),
        )
        val expected = AiSettings(
            baseUrl = "http://10.0.2.2:8787",
            model = "doubao-pro",
            accessToken = "secret",
        )
        assertEquals(expected, settingsStore.saved)
        assertEquals(1, settingsStore.saveCount)
        assertEquals(expected, viewModel.aiSettings.value)
        assertEquals(AiConnectionState.Idle, connectionOf(viewModel))

        // 空地址回退到默认地址
        viewModel.saveAiSettings(AiSettings(baseUrl = "   ", model = "", accessToken = ""))
        assertEquals(AiSettings.DEFAULT_BASE_URL, settingsStore.saved.baseUrl)
        assertEquals(2, settingsStore.saveCount)

        // 后续对话使用最新保存的设置
        viewModel.saveAiSettings(AiSettings(baseUrl = "http://10.0.2.2:9000", model = "m2", accessToken = "t2"))
        viewModel.openAiChat()
        viewModel.askAi("你好")
        advanceUntilIdle()
        val request = aiClient.requests.single()
        assertEquals(AiSettings("http://10.0.2.2:9000", "m2", "t2"), request.settings)
    }

    @Test
    fun initialSettings_areLoadedFromStore() = runTest(dispatcher) {
        settingsStore = InMemoryAiSettingsStore(
            AiSettings(baseUrl = "https://ai.example.com", model = "m", accessToken = "t"),
        )
        val viewModel = createViewModel()
        assertEquals(AiSettings("https://ai.example.com", "m", "t"), viewModel.aiSettings.value)
    }
}
