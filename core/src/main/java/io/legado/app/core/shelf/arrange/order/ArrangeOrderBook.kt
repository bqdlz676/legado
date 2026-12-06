package io.legado.app.core.shelf.arrange.order

/**
 * 排序输入快照（不可变纯数据；core 侧不持有 Room 实体，接入层负责实体换算）。
 *
 * @param id 稳定条目标识；主键与书名并列后的最终兜底键，仅用于消除并列不确定性。
 * @param title 书名原文；书名档主键，也是其余档位并列时的确定性兜底键。
 * @param author 作者原文；作者档主键。
 * @param lastReadAt 最近阅读时间戳（毫秒，历元由外层定义）；最近阅读档主键，缺失口径见 [ArrangeOrderConstants.MISSING_TIME]。
 * @param manualOrder 手动序序号；手动序档主键，缺失口径见 [ArrangeOrderConstants.MISSING_MANUAL]。
 */
data class ArrangeOrderBook(
    val id: String,
    val title: String,
    val author: String,
    val lastReadAt: Long,
    val manualOrder: Int,
)
