package io.legado.app.ui.main.shell

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.legado.app.R
import androidx.compose.foundation.layout.widthIn
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentPalette
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.HapticCue
import io.legado.app.ui.components.InkAnimatedVisibility
import io.legado.app.ui.components.InkDivider
import io.legado.app.ui.components.InkDividerVariant
import io.legado.app.ui.components.rememberHapticCueDispatcher
import io.legado.app.ui.components.contract.ComponentSystemParams
import io.legado.app.ui.components.rememberInkGesture

/**
 * B2 主壳磨砂底栏：三槽等宽排列，墨触手势（无 Material 涟漪），暖金顶线，导航栏内边距收口。
 *
 * 〔颜色 / 几何口径〕全部取 [ComponentTokens] / [ShellFrost]，不在底栏内联色值；
 * 选中深金（brandGoldDeep，浅底前景达 AA）、未选中暗铜（brandCopper）；按压泛朱砂覆盖由
 * [rememberInkGesture] 快照解析。
 *
 * 〔可达性口径〕整项合并为一个可读节点：图标描述置空、由标签文本播报；角色 [Role.Tab]，
 * 选中态经 `selected` + `stateDescription` 播报；可点高度按 48dp 下限声明（J-1）。
 *
 * @param tabs 可见槽位（顺序固定 书架 → 发现 → 设置）
 * @param selected 当前选中槽位
 * @param onSelect 选中槽位回调（幂等判定在状态层，重复点当前槽不触发切换）
 * @param badgeCount 未读数角标落点（仅书架槽；0 不显示）
 * @param reduceMotion 系统 reduce-motion：按压泛色回落时长同步归零
 */
