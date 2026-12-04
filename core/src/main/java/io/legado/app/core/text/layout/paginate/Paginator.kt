package io.legado.app.core.text.layout.paginate

/**
 * 分页器：把 [PagedInput] 的行列按可用高度切成 [PageBox] 页列；纯算法，尺寸全由输入注入。
 *
 * 〔分页口径〕
 * 1. 逐行累加：页内首行前不加行距，相邻行间加 [PagedInput.lineGap]；
 *    余量容不下下一行（含其行距）即下推到下一页，不留半行缝。
 * 2. [PagedLine.keepWithNext] 绑定：锚行与其紧跟的下一行必须同页；
 *    锚行放得下、跟随行放不下时，锚行一并下推，不在页界拆开绑定对。
 * 3. 超页高行：单行高 > 可用高，独占一页并标 [PageBox.oversize]；
 *    该页不并其他行，溢出部分交渲染层裁剪/滚动处理，分页器不缩行高。
 * 4. 空输入直出零页；章节归属取每页首行章节。
 */
class Paginator {

    /** 执行分页；同一输入重复调用结果一致（无随机、无状态残留）。 */
    fun paginate(input: PagedInput): PaginationResult {
        val lines = input.lines
        val usable = input.usableHeight
        val gap = input.lineGap
        val pages = mutableListOf<PageBox>()
        var i = 0
        val n = lines.size

        while (i < n) {
            val current = lines[i]

            // 超页高行独占一页：不与任何行共页，标记 oversize。
            if (current.height > usable) {
                pages += PageBox(
                    pageIndex = pages.size,
                    lines = listOf(current),
                    firstLineOrdinal = i,
                    lastLineOrdinal = i,
                    yStart = 0,
                    yEnd = current.height,
                    chapterIndex = current.chapterIndex,
                    oversize = true,
                )
                i += 1
                continue
            }

            val pageLines = mutableListOf<PagedLine>()
            var used = 0
            val startOrdinal = i

            while (i < n) {
                val line = lines[i]
                // 下一行超页高：先收口当前页，超页高行下一轮独占一页。
                if (line.height > usable) break

                val lineCost = line.height + if (pageLines.isEmpty()) 0 else gap
                if (used + lineCost > usable) break

                // keepWithNext：跟随行也必须落在本页；放不下则锚行整对下推。
                val follower = if (line.keepWithNext && i + 1 < n) lines[i + 1] else null
                if (follower != null) {
                    val followerCost = gap + follower.height
                    val pairFits = used + lineCost + followerCost <= usable
                    // 新页上仍放不下绑定对：绑定让位于分页，锚行单独成页，避免原地死循环；
                    // 跟随行的绑定失败只此一处降级，不回退改输入、不缩行高。
                    if (!pairFits && pageLines.isNotEmpty()) break
                }

                pageLines += line
                used += lineCost
                i += 1
            }

            // 非超页高行单独必放得下（height <= usable），故 pageLines 不会为空；
            // 空列在 while 外已短路，此处不造占位页。
            pages += PageBox(
                pageIndex = pages.size,
                lines = pageLines.toList(),
                firstLineOrdinal = startOrdinal,
                lastLineOrdinal = i - 1,
                yStart = 0,
                yEnd = used,
                chapterIndex = pageLines.first().chapterIndex,
                oversize = false,
            )
        }

        return PaginationResult(input = input, pages = pages.toList())
    }
}

/**
 * 分页结果：输入回指 + 页列；统计与行页映射由 [PaginationStats]/[FlowMapping] 从本结果派生。
 */
data class PaginationResult(
    val input: PagedInput,
    val pages: List<PageBox>,
) {
    /** 输入总行数。 */
    val lineCount: Int get() = input.lines.size

    /** 总页数；空输入为 0。 */
    val pageCount: Int get() = pages.size

    /** 派生行页映射（序号 ↔ 页首行、阅读进度）。 */
    fun mapping(): FlowMapping = FlowMapping.of(this)

    /** 派生分页统计（页数/超页高页/平均行/最满页余量）。 */
    fun stats(): PaginationStats = PaginationStats.of(this)
}
