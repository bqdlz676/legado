package io.legado.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.contract.ComponentVisualState

/**
 * EmptyState 空状态：图标（纸白圆 + 暖金点 + 朱砂落款式红点）+ 一行引导文字 + 可选操作按钮。
 *
 * 状态取唯一契约模型 [ComponentVisualState]：覆盖空数据与离线两态——离线时说明文案换成缓存兜底，
 * 操作按钮默认为「重试」。`offline` 布尔为既有入参，与显式 `state` 取并集；两者都缺省走默认档。
 * 文案为空时回落到「暂无内容」，不允许空白态。
 */
@Composable
fun InkEmptyState(
    message: String,
    modifier: Modifier = Modifier,
    offline: Boolean = false,
    state: ComponentVisualState = ComponentVisualState.DEFAULT,
    compact: Boolean = false,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    val effectiveOffline = offline || state == ComponentVisualState.OFFLINE
    val effectiveError = state == ComponentVisualState.ERROR
    val guide = message.ifBlank {
        when {
            effectiveError -> stringResource(R.string.empty_error)
            effectiveOffline -> stringResource(R.string.empty_offline)
            else -> stringResource(R.string.empty_default)
        }
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(if (compact) 12.dp else 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        EmptyIcon(offline = effectiveOffline, error = effectiveError, compact = compact)
        Spacer(Modifier.height(if (compact) 10.dp else 16.dp))
        androidx.compose.foundation.text.BasicText(
            text = guide,
            style = TextStyle(
                // J-2 三级辅助正文取可读变体：浅底 / 绢帛面对比达 AA；主三级色只留给禁用 / 遮罩豁免档。
                color = ComponentTokens.textTertiaryReadable,
                fontSize = if (compact) ComponentTokens.fontSize13 else ComponentTokens.fontSize14,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        val label = actionLabel ?: when {
            effectiveError -> stringResource(R.string.empty_error)
            effectiveOffline -> stringResource(R.string.empty_action_retry)
            else -> null
        }
        if (!label.isNullOrBlank()) {
            Spacer(Modifier.height(14.dp))
            InkButton(
                text = label,
                onClick = onAction,
                variant = InkButtonVariant.SECONDARY,
                offline = effectiveOffline,
                state = state,
                // B17 分闸：重试是离线恢复入口，独立于容器 OFFLINE 禁点闸放行自身点击；
                // 契约 OFFLINE 本体 eventsAllowed=false 的全局语义不动，EMPTY 态本就放行。
                standaloneInteractive = effectiveOffline || effectiveError,
            )
        }
    }
}

@Composable
private fun EmptyIcon(offline: Boolean, error: Boolean, compact: Boolean) {
    val iconSize = if (compact) 44.dp else 64.dp
    Box(
        Modifier
            .size(iconSize)
            .clip(RoundedCornerShape(50))
            .background(ComponentTokens.bgPage),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(iconSize)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            // 暖金点（落文视觉签名，8dp 等比缩放）
            drawCircle(
                color = ComponentTokens.brandGold,
                radius = if (compact) 5f else 7f,
                center = Offset(cx, cy - 4f),
            )
            // 朱砂落款红点
            drawCircle(
                color = ComponentTokens.textAccent,
                radius = if (compact) 2.5f else 3.5f,
                center = Offset(cx + 10f, cy + 8f),
            )
            if (offline) {
                // 离线：古铜小环
                drawCircle(
                    color = ComponentTokens.brandCopper,
                    radius = if (compact) 12f else 16f,
                    center = Offset(cx, cy),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5f),
                )
            } else if (error) {
                // 错误：朱砂小环（失败 / 不可用专用档）
                drawCircle(
                    color = ComponentTokens.textAccent,
                    radius = if (compact) 12f else 16f,
                    center = Offset(cx, cy),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5f),
                )
            }
        }
    }
}
