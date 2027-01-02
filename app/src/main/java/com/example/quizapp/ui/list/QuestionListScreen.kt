package com.example.quizapp.ui.list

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.quizapp.model.Question
import com.example.quizapp.model.Subjects
import com.example.quizapp.ui.components.DockTab
import com.example.quizapp.ui.components.FloatingDock
import com.example.quizapp.ui.quiz.stemPreview
import com.example.quizapp.ui.theme.QuizAppTheme

/**
 * 错题本 / 收藏列表，两种页面共用同一套布局，只换标题、空状态文案和底部按钮。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuestionListScreen(
    title: String,
    questions: List<Question>,
    favoriteIds: Set<Long>,
    emptyHint: String,
    actionLabel: String,
    onStart: () -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onSelectTab: (DockTab) -> Unit = {},
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            // 错题本 / 收藏属于「刷题」这一侧，Dock 选中刷题
            FloatingDock(selected = DockTab.Quiz, onSelect = onSelectTab)
        },
        topBar = {
            TopAppBar(
                title = { Text(text = title, fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    TextButton(onClick = onBack) { Text("返回") }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
    ) { innerPadding ->
        if (questions.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 36.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "这里还是空的",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = emptyHint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        lineHeight = 22.sp,
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 20.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "共 ${questions.size} 题",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Button(onClick = onStart, shape = RoundedCornerShape(12.dp)) {
                        Text(actionLabel)
                    }
                }
                Spacer(Modifier.height(12.dp))
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 20.dp),
                ) {
                    items(questions, key = { it.id }) { question ->
                        QuestionCard(
                            question = question,
                            favorite = question.id in favoriteIds,
                            onToggleFavorite = { onToggleFavorite(question.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuestionCard(
    question: Question,
    favorite: Boolean,
    onToggleFavorite: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(scheme.surface)
            .border(1.dp, scheme.outlineVariant, shape)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = question.subject,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onPrimaryContainer,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(scheme.primaryContainer)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
            Text(
                text = "${question.year} 年 · 第 ${question.number} 题",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp),
            )
            Text(
                text = if (favorite) "★ 已收藏" else "☆ 收藏",
                style = MaterialTheme.typography.labelMedium,
                color = if (favorite) scheme.primary else scheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onToggleFavorite)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = stemPreview(question.stem),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 21.sp,
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "答案 ${question.answerLetter}",
                style = MaterialTheme.typography.labelMedium,
                color = scheme.primary,
            )
            if (question.hasFigure) {
                Text(
                    text = "含图表",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 10.dp),
                )
            }
        }
    }
}

@Preview(name = "错题本", showBackground = true, widthDp = 390, heightDp = 840)
@Composable
private fun QuestionListScreenPreview() {
    val sample = listOf(
        Question(
            id = 202501L, year = 2025, number = 1, subject = Subjects.DATA_STRUCTURE,
            stem = "下列程序段的时间复杂度是 。",
            options = listOf("O(log n)", "O(n)", "O(n log n)", "O(n^2)"),
            answerIndex = 1,
        ),
        Question(
            id = 202215L, year = 2022, number = 15, subject = Subjects.COMPUTER_ORGANIZATION,
            stem = "某计算机的主存地址空间大小为 256MB，按字节编址。若采用 32 位字长……",
            options = listOf("A", "B", "C", "D"),
            answerIndex = 2,
            hasFigure = true,
        ),
    )
    QuizAppTheme {
        QuestionListScreen(
            title = "错题本",
            questions = sample,
            favoriteIds = setOf(202501L),
            emptyHint = "",
            actionLabel = "开始重做",
            onStart = {},
            onToggleFavorite = {},
            onBack = {},
        )
    }
}
