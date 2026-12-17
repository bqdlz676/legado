package io.legado.app.ui.book.read.ink.scroll

import io.legado.app.core.compute.MountForm
import io.legado.app.core.compute.MountRod
import io.legado.app.core.compute.RectCells
import io.legado.app.core.compute.RodKind
import io.legado.app.core.compute.ScrollMountLayout
import io.legado.app.core.compute.ScrollMountLayoutResult
import io.legado.app.core.compute.ScrollMountSpec
import kotlin.math.ceil
import kotlin.math.floor

/**
 * 卷轴版式几何桥（纯 JVM，可离线单测）。
 *
 * 职责：阅读页视口格数 + 章节正文字数 → core [ScrollMountLayout] 装裱决策，再折算成卷内
 * 列位 / 每列行数 / 卷长。版心、天头地脚、隔水、包首拖尾、天杆地杆杆位全部走内核几何，
 * 渲染层不在 UI 侧另算一套版心或杆位。
 *
 * 〔单位口径〕栅格格（一字身 = 1 格），与内核一致；px / dp / sp 换算归渲染层，本件只出格数。
 *
 * 〔边界口径〕内核落 Unsupported / InsufficientData 时，本桥给一份显式兜底版式（整幅内缩版心、
 * 两边杆贴边），保证渲染层有空位可画、不崩不出空白态；兜底原因串带回 [RollLayout.reason]。
 */
object ScrollRollGeometry {

    // ── 常量区：装裱比例 / 占位 / 列距集中一处，渲染层不散落魔法数 ──

    /** 天头占轴面高比例（卷首留白，折算自切片-09 天头地脚口径）。 */
    const val TOP_MARGIN_RATIO: Float = 0.12f

    /** 地脚占轴面高比例。 */
    const val BOTTOM_MARGIN_RATIO: Float = 0.10f

    /** 左右隔水宽（格，每侧）。 */
    const val BORDER_CELLS: Float = 1.0f

    /** 包首（卷首）占位长（格，横卷居右）。 */
    const val HEAD_WRAPPER_CELLS: Float = 2.0f

    /** 拖尾占位长（格，横卷居左）。 */
    const val TAIL_CELLS: Float = 2.0f

    /** 列宽（格）：一列一字身格。 */
    const val COLUMN_WIDTH_CELLS: Float = 1.0f

    /** 列间距（格）。 */
    const val COLUMN_GAP_CELLS: Float = 0.8f

    /** 行高（格）：沿用切片-09 行距系数 1.8（字号 × 1.8）。 */
    const val LINE_HEIGHT_CELLS: Float = 1.8f

    /**
     * 卷轴版式决策结果（不可变纯数据）。
     *
     * @param ok 内核是否正常装裱；false 表示走了兜底版式，[reason] 带内核原因。
     * @param reason 夹取 / 兜底原因短句；正常装裱为 null。
     * @param body 正文版心矩形（格，轴面坐标）。
     * @param rods 天杆 / 地杆两根（横卷：右天杆、左地杆）。
     * @param wrapper 包首占位矩形（格）。
     * @param tail 拖尾占位矩形（格）。
     * @param columns 卷内列数（0 = 章节无正文）。
     * @param linesPerColumn 每列可容行数（格内行高口径）。
     * @param contentLengthCells 正文内容长（格，不含包首 / 拖尾）。
     * @param lineHeightCells 行高（格），渲染层折算 px 行高用。
     */
    data class RollLayout(
        val ok: Boolean,
        val reason: String?,
        val body: RectCells,
        val rods: List<MountRod>,
        val wrapper: RectCells,
        val tail: RectCells,
        val columns: Int,
        val linesPerColumn: Int,
        val contentLengthCells: Float,
        val lineHeightCells: Float,
    )

