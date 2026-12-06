package io.legado.app.ui2.statspage.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.modifier.frostedGlass
import io.legado.app.ui2.statspage.state.StatsPageData

/**
 * 三张汇总卡：总时长 / 活跃天数 / 连续天数，横排等宽。
 *
 * 卡面走磨砂毛玻璃 [frostedGlass]；数字用 [BasicText] 大字，标签取 textSecondary。
 * 无数据兜底：[data] 全零（空表）时仍画三张卡，数字显示「0」与「0 分钟」，不隐藏卡片、不留空位。
 * 颜色全部取自 `LocalSkin.current.palette`，不硬编码色值。
 */
@Composable
fun StatsSummaryCards(
    data: StatsPageData,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SummaryCard(
            label = "总时长",
            value = formatMinutes(data.totalMinutes),
            modifier = Modifier.weight(1f),
        )
        SummaryCard(
            label = "活跃天数",
            value = data.totalDays.coerceAtLeast(0).toString(),
            modifier = Modifier.weight(1f),
        )
        SummaryCard(
            label = "连续天数",
            value = data.streak.coerceAtLeast(0).toString(),
            modifier = Modifier.weight(1f),
        )
    }
}

/** 单张汇总卡：磨砂底 + 大字数值 + 小字标签，上下留白。 */
@Composable
private fun SummaryCard(
    label: String,
    value: String,
    modifier: Modifier,
) {
    val spec = LocalSkin.current
    Column(
        modifier
            .frostedGlass(spec)
            .padding(horizontal = 14.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = Color(spec.palette.textSecondary),
                fontSize = 12.sp * spec.type.scale,
            ),
        )
        BasicText(
            text = value,
            style = TextStyle(
                color = Color(spec.palette.textPrimary),
                fontSize = 22.sp * spec.type.scale,
                fontWeight = FontWeight(spec.type.displayWeight),
            ),
        )
    }
}

/** 分钟格式化：≥60 分拆「X 小时 Y 分」，不足 1 小时显示「Y 分钟」；负值按 0 兜底。 */
private fun formatMinutes(totalMinutes: Int): String {
    val minutes = totalMinutes.coerceAtLeast(0)
    val hours = minutes / 60
    val rest = minutes % 60
    return when {
        hours > 0 && rest > 0 -> "$hours 小时 $rest 分"
        hours > 0 -> "$hours 小时"
        else -> "$rest 分钟"
    }
}
