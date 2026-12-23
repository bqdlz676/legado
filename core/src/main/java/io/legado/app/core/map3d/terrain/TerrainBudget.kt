package io.legado.app.core.map3d.terrain

/**
 * 每帧顶点 / 格数预算分配回执（不可变快照）。
 *
 * @param tier 最终归档档位（降档后的档位）
 * @param requestedCells 本帧请求格数
 * @param allocatedCells 实际分配格数；预算兜底时钳到远档预算
 * @param downgraded 是否发生过降档（含钳底兜底）
 * @param clamped 连远档预算都不够，格数被钳到远档上限
 * @param fromTier 降档前的原始档位；未降档为 null
 */
data class BudgetAllocation(
    val tier: LodTier,
    val requestedCells: Int,
    val allocatedCells: Int,
    val downgraded: Boolean,
    val clamped: Boolean,
    val fromTier: LodTier?,
)

/**
 * 档位 → 可画格数预算表（纯函数，无状态）。
 *
 * 分配口径：
 *  - 请求格数 ≤ 当前档预算：原档保留，不降档；
 *  - 超预算降一档（NEAR→MID→FAR），分配额按粗档预算封顶，留痕 [BudgetAllocation.fromTier]；
 *  - 已是远档仍超：钳到远档预算，`clamped = true`，不抛异常、不砍半静默。
 *  - 负请求格数按 0 处理；预算表各档为非负整数。
 */
class TerrainBudget(
    val nearCells: Int,
    val midCells: Int,
    val farCells: Int,
) {

    /** 档位对应可画格数上限。 */
    fun cellsFor(tier: LodTier): Int = when (tier) {
        LodTier.NEAR -> nearCells
        LodTier.MID -> midCells
        LodTier.FAR -> farCells
    }

    fun allocate(tier: LodTier, requestedCells: Int): BudgetAllocation {
        val requested = requestedCells.coerceAtLeast(0)
        if (requested <= cellsFor(tier)) {
            return BudgetAllocation(tier, requested, requested, downgraded = false, clamped = false, fromTier = null)
        }

        // 超预算降一档：粗档格数上限更低，分配额按粗档预算封顶；留痕 fromTier。
        val next = when (tier) {
            LodTier.NEAR -> LodTier.MID
            LodTier.MID -> LodTier.FAR
            LodTier.FAR -> null
        }
        if (next != null) {
            return BudgetAllocation(
                tier = next,
                requestedCells = requested,
                allocatedCells = cellsFor(next),
                downgraded = true,
                clamped = false,
                fromTier = tier,
            )
        }

        // 已是远档仍超：钳到远档上限兜底，留痕 clamped。
        val floor = cellsFor(LodTier.FAR).coerceAtLeast(0)
        return BudgetAllocation(LodTier.FAR, requested, floor, downgraded = true, clamped = true, fromTier = tier)
    }

    companion object {

        /** 默认预算：近档 4096、中档 2048、远档 1024 格。 */
        val DEFAULT: TerrainBudget = TerrainBudget(nearCells = 4096, midCells = 2048, farCells = 1024)
    }
}
