package io.legado.app.core.peoplegraph.labelrank

/**
 * 待避让标签（入参快照；处理器只读不改）。
 *
 * 与既有 `map3ddeepen.label.LabelSlot`、`timeline.label.LabelSpec` 同属标签布局口径，
 * 按 FQN 隔离：本件归属人物图谱标签避让，不含地图／时间线布局语义；互不 import。
 *
 * @param labelId 标签稳定标识；空白落 Unacceptable。
 * @param ownerId 标签所属人物标识；空白落 Unacceptable。
 * @param text 标签文案；空白落 Unacceptable。
 * @param x 标签原横坐标。
 * @param y 标签原纵坐标。
 * @param width 标签矩形宽；非正落 Unacceptable。
 * @param height 标签矩形高；非正落 Unacceptable。
 * @param priority 避让优先级：大者先占位；相同优先级按 [labelId] 字典序兜底。
 */
data class LabelEntry(
    val labelId: String,
    val ownerId: String,
    val text: String,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val priority: Int,
)
