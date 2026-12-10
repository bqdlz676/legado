package io.legado.app.ui.font

import kotlin.math.ceil
import kotlin.math.floor

/**
 * 字体预览网格排布阈值集中表（WB29）。
 *
 * 规格有出处的常量逐条锚到 `规格文件:行号`；规格未给的标「兜底」并写明取值理由。
 * 本表只收数值与取样表，不含排布规则；规则收口在 [FontPreviewGridLayout]。
 */
object FontPreviewGridSpec {

    /** 列数下限（兜底：规格未给字体预览网格列数区间；单列是极窄宽度下的降级出口）。 */
    const val MIN_COLUMNS: Int = 1

    /**
     * 列数上限（兜底：规格未给上限）。取值 6：预览格需同时容纳样例字与名称标签，
     * 超过 6 列后单格宽度不足以横排一行样例字，可读性先于密度。
     */
    const val MAX_COLUMNS: Int = 6

    /**
     * 最小格宽 dp（兜底：规格未给预览格宽）。取值 120dp：与典籍卡「宽=屏宽×0.28」
     * 在 360dp 基准屏约 100dp 同档，另留名称标签余量；窄于此值的宽度降级单列。
     */
    const val MIN_CELL_WIDTH_DP: Int = 120

    /**
     * 格间距 dp，锚 `docs/落文-规格切片/切片-25-卡片设计规格.md:27`：
     * 「栅格 3 列间距 8dp」。
     */
    const val CELL_GAP_DP: Int = 8

    /**
     * 预览条目上限（兜底：规格未给预览卡数量上限）。超过此值截断并标 [FontPreviewGridState.capped]。
     * 注意：这是预览列表的展示条数上限，与 WB13「字体子集 ≤200KB」体积预算无关，两件口径不互通。
     */
    const val PREVIEW_CAP: Int = 200

    /**
     * 每页行数（兜底：规格未给预览分页行数）。取值 4：与卡片栅格观感一致，
     * 一屏可览两行字号档对照；行数由调用方在事件入参中覆盖，本常量仅作默认口径。
     */
    const val DEFAULT_ROWS_PER_PAGE: Int = 4

    /**
     * 字号档 sp（按条目序号循环取样）。
     * 14sp 锚 `docs/落文-规格切片/切片-25-卡片设计规格.md:56`（标题竖排 14sp 墨色）；
     * 12sp 锚 `docs/落文-规格切片/切片-25-卡片设计规格.md:56`（当前值 12sp 石青）；
     * 10sp 锚 `docs/落文-规格切片/切片-14-字体系统.md:7`（注音小字 10sp）。
     */
    val SIZE_TIERS_SP: List<Int> = listOf(14, 12, 10)

    /**
     * 预览文案（兜底：规格未给字体预览样例句）。四条常用汉字短句覆盖横竖笔画与结构，
     * 按条目序号循环取样；文案不含生僻字，避免缺字回退干扰预览判断。
     */
    val PREVIEW_TEXTS: List<String> = listOf(
        "永字八法",
        "山水清音",
        "笔墨丹青",
        "明月清风",
    )
}

/**
 * 字体预览网格排布器（WB29）：纯函数状态机，不读文件系统、不碰 Android、不读全局状态。
 *
 * 排布口径：
 *  - 列数：按可用宽度与最小格宽推算，钳制在 [FontPreviewGridSpec.MIN_COLUMNS] ..
 *    [FontPreviewGridSpec.MAX_COLUMNS]；宽度连一格都放不下时降级单列；
 *  - 页数：按列数 × 每页行数的页容量向上取整；
 *  - 切页：越界页号钳回 [0, pages - 1]，重复切同一页幂等；
 *  - 取样：字号档与预览文案按条目序号循环取样，同序号结果稳定；
 *  - 边界：空字体集落 [FontPreviewGridState.Empty]；超量截断落
 *    [FontPreviewGridState.Truncated]；几何非法落 [FontPreviewGridState.Rejected]。
 */
object FontPreviewGridLayout {

