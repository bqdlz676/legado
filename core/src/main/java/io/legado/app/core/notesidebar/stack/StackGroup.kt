package io.legado.app.core.notesidebar.stack

/**
 * 同类堆叠：同一类别下的条目集合，附截断标记（不可变纯数据）。
 *
 * 为什么独立成件：堆叠是分组内核的封闭产出；展开顺序、截断状态随堆叠一起交付，
 * 视图层只读本件，不再回查候选清单。
 *
 * @param kind 堆叠类别键
 * @param entries 组内条目，按时刻 → 落点 → 身份 id 确定性排序
 * @param count 组内保留条目数；恒等于 [entries] 长度，[countMatches] 供自检对账
 * @param truncated 是否曾因超出堆叠上限截断；`true` 时被截条目已进报告留痕
 */
data class StackGroup(
    val kind: String,
    val entries: List<StackEntry>,
    val count: Int,
    val truncated: Boolean,
) {
    /** 计数与清单长度恒等；分组过程丢身份时此式不成立，供单测与对账断言。 */
    val countMatches: Boolean get() = count == entries.size
}
