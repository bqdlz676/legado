package io.legado.app.core.reading.mark

/**
 * 高亮区间查询：按章过滤，再按字符区间相交筛选，结果按起点升序。
 *
 * 相交口径与 [Highlight.overlaps] 一致：半开区间有公共字符即命中；相邻（终点接起点）
 * 不算重叠。排序先按 [Highlight.startOffset]，起点相同再按 id 兜底，保证同输入
 * 输出顺序稳定，便于上层做差分与渲染对齐。
 *
 * @param highlights 待查高亮列表
 * @param chapterIndex 目标章号
 * @param range 目标字符区间（半开）
 * @return 命中高亮，按起点升序；无命中返空列表
 */
fun highlightsIn(
    highlights: List<Highlight>,
    chapterIndex: Int,
    range: IntRange,
): List<Highlight> = highlights
    .filter {
        it.chapterIndex == chapterIndex &&
            it.startOffset < range.last &&
            range.first < it.endOffset
    }
    .sortedWith(compareBy({ it.startOffset }, { it.id }))
