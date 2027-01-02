package com.example.quizapp

import com.example.quizapp.remote.BackendException
import com.example.quizapp.remote.HttpQuizBackendClient
import com.example.quizapp.remote.normalizeBackendBaseUrl
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList

/** 用本机临时 HTTP 服务验证 [HttpQuizBackendClient] 的真实请求、响应解析与错误文案映射 */
class HttpQuizBackendClientTest {

    private data class Captured(
        val method: String,
        val path: String,
        val contentType: String,
        val body: String,
    )

    private lateinit var server: HttpServer
    private lateinit var client: HttpQuizBackendClient
    private var baseUrl: String = ""
    private val captured = CopyOnWriteArrayList<Captured>()

    @Volatile
    private var responder: (HttpExchange) -> Unit = { exchange ->
        exchange.sendResponseHeaders(404, -1)
        exchange.close()
    }

    @Before
    fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val body = exchange.requestBody.use { it.readBytes().toString(Charsets.UTF_8) }
            captured += Captured(
                method = exchange.requestMethod,
                path = exchange.requestURI.path,
                contentType = exchange.requestHeaders.getFirst("Content-Type").orEmpty(),
                body = body,
            )
            responder(exchange)
        }
        server.start()
        baseUrl = "http://127.0.0.1:${server.address.port}"
        client = HttpQuizBackendClient()
    }

    @After
    fun tearDown() {
        try {
            server.stop(0)
        } catch (ignored: Exception) {
            // 重复 stop 可能抛异常，忽略
        }
    }

    private fun respondJson(status: Int, json: String): (HttpExchange) -> Unit = { exchange ->
        val bytes = json.toByteArray(Charsets.UTF_8)
        exchange.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
        exchange.sendResponseHeaders(status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    private fun respondEmpty(status: Int): (HttpExchange) -> Unit = { exchange ->
        exchange.sendResponseHeaders(status, -1)
        exchange.close()
    }

    private fun login(
        base: String = baseUrl,
        username: String = "lyh_test",
        password: String = "secret123",
    ) = runBlocking { client.login(base, username, password) }

    private fun failure(block: suspend () -> Unit): BackendException {
        try {
            runBlocking { block() }
        } catch (e: BackendException) {
            return e
        }
        throw AssertionError("预期抛出 BackendException")
    }

    @Test
    fun login_postsJson_andParsesTokenAndNickname() {
        responder = respondJson(
            200,
            """{"code":0,"msg":"ok","data":{"token":"jwt-123.abc.def","nickname":"小明"}}""",
        )

        // 末尾带斜杠的地址也能正确拼出 /api/user/login
        val result = login(base = "$baseUrl/")

        assertEquals("jwt-123.abc.def", result.token)
        assertEquals("小明", result.nickname)

        val request = captured.single()
        assertEquals("POST", request.method)
        assertEquals("/api/user/login", request.path)
        assertTrue(request.contentType.startsWith("application/json"))
        val json = JSONObject(request.body)
        assertEquals("lyh_test", json.getString("username"))
        assertEquals("secret123", json.getString("password"))
    }

    @Test
    fun login_nullNickname_returnsNull() {
        responder = respondJson(200, """{"code":0,"msg":"ok","data":{"token":"jwt-only","nickname":null}}""")

        val result = login()

        assertEquals("jwt-only", result.token)
        assertNull(result.nickname)
    }

    @Test
    fun login_401_usesServerMessage() {
        responder = respondJson(401, """{"code":401,"msg":"用户名或密码错误","data":null}""")

        val error = failure { client.login(baseUrl, "lyh_test", "wrong123") }

        assertEquals("用户名或密码错误", error.message)
    }

    @Test
    fun login_40001_usesServerValidationMessage() {
        responder = respondJson(400, """{"code":40001,"msg":"密码长度需为 6–20 位","data":null}""")

        val error = failure { client.login(baseUrl, "lyh_test", "123") }

        assertEquals("密码长度需为 6–20 位", error.message)
    }

    @Test
    fun login_401WithoutJsonBody_usesDefaultMessage() {
        responder = respondEmpty(401)

        val error = failure { client.login(baseUrl, "lyh_test", "wrong123") }

        assertEquals("用户名或密码错误", error.message)
    }

    @Test
    fun login_500WithoutBody_returnsServerErrorHint() {
        responder = respondEmpty(500)

        val error = failure { client.login(baseUrl, "lyh_test", "secret123") }

        assertEquals("后端服务异常（500），请稍后再试", error.message)
    }

    @Test
    fun login_http200WithNonZeroCode_throwsServerMessage() {
        responder = respondJson(200, """{"code":40001,"msg":"参数错误","data":null}""")

        val error = failure { client.login(baseUrl, "lyh_test", "secret123") }

        assertEquals("参数错误", error.message)
    }

    @Test
    fun login_malformedJson_throwsFormatError() {
        responder = respondJson(200, "not-json")

        val error = failure { client.login(baseUrl, "lyh_test", "secret123") }

        assertEquals("后端返回格式错误", error.message)
    }

    @Test
    fun login_missingToken_throwsFormatError() {
        responder = respondJson(200, """{"code":0,"msg":"ok","data":{"nickname":"小明"}}""")

        val error = failure { client.login(baseUrl, "lyh_test", "secret123") }

        assertEquals("后端返回格式错误：缺少 token", error.message)
    }

    @Test
    fun login_blankBaseUrl_rejectedLocally() {
        val error = failure { client.login("   ", "lyh_test", "secret123") }

        assertEquals("请先填写后端地址", error.message)
        assertTrue(captured.isEmpty())
    }

    @Test
    fun login_connectionFailure_returnsFriendlyMessage() {
        val error = failure { client.login("http://127.0.0.1:1", "lyh_test", "secret123") }

        val message = error.message.orEmpty()
        assertTrue("实际文案：$message", message.startsWith("无法连接到后端"))
    }

    @Test
    fun normalizeBackendBaseUrl_handlesBlankSchemeAndTrailingSlash() {
        assertNull(normalizeBackendBaseUrl("   "))
        assertEquals("http://10.0.2.2:8080", normalizeBackendBaseUrl("10.0.2.2:8080"))
        assertEquals("http://127.0.0.1:8080", normalizeBackendBaseUrl(" http://127.0.0.1:8080/ "))
        assertEquals("https://api.example.com", normalizeBackendBaseUrl("https://api.example.com/"))
    }
}
