package io.legado.app.ui.book.read.ink

/**
 * 跨页选区字位归并（纯 JVM 原型，无 Android / Compose 依赖）。
 *
 * 取证结论（见同目录《取证.md》三问）：
 *  - 引擎公开面只给当前页 `currentPage`（`VerticalLayoutEngine.kt:46-47`），
 *    但公开模型 `VerticalPage.columns[].cells: List<PagingCell>` 自带 `offset` + 方框
 *    （`vertical/VerticalModels.kt:16-46`）；宿主侧可注入「页 → 字位槽列表」提供者，
 *    不改 `VerticalLayoutEngine` 任何方法即可拼出跨页选区。
 *  - 本件只做端点解析、顺序归一与区间归并；不持有引擎、不触发翻页、不落库、不绘制。
 *
 * 区间口径（与 N05 不含端口径一致，对齐 `InkSelectionSource.toExclusive`）：
 *  - [PagingSpan.startOffset] 含；[PagingSpan.endExclusive] 不含（= 末字 offset + 1）；
 *  - 同页退化为普通区间；跨页把两端之间各页字位归并进同一个 [PagingSpan.cellsByPage]。
 */

/** 单字布局结果（最小镜像，对应引擎 `vertical/VerticalModels.kt:16` 的公开 `PagingCell`）。 */
data class PagingCell(
    /** 字形字符。 */
    val char: Char,
    /** 章节字符流下标（标题字在最前，逐字去空白；与引擎口径一致）。 */
    val offset: Int,
    /** 方框左缘 x（px）。 */
    val x: Float,
    /** 方框上缘 y（px）。 */
    val y: Float,
    /** 方框宽（px）。 */
    val width: Float,
    /** 方框高（px）。 */
    val height: Float,
)

/**
 * 页 → 字位槽列表 提供者。宿主接线时由闭包回引擎取指定页：
 * 现有公开缝 `engine.jumpTo(index)`（`VerticalLayoutEngine.kt:144-147`）取目标页
 * `VerticalPage?`，再 `columns.flatMap { it.cells }`；读完须还原当前页索引。
 */
fun interface PageCellsProvider {
    /** 取第 [pageIndex] 页的字位槽；页不存在 / 无字形时返回空列表。 */
    fun cellsAt(pageIndex: Int): List<PagingCell>
}

/**
 * 跨页选区归并结果：两端字位归一为一个不含端区间。
 *
 * @property startPage 起点所在页（归一后较小页序）。
 * @property startOffset 起点流下标（含）。
 * @property endPage 终点所在页（归一后较大页序）。
 * @property endExclusive 终点流下标（不含，= 末字 offset + 1）。
 * @property cellsByPage 选区覆盖页的字位槽（页序升序；空页不入表）。
 */
data class PagingSpan(
    val startPage: Int,
    val startOffset: Int,
    val endPage: Int,
    val endExclusive: Int,
    val cellsByPage: Map<Int, List<PagingCell>>,
) {
    /** 是否单页选区（同页退化）。 */
    val isSinglePage: Boolean get() = startPage == endPage

    /** 选区字数（不含端口径下的长度）。 */
    val length: Int get() = endExclusive - startOffset
}

/**
 * 把跨页两端字位归并成一个不含端区间。
 *
 * 归一规则：
 *  1. 端点先按「页序 + 流下标」解析到具体字位；落在空白 / 越界靶位时就近吸附到最近字位；
 *  2. 反手拖 / 页序颠倒（锚点晚于焦点）时两端交换，保证起点 ≤ 终点；
 *  3. 同页退化为普通区间；跨页收齐两端之间各页字位。
 *
 * @param provider 页 → 字位槽列表提供者。
 * @param anchorPage 锚点（原触摸）所在页。
 * @param anchorOffset 锚点流下标。
 * @param focusPage 焦点（拖动手柄端）所在页。
 * @param focusOffset 焦点流下标。
 * @return 归并后的区间；任一端点页无字位（空提供者 / 页不存在）返回 null。
 */
fun spanAcrossPages(
    provider: PageCellsProvider,
    anchorPage: Int,
    anchorOffset: Int,
    focusPage: Int,
    focusOffset: Int,
): PagingSpan? {
    val anchorCell = resolveNearest(provider.cellsAt(anchorPage), anchorOffset) ?: return null
    val focusCell = resolveNearest(provider.cellsAt(focusPage), focusOffset) ?: return null

    // Pair<Int, Int> 不实现 Comparable，不能直接 <=；按「页序优先、同页再比流下标」
    // 做显式字典序比较，与原 Pair 的字典序语义一致。
    val anchorFirst = anchorPage < focusPage ||
        (anchorPage == focusPage && anchorCell.offset <= focusCell.offset)

    val startPage = if (anchorFirst) anchorPage else focusPage
    val endPage = if (anchorFirst) focusPage else anchorPage
    val startCell = if (anchorFirst) anchorCell else focusCell
    val endCell = if (anchorFirst) focusCell else anchorCell

    val coveredPages = if (startPage == endPage) {
        listOf(startPage)
    } else {
        (startPage..endPage).toList()
    }
    val cellsByPage = coveredPages
        .associateWith { provider.cellsAt(it) }
        .filterValues { it.isNotEmpty() }

    return PagingSpan(
        startPage = startPage,
        startOffset = startCell.offset,
        endPage = endPage,
        endExclusive = endCell.offset + 1,
        cellsByPage = cellsByPage,
    )
}

/**
 * 在一页字位槽里解析目标下标：精确命中直接返回；否则按距离吸附到前驱 / 后继最近字位；
 * 页内无字位返回 null。
 */
private fun resolveNearest(cells: List<PagingCell>, offset: Int): PagingCell? {
    if (cells.isEmpty()) return null
    cells.firstOrNull { it.offset == offset }?.let { return it }

    val predecessor = cells.lastOrNull { it.offset < offset }
    val successor = cells.firstOrNull { it.offset > offset }
    return when {
        predecessor != null && successor != null ->
            if (offset - predecessor.offset <= successor.offset - offset) predecessor else successor
        predecessor != null -> predecessor
        else -> successor
    }
}
