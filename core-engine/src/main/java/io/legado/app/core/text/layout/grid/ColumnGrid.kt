package io.legado.app.core.text.layout.grid

/**
 * 目标栏数：单栏 / 双栏 / 三栏切换。
 *
 * @property requestedCount 序号口径栏数；反推降级后的实际栏数见 [ColumnGrid.actualColumnCount]。
 */
enum class ColumnChoice(val requestedCount: Int) {

    /** 单栏：正文通栏排，无栏间距。 */
    SINGLE(1),

    /** 双栏：左右两栏，栏间一道间距。 */
    DOUBLE(2),

    /** 三栏：三栏顺次并列，栏间两道间距。 */
    TRIPLE(3),
}

/**
 * 分栏余数回补侧：版心宽除不尽时，零头宽并入指定一侧。
 * 〔为什么只回补一头〕各栏等宽优先，余数不足一栏宽，分拆多栏反而造成肉眼可见的细差；
 * 固定回补首栏或末栏，落点确定、可复算。
 */
enum class RemainderSide {

    /** 余数并入最左一栏。 */
    LEFT,

    /** 余数并入最右一栏。 */
    RIGHT,
}

/**
 * 单栏落点记录（不可变纯数据）。
 *
 * @property columnIndex 逻辑栏序号（0 起；落点方位由书写模式层另翻，本件不判横竖排）。
 * @property x 版心内相对 x（左沿）。
 * @property width 栏宽。
 */
data class ColumnSlot(
    val columnIndex: Int,
    val x: Float,
    val width: Float,
)

/**
 * 分栏网格：按「版心宽 = 栏宽 × n + 间距 × (n − 1)」推栏宽与间距。
 *
 * 〔降级口径〕请求栏数在最小栏宽 / 最小间距下放不下列时，从请求栏数向下反推最大可行
 * 栏数；实际栏数少于请求栏数，或申请间距低于最小值，即置 [downgraded]。降级只改栏数，
 * 不改版心与留白；上层接到降级标记须作废已按旧栏数排好的分页结果重算。
 */
data class ColumnGrid(
    val areaWidth: Float,
    val requested: ColumnChoice,
    val actualColumnCount: Int,
    val gutter: Float,
    val columns: List<ColumnSlot>,
    val downgraded: Boolean,
    val remainderSide: RemainderSide,
) {

    companion object {

        /**
         * 求解栏位。
         *
         * @param area 版心；`null` 或宽 ≤ 0 返回 `null`（无版心不造空网格）。
         * @param choice 目标栏数。
         * @param requestedGutter 申请栏间距；低于 [minGutter] 时按最小值落位并参与降级标记。
         * @param minGutter 栏间距最小值（中性版面单位；负值按 0 钳制）。
         * @param minColumnWidth 单栏最小宽（负值按 0 钳制）；低于此宽的栏不允许成立。
         * @param remainderSide 除不尽余数的回补侧，缺省 [RemainderSide.LEFT]。
         */
        fun of(
            area: TextArea?,
            choice: ColumnChoice,
            requestedGutter: Float,
            minGutter: Float,
            minColumnWidth: Float = 0f,
            remainderSide: RemainderSide = RemainderSide.LEFT,
        ): ColumnGrid? {
            val areaWidth = area?.width ?: return null
            if (areaWidth <= 0f) return null

            val safeMinGutter = minGutter.coerceAtLeast(0f)
            val safeMinColumnWidth = minColumnWidth.coerceAtLeast(0f)

            // 反推可行栏数：从请求栏数向下找最大的 n，使 n 个最小栏宽 + (n−1) 个最小间距放得下。
            var feasible = choice.requestedCount
            while (feasible > 1 && !fits(feasible, safeMinColumnWidth, safeMinGutter, areaWidth)) {
                feasible--
            }

            val gutter = requestedGutter.coerceAtLeast(safeMinGutter)
            var columnCount = feasible
            // 用实际间距再校一遍：间距把栏宽压到最小栏宽以下时，再退一档。
            while (columnCount > 1 &&
                areaWidth - gutter * (columnCount - 1) < columnCount * safeMinColumnWidth
            ) {
                columnCount--
            }

            val downgraded = columnCount < choice.requestedCount || requestedGutter < safeMinGutter

            val columnTotal = areaWidth - gutter * (columnCount - 1)
            val base = columnTotal / columnCount
            val remainder = columnTotal - base * columnCount
            val widths = widthsOf(base, remainder, columnCount, remainderSide)

            val slots = ArrayList<ColumnSlot>(columnCount)
            var cursor = 0f
            for (index in 0 until columnCount) {
                slots += ColumnSlot(columnIndex = index, x = cursor, width = widths[index])
                cursor += widths[index] + gutter
            }

            return ColumnGrid(
                areaWidth = areaWidth,
                requested = choice,
                actualColumnCount = columnCount,
                gutter = gutter,
                columns = slots,
                downgraded = downgraded,
                remainderSide = remainderSide,
            )
        }

        /** 可行性：n 个最小栏宽加 (n−1) 个最小间距不超出版心宽。 */
        private fun fits(
            n: Int,
            minColumnWidth: Float,
            minGutter: Float,
            areaWidth: Float,
        ): Boolean = n * minColumnWidth + (n - 1) * minGutter <= areaWidth

        /** 各栏宽：除不尽的余数并入指定一侧一栏，其余栏取基础宽。 */
        private fun widthsOf(
            base: Float,
            remainder: Float,
            columnCount: Int,
            side: RemainderSide,
        ): List<Float> {
            val widths = ArrayList<Float>(columnCount)
            for (index in 0 until columnCount) {
                val absorbs = when (side) {
                    RemainderSide.LEFT -> index == 0
                    RemainderSide.RIGHT -> index == columnCount - 1
                }
                widths += if (absorbs) base + remainder else base
            }
            return widths
        }
    }
}
