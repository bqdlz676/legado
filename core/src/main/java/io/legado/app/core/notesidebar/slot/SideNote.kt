package io.legado.app.core.notesidebar.slot

/**
 * 侧栏候选项：一条摘录 / 高亮注记在侧栏槽位分配前的落位快照（不可变纯数据）。
 *
 * 为什么独立成件：候选项只描述「哪一章哪一页哪个字位挂了哪条注记、归哪一类」，
 * 不挂槽位号、不挂视图状态；槽位分配内核只消费本件字段，纯 JVM 侧可单测。
 *
 * 〔口径冻结〕
 * - 跨章候选项绝不并入同一枚槽位；同章多注是否合并由分配内核开关决定。
 * - [noteId] 空白无法回显注记身份，进内核后剔除留痕；[kind] 仅供下游同类堆叠参考，
 *   本件不参与槽位合并判定。
 *
 * @param chapterIndex 章节序号（0 起始）；<0 为脏落位，内核剔除留痕
 * @param pageIndex 页序号（章内 0 起始）；<0 为脏落位，内核剔除留痕
 * @param lineOffset 页内落点字位（含）；<0 不吸附任何字，内核剔除留痕
 * @param noteId 注记身份 id；同 id 重复候选项只保留首现
 * @param kind 注记类别（同类堆叠键，槽位内核原样透传不判重）
 * @param placedAtMs 落位时刻（毫秒，入参化；本层禁读系统钟，时刻由接线层灌入）
 */
data class SideNote(
    val chapterIndex: Int,
    val pageIndex: Int,
    val lineOffset: Int,
    val noteId: String,
    val kind: String,
    val placedAtMs: Long,
)
