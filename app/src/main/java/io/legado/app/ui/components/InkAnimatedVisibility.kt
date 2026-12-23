package io.legado.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.legado.app.ui.components.motion.rememberReduceMotion

/**
 * 落文 · 公共显隐过渡件（J-17）。
 *
 * 统一收口「出现 / 消失 + 尺寸伸缩」一套动效：淡入淡出（fade）叠加纵向展开 / 收拢（expand / shrink），
 * 时长与缓动走 [ComponentPalette.DURATION_MASK] / [ComponentTokens.cardEnterEasing]，
 * 调用处不再各写一套 AnimatedVisibility 规格，避免显隐节奏在各屏漂移。
 *
 * reduce-motion 档：读 [rememberReduceMotion]，开启时显隐瞬时到位，不跑尺寸 / 透明度过渡（与 J-6 口径一致）。
 *
 * 适用零散点：分组折叠标签区、未读角标、离线降级角标这类「按条件出现 / 消失」的块；
 * 整页转场、底栏切换不在本件口径。
 *
 * @param visible 内容是否可见
 * @param modifier 作用于内容容器的修饰符
 * @param content 可见内容；作用域为 [AnimatedVisibilityScope]，后续需要分享进场 / 退场参数时可取用。
 */
@Composable
fun InkAnimatedVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable AnimatedVisibilityScope.() -> Unit,
) {
    val reduceMotion = rememberReduceMotion()
    if (reduceMotion) {
        // 减少动效档：瞬时显隐，不留动画帧。
        if (visible) content()
        return
    }
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(
            tween(ComponentPalette.DURATION_MASK, easing = ComponentTokens.cardEnterEasing),
        ) + expandVertically(
            tween(ComponentPalette.DURATION_MASK, easing = ComponentTokens.cardEnterEasing),
        ),
        exit = fadeOut(
            tween(ComponentPalette.DURATION_MASK, easing = ComponentTokens.cardEnterEasing),
        ) + shrinkVertically(
            tween(ComponentPalette.DURATION_MASK, easing = ComponentTokens.cardEnterEasing),
        ),
        label = "inkAnimatedVisibility",
        content = content,
    )
}
