package io.legado.app.ui.components.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * 自动阅读控制条弹窗（对应旧 `dialog_auto_read.xml`）。
 *
 * 旧链路口径（AutoReadDialog.kt）：
 * - 语速滑杆：1..120，现值以 `{n}s` 回显；松手落 `ReadBookConfig.autoReadSpeed` 并刷新 TTS 语速；
 * - 目录按钮：回调 `openChapterList()`；
 * - 主菜单按钮：回调 `showMenuBar()` 后关闭；
 * - 停止按钮：回调 `autoPageStop()` 后关闭；
 * - 设置按钮：拉起页面动画配置页。
 *
 * 本组件只收纯展示状态与回调；图标以自绘 glyph 表达，不进位图 / Context / VM。
 */
data class AutoReadState(
    val speed: Int,
    val minSpeed: Int = 1,
    val maxSpeed: Int = 120,
    val title: String = "Auto scroll speed",
    val catalogLabel: String = "Chapters",
    val mainMenuLabel: String = "Main menu",
    val stopLabel: String = "Stop",
    val settingLabel: String = "Settings",
)

@Composable
fun AutoReadDialog(
    state: AutoReadState,
    onSpeedChange: (Int) -> Unit,
    onOpenCatalog: () -> Unit,
    onOpenMainMenu: () -> Unit,
    onOpenSettings: () -> Unit,
    onStopAutoRead: () -> Unit,
    onDismiss: () -> Unit,
) {
    DialogPanel {
        DialogHeader(title = state.title, onClose = onDismiss)

        DialogSliderRow(
            title = state.title,
            value = state.speed.coerceIn(state.minSpeed, state.maxSpeed),
            max = state.maxSpeed,
            onValueChange = onSpeedChange,
            valueLabel = "${state.speed}s",
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            DialogIconButton(glyph = "≡", label = state.catalogLabel, onClick = onOpenCatalog)
            DialogIconButton(glyph = "☰", label = state.mainMenuLabel, onClick = onOpenMainMenu)
            DialogIconButton(glyph = "■", label = state.stopLabel, onClick = onStopAutoRead)
            DialogIconButton(glyph = "⚙", label = state.settingLabel, onClick = onOpenSettings)
        }
    }
}
