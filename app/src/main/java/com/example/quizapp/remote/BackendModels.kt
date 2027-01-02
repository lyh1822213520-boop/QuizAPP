package com.example.quizapp.remote

/** 模拟器访问宿主机 localhost 的固定地址（backend/ 跑在 8080） */
const val DEFAULT_BACKEND_BASE_URL = "http://10.0.2.2:8080"

/**
 * 规整后端地址：去空白 / 末尾斜杠；没写协议时默认补 http://；空串返回 null。
 * 例："127.0.0.1:8080/" → "http://127.0.0.1:8080"
 */
fun normalizeBackendBaseUrl(raw: String): String? {
    val s = raw.trim().trimEnd('/')
    if (s.isEmpty()) return null
    return if (s.startsWith("http://", ignoreCase = true) || s.startsWith("https://", ignoreCase = true)) {
        s
    } else {
        "http://$s"
    }
}

/** `POST /api/user/login` 成功时 data 部分：`{token, nickname}` */
data class BackendLoginResult(
    val token: String,
    val nickname: String?,
)

/**
 * 已登录会话（存在 SharedPreferences `quiz_backend` 里，与 AI 的 `quiz_ai` 完全分开）。
 * 注意：token 是用户登录态（`Authorization: Bearer`），不要与 AI 代理的 `X-Access-Token` 混用。
 */
data class BackendSession(
    val token: String,
    val nickname: String?,
    val baseUrl: String,
)

/** 后端登录失败（服务端返回的业务错误或网络错误），message 为可直接展示的中文提示 */
class BackendException(message: String) : Exception(message)

/** 后端客户端接口：App 用 HTTP 实现，单元测试里替换为假实现 */
interface QuizBackendClient {
    /**
     * 登录：调用 `POST {baseUrl}/api/user/login`。
     * 成功返回 token 与昵称；失败（401 用户名或密码错误、40001 参数错误、5xx、网络异常等）
     * 抛出 [BackendException]，message 可直接展示给用户。
     */
    suspend fun login(baseUrl: String, username: String, password: String): BackendLoginResult
}
