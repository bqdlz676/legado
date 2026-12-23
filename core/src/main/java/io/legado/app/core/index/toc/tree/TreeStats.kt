package io.legado.app.core.index.toc.tree

/**
 * 目录树统计快照纯规则内核：总章数、卷数、已读章数。
 *
 * 为什么归 core/index：计数是给定树快照与已读章序集合后的纯数值规则，可在纯 JVM 下单测；
 * 本件不读时钟 / 网络、不就地改动入参集合，不引用平台包与视觉层包。进度写入、阅读状态持久化
 * 归接线层，本件只出只读统计快照。
 *
 * 〔口径冻结〕
 * - 总章数：全树节点总数（含卷 / 节标题节点，含被折叠隐藏者）。
 * - 卷数：顶层（level = 0）节点数；根级之外的层级节点不计卷。
 * - 已读章数：章序落在已读集合内的节点数；集合内章序在树中不存在不计入；负数章序忽略。
 * - 空树三项计数均为 0，不除零、不猜默认值。
 */
object TreeStats {

    /** 统计快照（不可变）。 */
    data class StatsSnapshot(
        val totalChapters: Int,
        val totalVolumes: Int,
        val readChapterCount: Int,
    )

    /**
     * 计算门面：递归遍历树计数。本函数纯：同输入两次调用三项计数一致。
     *
     * @param roots 顶层节点列表。
     * @param readChapterNos 已读章序集合；由调用方传入，本件不回写。
     */
    fun compute(roots: List<TocNode>, readChapterNos: Set<Int>): StatsSnapshot {
        if (roots.isEmpty()) {
            return StatsSnapshot(0, 0, 0)
        }
        val validRead = readChapterNos.filter { it >= 0 }.toSet()
        var total = 0
        var read = 0

        fun walk(node: TocNode) {
            total += 1
            if (node.chapterNo in validRead) read += 1
            node.children.forEach { walk(it) }
        }

        roots.forEach { walk(it) }
        return StatsSnapshot(totalChapters = total, totalVolumes = roots.size, readChapterCount = read)
    }
}