@Composable
fun ShellBottomBar(
    tabs: List<ShellTab>,
    selected: ShellTab,
    onSelect: (ShellTab) -> Unit,
    modifier: Modifier = Modifier,
    badgeCount: Int = 0,
    reduceMotion: Boolean = false,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shellFrostSurface()
            .navigationBarsPadding(),
    ) {
        // 暖金顶线：槽位区与内容区的视觉分界，线色取 token 金线档。
        InkDivider(variant = InkDividerVariant.GOLD_LINE, thickness = ComponentTokens.borderWidth)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ComponentTokens.bubbleGap),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEach { tab ->
                ShellTabItem(
                    tab = tab,
                    selected = tab == selected,
                    badgeCount = if (tab == ShellTab.BOOKSHELF) badgeCount else 0,
                    reduceMotion = reduceMotion,
                    // J-13 Tab 切换音只在 MainShellState.select 状态层发一次（槽位未变不发声）；视图层不再 play，触感在 ShellTabItem 内叠 J-7 轻击档。
                    onClick = { onSelect(tab) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ShellTabItem(
    tab: ShellTab,
    selected: Boolean,
    badgeCount: Int,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // J-7 通用触感：切槽轻击档（公共 HapticCue，不申请 VIBRATE 权限；手势闸拦下禁用 / 加载态）。
    val hapticCue = rememberHapticCueDispatcher()
    val gesture = rememberInkGesture(
        enabled = true,
        onClick = {
            hapticCue(HapticCue.TAP)
            onClick()
        },
    )
    val overlayAlpha by animateFloatAsState(
        targetValue = gesture.interaction.accentOverlayAlpha,
        animationSpec = tween(
            durationMillis = ComponentPalette.DURATION_MICRO.takeUnless { reduceMotion } ?: 0,
            easing = ComponentTokens.cardEnterEasing,
        ),
        label = "shellTabOverlay",
    )
    // J-18 选中指示条：随选中态淡入 / 收拢，不做共享元素转场（共享元素另列跟踪）。
    val indicatorAlpha by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = tween(
            durationMillis = ComponentPalette.DURATION_MICRO.takeUnless { reduceMotion } ?: 0,
            easing = ComponentTokens.cardEnterEasing,
        ),
        label = "shellTabIndicator",
    )
    // J-2 双色令牌：选中深金 brandGoldDeep（浅底金前景达 AA 3.0）、未选中暗铜 brandCopper；
    // 亮金 brandGold 只留给按钮底 / 辉光 / 粒子等非前景场景，不作文字 / 图标前景。
    val contentColor = if (selected) ComponentTokens.brandGoldDeep else ComponentTokens.brandCopper
    val itemShape = RoundedCornerShape(ComponentTokens.buttonRadius)
    val label = stringResource(tab.labelRes)
    // 读屏文案先在组合层取好，再塞进语义节点（语义 lambda 非 @Composable，不能内联 stringResource）。
    val currentDesc = stringResource(R.string.shell_tab_current)

    Box(
        modifier = modifier
            .then(gesture.gestureModifier)
            .clip(itemShape)
            // J-1 热区下限：48dp 触控高度，横屏 / 大字 / 紧凑模式下不跌破可达性下限。
            .heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
            .padding(vertical = 6.dp)
            // J-1 合并后代节点为一个可读节点：图标描述置空，标签文本统一播报。
            .semantics(mergeDescendants = true) {
                role = Role.Tab
                this.selected = selected
                // stateDescription 在 SemanticsPropertyReceiver 上是非空 String，未选中不设该属性。
                if (selected) stateDescription = currentDesc
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(contentAlignment = Alignment.TopEnd) {
                Image(
                    painter = painterResource(if (selected) tab.iconOnRes else tab.iconOffRes),
                    // 描述置空：合并节点由标签文本播报，避免图标与标签连读两遍。
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(contentColor),
                    modifier = Modifier.size(24.dp),
                )
                val badgeText = ShellBadgeText.of(badgeCount)
                InkAnimatedVisibility(visible = badgeText.isNotBlank()) {
                    BadgeDot(text = badgeText, count = badgeCount)
                }
            }
            Spacer(Modifier.height(ComponentTokens.spaceSm))
            BasicText(
                text = label,
                style = TextStyle(
                    color = contentColor,
                    fontSize = ComponentTokens.fontSize12,
                    fontFamily = InkFonts.composeFamily,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // J-18 选中占位指示：短暖金下划线，选中态淡入；未选中透明度归零占位不占视觉。
            Box(
                modifier = Modifier
                    .padding(top = ComponentTokens.spaceXs)
                    .width(16.dp)
                    .height(2.dp)
                    .clip(RoundedCornerShape(ComponentTokens.pillRadius))
                    .background(ComponentTokens.brandGold.copy(alpha = indicatorAlpha)),
            )
        }
        // 朱砂泛色覆盖层：按压 / 悬停快照透明度，120ms 回落（reduce-motion 归零）。
        if (overlayAlpha > 0f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(itemShape)
                    .background(ComponentTokens.textAccent.copy(alpha = overlayAlpha)),
            )
        }
    }
}

/**
 * 未读角标：朱砂小圆点 + 计数；文案经 [ShellBadgeText.of] 归一化（0 不显示、>99 归并 99+）。
 *
 * @param text 归一化后的角标文案（空串不渲染，由调用方判空）
 * @param count 原始计数，供读屏播报「未读 N 条」
 */
@Composable
private fun BadgeDot(
    text: String,
    count: Int,
    modifier: Modifier = Modifier,
) {
    val badgeDesc = stringResource(R.string.shell_badge_unread, count)
    // F-3 角标几何：宽度随内容撑开（两位及以上左右留白 4dp），字号并回字号阶梯 fontSize11，不裁字；
    // J-12 大字档下高度按 16dp 下限兜底，可随 fontScale 往上长，避免角标文案被固定高度裁掉。
    Box(
        modifier = modifier
            .widthIn(min = 16.dp)
            .heightIn(min = 16.dp)
            .padding(horizontal = if (text.length > 1) 4.dp else 0.dp)
            .clip(RoundedCornerShape(ComponentTokens.pillRadius))
            .background(ComponentTokens.textAccent)
            .semantics {
                contentDescription = badgeDesc
            },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                color = ComponentTokens.bgPage,
                fontSize = ComponentTokens.fontSize11,
                fontFamily = InkFonts.composeSansFamily,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
