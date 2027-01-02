package com.example.quizapp.remote

import android.content.SharedPreferences

/** 用户登录会话的读写入口（接口化便于单元测试用内存实现） */
interface BackendSessionStore {
    /** 当前登录会话；未登录（没有 token）返回 null */
    fun load(): BackendSession?

    /** 上次使用的后端地址（没有则返回默认地址） */
    fun loadBaseUrl(): String

    /** 保存登录会话（token / 昵称 / 后端地址） */
    fun save(session: BackendSession)

    /** 退出登录：只清 token 与昵称，保留后端地址 */
    fun clear()
}

/**
 * 基于 SharedPreferences 的实现：文件 `quiz_backend`，token 存在 key `backend_jwt`。
 * 与 AI 设置（`quiz_ai`）分开存，避免「用户登录态」和「AI 访问口令」互相覆盖。
 */
class SharedPrefsBackendSessionStore(private val prefs: SharedPreferences) : BackendSessionStore {

    override fun load(): BackendSession? {
        val token = prefs.getString(KEY_TOKEN, null).orEmpty()
        if (token.isBlank()) return null
        return BackendSession(
            token = token,
            nickname = prefs.getString(KEY_NICKNAME, null)?.takeIf { it.isNotBlank() },
            baseUrl = loadBaseUrl(),
        )
    }

    override fun loadBaseUrl(): String =
        prefs.getString(KEY_BASE_URL, null).orEmpty().ifBlank { DEFAULT_BACKEND_BASE_URL }

    override fun save(session: BackendSession) {
        prefs.edit()
            .putString(KEY_TOKEN, session.token)
            .putString(KEY_NICKNAME, session.nickname)
            .putString(KEY_BASE_URL, normalizeBackendBaseUrl(session.baseUrl) ?: DEFAULT_BACKEND_BASE_URL)
            .apply()
    }

    override fun clear() {
        prefs.edit()
            .remove(KEY_TOKEN)
            .remove(KEY_NICKNAME)
            .apply()
    }

    companion object {
        const val PREFS_NAME = "quiz_backend"

        /** 用户登录 JWT 的 key（与 AI 访问口令 access_token 分开） */
        const val KEY_TOKEN = "backend_jwt"
        private const val KEY_NICKNAME = "backend_nickname"
        private const val KEY_BASE_URL = "backend_base_url"
    }
}
