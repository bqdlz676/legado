package io.legado.app.core.host.sackbagblank

/**
 * 空态兜底 Stats：场景计数、兜底占比与确定性指纹。
 * 空列表返回全零确定对象；指纹只取场景与截断值，保证同输入同指纹。
 */
class SackbagBlankStats {

    /** 全场景计数骨架：七个场景先置零，缺场景也保留键位。 */
    private fun zeroCounts(): Map<BlankScenario, Int> {
        return BlankScenario.values().associateWith { 0 }
    }

    /** 计数汇总：逐条按场景累加；重复调用结果一致。 */
    fun tally(outcomes: List<BlankOutcome>): BlankTally {
        val counts = zeroCounts().toMutableMap()
        for (o in outcomes) {
            counts[o.scenario] = (counts[o.scenario] ?: 0) + 1
        }
        return BlankTally(total = outcomes.size, counts = counts)
    }

    /** 单场景计数查询：未出现返回 0。 */
    fun countOf(tally: BlankTally, scenario: BlankScenario): Int {
        return tally.counts[scenario] ?: 0
    }

    /** 兜底条目数：场景非正常的条目合计，供告警报表单独拉取。 */
    fun fallbackCount(outcomes: List<BlankOutcome>): Int {
        return outcomes.count { it.scenario != BlankScenario.NORMAL }
    }

    /** 正常率：非兜底条目占全批比例；空批记 0。 */
    fun normalRatio(outcomes: List<BlankOutcome>): Double {
        if (outcomes.isEmpty()) return 0.0
        return (outcomes.size - fallbackCount(outcomes)).toDouble() / outcomes.size.toDouble()
    }

    /**
     * 确定性指纹：场景码加五项截断值拼成字符串。
     * 为什么不含 message：说明文案可能随版本调整，指纹只锚定场景与数值，避免文案改动破坏幂等对照。
     */
    fun fingerprint(outcome: BlankOutcome): String {
        return listOf(
            outcome.scenario.code,
            outcome.areaM2.toString(),
            outcome.thicknessMm.toString(),
            outcome.windMs.toString(),
            outcome.purityPct.toString(),
            outcome.lossRatePct.toString()
        ).joinToString("|")
    }

    /** 指纹去重计数：判断一批兜底结果里出现过几种不同的确定形态。 */
    fun distinctFingerprints(outcomes: List<BlankOutcome>): Int {
        return outcomes.map { fingerprint(it) }.distinct().size
    }

    /** 场景占比：给定场景条数占全批比例；空批记 0。 */
    fun ratioOf(outcomes: List<BlankOutcome>, scenario: BlankScenario): Double {
        if (outcomes.isEmpty()) return 0.0
        return countOf(tally(outcomes), scenario).toDouble() / outcomes.size.toDouble()
    }

    /** 可复测恢复条数：测量失真类场景合计；判定口径复用 Host.isRecoverable，不另立标准。 */
    fun recoverableCount(host: SackbagBlankHost, outcomes: List<BlankOutcome>): Int {
        return outcomes.count { host.isRecoverable(it.scenario) }
    }

    /** 可恢复率：可恢复条数占全批比例；空批记 0。 */
    fun recoverableRatio(host: SackbagBlankHost, outcomes: List<BlankOutcome>): Double {
        if (outcomes.isEmpty()) return 0.0
        return recoverableCount(host, outcomes).toDouble() / outcomes.size.toDouble()
    }

    /** 报表行：七场景固定输出，计数与占比取自 tally，缺场景补零不缺列。 */
    fun reportRows(outcomes: List<BlankOutcome>): List<BlankReportRow> {
        val tally = tally(outcomes)
        return BlankScenario.values().map { scenario ->
            BlankReportRow(
                scenario = scenario,
                label = scenario.label,
                count = tally.counts[scenario] ?: 0,
                ratio = if (tally.total == 0) 0.0 else (tally.counts[scenario] ?: 0).toDouble() / tally.total
            )
        }
    }

    /** 出现过的场景种数：去重计数，用于判断一批输入触发了几类退化形态。 */
    fun distinctScenarioCount(outcomes: List<BlankOutcome>): Int {
        return outcomes.map { it.scenario }.distinct().size
    }

    /** 零值字段数：单条结果里五项截断值为 0 的个数，供判断兜底后还剩多少可用信息。 */
    fun zeroFieldCount(outcome: BlankOutcome): Int {
        return listOf(
            outcome.areaM2, outcome.thicknessMm, outcome.windMs,
            outcome.purityPct, outcome.lossRatePct
        ).count { it == 0.0 }
    }

    /** 回退码列表：逐条取出 fallbackCode，供按码聚合而不是按中文说明串匹配。 */
    fun codeList(outcomes: List<BlankOutcome>): List<Int> {
        return outcomes.map { it.fallbackCode }
    }

    /** 平均零值字段数：整批每条结果零值字段数的均值，衡量兜底后信息剩余程度。 */
    fun avgZeroFields(outcomes: List<BlankOutcome>): Double {
        if (outcomes.isEmpty()) return 0.0
        return outcomes.map { zeroFieldCount(it) }.average()
    }

    /** 出现过的回退码集合：去重后的码值，供判断一批输入触发了哪几类兜底。 */
    fun fallbackCodeSet(outcomes: List<BlankOutcome>): Set<Int> {
        return outcomes.map { it.fallbackCode }.toSet()
    }

    /** 正常条目计数：场景为正常的结果条数，与兜底条数互补。 */
    fun normalCount(outcomes: List<BlankOutcome>): Int {
        return outcomes.count { it.scenario == BlankScenario.NORMAL }
    }
}
