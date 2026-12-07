package io.legado.app.core.host.candlestep

/**
 * 烛焰分阶聚合：累计条数、合法率、各阶计数、主导阶位与平均高度。
 * 为什么可变状态只放在 Stats：Host 无状态可重入，阶位分布单独收口，便于回放与测试对账。
 */
class CandleStepStats {

    private var total: Int = 0
    private var valid: Int = 0
    private var invalid: Int = 0
    private var heightSum: Double = 0.0
    private val levelTally: IntArray = IntArray(CandleStepModel.LEVEL_NAMES.size)

    /** 记录一条阶位结果；非法条目只进非法计数，不进阶位分布。 */
    fun record(model: CandleStepModel) {
        total += 1
        if (model.isValid) {
            valid += 1
            levelTally[model.levelIndex] += 1
            heightSum += model.height
        } else {
            invalid += 1
        }
    }

    /** 指定阶位计数：供测试按阶名序号断言落阶分布。 */
    fun levelCount(index: Int): Int =
        if (index in levelTally.indices) levelTally[index] else 0

    /** 非法条目总数：与 valid 互补，供测试断言失败占比。 */
    fun invalidCount(): Int = invalid

    /**
     * 主导阶位：计数最高的阶序号；无合法条目返回 -1。
     * 并列时取序号较小者，保证快照结果稳定可复现。
     */
    fun dominantLevelIndex(): Int {
        if (valid == 0) return -1
        var best = 0
        for (i in levelTally.indices) {
            if (levelTally[i] > levelTally[best]) best = i
        }
        return best
    }

    /** 高于指定阶位的条目数：供档位进阶率统计复用。 */
    fun levelsAbove(index: Int): Int {
        var sum = 0
        for (i in (index + 1) until levelTally.size) sum += levelTally[i]
        return sum
    }

    /** 各阶计数按阶名导出：Map<阶名, 计数>，供文案层直接消费，不暴露内部数组。 */
    fun distributionByLabel(): Map<String, Int> =
        CandleStepModel.LEVEL_NAMES.indices.associate { i ->
            CandleStepModel.LEVEL_NAMES[i] to levelTally[i]
        }

    /** 高阶（焰+炬）占合法条目比例：刻画火势偏强程度；无合法条目返回 0。 */
    fun highLevelShare(): Double {
        if (valid == 0) return 0.0
        val high = levelCount(3) + levelCount(4)
        return high.toDouble() / valid
    }

    /** 干净条目数：= valid，供空态对照断言，避免外部再做减法。 */
    fun cleanCount(): Int = valid

    /** 聚合是否为空：初始态判读，供空态测试与懒加载判断。 */
    fun isEmpty(): Boolean = total == 0

    /** 炬阶条目数：最高档计数，供火势峰值统计复用。 */
    fun torchCount(): Int = levelCount(4)

    /** 穗阶条目数：最低档计数，供初起火势统计复用。 */
    fun spurCount(): Int = levelCount(0)

    /** 非法率：= 1 - 合法率，供脏数据占比展示；空聚合返回 0。 */
    fun invalidRate(): Double = if (total == 0) 0.0 else invalid.toDouble() / total

    /** 苗阶及以上条目数：去掉穗、芯两档，刻画已成形火势规模。 */
    fun aboveSeedlingCount(): Int = levelsAbove(1)

    /** 芯阶及以上条目数：去掉穗档，刻画已脱离初起阶段的火势规模。 */
    fun aboveCoreCount(): Int = levelsAbove(0)

    /** 快照：导出只读数据类；空聚合时平均高度为 NaN、主导阶为 -1。 */
    fun snapshot(): Snapshot = Snapshot(
        total = total,
        valid = valid,
        invalid = invalid,
        perLevel = levelTally.toList(),
        dominantLevelIndex = dominantLevelIndex(),
        avgHeight = if (valid == 0) Double.NaN else heightSum / valid,
        validRate = if (total == 0) 0.0 else valid.toDouble() / total
    )

    /** 聚合快照：阶位分布用 List 拷贝，外部改不回内部数组。 */
    data class Snapshot(
        val total: Int,
        val valid: Int,
        val invalid: Int,
        val perLevel: List<Int>,
        val dominantLevelIndex: Int,
        val avgHeight: Double,
        val validRate: Double
    ) {
        companion object {
            /** 空聚合：供初始态与测试占位，计数全零、分布全空，不抛空指针。 */
            val Empty: Snapshot = Snapshot(
                total = 0,
                valid = 0,
                invalid = 0,
                perLevel = List(CandleStepModel.LEVEL_NAMES.size) { 0 },
                dominantLevelIndex = -1,
                avgHeight = Double.NaN,
                validRate = 0.0
            )
        }
    }
}
