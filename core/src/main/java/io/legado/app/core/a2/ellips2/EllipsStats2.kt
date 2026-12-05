package io.legado.app.core.a2.ellips2

/**
 * 省略裁剪画像只读快照。
 *
 * 为什么按动作分项计数：上层要对账「真裁剪几条、字符 / 词口径各几条、断点不足
 * 回退几条、推定 / 钳制 / 非法各几处」，混在一个总数里无法定位兜底环节。
 *
 * @param rounds 入账轮次
 * @param clippedCount 实际触发裁剪的条数（未裁剪不计）
 * @param charMetricCount 字符口径条数
 * @param wordMetricCount 词口径条数
 * @param fallbackCount 词口径回退字符口径的条数
 * @param assumedCount 推定态条数
 * @param clampedCount 钳制态条数
 * @param invalidCount 非法态条数
 */
data class EllipsStats2(
    val rounds: Int,
    val clippedCount: Int,
    val charMetricCount: Int,
    val wordMetricCount: Int,
    val fallbackCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: EllipsStats2 = EllipsStats2(0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            clippedCount: Int,
            charMetricCount: Int,
            wordMetricCount: Int,
            fallbackCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): EllipsStats2 = EllipsStats2(
            rounds = rounds,
            clippedCount = clippedCount,
            charMetricCount = charMetricCount,
            wordMetricCount = wordMetricCount,
            fallbackCount = fallbackCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
    }
}

/**
 * 可变累加器：裁剪回执就地上报，取 [snapshot] 冻结一帧上报。
 * 累加器为实例持有状态，不挂全局单例，跨链路不串账。
 */
class EllipsStats2Recorder {

    private var rounds = 0
    private var clippedCount = 0
    private var charMetricCount = 0
    private var wordMetricCount = 0
    private var fallbackCount = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    /** 上报一次裁剪回执。 */
    fun record(result: EllipsResult2) {
        rounds++
        if (result.ellipsis.isNotEmpty()) clippedCount++
        if (result.metric == EllipsMetric2.CHAR) charMetricCount++ else wordMetricCount++
        if (result.mark == MarkE2.ASSUMED) fallbackCount++
        when (result.mark) {
            MarkE2.ASSUMED -> assumed++
            MarkE2.CLAMPED -> clamped++
            MarkE2.INVALID -> invalid++
            MarkE2.PLAIN -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): EllipsStats2 = EllipsStats2.snapshot(
        rounds = rounds,
        clippedCount = clippedCount,
        charMetricCount = charMetricCount,
        wordMetricCount = wordMetricCount,
        fallbackCount = fallbackCount,
        assumedCount = assumed,
        clampedCount = clamped,
        invalidCount = invalid,
    )
}
