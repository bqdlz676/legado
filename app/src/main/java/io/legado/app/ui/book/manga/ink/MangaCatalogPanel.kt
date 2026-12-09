package io.legado.app.ui.book.manga.ink

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.spring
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.ui.book.read.ink.frostedSurface
import io.legado.app.ui.motion.contract.springSpecFor

/**
 * 章节目录 / 设置磨砂玻璃侧滑面板。
 *
 * 结构：底层墨色半透明遮罩（点按关闭），右侧磨砂面板 spring 滑入；
 * 面板分「导航 / 画面与阅读 / 外观」三组，行内勾选态由 [MangaUiState.options] 快照驱动，
 * 本层不持有开关副本。所有动作经 [MangaShellActions] 回传宿主，取数与落库在 Activity 收口。
 *
 * 弹簧口径：侧滑复用 MotionSpec.PANEL（REVEAL 刚度 360 / 阻尼 0.80，350ms 档），
 * 不在面板内自造 stiffness / damping；遮罩淡入淡出走 [InkTokens.DURATION_MASK]。
 */
@Composable
fun MangaCatalogPanel(
    visible: Boolean,
    state: MangaUiState,
    actions: MangaShellActions,
    modifier: Modifier = Modifier,
) {
    BackHandler(enabled = visible) { actions.onDismissPanel() }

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
                .clickable { actions.onDismissPanel() },
        )
    }

    // 面板侧滑弹簧回 MotionSpec.PANEL 单源；刚度 / 阻尼不在此处写死。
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
                    text = "目录与设置",
                    style = TextStyle(
                        fontFamily = InkFonts.composeTitleFamily,
                        fontSize = 16.sp,
                        color = InkTokens.TEXT_PRIMARY,
                    ),
                    modifier = Modifier.padding(start = 20.dp, bottom = 12.dp),
                )

        SectionLabel("导航")
        PanelRow("目录", onClick = actions::onOpenCatalog)
        PanelRow("上一章", onClick = actions::onPrevChapter)
        PanelRow("下一章", onClick = actions::onNextChapter)
        PanelRow("切换书源", onClick = actions::onChangeSource)
        PanelRow("书籍详情", onClick = actions::onOpenBookInfo)
        PanelRow("刷新本页", onClick = actions::onRefresh)
        // 批量缓存在途时「批量下载」位置换为朱砂取消入口；非在途不露出无效按钮。
        if (state.downloadRunning) {
            PanelRow("取消下载", accent = true, onClick = actions::onCancelDownload)
        } else {
            PanelRow("批量下载", onClick = actions::onDownload)
        }
        PanelRow("缓存当前章", onClick = actions::onDownloadCurrentChapter)

        SectionLabel("画面与阅读")
        state.options.forEach { row ->
            PanelRow(
                label = row.label,
                checked = row.checked,
                onClick = { actions.onOption(row.key) },
            )
        }

        SectionLabel("外观")
        PanelRow("色彩滤镜", onClick = actions::onOpenColorFilter)
        PanelRow("页脚信息", onClick = actions::onOpenFooterConfig)
        PanelRow("电纸阈值", onClick = actions::onOpenEpaperThreshold)
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    BasicText(
        text = text,
        style = TextStyle(
            fontFamily = InkFonts.composeSansFamily,
            fontSize = 11.sp,
            color = InkTokens.TEXT_TERTIARY,
        ),
        modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 6.dp),
    )
}

/**
 * 面板单行：墨触（无 ripple），右侧按开关态画一枚暖金 / 云灰小点。
 * [checked] 为 null 时不画状态点（纯跳转动作）。
 * [accent] 为 true 时文字走朱砂（取消下载等危险动作行），不画开关点。
 */
@Composable
private fun PanelRow(
    label: String,
    checked: Boolean? = null,
    accent: Boolean = false,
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
            text = label,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 14.sp,
                color = if (accent) InkTokens.TEXT_ACCENT else InkTokens.TEXT_PRIMARY,
            ),
        )
        if (checked != null) {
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
