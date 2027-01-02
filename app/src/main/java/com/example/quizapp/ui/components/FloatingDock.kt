package com.example.quizapp.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.quizapp.R
import com.example.quizapp.ui.theme.QuizAppTheme

/** 底部悬浮 Dock 的两个入口 */
enum class DockTab(val label: String, @DrawableRes val iconRes: Int) {
    Quiz("刷题", R.drawable.ic_dock_quiz),
    Home("主页", R.drawable.ic_dock_home),
}

/**
 * 底部悬浮 Dock：居中胶囊 + 轻微阴影，悬浮在底部导航栏上方（左右透明区域不挡内容）。
 * <p>放在各页面 Scaffold 的 bottomBar 槽里：Scaffold 会把它的高度计入 innerPadding，
 * 页面内容与 Snackbar 自动避让；胶囊距底部导航条约 10dp，距屏幕左右两侧留白、不贴边。</p>
 *
 * @param selected 当前选中的入口（主页 / 列表页选中 [DockTab.Home]，刷题页选中 [DockTab.Quiz]）
 * @param onSelect 点击入口的回调（由根组件接到 ViewModel：主页 → goHome，刷题 → openQuickPractice）
 */
@Composable
fun FloatingDock(
    selected: DockTab,
    onSelect: (DockTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(top = 6.dp, bottom = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(30.dp),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 3.dp,
            shadowElevation = 10.dp,
            border = androidx.compose.foundation.BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
            ),
        ) {
            Row(
                modifier = Modifier.padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DockTab.entries.forEach { tab ->
                    DockItem(
                        tab = tab,
                        selected = tab == selected,
                        onClick = { onSelect(tab) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DockItem(
    tab: DockTab,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val container by animateColorAsState(
        targetValue = if (selected) scheme.primaryContainer else Color.Transparent,
        label = "dockContainer",
    )
    val content by animateColorAsState(
        targetValue = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
        label = "dockContent",
    )
    val shape = RoundedCornerShape(24.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(container)
            .selectable(selected = selected, onClick = onClick, role = Role.Tab)
            .padding(horizontal = 24.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(
            painter = painterResource(tab.iconRes),
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = tab.label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = content,
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 110)
@Composable
private fun FloatingDockHomePreview() {
    QuizAppTheme {
        FloatingDock(selected = DockTab.Home, onSelect = {})
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 110)
@Composable
private fun FloatingDockQuizPreview() {
    QuizAppTheme {
        FloatingDock(selected = DockTab.Quiz, onSelect = {})
    }
}
