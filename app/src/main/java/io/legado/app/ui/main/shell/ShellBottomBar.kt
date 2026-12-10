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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import android.os.SystemClock
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentPalette
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkDivider
import io.legado.app.ui.components.InkDividerVariant
import io.legado.app.ui.components.rememberInkGesture

/**
 * B2 主壳磨砂底栏：三槽等宽排列，墨触手势（无 Material 涟漪），暖金顶线，导航栏内边距收口。
 *
 * 〔颜色 / 几何口径〕全部取 [ComponentTokens] / [ShellFrost]，不在底栏内联色值；
 * 选中暖金（brandGold）、未选中暗铜（brandCopper）；按压泛朱砂覆盖由 [rememberInkGesture] 快照解析。
 *
 * @param tabs 可见槽位（顺序固定 书架 → 发现 → 设置）
 * @param selected 当前选中槽位
 * @param onSelect 选中槽位回调（幂等判定在状态层，重复点当前槽不触发切换）
 * @param badgeCount 未读数角标落点（仅书架槽；0 不显示，99 以上归并为「99+」）
 * @param reduceMotion 系统 reduce-motion：按压泛色回落时长同步归零
 * @param onReselect 重复点当前书架槽（双击回顶）回调；判定走 [ShellTabReselect]，本层只记账与派发
 */
@Composable
fun ShellBottomBar(
    tabs: List<ShellTab>,
    selected: ShellTab,
    onSelect: (ShellTab) -> Unit,
    modifier: Modifier = Modifier,
    badgeCount: Int = 0,
    reduceMotion: Boolean = false,
    onReselect: (ShellTab) -> Unit = {},
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shellFrostSurface()
            .navigationBarsPadding(),
    ) {
        // 暖金顶线：槽位区与内容区的视觉分界，线色取 token 金线档。
        InkDivider(variant = InkDividerVariant.GOLD_LINE, thickness = 1.dp)
        // 双击回顶记账位：记「上一次点击的是哪个槽 + 上一次点书架的时刻」，点别的槽即清零。
        // 为什么记点击历史而不只看 selected：selected 是上一帧组合入参，切槽后马上再点会被读到旧值（N-072）。
        var lastShelfTapAt by remember { mutableStateOf(0L) }
        var lastClickedTab by remember { mutableStateOf<ShellTab?>(null) }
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
                    // B8 音效位：Tab 切换 15ms 金石相叩（切片-23:23）；后端未落地前不接空回调。
                    onClick = {
                        val now = SystemClock.uptimeMillis()
                        if (ShellTabReselect.isReselectByClickHistory(lastClickedTab, tab, lastShelfTapAt, now)) {
                            lastShelfTapAt = 0L
                            onReselect(tab)
                        } else {
                            // 只有「连续两次点书架槽」才续账；中间点过别的槽一律重新起算。
                            lastShelfTapAt = if (tab == ShellTab.BOOKSHELF) now else 0L
                        }
                        lastClickedTab = tab
                        onSelect(tab)
                    },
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
    val gesture = rememberInkGesture(enabled = true, onClick = onClick)
    val overlayAlpha by animateFloatAsState(
        targetValue = gesture.interaction.accentOverlayAlpha,
        animationSpec = tween(
            durationMillis = ComponentPalette.DURATION_MICRO.takeUnless { reduceMotion } ?: 0,
            easing = ComponentTokens.cardEnterEasing,
        ),
        label = "shellTabOverlay",
    )
    // R7 双色令牌：选中暖金、未选中暗铜（切片-24:8）；色值收在 token 处，不散落内联。
    //
    // 可读性修正：共享 brandGold（#D4A54A）在绢帛底只有 2.01:1、卡面 1.85:1——做装饰纹样合格，
    // 做 12sp 文字与 24dp 图标不合格（文字需 4.5:1、图形需 3:1）。选中态改用同族深金 [ShellTabSelectedInk]
    // （#7A5A12，绢帛底 5.66:1 / 卡面 5.22:1），仍是暖金族，观感仍是「点亮」而不是换成另一色。
    val contentColor = if (selected) ShellTabSelectedInk else ComponentTokens.brandCopper
    val itemShape = RoundedCornerShape(ComponentTokens.buttonRadius)

    Box(
        modifier = modifier
            .then(gesture.gestureModifier)
            .clip(itemShape)
            // 6dp 为图标与文字的行内微距（不是块间距），保持底栏整体 56dp 高度内的紧凑排布。
            .padding(vertical = 6.dp)
            // 读屏口径：底栏一项 = Tab 角色 + 选中态；名称由下方文字承担，图标不再重复念一遍。
            .semantics {
                role = Role.Tab
                this.selected = selected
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
                    // 装饰性图标：文字标签紧随其后，若图标也报同一名称，TalkBack 会把「书架」念两遍。
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(contentColor),
                    modifier = Modifier.size(24.dp),
                )
                val badgeText = ShellBadgeText.of(badgeCount)
                if (badgeText.isNotEmpty()) {
                    BadgeDot(text = badgeText)
                }
            }
            Spacer(Modifier.height(4.dp))
            androidx.compose.foundation.text.BasicText(
                text = stringResource(tab.labelRes),
                style = TextStyle(
                    color = contentColor,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Serif,
                ),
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

/** 未读角标：朱砂小圆点 + 计数；计数归数据层推送，壳内只承担落点显示（99+ 归并在 [ShellBadgeText]）。 */
@Composable
private fun BadgeDot(text: String) {
    Box(
        modifier = Modifier
            .width(16.dp)
            .height(16.dp)
            .clip(RoundedCornerShape(50))
            .background(ComponentTokens.textAccent),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.text.BasicText(
            text = text,
            maxLines = 1,
            modifier = Modifier.semantics {
                // 「99+」直读会被念成「九九加」；按量级换成可理解的整句。
                contentDescription = if (text.endsWith("+")) "超过 99 条未读" else "$text 条未读"
            },
            style = TextStyle(
                color = ComponentTokens.bgPage,
                // 10sp 是单字符档；「99+」三字符用 8sp 才能落在 16dp 圆点内不溢出。
                fontSize = if (text.length > 1) 8.sp else 10.sp,
                fontFamily = FontFamily.SansSerif,
            ),
        )
    }
}

/**
 * 底栏选中态深金 #7A5A12（WCAG：绢帛底 5.66:1 / 卡面 5.22:1）。
 * 为什么不直接用 ComponentTokens.brandGold：那是装饰金（2.01:1），做 12sp 标签色读不清；
 * 共享 token 归主控，本域只在底栏这一处收一个可读值，且已写入 wins 报备。
 */
private val ShellTabSelectedInk = androidx.compose.ui.graphics.Color(0xFF7A5A12)
