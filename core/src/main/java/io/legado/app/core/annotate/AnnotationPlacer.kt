package io.legado.app.core.annotate

import io.legado.app.core.annotate.AnnotationAnchor.TextRange
import io.legado.app.core.annotate.AnnotationPlacementState.ChapterScope
import io.legado.app.core.annotate.AnnotationPlacementState.PageScope
import io.legado.app.core.annotate.AnnotationPlacementState.Placement
import io.legado.app.core.annotate.AnnotationPlacementState.PlacementOutcome
import io.legado.app.core.annotate.AnnotationPlacementState.PlacementPoint
import io.legado.app.core.annotate.AnnotationPlacementState.PageWindow

/**
 * 批注落点归属判定纯函数内核：把章 / 页 / 偏移三元锚点钉住，并出同页 / 跨页、同章 / 跨章
 * 封闭结论（纯 JVM，零平台依赖；不读时钟、不抛业务运行时异常、不就地改动入参）。
 *
 * 〔闭环位置〕锚点建立段：[AnnotationAnchor] 管片段身份怎么找回来，本件管批注落库前的
 * 章 / 页归属怎么记账；存储归并归 [AnnotationMerger]，漂移重定位归 `AnchorRelocator` /
 * [AnnotationAnchor]，失效兜底归 [AnnotationValidity]（Orphaned / Ambiguous / Rejected
 * 出口）。本件不匹配正文、不折并区间、不判修订有效性。
 *
 * 〔判定口径〕
 * 1. 区间闸：章节序号为负、区间倒置 / 越界（[TextRange.isValid] 不成立）落
 *    [PlacementOutcome.InsufficientData]。
 * 2. 分页拓扑闸：分页表为空、窗口页序号为负、窗口倒挂（止端 ≤ 起端）、窗口互相重叠，落
 *    [PlacementOutcome.InsufficientData]；页号由上层分页完成后注入，本件不反推排版切点。
 * 3. 落页：起点偏移与止端覆盖的末字符偏移分别落到所属分页窗口；任一落不进窗口即数据不足，
 *    不猜相邻页兜底。
 * 4. 归属：起终点同页记 [PageScope.SamePage]，异页记 [PageScope.CrossPage]；章域由
 *    [classifyChapter] 出同章 / 跨章结论。
 *
 * 〔规格锚点〕
 * - `docs/落文-规格切片/切片-12-画板InkSlate.md:11`：Annotation 模式随正文带章节归属，
 *   导出附注「《左传·隐公元年》第 3 页批注」——页位标签口径出自本条。
 * - `docs/落文-规格切片/落文-原文-04-八项新功能.md:212`：分页完成后把字符偏移映射到
 *   页号 + 行号——偏移落页口径出自本条。
 * - `docs/落文-规格切片/切片-09-阅读页竖排.md:7`：竖排分页拓扑（列宽 / 列距 / 翻页），
 *   页归属随分页窗口，本件不持有排版度量。
 */
object AnnotationPlacer {

    /**
     * 单章批注落点归属入口：区间闸 → 分页拓扑闸 → 落页 → 页域 / 章域结论。
     *
     * @param chapterIndex 批注所属章节序号（0 起始，须非负）
     * @param range 批注字符区间 `[start, end)`，半开口径与 [AnnotationAnchor] 同系
     * @param pages 本章分页窗口清单；由阅读页排版分页完成后注入，本件不补缺失页
     * @return [PlacementOutcome.Placed] 含两端锚点与归属；非法输入落 [PlacementOutcome.InsufficientData]
     */
    fun place(
        chapterIndex: Int,
        range: TextRange,
        pages: List<PageWindow>,
    ): PlacementOutcome {
        if (chapterIndex < 0) {
            return PlacementOutcome.InsufficientData(
                "章节序号 $chapterIndex 为负，批注章域归属不可判定",
            )
        }
        if (!range.isValid) {
            return PlacementOutcome.InsufficientData(
                "批注区间 [${range.start}, ${range.end}) 倒置或越界，无法落页归属",
            )
        }
        validateWindows(pages)?.let { return it }

        val startPage = pageOf(pages, range.start)
            ?: return PlacementOutcome.InsufficientData(
                "起点偏移 ${range.start} 落不进任何分页窗口，页号归属缺失",
            )
        val lastOffset = if (range.end > range.start) range.end - 1 else range.start
        val endPage = pageOf(pages, lastOffset)
            ?: return PlacementOutcome.InsufficientData(
                "终点偏移 $lastOffset 落不进任何分页窗口，页号归属缺失",
            )

        val pageScope = if (startPage == endPage) {
            PageScope.SamePage(chapterIndex = chapterIndex, pageIndex = startPage)
        } else {
            PageScope.CrossPage(
                chapterIndex = chapterIndex,
                startPage = startPage,
                endPage = endPage,
            )
        }
        val chapterScope = ChapterScope.SameChapter(chapterIndex)
        val placement = Placement(
            start = PlacementPoint(chapterIndex = chapterIndex, pageIndex = startPage, offset = range.start),
            end = PlacementPoint(chapterIndex = chapterIndex, pageIndex = endPage, offset = lastOffset),
            chapterScope = chapterScope,
            pageScope = pageScope,
            pageLabel = renderLabel(pageScope),
        )
        return PlacementOutcome.Placed(placement)
    }

