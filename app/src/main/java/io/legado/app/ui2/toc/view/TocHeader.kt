package io.legado.app.ui2.toc.view

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.toc.state.SortMode

/**
 * 目录页头部：书名 + 章数，右侧排序切换胶囊（正序 / 倒序 / 按字数）。
 * 点击某个胶囊回调 [onSort] 对应 [SortMode]；当前选中胶囊填描金底、反色文字。
 * 标题与章数只做展示，不响应点击；颜色全部取自当前皮肤色板。
 */
@Composable
fun TocHeader(
    title: String,
    count: Int,
    sortMode: SortMode,
    onSort: (SortMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = title,
                style = TextStyle(
                    color = Color(spec.palette.textPrimary),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                ),
                modifier = Modifier.weight(1f),
            )
            BasicText(
                text = "$count 章",
                style = TextStyle(
                    color = Color(spec.palette.textSecondary),
                    fontSize = 13.sp,
                ),
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SortMode.entries.forEach { mode ->
                val selected = mode == sortMode
                Box(
                    Modifier
                        .background(
                            if (selected) Color(spec.palette.gold1)
                            else Color(spec.palette.paperSunken),
                            RoundedCornerShape(16.dp),
                        )
                        .clickable { onSort(mode) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    BasicText(
                        text = sortLabel(mode),
                        style = TextStyle(
                            color = if (selected) Color(spec.palette.paperBase)
                            else Color(spec.palette.textSecondary),
                            fontSize = 12.sp,
                        ),
                    )
                }
            }
        }
    }
}

/** 排序口径的展示文案；枚举值与文案一一对应，新增口径需同步补标签。 */
private fun sortLabel(mode: SortMode): String = when (mode) {
    SortMode.Asc -> "正序"
    SortMode.Desc -> "倒序"
    SortMode.ByLength -> "按字数"
}
