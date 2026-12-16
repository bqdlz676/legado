package io.legado.app.core.text.layout.indexflow

/**
 * 续页落版结果。
 *
 * @property freshPage 残余 ≤0，从满高新起一页。
 * @property clamped 残余大于满高，钳到满高。
 * @property residuePx 采用的残余高度（px，钳后）。
 * @property slots 各栏落版结果，阅读序保序。
 * @property placedCount 实际落版条目数。
 * @property pushedCount 放不下残余段、整条下移到新栏的条目数。
 */
data class ContinueResult(
    val freshPage: Boolean,
    val clamped: Boolean,
    val residuePx: Int,
    val slots: List<ColumnSlot>,
    val placedCount: Int,
    val pushedCount: Int,
)

/**
 * 续页接排：从上一页残余高度起排，条目不劈。
 *
 * 〔口径〕残余 ≤0 标 [freshPage] 从满高起；残余大于满高钳满高标 [clamped]；
 * 续页第一条放不下残余段则整条下移到新栏标 pushed（不劈条目）；其后各栏满高。
 * 每页几栏的翻页边界归分页层，本件只给栏流与残余衔接。
 */
object Continue {

    /**
     * 从上一页残余高度续排。
     *
     * @param lastPageResiduePx 上一页末栏残余高度（px）。
     * @param items 入参条目表。
     * @param columns 申请栏数（翻页边界归分页层，本件留痕口径对称）。
     * @param colHeightPx 满高栏高（px）；≤0 回落兜底栏高。
     * @param gapPx 栏内条目间距（px）。
     */
    fun continuePage(
        lastPageResiduePx: Int,
        items: List<Item>,
        columns: Int,
        colHeightPx: Int,
        gapPx: Int = 0,
    ): ContinueResult {
        val valid = items.filterNot { it.invalid }
        val fullHeight = if (colHeightPx <= 0) Columnize.DEFAULT_COL_HEIGHT_PX else colHeightPx
        val freshPage = lastPageResiduePx <= 0
        val clamped = !freshPage && lastPageResiduePx > fullHeight
        val residue = when {
            freshPage -> fullHeight
            clamped -> fullHeight
            else -> lastPageResiduePx
        }
        val gap = gapPx.coerceAtLeast(0)

        if (valid.isEmpty()) {
            return ContinueResult(freshPage, clamped, residue, emptyList(), 0, 0)
        }

        val slots = mutableListOf<ColumnSlot>()
        var pushed = 0
        var current = MutableSlot(residue)
        var residueSlot = !freshPage

        for (item in valid) {
            if (item.heightPx > fullHeight) {
                if (current.items.isNotEmpty()) {
                    slots.add(current.finish())
                    current = MutableSlot(fullHeight)
                    residueSlot = false
                }
                slots.add(ColumnSlot(listOf(item), item.heightPx, overflow = true))
                continue
            }
            if (current.items.isEmpty()) {
                if (residueSlot && item.heightPx > current.capacity) {
                    pushed++
                    residueSlot = false
                    current = MutableSlot(fullHeight)
                }
                current.add(item, gap)
            } else if (current.usedPx + gap + item.heightPx <= current.capacity) {
                current.add(item, gap)
            } else {
                slots.add(current.finish())
                current = MutableSlot(fullHeight)
                residueSlot = false
                current.add(item, gap)
            }
        }
        if (current.items.isNotEmpty()) slots.add(current.finish())

        return ContinueResult(
            freshPage = freshPage,
            clamped = clamped,
            residuePx = residue,
            slots = slots,
            placedCount = slots.sumOf { it.items.size },
            pushedCount = pushed,
        )
    }

    /** 栏内累积态；落版后转不可变 [ColumnSlot]。 */
    private class MutableSlot(val capacity: Int) {
        val items = mutableListOf<Item>()
        var usedPx = 0

        fun add(item: Item, gap: Int) {
            if (items.isNotEmpty()) usedPx += gap
            usedPx += item.heightPx
            items.add(item)
        }

        fun finish(): ColumnSlot = ColumnSlot(items.toList(), usedPx, overflow = false)
    }
}
