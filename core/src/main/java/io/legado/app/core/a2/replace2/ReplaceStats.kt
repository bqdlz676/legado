package io.legado.app.core.a2.replace2

/**
 * 替换画像只读快照：规则条数、命中片段数、清空与非法规则计数。
 *
 * 为什么用不可变快照：计数在阅读链路里持续累加，直接暴露可变字段会让上层读到半更新
 * 状态；取快照时刻冻结一帧，各项指标基于同一帧数字对账。
 *
 * @param ruleCount 已处理规则条数（参与替换的有效规则与被跳过的非法规则合计）
 * @param hitCount 累计被替换的匹配片段数
 * @param emptiedCount 替换成空白、回退保留原文的次数
 * @param invalidCount 校验失败被跳过的规则条数
 */
data class ReplaceStats(
    val ruleCount: Long,
    val hitCount: Long,
    val emptiedCount: Long,
    val invalidCount: Long,
) {
    companion object {
        /** 空基线：四项归零，避免下游对 null 快照拆字段。 */
        val Empty: ReplaceStats = ReplaceStats(0, 0, 0, 0)
    }
}

/**
 * 可变累加器：替换回执就地递增，取 [snapshot] 冻结一帧上报。
 *
 * 为什么只设一个 record 入口：规则数、命中、清空、非法四个数字都来自同一份回执，分开
 * 入口反而会出现「命中记了、非法漏记」的口径漂移。
 */
class ReplaceStatsRecorder {

    private var ruleCount = 0L
    private var hitCount = 0L
    private var emptiedCount = 0L
    private var invalidCount = 0L

    /** 上报一次替换回执：规则数按有效命中与非法跳过合计，其余标记逐项累加。 */
    fun record(outcome: ApplyOutcome) {
        ruleCount += (outcome.appliedRuleCount + outcome.invalidCount).toLong()
        hitCount += outcome.hitCount.toLong()
        if (outcome.emptied) emptiedCount++
        invalidCount += outcome.invalidCount.toLong()
    }

    /** 取当前计数只读快照；零记录各项归零。 */
    fun snapshot(): ReplaceStats = ReplaceStats(
        ruleCount = ruleCount,
        hitCount = hitCount,
        emptiedCount = emptiedCount,
        invalidCount = invalidCount,
    )
}
