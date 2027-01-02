package com.example.quizapp.ui.practice

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.quizapp.model.SubjectProgress
import com.example.quizapp.model.Subjects
import com.example.quizapp.ui.HomeUiState
import com.example.quizapp.ui.components.DockTab
import com.example.quizapp.ui.components.FloatingDock
import com.example.quizapp.ui.theme.QuizAppTheme
import kotlinx.coroutines.launch

/**
 * 刷题页（底部 Dock「刷题」，App 启动后的默认页面）：408 统考真题主页面。
 * - 总进度（已练 x/677、正确率）+ 4 个科目卡片（点进去开始 / 续做）
 * - 专项入口：错题本、我的收藏
 * - 右上角「重置」清空学习进度（二次确认，保留收藏）
 * 点科目 / 错题本 / 收藏后进入刷题会话或列表页（都算「刷题」这一侧，Dock 仍选中刷题）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PracticeScreen(
    state: HomeUiState,
    onSubjectClick: (String) -> Unit,
    onOpenWrongBook: () -> Unit,
    onOpenFavorites: () -> Unit,
    onResetProgress: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    onSelectTab: (DockTab) -> Unit = {},
) {
    var showResetDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            FloatingDock(selected = DockTab.Quiz, onSelect = onSelectTab)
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
            else -> PracticeContent(
                state = state,
                onSubjectClick = onSubjectClick,
                onOpenWrongBook = onOpenWrongBook,
                onOpenFavorites = onOpenFavorites,
                modifier = contentModifier,
            )
        }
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
private fun PracticeContent(
    state: HomeUiState,
    onSubjectClick: (String) -> Unit,
    onOpenWrongBook: () -> Unit,
    onOpenFavorites: () -> Unit,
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

@Preview(name = "刷题页（有进度）", showBackground = true, widthDp = 390, heightDp = 860)
@Composable
private fun PracticeScreenPreview() {
    QuizAppTheme {
        PracticeScreen(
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

@Preview(name = "刷题页（未开始）", showBackground = true, widthDp = 390, heightDp = 860)
@Composable
private fun PracticeScreenEmptyPreview() {
    QuizAppTheme {
        PracticeScreen(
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
