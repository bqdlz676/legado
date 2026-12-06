package io.legado.app.core.shelf.arrange.move

/**
 * 批量移动输入快照（不可变纯数据；core 侧不持有 Room 实体，接入层负责实体换算）。
 *
 * @param id 稳定条目标识；移动按此定位，重复移动请求亦按此判定幂等。
 * @param title 书名原文；仅随条目回传留痕，不参与移动口径。
 * @param currentGroup 当前所在分组名原文；规范化口径见 [ArrangeMoveMover.normalizeGroup]。
 */
data class ArrangeMoveBook(
    val id: String,
    val title: String,
    val currentGroup: String,
)
