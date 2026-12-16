package io.legado.app.core.text.layout.rebalance

/** 末页均摊状态。 */
enum class TailStatus {
    /** 均摊后末页达到阈值。 */
    BALANCED,

    /** 尽力均摊后仍低于阈值；如实标 thin，不造假垫行。 */
    THIN,
}

/**
 * 末页均摊结果。
 *
 * @property beforeLines 均摊前末页行数。
 * @property afterLines 均摊后末页行数；标 THIN 时与 before 一致（未改动）。
 * @property yieldedPages 各让出一行的前序页序号（按从近到远）。
 * @property status 达到阈值 / 仍薄。
 */
data class EvenTailResult(
    val beforeLines: Int,
    val afterLines: Int,
    val yieldedPages: List<Int>,
    val status: TailStatus,
)

/**
 * 末页均分：末页过薄时，从前面几页各让出一行均摊补齐。
 *
 * 口径：
 *  - 阈值 <=0 视为末页天然达标（无约束），不动。
 *  - 先模拟可行让出行数：捐献页须留 [KEEP_MIN_LINES] 行；凑不齐则整批不落地，标 THIN。
 *  - 落地时捐献页末行挪到末页首行，保持段承接；不跨段切、不垫空行。
 */
object EvenTail {

    /** 捐献页最小保留行数。 */
    const val KEEP_MIN_LINES: Int = 1

    fun evenTail(pages: List<RebalancePage>, tailAvgMin: Int): EvenTailResult {
        val last = pages.lastOrNull()
            ?: return EvenTailResult(0, 0, emptyList(), TailStatus.THIN)
        val lastFill = last.fill
        if (lastFill.invalid) {
            return EvenTailResult(lastFill.linesUsed, lastFill.linesUsed, emptyList(), TailStatus.THIN)
        }

        val threshold = tailAvgMin.coerceAtLeast(0)
        val before = lastFill.linesUsed
        if (before >= threshold) {
            return EvenTailResult(before, before, emptyList(), TailStatus.BALANCED)
        }

        val deficit = threshold - before
        // 从倒数第二页向前找捐献页；先记计划，可行再落地。
        val plan = mutableListOf<Int>()
        var idx = pages.lastIndex - 1
        while (idx >= 0 && plan.size < deficit) {
            val donor = pages[idx]
            if (!donor.fill.invalid && donor.fill.linesUsed > KEEP_MIN_LINES) {
                plan += idx
            }
            idx -= 1
        }

        if (plan.size < deficit) {
            // 凑不齐：整批不动，如实标 thin。
            return EvenTailResult(before, before, emptyList(), TailStatus.THIN)
        }

        plan.forEach { donorIdx ->
            val donor = pages[donorIdx]
            val line = donor.paraIds.removeAt(donor.paraIds.lastIndex)
            last.paraIds.add(0, line)
        }
        val after = last.fill.linesUsed
        val status = if (after >= threshold) TailStatus.BALANCED else TailStatus.THIN
        return EvenTailResult(before, after, plan, status)
    }
}
