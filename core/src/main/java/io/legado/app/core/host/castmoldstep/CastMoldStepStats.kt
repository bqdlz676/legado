package io.legado.app.core.host.castmoldstep

import kotlin.math.max
import kotlin.math.min

/**
 * 范铸分阶批量统计：汇总各工序在制坯件数量与壁厚水平。
 *
 * 为什么分布按固定阶次输出：工序牌要按制范→熔铁→浇铸→清砂→磨口的
 * 流转顺序张贴，按字典序或插入序都会打乱排产对照。
 * 适用条件：入参列表可为空；空列表返回零值统计，不抛异常。
 */
data class CastMoldStepStats(
    val totalCount: Int,              // 条目总数（含未入阶）
    val classifiedCount: Int,         // 成功入阶条数
    val unclassifiedCount: Int,       // 未入阶条数
    val averageThickness: Double,      // 已入阶壁厚均值
    val minThickness: Double,         // 已入阶最薄壁厚
    val maxThickness: Double,         // 已入阶最厚壁厚
    val totalWorkload: Double,         // 已入阶负荷系数合计
    val distribution: Map<Int, Int>    // 阶次 → 件数，按工序次序落键
) {
    /** 入阶率：0–1；无条目时为 0，避免除零。 */
    val classifyRatio: Double
        get() = if (totalCount == 0) 0.0 else classifiedCount.toDouble() / totalCount
}

/**
 * 统计装配器：遍历一次完成计数、均值与分布，避免重复扫描列表。
 */
object CastMoldStepStatsBuilder {

    /**
     * 汇总一批分阶注记。
     * 未入阶条目不计入壁厚均值，否则负壁厚或 NaN 会拉偏均值口径。
     */
    fun build(items: List<CastMoldStepModel>): CastMoldStepStats {
        var classified = 0
        var unclassified = 0
        var sumThickness = 0.0
        var sumWorkload = 0.0
        var minThickness = Double.POSITIVE_INFINITY
        var maxThickness = Double.NEGATIVE_INFINITY
        val distribution = LinkedHashMap<Int, Int>()

        // 先把五阶键按固定次序铺好，空阶也显示 0，便于工序牌逐行对照。
        for (id in CastMoldStepHost.orderedStepIds()) {
            distribution[id] = 0
        }

        for (item in items) {
            if (item.isClassified) {
                classified += 1
                sumThickness += item.wallThickness
                sumWorkload += item.workload
                minThickness = min(minThickness, item.wallThickness)
                maxThickness = max(maxThickness, item.wallThickness)
                distribution[item.stepId] = (distribution[item.stepId] ?: 0) + 1
            } else {
                unclassified += 1
            }
        }

        val average = if (classified == 0) 0.0 else sumThickness / classified
        val thin = if (classified == 0) 0.0 else minThickness
        val thick = if (classified == 0) 0.0 else maxThickness
        return CastMoldStepStats(
            totalCount = items.size,
            classifiedCount = classified,
            unclassifiedCount = unclassified,
            averageThickness = average,
            minThickness = thin,
            maxThickness = thick,
            totalWorkload = sumWorkload,
            distribution = distribution
        )
    }

    /** 取某一阶件数；阶次非法返回 0，不给调用方留空指针。 */
    fun countOf(stats: CastMoldStepStats, stepId: Int): Int =
        stats.distribution[stepId] ?: 0

    /** 末道工序件数：磨口阶在制量，供收尾排产对照。 */
    fun countFinalStage(stats: CastMoldStepStats): Int =
        countOf(stats, CastMoldStepHost.STEP_GRINDING)

    /** 未入阶原因计数：错误码 → 条数，供料单排查。 */
    fun countByError(items: List<CastMoldStepModel>): Map<Int, Int> {
        val bag = HashMap<Int, Int>()
        for (item in items) {
            if (!item.isClassified) {
                bag[item.errorCode] = (bag[item.errorCode] ?: 0) + 1
            }
        }
        return bag
    }

    /** 后段工序件数：清砂与磨口合计，供收尾产能对照。 */
    fun countLateStage(items: List<CastMoldStepModel>): Int =
        items.count { it.isClassified && it.isLateStage }

    /** 已入阶平均负荷系数：排产工时折算口径，无有效条目返回 0。 */
    fun averageWorkload(items: List<CastMoldStepModel>): Double {
        val valid = items.filter { it.isClassified }
        if (valid.isEmpty()) return 0.0
        return valid.sumOf { it.workload } / valid.size
    }

    /** 壁厚极差：最厚减最薄，无有效条目返回 0。 */
    fun thicknessSpan(items: List<CastMoldStepModel>): Double {
        val valid = items.filter { it.isClassified }
        if (valid.isEmpty()) return 0.0
        val thin = valid.minOf { it.wallThickness }
        val thick = valid.maxOf { it.wallThickness }
        return thick - thin
    }
}
