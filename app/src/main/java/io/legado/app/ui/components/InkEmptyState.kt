package io.legado.app.ui.components

import androidx.compose.foundation.Image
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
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
    val guide = message.ifBlank { if (effectiveOffline) "当前离线，展示缓存内容" else "暂无内容" }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(if (compact) 12.dp else 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        EmptyIcon(offline = effectiveOffline, compact = compact)
        Spacer(Modifier.height(if (compact) 10.dp else 16.dp))
        androidx.compose.foundation.text.BasicText(
            text = guide,
            style = TextStyle(
                color = ComponentTokens.textTertiary,
                fontSize = if (compact) 13.sp else 14.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
        val label = actionLabel ?: if (effectiveOffline) "重试" else null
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
                standaloneInteractive = effectiveOffline,
            )
        }
    }
}

@Composable
private fun EmptyIcon(offline: Boolean, compact: Boolean) {
    val iconSize = if (compact) 44.dp else 64.dp
    // 状态徽记单源归 vector：离线断环 ic_state_offline，其余空态落文金点 ic_state_empty；
    // 旧 Canvas 金点 / 朱砂落款点 / 古铜小环退役，几何与配色以切片-24 图标为准。
    val iconRes = if (offline) R.drawable.ic_state_offline else InkIconSet.STATE_EMPTY
    Box(
        Modifier
            .size(iconSize)
            .clip(RoundedCornerShape(50))
            .background(ComponentTokens.bgPage),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(iconSize),
        )
    }
}
