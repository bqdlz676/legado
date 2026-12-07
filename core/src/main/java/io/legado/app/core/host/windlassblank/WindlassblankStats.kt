package io.legado.app.core.host.windlassblank

/**
 * 兜底聚合宿主：统计六种情形各自条数与回收比例。
 * 口径取舍：未回收只计空矿硐一类；其余清洗分支均计入回收，便于评估残误可否入注记。
 */
class WindlassblankStats {

    /**
     * 汇总入口：遍历兜底结果，按情形码累加计数，并区分回收与未回收。
     * 空清单口径：返回全零统计，不抛异常。
     */
    fun summarize(outcomes: List<BlankOutcome>): BlankStats {
        var total = 0
        var recovered = 0
        var unrecovered = 0
        var empty = 0
        var zeroDiameter = 0
        var negativeDepth = 0
        var allNan = 0
        var overLimit = 0
        var underLimit = 0

        for (outcome in outcomes) {
            total += 1
            if (outcome.recovered) {
                recovered += 1
            } else {
                unrecovered += 1
            }
            // 按情形码分别计数；一条结果只进一个分支
            when (outcome.caseCode) {
                BlankCases.EMPTY_SHAFT -> empty += 1
                BlankCases.ZERO_DIAMETER -> zeroDiameter += 1
                BlankCases.NEGATIVE_DEPTH -> negativeDepth += 1
                BlankCases.ALL_NAN -> allNan += 1
                BlankCases.OVER_LIMIT -> overLimit += 1
                BlankCases.UNDER_LIMIT -> underLimit += 1
            }
        }

        return BlankStats(
            total = total,
            recoveredCount = recovered,
            unrecoveredCount = unrecovered,
            emptyCount = empty,
            zeroDiameterCount = zeroDiameter,
            negativeDepthCount = negativeDepth,
            allNanCount = allNan,
            overLimitCount = overLimit,
            underLimitCount = underLimit
        )
    }

    /**
     * 单条便捷汇总：注记页只落一条兜底时直接取统计对象。
     */
    fun summarizeOne(outcome: BlankOutcome): BlankStats {
        return summarize(listOf(outcome))
    }

    /**
     * 空清单兜底：与 summarize(emptyList()) 等价，显式表达"无兜底条目"。
     */
    fun empty(): BlankStats {
        return summarize(emptyList())
    }

    /**
     * 回收比例：回收条目占总条目比例，0 到 1；无条目时为零，禁止除零。
     */
    fun recoveredRate(stats: BlankStats): Double {
        return if (stats.total > 0) stats.recoveredCount.toDouble() / stats.total else 0.0
    }

    /**
     * 最常见兜底情形：取计数最高的情形名；并列时按情形码先后取先出现者，全无条目返回空串。
     */
    fun dominantCaseLabel(stats: BlankStats): String {
        val pairs = listOf(
            BlankCases.EMPTY_SHAFT to stats.emptyCount,
            BlankCases.ZERO_DIAMETER to stats.zeroDiameterCount,
            BlankCases.NEGATIVE_DEPTH to stats.negativeDepthCount,
            BlankCases.ALL_NAN to stats.allNanCount,
            BlankCases.OVER_LIMIT to stats.overLimitCount,
            BlankCases.UNDER_LIMIT to stats.underLimitCount
        )
        val best = pairs.maxWithOrNull(compareByDescending { it.second })
        return if (best == null || best.second == 0) "" else BlankCases.labelOf(best.first)
    }
}
