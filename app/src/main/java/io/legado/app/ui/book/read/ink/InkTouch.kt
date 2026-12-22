package io.legado.app.ui.book.read.ink

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.legado.app.audio.InkSoundPool
import io.legado.app.audio.SfxAssetKeys
import kotlinx.coroutines.flow.collectLatest
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.contract.ComponentSystemParams

/**
 * InkButton 墨触基类（契约第四节）：不写 Material ripple；
 * 按压时泛朱砂 0→8% 覆盖层，120ms 回落。作为底栏按钮 / 列表项的统一基类。
 *
 * 无障碍：可选 [contentDescription] 挂到语义树；图标型按钮无可见文字时必须传入，
 * 保证 TalkBack 有文本替代；默认 null 不改变既有调用点语义。
 */
@Composable
fun InkIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    contentDescription: String? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    var pressed by remember { mutableStateOf(false) }
    // 朱砂覆盖透明度：按压 0→8%，抬起落回 0，时长走微交互 120ms
    val pressAlpha = remember { Animatable(0f) }

    LaunchedEffect(interactionSource) {
        interactionSource.interactions.collectLatest { interaction ->
            pressed = when (interaction) {
                is PressInteraction.Press -> true
                is PressInteraction.Release, is PressInteraction.Cancel -> false
                else -> false
            }
            val target = if (pressed) InkTokens.PRESS_ACCENT_ALPHA else 0f
            pressAlpha.animateTo(
                targetValue = target,
                animationSpec = androidx.compose.animation.core.tween(
                    durationMillis = InkTokens.DURATION_MICRO,
                ),
            )
        }
    }

    val overlay = InkTokens.textAccent.copy(alpha = pressAlpha.value)

    // 点按统一经 InkSoundPool 播木鱼单敲；开关闸门在池内收口。
    val tap: () -> Unit = {
        InkSoundPool.play(SfxAssetKeys.SFX_TAP_BUTTON)
        onClick()
    }
    // 仅在传入长按回调时升级为 combinedClickable；无长按的既有调用点仍走 clickable，行为不变。
    val gestureModifier = if (onLongClick != null) {
        Modifier.combinedClickable(
            interactionSource = interactionSource,
            indication = null, // 自绘墨触，禁用 ripple
            enabled = enabled,
            onClick = tap,
            onLongClick = onLongClick,
        )
    } else {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = null, // 自绘墨触，禁用 ripple
            enabled = enabled,
            onClick = tap,
        )
    }

    // 读屏描述：空串 / null 不挂语义，避免把空白描述念出来；描述只补文本替代，不改命中区与视觉。
    val desc = contentDescription?.takeIf { it.isNotBlank() }

    Box(
        modifier = modifier
            // 最小触控热区 48dp×48dp（Material 无障碍指南）：内容视觉尺寸不变，仅把命中区向外扩。
            .sizeIn(
                minWidth = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp,
                minHeight = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp,
            )
            .background(overlay, RoundedCornerShape(ComponentTokens.bubbleRadius))
            .then(gestureModifier)
            .then(
                // 显式 this 指向 SemanticsPropertyReceiver，避免被函数形参 contentDescription 遮蔽成对 val 赋值。
                if (desc != null) Modifier.semantics { this.contentDescription = desc }
                else Modifier,
            ),
    ) {
        androidx.compose.foundation.layout.Row(content = content)
    }
}
