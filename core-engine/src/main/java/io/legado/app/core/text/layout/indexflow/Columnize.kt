package io.legado.app.core.text.layout.indexflow

/**
 * 一栏的落版结果（不可变纯数据）。
 *
 * @property items 本栏条目，阅读序保序。
 * @property usedPx 本栏已用高度（含条目间距，px）。
 * @property overflow 本栏由超栏高条目独占。
 */
data class ColumnSlot(
    val items: List<Item>,
    val usedPx: Int,
    val overflow: Boolean,
)

/**
 * 多栏分列结果。
 *
 * @property columns 落定栏数（规格非法时回落 1）。
 * @property assumed 规格非法、回落单栏留痕。
 * @property invalid 规格非法（栏数 ≤0 或栏高 ≤0）。
 * @property slots 各栏落版结果，阅读序保序。
 * @property placedCount 实际落版条目数（不含被剔的 invalid）。
 * @property overflowCount 超栏高独占整栏的条目数。
 */
data class ColumnizeResult(
    val columns: Int,
    val assumed: Boolean,
    val invalid: Boolean,
    val slots: List<ColumnSlot>,
    val placedCount: Int,
    val overflowCount: Int,
)

/**
 * 多栏分列：条目按顺序落入各栏，先填满一栏再下一栏，条目不跨栏截断。
 *
 * 〔口径〕columns ≤0 或 colHeightPx ≤0 判 invalid，回落单栏、标 [assumed]；
 * 条目高于栏高标 overflow，单独占满整栏仍保留；间距 gapPx <0 钳到 0。
 * invalid 条目不进栏（空词不进索引），noRef 条目照常落版留痕。
 */
object Columnize {

    /** 栏高非法时的兜底栏高（px）。 */
    const val DEFAULT_COL_HEIGHT_PX: Int = 240

    /**
     * 把条目顺序分栏。
     *
     * @param items 入参条目表。
     * @param columns 申请栏数；≤0 回落 1。
     * @param colHeightPx 每栏目标高度（px）；≤0 回落 [DEFAULT_COL_HEIGHT_PX]。
     * @param gapPx 栏内条目间距（px）；<0 钳到 0。
     */
    fun columnize(
        items: List<Item>,
        columns: Int,
        colHeightPx: Int,
        gapPx: Int = 0,
    ): ColumnizeResult {
        val badSpec = columns <= 0 || colHeightPx <= 0
        val settledColumns = if (badSpec) 1 else columns
        val settledHeight = if (colHeightPx <= 0) DEFAULT_COL_HEIGHT_PX else colHeightPx
        val gap = gapPx.coerceAtLeast(0)

        val valid = items.filterNot { it.invalid }
        val slots = mutableListOf<ColumnSlot>()
        var overflowCount = 0
        var current = MutableSlot(settledHeight)

        for (item in valid) {
            if (item.heightPx > settledHeight) {
                if (current.items.isNotEmpty()) {
                    slots.add(current.finish())
                    current = MutableSlot(settledHeight)
                }
                slots.add(ColumnSlot(listOf(item), item.heightPx, overflow = true))
                overflowCount++
                continue
            }
            if (current.items.isEmpty()) {
                current.add(item, gap)
            } else if (current.usedPx + gap + item.heightPx <= settledHeight) {
                current.add(item, gap)
            } else {
                slots.add(current.finish())
                current = MutableSlot(settledHeight)
                current.add(item, gap)
            }
        }
        if (current.items.isNotEmpty()) slots.add(current.finish())

        return ColumnizeResult(
            columns = settledColumns,
            assumed = badSpec,
            invalid = badSpec,
            slots = slots,
            placedCount = slots.sumOf { it.items.size },
            overflowCount = overflowCount,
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
