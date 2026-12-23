package io.legado.app.ui2.statspage.view

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.statspage.state.HEAT_LEVEL_COUNT
import io.legado.app.ui2.statspage.state.levelOf

/**
 * 阅读热度图：Canvas 自绘 7 行 × [weeks] 列方格，不引图表库。
 *
 * 入参 [cells] 为「方格序号 → 当日分钟」，序号口径见 [io.legado.app.ui2.statspage.state.cells]。
 * 五级色阶：0 级落纸面凹陷色；1..4 级由皮肤主色（palette.accent）向暖金（palette.gold2）线性插值，
 * 满档取暖金。格间留白 2dp；颜色全部取皮肤色板，不硬编码。
 *
 * 无数据兜底：[cells] 为空时仍按 [weeks] 画出 7 × weeks 空白底格（0 级色），不留白框；
 * 所有格子分钟为 0 时同样只画底格，不出现高亮块。
 */
@Composable
fun HeatmapGrid(
    cells: List<Pair<Int, Int>>,
    weeks: Int,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    val accent = Color(spec.palette.accent)
    val gold = Color(spec.palette.gold2)
    val empty = Color(spec.palette.paperSunken)
    val maxMinutes = cells.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1

    Canvas(
        modifier
            .fillMaxWidth()
            .height((GRID_ROWS * CELL_DP).dp),
    ) {
        val cols = weeks.coerceAtLeast(0)
        val gap = GAP_DP.dp.toPx()
        if (cols == 0 || size.width <= 0f || size.height <= 0f) return@Canvas

        val cellW = (size.width - gap * (cols - 1)) / cols
        val cellH = (size.height - gap * (GRID_ROWS - 1)) / GRID_ROWS
        val bySlot = cells.toMap()

        for (col in 0 until cols) {
            for (row in 0 until GRID_ROWS) {
                val slot = col * GRID_ROWS + row
                val minutes = bySlot[slot] ?: 0
                val level = levelOf(minutes, maxMinutes)
                val color = heatColor(level, accent, gold, empty)
                val left = col * (cellW + gap)
                val top = row * (cellH + gap)
                drawRect(
                    color = color,
                    topLeft = Offset(left, top),
                    size = Size(cellW, cellH),
                )
            }
        }
    }
}

/** 五级取色：0 级空底色；1..4 级主色 → 暖金按档位插值，满档落金。 */
private fun heatColor(level: Int, base: Color, gold: Color, empty: Color): Color {
    if (level <= 0) return empty
    val t = (level - 1).toFloat() / (HEAT_LEVEL_COUNT - 2).coerceAtLeast(1).toFloat()
    return lerp(base, gold, t.coerceIn(0f, 1f))
}

private const val GRID_ROWS = 7
private const val CELL_DP = 12
private const val GAP_DP = 2
