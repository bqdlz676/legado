package io.legado.app.core.a2.chlen2

/**
 * chlen2 统计画像只读快照：分章轮次、段落 / 章节计数、超重与残章合并计数、三态分桶。
 *
 * 为什么用不可变快照：分章方案可能被上层反复重算，直接暴露可变字段会让下游读到半更新
 * 状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param splitCalls 分章方案次数
 * @param paragraphCount 累计入账段落数
 * @param chapterCount 累计成章数
 * @param oversizedCount 累计超重章数
 * @param mergedRemainderCount 累计残章 / 短章合并次数
 * @param assumedCount 推定态方案数（短章合并收口）
 * @param clampedCount 钳制态方案数（超重章）
 * @param invalidCount 非法态方案数
 */
data class ChLen2Stats2(
    val rounds: Int,
    val splitCalls: Int,
    val paragraphCount: Int,
    val chapterCount: Int,
    val oversizedCount: Int,
    val mergedRemainderCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: ChLen2Stats2 = ChLen2Stats2(0, 0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：分章回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；权重装章 / 边界回退 / 最短章合并归 [ChLenKernel2]。
 */
class ChLen2Stats2Recorder {

    private var rounds = 0
    private var split = 0
    private var paragraphs = 0
    private var chapters = 0
    private var oversized = 0
    private var merged = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    private fun bump(mark: ChLen2Probe2) {
        when (mark) {
            ChLen2Probe2.ASSUMED -> assumed++
            ChLen2Probe2.CLAMPED -> clamped++
            ChLen2Probe2.INVALID -> invalid++
            ChLen2Probe2.PLAIN -> Unit
        }
    }

    /** 上报一次分章方案回执。 */
    fun recordPlan(plan: ChLen2Plan2) {
        rounds++
        split++
        paragraphs += plan.chapters.sumOf { it.paragraphCount }
        chapters += plan.chapters.size
        oversized += plan.oversizedCount
        merged += plan.mergedRemainderCount
        bump(plan.mark)
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): ChLen2Stats2 = ChLen2Stats2(
        rounds = rounds,
        splitCalls = split,
        paragraphCount = paragraphs,
        chapterCount = chapters,
        oversizedCount = oversized,
        mergedRemainderCount = merged,
        assumedCount = assumed,
        clampedCount = clamped,
        invalidCount = invalid,
    )
}
