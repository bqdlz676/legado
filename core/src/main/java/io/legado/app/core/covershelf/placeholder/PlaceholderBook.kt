package io.legado.app.core.covershelf.placeholder

/**
 * 占位配色输入快照（不可变纯数据；core 侧不持有书籍实体，接线层负责实体换算）。
 *
 * @param title 书名；配色散列键。null / 归一后空白走无可用书名分支，不产配色方案。
 */
data class PlaceholderBook(
    val title: String?,
)
