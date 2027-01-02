package com.example.quizapp.ui.quiz

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.quizapp.model.Question
import com.example.quizapp.model.Subjects
import com.example.quizapp.ui.ai.AiCallbacks
import com.example.quizapp.ui.ai.AiChatSheet
import com.example.quizapp.ui.ai.AiUiState
import com.example.quizapp.ui.components.DockTab
import com.example.quizapp.ui.components.FloatingDock
import com.example.quizapp.ui.theme.QuizAppTheme
import com.example.quizapp.ui.theme.QuizColors
import com.example.quizapp.ui.theme.quizColors
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 刷题页（无状态）：只读 [QuizUiState]，所有操作通过回调交给 ViewModel。
 *
 * 交互：选项先选后「确定」；左右滑动切换上下题；右上角「题目」打开题号抽屉，点题号直接跳转。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuizScreen(
    state: QuizUiState,
    title: String,
    favoriteIds: Set<Long>,
    onSelectOption: (Int) -> Unit,
    onConfirm: () -> Unit,
    onNext: () -> Unit,
    onGoToQuestion: (Int) -> Unit,
    onRestart: () -> Unit,
    onExit: () -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onRedoQuestion: () -> Unit = {},
    modifier: Modifier = Modifier,
    ai: AiUiState = AiUiState(),
    aiCallbacks: AiCallbacks = AiCallbacks(),
    onSelectTab: (DockTab) -> Unit = {},
) {
    val isFavorite = !state.finished && state.currentQuestion.id in favoriteIds
    var showQuestionSheet by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            // 刷题页常驻底部悬浮 Dock（选中「刷题」），做题时也能一键回主页
            FloatingDock(selected = DockTab.Quiz, onSelect = onSelectTab)
        },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = title,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    TextButton(onClick = onExit) { Text("退出") }
                },
                actions = {
                    if (!state.finished) {
                        TextButton(onClick = aiCallbacks.onOpen) { Text("问 AI") }
                        TextButton(onClick = { showQuestionSheet = true }) { Text("题目") }
                        TextButton(onClick = { onToggleFavorite(state.currentQuestion.id) }) {
                            Text(if (isFavorite) "★ 已收藏" else "☆ 收藏")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (state.finished) {
                ResultContent(state = state, onRestart = onRestart, onExit = onExit)
            } else {
                QuestionPagerContent(
                    state = state,
                    onSelectOption = onSelectOption,
                    onConfirm = onConfirm,
                    onNext = onNext,
                    onGoToQuestion = onGoToQuestion,
                    onOpenAi = aiCallbacks.onOpen,
                    onRedo = onRedoQuestion,
                )
            }
        }
    }

    if (showQuestionSheet && !state.finished) {
        ModalBottomSheet(
            onDismissRequest = { showQuestionSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            QuestionSheet(
                state = state,
                onJump = { index ->
                    showQuestionSheet = false
                    onGoToQuestion(index)
                },
            )
        }
    }

    val aiChat = ai.chat
    if (aiChat != null) {
        AiChatSheet(
            chat = aiChat,
            settings = ai.settings,
            connection = ai.connection,
            callbacks = aiCallbacks,
            onDismissRequest = aiCallbacks.onClose,
        )
    }
}

/**
 * 顶部进度 + 可左右滑动的题目 Pager + 底部操作按钮。
 *
 * 状态同步（单向数据流，两条链路）：
 * - 滑动停下 → `snapshotFlow { settledPage }` → ViewModel [goToQuestion]
 * - ViewModel 改题号（「下一题」/ 抽屉跳转）→ `LaunchedEffect(currentIndex)` → Pager 滚到对应页
 */
@Composable
private fun QuestionPagerContent(
    state: QuizUiState,
    onSelectOption: (Int) -> Unit,
    onConfirm: () -> Unit,
    onNext: () -> Unit,
    onGoToQuestion: (Int) -> Unit,
    onOpenAi: () -> Unit,
    onRedo: () -> Unit,
) {
    val pagerState = rememberPagerState(initialPage = state.currentIndex, pageCount = { state.total })
    val scheme = MaterialTheme.colorScheme

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page -> onGoToQuestion(page) }
    }
    LaunchedEffect(state.currentIndex) {
        val target = state.currentIndex
        if (pagerState.currentPage != target) {
            if (abs(target - pagerState.currentPage) == 1) {
                pagerState.animateScrollToPage(target)
            } else {
                // 抽屉远距离跳转：直接定位，避免滚过几十页
                pagerState.scrollToPage(target)
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "第 ${state.currentIndex + 1} / ${state.total} 题",
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "已答对 ${state.correctCount} 题",
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.primary,
                )
            }
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { state.progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
                color = scheme.primary,
                trackColor = scheme.surfaceVariant,
            )
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            key = { page -> state.questions[page].id },
        ) { page ->
            QuestionPage(
                question = state.questions[page],
                answer = state.answerAt(page),
                onSelectOption = onSelectOption,
                onOpenAi = onOpenAi,
                onRedo = onRedo,
            )
        }

        BottomActionBar(state = state, onConfirm = onConfirm, onNext = onNext)
    }
}

