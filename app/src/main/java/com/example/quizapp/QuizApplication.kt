package com.example.quizapp

import android.app.Application
import com.example.quizapp.ai.AiSettingsStore
import com.example.quizapp.ai.HttpQuizAiClient
import com.example.quizapp.ai.QuizAiClient
import com.example.quizapp.ai.SharedPrefsAiSettingsStore
import com.example.quizapp.data.DefaultQuizRepository
import com.example.quizapp.data.QuizRepository
import com.example.quizapp.data.db.QuizDatabase
import com.example.quizapp.remote.BackendSessionStore
import com.example.quizapp.remote.HttpQuizBackendClient
import com.example.quizapp.remote.QuizBackendClient
import com.example.quizapp.remote.SharedPrefsBackendSessionStore

/**
 * 手动依赖容器（依赖还少，暂不引入 Hilt）：
 * - Room 数据库 → 题库仓库
 * - AI 设置（SharedPreferences）+ HTTP 流式客户端（只连自建后端代理，不持有模型 API Key）
 * - 后端账号（SharedPreferences `quiz_backend` + HttpQuizBackendClient，连自建 Spring Boot 后端 8080）
 */
class QuizApplication : Application() {

    private val database: QuizDatabase by lazy { QuizDatabase.getInstance(this) }

    val repository: QuizRepository by lazy {
        DefaultQuizRepository(
            dao = database.quizDao(),
            assets = assets,
            prefs = getSharedPreferences("quiz_bank", MODE_PRIVATE),
        )
    }

    val aiSettingsStore: AiSettingsStore by lazy {
        SharedPrefsAiSettingsStore(
            getSharedPreferences(SharedPrefsAiSettingsStore.PREFS_NAME, MODE_PRIVATE),
        )
    }

    val aiClient: QuizAiClient by lazy { HttpQuizAiClient() }

    val backendSessionStore: BackendSessionStore by lazy {
        SharedPrefsBackendSessionStore(
            getSharedPreferences(SharedPrefsBackendSessionStore.PREFS_NAME, MODE_PRIVATE),
        )
    }

    val backendClient: QuizBackendClient by lazy { HttpQuizBackendClient() }
}
