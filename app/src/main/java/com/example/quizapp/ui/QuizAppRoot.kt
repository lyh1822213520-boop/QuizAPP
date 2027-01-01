package com.example.quizapp.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.quizapp.QuizApplication
import com.example.quizapp.ui.ai.AiCallbacks
import com.example.quizapp.ui.ai.AiUiState
import com.example.quizapp.ui.home.HomeScreen
import com.example.quizapp.ui.list.QuestionListScreen
import com.example.quizapp.ui.quiz.QuizScreen

/**
 * 应用根组件：根据 [Screen] 切换首页 / 刷题页 / 错题本 / 收藏。
 * ViewModel 由 Application 里的依赖容器手工创建，不依赖 Hilt。
 */
@Composable
fun QuizAppRoot() {
    val app = LocalContext.current.applicationContext as QuizApplication
    val viewModel: AppViewModel = viewModel(
        factory = AppViewModel.factory(app.repository, app.aiClient, app.aiSettingsStore),
    )

    val screen by viewModel.screen.collectAsStateWithLifecycle()
    val home by viewModel.home.collectAsStateWithLifecycle()
    val session by viewModel.session.collectAsStateWithLifecycle()
    val sessionTitle by viewModel.sessionTitle.collectAsStateWithLifecycle()
    val favoriteIds by viewModel.favoriteIds.collectAsStateWithLifecycle()
    val wrongQuestions by viewModel.wrongQuestions.collectAsStateWithLifecycle()
    val favoriteQuestions by viewModel.favoriteQuestions.collectAsStateWithLifecycle()
    val aiChat by viewModel.aiChat.collectAsStateWithLifecycle()
    val aiSettings by viewModel.aiSettings.collectAsStateWithLifecycle()
    val aiConnection by viewModel.aiConnection.collectAsStateWithLifecycle()
    val aiState = AiUiState(chat = aiChat, settings = aiSettings, connection = aiConnection)
    val aiCallbacks = remember(viewModel) {
        AiCallbacks(
            onOpen = viewModel::openAiChat,
            onClose = viewModel::closeAiChat,
            onAsk = viewModel::askAi,
            onStop = viewModel::stopAi,
            onRetry = viewModel::retryAi,
            onClear = viewModel::clearAiChat,
            onSaveSettings = viewModel::saveAiSettings,
            onTestConnection = viewModel::testAiConnection,
            onResetConnection = viewModel::resetAiConnection,
        )
    }

    // 系统返回键：子页面一律回到首页
    BackHandler(enabled = screen != Screen.Home) { viewModel.goHome() }

    when (screen) {
        Screen.Home -> HomeScreen(
            state = home,
            onSubjectClick = viewModel::openSubject,
            onOpenWrongBook = viewModel::openWrongBook,
            onOpenFavorites = viewModel::openFavorites,
            onResetProgress = viewModel::resetProgress,
            onRetry = viewModel::retryLoading,
        )

        Screen.Quiz -> {
            val state = session
            if (state != null) {
                QuizScreen(
                    state = state,
                    title = sessionTitle,
                    favoriteIds = favoriteIds,
                    onSelectOption = viewModel::selectOption,
                    onConfirm = viewModel::confirmAnswer,
                    onNext = viewModel::nextQuestion,
                    onGoToQuestion = viewModel::goToQuestion,
                    onRestart = viewModel::restartSession,
                    onExit = viewModel::goHome,
                    onToggleFavorite = viewModel::toggleFavorite,
                    onRedoQuestion = viewModel::redoCurrentQuestion,
                    ai = aiState,
                    aiCallbacks = aiCallbacks,
                )
            }
        }

        Screen.WrongBook -> QuestionListScreen(
            title = "错题本",
            questions = wrongQuestions,
            favoriteIds = favoriteIds,
            emptyHint = "还没有错题。刷题时答错的题会自动收进这里；之后重做答对，就会自动移出。",
            actionLabel = "开始重做",
            onStart = viewModel::startWrongPractice,
            onToggleFavorite = viewModel::toggleFavorite,
            onBack = viewModel::goHome,
        )

        Screen.Favorites -> QuestionListScreen(
            title = "我的收藏",
            questions = favoriteQuestions,
            favoriteIds = favoriteIds,
            emptyHint = "还没有收藏的题。刷题时点右上角的「☆ 收藏」，就能把题目存到这里集中复习。",
            actionLabel = "开始练习",
            onStart = viewModel::startFavoritePractice,
            onToggleFavorite = viewModel::toggleFavorite,
            onBack = viewModel::goHome,
        )
    }
}
