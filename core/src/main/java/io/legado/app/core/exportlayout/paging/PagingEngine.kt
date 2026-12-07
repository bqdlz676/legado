package io.legado.app.core.exportlayout.paging

/**
 * 分页引擎：按行厚分页，回收页底孤行，末页不足下限从前页拉回（纯 JVM 纯函数）。
 *
 * 为什么先分页再回收而不是边排边判：初始切分只看行厚，规则简单可复核；
 * 回收与填充作为后处理两轮扫描，每轮结论都落留痕，便于回查哪一页被调整过。
 *
 * 顺序口径：挪行只在邻页之间平移，不换段序、不删行；回执总行数守恒供核对。
 */
object PagingEngine {

    /**
     * 执行分页。
     *
     * @param lines 待排行序列（阅读顺序）。
     * @param linesPerPage 每页可排行数；≤0 判非法。
     * @param minFill 末页最少保留行数；≤0 判非法。
     * @param nowMs 调用方带入时间戳（毫秒）；本件不读系统钟。
     */
    fun paginate(
        lines: List<ExportLine>,
        linesPerPage: Int,
        minFill: Int,
        nowMs: Long,
    ): PagingPlan {
        // 容量判据：每页行数与填充下限都必须为正，非法则不出分页结果。
        if (linesPerPage <= 0 || minFill <= 0) {
            return PagingPlan(
                pages = emptyList(),
                traces = listOf(PagingTrace.InvalidParameter("每页行数与填充下限必须为正")),
                widowRecovered = 0,
                filledLast = false,
                invalid = true,
                recordedAtMs = nowMs,
            )
        }
        // 空输入基线：无行可排，留 EmptyInput。
        if (lines.isEmpty()) {
            return PagingPlan(
                pages = emptyList(),
                traces = listOf(PagingTrace.EmptyInput),
                widowRecovered = 0,
                filledLast = false,
                invalid = false,
                recordedAtMs = nowMs,
            )
        }

        // 第一轮：按行厚整页装满，余量入末页。
        val pages = mutableListOf<MutableList<ExportLine>>()
        var chunk = mutableListOf<ExportLine>()
        for (ln in lines) {
            chunk += ln
            if (chunk.size == linesPerPage) {
                pages += chunk
                chunk = mutableListOf()
            }
        }
        if (chunk.isNotEmpty()) pages += chunk

        val traces = mutableListOf<PagingTrace>()
        var widowCount = 0

        // 第二轮：孤行回收。页底残尾（非段首行）挪到下一页页首；
        // 本页至少留一行，下一页未满容量才挪，避免把下一页撑超。
        var i = 0
        while (i < pages.size - 1) {
            val cur = pages[i]
            val next = pages[i + 1]
            if (cur.size > 1 && !cur.last().isParaStart && next.size < linesPerPage) {
                val moved = cur.removeAt(cur.size - 1)
                next.add(0, moved)
                widowCount++
                traces += PagingTrace.WidowRecovered(i, 1)
            }
            i++
        }

        // 第三轮：末页填充。末页不足 minFill 时从前页尾拉回；前页至少保一行，
        // 拉不出来（前页只剩一行）就保留现状，不强行拆段。
        var filled = false
        if (pages.size >= 2) {
            val last = pages.last()
            val prev = pages[pages.size - 2]
            var pulled = 0
            while (last.size < minFill && prev.size > 1) {
                last.add(0, prev.removeAt(prev.size - 1))
                pulled++
            }
            if (pulled > 0) {
                traces += PagingTrace.LastPageFilled(pulled)
                filled = true
            }
        }

        val result = pages.mapIndexed { idx, ls -> ExportPage(idx, ls.toList()) }
        return PagingPlan(
            pages = result,
            traces = traces,
            widowRecovered = widowCount,
            filledLast = filled,
            invalid = false,
            recordedAtMs = nowMs,
        )
    }
}
