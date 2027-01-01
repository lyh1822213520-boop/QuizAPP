package com.example.quizapp.ai

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * 基于 [HttpURLConnection] 的 AI 客户端（不引入 OkHttp 等额外依赖）。
 *
 * - 对话：`POST {baseUrl}/api/chat`，按行读取 text/event-stream，逐段 emit [AiStreamEvent.Delta]
 * - 健康检查：`GET {baseUrl}/health`
 * - 取消（停止生成 / 关闭面板）时会主动断开连接，让阻塞的 readLine 立刻返回
 */
class HttpQuizAiClient(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : QuizAiClient {

    override fun stream(settings: AiSettings, messages: List<ChatMessage>): Flow<AiStreamEvent> = channelFlow {
        val base = normalizeBaseUrl(settings.baseUrl)
        if (base == null) {
            send(AiStreamEvent.Error("还没有配置后端地址，请点右上角「设置」填写。"))
            return@channelFlow
        }
        val body = buildChatBody(messages, settings.model).toByteArray(Charsets.UTF_8)
        val conn = try {
            openPost("$base/api/chat", settings, body)
        } catch (e: IOException) {
            send(AiStreamEvent.Error("无法连接到后端，请确认服务已启动且地址正确（${e.message ?: "连接失败"}）"))
            return@channelFlow
        }

        // 协程被取消时立刻断开连接，打断阻塞中的 readLine
        val disconnectWatcher = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                conn.disconnect()
            }
        }

        try {
            val code = try {
                conn.responseCode
            } catch (e: IOException) {
                if (isActive) {
                    send(AiStreamEvent.Error("无法连接到后端，请确认服务已启动且地址正确（${e.message ?: "连接失败"}）"))
                }
                return@channelFlow
            }
            if (code !in 200..299) {
                send(AiStreamEvent.Error(httpErrorMessage(code, readErrorBody(conn))))
                return@channelFlow
            }

            conn.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                while (isActive) {
                    val line = reader.readLine() ?: break
                    when (val event = SseParser.parseLine(line)) {
                        null -> Unit
                        is AiStreamEvent.Delta -> send(event)
                        is AiStreamEvent.Error -> {
                            send(event)
                            return@channelFlow
                        }
                        AiStreamEvent.Done -> {
                            send(AiStreamEvent.Done)
                            return@channelFlow
                        }
                    }
                }
            }
            // 服务端没发 [DONE] 就断了：保留已收到的内容，按正常结束处理
            if (isActive) send(AiStreamEvent.Done)
        } catch (e: IOException) {
            if (isActive) send(AiStreamEvent.Error("网络中断：${e.message ?: "连接被关闭"}"))
        } finally {
            disconnectWatcher.cancel()
            conn.disconnect()
        }
    }.flowOn(ioDispatcher)

    override suspend fun checkConnection(settings: AiSettings): Result<String> = withContext(ioDispatcher) {
        try {
            val base = normalizeBaseUrl(settings.baseUrl)
                ?: return@withContext Result.failure(IllegalArgumentException("请先填写后端地址"))
            val conn = (URL("$base/health").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CHECK_TIMEOUT_MS
                readTimeout = CHECK_TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
            }
            try {
                val code = conn.responseCode
                val text = if (code in 200..299) {
                    conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                } else {
                    readErrorBody(conn)
                }
                if (code !in 200..299) {
                    return@withContext Result.failure(IllegalStateException(httpErrorMessage(code, text)))
                }
                val obj = JSONObject(text)
                if (!obj.optBoolean("ok", false)) {
                    return@withContext Result.failure(IllegalStateException("后端健康检查未通过"))
                }
                val mode = if (obj.optBoolean("mock", false)) "模拟模式" else "真实模型"
                val model = obj.optString("model").takeIf { it.isNotBlank() }
                val auth = if (obj.optBoolean("authRequired", false)) " · 服务端要求访问口令" else ""
                val detail = if (model != null) "$mode · $model" else mode
                Result.success("连接成功（$detail$auth）")
            } finally {
                conn.disconnect()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException("连接失败：${e.message ?: "请检查后端地址与网络"}", e))
        }
    }

    private fun openPost(url: String, settings: AiSettings, body: ByteArray): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.setRequestProperty("Accept", "text/event-stream")
            if (settings.accessToken.isNotBlank()) {
                conn.setRequestProperty("X-Access-Token", settings.accessToken.trim())
            }
            conn.outputStream.use { it.write(body) }
            return conn
        } catch (e: IOException) {
            conn.disconnect()
            throw e
        }
    }

    private fun readErrorBody(conn: HttpURLConnection): String = try {
        conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
    } catch (e: IOException) {
        ""
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 90_000
        private const val CHECK_TIMEOUT_MS = 8_000

        /** 规整后端地址：去空白 / 末尾斜杠，没写协议时默认补 http://；空串返回 null */
        fun normalizeBaseUrl(raw: String): String? {
            val s = raw.trim().trimEnd('/')
            if (s.isEmpty()) return null
            return if (s.startsWith("http://", ignoreCase = true) || s.startsWith("https://", ignoreCase = true)) {
                s
            } else {
                "http://$s"
            }
        }

        /** 组装 /api/chat 请求体：{ "messages": [...], "model"?: "..." } */
        fun buildChatBody(messages: List<ChatMessage>, model: String): String {
            val array = JSONArray()
            for (message in messages) {
                array.put(JSONObject().put("role", message.role).put("content", message.content))
            }
            val body = JSONObject().put("messages", array)
            if (model.isNotBlank()) body.put("model", model.trim())
            return body.toString()
        }

        /** 把 HTTP 错误码 + 响应体转成给用户看的一句话 */
        fun httpErrorMessage(code: Int, body: String): String {
            val prefix = when (code) {
                401, 403 -> "访问被拒绝（$code）"
                404 -> "接口不存在（404），请检查后端地址"
                429 -> "请求太频繁（429），请稍后再试"
                in 500..599 -> "AI 服务暂时不可用（$code）"
                else -> "请求失败（$code）"
            }
            val serverMessage = extractServerMessage(body)
            return if (serverMessage.isNullOrBlank()) prefix else "$prefix：$serverMessage"
        }

        internal fun extractServerMessage(body: String): String? {
            if (body.isBlank()) return null
            return try {
                val obj = JSONObject(body)
                val errorObject = obj.optJSONObject("error")
                when {
                    errorObject != null -> errorObject.optString("message").takeIf { it.isNotBlank() }
                    !obj.isNull("error") -> obj.optString("error").takeIf { it.isNotBlank() }
                    else -> null
                }
            } catch (e: Exception) {
                body.trim().take(120).takeIf { it.isNotBlank() }
            }
        }
    }
}
