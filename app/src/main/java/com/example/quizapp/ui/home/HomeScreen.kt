package com.example.quizapp.ui.home

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.quizapp.model.SubjectProgress
import com.example.quizapp.model.Subjects
import com.example.quizapp.ui.BackendUiState
import com.example.quizapp.ui.HomeUiState
import com.example.quizapp.ui.components.DockTab
import com.example.quizapp.ui.components.FloatingDock
import com.example.quizapp.ui.theme.QuizAppTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    onSubjectClick: (String) -> Unit,
    onOpenWrongBook: () -> Unit,
    onOpenFavorites: () -> Unit,
    onResetProgress: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    backend: BackendUiState = BackendUiState(),
    onBackendLogin: (baseUrl: String, username: String, password: String) -> Unit = { _, _, _ -> },
    onBackendLogout: () -> Unit = {},
    onBackendMessageShown: () -> Unit = {},
    onClearBackendError: () -> Unit = {},
    onSelectTab: (DockTab) -> Unit = {},
) {
    var showResetDialog by remember { mutableStateOf(false) }
    var showLoginDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // 登录成功：Logcat 打出 token（调试入口验收点），并自动关闭登录弹窗
    LaunchedEffect(backend.session?.token) {
        val session = backend.session ?: return@LaunchedEffect
        Log.d("BackendClient", "登录成功 jwt=${session.token}")
        if (showLoginDialog) showLoginDialog = false
    }
    // 登录成功提示展示一次后清空，避免返回首页时重复弹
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
                title = { Text(text = "刷题助手", fontWeight = FontWeight.SemiBold) },
                actions = {
                    TextButton(
                        onClick = { showResetDialog = true },
                        enabled = !state.loading && state.error == null,
                    ) {
                        Text(
                            text = "重置",
                            color = if (!state.loading && state.error == null) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
    ) { innerPadding ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
        when {
            state.loading -> LoadingContent(contentModifier)
            state.error != null -> ErrorContent(state.error, onRetry, contentModifier)
            else -> HomeContent(
                state = state,
                onSubjectClick = onSubjectClick,
                onOpenWrongBook = onOpenWrongBook,
                onOpenFavorites = onOpenFavorites,
                backend = backend,
                onOpenLogin = {
                    onClearBackendError()
                    showLoginDialog = true
                },
                onLogout = onBackendLogout,
                modifier = contentModifier,
            )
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

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("清空学习进度？") },
            text = {
                Text(
                    text = "将清空所有科目的答题记录、正确率、错题本，以及各练习入口的续做位置，" +
                        "下次进入会重新从第一题开始。已收藏的题目会保留。此操作不可撤销。",
                    style = MaterialTheme.typography.bodyMedium,
                    lineHeight = 22.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetDialog = false
                        onResetProgress()
                        scope.launch { snackbarHostState.showSnackbar("学习进度已清空") }
                    },
                ) {
                    Text("确认清空", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("取消")
                }
            },
        )
    }
}

@Composable
private fun LoadingContent(modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Spacer(Modifier.height(16.dp))
            Text(
                text = "正在导入 408 真题题库…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ErrorContent(error: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier = modifier.padding(horizontal = 32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "题库加载失败",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = error,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = onRetry, shape = RoundedCornerShape(12.dp)) {
                Text("重试")
            }
        }
    }
}

