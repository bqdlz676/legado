package io.legado.app.ui.book.manga.ink

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.ui.book.read.ink.frostedSurface
import io.legado.app.ui.motion.contract.springSpecFor

/**
 * 章节多选 · 批量离线缓存面板（Compose 新壳重画；语义对齐旧版 showBookDownloadDialog）。
 *
 * 旧版是「起止章号」范围对话框，经 CacheBook 既有服务链路落盘；本壳在其语义上补全多选：
 * 逐章勾选 / 全选 / 反选 / 按起止范围纳入，行内标注「已缓存」。确认后选中章节索引交宿主，
 * 由宿主按连续段分组走既有下载链路，本层不直连模型 / 服务。
 *
 * 弹簧口径：侧滑复用 MotionSpec.PANEL（REVEAL 360 / 0.80，350ms 档），遮罩淡入淡走出 InkTokens.DURATION_MASK。
 */
@Composable
fun MangaDownloadPanel(
    visible: Boolean,
    state: MangaUiState,
    onDownload: (List<Int>) -> Unit,
    onCancelDownload: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(enabled = visible) { onDismiss() }

    // 选中索引在面板内部持有；关闭即丢弃，下次打开由宿主重灌章节快照。
    var selection by remember { mutableStateOf(emptySet<Int>()) }
    // 范围选择起止（1 基章号，仅面板内展示用；落盘索引由宿主换算 0 基）。
    var rangeStart by remember { mutableStateOf(1) }
    var rangeEnd by remember { mutableStateOf(state.downloadChapters.size.coerceAtLeast(1)) }
    // 每次展开清空上次勾选，对齐旧版对话框每次打开重新选择的语义。
    LaunchedEffect(visible) {
        if (visible) {
            selection = emptySet()
            rangeStart = 1
            rangeEnd = state.downloadChapters.size.coerceAtLeast(1)
        }
    }

    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(animationSpec = androidx.compose.animation.core.tween(InkTokens.DURATION_MASK)),
        exit = fadeOut(animationSpec = androidx.compose.animation.core.tween(InkTokens.DURATION_MASK)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(InkTokens.BG_OVERLAY)
                .clickable { onDismiss() },
        )
    }

    val panelSpring = springSpecFor("PANEL", false)
    AnimatedVisibility(
        visible = visible,
        modifier = Modifier.fillMaxSize(),
        enter = slideInHorizontally(
            animationSpec = spring(
                dampingRatio = panelSpring.dampingRatio,
                stiffness = panelSpring.stiffness,
            ),
            initialOffsetX = { it },
        ),
        exit = slideOutHorizontally(
            animationSpec = spring(
                dampingRatio = panelSpring.dampingRatio,
                stiffness = panelSpring.stiffness,
            ),
            targetOffsetX = { it },
        ),
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
            Column(
                modifier = Modifier
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .fillMaxHeight()
                    .width(300.dp)
                    .frostedSurface(RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp))
                    .border(1.5.dp, InkTokens.BRAND_GOLD.copy(alpha = 0.55f),
                        RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 20.dp),
                verticalArrangement = Arrangement.Top,
            ) {
                BasicText(
                    text = "批量离线缓存",
                    style = TextStyle(
                        fontFamily = InkFonts.composeTitleFamily,
                        fontSize = 16.sp,
                        color = InkTokens.TEXT_PRIMARY,
                    ),
                    modifier = Modifier.padding(start = 20.dp, bottom = 12.dp),
                )

                // 工具条：全选 / 反选 / 起止范围纳入。
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ToolAction("全选") { selection = state.downloadChapters.map { it.index }.toSet() }
                    ToolAction("反选") {
                        val all = state.downloadChapters.map { it.index }.toSet()
                        selection = all - selection
                    }
                    ToolAction("选范围") {
                        val total = state.downloadChapters.size
                        // 起止夹在合法章号内；起不大于止，空目录时不纳入任何章。
                        val start = rangeStart.coerceIn(1, total)
                        val end = rangeEnd.coerceIn(start, total)
                        selection = selection + (start - 1 until end).toSet()
                    }
                }

                RangeStepper(
                    start = rangeStart,
                    end = rangeEnd,
                    total = state.downloadChapters.size,
                    onStartChange = { rangeStart = it },
                    onEndChange = { rangeEnd = it },
                )

                BasicText(
                    text = "已选 ${selection.size} 章",
                    style = TextStyle(
                        fontFamily = InkFonts.composeSansFamily,
                        fontSize = 12.sp,
                        color = InkTokens.TEXT_SECONDARY,
                    ),
                    modifier = Modifier.padding(start = 20.dp, top = 6.dp, bottom = 6.dp),
                )

                state.downloadChapters.forEach { chapter ->
                    val checked = chapter.index in selection
                    ChapterRow(
                        title = chapter.title,
                        cached = chapter.cached,
                        checked = checked,
                        onClick = {
                            selection = if (checked) selection - chapter.index else selection + chapter.index
                        },
                    )
                }

                // 底部确认条：未选章时按钮置灰，避免空缓存任务；在途批次改露朱砂取消入口。
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    if (state.downloadRunning) {
                        ToolAction(label = "取消下载", accent = true) { onCancelDownload() }
                    } else {
                        ToolAction(
                            label = "开始缓存（${selection.size} 章）",
                            enabled = selection.isNotEmpty(),
                        ) { onDownload(selection.toList()) }
                    }
                }
            }
        }
    }
}

