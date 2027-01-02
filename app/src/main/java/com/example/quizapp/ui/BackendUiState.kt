package com.example.quizapp.ui

import com.example.quizapp.remote.BackendSession
import com.example.quizapp.remote.DEFAULT_BACKEND_BASE_URL

/**
 * 首页「后端账号（调试）」区的状态：登录会话 + 登录过程状态。
 * token 持久化在 SharedPreferences(`quiz_backend`)，这里只负责界面展示。
 */
data class BackendUiState(
    /** 当前登录会话；null 表示未登录 */
    val session: BackendSession? = null,
    /** 登录弹窗里默认带出的后端地址（上次用过的或默认 10.0.2.2:8080） */
    val baseUrl: String = DEFAULT_BACKEND_BASE_URL,
    /** 正在请求登录接口 */
    val loggingIn: Boolean = false,
    /** 登录失败原因（展示在弹窗里） */
    val error: String? = null,
    /** 登录成功提示（首页 Snackbar 展示一次后清空） */
    val message: String? = null,
)
