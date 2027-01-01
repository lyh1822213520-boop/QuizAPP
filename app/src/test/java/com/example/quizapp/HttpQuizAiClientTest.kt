package com.example.quizapp

import com.example.quizapp.ai.AiSettings
import com.example.quizapp.ai.AiStreamEvent
import com.example.quizapp.ai.ChatMessage
import com.example.quizapp.ai.HttpQuizAiClient
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList

/** 用本机临时 HTTP 服务验证 [HttpQuizAiClient] 的真实请求 / SSE 解析 / 错误映射 */
class HttpQuizAiClientTest {

    private data class Captured(
        val method: String,
        val path: String,
        val headers: Map<String, String>,
        val body: String,
    )

    private lateinit var server: HttpServer
    private lateinit var client: HttpQuizAiClient
    private var baseUrl: String = ""
    private val captured = CopyOnWriteArrayList<Captured>()

    @Volatile
    private var responder: (HttpExchange) -> Unit = { exchange ->
        exchange.sendResponseHeaders(404, -1)
        exchange.close()
    }

    private val messages = listOf(ChatMessage.system("你是老师"), ChatMessage.user("讲一下"))

    @Before
    fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val body = exchange.requestBody.use { it.readBytes().toString(Charsets.UTF_8) }
            captured += Captured(
                method = exchange.requestMethod,
                path = exchange.requestURI.path,
                headers = exchange.requestHeaders.entries.associate { it.key.lowercase() to it.value.joinToString(",") },
                body = body,
            )
            responder(exchange)
        }
        server.start()
        baseUrl = "http://127.0.0.1:${server.address.port}"
        client = HttpQuizAiClient()
    }

    @After
    fun tearDown() {
        try {
            server.stop(0)
        } catch (ignored: Exception) {
            // 个别用例会提前停掉服务，重复 stop 抛异常可以忽略
        }
    }

    private fun respondJson(status: Int, json: String): (HttpExchange) -> Unit = { exchange ->
        val bytes = json.toByteArray(Charsets.UTF_8)
        exchange.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
        exchange.sendResponseHeaders(status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    private fun respondSse(vararg payloads: String, status: Int = 200): (HttpExchange) -> Unit = { exchange ->
        val bytes = payloads.joinToString("") { "data: $it\n\n" }.toByteArray(Charsets.UTF_8)
        exchange.responseHeaders.add("Content-Type", "text/event-stream; charset=utf-8")
        exchange.sendResponseHeaders(status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    // ---------- /api/chat 流式 ----------

    @Test
    fun stream_postsMessagesWithTokenAndModel_andCollectsDeltas() = runBlocking {
        responder = respondSse(
            """{"choices":[{"delta":{"role":"assistant"}}]}""",
            """{"choices":[{"delta":{"content":"先看"}}]}""",
            """{"choices":[{"delta":{"content":"循环次数"}}]}""",
            "[DONE]",
        )
        val settings = AiSettings(baseUrl = baseUrl, model = "doubao-pro", accessToken = "secret-token")

        val events = client.stream(settings, messages).toList()

        assertEquals(listOf(AiStreamEvent.Delta("先看"), AiStreamEvent.Delta("循环次数"), AiStreamEvent.Done), events)

        val request = captured.single()
        assertEquals("POST", request.method)
        assertEquals("/api/chat", request.path)
        assertEquals("secret-token", request.headers["x-access-token"])
        assertTrue(request.headers["content-type"].orEmpty().startsWith("application/json"))
        assertTrue(request.headers["accept"].orEmpty().contains("text/event-stream"))

        val body = JSONObject(request.body)
        assertEquals("doubao-pro", body.getString("model"))
        val sent = body.getJSONArray("messages")
        assertEquals(2, sent.length())
        assertEquals("system", sent.getJSONObject(0).getString("role"))
        assertEquals("你是老师", sent.getJSONObject(0).getString("content"))
        assertEquals("user", sent.getJSONObject(1).getString("role"))
        assertEquals("讲一下", sent.getJSONObject(1).getString("content"))
    }

    @Test
    fun stream_withoutTokenAndModel_omitsOptionalFields_andNormalizesBaseUrl() = runBlocking {
        responder = respondSse("""{"choices":[{"delta":{"content":"好"}}]}""", "[DONE]")
        // 不带协议、末尾带斜杠的地址也能用
        val settings = AiSettings(baseUrl = "127.0.0.1:${server.address.port}/", model = "", accessToken = "")

        val events = client.stream(settings, messages).toList()

        assertEquals(listOf(AiStreamEvent.Delta("好"), AiStreamEvent.Done), events)
        val request = captured.single()
        assertEquals(null, request.headers["x-access-token"])
        val body = JSONObject(request.body)
        assertFalse(body.has("model"))
        assertEquals(2, body.getJSONArray("messages").length())
    }

    @Test
    fun stream_errorEventInsideStream_isEmittedAndEndsStream() = runBlocking {
        responder = respondSse(
            """{"choices":[{"delta":{"content":"前半段"}}]}""",
            """{"error":{"message":"上游流式中断"}}""",
        )

        val events = client.stream(AiSettings(baseUrl = baseUrl), messages).toList()

        assertEquals(
            listOf(AiStreamEvent.Delta("前半段"), AiStreamEvent.Error("上游流式中断")),
            events,
        )
    }

    @Test
    fun stream_endsWithoutDoneMarker_stillFinishesWithDone() = runBlocking {
        responder = respondSse("""{"choices":[{"delta":{"content":"没发结束标记"}}]}""")

        val events = client.stream(AiSettings(baseUrl = baseUrl), messages).toList()

        assertEquals(listOf(AiStreamEvent.Delta("没发结束标记"), AiStreamEvent.Done), events)
    }

    // ---------- /api/chat 错误 ----------

    @Test
    fun stream_http401_mapsServerErrorMessage() = runBlocking {
        responder = respondJson(401, """{"error":{"message":"访问口令不正确"}}""")

        val events = client.stream(AiSettings(baseUrl = baseUrl), messages).toList()

        assertEquals(listOf(AiStreamEvent.Error("访问被拒绝（401）：访问口令不正确")), events)
    }

    @Test
    fun stream_nonJsonErrorBody_fallsBackToRawSnippet() = runBlocking {
        responder = respondJson(502, "Bad Gateway")

        val events = client.stream(AiSettings(baseUrl = baseUrl), messages).toList()

        assertEquals(listOf(AiStreamEvent.Error("AI 服务暂时不可用（502）：Bad Gateway")), events)
    }

    @Test
    fun stream_blankBaseUrl_returnsConfigErrorWithoutRequest() = runBlocking {
        val events = client.stream(AiSettings(baseUrl = "   "), messages).toList()

        assertEquals(1, events.size)
        val error = events.single() as AiStreamEvent.Error
        assertTrue(error.message.contains("还没有配置后端地址"))
        assertTrue(captured.isEmpty())
    }

    @Test
    fun stream_unreachableServer_emitsFriendlyError() = runBlocking {
        val deadUrl = baseUrl
        server.stop(0)

        val events = client.stream(AiSettings(baseUrl = deadUrl), messages).toList()

        val error = events.single() as AiStreamEvent.Error
        assertTrue(error.message.startsWith("无法连接到后端"))
    }

    // ---------- /health ----------

    @Test
    fun checkConnection_successDescribesModeModelAndAuth() = runBlocking {
        responder = respondJson(200, """{"ok":true,"mock":false,"model":"doubao-seed-1-6","authRequired":true}""")

        val result = client.checkConnection(AiSettings(baseUrl = baseUrl))

        assertEquals("连接成功（真实模型 · doubao-seed-1-6 · 服务端要求访问口令）", result.getOrThrow())
        val request = captured.single()
        assertEquals("GET", request.method)
        assertEquals("/health", request.path)
    }

    @Test
    fun checkConnection_mockModeWithoutAuth() = runBlocking {
        responder = respondJson(200, """{"ok":true,"mock":true,"model":"doubao-seed-1-6","authRequired":false}""")

        val result = client.checkConnection(AiSettings(baseUrl = baseUrl))

        assertEquals("连接成功（模拟模式 · doubao-seed-1-6）", result.getOrThrow())
    }

    @Test
    fun checkConnection_httpError_failsWithServerMessage() = runBlocking {
        responder = respondJson(500, """{"error":{"message":"服务内部错误"}}""")

        val result = client.checkConnection(AiSettings(baseUrl = baseUrl))

        assertTrue(result.isFailure)
        assertEquals("AI 服务暂时不可用（500）：服务内部错误", result.exceptionOrNull()?.message)
    }

    @Test
    fun checkConnection_blankUrl_failsImmediately() = runBlocking {
        val result = client.checkConnection(AiSettings(baseUrl = "  "))

        assertTrue(result.isFailure)
        assertEquals("请先填写后端地址", result.exceptionOrNull()?.message)
        assertTrue(captured.isEmpty())
    }

    // ---------- 纯函数 ----------

    @Test
    fun normalizeBaseUrl_rules() {
        assertEquals(null, HttpQuizAiClient.normalizeBaseUrl("   "))
        assertEquals("http://10.0.2.2:8787", HttpQuizAiClient.normalizeBaseUrl(" 10.0.2.2:8787/ "))
        assertEquals("https://ai.example.com", HttpQuizAiClient.normalizeBaseUrl("https://ai.example.com/"))
        assertEquals("http://localhost:8787", HttpQuizAiClient.normalizeBaseUrl("http://localhost:8787"))
    }

    @Test
    fun httpErrorMessage_mapsCommonStatusCodes() {
        assertEquals("请求失败（400）", HttpQuizAiClient.httpErrorMessage(400, ""))
        assertEquals("接口不存在（404），请检查后端地址：not found", HttpQuizAiClient.httpErrorMessage(404, "not found"))
        assertEquals("请求太频繁（429），请稍后再试", HttpQuizAiClient.httpErrorMessage(429, ""))
    }
}
