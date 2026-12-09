package io.legado.app.core.paginate.flow

/**
 * 已测量块的页内布局条目（不可变纯数据；由测量层结果折算而来，本层只读不改）。
 *
 * @param blockIndex 块在原清单中的序号（0 起始），跨页切分的同一块在两页条目里共用此序号
 * @param lineCount 块（或块的本页片段）所占行数；必须 ≥ 1
 * @param pixelHeight 块（或片段）占高（px）；必须非负
 */
data class BlockSpan(
    val blockIndex: Int,
    val lineCount: Int,
    val pixelHeight: Double,
)

/**
 * 页跨度：一页内首尾块索引与合计行数、占高。
 *
 * @param firstBlock 页内首个块序号
 * @param lastBlock 页内末个块序号；超长块跨页时，相邻两页的首尾索引会落在同一块上
 * @param lineCount 页内合计行数
 * @param pixelHeight 页内合计占高（px）
 */
data class PageSpan(
    val firstBlock: Int,
    val lastBlock: Int,
    val lineCount: Int,
    val pixelHeight: Double,
)

/**
 * 纯函数分页流规划器（纯 JVM）：把测量后的块占高按可用高装箱成页，段不跨页（超长段除外），
 * 页尾不留单行。
 *
 * 为什么归 core：块到页的分配是给定占高清单与可用高后的确定性装箱；同输入两次调用逐字一致；
 * 不依赖测量器内部状态、不读系统钟、不触 IO，时间戳由 [atMs] 入参传入。
 */
object FlowPlanner {

    /** 浮点装箱容差（px）：占高与可用高比较时吸收双精度误差，避免临界值反复折行。 */
    private const val EPS: Double = 1e-9

    /**
     * 分页入口：[spans] 按 [availHeight] 顺序装箱，整段优先同页；单段占高超可用高时按行
     * 跨页切分；页尾单行块能下移则下移，移不动则记孤行降级。
     * 适用条件：[spans] 非空、占高与行数测量合法、[availHeight] 放得下至少一行。
     */
    fun flow(spans: List<BlockSpan>, availHeight: Double, atMs: Long): FlowResult {
        validate(spans, availHeight)?.let { return it }

        val work = spans.toMutableList()
        val pages = mutableListOf<MutableList<BlockSpan>>()
        val orphanNotes = mutableListOf<String>()
        var i = 0
        var pending: BlockSpan? = null // 上一页尾下移来的单行块，作为下一页首个块
        while (i < work.size || pending != null) {
            val page = mutableListOf<BlockSpan>()
            var pageHeight = 0.0
            pending?.let {
                page += it
                pageHeight += it.pixelHeight
                pending = null
            }
            while (i < work.size) {
                val block = work[i]
                if (pageHeight + block.pixelHeight <= availHeight + EPS) {
                    page += block
                    pageHeight += block.pixelHeight
                    i += 1
                } else if (block.pixelHeight > availHeight + EPS) {
                    // 超长段：本页装得下几行就先装几行，余数留在下一页，段允许跨页。
                    val lineHeight = block.pixelHeight / block.lineCount
                    val fitLines = ((availHeight - pageHeight) / lineHeight).toInt()
                    if (fitLines <= 0) break
                    val fit = block.copy(lineCount = fitLines, pixelHeight = fitLines * lineHeight)
                    val rest = block.copy(
                        lineCount = block.lineCount - fitLines,
                        pixelHeight = block.pixelHeight - fit.pixelHeight,
                    )
                    page += fit
                    pageHeight += fit.pixelHeight
                    work[i] = rest
                    i += 1
                    break
                } else {
                    break
                }
            }

            // 孤行控制：页尾单行块若不是全书最后一块，尝试下移到下一页作首块。
            if (page.isNotEmpty() && i < work.size) {
                val last = page.last()
                if (last.lineCount == 1) {
                    val nextHeight = peekNextHeight(work, i, availHeight)
                    if (nextHeight + last.pixelHeight <= availHeight + EPS) {
                        page.removeAt(page.size - 1)
                        pending = last
                    } else {
                        orphanNotes += "页尾单行块 #${last.blockIndex} 无法下移：下一页已占 $nextHeight，" +
                            "加该行超可用高 $availHeight，孤行保留在原页"
                    }
                }
            }
            if (page.isNotEmpty()) pages += page
        }

        val pageSpans = pages.map { page ->
            PageSpan(
                firstBlock = page.first().blockIndex,
                lastBlock = page.last().blockIndex,
                lineCount = page.sumOf { it.lineCount },
                pixelHeight = page.sumOf { it.pixelHeight },
            )
        }
        val totalLines = pageSpans.sumOf { it.lineCount }
        if (orphanNotes.isNotEmpty()) {
            return FlowResult.OrphanDegraded(
                reason = orphanNotes.joinToString("；"),
                pages = pageSpans,
                totalPages = pageSpans.size,
                totalBlocks = spans.size,
                totalLines = totalLines,
                atMs = atMs,
            )
        }
        return FlowResult.Flowed(
            pages = pageSpans,
            totalPages = pageSpans.size,
            totalBlocks = spans.size,
            totalLines = totalLines,
            atMs = atMs,
        )
    }

    /**
     * 输入校验闸：空清单落无块态；高度非正、行数非正、占高为负、可用高放不下最小行，
     * 均落高过小态并带口径；全过返回 `null`。
     */
    private fun validate(spans: List<BlockSpan>, availHeight: Double): FlowResult? {
        if (spans.isEmpty()) {
            return FlowResult.NoBlocks("待分页块清单为空，没有可切页内容")
        }
        if (availHeight <= 0.0) {
            return FlowResult.HeightTooSmall("可用高必须为正，当前 $availHeight")
        }
        spans.forEachIndexed { index, block ->
            if (block.lineCount <= 0) {
                return FlowResult.HeightTooSmall("第 $index 个块行数非正（${block.lineCount}），测量值非法")
            }
            if (block.pixelHeight < -EPS) {
                return FlowResult.HeightTooSmall("第 $index 个块占高为负（${block.pixelHeight}），测量值非法")
            }
        }
        val minLineHeight = spans.minOf { it.pixelHeight / it.lineCount }
        if (availHeight < minLineHeight - EPS) {
            return FlowResult.HeightTooSmall(
                "可用高 $availHeight 放不下最小一行（行高 $minLineHeight）",
            )
        }
        return null
    }

    /**
     * 预看下一页贪心装箱后的占高：从 [start] 起连续装入放得下的整段，超长段只计本页装下的
     * 行数；返回该页合计占高，用于判断页尾单行能否被下一页吸收。
     */
    private fun peekNextHeight(work: List<BlockSpan>, start: Int, availHeight: Double): Double {
        var height = 0.0
        var cursor = start
        while (cursor < work.size) {
            val block = work[cursor]
            if (height + block.pixelHeight <= availHeight + EPS) {
                height += block.pixelHeight
                cursor += 1
            } else if (block.pixelHeight > availHeight + EPS) {
                val lineHeight = block.pixelHeight / block.lineCount
                val fitLines = ((availHeight - height) / lineHeight).toInt()
                if (fitLines <= 0) break
                height += fitLines * lineHeight
                cursor += 1
                break
            } else {
                break
            }
        }
        return height
    }
}
