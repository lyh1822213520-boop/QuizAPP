package com.example.quizapp.ai

import org.json.JSONObject

/**
 * 解析后端代理返回的 SSE 行（OpenAI 兼容的 chat.completion.chunk 格式）：
 *
 * ```
 * data: {"choices":[{"delta":{"content":"先看"}}]}
 * data: [DONE]
 * data: {"error":{"message":"访问口令不正确"}}
 * ```
 *
 * 空行、`event:` / `id:` 注释行以及无法解析的行统一返回 null（直接忽略，不中断流）。
 */
object SseParser {

    /** 解析一行 SSE 文本；不是有效事件时返回 null */
    fun parseLine(line: String): AiStreamEvent? {
        val trimmed = line.trim()
        if (!trimmed.startsWith("data:")) return null
        val payload = trimmed.removePrefix("data:").trim()
        if (payload.isEmpty()) return null
        if (payload == "[DONE]") return AiStreamEvent.Done
        return parsePayload(payload)
    }

    /** 解析一个 data 负载（JSON 文本） */
    fun parsePayload(payload: String): AiStreamEvent? {
        val obj = try {
            JSONObject(payload)
        } catch (e: Exception) {
            return null
        }

        // 服务端 / 上游的错误事件：{"error":{"message":"..."}} 或 {"error":"..."}
        val errorObject = obj.optJSONObject("error")
        if (errorObject != null) {
            val message = errorObject.optString("message").trim()
            return AiStreamEvent.Error(message.ifBlank { "AI 服务返回了错误" })
        }
        if (!obj.isNull("error")) {
            val message = obj.optString("error").trim()
            if (message.isNotBlank()) return AiStreamEvent.Error(message)
        }

        val choices = obj.optJSONArray("choices") ?: return null
        val delta = choices.optJSONObject(0)?.optJSONObject("delta") ?: return null
        // delta.content 可能是 null（例如只带 role 的首块）或非字符串，统一跳过
        if (delta.isNull("content")) return null
        val content = delta.opt("content") as? String ?: return null
        return if (content.isEmpty()) null else AiStreamEvent.Delta(content)
    }
}
