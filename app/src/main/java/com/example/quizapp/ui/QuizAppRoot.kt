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
import com.example.quizapp.ui.components.DockTab
import com.example.quizapp.ui.home.HomeScreen
import com.example.quizapp.ui.list.QuestionListScreen
import com.example.quizapp.ui.practice.PracticeScreen
import com.example.quizapp.ui.quiz.QuizScreen

/**
 * 应用根组件：按 [Screen] 切换页面，ViewModel 由 Application 里的依赖容器手工创建，不依赖 Hilt。
 *
 * 页面结构：
 * - 底部 Dock 两个主 Tab：**刷题**（[Screen.Practice]，408 统考真题主页面，App 启动默认页）与 **主页**（[Screen.Home]，目前只放登录）
 * - 刷题侧子页面：[Screen.Quiz]（刷题会话）、[Screen.WrongBook]（错题本）、[Screen.Favorites]（我的收藏）
 * - 系统返回键 / 会话「退出」/ 列表「返回」统一回到刷题页
 */
@Composable
fun QuizAppRoot() {
    val app = LocalContext.current.applicationContext as QuizApplication
    val viewModel: AppViewModel = viewModel(
        factory = AppViewModel.factory(
            app.repository,
            app.aiClient,
            app.aiSettingsStore,
            app.backendClient,
            app.backendSessionStore,
        ),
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
    val backend by viewModel.backend.collectAsStateWithLifecycle()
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
    val onSelectDockTab: (DockTab) -> Unit = remember(viewModel) {
        { tab ->
            when (tab) {
                DockTab.Quiz -> viewModel.goPractice() // 刷题：回到 408 真题主页面
                DockTab.Home -> viewModel.goHome() // 主页：目前只放登录
            }
        }
    }

    // 系统返回键：只要不在刷题主页面，一律先回到刷题页
    BackHandler(enabled = screen != Screen.Practice) { viewModel.goPractice() }

    when (screen) {
        Screen.Home -> HomeScreen(
            backend = backend,
            onBackendLogin = viewModel::loginBackend,
            onBackendLogout = viewModel::logoutBackend,
            onBackendMessageShown = viewModel::consumeBackendMessage,
            onClearBackendError = viewModel::clearBackendError,
            onSelectTab = onSelectDockTab,
        )

        Screen.Practice -> PracticeScreen(
            state = home,
            onSubjectClick = viewModel::openSubject,
            onOpenWrongBook = viewModel::openWrongBook,
            onOpenFavorites = viewModel::openFavorites,
            onResetProgress = viewModel::resetProgress,
            onRetry = viewModel::retryLoading,
            onSelectTab = onSelectDockTab,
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
                    onExit = viewModel::goPractice,
                    onToggleFavorite = viewModel::toggleFavorite,
                    onRedoQuestion = viewModel::redoCurrentQuestion,
                    ai = aiState,
                    aiCallbacks = aiCallbacks,
                    onSelectTab = onSelectDockTab,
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
            onBack = viewModel::goPractice,
            onSelectTab = onSelectDockTab,
        )

        Screen.Favorites -> QuestionListScreen(
            title = "我的收藏",
            questions = favoriteQuestions,
            favoriteIds = favoriteIds,
            emptyHint = "还没有收藏的题。刷题时点右上角的「☆ 收藏」，就能把题目存到这里集中复习。",
            actionLabel = "开始练习",
            onStart = viewModel::startFavoritePractice,
            onToggleFavorite = viewModel::toggleFavorite,
            onBack = viewModel::goPractice,
            onSelectTab = onSelectDockTab,
        )
    }
}
