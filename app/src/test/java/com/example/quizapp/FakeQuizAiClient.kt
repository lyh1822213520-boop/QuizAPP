package com.example.quizapp

import com.example.quizapp.ai.AiSettings
import com.example.quizapp.ai.AiSettingsStore
import com.example.quizapp.ai.AiStreamEvent
import com.example.quizapp.ai.ChatMessage
import com.example.quizapp.ai.QuizAiClient
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow

/** 测试用内存版 AI 设置存储 */
class InMemoryAiSettingsStore(initial: AiSettings = AiSettings()) : AiSettingsStore {
    var saved: AiSettings = initial
        private set
    var saveCount: Int = 0
        private set

    override fun load(): AiSettings = saved

    override fun save(settings: AiSettings) {
        saved = settings
        saveCount++
    }
}

/**
 * 可编排的假 AI 客户端：
 * - [requests] 记录每次 stream 收到的设置与消息（含 system prompt）
 * - [scripts] 按顺序为每次 stream 提供流式脚本；脚本用完时默认回一句「好的」并结束
 * - 可用 [started] 等待流开始、用挂起的脚本测试「停止生成」
 */
class FakeQuizAiClient : QuizAiClient {

    data class Request(val settings: AiSettings, val messages: List<ChatMessage>)

    val requests = mutableListOf<Request>()
    val scripts = ArrayDeque<suspend FlowCollector<AiStreamEvent>.() -> Unit>()

    var checkResult: Result<String> = Result.success("连接成功（模拟模式 · 测试模型）")
    var checkCalls = 0
        private set

    override fun stream(settings: AiSettings, messages: List<ChatMessage>): Flow<AiStreamEvent> = flow {
        requests += Request(settings, messages)
        val script = scripts.removeFirstOrNull()
        if (script != null) {
            script()
        } else {
            emit(AiStreamEvent.Delta("好的"))
            emit(AiStreamEvent.Done)
        }
    }

    override suspend fun checkConnection(settings: AiSettings): Result<String> {
        checkCalls++
        return checkResult
    }

    companion object {
        /** 常用脚本：依次输出若干段增量，然后正常结束 */
        fun replying(vararg deltas: String): suspend FlowCollector<AiStreamEvent>.() -> Unit = {
            deltas.forEach { emit(AiStreamEvent.Delta(it)) }
            emit(AiStreamEvent.Done)
        }

        /** 常用脚本：输出若干段增量后报错 */
        fun failing(vararg deltas: String, message: String): suspend FlowCollector<AiStreamEvent>.() -> Unit = {
            deltas.forEach { emit(AiStreamEvent.Delta(it)) }
            emit(AiStreamEvent.Error(message))
        }
    }
}
