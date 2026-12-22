package io.legado.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.contract.ComponentVisualState
import io.legado.app.ui.components.motion.rememberReduceMotion
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * Toast 轻提示：成功（暖金）/ 失败（朱砂）/ 提示（石青）三色。
 *
 * 空消息不渲染；离线提示走 INFO 色；动作按钮可选。状态取唯一契约模型 [ComponentVisualState]：
 * 禁用 / 加载 / 离线档动作按钮不响应点击（eventsAllowed=false）。宿主负责定时收起，本组件只做呈现与回调。
 */
enum class ToastKind { SUCCESS, FAILURE, INFO }

data class ToastMessage(
    val id: Long,
    val kind: ToastKind,
    val text: String,
    val actionLabel: String? = null,
) {
    /** 自检：空文本不允许入队 */
    val isValid: Boolean get() = text.isNotBlank()

    companion object {
        fun success(id: Long, text: String, actionLabel: String? = null) =
            ToastMessage(id, ToastKind.SUCCESS, text, actionLabel)

        fun failure(id: Long, text: String, actionLabel: String? = null) =
            ToastMessage(id, ToastKind.FAILURE, text, actionLabel)

        fun info(id: Long, text: String, actionLabel: String? = null) =
            ToastMessage(id, ToastKind.INFO, text, actionLabel)
    }
}

object ToastPalette {
    /** 各色主题条 / 圆点取色（纯数值，供单测断言） */
    fun colorOf(kind: ToastKind): Long = when (kind) {
        ToastKind.SUCCESS -> ComponentPalette.BRAND_GOLD
        ToastKind.FAILURE -> ComponentPalette.TEXT_ACCENT
        ToastKind.INFO -> ComponentPalette.STONE_BLUE
    }

    fun composeColor(kind: ToastKind): Color = Color(colorOf(kind))
}

@Composable
fun InkToastHost(
    toasts: List<ToastMessage>,
    modifier: Modifier = Modifier,
    onAction: (ToastMessage) -> Unit = {},
    onDismiss: (ToastMessage) -> Unit = {},
) {
    if (toasts.none { it.isValid }) return
    Column(
        modifier = modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        toasts.filter { it.isValid }.forEach { toast ->
            InkToast(toast, onAction = { onAction(toast) }, onDismiss = { onDismiss(toast) })
        }
    }
}

@Composable
fun InkToast(
    toast: ToastMessage,
    modifier: Modifier = Modifier,
    state: ComponentVisualState = ComponentVisualState.DEFAULT,
    onAction: () -> Unit = {},
    onDismiss: () -> Unit = {},
) {
    if (!toast.isValid) return

    // 宿主取色走当前皮肤色板槽：成功暖金 gold1、失败朱砂 accent、提示石青 info；
    // ToastPalette.colorOf 公开返回契约保留（单测断言源），不在组合期二次取静态档。
    val palette = LocalSkin.current.palette
    val accent = when (toast.kind) {
        ToastKind.SUCCESS -> Color(palette.gold1)
        ToastKind.FAILURE -> Color(palette.accent)
        ToastKind.INFO -> Color(palette.info)
    }
    // J-6 reduce-motion：入场时长归零，Toast 直接落定，不淡入上移。
    val reduceMotion = rememberReduceMotion()
    val enter = animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(
            durationMillis = ComponentPalette.DURATION_CARD.takeUnless { reduceMotion } ?: 0,
            easing = ComponentTokens.cardEnterEasing,
        ),
        label = "toastEnter",
    ).value

    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .alpha(enter)
            .clip(shape)
            .background(ComponentTokens.bgSurface)
            .border(1.dp, ComponentTokens.colorDivider, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 左侧色条
        Box(
            Modifier
                .width(4.dp)
                .height(28.dp)
                .clip(RoundedCornerShape(50))
                .background(accent),
        )
        Spacer(Modifier.width(12.dp))
        androidx.compose.foundation.text.BasicText(
            text = toast.text,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 14.sp,
                lineHeight = ComponentTokens.lineHeight20,
                fontFamily = InkFonts.composeFamily,
            ),
            modifier = Modifier.weight(1f),
        )
        if (!toast.actionLabel.isNullOrBlank()) {
            Spacer(Modifier.width(10.dp))
            // 动作按钮许可读契约状态 eventsAllowed：禁用 / 加载 / 离线档不放行点击回调。
            val gesture = rememberInkGesture(enabled = state.eventsAllowed, onClick = onAction)
            val actionColor = if (state.eventsAllowed) ComponentTokens.colorLink else ComponentTokens.textTertiary
            Box(
                Modifier
                    .then(gesture.gestureModifier)
                    .clip(RoundedCornerShape(ComponentPalette.BUTTON_RADIUS_DP.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                androidx.compose.foundation.text.BasicText(
                    text = toast.actionLabel,
                    style = TextStyle(
                        color = actionColor,
                        fontSize = 13.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
            }
        }
    }
}
