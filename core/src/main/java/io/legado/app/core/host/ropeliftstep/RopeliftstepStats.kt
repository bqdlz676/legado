package io.legado.app.core.host.ropeliftstep

import kotlin.math.max
import kotlin.math.min

/**
 * 分阶聚合宿主：统计各阶条数、抵界数、无效数、吊重极值与两类比例。
 * 口径取舍：无效条目只计入 invalidCount，不摊进任何一阶，避免残误把下桶阶计数撑大。
 */
class RopeliftstepStats {

    /**
     * 汇总入口：遍历落阶结果清单，按阶别累加计数，有效条目另记吊重极值与均值。
     * 空清单口径：返回全零统计，极值与均值为 0.0，不抛异常。
     */
    fun summarize(results: List<StepResult>): StepStats {
        var total = 0
        var lowerBucket = 0
        var immerse = 0
        var hoistStart = 0
        var crankUp = 0
        var discharge = 0
        var boundary = 0
        var invalid = 0
        var validCount = 0
        var loadSum = 0.0
        var minLoad = 0.0
        var maxLoad = 0.0

        for (result in results) {
            total += 1
            if (!result.isOk) {
                // 无效条目：只计次，不进阶别计数，吊重也不参与极值与均值
                invalid += 1
                continue
            }
            // 有效条目：按阶别累加；同一结果只进一个分支
            when (result.step) {
                LiftStep.LOWER_BUCKET -> lowerBucket += 1
                LiftStep.IMMERSE -> immerse += 1
                LiftStep.HOIST_START -> hoistStart += 1
                LiftStep.CRANK_UP -> crankUp += 1
                LiftStep.DISCHARGE -> discharge += 1
            }
            if (result.isBoundary) {
                boundary += 1
            }
            validCount += 1
            loadSum += result.loadKg
            // 极值首条直接赋值，之后逐段比较；避免用 0 初始化把合法小值误判成极小值
            minLoad = if (validCount == 1) result.loadKg else min(minLoad, result.loadKg)
            maxLoad = if (validCount == 1) result.loadKg else max(maxLoad, result.loadKg)
        }

        // 均值以有效条目数为分母；分母为零返回 0.0，禁止除零
        val averageLoad = if (validCount > 0) loadSum / validCount else 0.0
        // 抵界率以有效条目为分母；无效条目不参与抵界口径
        val boundaryRatio = if (validCount > 0) boundary.toDouble() / validCount else 0.0
        // 残缺率以总条目为分母；无条目时为零
        val invalidRatio = if (total > 0) invalid.toDouble() / total else 0.0
        val loadRangeText = if (validCount == 0) "无有效吊重" else "$minLoad–$maxLoad 千克"

        return StepStats(
            total = total,
            lowerBucketCount = lowerBucket,
            immerseCount = immerse,
            hoistStartCount = hoistStart,
            crankUpCount = crankUp,
            dischargeCount = discharge,
            boundaryCount = boundary,
            invalidCount = invalid,
            minLoadKg = minLoad,
            maxLoadKg = maxLoad,
            averageLoadKg = averageLoad,
            boundaryRatio = boundaryRatio,
            invalidRatio = invalidRatio,
            loadRangeText = loadRangeText
        )
    }

    /**
     * 单条便捷汇总：注记页只落一段时直接取统计对象。
     */
    fun summarizeOne(result: StepResult): StepStats {
        return summarize(listOf(result))
    }

    /**
     * 空清单兜底：与 summarize(emptyList()) 等价，显式表达"无段可分阶"。
     */
    fun empty(): StepStats {
        return summarize(emptyList())
    }

    /**
     * 主导阶：取条数最多的有效阶；并列时按阶序取先者，全无有效条目返回空串。
     */
    fun dominantStep(stats: StepStats): String {
        val pairs = listOf(
            LiftStep.LOWER_BUCKET to stats.lowerBucketCount,
            LiftStep.IMMERSE to stats.immerseCount,
            LiftStep.HOIST_START to stats.hoistStartCount,
            LiftStep.CRANK_UP to stats.crankUpCount,
            LiftStep.DISCHARGE to stats.dischargeCount
        )
        val best = pairs.maxWithOrNull(compareBy({ it.second }, { it.first.order }))
        return if (best == null || best.second == 0) "" else best.first.label
    }

    /**
     * 分布一行摘要：各阶条数按阶序拼成"下桶 x、入水 y"写法，供注记列表展示。
     */
    fun distributionText(stats: StepStats): String {
        return "下桶 ${stats.lowerBucketCount}、入水 ${stats.immerseCount}、起吊 ${stats.hoistStartCount}、" +
            "摇升 ${stats.crankUpCount}、卸水 ${stats.dischargeCount}"
    }

    /**
     * 有效条目数：总数减无效数，供比例计算与表单前置判断复用。
     */
    fun validCount(stats: StepStats): Int {
        return stats.total - stats.invalidCount
    }

    /**
     * 是否以轻阶为主导：下桶与入水合计超过有效条目半数。
     * 口径：以有效条目为分母；无有效条目时返回假，避免空清单误判为轻阶。
     */
    fun isLightDominated(stats: StepStats): Boolean {
        val valid = validCount(stats)
        if (valid <= 0) return false
        val lightTotal = stats.lowerBucketCount + stats.immerseCount
        return lightTotal * 2 > valid
    }

    /**
     * 吊重档位：按平均吊重归入轻、中、重三档写法，阈值与五阶边界保持一致。
     * 无有效条目时返回"吊重不明"。
     */
    fun loadBand(stats: StepStats): String {
        if (validCount(stats) <= 0) return "吊重不明"
        return when {
            stats.averageLoadKg <= 5.0 -> "轻"
            stats.averageLoadKg <= 30.0 -> "中"
            else -> "重"
        }
    }

    /**
     * 有效吊重一句话：区间加平均吊重，供注记列表直接落一行。
     */
    fun validLoadText(stats: StepStats): String {
        if (validCount(stats) <= 0) return "无有效吊重"
        return "区间 ${stats.loadRangeText}，均重 %.2f 千克".format(stats.averageLoadKg)
    }
}
