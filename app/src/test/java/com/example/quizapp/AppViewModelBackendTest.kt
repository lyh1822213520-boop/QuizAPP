package com.example.quizapp

import com.example.quizapp.model.Question
import com.example.quizapp.model.Subjects
import com.example.quizapp.remote.BackendException
import com.example.quizapp.remote.BackendLoginResult
import com.example.quizapp.remote.BackendSession
import com.example.quizapp.ui.AppViewModel
import com.example.quizapp.ui.Screen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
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

/** 后端调试登录（ViewModel）与底部导航（刷题页 / 主页 / 子页面）的单元测试 */
@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModelBackendTest {

    private val dispatcher = StandardTestDispatcher()
    private lateinit var repository: FakeQuizRepository
    private lateinit var aiClient: FakeQuizAiClient
    private lateinit var aiSettingsStore: InMemoryAiSettingsStore
    private lateinit var backendClient: FakeQuizBackendClient
    private lateinit var backendSessionStore: InMemoryBackendSessionStore

    private val dsQ1 = Question(
        id = 202501L,
        year = 2025,
        number = 1,
        subject = Subjects.DATA_STRUCTURE,
        stem = "示例题干 2025-1",
        options = listOf("A", "B", "C", "D"),
        answerIndex = 1,
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        repository = FakeQuizRepository()
        repository.seed(dsQ1)
        aiClient = FakeQuizAiClient()
        aiSettingsStore = InMemoryAiSettingsStore()
        backendClient = FakeQuizBackendClient()
        backendSessionStore = InMemoryBackendSessionStore()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(): AppViewModel =
        AppViewModel(repository, aiClient, aiSettingsStore, backendClient, backendSessionStore)

    // ---------- 登录 ----------

    @Test
    fun loginBackend_success_savesSession_andSetsSuccessMessage() = runTest(dispatcher) {
        backendClient.result = Result.success(BackendLoginResult("jwt-abc.def.ghi", "小明"))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.loginBackend(" 127.0.0.1:8080/ ", " lyh_test ", "secret123")
        // 发起请求期间：loggingIn = true，弹窗按钮进入「登录中…」
        assertTrue(viewModel.backend.value.loggingIn)
        advanceUntilIdle()

        // 请求参数：地址规整（补 http://、去尾斜杠），用户名 trim，密码原样
        val request = backendClient.requests.single()
        assertEquals("http://127.0.0.1:8080", request.baseUrl)
        assertEquals("lyh_test", request.username)
        assertEquals("secret123", request.password)

        val state = viewModel.backend.value
        assertFalse(state.loggingIn)
        assertNull(state.error)
        assertEquals("登录成功：小明", state.message)
        assertEquals("http://127.0.0.1:8080", state.baseUrl)

        val session = state.session!!
        assertEquals("jwt-abc.def.ghi", session.token)
        assertEquals("小明", session.nickname)
        assertEquals("http://127.0.0.1:8080", session.baseUrl)
        // 会话已持久化（SharedPreferences quiz_backend）
        assertEquals(session, backendSessionStore.session)
        assertEquals(1, backendSessionStore.saveCount)

        // 成功提示消费后清空，避免返回首页重复弹 Snackbar
        viewModel.consumeBackendMessage()
        assertNull(viewModel.backend.value.message)
        // 会话仍在
        assertEquals("jwt-abc.def.ghi", viewModel.backend.value.session?.token)
    }

    @Test
    fun loginBackend_failure_showsError_andDoesNotSaveSession() = runTest(dispatcher) {
        backendClient.result = Result.failure(BackendException("用户名或密码错误"))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.loginBackend("http://10.0.2.2:8080", "lyh_test", "wrong123")
        advanceUntilIdle()

        val state = viewModel.backend.value
        assertFalse(state.loggingIn)
        assertEquals("用户名或密码错误", state.error)
        assertNull(state.session)
        assertNull(state.message)
        assertEquals(0, backendSessionStore.saveCount)
        assertNull(backendSessionStore.session)

        // 清错误后弹窗重开不再显示旧错误
        viewModel.clearBackendError()
        assertNull(viewModel.backend.value.error)
    }

    @Test
    fun loginBackend_nullNickname_successMessageWithoutColon() = runTest(dispatcher) {
        backendClient.result = Result.success(BackendLoginResult("jwt-only", null))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.loginBackend("http://10.0.2.2:8080", "lyh_test", "secret123")
        advanceUntilIdle()

        val state = viewModel.backend.value
        assertEquals("登录成功", state.message)
        assertNull(state.session?.nickname)
        assertEquals("jwt-only", state.session?.token)
    }

    @Test
    fun loginBackend_blankFields_rejectedLocally_withoutCallingBackend() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.loginBackend("   ", "lyh_test", "secret123")
        assertEquals("请填写后端地址", viewModel.backend.value.error)

        viewModel.loginBackend("http://10.0.2.2:8080", "   ", "secret123")
        assertEquals("请输入用户名", viewModel.backend.value.error)

        viewModel.loginBackend("http://10.0.2.2:8080", "lyh_test", "")
        assertEquals("请输入密码", viewModel.backend.value.error)

        advanceUntilIdle()
        assertTrue(backendClient.requests.isEmpty())
        assertFalse(viewModel.backend.value.loggingIn)
        assertNull(viewModel.backend.value.session)
    }

    @Test
    fun initialSession_isLoadedFromStore() = runTest(dispatcher) {
        val saved = BackendSession(
            token = "saved.jwt.token",
            nickname = "已登录用户",
            baseUrl = "http://192.168.1.10:8080",
        )
        backendSessionStore = InMemoryBackendSessionStore(initial = saved)
        val viewModel = createViewModel()
        advanceUntilIdle()

        assertEquals(saved, viewModel.backend.value.session)
        assertEquals("http://192.168.1.10:8080", viewModel.backend.value.baseUrl)
        assertNull(viewModel.backend.value.message)
        assertNull(viewModel.backend.value.error)
    }

    @Test
    fun logoutBackend_clearsSessionButKeepsBaseUrl() = runTest(dispatcher) {
        val saved = BackendSession("saved.jwt", "小明", "http://127.0.0.1:8080")
        backendSessionStore = InMemoryBackendSessionStore(initial = saved)
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.logoutBackend()

        assertNull(viewModel.backend.value.session)
        assertNull(backendSessionStore.session)
        assertEquals(1, backendSessionStore.clearCount)
        // 后端地址保留，下次登录不用重填
        assertEquals("http://127.0.0.1:8080", viewModel.backend.value.baseUrl)
        assertNull(viewModel.backend.value.error)
    }

    // ---------- 底部 Dock：刷题页（408 真题）/ 主页（登录）/ 子页面 ----------

    @Test
    fun initialScreen_isPractice_andDockTabsSwitchBetweenPracticeAndHome() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        // 启动默认在「刷题」页（原来的 408 统考真题界面）
        assertEquals(Screen.Practice, viewModel.screen.value)

        // Dock 点「主页」→ 主页（只放登录）
        viewModel.goHome()
        assertEquals(Screen.Home, viewModel.screen.value)

        // Dock 点「刷题」→ 回到刷题页
        viewModel.goPractice()
        assertEquals(Screen.Practice, viewModel.screen.value)
    }

    @Test
    fun quizSession_exitOrDockHome_returnsToPracticeOrHome() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()
        assertEquals(Screen.Quiz, viewModel.screen.value)
        assertEquals(Subjects.DATA_STRUCTURE, viewModel.sessionTitle.value)

        // 会话里点「退出」/ Dock「刷题」→ 回到刷题页（408 真题主页面）
        viewModel.goPractice()
        assertEquals(Screen.Practice, viewModel.screen.value)

        // 再进会话，点 Dock「主页」→ 主页（登录）
        viewModel.openSubject(Subjects.DATA_STRUCTURE)
        advanceUntilIdle()
        assertEquals(Screen.Quiz, viewModel.screen.value)
        viewModel.goHome()
        assertEquals(Screen.Home, viewModel.screen.value)
    }

    @Test
    fun listScreens_dockQuizBackToPractice() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.openWrongBook()
        assertEquals(Screen.WrongBook, viewModel.screen.value)
        viewModel.goPractice()
        assertEquals(Screen.Practice, viewModel.screen.value)

        viewModel.openFavorites()
        assertEquals(Screen.Favorites, viewModel.screen.value)
        viewModel.goPractice()
        assertEquals(Screen.Practice, viewModel.screen.value)
    }
}
