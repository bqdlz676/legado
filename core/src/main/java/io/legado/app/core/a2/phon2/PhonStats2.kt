package io.legado.app.core.a2.phon2

/**
 * 拼音切分画像只读快照。
 *
 * 为什么用不可变快照：计数在阅读链路里持续累加，直接暴露可变字段会让上层读到半更新
 * 状态；取快照时刻冻结一帧，各项指标基于同一帧数字对账。
 *
 * @param splitCount 整串切分上报轮次
 * @param syllableCount 累计产出的音节片段数（含非法占位）
 * @param invalidCount 判 INVALID 的片段数
 * @param apostropheCount 识别到的隔音符个数
 * @param inferredCount 触发 u→ü 推定归一的音节数
 * @param clampedCount 越界被钳制的片段数
 */
data class PhonStats2(
    val splitCount: Long,
    val syllableCount: Long,
    val invalidCount: Long,
    val apostropheCount: Long,
    val inferredCount: Long,
    val clampedCount: Long,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: PhonStats2 = PhonStats2(0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：切分回执就地递增，取 [snapshot] 冻结一帧上报。
 *
 * 为什么累加器是内核私有可持有实例而不是模块级全局：纯算内核不持有跨调用全局态，
 * 画像由上层按需持有 recorder 并取快照；单测可逐轮对账，不污染下一次切分。
 */
class PhonStats2Recorder {

    private var splitCount = 0L
    private var syllableCount = 0L
    private var invalidCount = 0L
    private var apostropheCount = 0L
    private var inferredCount = 0L
    private var clampedCount = 0L

    /** 上报一轮整串切分。 */
    fun recordSplit(result: SplitResult2) {
        splitCount++
        syllableCount += result.segmentCount.toLong()
        invalidCount += result.invalidCount.toLong()
        apostropheCount += result.apostropheCount.toLong()
        inferredCount += result.inferredCount.toLong()
        clampedCount += result.syllables.count { it.mark == PhonMark2.CLAMPED }.toLong()
    }

    /** 取当前计数只读快照；无除零口径。 */
    fun snapshot(): PhonStats2 = PhonStats2(
        splitCount = splitCount,
        syllableCount = syllableCount,
        invalidCount = invalidCount,
        apostropheCount = apostropheCount,
        inferredCount = inferredCount,
        clampedCount = clampedCount,
    )
}
