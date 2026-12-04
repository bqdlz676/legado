package io.legado.app.core.a2.refresh2

/**
 * 刷新统计只读快照：触发总次数、三型各计、防抖 / 更新 / 缺章 / 非法计数。
 *
 * 为什么用不可变快照：触发与合并两条支路陆续累加，直接暴露可变字段会让上层读到
 * 半更新状态；取快照冻结一帧，各计数基于同一帧数字对账。
 *
 * @param triggerCount 提交触发总次数（含非法与被防抖丢弃）
 * @param periodicCount 定时型触发次数（识别成功即计，含被防抖的）
 * @param manualCount 手动型触发次数
 * @param foregroundCount 回前台型触发次数
 * @param debouncedCount 同章短时重复、被防抖丢弃的次数
 * @param updatedCount 合并中正文发生变化的章数
 * @param shrunkCount 出现远端缺章（章节减少）的合并次数
 * @param invalidCount 未知型、空章键或配置非法被忽略的次数
 */
data class RefreshStats(
    val triggerCount: Long,
    val periodicCount: Long,
    val manualCount: Long,
    val foregroundCount: Long,
    val debouncedCount: Long,
    val updatedCount: Long,
    val shrunkCount: Long,
    val invalidCount: Long,
) {

    companion object {
        /** 空基线：八项归零，避免下游对 null 快照拆字段。 */
        val Empty: RefreshStats = RefreshStats(0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：触发回执与合并回执两条支路就地递增，取 [snapshot] 冻结一帧上报。
 *
 * 为什么分两个 record 入口：触发计数属于事件流，合并计数属于结果流；两路到达
 * 时机不同，合在一个入口会强迫上层先合并再记触发账，触发热页就拿不到实时计数。
 */
class RefreshStatsRecorder {

    private var triggerCount = 0L
    private var periodicCount = 0L
    private var manualCount = 0L
    private var foregroundCount = 0L
    private var debouncedCount = 0L
    private var updatedCount = 0L
    private var shrunkCount = 0L
    private var invalidCount = 0L

    /** 上报一次触发：总次数必计；识别成功的型别各计，防抖与非法分别留痕。 */
    fun recordTrigger(outcome: TriggerOutcome) {
        triggerCount++
        if (outcome.invalid) {
            invalidCount++
            return
        }
        when (outcome.type) {
            TriggerType.PERIODIC -> periodicCount++
            TriggerType.MANUAL -> manualCount++
            TriggerType.FOREGROUND -> foregroundCount++
            null -> invalidCount++
        }
        if (outcome.debounced) debouncedCount++
    }

    /** 上报一次合并：计更新章数；发生缺章再计一次 shrunk 合并次数。 */
    fun recordMerge(result: MergeResult) {
        updatedCount += result.updatedCount
        if (result.shrunk) shrunkCount++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): RefreshStats = RefreshStats(
        triggerCount = triggerCount,
        periodicCount = periodicCount,
        manualCount = manualCount,
        foregroundCount = foregroundCount,
        debouncedCount = debouncedCount,
        updatedCount = updatedCount,
        shrunkCount = shrunkCount,
        invalidCount = invalidCount,
    )
}
