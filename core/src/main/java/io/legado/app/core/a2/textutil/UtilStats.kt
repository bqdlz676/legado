package io.legado.app.core.a2.textutil

/**
 * 文本工具计数只读快照：归一化次数 / 繁简转换次数 / 表外未映射 / 空入参四项。
 * 计数口径与缓存、网络快照一致：不可变一帧，上报不读到半更新数字。
 */
data class UtilStats(
    val normalizeCalls: Long,
    val cjkCalls: Long,
    val unmapped: Long,
    val emptyInput: Long,
) {

    companion object {
        /** 空基线：四项归零，避免下游对 null 快照拆字段。 */
        val Empty: UtilStats = UtilStats(0, 0, 0, 0)
    }
}

/** 可变累加器：各工具决策点就地递增，取 [snapshot] 冻结一帧对账。 */
class UtilStatsRecorder {

    private var normalizeCalls = 0L
    private var cjkCalls = 0L
    private var unmapped = 0L
    private var emptyInput = 0L

    fun recordNormalize() { normalizeCalls++ }
    fun recordCjk() { cjkCalls++ }
    fun recordUnmapped() { unmapped++ }
    fun recordEmptyInput() { emptyInput++ }

    /** 取当前计数只读快照。 */
    fun snapshot(): UtilStats = UtilStats(normalizeCalls, cjkCalls, unmapped, emptyInput)
}
