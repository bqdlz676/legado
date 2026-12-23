package io.legado.app.core.notesidebar.anchorline

/**
 * 引线锚点解析结果：避让 / 钳制后的落点与处置标记（不可变纯数据）。
 *
 * 为什么独立成件：解析产出分「原样落位 / 上边界钳制 / 下边界钳制 / 间距避让」几种
 * 互斥状态，标记随结果一起封闭；视图层只读本件画线，不再回算几何。
 *
 * @param slotIndex 回传槽位序号，便于接线层把锚点对回槽位
 * @param noteId 回传注记身份 id
 * @param resolvedY 避让与钳制后的锚点 y 坐标（版心顶为 0，向下为正）
 * @param clampedTop 是否因高于上内距被钳到上边界
 * @param clampedBottom 是否因低于下内距（或避让越界）被钳到下边界
 * @param gapPushed 是否因相邻锚点间距不足被向下推让
 */
data class AnchorResult(
    val slotIndex: Int,
    val noteId: String,
    val resolvedY: Float,
    val clampedTop: Boolean,
    val clampedBottom: Boolean,
    val gapPushed: Boolean,
)
