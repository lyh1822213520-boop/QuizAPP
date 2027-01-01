package com.example.quizapp.ai

import kotlinx.coroutines.flow.Flow

/** 一条对话消息（与 OpenAI / 方舟 chat/completions 的 messages 结构一致） */
data class ChatMessage(val role: String, val content: String) {
    companion object {
        const val ROLE_SYSTEM = "system"
        const val ROLE_USER = "user"
        const val ROLE_ASSISTANT = "assistant"

        fun system(content: String) = ChatMessage(ROLE_SYSTEM, content)
        fun user(content: String) = ChatMessage(ROLE_USER, content)
        fun assistant(content: String) = ChatMessage(ROLE_ASSISTANT, content)
    }
}

/**
 * App 端 AI 设置（保存在 SharedPreferences，可在刷题页「问 AI → 设置」里随时修改）。
 * 注意：这里不保存任何模型 API Key，Key 只放在后端代理服务的环境变量里。
 */
data class AiSettings(
    /** 后端代理地址，如 http://10.0.2.2:8787（模拟器访问宿主机）或 https://ai.example.com */
    val baseUrl: String = DEFAULT_BASE_URL,
    /** 模型覆盖；留空表示用服务端默认模型 */
    val model: String = "",
    /** 可选访问口令，对应服务端的 ACCESS_TOKEN */
    val accessToken: String = "",
) {
    companion object {
        /** Android 模拟器访问宿主机 localhost 的固定地址 */
        const val DEFAULT_BASE_URL = "http://10.0.2.2:8787"
    }
}

/** AI 流式回复事件 */
sealed interface AiStreamEvent {
    /** 一段新增的回复文本 */
    data class Delta(val text: String) : AiStreamEvent

    /** 本轮回复正常结束 */
    data object Done : AiStreamEvent

    /** 本轮出错（网络失败、服务端报错、访问口令错误等） */
    data class Error(val message: String) : AiStreamEvent
}

/** AI 客户端接口：App 用 Http 实现，单元测试里替换为假实现 */
interface QuizAiClient {
    /** 发起一次流式对话，依次产出 [AiStreamEvent.Delta]，最后以 [AiStreamEvent.Done] 或 [AiStreamEvent.Error] 结束 */
    fun stream(settings: AiSettings, messages: List<ChatMessage>): Flow<AiStreamEvent>

    /** 请求后端 /health，成功时返回一句可展示的结果描述 */
    suspend fun checkConnection(settings: AiSettings): Result<String>
}