@Composable
private fun HomeContent(
    state: HomeUiState,
    onSubjectClick: (String) -> Unit,
    onOpenWrongBook: () -> Unit,
    onOpenFavorites: () -> Unit,
    backend: BackendUiState,
    onOpenLogin: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(4.dp))
        Text(
            text = "408 计算机统考真题",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "2009 – 2025 · 共 ${state.totalQuestions} 道单选题",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(16.dp))
        SummaryCard(state)

        Spacer(Modifier.height(22.dp))
        SectionTitle("按科目练习")
        Spacer(Modifier.height(10.dp))
        state.subjects.forEach { progress ->
            SubjectCard(progress = progress, onClick = { onSubjectClick(progress.subject) })
            Spacer(Modifier.height(10.dp))
        }

        Spacer(Modifier.height(10.dp))
        SectionTitle("专项")
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            QuickEntryCard(
                modifier = Modifier.weight(1f),
                title = "错题本",
                count = state.wrongCount,
                subtitle = "答错自动收录，答对移出",
                onClick = onOpenWrongBook,
            )
            QuickEntryCard(
                modifier = Modifier.weight(1f),
                title = "我的收藏",
                count = state.favoriteCount,
                subtitle = "随时回顾收藏的题",
                onClick = onOpenFavorites,
            )
        }

        Spacer(Modifier.height(18.dp))
        SectionTitle("账号")
        Spacer(Modifier.height(10.dp))
        BackendAccountCard(
            backend = backend,
            onOpenLogin = onOpenLogin,
            onLogout = onLogout,
        )

        Spacer(Modifier.height(20.dp))
        Text(
            text = "题库说明：题目取自 2009–2025 年全国硕士研究生招生考试计算机学科专业基础综合（408）真题的单选部分；含图、表的题目已在题目标注「含图表」，文字版不包含图形信息。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 18.sp,
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun SummaryCard(state: HomeUiState) {
    val scheme = MaterialTheme.colorScheme
    val ratio = if (state.totalQuestions == 0) 0f else state.answeredQuestions.toFloat() / state.totalQuestions
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = scheme.primaryContainer,
        contentColor = scheme.onPrimaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("已练题目", style = MaterialTheme.typography.labelMedium)
                    Text(
                        text = "${state.answeredQuestions} / ${state.totalQuestions}",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("正确率", style = MaterialTheme.typography.labelMedium)
                    Text(
                        text = state.accuracy?.let { "$it%" } ?: "—",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { ratio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape),
                color = scheme.primary,
                trackColor = scheme.surface.copy(alpha = 0.65f),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = if (state.accuracy == null) "还没有开始，选一个科目刷起来吧" else "保持节奏，做错的题会自动收进错题本",
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

@Composable
private fun SubjectCard(progress: SubjectProgress, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(scheme.surface)
            .border(1.dp, scheme.outlineVariant, shape)
            .clickable(onClick = onClick)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = progress.subject,
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "开始 ›",
                style = MaterialTheme.typography.labelLarge,
                color = scheme.primary,
            )
        }
        Spacer(Modifier.height(12.dp))
        LinearProgressIndicator(
            progress = { progress.progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape),
            color = scheme.primary,
            trackColor = scheme.surfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "已练 ${progress.answered} / ${progress.total}",
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            val accuracy = progress.accuracy
            Text(
                text = accuracy?.let { "正确率 $it%" } ?: "尚未开始",
                style = MaterialTheme.typography.labelMedium,
                color = if (accuracy != null) scheme.primary else scheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun QuickEntryCard(
    title: String,
    count: Int,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(scheme.surface)
            .border(1.dp, scheme.outlineVariant, shape)
            .clickable(onClick = onClick)
            .padding(16.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = scheme.onSurface,
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                color = scheme.primary,
            )
            Text(
                text = " 道",
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant,
            lineHeight = 16.sp,
        )
    }
}

/**
 * 首页「账号」卡片：后端调试登录入口。
 * 未登录显示「登录」按钮（打开 [BackendLoginDialog]）；已登录显示昵称与后端地址，可退出登录。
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

@Preview(name = "首页（有进度）", showBackground = true, widthDp = 390, heightDp = 860)
@Composable
private fun HomeScreenPreview() {
    QuizAppTheme {
        HomeScreen(
            state = HomeUiState(
                loading = false,
                subjects = listOf(
                    SubjectProgress(Subjects.DATA_STRUCTURE, total = 184, answered = 42, correct = 33),
                    SubjectProgress(Subjects.COMPUTER_ORGANIZATION, total = 187, answered = 12, correct = 6),
                    SubjectProgress(Subjects.OPERATING_SYSTEM, total = 170, answered = 0, correct = 0),
                    SubjectProgress(Subjects.COMPUTER_NETWORK, total = 136, answered = 8, correct = 5),
                ),
                wrongCount = 18,
                favoriteCount = 6,
            ),
            onSubjectClick = {},
            onOpenWrongBook = {},
            onOpenFavorites = {},
            onResetProgress = {},
            onRetry = {},
        )
    }
}

@Preview(name = "首页（未开始）", showBackground = true, widthDp = 390, heightDp = 860)
@Composable
private fun HomeScreenEmptyPreview() {
    QuizAppTheme {
        HomeScreen(
            state = HomeUiState(
                loading = false,
                subjects = Subjects.ALL.map { SubjectProgress(it, total = 170, answered = 0, correct = 0) },
            ),
            onSubjectClick = {},
            onOpenWrongBook = {},
            onOpenFavorites = {},
            onResetProgress = {},
            onRetry = {},
        )
    }
}