/** 工具条墨触动作；置灰态不可点，不画 ripple。[accent] 朱砂文字（取消下载行）。 */
@Composable
private fun ToolAction(
    label: String,
    enabled: Boolean = true,
    accent: Boolean = false,
    onClick: () -> Unit,
) {
    BasicText(
        text = label,
        style = TextStyle(
            fontFamily = InkFonts.composeFamily,
            fontSize = 13.sp,
            color = when {
                accent -> InkTokens.TEXT_ACCENT
                !enabled -> InkTokens.TEXT_TERTIARY
                else -> InkTokens.TEXT_PRIMARY
            },
        ),
        modifier = Modifier
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 8.dp),
    )
}

/** 起止章号步进器：− / ＋ 各一枚，章号 1 基展示；越界夹取由宿主章节总数约束。 */
@Composable
private fun RangeStepper(
    start: Int,
    end: Int,
    total: Int,
    onStartChange: (Int) -> Unit,
    onEndChange: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StepperChip("起", start, total, onStartChange)
        StepperChip("止", end, total, onEndChange)
    }
}

@Composable
private fun StepperChip(
    label: String,
    value: Int,
    total: Int,
    onChange: (Int) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        BasicText(text = label, style = TextStyle(fontSize = 12.sp, color = InkTokens.TEXT_SECONDARY))
        BasicText(
            text = "−",
            style = TextStyle(fontSize = 14.sp, color = InkTokens.TEXT_PRIMARY),
            modifier = Modifier.clickable(enabled = value > 1) { onChange(value - 1) },
        )
        BasicText(
            text = "$value",
            style = TextStyle(fontSize = 13.sp, color = InkTokens.TEXT_PRIMARY),
        )
        BasicText(
            text = "＋",
            style = TextStyle(fontSize = 14.sp, color = InkTokens.TEXT_PRIMARY),
            modifier = Modifier.clickable(enabled = value < total) { onChange(value + 1) },
        )
    }
}

/** 章节行：左侧勾选点，标题单行省略；已缓存章尾缀古铜色「已缓存」。 */
@Composable
private fun ChapterRow(
    title: String,
    cached: Boolean,
    checked: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BasicText(
            text = title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 14.sp,
                color = InkTokens.TEXT_PRIMARY,
            ),
            modifier = Modifier.padding(end = 12.dp),
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (cached) {
                BasicText(
                    text = "已缓存",
                    style = TextStyle(fontSize = 11.sp, color = InkTokens.BRAND_COPPER),
                )
            }
            BasicText(
                text = if (checked) "●" else "○",
                style = TextStyle(
                    fontSize = 13.sp,
                    color = if (checked) InkTokens.BRAND_GOLD else InkTokens.TEXT_TERTIARY,
                ),
            )
        }
    }
}
