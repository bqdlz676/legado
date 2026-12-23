package io.legado.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import io.legado.app.ui.components.motion.InkMotion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/**
 * 三屏 spring 物理转场公共件（X51）。
 *
 * 进入详情 / 开面板 / 切分组一律 spring 驱动：阻尼与刚度取 InkMotion 具名档（可调），
 * 不用固定时长补间（tween）。进度 0 = 未入场，1 = 落定；透明度 / 缩放 / 上浮位移由进度派生，
 * 不在屏内另写动画曲线。
 */

/** spring 入场状态：alpha / 缩放 / 上浮位移全部由 [progress] 派生。 */
class SpringEnterState(val progress: Float) {

    /** 透明度 0 → 1。 */
    val alpha: Float get() = progress

    /** 缩放 0.96 → 1.0，落定无残留缩变。 */
    val scale: Float get() = 0.96f + 0.04f * progress

    /** 上浮位移（dp 口径）：入场自下方 14dp 落定。 */
    val slideDp: Float get() = (1f - progress) * 14f
}

/**
 * 记录入场弹簧进度。
 *
 * @param visible 是否在场；离场段进度回 0，由调用方决定摘子树时机。
 * @param spec 弹簧档位，默认对话框弹簧；面板可传 InkMotion.sheetSpring()、分组切换可传 InkMotion.revealSpring()。
 */
@Composable
fun rememberSpringEnter(
    visible: Boolean,
    // 为什么默认档改指 InkMotion.dialogSpring()：旧 EasternTokens.dialogSpring 的 0.60/300 已同值搬进
    // InkMotion，默认档跟随新出处，避免共享 helper 继续把旧 token 表绑在全部调用链上。
    spec: SpringSpec<Float> = InkMotion.dialogSpring(),
): SpringEnterState {
    val progress = remember { Animatable(if (visible) 1f else 0f) }
    LaunchedEffect(visible) {
        progress.animateTo(if (visible) 1f else 0f, spec)
    }
    return SpringEnterState(progress.value)
}

/** 入场层：透明度 + 微缩放 + 上浮位移，全部读 [SpringEnterState]。 */
fun Modifier.springEnter(state: SpringEnterState): Modifier = this.graphicsLayer {
    alpha = state.alpha
    scaleX = state.scale
    scaleY = state.scale
    translationY = state.slideDp.dp.toPx()
}