    /**
     * 状态迁移主入口：按事件在既有状态上推进，返回新的不可变状态。
     *
     * @param state 当前状态；首次排布传 [FontPreviewGridState.Empty]。
     * @param event 排布 / 翻页 / 重排事件，见 [FontPreviewGridEvent]。
     * @return 迁移后的显式分型状态；非法输入不抛异常、不返回 null。
     */
    fun reduce(
        state: FontPreviewGridState,
        event: FontPreviewGridEvent,
    ): FontPreviewGridState = when (event) {
        is FontPreviewGridEvent.LayoutRequested -> arrange(
            fonts = event.fonts,
            availableWidth = event.availableWidth,
            rowsPerPage = event.rowsPerPage,
        )
        is FontPreviewGridEvent.PageRequested -> selectPage(state, event.page)
        is FontPreviewGridEvent.RelayoutRequested -> relayout(
            state = state,
            availableWidth = event.availableWidth,
            rowsPerPage = event.rowsPerPage,
        )
    }

    /**
     * 按字体集与几何尺寸完成排布；空集、超量、非法几何各落显式分支。
     *
     * @param fonts 待排布字体条目。
     * @param availableWidth 可用宽度（dp）。
     * @param rowsPerPage 每页行数。
     * @return 排布后的状态；[FontPreviewGridState.Arranged] / [Truncated] / [Empty] / [Rejected]。
     */
    fun arrange(
        fonts: List<FontPreviewInput>,
        availableWidth: Int,
        rowsPerPage: Int,
    ): FontPreviewGridState {
        validateGeometry(availableWidth, rowsPerPage)?.let { return it }

        if (fonts.isEmpty()) return FontPreviewGridState.Empty

        val originalCount = fonts.size
        val capped = originalCount > FontPreviewGridSpec.PREVIEW_CAP
        val kept = if (capped) fonts.take(FontPreviewGridSpec.PREVIEW_CAP) else fonts
        val columns = columnsForWidth(availableWidth)
        val cells = kept.mapIndexed { index, input -> toCell(index, input) }
        val pages = pagesFor(cells.size, columns, rowsPerPage)

        return if (capped) {
            FontPreviewGridState.Truncated(
                originalCount = originalCount,
                keptCount = cells.size,
                cap = FontPreviewGridSpec.PREVIEW_CAP,
                columns = columns,
                rowsPerPage = rowsPerPage,
                pages = pages,
                capped = true,
                cells = cells,
            )
        } else {
            FontPreviewGridState.Arranged(
                columns = columns,
                rowsPerPage = rowsPerPage,
                pages = pages,
                totalCount = cells.size,
                capped = false,
                cells = cells,
            )
        }
    }

    /**
     * 推算列数：宽度连最小格宽都放不下时降级单列；否则按
     * `n × 格宽 + (n − 1) × 间距 ≤ 宽度` 反推，再钳制到列数区间。
     *
     * @param availableWidth 可用宽度（dp）；调用方已校验非负。
     * @return 列数，闭区间 [MIN_COLUMNS, MAX_COLUMNS]。
     */
    fun columnsForWidth(availableWidth: Int): Int {
        if (availableWidth < FontPreviewGridSpec.MIN_CELL_WIDTH_DP) {
            return FontPreviewGridSpec.MIN_COLUMNS
        }
        val gap = FontPreviewGridSpec.CELL_GAP_DP
        val minCell = FontPreviewGridSpec.MIN_CELL_WIDTH_DP
        val raw = floor((availableWidth + gap).toDouble() / (minCell + gap)).toInt()
        return raw.coerceIn(FontPreviewGridSpec.MIN_COLUMNS, FontPreviewGridSpec.MAX_COLUMNS)
    }

    /**
     * 按页容量向上取整算页数；条目为 0 时页数为 0。
     *
     * @param count 网格条目数。
     * @param columns 列数。
     * @param rowsPerPage 每页行数。
     * @return 总页数；count > 0 时至少 1 页。
     */
    fun pagesFor(count: Int, columns: Int, rowsPerPage: Int): Int {
        if (count <= 0) return 0
        val capacity = columns * rowsPerPage
        return ceil(count.toDouble() / capacity).toInt()
    }

