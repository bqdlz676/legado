package io.legado.app.ui2.sourcepage.view

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.sourcepage.SourcePageTokens
import io.legado.app.ui2.sourcepage.state.SourceItemUi

/**
 * 书源单行：左侧状态点 + 名称 / 域名 + 右侧时间文案与自绘开关。
 * 启用项的暖金竖条由 [SourceList] 在行首绘制，本件不重复画条。
 * 颜色全部取自皮肤色板，不引 material3 组件。
 */
@Composable
fun SourceRow(
    source: SourceItemUi,
    nowMs: Long,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StatusDot(enabled = source.enabled)
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            BasicText(
                text = source.name,
                style = TextStyle(
                    color = Color(spec.palette.textPrimary),
                    fontSize = 15.sp,
                ),
            )
            BasicText(
                text = domainOf(source.url),
                style = TextStyle(
                    color = Color(spec.palette.textTertiary),
                    fontSize = 12.sp,
                ),
            )
        }
        BasicText(
            text = source.statusText(nowMs),
            style = TextStyle(
                color = Color(spec.palette.textSecondary),
                fontSize = 11.sp,
            ),
        )
        ToggleSwitch(enabled = source.enabled, onToggle = onToggle)
    }
}

/** 状态点：启用取 success 绿，停用取墨色四阶；直径 8dp，纯圆。 */
@Composable
private fun StatusDot(enabled: Boolean) {
    val spec = LocalSkin.current
    val dotColor = if (enabled) {
        Color(spec.palette.success)
    } else {
        Color(spec.palette.ink4)
    }
    Box(
        Modifier
            .size(8.dp)
            .background(dotColor, CircleShape),
    )
}

/** 自绘开关：40dp 轨道 + 16dp 圆钮；点击在启用 / 停用间切换，回调上层落库。 */
@Composable
private fun ToggleSwitch(enabled: Boolean, onToggle: (Boolean) -> Unit) {
    val spec = LocalSkin.current
    val track = if (enabled) {
        Color(spec.palette.gold2).copy(alpha = SourcePageTokens.DISABLED_GOLD_ALPHA)
    } else {
        Color(spec.palette.paperSunken)
    }
    Row(
        Modifier
            .width(40.dp)
            .height(22.dp)
            .background(track, CircleShape)
            .clickable { onToggle(!enabled) }
            .padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (enabled) Arrangement.End else Arrangement.Start,
    ) {
        Box(
            Modifier
                .size(16.dp)
                .background(Color(spec.palette.paperRaised), CircleShape),
        )
    }
}

/** 从规则地址提取域名：去协议头、截首个斜杠前一段；地址为空返回空串。 */
internal fun domainOf(url: String): String {
    val trimmed = url.trim()
    if (trimmed.isEmpty()) return ""
    val noScheme = trimmed.removePrefix("https://").removePrefix("http://")
    return noScheme.substringBefore('/').ifBlank { trimmed }
}
