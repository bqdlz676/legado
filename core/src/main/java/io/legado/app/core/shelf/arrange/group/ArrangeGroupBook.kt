package io.legado.app.core.shelf.arrange.group

/**
 * 分组归并输入快照（不可变纯数据；core 侧不持有 Room 实体，接入层负责实体换算）。
 *
 * @param id 稳定条目标识；组内去重按此判定，同 id 多条只保首条。空白 id 不作去重键，原样保留。
 * @param title 书名原文；仅随条目回传留痕，不参与分组归并口径。
 * @param rawGroup 分组名原文；规范化口径见 [ArrangeGroupMerger.normalizeName]，本件不自行折叠。
 */
data class ArrangeGroupBook(
    val id: String,
    val title: String,
    val rawGroup: String,
)
