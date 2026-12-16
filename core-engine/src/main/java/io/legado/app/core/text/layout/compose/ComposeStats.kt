package io.legado.app.core.text.layout.compose

/**
 * 合成流水线的各层；降级时点名是哪一层掉线，供上层定位与回退裁决。
 *
 * 顺序即流水线顺序：断行 → 行内对齐 → 取向分支 → 分页 → 图文占位 → 脚注。
 */
enum class ComposeLayer {

    /** 断行层：linebreak 内核折行失败。 */
    LINEBREAK,

    /** 行内对齐层：justify 内核几何分配失败。 */
    JUSTIFY,

    /** 取向分支层：横 / 竖中间行模型转换失败。 */
    ORIENT,

    /** 分页层：paginate 内核切页失败。 */
    PAGINATE,

    /** 图文占位层：floatbox 内核绕排落版失败。 */
    FLOAT,

    /** 脚注层：footnote 内核页脚排布失败。 */
    FOOTNOTE,
}

/**
 * 合成统计：页数、总行数、平均每页行数、降级层。
 *
 * 〔口径〕平均每页行数 = 总行数 / 页数；零页记 0.0，不除零。
 * [degradedLayer] 为 null 表示整条流水线未降级；降级后统计仍按兜底版面实算。
 *
 * @property pageCount 总页数；空文本为 0。
 * @property lineCount 全部页正文行总数。
 * @property averageLinesPerPage 平均每页行数；零页 0.0。
 * @property degradedLayer 掉线降级层；未降级为 null。
 */
data class ComposeStats(
    val pageCount: Int,
    val lineCount: Int,
    val averageLinesPerPage: Double,
    val degradedLayer: ComposeLayer?,
) {

    companion object {

        /** 从版面页列单趟汇总；不复制行列，只累加计数。 */
        fun of(pages: List<PagePlan>, degraded: ComposeLayer?): ComposeStats {
            val lines = pages.sumOf { it.lines.size }
            val average = if (pages.isEmpty()) 0.0 else lines.toDouble() / pages.size
            return ComposeStats(
                pageCount = pages.size,
                lineCount = lines,
                averageLinesPerPage = average,
                degradedLayer = degraded,
            )
        }
    }
}
