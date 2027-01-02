package com.example.quizapp

import com.example.quizapp.remote.BackendLoginResult
import com.example.quizapp.remote.BackendSession
import com.example.quizapp.remote.BackendSessionStore
import com.example.quizapp.remote.DEFAULT_BACKEND_BASE_URL
import com.example.quizapp.remote.QuizBackendClient

/** 测试用内存版后端会话存储（对应 SharedPreferences quiz_backend） */
class InMemoryBackendSessionStore(
    initial: BackendSession? = null,
    initialBaseUrl: String = initial?.baseUrl ?: DEFAULT_BACKEND_BASE_URL,
) : BackendSessionStore {
    var session: BackendSession? = initial
        private set
    var baseUrl: String = initialBaseUrl
        private set
    var saveCount: Int = 0
        private set
    var clearCount: Int = 0
        private set

    override fun load(): BackendSession? = session

    override fun loadBaseUrl(): String = baseUrl

    override fun save(session: BackendSession) {
        this.session = session
        this.baseUrl = session.baseUrl
        saveCount++
    }

    override fun clear() {
        session = null
        clearCount++
    }
}

/** 可编排的假后端客户端：记录每次登录请求的参数，按 [result] 返回成功或失败 */
class FakeQuizBackendClient : QuizBackendClient {

    data class Request(val baseUrl: String, val username: String, val password: String)

    val requests = mutableListOf<Request>()

    var result: Result<BackendLoginResult> =
        Result.success(BackendLoginResult(token = "test.jwt.token", nickname = "小明"))

    override suspend fun login(baseUrl: String, username: String, password: String): BackendLoginResult {
        requests += Request(baseUrl, username, password)
        return result.getOrThrow()
    }
}
