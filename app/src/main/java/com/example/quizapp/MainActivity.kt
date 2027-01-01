package com.example.quizapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.quizapp.ui.QuizAppRoot
import com.example.quizapp.ui.theme.QuizAppTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 内容延伸到状态栏/导航栏后面，由各页面 Scaffold 自己处理安全区
        enableEdgeToEdge()
        setContent {
            QuizAppTheme {
                QuizAppRoot()
            }
        }
    }
}
