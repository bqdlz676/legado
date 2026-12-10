package io.legado.app.core.host.jadepolishform

/**
 * 坯料形制汇总 Stats。
 * 为什么单独成件：单件测算在 Host，批次均值/极值/总去料量在此聚合，
 * 职责分开后 Host 保持无状态，Stats 只吃 Result 列表。
 * 适用条件：入参为 Result 列表，空列表返回全零确定对象，不抛异常、不给 null。
 */

/** 批次汇总结果：计数、成器率与工时均值、成器率极值、总去料量。 */
data class JadepolishformSummary(
    val count: Int,
    val okCount: Int,
    val avgYieldRate: Double,
    val avgWorkHours: Double,
    val minYieldRate: Double,
    val maxYieldRate: Double,
    val totalRemovableMm3: Double
)

/** 汇总执行器：只统计 ok 的件，失败件计入 count 但不进均值，避免零值拉低结果。 */
class JadepolishformStats {

    /**
     * 汇总一批测算结果。
     * 空态兜底：无成功件时各项记零；均值分母只用成功件数，杜绝除零。
     */
    fun summarize(results: List<JadepolishformResult>): JadepolishformSummary {
        val ok = results.filter { it.ok }
        // 空态直接返回全零确定对象，不访问空列表的极值
        if (ok.isEmpty()) {
            return JadepolishformSummary(
                count = results.size,
                okCount = 0,
                avgYieldRate = 0.0,
                avgWorkHours = 0.0,
                minYieldRate = 0.0,
                maxYieldRate = 0.0,
                totalRemovableMm3 = 0.0
            )
        }

        val avgYield = ok.sumOf { it.yieldRate } / ok.size
        val avgHours = ok.sumOf { it.workHours } / ok.size
        // 极值从成功件里取；列表非空已由上方分支保证，首元素可安全访问
        val minYield = ok.minOf { it.yieldRate }
        val maxYield = ok.maxOf { it.yieldRate }
        val totalRemovable = ok.sumOf { it.removableVolumeMm3 }

        return JadepolishformSummary(
            count = results.size,
            okCount = ok.size,
            avgYieldRate = avgYield,
            avgWorkHours = avgHours,
            minYieldRate = minYield,
            maxYieldRate = maxYield,
            totalRemovableMm3 = totalRemovable
        )
    }

    /** 成功件占比：供上层判断批次合格率；无件时记零，分母先判空。 */
    fun successRatio(results: List<JadepolishformResult>): Double {
        if (results.isEmpty()) return 0.0
        val ok = results.count { it.ok }
        return ok.toDouble() / results.size
    }

    /** 成器率中位数：比均值更能抵抗极端料拉偏；无成功件记零。 */
    fun medianYield(results: List<JadepolishformResult>): Double {
        val ok = results.filter { it.ok }.map { it.yieldRate }
        return median(ok)
    }

    /** 工时中位数：反映批次典型琢磨工时，不受单件长工偶发影响。 */
    fun medianWorkHours(results: List<JadepolishformResult>): Double {
        val ok = results.filter { it.ok }.map { it.workHours }
        return median(ok)
    }

    /** 成器率极差：最高减最低，衡量批次料质整齐度；无成功件记零。 */
    fun yieldSpread(results: List<JadepolishformResult>): Double {
        val ok = results.filter { it.ok }
        if (ok.isEmpty()) return 0.0
        return ok.maxOf { it.yieldRate } - ok.minOf { it.yieldRate }
    }

    /** 初始坯料总体积：汇总一批料的下料总量，只计成功件。 */
    fun totalInitialVolume(results: List<JadepolishformResult>): Double =
        results.filter { it.ok }.sumOf { it.initialVolumeMm3 }

    /** 平均去料量：单件平均磨除体积，辅助估算磨料消耗；无成功件记零。 */
    fun averageRemovable(results: List<JadepolishformResult>): Double {
        val ok = results.filter { it.ok }
        if (ok.isEmpty()) return 0.0
        return ok.sumOf { it.removableVolumeMm3 } / ok.size
    }

    /** 中位数私有实现：偶数件取中间两值平均；空列表记零，杜绝越界。 */
    private fun median(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid]
        else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    /** 按错误码分组计数：定位批次主要兜底原因；成功件归入码 0。 */
    fun countByError(results: List<JadepolishformResult>): Map<Int, Int> =
        results.groupingBy { it.errorCode }.eachCount()

    /** 失败件清单：返回所有未通过测算的结果，供上层返修重算。 */
    fun failedResults(results: List<JadepolishformResult>): List<JadepolishformResult> =
        results.filter { !it.ok }

    /** 最长工时：批次中最费工一件的工时；无成功件记零。 */
    fun maxWorkHours(results: List<JadepolishformResult>): Double {
        val ok = results.filter { it.ok }
        if (ok.isEmpty()) return 0.0
        return ok.maxOf { it.workHours }
    }

    /** 最短工时：批次中最省力一件的工时；无成功件记零。 */
    fun minWorkHours(results: List<JadepolishformResult>): Double {
        val ok = results.filter { it.ok }
        if (ok.isEmpty()) return 0.0
        return ok.minOf { it.workHours }
    }
}
