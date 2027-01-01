package com.example.quizapp.ui.ai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.quizapp.ai.AiSettings
import com.example.quizapp.ai.ChatMessage
import com.example.quizapp.ui.theme.quizColors

/**
 * 「问 AI」底部面板（ModalBottomSheet）：
 * - 空会话：说明 + 快捷提问 chips（随「未答 / 答错 / 答对」变化）
 * - 对话中：用户气泡靠右、AI 气泡靠左（支持轻量 Markdown 与代码块），流式输出带光标
 * - 输入栏：未生成时「发送」，生成中变「停止」；出错时显示错误卡片与「重试」
 * - 右上角「设置」：后端地址 / 模型 / 访问口令 + 测试连接
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiChatSheet(
    chat: AiChatUiState,
    settings: AiSettings,
    connection: AiConnectionState,
    callbacks: AiCallbacks,
    onDismissRequest: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()
    var input by rememberSaveable(chat.questionId) { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }
    val inputFocus = remember { FocusRequester() }
    val scheme = MaterialTheme.colorScheme

    // 新消息 / 流式增量到达时保持滚动在底部
    val latestChat by rememberUpdatedState(chat)
    LaunchedEffect(listState, chat.questionId) {
        snapshotFlow {
            val current = latestChat
            Triple(
                listState.layoutInfo.totalItemsCount,
                current.messages.lastOrNull()?.content?.length ?: 0,
                current.error,
            )
        }.collect { (itemCount, _, _) ->
            if (itemCount > 0) listState.scrollToItem(itemCount - 1)
            // 空会话 → 有消息时输入框自动获得焦点，省一次点击
            if (itemCount == 0 && latestChat.messages.isNotEmpty()) {
                runCatching { inputFocus.requestFocus() }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = scheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .imePadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "问 AI",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                    )
                    Text(
                        text = "${chat.title} · 结合本题作答情况回答",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (chat.messages.isNotEmpty()) {
                    TextButton(
                        onClick = callbacks.onClear,
                        enabled = !chat.streaming,
                    ) { Text("新对话") }
                }
                TextButton(
                    onClick = {
                        callbacks.onResetConnection()
                        showSettings = true
                    },
                ) { Text("设置") }
            }
            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                if (chat.messages.isEmpty() && chat.error == null) {
                    EmptyAiHint(chat = chat, onAsk = callbacks.onAsk)
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        itemsIndexed(chat.messages) { index, message ->
                            if (message.role == ChatMessage.ROLE_USER) {
                                UserBubble(text = message.content)
                            } else {
                                AssistantBubble(
                                    content = message.content,
                                    streaming = chat.streaming && index == chat.messages.lastIndex,
                                )
                            }
                        }
                        if (chat.error != null) {
                            item(key = "ai-error") {
                                AiErrorCard(
                                    message = chat.error,
                                    canRetry = chat.canRetry,
                                    onRetry = callbacks.onRetry,
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(inputFocus),
                    placeholder = { Text("接着问点什么…", style = MaterialTheme.typography.bodyMedium) },
                    maxLines = 4,
                    shape = RoundedCornerShape(22.dp),
                    textStyle = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.width(8.dp))
                if (chat.streaming) {
                    FilledTonalButton(
                        onClick = callbacks.onStop,
                        modifier = Modifier.height(54.dp),
                        shape = RoundedCornerShape(22.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp),
                    ) { Text("停止") }
                } else {
                    Button(
                        onClick = {
                            val text = input.trim()
                            if (text.isNotEmpty()) {
                                input = ""
                                callbacks.onAsk(text)
                            }
                        },
                        enabled = input.isNotBlank(),
                        modifier = Modifier.height(54.dp),
                        shape = RoundedCornerShape(22.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp),
                    ) { Text("发送") }
                }
            }
        }
    }

    if (showSettings) {
        AiSettingsDialog(
            settings = settings,
            connection = connection,
            onSave = callbacks.onSaveSettings,
            onTest = callbacks.onTestConnection,
            onDismiss = {
                showSettings = false
                callbacks.onResetConnection()
            },
        )
    }
}

/** 空会话引导：说明 AI 能看到什么 + 快捷提问 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmptyAiHint(chat: AiChatUiState, onAsk: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(scheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "AI",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onPrimaryContainer,
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = "这道题哪里没看懂？",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onSurface,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "AI 会看到这道题的题干、选项、正确答案和你的作答情况，可以针对性地讲解。点下面的快捷提问，或者直接输入你的疑问。",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            lineHeight = 20.sp,
        )
        Spacer(Modifier.height(16.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            chat.quickPrompts.forEach { prompt ->
                SuggestionChip(
                    onClick = { onAsk(prompt) },
                    label = { Text(prompt, style = MaterialTheme.typography.labelLarge) },
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = "AI 回答由大模型生成，仅供参考；以教材和官方解析为准。",
            style = MaterialTheme.typography.labelSmall,
            color = scheme.onSurfaceVariant.copy(alpha = 0.8f),
        )
    }
}

@Composable
private fun UserBubble(text: String) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
    ) {
        Surface(
            color = scheme.primaryContainer,
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 16.dp, bottomEnd = 4.dp),
            modifier = Modifier.widthIn(max = 300.dp),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                lineHeight = 21.sp,
                color = scheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun AssistantBubble(content: String, streaming: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        color = scheme.surface,
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 4.dp, bottomEnd = 16.dp),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth(0.95f),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
        ) {
            if (content.isEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "正在思考…",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            } else {
                SelectionContainer {
                    AiMarkdown(
                        text = if (streaming) "$content ▍" else content,
                        textColor = scheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun AiErrorCard(message: String, canRetry: Boolean, onRetry: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        color = scheme.errorContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(
                text = "没能拿到回复",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onErrorContainer,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                lineHeight = 19.sp,
                color = scheme.onErrorContainer,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "点右上角「设置」可以检查后端地址和访问口令。",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onErrorContainer.copy(alpha = 0.8f),
            )
            if (canRetry) {
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = onRetry,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
                ) { Text("重试") }
            }
        }
    }
}

/** 「AI 设置」弹窗：后端地址 / 模型 / 访问口令 + 测试连接 */
@Composable
private fun AiSettingsDialog(
    settings: AiSettings,
    connection: AiConnectionState,
    onSave: (AiSettings) -> Unit,
    onTest: (AiSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var baseUrl by remember(settings) { mutableStateOf(settings.baseUrl) }
    var model by remember(settings) { mutableStateOf(settings.model) }
    var token by remember(settings) { mutableStateOf(settings.accessToken) }
    val draft = AiSettings(baseUrl = baseUrl, model = model, accessToken = token)

    AlertDialog(
        onDismissRequest = onDismiss,
        // 键盘弹出时把弹窗顶到键盘上方，避免「保存 / 取消」被输入法挡住
        modifier = Modifier.imePadding(),
        title = { Text("AI 设置") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("后端代理地址", style = MaterialTheme.typography.labelLarge, color = scheme.onSurface)
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    singleLine = true,
                    placeholder = { Text(AiSettings.DEFAULT_BASE_URL, style = MaterialTheme.typography.bodySmall) },
                    textStyle = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "模拟器填 http://10.0.2.2:8787；真机填电脑或服务器的局域网 / 公网地址（server/server.mjs）。模型 API Key 只保存在后端。",
                    style = MaterialTheme.typography.labelSmall,
                    lineHeight = 16.sp,
                    color = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Text("模型（可选）", style = MaterialTheme.typography.labelLarge, color = scheme.onSurface)
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    singleLine = true,
                    placeholder = { Text("留空使用服务端默认模型", style = MaterialTheme.typography.bodySmall) },
                    textStyle = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(4.dp))
                Text("访问口令（可选）", style = MaterialTheme.typography.labelLarge, color = scheme.onSurface)
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    singleLine = true,
                    placeholder = { Text("与服务端 ACCESS_TOKEN 一致", style = MaterialTheme.typography.bodySmall) },
                    textStyle = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                when (connection) {
                    AiConnectionState.Idle -> Text(
                        text = "填好后可以先「测试连接」再保存。",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant,
                    )

                    AiConnectionState.Testing -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "正在测试连接…",
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    }

                    is AiConnectionState.Success -> Text(
                        text = connection.message,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.quizColors.correct,
                    )

                    is AiConnectionState.Failure -> Text(
                        text = connection.message,
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.error,
                    )
                }
                TextButton(
                    onClick = { onTest(draft) },
                    enabled = connection != AiConnectionState.Testing,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                ) { Text("测试连接") }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(draft)
                onDismiss()
            }) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
