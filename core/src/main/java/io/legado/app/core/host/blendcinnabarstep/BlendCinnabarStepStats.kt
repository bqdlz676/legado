package io.legado.app.core.host.blendcinnabarstep

/**
 * 捣硃分阶注记——累计层。
 * 职责：统计各阶停留条数、非法条数与最近落阶，供工艺台账看哪一阶积压最多。
 * 为什么按固定五阶开数组：阶序是工艺定死的，不随批次增减，数组下标即阶号。
 */

/**
 * 分阶统计摘要。
 * stageCounts 下标 1–5 对应五阶；index 0 保留不用，避免阶号与下标错位。
 */
data class BlendCinnabarStepStatsModel(
    val totalCalls: Int,
    val validCalls: Int,
    val invalidCalls: Int,
    val stageCounts: List<Int>,
    val lastStage: Int,
    val busiestStage: Int,
)

/** 分阶累计器：逐条入账，快照只读。 */
class BlendCinnabarStepStats {

    private var totalCalls: Int = 0
    private var validCalls: Int = 0
    private var invalidCalls: Int = 0
    private val stageCounts: IntArray = IntArray(STAGE_SEAL + 1)
    private var lastStage: Int = 0

    /**
     * 入账一条落阶结果。
     * 非法样不计入任何工序阶，只进 invalidCalls；这样各阶占比之和恒等于有效条数。
     */
    fun record(model: BlendCinnabarStepModel) {
        totalCalls += 1
        lastStage = model.stageIndex
        if (model.code == StepCode.OK) {
            validCalls += 1
            // 阶号 1–5 直接作下标；越界序号防御性忽略，不写数组。
            if (model.stageIndex in STAGE_GRIND..STAGE_SEAL) {
                stageCounts[model.stageIndex] += 1
            }
        } else {
            invalidCalls += 1
        }
    }

    /**
     * 取当前快照，并算出积压最多的一阶。
     * 平局取阶号较小者：先到先得，避免同一批数据因遍历顺序不同换出不同结论。
     */
    fun snapshot(): BlendCinnabarStepStatsModel {
        var busiest = 0
        var busiestCount = 0
        for (stage in STAGE_GRIND..STAGE_SEAL) {
            if (stageCounts[stage] > busiestCount) {
                busiestCount = stageCounts[stage]
                busiest = stage
            }
        }
        return BlendCinnabarStepStatsModel(
            totalCalls = totalCalls,
            validCalls = validCalls,
            invalidCalls = invalidCalls,
            stageCounts = stageCounts.toList(),
            lastStage = lastStage,
            busiestStage = busiest,
        )
    }

    /** 指定阶的停留条数，阶号越界返回 0，不给调用方留异常分支。 */
    fun countOf(stage: Int): Int {
        return if (stage in STAGE_GRIND..STAGE_SEAL) stageCounts[stage] else 0
    }

    /**
     * 指定阶的有效占比（0–1）。
     * 分母用有效条数：非法样已隔离，不摊进工序占比；无有效样时记 0，避免除零。
     */
    fun occupancyOf(stage: Int): Double {
        if (validCalls == 0) return 0.0
        return countOf(stage).toDouble() / validCalls
    }

    /** 非法样占全部入账的比例（0–1），无入账记 0。 */
    fun invalidRatio(): Double {
        if (totalCalls == 0) return 0.0
        return invalidCalls.toDouble() / totalCalls
    }

    /** 有效样占全部入账的比例（0–1），与 invalidRatio 互补，无入账记 0。 */
    fun validRatio(): Double {
        if (totalCalls == 0) return 0.0
        return validCalls.toDouble() / totalCalls
    }

    /**
     * 找出停留最少的一阶。
     * 平局取阶号较小者，与积压阶口径一致；无有效样时返回 0 哨兵。
     */
    fun leastOccupiedStage(): Int {
        if (validCalls == 0) return 0
        var least = STAGE_GRIND
        var leastCount = stageCounts[STAGE_GRIND]
        for (stage in STAGE_GRIND + 1..STAGE_SEAL) {
            if (stageCounts[stage] < leastCount) {
                leastCount = stageCounts[stage]
                least = stage
            }
        }
        return least
    }

    /** 五阶计数的只读拷贝，下标与阶号对齐，供台账逐条画柱。 */
    fun stageTally(): List<Int> = stageCounts.toList()

    /** 工序总阶数，固定五阶，供界面渲染阶次刻度。 */
    fun stageCount(): Int = STAGE_SEAL

    /** 入账总条数只读别名，供外层不取快照直接取总数。 */
    fun totalCallsCount(): Int = totalCalls

    /** 非法样条数只读别名，供异常分账卡片直接取数。 */
    fun invalidCallsCount(): Int = invalidCalls

    /** 清空累计：换一批泥料重跑前调用，防止两批阶次串账。 */
    fun reset() {
        totalCalls = 0
        validCalls = 0
        invalidCalls = 0
        stageCounts.fill(0)
        lastStage = 0
    }
}
