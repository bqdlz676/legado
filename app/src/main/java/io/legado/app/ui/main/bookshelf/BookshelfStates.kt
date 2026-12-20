// 书架状态兜底：业务态墨触闸快照、整页失败卡、骨架屏与墨触按钮；
// 从 BookshelfScreen.kt 机械拆出，纯搬移未改行为。
package io.legado.app.ui.main.bookshelf

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.card.CardTokens
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.emptyActionVisible
import io.legado.app.ui.components.rememberInkGesture
import io.legado.app.ui.components.resolveEventsAllowed
import io.legado.app.ui.components.compat.toVisualState
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.onClick

/**
 * B18：书架业务态 [ShelfState] → 墨触闸快照（纯函数，无副作用，普通 JVM 单测可断言）。
 *
 * 〔为什么书架不再自持第二套「能不能点」〕旧实现 ShelfState 不读契约 contentAlpha / eventsAllowed，
 * 按钮裸手势直达回调；本快照把业务态翻译成 [rememberInkGesture] 的入参，事件许可统一由手势闸 +
 * 契约枚举裁决，书架域不另立布尔。
 *
 * 口径对齐契约六态与 B17 分闸：
 *  - [ShelfState.INIT_LOADING]：加载硬闸，禁点；
 *  - [ShelfState.DISABLED]：禁用硬闸，禁点；
 *  - [ShelfState.OFFLINE]：离线闸，容器本体禁点（契约 OFFLINE.eventsAllowed=false）；
 *  - [ShelfState.EMPTY]：空数据沿用旧口径可点（契约 EMPTY.eventsAllowed=true）；
 *  - [ShelfState.ERROR]：重试是错误恢复入口，[recoveryEntry] 时按 B17 独立入口放行自身点击；
 *  - [ShelfState.CONTENT]：常态放行。
 */
internal data class ShelfGate(
    val enabled: Boolean,
    val loading: Boolean,
    val empty: Boolean,
    val offline: Boolean,
    val standaloneInteractive: Boolean,
)

internal fun shelfGateOf(state: ShelfState, recoveryEntry: Boolean): ShelfGate = when (state) {
    ShelfState.INIT_LOADING -> ShelfGate(
        enabled = false,
        loading = true,
        empty = false,
        offline = false,
        standaloneInteractive = false,
    )

    ShelfState.ERROR -> ShelfGate(
        enabled = true,
        loading = false,
        empty = false,
        offline = false,
        standaloneInteractive = recoveryEntry,
    )

    ShelfState.DISABLED -> ShelfGate(
        enabled = false,
        loading = false,
        empty = false,
        offline = false,
        standaloneInteractive = false,
    )

    ShelfState.OFFLINE -> ShelfGate(
        enabled = true,
        loading = false,
        empty = false,
        offline = true,
        standaloneInteractive = false,
    )

    ShelfState.EMPTY -> ShelfGate(
        enabled = true,
        loading = false,
        empty = true,
        offline = false,
        standaloneInteractive = false,
    )

    ShelfState.CONTENT -> ShelfGate(
        enabled = true,
        loading = false,
        empty = false,
        offline = false,
        standaloneInteractive = false,
    )
}

@Composable
internal fun StateFallback(
    title: String,
    sub: String,
    actionText: String,
    onAction: (() -> Unit)? = null,
    gate: ShelfGate,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize().padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        // R-V-1393 / R-V-1331：整页级失败卡，宽 [ShelfTokens.FAILURE_PAGE_CARD_WIDTH_DP] 320dp——
        // cardRadius 圆角、shadowDefault 暖金阴影、1px 朱砂描边；卡内 type_16 标题位 + type_12 说明位 + 48dp 按钮位。纸底不变。
        Column(
            modifier = Modifier
                .width(ShelfTokens.FAILURE_PAGE_CARD_WIDTH_DP.dp)
                .drawBehind {
                    val radius = CardTokens.shadowDefaultElevation.toPx()
                    drawRoundRect(
                        color = CardTokens.shadowDefault,
                        topLeft = Offset(-radius, -radius),
                        size = Size(size.width + radius * 2f, size.height + radius * 2f),
                        cornerRadius = CornerRadius(CardTokens.cardRadius.toPx() + radius * 0.4f),
                    )
                }
                .clip(RoundedCornerShape(CardTokens.cardRadius))
                .background(CardTokens.cardPaper)
                .border(CardTokens.glassBorderWidth, CardTokens.cinnabar, RoundedCornerShape(CardTokens.cardRadius))
                .padding(ComponentTokens.spaceBlock24),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            BasicText(
                text = title,
                style = TextStyle(
                    color = CardTokens.ink,
                    fontSize = CardTokens.text16,
                    fontWeight = ShelfTokens.titleWeight,
                    fontFamily = ShelfTokens.serifTitle,
                ),
            )
            Spacer(Modifier.height(8.dp))
            BasicText(
                text = sub,
                style = TextStyle(
                    color = ShelfTokens.textSecondary,
                    fontSize = CardTokens.text12,
                    fontFamily = ShelfTokens.serifBody,
                    textAlign = TextAlign.Center,
                ),
            )
            onAction?.takeIf { emptyActionVisible(it) }?.let { action ->
                Spacer(Modifier.height(18.dp))
                ShelfInkButton(
                    text = actionText,
                    accent = true,
                    onClick = action,
                    enabled = gate.enabled,
                    loading = gate.loading,
                    empty = gate.empty,
                    offline = gate.offline,
                    standaloneInteractive = gate.standaloneInteractive,
                )
            }
        }
    }
}

