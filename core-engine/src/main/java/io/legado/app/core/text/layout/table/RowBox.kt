package io.legado.app.core.text.layout.table

/**
 * 行角色：表头 / 正文 / 合计。跨页重复与绑定口径按角色区分。
 */
enum class RowRole {
    HEADER,
    BODY,
    FOOTER,
}

/**
 * 单格矩形：列序、文本、格左缘 x、格宽、折行标记与折行数。
 *
 * @property columnOrdinal 所属列序，与列宽序一致。
 * @property text 原文本透传，折行只增行高不删字，故文本原样保留。
 * @property x 格左缘 x（版心坐标）。
 * @property width 格宽（px），取自列宽。
 * @property wrapped 本格是否折行；折行后行高按多行计。
 * @property lines 本格折行数；单行记 1。
 */
data class CellBox(
    val columnOrdinal: Int,
    val text: String,
    val x: Int,
    val width: Int,
    val wrapped: Boolean,
    val lines: Int,
)

/**
 * 一行落位：行 y、行高、逐格矩形、折行与超页高标记。
 *
 * 坐标口径：[y] 为行顶部 y（正文区坐标，页眉由分页器另加偏移），
 * [height] 为本行占用高（含折行多行），不含行间气口。
 *
 * @property ordinal 同类内行序号（表头 / 正文 / 合计各自 0 起）。
 * @property role 行角色。
 * @property y 行顶部 y。
 * @property height 行高（px）：单行单行高，折行按最高格行数计。
 * @property cells 逐格矩形，序与列序一致。
 * @property oversize 行高超页高、独占一页的标记；由分页器落位时回填。
 */
data class RowBox(
    val ordinal: Int,
    val role: RowRole,
    val y: Int,
    val height: Int,
    val cells: List<CellBox>,
    val oversize: Boolean = false,
) {

    /** 本行是否有格折行；任一格折行即整行记 wrapped，行高已按多行计。 */
    val wrapped: Boolean get() = cells.any { it.wrapped }

    /** 本行格数。 */
    val cellCount: Int get() = cells.size
}
