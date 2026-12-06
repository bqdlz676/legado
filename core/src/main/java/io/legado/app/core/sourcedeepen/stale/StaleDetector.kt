package io.legado.app.core.sourcedeepen.stale

/**
 * 规则失效检测器（纯计算对象，纯 JVM，可纯 JVM 单测）。
 *
 * 为什么归 core：命中率是否跌破阈值、样本够不够下结论，是给定计数与下限后的纯规则
 * 判定；不接视图、不读时钟（检测时刻由 nowMs 入参传入）、不打日志、不调随机数。
 *
 * 〔确定性口径〕
 * - 样本闸门：样本为 0 或低于 [minSamples] → [Verdict.INSUFFICIENT]，出「样本不足」，
 *   不并入失效；避免冷启动 / 刚接入的规则被误判为坏规则。
 * - 失效口径：样本达标后，零命中记 [Cause.ZERO_HIT]；有命中但命中率低于阈值记
 *   [Cause.LOW_RATE]；命中率等于阈值视为达标（不低于阈值即可用）。
 * - 分组留痕：失效与不足按原因归组，组内 id 按入参顺序；可用规则不进分组。
 */
object StaleDetector {

    /**
     * 主入口：规则计数表 + 阈值 + 样本下限 → 封闭检测结果。
     *
     * 校验顺序（先参数后结构再内容，命中即返回互斥态）：
     * 1. 空表 → [StalePlan.Empty]；
     * 2. 阈值越界 / 样本下限为负 → [StalePlan.InvalidParameter]；
     * 3. 坏 id / 计数越界 → [StalePlan.InvalidParameter]，坏 id 留痕；
     * 4. 通过校验 → 逐条判定、按原因分组，出 [StalePlan.Success]。
     *
     * @param rules 规则计数表；入参不被修改
     * @param threshold 命中率失效阈值，恒落 [0,1]；低于它判衰退失效
     * @param minSamples 样本下限；低于它记样本不足，不得为负
     * @param nowMs 检测时刻；由接线层传入，本件不读系统钟
     */
    fun detect(
        rules: List<StaleRule>,
        threshold: Double,
        minSamples: Int,
        nowMs: Long,
    ): StalePlan {
        if (rules.isEmpty()) {
            return StalePlan.Empty("入参规则表为空，出空回执而非崩溃")
        }
        if (threshold < 0.0 || threshold > 1.0) {
            return StalePlan.InvalidParameter(
                reason = "阈值 $threshold 越界：命中率阈值须落 [0,1]",
                badIds = emptyList(),
            )
        }
        if (minSamples < 0) {
            return StalePlan.InvalidParameter(
                reason = "样本下限 $minSamples 为负：下限不得小于 0",
                badIds = emptyList(),
            )
        }

        val badIds = collectBadIds(rules)
        if (badIds.isNotEmpty()) {
            return StalePlan.InvalidParameter(
                reason = "存在空白 id 或计数越界（负计数 / 命中超过样本），未进入检测",
                badIds = badIds,
            )
        }

        val entries = rules.map { classify(it, threshold, minSamples) }
        val groups = LinkedHashMap<Cause, MutableList<String>>()
        for (entry in entries) {
            if (entry.cause == Cause.NONE) continue
            val bucket = groups.getOrPut(entry.cause) { mutableListOf() }
            bucket.add(entry.rule.id)
        }

        return StalePlan.Success(
            entries = entries,
            groups = groups.mapValues { it.value.toList() },
            freshCount = entries.count { it.verdict == Verdict.FRESH },
            staleCount = entries.count { it.verdict == Verdict.STALE },
            insufficientCount = entries.count { it.verdict == Verdict.INSUFFICIENT },
            recordedAtMs = nowMs,
        )
    }

    /** 单条判定：样本闸门优先于命中率，零样本不做除法。 */
    private fun classify(rule: StaleRule, threshold: Double, minSamples: Int): StaleEntry {
        val rate = if (rule.sampleCount == 0) 0.0 else {
            rule.hitCount.toDouble() / rule.sampleCount.toDouble()
        }
        if (rule.sampleCount <= 0 || rule.sampleCount < minSamples) {
            return StaleEntry(rule, Verdict.INSUFFICIENT, Cause.INSUFFICIENT_SAMPLE, rate)
        }
        if (rule.hitCount == 0) {
            return StaleEntry(rule, Verdict.STALE, Cause.ZERO_HIT, rate)
        }
        if (rate < threshold) {
            return StaleEntry(rule, Verdict.STALE, Cause.LOW_RATE, rate)
        }
        return StaleEntry(rule, Verdict.FRESH, Cause.NONE, rate)
    }

    /**
     * 收集坏 id：空白串、负计数、命中超过样本；结果去重升序。
     *
     * 为什么独立收口：坏数据清单要可回源展示，集中一处避免校验与出参口径不一致。
     */
    private fun collectBadIds(rules: List<StaleRule>): List<String> {
        val bad = LinkedHashSet<String>()
        for (rule in rules) {
            if (rule.id.isBlank()) {
                bad.add("<空id>")
                continue
            }
            if (rule.hitCount < 0 || rule.sampleCount < 0 || rule.hitCount > rule.sampleCount) {
                bad.add(rule.id)
            }
        }
        return bad.sorted()
    }
}
