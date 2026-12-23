package io.legado.app.core.notesidebar.slot

/**
 * 侧栏分配后槽位：一枚槽位收纳一章（或单条）注记，超出容量者降级为计数态。
 *
 * 为什么独立成件：槽位号、收纳清单、降级标记是分配内核的封闭产出；展示层只读本件，
 * 不再回查候选项清单，避免视图侧二次合并造成计数漂移。
 *
 * @param slotIndex 槽位序号（0 起始，按确定性排序后的分配顺序）
 * @param chapterIndex 槽位归属章序号；跨章不并枚
 * @param pageIndex 槽位首条注记所在页序号（收纳多条时保首现页）
 * @param count 槽位收纳注记条数；恒等于 [noteIds] 长度，[countMatches] 供自检对账
 * @param noteIds 收纳注记身份清单，保持候选项入参先后（不按 id 重排）
 * @param firstOffset 首条注记落点字位，供槽位间确定性排序与引线锚点取位
 * @param downgraded 是否超出槽位容量降级为计数态；`true` 时本槽只出计数明细，不展开单条
 */
data class SideSlot(
    val slotIndex: Int,
    val chapterIndex: Int,
    val pageIndex: Int,
    val count: Int,
    val noteIds: List<String>,
    val firstOffset: Int,
    val downgraded: Boolean,
) {
    /** 计数与清单长度恒等；分配过程丢身份时此式不成立，供单测与对账断言。 */
    val countMatches: Boolean get() = count == noteIds.size
}
