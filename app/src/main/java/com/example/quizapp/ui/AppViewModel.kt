package com.example.quizapp.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.quizapp.ai.AiPromptBuilder
import com.example.quizapp.ai.AiSettings
import com.example.quizapp.ai.AiSettingsStore
import com.example.quizapp.ai.AiStreamEvent
import com.example.quizapp.ai.ChatMessage
import com.example.quizapp.ai.QuizAiClient
import com.example.quizapp.data.QuizRepository
import com.example.quizapp.model.Question
import com.example.quizapp.model.SubjectProgress
import com.example.quizapp.remote.BackendSession
import com.example.quizapp.remote.BackendSessionStore
import com.example.quizapp.remote.QuizBackendClient
import com.example.quizapp.remote.normalizeBackendBaseUrl
import com.example.quizapp.ui.ai.AiChatUiState
import com.example.quizapp.ui.ai.AiConnectionState
import com.example.quizapp.ui.quiz.QuestionAnswer
import com.example.quizapp.ui.quiz.QuizUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 页面路由。
 * - 底部 Dock 两个主 Tab：[Practice]（刷题页：408 统考真题主页面）与 [Home]（主页：目前只放后端登录）
 * - [Quiz]（刷题会话）、[WrongBook]、[Favorites] 属于「刷题」这一侧的子页面
 */
sealed interface Screen {
    data object Home : Screen
    data object Practice : Screen
    data object Quiz : Screen
    data object WrongBook : Screen
    data object Favorites : Screen
}

data class HomeUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val subjects: List<SubjectProgress> = emptyList(),
    val wrongCount: Int = 0,
    val favoriteCount: Int = 0,
) {
    val totalQuestions: Int get() = subjects.sumOf { it.total }
    val answeredQuestions: Int get() = subjects.sumOf { it.answered }
    val correctQuestions: Int get() = subjects.sumOf { it.correct }
    val accuracy: Int? get() = if (answeredQuestions == 0) null else correctQuestions * 100 / answeredQuestions
}

/**
 * 全 App 唯一的 ViewModel：
 * - 启动时把 assets/questions.json 导入 Room，并把各科目进度、错题数、收藏数以 Flow 形式暴露给首页
 * - 管理当前刷题会话（按科目 / 错题重做 / 收藏练习）
 * - 选中选项只改选择，点「确定」才判正误并写库；每道题的作答状态按题下标保存在会话里，
 *   因此可以自由跳题（滑动 / 抽屉）回看，已判过的题不会重复计分
 * - 每个练习入口记住上次停在哪道题，下次点开自动续做；练完一轮或点「重置」后从头开始
 * - 「问 AI」：为当前题维护一段流式对话（题干 / 选项 / 答案 / 作答情况拼进 system prompt），
 *   对话与设置都只存在内存 / SharedPreferences，不发任何 API Key
 * - 后端账号（调试）：登录 backend/ 的 /api/user/login 拿 JWT，存进 SharedPreferences(quiz_backend)
 */
