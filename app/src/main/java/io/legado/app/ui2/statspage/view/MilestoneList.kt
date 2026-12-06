package io.legado.app.ui2.statspage.view

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 里程碑竖排列表。
 *
 * 达成口径：条目文案以 [ACHIEVED_MARKER] 前缀标记已达成，无前缀视为未达成。
 * 已达成：描金边（palette.gold1）+ textPrimary 正文；未达成：灰化 textTertiary + 凹陷纸面底，不描金。
 * 颜色全部取皮肤色板，不硬编码。
 *
 * 无数据兜底：[items] 为空时画一行占位文案「暂无里程碑」，不留空白区域。
 */
@Composable
fun MilestoneList(
    items: List<String>,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (items.isEmpty()) {
            BasicText(
                text = "暂无里程碑",
                style = TextStyle(color = Color(spec.palette.textTertiary), fontSize = 13.sp * spec.type.scale),
            )
            return
        }
        items.forEach { item ->
            MilestoneRow(item)
        }
    }
}

/** 单条里程碑：达成描金，未达成灰化；前缀标记不进入可见文案。 */
@Composable
private fun MilestoneRow(item: String) {
    val spec = LocalSkin.current
    val achieved = item.startsWith(ACHIEVED_MARKER)
    val label = if (achieved) item.removePrefix(ACHIEVED_MARKER) else item
    val textColor = if (achieved) {
        Color(spec.palette.textPrimary)
    } else {
        Color(spec.palette.textTertiary)
    }
    val shape = RoundedCornerShape(10.dp)

    Row(
        Modifier
            .fillMaxWidth()
            .then(
                if (achieved) {
                    Modifier.border(1.dp, Color(spec.palette.gold1), shape)
                } else {
                    Modifier.background(Color(spec.palette.paperSunken), shape)
                },
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(color = textColor, fontSize = 14.sp * spec.type.scale),
        )
    }
}

/** 已达成条目前缀标记；与上层里程碑文案约定一致。 */
private const val ACHIEVED_MARKER = "✦ "
