package io.legado.app.core.host.aditstep

import kotlin.math.max
import kotlin.math.min

/**
 * 分阶聚合宿主：统计各阶条数、抵界数、无效数、深度极值与两类比例。
 * 口径取舍：无效条目只计入 invalidCount，不摊进任何一阶，避免残误把露天阶计数撑大。
 */
class AditstepStats {

    /**
     * 汇总入口：遍历落阶结果清单，按阶别累加计数，有效条目另记深度极值与均值。
     * 空清单口径：返回全零统计，极值与均值为 0.0，不抛异常。
     */
    fun summarize(results: List<StepResult>): StepStats {
        var total = 0
        var openPit = 0
        var shallow = 0
        var inclined = 0
        var vertical = 0
        var deep = 0
        var boundary = 0
        var invalid = 0
        var validCount = 0
        var depthSum = 0.0
        var minDepth = 0.0
        var maxDepth = 0.0

        for (result in results) {
            total += 1
            if (!result.isOk) {
                // 无效条目：只计次，不进阶别计数，深度也不参与极值与均值
                invalid += 1
                continue
            }
            // 有效条目：按阶别累加；同一结果只进一个分支
            when (result.step) {
                MineStep.OPEN_PIT -> openPit += 1
                MineStep.SHALLOW_SHAFT -> shallow += 1
                MineStep.INCLINED_ADIT -> inclined += 1
                MineStep.VERTICAL_SHAFT -> vertical += 1
                MineStep.DEEP_SHAFT -> deep += 1
            }
            if (result.isBoundary) {
                boundary += 1
            }
            validCount += 1
            depthSum += result.depth
            // 极值首条直接赋值，之后逐段比较；避免用 0 初始化把负深度误判成极小值
            minDepth = if (validCount == 1) result.depth else min(minDepth, result.depth)
            maxDepth = if (validCount == 1) result.depth else max(maxDepth, result.depth)
        }

        // 均值以有效条目数为分母；分母为零返回 0.0，禁止除零
        val averageDepth = if (validCount > 0) depthSum / validCount else 0.0
        // 抵界率以有效条目为分母；无效条目不参与抵界口径
        val boundaryRatio = if (validCount > 0) boundary.toDouble() / validCount else 0.0
        // 残缺率以总条目为分母；无条目时为零
        val invalidRatio = if (total > 0) invalid.toDouble() / total else 0.0
        // 深度区间写法：无有效条目时给中性提示，不输出 NaN 区间
        val depthRangeText = if (validCount == 0) "无有效深度" else "$minDepth–$maxDepth 米"

        return StepStats(
            total = total,
            openPitCount = openPit,
            shallowCount = shallow,
            inclinedCount = inclined,
            verticalCount = vertical,
            deepCount = deep,
            boundaryCount = boundary,
            invalidCount = invalid,
            minDepth = minDepth,
            maxDepth = maxDepth,
            averageDepth = averageDepth,
            boundaryRatio = boundaryRatio,
            invalidRatio = invalidRatio,
            depthRangeText = depthRangeText
        )
    }

    /**
     * 单条便捷汇总：注记页只落一段时直接取统计对象。
     * 为什么不另写单条口径：逐条委托 summarize，单条计数与批量口径保持一致，避免两套算法漂移。
     */
    fun summarizeOne(result: StepResult): StepStats {
        return summarize(listOf(result))
    }

    /**
     * 空清单兜底：与 summarize(emptyList()) 等价，显式表达"无段可分阶"。
     * 为什么单列工厂：注记层空态可直接取零值对象，不必先拼一个空列表再走汇总。
     */
    fun empty(): StepStats {
        return summarize(emptyList())
    }

    /**
     * 主导阶：取条数最多的有效阶；并列时按阶序取浅者，全无有效条目返回空串。
     */
    fun dominantStep(stats: StepStats): String {
        val pairs = listOf(
            MineStep.OPEN_PIT to stats.openPitCount,
            MineStep.SHALLOW_SHAFT to stats.shallowCount,
            MineStep.INCLINED_ADIT to stats.inclinedCount,
            MineStep.VERTICAL_SHAFT to stats.verticalCount,
            MineStep.DEEP_SHAFT to stats.deepCount
        )
        val best = pairs.maxWithOrNull(compareBy({ it.second }, { it.first.order }))
        return if (best == null || best.second == 0) "" else best.first.label
    }

    /**
     * 分布一行摘要：各阶条数按阶序拼成"露天 x、浅井 y"写法，供注记列表展示。
     * 为什么固定按阶序拼接：列示顺序与阶表一致，阅读时深浅次序不乱。
     */
    fun distributionText(stats: StepStats): String {
        return "露天 ${stats.openPitCount}、浅井 ${stats.shallowCount}、斜巷 ${stats.inclinedCount}、竖井 ${stats.verticalCount}、深井 ${stats.deepCount}"
    }

    /**
     * 有效条目数：总数减无效数，供比例计算与表单前置判断复用。
     */
    fun validCount(stats: StepStats): Int {
        return stats.total - stats.invalidCount
    }

    /**
     * 是否以浅阶为主导：露天与浅井合计超过有效条目半数。
     * 口径：以有效条目为分母；无有效条目时返回假，避免空清单误判为浅阶。
     */
    fun isShallowDominated(stats: StepStats): Boolean {
        val valid = validCount(stats)
        if (valid <= 0) return false
        val shallowTotal = stats.openPitCount + stats.shallowCount
        return shallowTotal * 2 > valid
    }

    /**
     * 深度档位：按平均深度归入浅、中、深三档写法，阈值与五阶边界保持一致。
     * 为什么复用五阶阈值：档位只作展示分级，另立一套分界会与落阶口径漂移。
     * 无有效条目时返回"深度不明"。
     */
    fun depthBand(stats: StepStats): String {
        if (validCount(stats) <= 0) return "深度不明"
        // 档位界复用五阶枚举上界：浅部到露天阶上界，中部到斜巷阶上界，避免另立字面量漂移。
        val shallowBound = MineStep.OPEN_PIT.upperBound
        val middleBound = MineStep.INCLINED_ADIT.upperBound
        return when {
            stats.averageDepth <= shallowBound -> "浅部"
            stats.averageDepth <= middleBound -> "中部"
            else -> "深部"
        }
    }

    /**
     * 有效深度一句话：区间加平均深度，供注记列表直接落一行。
     */
    fun validDepthText(stats: StepStats): String {
        if (validCount(stats) <= 0) return "无有效深度"
        return "区间 ${stats.depthRangeText}，均深 %.2f 米".format(stats.averageDepth)
    }
}