    /**
     * 对一幅横向长卷出版心 / 杆位 / 列位决策。
     *
     * @param axisWidthCells 轴面宽（格），须 > 0。
     * @param axisHeightCells 轴面高（格），须 > 0。
     * @param bodyChars 章节正文与标题总字数（含标题）；0 表示空章。
     * @param lineHeightCells 行高（格），缺省 [LINE_HEIGHT_CELLS]。
     */
    fun plan(
        axisWidthCells: Float,
        axisHeightCells: Float,
        bodyChars: Int,
        lineHeightCells: Float = LINE_HEIGHT_CELLS,
    ): RollLayout {
        val spec = ScrollMountSpec(
            axisWidthCells = axisWidthCells,
            axisHeightCells = axisHeightCells,
            // 内核容量闸只判版心有无高度可落单行；逐列容量由 linesPerColumn 按本桥行高自算。
            bodyLines = 1,
            topMarginRatio = TOP_MARGIN_RATIO,
            bottomMarginRatio = BOTTOM_MARGIN_RATIO,
            borderWidthCells = BORDER_CELLS,
            headWrapperCells = HEAD_WRAPPER_CELLS,
            tailCells = TAIL_CELLS,
            expansion = 0f,
            requestedForm = MountForm.HAND_SCROLL,
        )

        return when (val result = ScrollMountLayout.plan(spec)) {
            is ScrollMountLayoutResult.Mounted -> toLayout(result.scroll, bodyChars, lineHeightCells, null)
            is ScrollMountLayoutResult.Clamped ->
                toLayout(result.scroll, bodyChars, lineHeightCells, result.reason)
            is ScrollMountLayoutResult.Unsupported ->
                fallback(axisWidthCells, axisHeightCells, bodyChars, lineHeightCells, result.reason)
            is ScrollMountLayoutResult.InsufficientData ->
                fallback(axisWidthCells, axisHeightCells, bodyChars, lineHeightCells, result.reason)
        }
    }

    // ── 内部实现 ──

    private fun toLayout(
        scroll: io.legado.app.core.compute.MountedScroll,
        bodyChars: Int,
        lineHeightCells: Float,
        reason: String?,
    ): RollLayout {
        val bodyHeightCells = scroll.bodyRect.heightCells.coerceAtLeast(1f)
        val linesPerColumn = floor(bodyHeightCells / lineHeightCells).toInt().coerceAtLeast(1)
        val columns = if (bodyChars <= 0) {
            0
        } else {
            ceil(bodyChars.toFloat() / linesPerColumn).toInt().coerceAtLeast(1)
        }
        val contentLength = columns * (COLUMN_WIDTH_CELLS + COLUMN_GAP_CELLS)
        return RollLayout(
            ok = true,
            reason = reason,
            body = scroll.bodyRect,
            rods = scroll.rods,
            wrapper = scroll.wrapperRect,
            tail = scroll.tailRect,
            columns = columns,
            linesPerColumn = linesPerColumn,
            contentLengthCells = contentLength,
            lineHeightCells = lineHeightCells,
        )
    }

    /** 兜底版式：内核拒装时版心整幅内缩、两杆贴边，渲染层仍有确定位置可画。 */
    private fun fallback(
        axisWidthCells: Float,
        axisHeightCells: Float,
        bodyChars: Int,
        lineHeightCells: Float,
        reason: String,
    ): RollLayout {
        val safeWidth = axisWidthCells.coerceAtLeast(1f)
        val safeHeight = axisHeightCells.coerceAtLeast(1f)
        val top = safeHeight * TOP_MARGIN_RATIO
        val body = RectCells(
            xCells = BORDER_CELLS,
            yCells = top,
            widthCells = (safeWidth - 2f * BORDER_CELLS).coerceAtLeast(1f),
            heightCells = (safeHeight - top - safeHeight * BOTTOM_MARGIN_RATIO).coerceAtLeast(1f),
        )
        val rodDiameter = safeHeight * ScrollMountLayout.ROD_DIAMETER_RATIO
        val rods = listOf(
            MountRod(RodKind.HEAVEN_ROD, rodDiameter, safeWidth, safeHeight / 2f),
            MountRod(RodKind.EARTH_ROD, rodDiameter, 0f, safeHeight / 2f),
        )
        val wrapper = RectCells(safeWidth - HEAD_WRAPPER_CELLS, 0f, HEAD_WRAPPER_CELLS, safeHeight)
        val tail = RectCells(0f, 0f, TAIL_CELLS, safeHeight)
        val linesPerColumn = floor(body.heightCells / lineHeightCells).toInt().coerceAtLeast(1)
        val columns = if (bodyChars <= 0) 0 else ceil(bodyChars.toFloat() / linesPerColumn).toInt().coerceAtLeast(1)
        return RollLayout(
            ok = false,
            reason = reason,
            body = body,
            rods = rods,
            wrapper = wrapper,
            tail = tail,
            columns = columns,
            linesPerColumn = linesPerColumn,
            contentLengthCells = columns * (COLUMN_WIDTH_CELLS + COLUMN_GAP_CELLS),
            lineHeightCells = lineHeightCells,
        )
    }
}