class AppViewModel(
    private val repository: QuizRepository,
    private val aiClient: QuizAiClient,
    private val aiSettingsStore: AiSettingsStore,
    private val backendClient: QuizBackendClient,
    private val backendSessionStore: BackendSessionStore,
) : ViewModel() {

    private val _screen = MutableStateFlow<Screen>(Screen.Practice)
    val screen: StateFlow<Screen> = _screen.asStateFlow()

    private val _home = MutableStateFlow(HomeUiState())
    val home: StateFlow<HomeUiState> = _home.asStateFlow()

    private val _session = MutableStateFlow<QuizUiState?>(null)
    val session: StateFlow<QuizUiState?> = _session.asStateFlow()

    private val _sessionTitle = MutableStateFlow("")
    val sessionTitle: StateFlow<String> = _sessionTitle.asStateFlow()

    // ---------- 后端账号（调试登录） ----------

    private val _backend = MutableStateFlow(
        BackendUiState(
            session = backendSessionStore.load(),
            baseUrl = backendSessionStore.loadBaseUrl(),
        ),
    )

    /** 首页「后端账号（调试）」状态：当前会话 / 上次后端地址 / 登录中 / 错误 / 成功提示 */
    val backend: StateFlow<BackendUiState> = _backend.asStateFlow()

    val favoriteIds: StateFlow<Set<Long>> = repository.observeFavoriteIds()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val wrongQuestions: StateFlow<List<Question>> = repository.observeWrongQuestions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val favoriteQuestions: StateFlow<List<Question>> = repository.observeFavoriteQuestions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // ---------- 问 AI 状态 ----------

    private val _aiChat = MutableStateFlow<AiChatUiState?>(null)

    /** 当前打开的 AI 面板会话；null 表示面板关闭 */
    val aiChat: StateFlow<AiChatUiState?> = _aiChat.asStateFlow()

    private val _aiSettings = MutableStateFlow(aiSettingsStore.load())

    /** AI 设置（后端地址 / 模型 / 访问口令） */
    val aiSettings: StateFlow<AiSettings> = _aiSettings.asStateFlow()

    private val _aiConnection = MutableStateFlow<AiConnectionState>(AiConnectionState.Idle)

    /** 「测试连接」的状态 */
    val aiConnection: StateFlow<AiConnectionState> = _aiConnection.asStateFlow()

    private var aiJob: Job? = null

    /** 每道题保留最近一段对话（仅内存，最多 [MAX_AI_HISTORY] 题；退出 App 即清空） */
    private val aiHistory = LinkedHashMap<Long, List<ChatMessage>>()

    private var loadJob: Job? = null

    /** 当前刷题会话对应的入口 key（科目 / 错题重做 / 收藏练习） */
    private var sessionKey: String = ""

    /** 最近一次位置写入任务：开始新会话或重置前先等它落库，避免读到旧位置 */
    private var positionJob: Job? = null

    init {
        loadBank()
    }

    fun retryLoading() = loadBank()

    private fun loadBank() {
        _home.update { it.copy(loading = true, error = null) }
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            try {
                repository.ensureSeeded()
            } catch (e: Exception) {
                _home.update { it.copy(loading = false, error = e.message ?: "题库导入失败") }
                return@launch
            }
            combine(
                repository.observeSubjectProgress(),
                repository.observeWrongQuestions(),
                repository.observeFavoriteQuestions(),
            ) { subjects, wrong, favorites -> HomeSnapshot(subjects, wrong.size, favorites.size) }
                .collect { snap ->
                    _home.value = HomeUiState(
                        loading = false,
                        error = null,
                        subjects = snap.subjects,
                        wrongCount = snap.wrong,
                        favoriteCount = snap.favorites,
                    )
                }
        }
    }

    private data class HomeSnapshot(
        val subjects: List<SubjectProgress>,
        val wrong: Int,
        val favorites: Int,
    )

    // ---------- 导航 ----------

    fun openSubject(subject: String) =
        startSession(KEY_SUBJECT_PREFIX + subject, subject) { repository.questionsOfSubject(subject) }

    fun startWrongPractice() =
        startSession(KEY_WRONG, "错题重做") { repository.wrongQuestionsOnce() }

    fun startFavoritePractice() =
        startSession(KEY_FAVORITE, "收藏练习") { repository.favoriteQuestionsOnce() }

    fun openWrongBook() {
        _screen.value = Screen.WrongBook
    }

    fun openFavorites() {
        _screen.value = Screen.Favorites
    }

    /**
     * 底部 Dock 的「刷题」：回到刷题页（408 统考真题主页面）。
     * 在刷题会话里点会先记录续做位置、关闭 AI 面板；错题本 / 收藏页点会回到刷题页。
     */
    fun goPractice() = leaveQuiz(Screen.Practice)

    /** 底部 Dock 的「主页」（目前只放后端登录）；同样会先记录续做位置并关闭 AI 面板 */
    fun goHome() = leaveQuiz(Screen.Home)

    private fun leaveQuiz(target: Screen) {
        persistCurrentPosition()
        closeAiChatInternal()
        _aiConnection.value = AiConnectionState.Idle
        _screen.value = target
    }

    private fun startSession(key: String, title: String, loader: suspend () -> List<Question>) {
        viewModelScope.launch {
            val questions = try {
                loader()
            } catch (e: Exception) {
                emptyList()
            }
            if (questions.isEmpty()) return@launch

            // 等上一次退出时写的位置落库，再读取，避免刚退出又点进来时读到旧值
            positionJob?.join()
            val savedQuestionId = try {
                repository.lastPosition(key)
            } catch (e: Exception) {
                null
            }
            // 按题目 id 找续做位置；找不到（没记录 / 题目已移出错题本）就从头开始
            val resumeIndex = questions.indexOfFirst { it.id == savedQuestionId }.coerceAtLeast(0)

            // 恢复历史作答：未清除学习记录时，做过的题进入后直接显示上次的结果（红 / 绿）并锁定；
            // 想重新做可以点解析卡上的「重做本题」或结算页的「再刷一遍」
            val savedChoices = try {
                repository.lastChoices()
            } catch (e: Exception) {
                emptyMap()
            }
            val restoredAnswers = buildMap {
                questions.forEachIndexed { index, question ->
                    val chosen = savedChoices[question.id] ?: return@forEachIndexed
                    if (chosen in question.options.indices) {
                        put(
                            index,
                            QuestionAnswer(
                                selectedOption = chosen,
                                judged = true,
                                correct = chosen == question.answerIndex,
                            ),
                        )
                    }
                }
            }

            sessionKey = key
            _sessionTitle.value = title
            _session.value = QuizUiState(
                questions = questions,
                currentIndex = resumeIndex,
                answers = restoredAnswers,
            )
            _screen.value = Screen.Quiz
        }
    }

    // ---------- 答题 ----------

    /** 选中 / 改选当前题的选项：只记录选择，不判正误、不写库 */
    fun selectOption(index: Int) {
        val current = _session.value ?: return
        if (current.finished) return
        val question = current.currentQuestion
        if (index !in question.options.indices) return
        val answer = current.answerAt(current.currentIndex)
        if (answer.judged) return
        if (answer.selectedOption == index) return
        _session.value = current.copy(
            answers = current.answers + (current.currentIndex to answer.copy(selectedOption = index)),
        )
    }

    /** 点「确定」：锁定当前题的选择、判正误并写库 */
    fun confirmAnswer() {
        val current = _session.value ?: return
        if (current.finished) return
        val question = current.currentQuestion
        val answer = current.answerAt(current.currentIndex)
        if (answer.judged) return
        val selected = answer.selectedOption ?: return
        if (selected !in question.options.indices) return

        val correct = selected == question.answerIndex
        _session.value = current.copy(
            answers = current.answers + (
                current.currentIndex to answer.copy(judged = true, correct = correct)
                ),
        )
        viewModelScope.launch { repository.recordAnswer(question, selected) }
    }

    /**
     * 「下一题」按钮：只对当前这题已点过「确定」时生效。
     * 最后一题则进入结算页并清除本入口的续做位置；否则跳到下一题。
     */
    fun nextQuestion() {
        val current = _session.value ?: return
        if (current.finished || !current.answered) return
        if (current.isLastQuestion) {
            _session.value = current.copy(finished = true)
            clearPersistedPosition()
        } else {
            goToQuestion(current.currentIndex + 1)
        }
    }

    /**
     * 跳到指定题目（左右滑动或题目抽屉点击）。
     * 只改当前题号并把新位置记为续做位置；不要求已作答，也不影响各题已有的判定状态。
     */
    fun goToQuestion(index: Int) {
        val current = _session.value ?: return
        if (current.finished) return
        if (index !in current.questions.indices) return
        if (index == current.currentIndex) return
        _session.value = current.copy(currentIndex = index)
        persistPosition(current.questions[index].id)
    }

    /** 同一组题从头再刷一遍（清空本轮各题判定状态并清除续做位置） */
    fun restartSession() {
        val current = _session.value ?: return
        _session.value = QuizUiState(questions = current.questions)
        clearPersistedPosition()
    }

    /**
     * 重做当前题：只清掉本题在本轮会话里的作答状态（包括从历史记录恢复的红绿标记），允许重新选择；
     * 不会立刻改数据库——重新点「确定」后才覆盖保存的结果（错题重做答对会自动移出错题本）。
     */
    fun redoCurrentQuestion() {
        val current = _session.value ?: return
        if (current.finished) return
        val index = current.currentIndex
        if (!current.answerAt(index).judged) return
        _session.value = current.copy(answers = current.answers - index)
    }

    /** 收藏 / 取消收藏当前题 */
    fun toggleFavorite(questionId: Long) {
        viewModelScope.launch { repository.toggleFavorite(questionId) }
    }

    /** 清空全部学习进度：答题记录（含错题本、正确率）与续做位置；收藏保留 */
    fun resetProgress() {
        _session.value = null
        closeAiChatInternal()
        _aiConnection.value = AiConnectionState.Idle
        viewModelScope.launch {
            positionJob?.join()
            repository.resetProgress()
        }
    }

    // ---------- 问 AI ----------

    /**
     * 打开当前题的「问 AI」面板。
     * system prompt 与快捷提问按打开时的作答状态生成；同一题再次打开会恢复上次的对话（内存里保留）。
     */
    fun openAiChat() {
        if (_screen.value != Screen.Quiz) return
        val current = _session.value ?: return
        if (current.finished) return
        val question = current.currentQuestion
        if (_aiChat.value?.questionId == question.id) return

        closeAiChatInternal()
        val answer = current.currentAnswer
        _aiChat.value = AiChatUiState(
            questionId = question.id,
            title = "${question.year} 年 · 第 ${question.number} 题",
            systemPrompt = AiPromptBuilder.systemPrompt(
                question = question,
                selectedOption = answer.selectedOption,
                judged = answer.judged,
                correct = answer.correct,
            ),
            quickPrompts = AiPromptBuilder.quickPrompts(
                selectedOption = answer.selectedOption,
                judged = answer.judged,
                correct = answer.correct,
            ),
            messages = aiHistory[question.id].orEmpty(),
        )
    }

    /** 关闭面板：停止正在进行的生成，并把当前对话存进内存（下次打开同一题还能接着聊） */
    fun closeAiChat() {
        closeAiChatInternal()
        _aiConnection.value = AiConnectionState.Idle
    }

    /** 发送一条提问（流式追加助手回复） */
    fun askAi(text: String) {
        val prompt = text.trim()
        val chat = _aiChat.value ?: return
        if (prompt.isEmpty() || chat.streaming) return

        val withUser = chat.messages + ChatMessage.user(prompt)
        _aiChat.value = chat.copy(
            messages = withUser + ChatMessage.assistant(""),
            streaming = true,
            error = null,
        )
        streamAiReply(chat.questionId, chat.systemPrompt, withUser)
    }

    /** 停止生成：保留已经收到的内容 */
    fun stopAi() {
        val chat = _aiChat.value ?: return
        if (!chat.streaming) return
        cancelAiJob()
        _aiChat.value = chat.copy(
            messages = dropEmptyTrailingAssistant(chat.messages),
            streaming = false,
            error = null,
        )
    }

    /** 出错后重试：丢弃失败的助手回复，用最后一条用户消息重新发送 */
    fun retryAi() {
        val chat = _aiChat.value ?: return
        if (chat.streaming) return
        val lastUserIndex = chat.messages.indexOfLast { it.role == ChatMessage.ROLE_USER }
        if (lastUserIndex < 0) return

        val lastPrompt = chat.messages[lastUserIndex].content
        val history = chat.messages.take(lastUserIndex)
        val withUser = history + ChatMessage.user(lastPrompt)
        _aiChat.value = chat.copy(
            messages = withUser + ChatMessage.assistant(""),
            streaming = true,
            error = null,
        )
        streamAiReply(chat.questionId, chat.systemPrompt, withUser)
    }

    /** 清空当前题的对话（不影响设置，也不影响其它题的对话） */
    fun clearAiChat() {
        val chat = _aiChat.value ?: return
        cancelAiJob()
        aiHistory.remove(chat.questionId)
        _aiChat.value = chat.copy(messages = emptyList(), streaming = false, error = null)
    }

    /** 保存 AI 设置（后端地址 / 模型 / 访问口令）并重置连接测试结果 */
    fun saveAiSettings(settings: AiSettings) {
        val normalized = normalizeSettings(settings)
        aiSettingsStore.save(normalized)
        _aiSettings.value = normalized
        _aiConnection.value = AiConnectionState.Idle
    }

    /** 用给定（可能尚未保存的）设置请求后端 /health，结果写入 [AiConnectionState] */
    fun testAiConnection(settings: AiSettings) {
        if (_aiConnection.value == AiConnectionState.Testing) return
        _aiConnection.value = AiConnectionState.Testing
        val candidate = normalizeSettings(settings)
        viewModelScope.launch {
            val result = aiClient.checkConnection(candidate)
            _aiConnection.value = result.fold(
                onSuccess = { AiConnectionState.Success(it) },
                onFailure = { AiConnectionState.Failure(it.message ?: "连接失败") },
            )
        }
    }

    fun resetAiConnection() {
        if (_aiConnection.value != AiConnectionState.Testing) {
            _aiConnection.value = AiConnectionState.Idle
        }
    }

    private fun streamAiReply(questionId: Long, systemPrompt: String, visible: List<ChatMessage>) {
        val request = listOf(ChatMessage.system(systemPrompt)) +
            visible.filter { it.content.isNotEmpty() }
        val settings = _aiSettings.value

        cancelAiJob()
        aiJob = viewModelScope.launch {
            try {
                aiClient.stream(settings, request).collect { event ->
                    val chat = _aiChat.value
                    if (chat == null || chat.questionId != questionId || !chat.streaming) return@collect
                    when (event) {
                        is AiStreamEvent.Delta -> _aiChat.value = chat.copy(
                            messages = appendToLastAssistant(chat.messages, event.text),
                        )

                        AiStreamEvent.Done -> _aiChat.value = chat.copy(streaming = false, error = null)

                        is AiStreamEvent.Error -> _aiChat.value = failAiChat(chat, event.message)
                    }
                }
                // 流结束了但没收到 Done（例如测试用的假实现只发 Delta）
                val chat = _aiChat.value
                if (chat != null && chat.questionId == questionId && chat.streaming) {
                    _aiChat.value = chat.copy(streaming = false)
                }
            } catch (e: CancellationException) {
                throw e
            }
        }
    }

    private fun appendToLastAssistant(messages: List<ChatMessage>, delta: String): List<ChatMessage> {
        val last = messages.lastOrNull()
        return if (last != null && last.role == ChatMessage.ROLE_ASSISTANT) {
            messages.dropLast(1) + last.copy(content = last.content + delta)
        } else {
            messages + ChatMessage.assistant(delta)
        }
    }

    private fun failAiChat(chat: AiChatUiState, message: String): AiChatUiState =
        chat.copy(
            messages = dropEmptyTrailingAssistant(chat.messages),
            streaming = false,
            error = message.ifBlank { "AI 服务出错了，请稍后重试" },
        )

    private fun dropEmptyTrailingAssistant(messages: List<ChatMessage>): List<ChatMessage> {
        val last = messages.lastOrNull()
        return if (last != null && last.role == ChatMessage.ROLE_ASSISTANT && last.content.isEmpty()) {
            messages.dropLast(1)
        } else {
            messages
        }
    }

    private fun closeAiChatInternal() {
        stashAiHistory()
        cancelAiJob()
        if (_aiChat.value != null) _aiChat.value = null
    }

    /** 把面板里的对话（去掉空的助手占位）存进内存历史，按题目 id 保留最近 30 题 */
    private fun stashAiHistory() {
        val chat = _aiChat.value ?: return
        val visible = chat.messages.filterNot { it.role == ChatMessage.ROLE_ASSISTANT && it.content.isEmpty() }
        if (visible.isEmpty()) {
            aiHistory.remove(chat.questionId)
        } else {
            aiHistory.remove(chat.questionId)
            aiHistory[chat.questionId] = visible
            while (aiHistory.size > MAX_AI_HISTORY) {
                aiHistory.remove(aiHistory.keys.first())
            }
        }
    }

    private fun cancelAiJob() {
        aiJob?.cancel()
        aiJob = null
    }

    private fun normalizeSettings(settings: AiSettings): AiSettings = settings.copy(
        baseUrl = settings.baseUrl.trim().trimEnd('/').ifBlank { AiSettings.DEFAULT_BASE_URL },
        model = settings.model.trim(),
        accessToken = settings.accessToken.trim(),
    )

    // ---------- 后端账号（调试登录） ----------

    /**
     * 调用后端 `POST /api/user/login` 登录（W1 调试入口）。
     * 成功：JWT 与昵称写进 SharedPreferences（quiz_backend），首页显示「已登录」；
     * 失败：原因写进 [BackendUiState.error]，留在登录弹窗里展示。
     */
    fun loginBackend(baseUrl: String, username: String, password: String) {
        if (_backend.value.loggingIn) return
        val normalizedBase = normalizeBackendBaseUrl(baseUrl)
        val trimmedUser = username.trim()
        val invalid = when {
            normalizedBase == null -> "请填写后端地址"
            trimmedUser.isEmpty() -> "请输入用户名"
            password.isEmpty() -> "请输入密码"
            else -> null
        }
        if (invalid != null || normalizedBase == null) {
            _backend.update { it.copy(error = invalid ?: "请填写后端地址", message = null) }
            return
        }
        _backend.update {
            it.copy(baseUrl = normalizedBase, loggingIn = true, error = null, message = null)
        }
        viewModelScope.launch {
            try {
                val result = backendClient.login(normalizedBase, trimmedUser, password)
                val session = BackendSession(
                    token = result.token,
                    nickname = result.nickname,
                    baseUrl = normalizedBase,
                )
                backendSessionStore.save(session)
                _backend.value = _backend.value.copy(
                    session = session,
                    baseUrl = normalizedBase,
                    loggingIn = false,
                    error = null,
                    message = "登录成功" + (result.nickname?.let { "：$it" } ?: ""),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _backend.update {
                    it.copy(
                        loggingIn = false,
                        error = e.message?.ifBlank { null } ?: "登录失败，请稍后重试",
                    )
                }
            }
        }
    }

    /** 退出后端账号：清 token 与昵称（保留后端地址），不影响学习进度与 AI 设置 */
    fun logoutBackend() {
        backendSessionStore.clear()
        _backend.update { it.copy(session = null, error = null, message = null) }
    }

    /** 关闭登录弹窗时清掉旧的错误提示 */
    fun clearBackendError() {
        if (_backend.value.error != null) _backend.update { it.copy(error = null) }
    }

    /** 登录成功提示展示完后清空，避免返回首页时重复弹 Snackbar */
    fun consumeBackendMessage() {
        if (_backend.value.message != null) _backend.update { it.copy(message = null) }
    }

    // ---------- 续做位置 ----------

    /** 退出刷题页时，把当前题目记为该入口的续做位置 */
    private fun persistCurrentPosition() {
        val current = _session.value ?: return
        if (current.finished || sessionKey.isEmpty()) return
        persistPosition(current.currentQuestion.id)
    }

    private fun persistPosition(questionId: Long) {
        if (sessionKey.isEmpty()) return
        val key = sessionKey
        positionJob = viewModelScope.launch { repository.savePosition(key, questionId) }
    }

    private fun clearPersistedPosition() {
        if (sessionKey.isEmpty()) return
        val key = sessionKey
        positionJob = viewModelScope.launch { repository.clearPosition(key) }
    }

    companion object {
        private const val KEY_SUBJECT_PREFIX = "subject:"
        private const val KEY_WRONG = "wrong"
        private const val KEY_FAVORITE = "favorite"
        private const val MAX_AI_HISTORY = 30

        fun factory(
            repository: QuizRepository,
            aiClient: QuizAiClient,
            aiSettingsStore: AiSettingsStore,
            backendClient: QuizBackendClient,
            backendSessionStore: BackendSessionStore,
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                AppViewModel(repository, aiClient, aiSettingsStore, backendClient, backendSessionStore)
            }
        }
    }
}
