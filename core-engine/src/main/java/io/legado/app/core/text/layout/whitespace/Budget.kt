package io.legado.app.core.text.layout.whitespace

import kotlin.math.max

/**
 * 扩收预算：把行口径的单元余量折算成 px，给出总扩量上限、总可收量与本轮目标扩量。
 *
 * 〔冗余口径〕单单元冗余（扩量上限）= 原占位行数：补进行数不超过自身原占位，防止极密
 * 块被喂成半页、无限膨胀；invalid 单元记 0。
 * 〔可压缩口径〕空位 = capacity − content；可压缩量 = max(0, 空位 − 最小保留行数)，
 * 即让出后单元至少保留 [DEFAULT_MIN_KEEP_LINES] 行，极疏段不被压没。
 * 〔短缺口径〕总可收量抵不上目标扩量时，按可收总量缩扩并标 [BudgetResult.shortfall]；
 * 守恒由分配层兜底，本层只给上限与目标。
 */
object Budget {

    /** 默认每单元最小保留行数：疏段也不能被压到只剩骨架。 */
    const val DEFAULT_MIN_KEEP_LINES: Int = 2

    /** 默认行高（px）：行口径余量折算 px 用；上层注入真实行高时覆盖。 */
    const val DEFAULT_LINE_HEIGHT_PX: Double = 24.0

    /**
     * @param units 呼吸单元表。
     * @param totalDeltaPx 本轮请求调整总量（px）；负值或非有限按 0 计。
     * @param lineHeightPx 行高折算 px；≤0 或非有限回落默认。
     * @param minKeepLines 压缩后每单元最小保留行数；<0 回落默认。
     */
    fun budget(
        units: List<BreathUnit>,
        totalDeltaPx: Double,
        lineHeightPx: Double = DEFAULT_LINE_HEIGHT_PX,
        minKeepLines: Int = DEFAULT_MIN_KEEP_LINES,
    ): BudgetResult {
        val height = if (!lineHeightPx.isFinite() || lineHeightPx <= 0.0) {
            DEFAULT_LINE_HEIGHT_PX
        } else {
            lineHeightPx
        }
        val keep = if (minKeepLines < 0) DEFAULT_MIN_KEEP_LINES else minKeepLines
        val requested = if (!totalDeltaPx.isFinite()) 0.0 else max(0.0, totalDeltaPx)

        val items = units.map { unit ->
            val spare = if (unit.invalid) 0 else max(0, unit.capacityLines - unit.contentLines)
            val compressible = max(0, spare - keep)
            val redundant = if (unit.invalid) 0 else max(0, unit.capacityLines)
            BudgetItem(
                index = unit.index,
                spareLines = spare,
                compressibleLines = compressible,
                redundantLines = redundant,
                compressiblePx = compressible * height,
                redundantPx = redundant * height,
            )
        }

        val expandCap = items.sumOf { it.redundantPx }
        val compressCap = items.sumOf { it.compressiblePx }
        val rawTarget = minOf(requested, expandCap)
        val shortfall = compressCap < rawTarget
        val target = minOf(rawTarget, compressCap)

        return BudgetResult(
            requestedPx = requested,
            expandCapPx = expandCap,
            compressCapPx = compressCap,
            targetExpandPx = target,
            shortfall = shortfall,
            minKeepLines = keep,
            lineHeightPx = height,
            items = items,
        )
    }
}

/**
 * 单单元预算条目。
 *
 * @property spareLines 现有空位行数。
 * @property compressibleLines 可让出行数（已扣最小保留行）。
 * @property redundantLines 可补入行数上限（原占位行数）。
 * @property compressiblePx 可让出 px。
 * @property redundantPx 可补入 px 上限。
 */
data class BudgetItem(
    val index: Int,
    val spareLines: Int,
    val compressibleLines: Int,
    val redundantLines: Int,
    val compressiblePx: Double,
    val redundantPx: Double,
)

/**
 * 一轮扩收预算结果。
 *
 * @property requestedPx 钳后请求总量。
 * @property expandCapPx 总扩量上限（Σ 冗余）。
 * @property compressCapPx 总可收量（Σ 可压缩量，已留最小行）。
 * @property targetExpandPx 本轮目标扩量；守恒下总收量与之相等。
 * @property shortfall 可收量不足抵扩，扩量已被按可收总量压缩。
 * @property minKeepLines 实际生效的最小保留行数。
 * @property lineHeightPx 实际生效的行高折算。
 * @property items 逐单元预算条目，序位与单元表对齐。
 */
data class BudgetResult(
    val requestedPx: Double,
    val expandCapPx: Double,
    val compressCapPx: Double,
    val targetExpandPx: Double,
    val shortfall: Boolean,
    val minKeepLines: Int,
    val lineHeightPx: Double,
    val items: List<BudgetItem>,
)