    /** 翻页：在既有排布上钳回有效页号并重切本页；空态 / 拒绝态原样返回。 */
    private fun selectPage(
        state: FontPreviewGridState,
        requestedPage: Int,
    ): FontPreviewGridState = when (state) {
        is FontPreviewGridState.Arranged -> pageOn(
            columns = state.columns,
            rowsPerPage = state.rowsPerPage,
            pages = state.pages,
            capped = state.capped,
            cells = state.cells,
            requestedPage = requestedPage,
        )
        is FontPreviewGridState.Paged -> pageOn(
            columns = state.columns,
            rowsPerPage = state.rowsPerPage,
            pages = state.pages,
            capped = state.capped,
            cells = state.cells,
            requestedPage = requestedPage,
        )
        is FontPreviewGridState.Truncated -> pageOn(
            columns = state.columns,
            rowsPerPage = state.rowsPerPage,
            pages = state.pages,
            capped = true,
            cells = state.cells,
            requestedPage = requestedPage,
        )
        FontPreviewGridState.Empty, is FontPreviewGridState.Rejected -> state
    }

    /** 重排：保留既有预览格与当前页，按新几何重算列数 / 页数，页号钳回新有效范围。 */
    private fun relayout(
        state: FontPreviewGridState,
        availableWidth: Int,
        rowsPerPage: Int,
    ): FontPreviewGridState {
        validateGeometry(availableWidth, rowsPerPage)?.let { return it }

        val columns = columnsForWidth(availableWidth)
        return when (state) {
            is FontPreviewGridState.Arranged -> {
                val pages = pagesFor(state.cells.size, columns, rowsPerPage)
                state.copy(columns = columns, rowsPerPage = rowsPerPage, pages = pages)
            }
            is FontPreviewGridState.Paged -> {
                val pages = pagesFor(state.cells.size, columns, rowsPerPage)
                val page = state.currentPage.coerceIn(0, pages - 1)
                pageOn(columns, rowsPerPage, pages, state.capped, state.cells, page)
            }
            is FontPreviewGridState.Truncated -> {
                val pages = pagesFor(state.cells.size, columns, rowsPerPage)
                state.copy(columns = columns, rowsPerPage = rowsPerPage, pages = pages)
            }
            FontPreviewGridState.Empty, is FontPreviewGridState.Rejected -> state
        }
    }

    /** 在给定排布口径上切页：页号钳回 [0, pages - 1]，本页格按网格顺序切片。 */
    private fun pageOn(
        columns: Int,
        rowsPerPage: Int,
        pages: Int,
        capped: Boolean,
        cells: List<FontPreviewCell>,
        requestedPage: Int,
    ): FontPreviewGridState.Paged {
        val currentPage = requestedPage.coerceIn(0, pages - 1)
        val capacity = columns * rowsPerPage
        val from = currentPage * capacity
        val to = minOf(from + capacity, cells.size)
        val pageCells = if (from >= cells.size) emptyList() else cells.subList(from, to)
        return FontPreviewGridState.Paged(
            columns = columns,
            rowsPerPage = rowsPerPage,
            pages = pages,
            currentPage = currentPage,
            capped = capped,
            cells = cells,
            pageCells = pageCells,
        )
    }

    /** 几何校验：宽度负值、行数非正各落显式拒绝分支；合法返回 null。 */
    private fun validateGeometry(
        availableWidth: Int,
        rowsPerPage: Int,
    ): FontPreviewGridState.Rejected? = when {
        availableWidth < 0 -> FontPreviewGridState.Rejected(
            reason = GridRejectReason.NEGATIVE_AVAILABLE_WIDTH,
            detail = "可用宽度 $availableWidth 为负：宽度测量值不可为负，交调用方修正。",
            availableWidth = availableWidth,
            rowsPerPage = rowsPerPage,
        )
        rowsPerPage <= 0 -> FontPreviewGridState.Rejected(
            reason = GridRejectReason.NON_POSITIVE_ROWS_PER_PAGE,
            detail = "每页行数 $rowsPerPage ≤ 0：分页容量无法成立，交调用方修正。",
            availableWidth = availableWidth,
            rowsPerPage = rowsPerPage,
        )
        else -> null
    }

    /** 按序号循环取样字号档与预览文案；同序号重复排布结果稳定。 */
    private fun toCell(index: Int, input: FontPreviewInput): FontPreviewCell {
        val tierIndex = index % FontPreviewGridSpec.SIZE_TIERS_SP.size
        val textIndex = index % FontPreviewGridSpec.PREVIEW_TEXTS.size
        return FontPreviewCell(
            id = input.id,
            name = input.name,
            sizeTierIndex = tierIndex,
            sizeSp = FontPreviewGridSpec.SIZE_TIERS_SP[tierIndex],
            previewText = FontPreviewGridSpec.PREVIEW_TEXTS[textIndex],
        )
    }
}
