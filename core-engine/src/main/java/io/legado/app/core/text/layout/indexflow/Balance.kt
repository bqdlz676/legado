package io.legado.app.core.text.layout.indexflow

/** 平衡裁决：已摊齐 / 次数用尽仍不齐 / 单栏无需平衡。 */
enum class BalanceStatus { BALANCED, UNEVEN, SINGLE_COLUMN }

/**
 * 反算每栏目标高度后的平衡结果。
 *
 * @property status 裁决留痕。
 * @property colHeightPx 本轮采用的栏高（px）。
 * @property slots 各栏落版结果。
 * @property maxColumnDiffPx 非空栏之间最大高度差（px）。
 * @property attempts 实际试排次数（含满高首趟）。
 */
data class BalanceResult(
    val status: BalanceStatus,
    val colHeightPx: Int,
    val slots: List<ColumnSlot>,
    val maxColumnDiffPx: Int,
    val attempts: Int,
)

/**
 * 栏高平衡：反算「每栏目标高度」使末栏不空。
 *
 * 〔口径〕先按满高试排；末栏空或过短则下调每栏高度重试，上限 [DEFAULT_MAX_ATTEMPTS] 次；
 * 成功标 [BalanceStatus.BALANCED]，次数用尽仍不齐标 [BalanceStatus.UNEVEN] 并给最大栏差；
 * 栏数 1 直接标 [BalanceStatus.SINGLE_COLUMN]，不参与反算。
 */
object Balance {

    /** 默认反算重试上限（含满高首趟）。 */
    const val DEFAULT_MAX_ATTEMPTS: Int = 8

    /** 末栏占用低于该比例判「过短」，触发下调重试。 */
    private const val SHORT_RATIO: Float = 0.5f

    /**
     * 试排并反算栏高。
     *
     * @param items 入参条目表。
     * @param columns 申请栏数；1 直接走单栏口径。
     * @param pageHeightPx 满高栏高（px）；≤0 回落兜底栏高。
     * @param gapPx 栏内条目间距（px）。
     * @param maxAttempts 反算重试上限；<1 钳到 1。
     */
    fun balance(
        items: List<Item>,
        columns: Int,
        pageHeightPx: Int,
        gapPx: Int = 0,
        maxAttempts: Int = DEFAULT_MAX_ATTEMPTS,
    ): BalanceResult {
        val valid = items.filterNot { it.invalid }
        val height0 = if (pageHeightPx <= 0) Columnize.DEFAULT_COL_HEIGHT_PX else pageHeightPx

        if (valid.isEmpty()) {
            return BalanceResult(BalanceStatus.BALANCED, height0, emptyList(), 0, 1)
        }
        if (columns == 1) {
            val single = Columnize.columnize(valid, 1, height0, gapPx)
            return BalanceResult(
                status = BalanceStatus.SINGLE_COLUMN,
                colHeightPx = height0,
                slots = single.slots,
                maxColumnDiffPx = diff(single.slots),
                attempts = 1,
            )
        }

        val limit = maxAttempts.coerceAtLeast(1)
        val step = height0 / (limit + 1)
        var best: ColumnizeResult? = null
        var bestDiff = Int.MAX_VALUE
        var bestHeight = height0

        for (attempt in 1..limit) {
            val height = (height0 - step * (attempt - 1)).coerceAtLeast(1)
            val trial = Columnize.columnize(valid, columns, height, gapPx)
            val trialDiff = diff(trial.slots)
            if (trialDiff < bestDiff) {
                bestDiff = trialDiff
                best = trial
                bestHeight = height
            }
            if (isBalanced(trial.slots, height)) {
                return BalanceResult(BalanceStatus.BALANCED, height, trial.slots, trialDiff, attempt)
            }
        }

        val fallback = best!!
        return BalanceResult(
            status = BalanceStatus.UNEVEN,
            colHeightPx = bestHeight,
            slots = fallback.slots,
            maxColumnDiffPx = bestDiff,
            attempts = limit,
        )
    }

    /** 末栏非空且占用不低于短栏阈值，即视为摊齐。 */
    private fun isBalanced(slots: List<ColumnSlot>, heightPx: Int): Boolean {
        val last = slots.lastOrNull { it.items.isNotEmpty() } ?: return false
        return last.usedPx >= SHORT_RATIO * heightPx
    }

    /** 非空栏最大高度差；不足两栏差为 0。 */
    private fun diff(slots: List<ColumnSlot>): Int {
        val used = slots.filter { it.items.isNotEmpty() }.map { it.usedPx }
        if (used.size <= 1) return 0
        return used.maxOrNull()!! - used.minOrNull()!!
    }
}