/**
 * 渲染题干：普通段落 / 列表 / 代码块 / 行内代码 / 图形占位 按题库里的顺序依次排布。
 * 题目没有 {{figure}} 占位符但带图（旧数据）时，图形照旧追加在题干末尾。
 */
@Composable
private fun StemContent(question: Question, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val blocks = remember(question.stem) { parseStem(question.stem) }
    val hasFigureBlock = blocks.any { it is StemBlock.Figure }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        blocks.forEach { block ->
            when (block) {
                is StemBlock.Paragraph -> Text(
                    text = inlineCodeAnnotated(
                        text = block.text,
                        codeBackground = scheme.surfaceVariant,
                        codeColor = scheme.onSurface,
                    ),
                    style = MaterialTheme.typography.titleLarge,
                    lineHeight = 28.sp,
                    color = scheme.onBackground,
                )

                is StemBlock.Code -> StemCodeBlock(block.code)

                StemBlock.Figure -> if (question.figure != null) {
                    QuestionFigure(figure = question.figure)
                }
            }
        }
        if (!hasFigureBlock && question.figure != null) {
            QuestionFigure(figure = question.figure)
        }
    }
}

/** 代码块：等宽字体、保留缩进与换行；过长时横向滚动而不是折行 */
@Composable
private fun StemCodeBlock(code: String, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = scheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.5f)),
    ) {
        Text(
            text = code,
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp,
            lineHeight = 20.sp,
            color = scheme.onSurface,
            softWrap = false,
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 12.dp),
        )
    }
}

private sealed interface FigureState {
    data object Loading : FigureState
    data class Ready(val bitmap: ImageBitmap) : FigureState
    data object Failed : FigureState
}

/**
 * 题干下方的题目图形（由 tools/extract_figures.py 从原卷裁出，离线 WebP）。
 * 白底圆角卡片适配深色主题；点击进入全屏预览，支持双指缩放 / 拖动。
 */
