package io.legado.app.core.text.layout.whitespace

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 扩收分配：按呼吸分权重把目标扩量分到密侧单元、把等量收量分到疏侧单元，
 * 保证扩总量 == 收总量；单单元扩量不超冗余、收量不超可压缩量。
 *
 * 〔权重口径〕权重取呼吸分绝对值；密侧（负分）扩，疏侧（正分）收，零分/无效不动。
 * 〔守恒口径〕先分扩侧得 E，收侧以 E 为目标等量收；两侧再取较小值找平，残差超
 * [EPS] 判 [AllocateResult.unbalanced]。
 * 〔余量口径〕逐单元四舍五入到整行后，残余 px 归到权重最高且仍有额度的单元，
 * 标 [Allocation.remainderMoved]；同一页两次排版不因舍入落点不同而变样。
 */
object Allocate {

    /** 守恒判定容差（px）：小于此值视为找平。 */
    private const val EPS: Double = 1e-9

    /**
     * @param units 呼吸单元表；分配结果序位与此对齐。
     * @param scores 逐单元呼吸分；按序位与单元表对齐。
     * @param budget 一轮扩收预算；目标扩量、行高与单单元额度取自此。
     */
    fun allocate(
        units: List<BreathUnit>,
        scores: List<BreathScoreEntry>,
        budget: BudgetResult,
    ): AllocateResult {
        val lineHeight = budget.lineHeightPx
        val target = budget.targetExpandPx.coerceAtLeast(0.0)

        val scoreByIndex = scores.associateBy { it.index }
        val budgetByIndex = budget.items.associateBy { it.index }
        val rows = units.map { unit ->
            Row(unit.index, scoreByIndex[unit.index], budgetByIndex[unit.index])
        }

        val expandCands = rows.mapNotNull { row ->
            val entry = row.entry
            val item = row.item
            if (entry != null && item != null && entry.dense && entry.score < -EPS) {
                Candidate(row.index, abs(entry.score), item.redundantPx)
            } else {
                null
            }
        }
        val compressCands = rows.mapNotNull { row ->
            val entry = row.entry
            val item = row.item
            if (entry != null && item != null && !entry.dense && entry.score > EPS) {
                Candidate(row.index, entry.score, item.compressiblePx)
            } else {
                null
            }
        }

        if (target <= EPS) {
            return zeroResult(rows)
        }

        val expand = allocateSide(target, expandCands, lineHeight)
        // 守恒：收侧跟随扩侧实得总量，不按原始目标另算一档。
        val compress = allocateSide(expand.sum, compressCands, lineHeight)

        val common = minOf(expand.sum, compress.sum)
        val expandFinal = trimTo(expand, common, lineHeight)
        val compressFinal = trimTo(compress, common, lineHeight)

        val totalExpand = expandFinal.allocations.values.sum()
        val totalCompress = compressFinal.allocations.values.sum()
        val residual = abs(totalExpand - totalCompress)
        val unbalanced = residual > EPS || totalExpand <= EPS

        val allocations = rows.map { row ->
            val ex = expandFinal.allocations[row.index] ?: 0.0
            val cp = compressFinal.allocations[row.index] ?: 0.0
            val moved = expandFinal.moved[row.index] == true || compressFinal.moved[row.index] == true
            Allocation(index = row.index, expandPx = ex, compressPx = cp, remainderMoved = moved)
        }

        return AllocateResult(
            allocations = allocations,
            totalExpandPx = totalExpand,
            totalCompressPx = totalCompress,
            balanceResidualPx = residual,
            remainderMoved = expandFinal.remainderMoved || compressFinal.remainderMoved,
            unbalanced = unbalanced,
        )
    }

    private data class Row(
        val index: Int,
        val entry: BreathScoreEntry?,
        val item: BudgetItem?,
    )

    private fun zeroResult(rows: List<Row>): AllocateResult {
        val allocations = rows.map { row ->
            Allocation(index = row.index, expandPx = 0.0, compressPx = 0.0, remainderMoved = false)
        }
        return AllocateResult(
            allocations = allocations,
            totalExpandPx = 0.0,
            totalCompressPx = 0.0,
            balanceResidualPx = 0.0,
            remainderMoved = false,
            unbalanced = false,
        )
    }

    private data class Candidate(
        val index: Int,
        val weight: Double,
        val cap: Double,
    )

    private class SideOutcome(
        val allocations: Map<Int, Double>,
        val moved: Map<Int, Boolean>,
        val candidates: List<Candidate>,
        val remainderMoved: Boolean,
        val sum: Double,
    )

