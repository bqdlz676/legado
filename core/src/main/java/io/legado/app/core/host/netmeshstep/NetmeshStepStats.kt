package io.legado.app.core.host.netmeshstep

/**
 * 分阶统计快照：聚合历次落阶结果，按五阶计数并记录边界命中次数。
 * 统计件为不可变 data class，不手写 equals/hashCode；Empty 供空态兜底。
 */
data class StepStats(
    val assignedCount: Int,
    val lastStageIndex: Int,
    val boundaryHitCount: Int,
    /** 五阶各自命中次数，下标与 StepStage.index 对齐。 */
    val stageCounts: List<Int>
) {

    /** 快照自洽：不可变值直接返回自身。 */
    fun snapshot(): StepStats = this

    companion object {
        /** 空态基线：全零计数，禁止返回 null。 */
        val Empty: StepStats = StepStats(0, -1, 0, List(StepStage.values().size) { 0 })
    }
}

/** 分阶聚合器：逐次记录落阶画像，累计各档计数与边界命中。 */
class StepStatsAccumulator {

    private var assignedCount: Int = 0
    private var lastStageIndex: Int = -1
    private var boundaryHitCount: Int = 0
    private val stageCounts: IntArray = IntArray(StepStage.values().size)

    /** 记录一次成功落阶；失败落阶不入统计，避免污染档位分布。 */
    fun record(profile: StageProfile) {
        stageCounts[profile.stage.index] += 1
        lastStageIndex = profile.stage.index
        boundaryHitCount += if (profile.onLowerBoundary) 1 else 0
        assignedCount += 1
    }

    /** 取当前快照：stageCounts 复制为不可变 List，防止外部改写内部数组。 */
    fun snapshot(): StepStats = StepStats(
        assignedCount = assignedCount,
        lastStageIndex = lastStageIndex,
        boundaryHitCount = boundaryHitCount,
        stageCounts = stageCounts.toList()
    )

    /** 是否尚无有效落阶：等价于计数为零。 */
    fun isEmpty(): Boolean = assignedCount == 0

    /** 边界命中率：无记录时记零，避免除零。 */
    fun boundaryHitRatio(): Double = if (assignedCount > 0) {
        boundaryHitCount.toDouble() / assignedCount
    } else {
        0.0
    }

    /** 指定阶命中次数：下标越界或未命中返回零，供档位分布核对。 */
    fun countAt(stage: StepStage): Int = stageCounts.getOrElse(stage.index) { 0 }

    /** 最热档位：无记录返回 null；并列时取阶号靠前者，结果稳定。 */
    fun mostFrequentStage(): StepStage? {
        if (assignedCount == 0) return null
        val maxCount = stageCounts.maxOrNull() ?: 0
        return StepStage.values().firstOrNull { stageCounts[it.index] == maxCount }
    }

    /** 各档占比列表：与阶号对齐，总和为一，空记录全零。 */
    fun stageRatios(): List<Double> {
        if (assignedCount == 0) return List(stageCounts.size) { 0.0 }
        return stageCounts.map { it.toDouble() / assignedCount }
    }

    /** 工序连续性：相邻阶是否都有命中，用于判断一批网身是否跨完整工序。 */
    fun hasContinuousChain(): Boolean {
        var hit = 0
        for (count in stageCounts) {
            if (count > 0) hit += 1
        }
        return hit >= 2
    }

    /** 细作命中数：络线与起头两阶合计，供细工量盘点。 */
    fun fineWorkCount(): Int = countAt(StepStage.SPOOL) + countAt(StepStage.START)

    /** 粗作命中数：上纲与装坠两阶合计，供粗工量盘点。 */
    fun coarseWorkCount(): Int = countAt(StepStage.HEADROPE) + countAt(StepStage.SINKER)

    /** 工序跨度：命中阶号的最大差，跨度越大说明批次覆盖工序越宽。 */
    fun stageSpan(): Int {
        val hit = StepStage.values().filter { stageCounts[it.index] > 0 }
        if (hit.isEmpty()) return 0
        return hit.last().index - hit.first().index
    }

    /** 档位均衡度：命中档位越多越均衡，单档集中则均衡度低。 */
    fun balanceScore(): Double {
        val active = stageCounts.count { it > 0 }
        return if (assignedCount == 0) 0.0 else active.toDouble() / StepStage.values().size
    }

    /** 最近落阶标签：直接返回中文阶名，供卡片标题展示。 */
    fun lastStageLabel(): String = lastStageLabelOf(lastStageIndex)

    /** 细作占比：细作命中数除以总数，空记录记零。 */
    fun fineWorkRatio(): Double =
        if (assignedCount > 0) fineWorkCount().toDouble() / assignedCount else 0.0

    /** 粗作占比：粗作命中数除以总数，与细作占比对照看工序结构。 */
    fun coarseWorkRatio(): Double =
        if (assignedCount > 0) coarseWorkCount().toDouble() / assignedCount else 0.0

    /** 命中档位数：出现过命中的阶数，供档位覆盖度核对。 */
    fun activeKinds(): Int = stageCounts.count { it > 0 }

    /** 工序链长：相邻连续命中的最大段长，衡量工序衔接是否紧凑。 */
    fun chainLength(): Int {
        var best = 0
        var current = 0
        for (count in stageCounts) {
            current = if (count > 0) current + 1 else 0
            if (current > best) best = current
        }
        return best
    }

    /** 工序标签清单：五阶中文名按序拼接，供表头一次展开。 */
    fun stageLabelList(): String = StepStage.values().joinToString("→") { it.label }

    private fun lastStageLabelOf(index: Int): String =
        StepStage.values().firstOrNull { it.index == index }?.label ?: "未定阶"
}
