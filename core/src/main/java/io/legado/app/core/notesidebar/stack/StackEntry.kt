package io.legado.app.core.notesidebar.stack

/**
 * 堆叠候选条目：一条注记参与同类堆叠前的快照（不可变纯数据）。
 *
 * 为什么独立成件：条目只描述身份、类别与落位 / 时刻，不挂堆叠归属；分组内核只消费
 * 本件字段，纯 JVM 侧可单测。
 *
 * @param entryId 条目身份 id；空白无法回显，进内核后剔除留痕；同 id 重复只留首现
 * @param kind 同类堆叠键；空白归一到默认类，不判为脏数据
 * @param chapterIndex 章节序号（0 起始）；<0 为脏落位，内核剔除留痕
 * @param pageIndex 页序号（章内 0 起始）；<0 为脏落位，内核剔除留痕
 * @param lineOffset 页内落点字位（含）；<0 不吸附任何字，内核剔除留痕
 * @param createdAtMs 条目时刻（毫秒，入参化；本层禁读系统钟，时刻由接线层灌入）
 */
data class StackEntry(
    val entryId: String,
    val kind: String,
    val chapterIndex: Int,
    val pageIndex: Int,
    val lineOffset: Int,
    val createdAtMs: Long,
)
