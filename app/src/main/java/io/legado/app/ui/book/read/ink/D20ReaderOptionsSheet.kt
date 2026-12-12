package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.FrostPanel
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkHalfSheet

/**
 * D20 阅读设置半屏汇总面板（交付 1–6 的壳层挂载点 + patch210 三簇面板挂载槽）。
 *
 * 把模式 / 主题 / 目录 / 高亮 / 书摘 / 计时六簇面板，连同全书搜索 / 高亮笔记 / 脚注
 * 三簇面板装进既有 [InkHalfSheet]；状态真值在 [InkReadController] 持有的各状态件，
 * 本件只做装配与回调转发，不另存第二份状态。
 *
 * 复用约束：控件只取既有 InkButton / InkHalfSheet / InkEmptyState；颜色只取 token；
 * 动效守组件弹簧铁律，本件不另设 tween / linear。
 *
 * 可达路径：阅读页底栏「菜单」→ [InkBottomBar.onMenu] → Activity 置本面板可见 →
 * 本半屏展开；面板内「正文编辑」回退既有内容编辑半屏。
 */
@Composable
fun D20ReaderOptionsSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    controller: InkReadController,
    onPickChapter: (Int) -> Unit,
    onShare: (ShareExportRequest) -> Unit,
    onEditContent: () -> Unit,
    onOpenCompare: () -> Unit,
    onPickBatch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progress = ReadingProgressUi.from(controller.timer)
    val goals = controller.timer.goals()

    InkHalfSheet(
        visible = visible,
        onDismiss = onDismiss,
        title = "阅读设置",
        modifier = modifier,
        content = {
            // X56 设置面板磨砂：复用组件库 FrostPanel（frostGlass 真实层模糊 + 暖金 1dp 描边），
            // 滚动槽位原样透传，不另写半透明纯色背板。
            FrostPanel(
                shape = RoundedCornerShape(ComponentTokens.sheetRadius),
            ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                // 交付 1：古今排版模式（位置快照保留）；X6：竖排支线开关 + 回退提示承接。
                D20ModePanel(
                    state = controller.modeState,
                    onToggle = { controller.toggleMode() },
                    verticalEnabled = controller.verticalEnabled,
                    onToggleVertical = { controller.toggleVertical() },
                    fallbackHint = controller.verticalFallbackHint,
                )
                // 对照阅读入口（双列 overlay 未建期间置灰；available 判据待数据通道接入）。
                D20CompareEntryPanel()
                // 交付 2：阅读主题（底色 / 烛光 / 暗角开关承接）。
                D20ThemePanel(state = controller.themeState)
                // 交付 2b：烛光观感三参数（亮度 / 暖度 / 暗角）+ 三档预设；与主题共用同一状态件。
                D20CandlePanel(state = controller.themeState)
                // 交付 3：目录形态（方向随预设；选中项与滚动锚定保留）。
                D20TocPanel(state = controller.tocState, onPick = onPickChapter)
                // 交付 5：高亮类型选择（映射既有 HighlightStyle 族）。
                D20HighlightPanel(state = controller.highlightMenu)
                // 交付 4：书摘分享；卡面快照取控制器持有的预览状态机，面板不另算一份。
                D20SharePanel(
                    state = controller.shareEntry,
                    preview = controller.sharePreview,
                    onConfirm = onShare,
                    onPickBatch = onPickBatch,
                )
                // 交付 6：计时进度展示 + 目标录入。
                D20TimerPanel(
                    progress = progress,
                    goals = goals,
                    onSaveGoals = { saved ->
                        controller.timer.setGoals(
                            dailyMinutes = saved.dailyMinutes,
                            weeklyDays = saved.weeklyDays,
                        )
                    },
                )
                // patch210 三簇面板：全书搜索 / 高亮笔记 / 脚注（汇总件统一挂载，不再缺槽）。
                InkReaderBatchPanels(controller = controller)
                // 既有正文编辑入口（B31 承接件）保留可达，不被 D20 面板顶替。
                InkButton(
                    text = "正文编辑",
                    onClick = onEditContent,
                    modifier = Modifier.fillMaxWidth(),
                    variant = InkButtonVariant.GHOST,
                )
                // 换源入口：打开既有换源半屏（SourceCompareSheetDialog）；点选落库走既有
                // changeSource 链路，换源后按 durChapterIndex + durChapterPos 字符锚点回位。
                InkButton(
                    text = "换源",
                    onClick = onOpenCompare,
                    modifier = Modifier.fillMaxWidth(),
                    variant = InkButtonVariant.GHOST,
                )
            }
            }
        },
    )
}