@Composable
private fun QuestionFigure(figure: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val state by produceState<FigureState>(FigureState.Loading, figure) {
        val bitmap = withContext(Dispatchers.IO) {
            runCatching {
                context.assets.open(figure).use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
            }.getOrNull()
        }
        value = if (bitmap != null) FigureState.Ready(bitmap) else FigureState.Failed
    }
    var showFull by remember(figure) { mutableStateOf(false) }

    when (val s = state) {
        FigureState.Loading -> Box(
            modifier = modifier
                .fillMaxWidth()
                .height(110.dp),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
        }

        FigureState.Failed -> Text(
            text = "本题配有图形，但图片加载失败。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        is FigureState.Ready -> {
            val ratio = s.bitmap.width.toFloat() / s.bitmap.height
            val shape = RoundedCornerShape(12.dp)
            Surface(
                shape = shape,
                color = Color.White,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .clickable { showFull = true },
            ) {
                Image(
                    bitmap = s.bitmap,
                    contentDescription = "题目图形，点击查看大图",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(ratio),
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "点击图片可放大查看",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (showFull) {
                FigurePreviewDialog(bitmap = s.bitmap, onDismiss = { showFull = false })
            }
        }
    }
}

/** 图形全屏预览：双指缩放（1x–4x）+ 单指拖动，点空白处或「关闭」退出 */
@Composable
private fun FigurePreviewDialog(bitmap: ImageBitmap, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        var scale by remember { mutableFloatStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xF2121212))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                bitmap = bitmap,
                contentDescription = "题目图形大图",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp, vertical = 48.dp)
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 4f)
                            offset = if (scale > 1f) offset + pan else Offset.Zero
                        }
                    }
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    },
            )
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 24.dp, end = 8.dp),
            ) {
                Text(
                    text = "关闭",
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

/** 单页题目内容：题干、选项、判定后的解析卡（每页各自可上下滚动） */
@Composable
private fun QuestionPage(
    question: Question,
    answer: QuestionAnswer,
    onSelectOption: (Int) -> Unit,
    onOpenAi: () -> Unit,
    onRedo: () -> Unit,
) {
    val quizColors = MaterialTheme.quizColors
    val scheme = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Tag(
                text = question.subject,
                container = scheme.primaryContainer,
                content = scheme.onPrimaryContainer,
            )
            Spacer(Modifier.width(8.dp))
            Tag(
                text = question.label,
                container = scheme.surfaceVariant,
                content = scheme.onSurfaceVariant,
            )
            if (question.hasFigure) {
                Spacer(Modifier.width(8.dp))
                Tag(
                    text = "含图表",
                    container = scheme.tertiaryContainer,
                    content = scheme.onTertiaryContainer,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        StemContent(question = question)
        Spacer(Modifier.height(18.dp))

        question.options.forEachIndexed { index, option ->
            OptionItem(
                index = index,
                text = option,
                visual = optionVisual(
                    index = index,
                    question = question,
                    selectedOption = answer.selectedOption,
                    answered = answer.judged,
                ),
                enabled = !answer.judged,
                onClick = { onSelectOption(index) },
            )
            Spacer(Modifier.height(10.dp))
        }

        AnimatedVisibility(visible = answer.judged) {
            val selected = answer.selectedOption ?: -1
            ExplanationCard(
                question = question,
                answeredRight = selected == question.answerIndex,
                quizColors = quizColors,
                onAskAi = onOpenAi,
                onRedo = onRedo,
            )
        }
        Spacer(Modifier.height(12.dp))
    }
}

/** 底部固定操作区：未判题显示「确定」，已判题显示「下一题 / 查看结果」 */
@Composable
private fun BottomActionBar(
    state: QuizUiState,
    onConfirm: () -> Unit,
    onNext: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    if (state.answered) {
        Button(
            onClick = onNext,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp)
                .height(50.dp),
            shape = RoundedCornerShape(14.dp),
        ) {
            Text(
                text = if (state.isLastQuestion) "查看结果" else "下一题",
                style = MaterialTheme.typography.titleMedium,
            )
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
        ) {
            Text(
                text = if (state.canConfirm) {
                    "已选 ${Question.letterOf(state.selectedOption ?: 0)}，点击「确定」判题"
                } else {
                    "选好答案后点「确定」；左右滑动可切换上下题"
                },
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
            )
            Button(
                onClick = onConfirm,
                enabled = state.canConfirm,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(text = "确定", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** 题目抽屉：所有题目序号网格，当前题 / 答对 / 答错 / 未判 用颜色区分，点题号跳转 */
@Composable
private fun QuestionSheet(state: QuizUiState, onJump: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val quiz = MaterialTheme.quizColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "题目列表",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "已答 ${state.judgedCount} 题 · 共 ${state.total} 题",
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            SheetLegend(color = scheme.primary, label = "当前")
            SheetLegend(color = quiz.correct, label = "答对")
            SheetLegend(color = quiz.wrong, label = "答错")
            SheetLegend(color = scheme.outlineVariant, label = "未判")
        }
        Spacer(Modifier.height(14.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(6),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp),
        ) {
            items(count = state.total) { index ->
                SheetNumberCell(index = index, state = state, onClick = { onJump(index) })
            }
        }
    }
}

@Composable
private fun SheetLegend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SheetNumberCell(index: Int, state: QuizUiState, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val quiz = MaterialTheme.quizColors
    val answer = state.answerAt(index)
    val isCurrent = index == state.currentIndex
    val shape = RoundedCornerShape(10.dp)
    val container: Color
    val content: Color
    val borderColor: Color
    when {
        isCurrent -> {
            container = scheme.primary
            content = scheme.onPrimary
            borderColor = scheme.primary
        }
        answer.judged && answer.correct -> {
            container = quiz.correctContainer
            content = quiz.correct
            borderColor = quiz.correct
        }
        answer.judged -> {
            container = quiz.wrongContainer
            content = quiz.wrong
            borderColor = quiz.wrong
        }
        else -> {
            container = scheme.surface
            content = scheme.onSurfaceVariant
            borderColor = scheme.outlineVariant
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(shape)
            .background(container)
            .border(1.dp, borderColor, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "${index + 1}",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
            color = content,
        )
    }
}

@Composable
private fun Tag(text: String, container: Color, content: Color) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = content,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(container)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** 一个选项的配色方案，由 [optionVisual] 根据作答状态算出来 */
private data class OptionVisual(
    val container: Color,
    val border: Color,
    val borderWidth: Dp,
    val content: Color,
    val badgeContainer: Color,
    val badgeContent: Color,
    val tag: String?,
    val tagColor: Color,
)

@Composable
private fun optionVisual(
    index: Int,
    question: Question,
    selectedOption: Int?,
    answered: Boolean,
): OptionVisual {
    val scheme = MaterialTheme.colorScheme
    val quiz = MaterialTheme.quizColors

    return when {
        // 还没点「确定」：选中的选项用主题色高亮，但还不能看出对错
        !answered && index == selectedOption -> OptionVisual(
            container = scheme.primaryContainer,
            border = scheme.primary,
            borderWidth = 1.5.dp,
            content = scheme.onPrimaryContainer,
            badgeContainer = scheme.primary,
            badgeContent = scheme.onPrimary,
            tag = "已选",
            tagColor = scheme.primary,
        )

        !answered -> OptionVisual(
            container = scheme.surface,
            border = scheme.outlineVariant,
            borderWidth = 1.dp,
            content = scheme.onSurface,
            badgeContainer = scheme.surfaceVariant,
            badgeContent = scheme.onSurfaceVariant,
            tag = null,
            tagColor = scheme.onSurfaceVariant,
        )

        // 正确答案始终标绿：不管用户选没选对，都要能一眼看到正确答案
        index == question.answerIndex -> OptionVisual(
            container = quiz.correctContainer,
            border = quiz.correct,
            borderWidth = 1.5.dp,
            content = scheme.onSurface,
            badgeContainer = quiz.correct,
            badgeContent = quiz.correctContainer,
            tag = if (index == selectedOption) "答对了" else "正确答案",
            tagColor = quiz.correct,
        )

        // 用户选中的错误答案标红
        index == selectedOption -> OptionVisual(
            container = quiz.wrongContainer,
            border = quiz.wrong,
            borderWidth = 1.5.dp,
            content = scheme.onSurface,
            badgeContainer = quiz.wrong,
            badgeContent = quiz.wrongContainer,
            tag = "你的选择",
            tagColor = quiz.wrong,
        )

        // 其余选项淡化
        else -> OptionVisual(
            container = scheme.surface,
            border = scheme.outlineVariant,
            borderWidth = 1.dp,
            content = scheme.onSurfaceVariant,
            badgeContainer = scheme.surfaceVariant,
            badgeContent = scheme.onSurfaceVariant,
            tag = null,
            tagColor = scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun OptionItem(
    index: Int,
    text: String,
    visual: OptionVisual,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(visual.container)
            .border(BorderStroke(visual.borderWidth, visual.border), shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(visual.badgeContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = Question.letterOf(index),
                style = MaterialTheme.typography.labelLarge,
                color = visual.badgeContent,
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = visual.content,
            lineHeight = 22.sp,
            modifier = Modifier.weight(1f),
        )
        if (visual.tag != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = visual.tag,
                style = MaterialTheme.typography.labelMedium,
                color = visual.tagColor,
            )
        }
    }
}

@Composable
private fun ExplanationCard(
    question: Question,
    answeredRight: Boolean,
    quizColors: QuizColors,
    onAskAi: () -> Unit,
    onRedo: () -> Unit,
) {
    val accent = if (answeredRight) quizColors.correct else quizColors.wrong
    val container = if (answeredRight) quizColors.correctContainer else quizColors.wrongContainer
    val explanation = question.explanation.trim()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(container)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (answeredRight) "回答正确" else "回答错误",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = accent,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "正确答案：${question.answerLetter}",
                style = MaterialTheme.typography.labelLarge,
                color = accent,
            )
        }
        Spacer(Modifier.height(8.dp))
        if (explanation.isNotEmpty()) {
            // 参考解析：支持 `行内代码` 的轻量渲染
            Text(
                text = inlineCodeAnnotated(
                    text = explanation,
                    codeBackground = MaterialTheme.colorScheme.surfaceVariant,
                    codeColor = MaterialTheme.colorScheme.onSurface,
                ),
                style = MaterialTheme.typography.bodyMedium,
                lineHeight = 22.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "参考解析 · 由 AI 生成，仅供学习参考",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text(
                text = "题库暂未收录本题的文字解析，正确答案是 ${question.answerLetter}。",
                style = MaterialTheme.typography.bodyMedium,
                lineHeight = 22.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "还没搞懂这道题？",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onRedo,
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier.height(36.dp),
            ) {
                Text(
                    text = "重做本题",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(2.dp))
            OutlinedButton(
                onClick = onAskAi,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = accent),
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier.height(36.dp),
            ) {
                Text(text = "问 AI 讲解", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun ResultContent(
    state: QuizUiState,
    onRestart: () -> Unit,
    onExit: () -> Unit,
) {
    val judged = state.judgedCount
    val accuracy = if (judged == 0) 0 else state.correctCount * 100 / judged
    val tip = when {
        accuracy >= 80 -> "掌握得不错，可以换一个科目或年份继续刷"
        accuracy >= 60 -> "基本掌握，建议把错题本里的题再做一遍"
        else -> "别着急，先把每道题的解析读一遍，再刷一次"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Spacer(Modifier.height(24.dp))
        Text(
            text = "练习完成",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(24.dp))
        Box(
            modifier = Modifier
                .size(150.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "${state.correctCount} / $judged",
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = "答对 / 已答",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
        Spacer(Modifier.height(24.dp))
        Text(
            text = "正确率 $accuracy%",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = tip,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(32.dp))
        Button(
            onClick = onRestart,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = RoundedCornerShape(14.dp),
        ) {
            Text(text = "再刷一遍", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = onExit,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = RoundedCornerShape(14.dp),
        ) {
            Text(text = "返回刷题", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(24.dp))
    }
}

private val previewQuestions = listOf(
    Question(
        id = 202501L,
        year = 2025,
        number = 1,
        subject = Subjects.DATA_STRUCTURE,
        stem = "下列程序段的时间复杂度是______。\n\n```\nint count=0, i, j;\nfor(i=1; i*i<=n; i++)\n    for(j=1; j<=i; j++)\n        count ++;\n```",
        options = listOf("O(log n)", "O(n)", "O(n log n)", "O(n^2)"),
        answerIndex = 1,
    ),
    Question(
        id = 202512L,
        year = 2025,
        number = 12,
        subject = Subjects.COMPUTER_ORGANIZATION,
        stem = "已知一个带头结点的双向循环链表 L，结点结构为 `prev | data | next`。下列说法正确的是______。\n\nI. 说法一\nII. 说法二\nIII. 说法三",
        options = listOf("2^15 – 1", "2^15 + 1", "2^32 – 2^15 – 1", "2^32 – 2^15 + 1"),
        answerIndex = 3,
    ),
)

@Preview(name = "未选择（确定不可点）", showBackground = true, widthDp = 390, heightDp = 840)
@Composable
private fun QuizScreenPreview() {
    QuizAppTheme {
        QuizScreen(
            state = QuizUiState(questions = previewQuestions),
            title = "数据结构",
            favoriteIds = setOf(202501L),
            onSelectOption = {},
            onConfirm = {},
            onNext = {},
            onGoToQuestion = {},
            onRestart = {},
            onExit = {},
            onToggleFavorite = {},
        )
    }
}

@Preview(name = "已选待确定", showBackground = true, widthDp = 390, heightDp = 840)
@Composable
private fun QuizScreenSelectedPreview() {
    QuizAppTheme {
        QuizScreen(
            state = QuizUiState(
                questions = previewQuestions,
                answers = mapOf(0 to QuestionAnswer(selectedOption = 0)),
            ),
            title = "数据结构",
            favoriteIds = emptySet(),
            onSelectOption = {},
            onConfirm = {},
            onNext = {},
            onGoToQuestion = {},
            onRestart = {},
            onExit = {},
            onToggleFavorite = {},
        )
    }
}

@Preview(name = "答错后的界面", showBackground = true, widthDp = 390, heightDp = 840)
@Composable
private fun QuizScreenAnsweredPreview() {
    QuizAppTheme {
        QuizScreen(
            state = QuizUiState(
                questions = previewQuestions,
                answers = mapOf(0 to QuestionAnswer(selectedOption = 0, judged = true, correct = false)),
            ),
            title = "数据结构",
            favoriteIds = emptySet(),
            onSelectOption = {},
            onConfirm = {},
            onNext = {},
            onGoToQuestion = {},
            onRestart = {},
            onExit = {},
            onToggleFavorite = {},
        )
    }
}

@Preview(name = "结算页", showBackground = true, widthDp = 390, heightDp = 840)
@Composable
private fun QuizResultPreview() {
    QuizAppTheme {
        QuizScreen(
            state = QuizUiState(
                questions = previewQuestions,
                answers = mapOf(
                    0 to QuestionAnswer(selectedOption = 0, judged = true, correct = false),
                    1 to QuestionAnswer(selectedOption = 3, judged = true, correct = true),
                ),
                finished = true,
            ),
            title = "数据结构",
            favoriteIds = emptySet(),
            onSelectOption = {},
            onConfirm = {},
            onNext = {},
            onGoToQuestion = {},
            onRestart = {},
            onExit = {},
            onToggleFavorite = {},
        )
    }
}
