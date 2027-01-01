package com.example.quizapp.ai

import android.content.SharedPreferences

/** AI 设置的读写入口（接口化便于单元测试用内存实现） */
interface AiSettingsStore {
    fun load(): AiSettings
    fun save(settings: AiSettings)
}

/** 基于 SharedPreferences 的实现（文件名 quiz_ai） */
class SharedPrefsAiSettingsStore(private val prefs: SharedPreferences) : AiSettingsStore {

    override fun load(): AiSettings = AiSettings(
        baseUrl = prefs.getString(KEY_BASE_URL, null).orEmpty().ifBlank { AiSettings.DEFAULT_BASE_URL },
        model = prefs.getString(KEY_MODEL, "").orEmpty(),
        accessToken = prefs.getString(KEY_ACCESS_TOKEN, "").orEmpty(),
    )

    override fun save(settings: AiSettings) {
        prefs.edit()
            .putString(KEY_BASE_URL, settings.baseUrl.trim().ifBlank { AiSettings.DEFAULT_BASE_URL })
            .putString(KEY_MODEL, settings.model.trim())
            .putString(KEY_ACCESS_TOKEN, settings.accessToken.trim())
            .apply()
    }

    companion object {
        const val PREFS_NAME = "quiz_ai"
        private const val KEY_BASE_URL = "base_url"
        private const val KEY_MODEL = "model"
        private const val KEY_ACCESS_TOKEN = "access_token"
    }
}
