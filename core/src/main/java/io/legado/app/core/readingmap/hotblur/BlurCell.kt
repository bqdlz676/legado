package io.legado.app.core.readingmap.hotblur

/**
 * 扩散后格：槽位 + 扩散强度快照（不可变）。
 *
 * @property col 列下标
 * @property row 行下标
 * @property value 扩散后强度；边界收缩后的归一值
 */
data class BlurCell(
    val col: Int,
    val row: Int,
    val value: Double,
)

/**
 * 扩散成品：网格尺寸 + 有结果的槽位；输入为空时 cells 为空。
 *
 * 〔为什么不出全槽位零值格〕零强度格由色阶层落透明色，扩散层只回传被摊薄过的实格，
 * 避免下游遍历整张大表找零。
 */
data class BlurGrid(
    val cols: Int,
    val rows: Int,
    val cells: List<BlurCell>,
)