    /**
     * 章域归属分类：起点章与终点章序号相同为同章，不同为跨章；跨章两端按章序升序记录。
     *
     * 入参章节序号须非负（非负闸由 [place] 入口统一校验）；本函数为纯比较，不读时钟、
     * 不改写入参。跨章批注的身份复核（锚文本仅见于别章）归 [AnnotationValidity] 的
     * `Moved` 出口，本件只打章域标签。
     *
     * @param startChapter 选区起点章节序号（0 起始）
     * @param endChapter 选区终点章节序号（0 起始）
     */
    fun classifyChapter(startChapter: Int, endChapter: Int): ChapterScope {
        if (startChapter == endChapter) {
            return ChapterScope.SameChapter(startChapter)
        }
        val from = minOf(startChapter, endChapter)
        val to = maxOf(startChapter, endChapter)
        return ChapterScope.CrossChapter(fromChapter = from, toChapter = to)
    }

    /** 分页拓扑闸：空表、负页序、窗口倒挂、窗口重叠分别显式留痕；通过返回 null。 */
    private fun validateWindows(pages: List<PageWindow>): PlacementOutcome.InsufficientData? {
        if (pages.isEmpty()) {
            return PlacementOutcome.InsufficientData("本章分页表为空，字符偏移无页号可映射")
        }
        pages.firstOrNull { it.pageIndex < 0 }?.let {
            return PlacementOutcome.InsufficientData(
                "分页窗口页序号为负：页 ${it.pageIndex}，区间 [${it.startOffset}, ${it.endExclusive})",
            )
        }
        pages.firstOrNull { it.startOffset < 0 || it.endExclusive <= it.startOffset }?.let {
            return PlacementOutcome.InsufficientData(
                "分页窗口倒挂：页 ${it.pageIndex} 区间 [${it.startOffset}, ${it.endExclusive})，" +
                    "止端须大于起端",
            )
        }
        val ordered = pages.sortedBy { it.startOffset }
        for (index in 1 until ordered.size) {
            val prev = ordered[index - 1]
            val curr = ordered[index]
            if (curr.startOffset < prev.endExclusive) {
                return PlacementOutcome.InsufficientData(
                    "分页窗口重叠：页 ${prev.pageIndex} 止于 ${prev.endExclusive}，" +
                        "页 ${curr.pageIndex} 起于 ${curr.startOffset}",
                )
            }
        }
        return null
    }

    /** 偏移落页：返回包含该偏移的窗口页序号；无窗口覆盖返回 null（由入口落数据不足分支）。 */
    private fun pageOf(pages: List<PageWindow>, offset: Int): Int? {
        return pages.firstOrNull { offset >= it.startOffset && offset < it.endExclusive }?.pageIndex
    }

    /** 页位附注人话：单页「第 N 页批注」；跨页「第 A–B 页批注」；页码由 0 起始翻为 1 起始。 */
    private fun renderLabel(pageScope: PageScope): String = when (pageScope) {
        is PageScope.SamePage -> "第 ${pageScope.pageIndex + 1} 页批注"
        is PageScope.CrossPage -> "第 ${pageScope.startPage + 1}–${pageScope.endPage + 1} 页批注"
    }
}
