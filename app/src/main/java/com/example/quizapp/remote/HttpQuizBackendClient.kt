package com.example.quizapp.remote

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * 基于 [HttpURLConnection] 的后端客户端（零新依赖，风格同 `ai/HttpQuizAiClient`）。
 *
 * - 登录：`POST {baseUrl}/api/user/login`，请求体 `{username, password}`，
 *   成功响应 `{"code":0,"msg":"ok","data":{"token":"...","nickname":"小明"}}`
 * - 失败统一抛 [BackendException]，message 是能直接给用户看的中文提示：
 *   401 → 用户名或密码错误；40001 → 服务端 msg；404 → 检查地址；5xx → 服务端异常；网络错误 → 确认服务已启动
 */
class HttpQuizBackendClient(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : QuizBackendClient {

    override suspend fun login(baseUrl: String, username: String, password: String): BackendLoginResult =
        withContext(ioDispatcher) {
            val base = normalizeBackendBaseUrl(baseUrl)
                ?: throw BackendException("请先填写后端地址")
            val body = JSONObject()
                .put("username", username.trim())
                .put("password", password)
                .toString()
                .toByteArray(Charsets.UTF_8)

            val conn = try {
                (URL("$base/api/user/login").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("Accept", "application/json")
                    outputStream.use { it.write(body) }
                }
            } catch (e: IOException) {
                throw BackendException("无法连接到后端，请确认服务已启动且地址正确（${e.message ?: "连接失败"}）")
            }

            try {
                val code = conn.responseCode
                val text = if (code in 200..299) {
                    conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                } else {
                    conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                }
                if (code !in 200..299) {
                    throw BackendException(httpErrorMessage(code, text))
                }
                parseLoginResponse(text)
            } catch (e: BackendException) {
                throw e
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                throw BackendException("网络异常：${e.message ?: "连接被关闭"}")
            } finally {
                conn.disconnect()
            }
        }

    private fun parseLoginResponse(text: String): BackendLoginResult {
        val obj = try {
            JSONObject(text)
        } catch (e: Exception) {
            throw BackendException("后端返回格式错误")
        }
        val code = obj.optInt("code", -1)
        if (code != 0) {
            val msg = obj.optString("msg").takeIf { it.isNotBlank() } ?: "登录失败"
            throw BackendException(msg)
        }
        val data = obj.optJSONObject("data") ?: throw BackendException("后端返回格式错误：缺少 data")
        val token = data.optString("token").takeIf { it.isNotBlank() }
            ?: throw BackendException("后端返回格式错误：缺少 token")
        val nickname = if (data.isNull("nickname")) {
            null
        } else {
            data.optString("nickname").takeIf { it.isNotBlank() }
        }
        return BackendLoginResult(token = token, nickname = nickname)
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 8_000
        private const val READ_TIMEOUT_MS = 8_000

        /** 把 HTTP 错误码 + 响应体转成给用户看的一句话（优先用后端统一返回体里的 msg） */
        fun httpErrorMessage(code: Int, body: String): String {
            val serverMsg = extractServerMessage(body)
            return when {
                code == 401 -> serverMsg ?: "用户名或密码错误"
                code == 409 -> serverMsg ?: "用户名已存在"
                code == 404 -> "接口不存在（404），请检查后端地址"
                code in 400..499 -> serverMsg ?: "请求失败（$code）"
                code in 500..599 -> serverMsg ?: "后端服务异常（$code），请稍后再试"
                else -> serverMsg ?: "登录失败（$code）"
            }
        }

        /** 从 `{"code":..,"msg":"..","data":..}` 里取 msg；不是 JSON 时取正文前 120 字 */
        fun extractServerMessage(body: String): String? {
            if (body.isBlank()) return null
            return try {
                JSONObject(body).optString("msg").takeIf { it.isNotBlank() }
            } catch (e: Exception) {
                body.trim().take(120).takeIf { it.isNotBlank() }
            }
        }
    }
}
