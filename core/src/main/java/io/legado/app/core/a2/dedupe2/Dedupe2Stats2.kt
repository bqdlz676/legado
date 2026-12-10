package io.legado.app.core.a2.dedupe2

/**
 * 去重统计只读快照（不可变纯数据）。
 *
 * 为什么统计与回执分开：回执是一趟比对的即时分组 / 择优结果，画像是跨多趟累计的
 * 回显（入段几、成簇几、保留几、淘汰几、非法几、推定 / 钳制各几）；累计过程放
 * [Dedupe2Stats2Recorder]，出账落成快照拷贝，外部拿不到可变状态。
 *
 * @param paragraphCount 计入段落总数（保留 + 淘汰）
 * @param clusterCount 重复簇个数
 * @param keptCount 保留段落数
 * @param droppedCount 淘汰副本与非法段落数
 * @param invalidCount 归一后为空的非法段落数
 * @param assumedCount 模型推定段落数
 * @param clampedCount 阈值 / 阶数越界钳制的趟次数
 */
data class Dedupe2Stats2(
    val paragraphCount: Int,
    val clusterCount: Int,
    val keptCount: Int,
    val droppedCount: Int,
    val invalidCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: Dedupe2Stats2 = Dedupe2Stats2(0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：逐趟吃 [Dedupe2Outcome]，取 [snapshot] 冻结一帧上报。
 * 不用可变全局单例：每本书 / 每次导入可独立起止，多份记录互不串账。
 */
class Dedupe2Stats2Recorder {

    private var paragraphCount = 0
    private var clusterCount = 0
    private var keptCount = 0
    private var droppedCount = 0
    private var invalidCount = 0
    private var assumedCount = 0
    private var clampedCount = 0

    /** 上报一趟去重回执；非法段单列计数，钳制趟次记一次。 */
    fun record(outcome: Dedupe2Outcome) {
        paragraphCount += outcome.kept.size + outcome.dropped.size
        clusterCount += outcome.clusters.size
        keptCount += outcome.kept.size
        droppedCount += outcome.dropped.size
        outcome.dropped.forEach { p ->
            if (p.verdict == Dedupe2Verdict.INVALID) invalidCount++
            if (p.verdict == Dedupe2Verdict.ASSUMED) assumedCount++
        }
        outcome.kept.forEach { p ->
            if (p.verdict == Dedupe2Verdict.ASSUMED) assumedCount++
        }
        if (outcome.verdict == Dedupe2Verdict.CLAMPED) clampedCount++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Dedupe2Stats2 =
        Dedupe2Stats2(
            paragraphCount = paragraphCount,
            clusterCount = clusterCount,
            keptCount = keptCount,
            droppedCount = droppedCount,
            invalidCount = invalidCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
        )
}
