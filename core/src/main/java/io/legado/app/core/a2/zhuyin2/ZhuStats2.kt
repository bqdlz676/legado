package io.legado.app.core.a2.zhuyin2

/**
 * 注音映射画像只读快照。
 *
 * 为什么用不可变快照：计数在阅读链路里持续累加，取快照时刻冻结一帧，各项指标基于
 * 同一帧数字对账，避免上层读到半更新状态。
 *
 * @param mapCount 整串映射上报轮次
 * @param pairCount 累计映射条目数（含非法占位）
 * @param plainCount 表内命中条目数
 * @param assumedCount 声调缺失推定条目数
 * @param clampedCount 声调越界钳制条目数
 * @param invalidCount 表外组合条目数
 */
data class ZhuStats2(
    val mapCount: Long,
    val pairCount: Long,
    val plainCount: Long,
    val assumedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: ZhuStats2 = ZhuStats2(0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：映射回执就地递增，取 [snapshot] 冻结一帧上报。
 *
 * 累加器为上层按需持有的实例，不设模块级全局态；单测可逐轮对账，不污染下一次映射。
 */
class ZhuStats2Recorder {

    private var mapCount = 0L
    private var pairCount = 0L
    private var plainCount = 0L
    private var assumedCount = 0L
    private var clampedCount = 0L
    private var invalidCount = 0L

    /** 上报一轮整串映射。 */
    fun recordResult(result: ZhuMapResult2) {
        mapCount++
        pairCount += result.pairCount.toLong()
        result.pairs.forEach { pair ->
            when (pair.mark) {
                ZhuMark2.PLAIN -> plainCount++
                ZhuMark2.ASSUMED -> assumedCount++
                ZhuMark2.CLAMPED -> clampedCount++
                ZhuMark2.INVALID -> invalidCount++
            }
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): ZhuStats2 = ZhuStats2(
        mapCount = mapCount,
        pairCount = pairCount,
        plainCount = plainCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
    )
}
