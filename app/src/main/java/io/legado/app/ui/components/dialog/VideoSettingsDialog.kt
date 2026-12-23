package io.legado.app.ui.components.dialog

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens

/**
 * 视频播放设置弹窗（旧 `dialog_video_settings` / `SettingsDialog` 重写）。
 *
 * 旧宿主行为对照：
 * - 自动播放、默认悬浮窗、开局全屏、底部进度条四个勾选；开局全屏仅在自动播放开启时可见；
 * - 长按速度行点击打开速度步进盘（旧 `NumberPickerDialog`），当前速度文案由宿主灌入；
 * - 勾选状态直写播放配置，落盘归宿主配置层。
 *
 * 形参纪律：只收状态快照与回调；不接 VideoPlay 单例 / Context / SP。
 */

/** 视频设置状态快照。 */
data class VideoSettingsState(
    val autoPlay: Boolean,
    val defaultFloatWindow: Boolean,
    val startFull: Boolean,
    val fullBottomProgress: Boolean,
    val pressSpeedLabel: String,
    /** 当前解码策略文案：自动 / 强制硬解 / 强制软解 */
    val decodeStrategyLabel: String,
    /** 当前解码器名（未起播为 —） */
    val codecName: String,
    /** 硬解 / 软解 / 未知 */
    val codecKindLabel: String,
    /** 回落状态文案 */
    val fallbackLabel: String,
    val droppedFrames: Int,
    val rebufferCount: Int,
)

/**
 * @param onAutoPlayChange 自动播放勾选变更
 * @param onFloatWindowChange 默认悬浮窗勾选变更
 * @param onStartFullChange 开局全屏勾选变更
 * @param onProgressChange 底部进度条勾选变更
 * @param onOpenSpeedPicker 打开长按速度步进盘
 * @param onCycleDecodeStrategy 循环切换解码策略（自动 → 强制硬解 → 强制软解）
 * @param onDismiss 关闭弹窗
 */
@Composable
fun VideoSettingsDialog(
    state: VideoSettingsState,
    onAutoPlayChange: (Boolean) -> Unit,
    onFloatWindowChange: (Boolean) -> Unit,
    onStartFullChange: (Boolean) -> Unit,
    onProgressChange: (Boolean) -> Unit,
    onOpenSpeedPicker: () -> Unit,
    onCycleDecodeStrategy: () -> Unit,
    onDismiss: () -> Unit,
) {
    DialogPanel {
        DialogHeader(title = "播放设置", onClose = onDismiss)

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            DialogCheckRow(
                label = "自动播放",
                checked = state.autoPlay,
                onCheckedChange = onAutoPlayChange,
            )
            DialogCheckRow(
                label = "默认悬浮窗",
                checked = state.defaultFloatWindow,
                onCheckedChange = onFloatWindowChange,
            )
            // 旧宿主：自动播放关闭时隐藏「开局全屏」行
            if (state.autoPlay) {
                DialogCheckRow(
                    label = "开局全屏",
                    checked = state.startFull,
                    onCheckedChange = onStartFullChange,
                )
            }
            DialogCheckRow(
                label = "底部进度条",
                checked = state.fullBottomProgress,
                onCheckedChange = onProgressChange,
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenSpeedPicker)
                    .padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    "长按速度",
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 16.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                    modifier = Modifier.weight(1f),
                )
                BasicText(
                    state.pressSpeedLabel,
                    style = TextStyle(
                        color = ComponentTokens.textSecondary,
                        fontSize = 15.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onCycleDecodeStrategy)
                    .padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    "解码策略",
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 16.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                    modifier = Modifier.weight(1f),
                )
                BasicText(
                    state.decodeStrategyLabel,
                    style = TextStyle(
                        color = ComponentTokens.textSecondary,
                        fontSize = 15.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
            }
            DialogSectionLabel("解码器状态")
            BasicText(
                "解码器：${state.codecName}（${state.codecKindLabel}）",
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 13.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
            BasicText(
                "回落：${state.fallbackLabel}｜掉帧：${state.droppedFrames}｜缓冲：${state.rebufferCount}",
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 13.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            DialogGhostButton("关闭", onClick = onDismiss)
        }
    }
}
