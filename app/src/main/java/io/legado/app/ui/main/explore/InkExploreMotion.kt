package io.legado.app.ui.main.explore

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import io.legado.app.core.host.explorefade.ExplorefadeHost
import io.legado.app.ui.components.motion.InkMotion
import kotlinx.coroutines.delay

/**
 * 落文 · 发现页动效件
 *
 * - 浮入：stagger 逐张浮起，spring 物理（[InkMotion.revealSpring]），顺位错开 45ms（最多错 8 张）。
 * - 前倾：按下绕 Y 轴微倾 4.5°、缩到 .985，抬起回弹；倾角尺度与全站卡片保持同调性。
 * - 不挂 Material ripple：clickable 传 indication = null，泛色由卡片自己画。
 *
 * 〔错开公式归 core〕逐张延迟不再在本文件手写 `index.coerceAtMost(n) * step`，
 * 改为调 `ExplorefadeHost.delayFor`：夹紧、负序号归零、步长非正兜底只在内核维护一份，
 * 交互动效（曲线、缩放）仍由本文件与 Compose 承担，动画观感与改前一致（步长 45ms、槽位 8）。
 */

/** 手卷逐张错开步长毫秒：与改前手写值一致，挪到常量只为可配。 */
private const val REVEAL_STEP_MS = 45L

/** 手卷最大错开槽位：第 9 张起不再增加延迟，避免长列表末尾等待过久。 */
private const val REVEAL_MAX_SLOT = 8

/** 错开计算宿主：纯 JVM 无状态，可安全持有单例。 */
private val revealHost = ExplorefadeHost()

/** 卡片浮入进度：0 = 尚未入场，1 = 落定 */
data class RevealState(
    val alpha: Float,
    val translationDp: Float
)

@Composable
fun rememberRevealState(index: Int, enabled: Boolean = true): RevealState {
    val progress = remember { Animatable(if (enabled) 0f else 1f) }
    LaunchedEffect(index, enabled) {
        if (!enabled) return@LaunchedEffect
        // 错开延迟走内核公式：夹紧与负值兜底在 core 维护，本处只给步长与槽位；
        // 延迟只作调度，补间曲线一律走 spring 物理（InkMotion.revealSpring），不用固定时长 tween。
        val stagger = revealHost.delayFor(index, REVEAL_STEP_MS, REVEAL_MAX_SLOT)
        if (stagger > 0f) delay(stagger.toLong())
        progress.animateTo(
            targetValue = 1f,
            // 旧 EasternTokens.revealSpring() 收口到 InkMotion.revealSpring()，稳落错峰档原值保留。
            animationSpec = InkMotion.revealSpring(),
        )
    }
    val p = progress.value
    return RevealState(alpha = p, translationDp = (1f - p) * 26f)
}

/** 卡片交互态：按压 / 悬浮 / 禁用（禁用由调用方传入） */
class InkCardInteraction(
    val pressed: Boolean,
    val hovered: Boolean,
    val disabled: Boolean,
    val source: MutableInteractionSource
)

@Composable
fun rememberInkCardInteraction(disabled: Boolean = false): InkCardInteraction {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val hovered by source.collectIsHoveredAsState()
    return InkCardInteraction(
        pressed = pressed,
        hovered = hovered && !disabled,
        disabled = disabled,
        source = source
    )
}

/**
 * 墨触点击：无 ripple。禁用态不响应点击，视觉透明度由卡片自行处理。
 */
fun Modifier.inkClickable(
    interaction: InkCardInteraction,
    onClick: (() -> Unit)?
): Modifier = composed {
    this.clickable(
        interactionSource = interaction.source,
        indication = null,
        enabled = !interaction.disabled && onClick != null,
        onClick = { onClick?.invoke() }
    )
}

/**
 * 卡片 3D 前倾层：空闲微前倾 [baseTilt] 度，按下追加 4.5° 并缩到 .985。
 * cameraDistance 在 Compose 层由 graphicsLayer 按默认相机处理，倾角保持小角度避免畸变。
 */
// 内层读 animateFloatAsState 属组合期求值，修饰链工厂按 frostBase 先例标 @Composable 块体；倾角 / 缩放 / 相机距离原值保留。
@Composable
fun Modifier.tiltLayer(
    interaction: InkCardInteraction,
    baseTilt: Float = 2.5f
): Modifier {
    val rotationY by animateFloatAsState(
        targetValue = if (interaction.pressed) baseTilt + 4.5f else baseTilt,
        // 按压跟手用偏软弹簧，松开回弹用面板弹簧；均为 spring 物理，无固定时长补间。
        // 旧 dialogSpring() 收口到 InkMotion.liftSpring()（按下浮起档）；旧 panelSpring() 收口到 InkMotion.sheetSpring()（松开回稳面板档）。
        animationSpec = if (interaction.pressed) InkMotion.liftSpring()
        else InkMotion.sheetSpring(),
        label = "tiltRotationY"
    )
    val scale by animateFloatAsState(
        targetValue = if (interaction.pressed) 0.985f else 1f,
        // 缩放按压档同旧 dialogSpring()，收口到 InkMotion.liftSpring() 浮起档。
        animationSpec = InkMotion.liftSpring(),
        label = "tiltScale"
    )
    return this.graphicsLayer {
        this.rotationY = rotationY
        scaleX = scale
        scaleY = scale
        cameraDistance = 12 * density
    }
}

/** 浮入层：透明度 + 上浮位移（dp） */
fun Modifier.revealLayer(state: RevealState): Modifier = composed {
    this.graphicsLayer {
        alpha = state.alpha
        translationY = state.translationDp.dp.toPx()
    }
}
