package io.legado.app.core.a2.banner2

/**
 * 阵列三型：方阵均匀、雁行前宽后窄、鱼鳞前窄后宽。
 */
enum class FormationType {
    SQUARE,
    WILD_GOOSE,
    SCALE_FISH,
}

/**
 * 阵列中的一个落旗槽位。
 *
 * @param row 行序号，0 起
 * @param col 列序号，0 起
 * @param x 槽位横坐标（推演单位，按压缩后间距计）
 * @param y 槽位纵坐标（推演单位）
 * @param overflow 该槽位名义位置超出沙盘边界（压缩前判定）
 */
data class ArraySlot(
    val row: Int,
    val col: Int,
    val x: Double,
    val y: Double,
    val overflow: Boolean,
)

/**
 * 阵列排布结果快照。
 *
 * @param rows 实际行数；入参 ≤0 判 invalid 取 1
 * @param cols 实际列数；入参 ≤0 判 invalid 取 1
 * @param gap 实际槽间距（压缩后）
 * @param invalid 行或列非法（≤0）被兜底
 * @param slots 落旗槽位清单
 * @param overflow 阵列名义边界超出沙盘
 * @param compressed 超出后已按比例压缩间距
 */
data class ArrayResult(
    val rows: Int,
    val cols: Int,
    val gap: Double,
    val invalid: Boolean,
    val slots: List<ArraySlot>,
    val overflow: Boolean,
    val compressed: Boolean,
)

/**
 * 阵列排布器：按阵型把旗位铺进沙盘，越界先标 overflow 再按比例压缩间距。
 *
 * 为什么压缩间距而不是裁掉槽位：旗数是编制事实，不能因沙盘小就丢旗；等比压缩
 * 保住全部槽位，溢出事实由 overflow / compressed 外露，上层可据此换更大沙盘。
 */
object ArrayPlanner {

    /** 间距兜底默认值；行列入参非法时一并把间距拉回正值。 */
    const val DEFAULT_GAP: Double = 1.0

    /**
     * 排布 [rows] 行 [cols] 列、间距 [gap] 的 [type] 阵列，沙盘边界为 [limitX]×[limitY]。
     *
     * 行列 ≤0 判 invalid 取 1；间距 ≤0 兜底取 1.0；边界 ≤0 视为未给边界，不判溢出。
     */
    fun plan(
        rows: Int,
        cols: Int,
        gap: Double,
        type: FormationType,
        limitX: Double,
        limitY: Double,
    ): ArrayResult {
        val rowInvalid = rows <= 0
        val colInvalid = cols <= 0
        val appliedRows = if (rowInvalid) 1 else rows
        val appliedCols = if (colInvalid) 1 else cols
        val appliedGap = if (gap <= 0.0) DEFAULT_GAP else gap

        val nominalWidth = (appliedCols - 1) * appliedGap
        val nominalHeight = (appliedRows - 1) * appliedGap
        val bounded = limitX > 0.0 && limitY > 0.0
        val overflow = bounded && (nominalWidth > limitX || nominalHeight > limitY)

        var effectiveGap = appliedGap
        var compressed = false
        if (overflow) {
            val factorX = if (nominalWidth > 0.0) limitX / nominalWidth else 1.0
            val factorY = if (nominalHeight > 0.0) limitY / nominalHeight else 1.0
            val factor = minOf(factorX, factorY)
            if (factor < 1.0) {
                effectiveGap = appliedGap * factor
                compressed = true
            }
        }

        val slots = mutableListOf<ArraySlot>()
        for (r in 0 until appliedRows) {
            val width = rowWidth(type, r, appliedRows, appliedCols)
            for (c in 0 until width) {
                val nominalX = c * appliedGap
                val nominalY = r * appliedGap
                val slotOverflow = bounded && (nominalX > limitX || nominalY > limitY)
                slots.add(
                    ArraySlot(
                        row = r,
                        col = c,
                        x = c * effectiveGap,
                        y = r * effectiveGap,
                        overflow = slotOverflow,
                    ),
                )
            }
        }

        return ArrayResult(
            rows = appliedRows,
            cols = appliedCols,
            gap = effectiveGap,
            invalid = rowInvalid || colInvalid,
            slots = slots,
            overflow = overflow,
            compressed = compressed,
        )
    }

    /** 各阵型第 r 行的列数：方阵满列；雁行前宽后窄；鱼鳞前窄后宽；保底一行一列。 */
    private fun rowWidth(type: FormationType, row: Int, rows: Int, cols: Int): Int {
        val taper = when (type) {
            FormationType.SQUARE -> 0
            FormationType.WILD_GOOSE -> row
            FormationType.SCALE_FISH -> (rows - 1 - row).coerceAtLeast(0)
        }
        return (cols - taper).coerceAtLeast(1)
    }
}