/** 骨架屏：6 个 3:4 封面块（R-V-1392 / R-V-1330：3 列 × 2 行），骨架灰底 + 暖金斜光带 1.5s 扫过。 */
@Composable
internal fun SkeletonShelf(modifier: Modifier = Modifier) {
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    LazyVerticalGrid(
        columns = GridCells.Fixed(if (screenWidthDp >= 360) 3 else 2),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(CardTokens.cardGap),
        verticalArrangement = Arrangement.spacedBy(CardTokens.cardGap),
    ) {
        itemsIndexed(items = List(6) { it }) { _, _ -> SkeletonCard() }
    }
}

@Composable
private fun SkeletonCard(modifier: Modifier = Modifier) {
    // R-V-034 / R-S-936：骨架走 skeletonShade 基底 + skeletonBandAlpha 暖金光带，周期 skeletonBandPeriodMs；
    // 不再做整块呼吸透明度（那是上一代实现），光带扫过才是规格口径。
    val transition = rememberInfiniteTransition(label = "shelf-skeleton-band")
    val sweep by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(durationMillis = CardTokens.skeletonBandPeriodMs),
            RepeatMode.Restart,
        ),
        label = "shelf-skeleton-band-x",
    )
    Box(
        modifier = modifier
            // R-V-1392：3:4 矩形（宽:高=3:4）；骨架尺寸与实际内容同高，加载完不跳一下。
            .aspectRatio(0.75f)
            .clip(RoundedCornerShape(CardTokens.cardRadius))
            .background(CardTokens.skeletonShade)
            .drawBehind {
                val bandWidth = size.width * 0.35f
                val x = sweep * (size.width + bandWidth) - bandWidth
                drawRoundRect(
                    color = CardTokens.warmGold.copy(alpha = CardTokens.skeletonBandAlpha),
                    topLeft = Offset(x, 0f),
                    size = Size(bandWidth, size.height),
                    cornerRadius = CornerRadius(CardTokens.cardRadius.toPx()),
                )
            },
    )
}

/**
 * 墨触按钮（InkButton 基类的 Compose 自绘版）：
 * 按下泛朱砂 0→8%、120ms 回落；不用 Material ripple。
 *
 * B18：点击一律走 [rememberInkGesture] 墨触闸，不再裸 [detectTapGestures]；
 * 许可由契约 [io.legado.app.ui.components.contract.ComponentVisualState.eventsAllowed]
 * 与 [resolveEventsAllowed] 裁决。不可点时底 / 字切云灰档并按 contentAlpha 压淡，
 * 不允许「看起来能点、点不动」的静默失效。
 */
@Composable
internal fun ShelfInkButton(
    text: String,
    accent: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
    loading: Boolean = false,
    empty: Boolean = false,
    offline: Boolean = false,
    standaloneInteractive: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val gesture = rememberInkGesture(
        enabled = enabled,
        loading = loading,
        empty = empty,
        offline = offline,
        standaloneInteractive = standaloneInteractive,
        onClick = onClick,
    )
    val visual = gesture.interaction.resolve().toVisualState()
    val eventsAllowed = resolveEventsAllowed(
        visual = visual,
        standaloneInteractive = standaloneInteractive,
        enabled = enabled,
        loading = loading,
    )
    val pressed = gesture.interaction.pressed
    val bg = when {
        !eventsAllowed -> ShelfTokens.bgSurface
        accent -> ShelfTokens.textAccent
        else -> ShelfTokens.bgSurface
    }
    val fg = when {
        !eventsAllowed -> ShelfTokens.textTertiary
        accent -> ShelfTokens.bgPage
        else -> ShelfTokens.textPrimary
    }
    Box(
        modifier = modifier
            .then(gesture.gestureModifier)
            // R-V-035 / R-S-945：按钮圆角 buttonRadius 20dp；最小高 48dp（tap_min），可视文字不贴边。
            .height(48.dp)
            .clip(RoundedCornerShape(CardTokens.buttonRadius))
            .background(bg)
            .alpha(visual.contentAlpha)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                color = fg,
                fontSize = 13.sp,
                fontFamily = ShelfTokens.serifBody,
            ),
        )
        if (pressed) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(CardTokens.buttonRadius))
                    .background(ShelfTokens.textPrimary.copy(alpha = ShelfTokens.PRESS_ALPHA)),
            )
        }
    }
}
