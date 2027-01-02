package com.example.quizapp.ui.home

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.quizapp.remote.BackendSession
import com.example.quizapp.ui.BackendUiState
import com.example.quizapp.ui.components.DockTab
import com.example.quizapp.ui.components.FloatingDock
import com.example.quizapp.ui.theme.QuizAppTheme

/**
 * 主页（底部 Dock「主页」）：目前只放后端账号登录入口，以后有需求再补充。
 *
 * - 未登录：显示「未登录」+「登录」按钮 → 打开 [BackendLoginDialog] 调后端 `POST /api/user/login`
 * - 已登录：显示「已登录：昵称」+ 后端地址 +「退出登录」
 * - 登录成功时把 token 打到 Logcat（tag `BackendClient`），并弹 Snackbar 提示
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    backend: BackendUiState = BackendUiState(),
    onBackendLogin: (baseUrl: String, username: String, password: String) -> Unit = { _, _, _ -> },
    onBackendLogout: () -> Unit = {},
    onBackendMessageShown: () -> Unit = {},
    onClearBackendError: () -> Unit = {},
    onSelectTab: (DockTab) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var showLoginDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    // 登录成功：Logcat 打出 token（调试入口验收点），并自动关闭登录弹窗
    LaunchedEffect(backend.session?.token) {
        val session = backend.session ?: return@LaunchedEffect
        Log.d("BackendClient", "登录成功 jwt=${session.token}")
        if (showLoginDialog) showLoginDialog = false
    }
    // 登录成功提示展示一次后清空，避免切回主页时重复弹
    LaunchedEffect(backend.message) {
        val message = backend.message ?: return@LaunchedEffect
        onBackendMessageShown()
        snackbarHostState.showSnackbar(message)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            FloatingDock(selected = DockTab.Home, onSelect = onSelectTab)
        },
        topBar = {
            TopAppBar(
                title = { Text(text = "主页", fontWeight = FontWeight.SemiBold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "后端账号",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "目前主页只放了登录入口，以后有需求再补充。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.height(16.dp))
            BackendAccountCard(
                backend = backend,
                onOpenLogin = {
                    onClearBackendError()
                    showLoginDialog = true
                },
                onLogout = onBackendLogout,
            )

            Spacer(Modifier.height(12.dp))
            Text(
                text = "登录调用 backend/ 的 POST /api/user/login；成功后 JWT 存在本机 " +
                    "SharedPreferences(quiz_backend) 的 backend_jwt，同时输出到 Logcat（标签 BackendClient）。" +
                    "退出登录只清 token 与昵称，不影响学习进度和 AI 设置。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 18.sp,
            )
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showLoginDialog) {
        BackendLoginDialog(
            initialBaseUrl = backend.baseUrl,
            loggingIn = backend.loggingIn,
            error = backend.error,
            onDismiss = {
                showLoginDialog = false
                onClearBackendError()
            },
            onLogin = onBackendLogin,
        )
    }
}

/**
 * 后端账号（调试）卡片：
 * 未登录显示「登录」按钮；已登录显示昵称与后端地址，可退出登录。
 */
@Composable
private fun BackendAccountCard(
    backend: BackendUiState,
    onOpenLogin: () -> Unit,
    onLogout: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    val session = backend.session
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(scheme.surface)
            .border(1.dp, scheme.outlineVariant, shape)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "后端账号（调试）",
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (session != null) "已登录：${session.nickname ?: "用户"}" else "未登录",
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (session != null) session.baseUrl else "连接 Spring Boot 后端 ${backend.baseUrl}",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        if (session != null) {
            TextButton(onClick = onLogout) {
                Text("退出登录", color = scheme.onSurfaceVariant)
            }
        } else {
            OutlinedButton(
                onClick = onOpenLogin,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            ) {
                Text("登录", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/**
 * 调试登录弹窗：后端地址 / 用户名 / 密码 → 调 ViewModel 的 loginBackend → POST /api/user/login。
 * 登录中禁用输入与按钮；失败原因（401 用户名或密码错误等）显示在密码框下方。
 */
@Composable
private fun BackendLoginDialog(
    initialBaseUrl: String,
    loggingIn: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onLogin: (baseUrl: String, username: String, password: String) -> Unit,
) {
    var baseUrl by remember(initialBaseUrl) { mutableStateOf(initialBaseUrl) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!loggingIn) onDismiss() },
        modifier = Modifier.imePadding(),
        title = { Text("后端登录（调试）") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "调用 backend/ 的 /api/user/login 获取 JWT，仅用于联调；token 会存进本机 SharedPreferences(quiz_backend)。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 18.sp,
                )
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("后端地址") },
                    singleLine = true,
                    enabled = !loggingIn,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("用户名") },
                    singleLine = true,
                    enabled = !loggingIn,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("密码") },
                    singleLine = true,
                    enabled = !loggingIn,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (error != null) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        lineHeight = 18.sp,
                    )
                }
                Text(
                    text = "提示：模拟器默认用 10.0.2.2:8080 访问电脑；若超时，在电脑执行 adb reverse tcp:8080 tcp:8080 并把地址改成 http://127.0.0.1:8080",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onLogin(baseUrl, username, password) },
                enabled = !loggingIn,
            ) {
                if (loggingIn) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(if (loggingIn) "登录中…" else "登录")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !loggingIn) {
                Text("取消")
            }
        },
    )
}

@Preview(name = "主页（未登录）", showBackground = true, widthDp = 390, heightDp = 860)
@Composable
private fun HomeScreenPreview() {
    QuizAppTheme {
        HomeScreen()
    }
}

@Preview(name = "主页（已登录）", showBackground = true, widthDp = 390, heightDp = 860)
@Composable
private fun HomeScreenLoggedInPreview() {
    QuizAppTheme {
        HomeScreen(
            backend = BackendUiState(
                session = BackendSession(
                    token = "preview.jwt.token",
                    nickname = "小明",
                    baseUrl = "http://127.0.0.1:8080",
                ),
            ),
        )
    }
}