    private fun allocateSide(
        target: Double,
        cands: List<Candidate>,
        lineHeight: Double,
    ): SideOutcome {
        val alloc = HashMap<Int, Double>()
        val moved = HashMap<Int, Boolean>()
        if (target <= EPS || cands.isEmpty()) {
            return SideOutcome(alloc, moved, cands, false, 0.0)
        }

        val weightSum = cands.sumOf { it.weight }
        if (weightSum <= EPS) {
            return SideOutcome(alloc, moved, cands, false, 0.0)
        }

        // 两遍注水：先按权重分，触顶者额度让给未触顶单元再分一次。
        val raw = HashMap<Int, Double>()
        var pool = cands
        var remaining = target
        repeat(2) {
            val poolWeight = pool.sumOf { it.weight }
            if (poolWeight <= EPS) return@repeat
            var nextPool = listOf<Candidate>()
            for (c in pool) {
                val share = remaining * c.weight / poolWeight
                val capped = minOf(share, c.cap)
                raw[c.index] = (raw[c.index] ?: 0.0) + capped
                if (capped < c.cap - EPS) nextPool += c
            }
            remaining = target - raw.values.sum()
            pool = nextPool
            if (remaining <= EPS) return@repeat
        }

        // 四舍五入到整行，单单元不超额度。
        val rounded = HashMap<Int, Double>()
        for (c in cands) {
            val share = raw[c.index] ?: 0.0
            var lines = (share / lineHeight).roundToInt()
            var px = lines * lineHeight
            if (px > c.cap) {
                lines = (c.cap / lineHeight).toInt()
                px = lines * lineHeight
            }
            rounded[c.index] = px.coerceAtLeast(0.0)
        }

        var residual = target - rounded.values.sum()
        var remainderMoved = false

        // 余量归权重最高且仍有额度的单元；多退少补，按整行挪动。
        val ordered = cands.sortedByDescending { it.weight }
        while (abs(residual) >= lineHeight / 2.0) {
            val step = if (residual > 0.0) lineHeight else -lineHeight
            var placed = false
            for (c in ordered) {
                val cur = rounded[c.index] ?: 0.0
                val next = cur + step
                if (next >= -EPS && next <= c.cap + EPS) {
                    rounded[c.index] = next.coerceAtLeast(0.0)
                    moved[c.index] = true
                    remainderMoved = true
                    residual -= step
                    placed = true
                    break
                }
            }
            if (!placed) break
        }

        return SideOutcome(rounded, moved, cands, remainderMoved, rounded.values.sum())
    }

    /** 把一侧分配找平到 common：从权重最低的单元起回抽整行。 */
    private fun trimTo(outcome: SideOutcome, common: Double, lineHeight: Double): SideOutcome {
        val sum = outcome.allocations.values.sum()
        if (sum <= common + EPS) return outcome
        val reduced = HashMap(outcome.allocations)
        var current = sum
        val byWeightAsc = outcome.candidates.sortedBy { it.weight }
        for (c in byWeightAsc) {
            if (current <= common + EPS) break
            val cur = reduced[c.index] ?: 0.0
            if (cur <= EPS) continue
            val take = minOf(cur, current - common)
            val lines = (take / lineHeight).toInt()
            val px = lines * lineHeight
            reduced[c.index] = (cur - px).coerceAtLeast(0.0)
            current -= px
        }
        return SideOutcome(reduced, outcome.moved, outcome.candidates, outcome.remainderMoved, reduced.values.sum())
    }
}

/**
 * 单单元分配结果。
 *
 * @property index 单元序位。
 * @property expandPx 补入 px（密侧）。
 * @property compressPx 让出 px（疏侧）。
 * @property remainderMoved 该单元承接了舍入余量。
 */
data class Allocation(
    val index: Int,
    val expandPx: Double,
    val compressPx: Double,
    val remainderMoved: Boolean,
)

/**
 * 一轮分配结果。
 *
 * @property allocations 逐单元扩收量，序位与入参对齐。
 * @property totalExpandPx 总扩量。
 * @property totalCompressPx 总收量。
 * @property balanceResidualPx 守恒残差 = |扩 − 收|。
 * @property remainderMoved 任一侧发生过舍入余量归集。
 * @property unbalanced 守恒失败或无可分配候选。
 */
data class AllocateResult(
    val allocations: List<Allocation>,
    val totalExpandPx: Double,
    val totalCompressPx: Double,
    val balanceResidualPx: Double,
    val remainderMoved: Boolean,
    val unbalanced: Boolean,
)
