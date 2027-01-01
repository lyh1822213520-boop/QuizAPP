package com.example.quizapp.ui.ai

import com.example.quizapp.ai.AiSettings
import com.example.quizapp.ai.ChatMessage

/**
 * 一次「问 AI」面板会话，对应刷题页的一道题。
 *
 * @param questionId 所针对的题目 id
 * @param title 题目标签（如「2025 年 · 第 1 题」）
 * @param systemPrompt 发给模型的 system 消息（含题干 / 选项 / 答案 / 作答情况），不在界面展示
 * @param quickPrompts 空会话时展示的快捷提问
 * @param messages 可见对话：user / assistant 消息；流式输出时最后一条 assistant 会不断追加内容
 * @param streaming 是否正在接收流式回复
 * @param error 本轮出错信息；为 null 表示没有错误
 */
data class AiChatUiState(
    val questionId: Long,
    val title: String,
    val systemPrompt: String,
    val quickPrompts: List<String> = emptyList(),
    val messages: List<ChatMessage> = emptyList(),
    val streaming: Boolean = false,
    val error: String? = null,
) {
    /** 是否显示「重试」：出错了、不在流式中，且至少有一条用户消息可以重发 */
    val canRetry: Boolean
        get() = !streaming && error != null && messages.any { it.role == ChatMessage.ROLE_USER }
}

/** 「AI 设置」里「测试连接」的状态 */
sealed interface AiConnectionState {
    data object Idle : AiConnectionState
    data object Testing : AiConnectionState
    data class Success(val message: String) : AiConnectionState
    data class Failure(val message: String) : AiConnectionState
}

/** 刷题页 AI 相关的全部界面状态 */
data class AiUiState(
    /** 非空表示「问 AI」面板打开中 */
    val chat: AiChatUiState? = null,
    val settings: AiSettings = AiSettings(),
    val connection: AiConnectionState = AiConnectionState.Idle,
)

/** 刷题页 AI 相关回调（打包传入，避免 [QuizScreen] 参数过多） */
data class AiCallbacks(
    /** 打开当前题的「问 AI」面板 */
    val onOpen: () -> Unit = {},
    /** 关闭面板（会停止生成并把对话留在内存里） */
    val onClose: () -> Unit = {},
    /** 发送一条提问 */
    val onAsk: (String) -> Unit = {},
    /** 停止生成（保留已收到的内容） */
    val onStop: () -> Unit = {},
    /** 出错后重发上一条提问 */
    val onRetry: () -> Unit = {},
    /** 清空当前题的对话，重新开始 */
    val onClear: () -> Unit = {},
    /** 保存 AI 设置（后端地址 / 模型 / 访问口令） */
    val onSaveSettings: (AiSettings) -> Unit = {},
    /** 按给定设置测试后端连通性（/health） */
    val onTestConnection: (AiSettings) -> Unit = {},
    /** 清除上一次测试连接的结果 */
    val onResetConnection: () -> Unit = {},
)
