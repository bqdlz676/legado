package io.legado.app.core.host.winchform

import kotlin.math.max
import kotlin.math.min

/**
 * 形制聚合宿主：统计转数、耗时、提水量、出力比的极值与均值。
 * 口径取舍：无效条目只计入 invalidCount，不摊进有效极值与均值，避免残误把均值拉偏。
 */
class WinchformStats {

    /**
     * 汇总入口：遍历形制结果清单，有效条目累加转数、耗时、提水量与出力比。
     * 空清单口径：返回全零统计，极值与均值为 0.0，不抛异常。
     */
    fun summarize(results: List<FormResult>): FormStats {
        var total = 0
        var valid = 0
        var invalid = 0
        var turnsSum = 0.0
        var timeSum = 0.0
        var volumeSum = 0.0
        var leverageSum = 0.0
        var minTurns = 0.0
        var maxTurns = 0.0
        var minTime = 0.0
        var maxTime = 0.0
        var minDepth = 0.0
        var maxDepth = 0.0

        for (result in results) {
            total += 1
            if (!result.isOk) {
                // 无效条目：只计次，派生量不参与极值与均值
                invalid += 1
                continue
            }
            valid += 1
            turnsSum += result.turns
            timeSum += result.liftTimeSeconds
            volumeSum += result.volumePerTurnL
            leverageSum += result.leverageRatio
            // 极值首条直接赋值，之后逐段比较；避免用 0 初始化把合法小值误判成极小值
            minTurns = if (valid == 1) result.turns else min(minTurns, result.turns)
            maxTurns = if (valid == 1) result.turns else max(maxTurns, result.turns)
            minTime = if (valid == 1) result.liftTimeSeconds else min(minTime, result.liftTimeSeconds)
            maxTime = if (valid == 1) result.liftTimeSeconds else max(maxTime, result.liftTimeSeconds)
            minDepth = if (valid == 1) result.input.wellDepth else min(minDepth, result.input.wellDepth)
            maxDepth = if (valid == 1) result.input.wellDepth else max(maxDepth, result.input.wellDepth)
        }

        // 各均值以有效条目数为分母；分母为零返回 0.0，禁止除零
        val averageTurns = if (valid > 0) turnsSum / valid else 0.0
        val averageTime = if (valid > 0) timeSum / valid else 0.0
        val averageVolume = if (valid > 0) volumeSum / valid else 0.0
        val averageLeverage = if (valid > 0) leverageSum / valid else 0.0
        // 残缺率以总条目为分母；无条目时为零
        val invalidRatio = if (total > 0) invalid.toDouble() / total else 0.0
        val depthRangeText = if (valid == 0) "无有效井深" else "$minDepth–$maxDepth 米"

        return FormStats(
            total = total,
            validCount = valid,
            invalidCount = invalid,
            minTurns = minTurns,
            maxTurns = maxTurns,
            averageTurns = averageTurns,
            minTimeSeconds = minTime,
            maxTimeSeconds = maxTime,
            averageTimeSeconds = averageTime,
            averageVolumePerTurnL = averageVolume,
            averageLeverage = averageLeverage,
            invalidRatio = invalidRatio,
            depthRangeText = depthRangeText
        )
    }

    /**
     * 单条便捷汇总：注记页只落一则形制时直接取统计对象。
     */
    fun summarizeOne(result: FormResult): FormStats {
        return summarize(listOf(result))
    }

    /**
     * 空清单兜底：与 summarize(emptyList()) 等价，显式表达"无形制可汇总"。
     */
    fun empty(): FormStats {
        return summarize(emptyList())
    }

    /**
     * 有效条目数：总数减无效数，供比例计算与表单前置判断复用。
     */
    fun validCount(stats: FormStats): Int {
        return stats.total - stats.invalidCount
    }

    /**
     * 平均出力比档位：复用 Host 的三档口径；无有效条目时返回"比值不明"。
     */
    fun averageBand(stats: FormStats, host: WinchformHost): String {
        if (validCount(stats) <= 0) return "比值不明"
        return host.leverageBand(stats.averageLeverage)
    }

    /**
     * 是否以省力形制为主：平均出力比达到适中档以上视为省力倾向。
     * 口径：以有效条目为分母；无有效条目时返回假，避免空清单误判为省力。
     */
    fun isLeverageFavored(stats: FormStats, host: WinchformHost): Boolean {
        if (validCount(stats) <= 0) return false
        return host.leverageBand(stats.averageLeverage) == "省力"
    }

    /**
     * 提水耗时档位：按平均耗时归入快、中、慢三档写法，阈值取 20 秒与 60 秒。
     * 无有效条目时返回"耗时不明"。
     */
    fun timeBand(stats: FormStats): String {
        if (validCount(stats) <= 0) return "耗时不明"
        return when {
            stats.averageTimeSeconds <= 20.0 -> "轻快"
            stats.averageTimeSeconds <= 60.0 -> "适中"
            else -> "费时"
        }
    }

    /**
     * 有效形制一句话：区间加平均转数与耗时，供注记列表直接落一行。
     */
    fun validFormText(stats: FormStats): String {
        if (validCount(stats) <= 0) return "无有效形制"
        return "井深 ${stats.depthRangeText}，均 %.1f 转，均耗时 %.1f 秒".format(
            stats.averageTurns,
            stats.averageTimeSeconds
        )
    }

    /**
     * 残缺条目占比人读写法：无总条目时返回"无条目"。
     */
    fun invalidText(stats: FormStats): String {
        if (stats.total == 0) return "无条目"
        return "残误 ${stats.invalidCount} 条，占比 %.1f%%".format(stats.invalidRatio * 100.0)
    }

    /**
     * 单转提水量是否充足：均值达到满桶容量的三分之一视为单转出水量尚可。
     * 口径：满桶容量常量在 Model 中，此处只做比较，不另造阈值。
     */
    fun hasAdequateVolume(stats: FormStats): Boolean {
        if (validCount(stats) <= 0) return false
        return stats.averageVolumePerTurnL >= WinchformConstants.BUCKET_CAPACITY_L / 3.0
    }
}
