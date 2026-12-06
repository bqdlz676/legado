package io.legado.app.ui2.shelf.terrain

import androidx.compose.ui.geometry.Offset

/**
 * 等距地形布局：格宽 / 格高（px 语义）与隆起压深比。
 *
 * 投影口径（等距轴测）：
 *  x = (col - row) * cellWidth / 2
 *  y = (col + row) * cellHeight / 2 - height * depthScale
 * 高度越大越往上抬；[height] 越界夹到 0f..1f，负值高度不外推。
 */
data class TerrainLayout(
    val cellWidth: Float,
    val cellHeight: Float,
    val depthScale: Float,
) {

    /** 把格点 (col, row) 连同隆起 [height] 投到等距平面上的 [Offset]。 */
    fun project(col: Int, row: Int, height: Float): Offset {
        val lifted = height.coerceIn(0f, 1f)
        val x = (col - row) * cellWidth / 2f
        val y = (col + row) * cellHeight / 2f - lifted * depthScale
        return Offset(x, y)
    }
}
