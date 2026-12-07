package io.legado.app.core.host.weaveblank

/**
 * Stats：汇总一批兜底结果，统计各残缺类别数量与兜底占比。
 * 口径：类别计数七类齐全，空类别记 0，保证映射可直接遍历。
 */
class WeaveBlankStats {

    private val kinds = BlankKind.values()

    /** 汇总：空列表返回全零对象，byKind 七类齐全，不含空键。 */
    fun tally(outcomes: List<BlankOutcome>): BlankTally {
        val byKind = LinkedHashMap<BlankKind, Int>()
        for (kind in kinds) {
            byKind[kind] = 0
        }
        var fallback = 0
        var normal = 0
        for (outcome in outcomes) {
            byKind[outcome.kind] = (byKind[outcome.kind] ?: 0) + 1
            if (outcome.kind == BlankKind.NORMAL) {
                normal += 1
            } else {
                fallback += 1
            }
        }
        return BlankTally(
            total = outcomes.size,
            fallbackCount = fallback,
            normalCount = normal,
            byKind = byKind
        )
    }

    /** 兜底占比：残缺条目 / 总数；空列表返回 0，避免除零。 */
    fun fallbackRatio(tally: BlankTally): Double {
        if (tally.total == 0) return 0.0
        return tally.fallbackCount.toDouble() / tally.total
    }

    /** 最频繁的残缺类别：并列时按枚举顺序靠前者胜出，规则写死保证幂等。 */
    fun dominantFallback(tally: BlankTally): BlankKind? {
        if (tally.fallbackCount == 0) return null
        var best: BlankKind? = null
        var bestCount = -1
        for (kind in kinds) {
            if (kind == BlankKind.NORMAL) continue
            val count = tally.byKind[kind] ?: 0
            if (count > bestCount) {
                bestCount = count
                best = kind
            }
        }
        return best
    }

    /** 是否全部残缺：没有一条正常样本时返回 true，供渲染层决定整体走空态底纹。 */
    fun allFallback(tally: BlankTally): Boolean {
        return tally.total > 0 && tally.normalCount == 0
    }

    /** 正常占比：正常条目 / 总数；空列表返回 0，与兜底占比互补。 */
    fun normalRatio(tally: BlankTally): Double {
        if (tally.total == 0) return 0.0
        return tally.normalCount.toDouble() / tally.total
    }

    /** 指定类别计数：空映射记 0，避免调用方取空键。 */
    fun countOf(tally: BlankTally, kind: BlankKind): Int {
        return tally.byKind[kind] ?: 0
    }

    /** 可自愈计数：能用中性值补回的残缺条目数；空采样不可自愈，单独由上层重采。 */
    fun recoverableCount(outcomes: List<BlankOutcome>): Int {
        val host = WeaveBlankHost()
        return outcomes.count { host.isRecoverable(it.kind) }
    }

    /** 最重等级：遍历各残缺类别的等级取最高；全正常返回无碍。 */
    fun worstSeverity(outcomes: List<BlankOutcome>): BlankSeverity {
        val host = WeaveBlankHost()
        var worst = BlankSeverity.NONE
        for (outcome in outcomes) {
            val severity = host.severityOf(outcome.kind)
            if (severity.weight > worst.weight) {
                worst = severity
            }
        }
        return worst
    }

    /** 兜底报告：汇总占比、最重等级与整页空态判定；兜底占比过半即整页走空态底纹。 */
    fun report(outcomes: List<BlankOutcome>): BlankReport {
        val tally = tally(outcomes)
        val ratio = fallbackRatio(tally)
        val worst = worstSeverity(outcomes)
        return BlankReport(
            total = tally.total,
            fallbackRatio = ratio,
            worstSeverity = worst,
            pageFallback = ratio >= WeaveBlankRule.PAGE_FALLBACK_RATIO
        )
    }

    /** 残缺类别清单：返回出现过的非 NORMAL 类别，供日志按类归并排查。 */
    fun fallbackKinds(tally: BlankTally): List<BlankKind> {
        return kinds.filter { it != BlankKind.NORMAL && (tally.byKind[it] ?: 0) > 0 }
    }

    /** 严重度总分：各残缺等级权重之和，值越高整批采样越不可用，供质量监控排序。 */
    fun severityScore(outcomes: List<BlankOutcome>): Int {
        val host = WeaveBlankHost()
        var score = 0
        for (outcome in outcomes) {
            score += host.severityWeight(outcome.kind)
        }
        return score
    }

    /** 可自愈占比：可补回的残缺条目 / 总数；空列表返回 0。 */
    fun recoverableRatio(outcomes: List<BlankOutcome>): Double {
        if (outcomes.isEmpty()) return 0.0
        return recoverableCount(outcomes).toDouble() / outcomes.size
    }

    /** 最少出现的残缺类别：并列时按枚举顺序靠前者胜出，规则与主类别判定一致。 */
    fun leastFrequentFallback(tally: BlankTally): BlankKind? {
        if (tally.fallbackCount == 0) return null
        var best: BlankKind? = null
        var bestCount = Int.MAX_VALUE
        for (kind in kinds) {
            if (kind == BlankKind.NORMAL) continue
            val count = tally.byKind[kind] ?: 0
            if (count in 1 until bestCount) {
                bestCount = count
                best = kind
            }
        }
        return best
    }

    /** 提示清单：把出现过的残缺类别各自打包成修复提示，供空态面板逐条列出。 */
    fun hints(tally: BlankTally): List<BlankHint> {
        val host = WeaveBlankHost()
        return fallbackKinds(tally).map { host.hintOf(it) }
    }
}
