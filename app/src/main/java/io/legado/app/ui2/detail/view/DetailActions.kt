package io.legado.app.ui2.detail.view

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import io.legado.app.ui2.detail.state.DetailAction
import io.legado.app.ui2.detail.state.ReadStatus
import io.legado.app.ui2.detail.state.actionEnabled
import io.legado.app.ui2.detail.state.actionLabel
import io.legado.app.ui2.detail.state.primaryActionFor
import io.legado.app.ui2.detail.state.primaryLabelFor
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 详情页动作排：主按钮 + 次按钮一排。
 *
 * 渲染条件：页面处于「就绪」态且 [enabled] 为 true 时按钮可派发；[enabled] 为 false
 * 时整排置灰、点击不回调（骨架 / 空 / 错态由 skeleton 层各自兜底，不挂本排）。
 *
 * 点击行为：
 *  - 主按钮按 [status] 派发 [primaryActionFor]（未读 → 开始阅读，在读 / 已读完 → 继续阅读），
 *    文案取 [primaryLabelFor]；
 *  - 次按钮按 [inShelf] 轮换「加入书架 / 移出书架」，另排分享、编辑信息；
 *  - 按下时按钮走 spring 缩放（[animateFloatAsState] + [spring]），松手指回；
 *    弹簧刚度 / 阻尼取皮肤 `motion`，reduced 动效下弹簧参数仍由皮肤归一化值接管。
 *
 * @param enabled 整排动作是否可用；false 时不拦截点击、不派发动作。
 * @param onAction 动作回调，由上层接线层消费跳转 / 书架 / 分享 / 编辑。
 */
@Composable
fun DetailActions(
    enabled: Boolean,
    onAction: (DetailAction) -> Unit,
    status: ReadStatus = ReadStatus.Unread,
    inShelf: Boolean = false,
) {
    val spec = LocalSkin.current
    val secondary = remember(inShelf) {
        listOf(
            if (inShelf) DetailAction.RemoveShelf else DetailAction.AddShelf,
            DetailAction.Share,
            DetailAction.EditMeta,
        )
    }

    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        PrimaryButton(
            label = primaryLabelFor(status),
            enabled = enabled,
            onClick = { onAction(primaryActionFor(status)) },
            modifier = Modifier.weight(1f),
        )
        secondary.forEach { action ->
            SecondaryButton(
                label = actionLabel(action),
                enabled = enabled && actionEnabled(action, inShelf),
                onClick = { onAction(action) },
            )
        }
    }
}

/** 主按钮：浮起纸面 + 描金细边；按下 spring 缩放到 0.96f，松手回弹。 */
@Composable
private fun PrimaryButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    PressableButton(
        enabled = enabled,
        onClick = onClick,
        modifier = modifier
            .background(Color(spec.palette.paperRaised), RoundedCornerShape(10.dp))
            .border(1.dp, Color(spec.palette.gold1), RoundedCornerShape(10.dp))
            .padding(horizontal = 18.dp, vertical = 12.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(color = Color(spec.palette.textPrimary), fontSize = 16.sp),
        )
    }
}

/** 次按钮：纯文字键，无衬底；文案取 textSecondary。 */
@Composable
private fun SecondaryButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val spec = LocalSkin.current
    PressableButton(
        enabled = enabled,
        onClick = onClick,
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 12.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(color = Color(spec.palette.textSecondary), fontSize = 13.sp),
        )
    }
}

/**
 * 按压回弹壳：内部记录按下态，缩放走 spring；
 * 不可用时不响应按压与点击。内容由 [content] 给出。
 */
@Composable
private fun PressableButton(
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val spec = LocalSkin.current
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(
            stiffness = spec.motion.springStiffness.coerceAtLeast(0f),
            dampingRatio = spec.motion.springDamping.coerceAtLeast(0f),
        ),
        label = "detail-action-scale",
    )

    Box(
        modifier
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .pointerInput(enabled) {
                detectTapGestures(
                    onPress = {
                        if (!enabled) return@detectTapGestures
                        pressed = true
                        try { awaitRelease() } finally { pressed = false }
                    },
                    onTap = { if (enabled) onClick() },
                )
            },
    ) {
        content()
    }
}
