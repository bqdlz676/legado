package io.legado.app.core.a2.slug2

/**
 * 标识化画像只读快照。
 *
 * 为什么按动作分项计数：上层要对账「兜底了几条、重名追加了几条、剔除了多少字符、
 * 推定 / 钳制 / 非法各几处」，混在一个总数里无法定位是哪一步兜底。
 *
 * @param rounds 入趟次数（单条回执与重名回执分别计）
 * @param slugCount 产出标识条数
 * @param fallbackCount 启用空结果兜底词的条数
 * @param duplicateCount 重名追加序号的条数
 * @param removedChars 累计剔除 / 降级的码点数
 * @param assumedCount 推定态条数
 * @param clampedCount 钳制态条数
 * @param invalidCount 非法态条数
 */
data class SlugStats2(
    val rounds: Int,
    val slugCount: Int,
    val fallbackCount: Int,
    val duplicateCount: Int,
    val removedChars: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: SlugStats2 = SlugStats2(0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            slugCount: Int,
            fallbackCount: Int,
            duplicateCount: Int,
            removedChars: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): SlugStats2 = SlugStats2(
            rounds = rounds,
            slugCount = slugCount,
            fallbackCount = fallbackCount,
            duplicateCount = duplicateCount,
            removedChars = removedChars,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
    }
}

/**
 * 可变累加器：单条回执与重名回执就地递增，取 [snapshot] 冻结一帧上报。
 * 累加器为实例持有状态，不挂全局单例，跨链路不串账。
 */
class SlugStats2Recorder {

    private var rounds = 0
    private var slugCount = 0
    private var fallbackCount = 0
    private var duplicateCount = 0
    private var removedChars = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0

    /** 上报一条标识化回执。 */
    fun record(result: SlugResult2) {
        rounds++
        slugCount++
        removedChars += result.removedCount
        if (result.fallbackUsed) fallbackCount++
        when (result.mark) {
            SlugMark2.ASSUMED -> assumedCount++
            SlugMark2.CLAMPED -> clampedCount++
            SlugMark2.INVALID -> invalidCount++
            SlugMark2.PLAIN -> Unit
        }
    }

    /** 上报一次重名消解回执（追加序号的条数在此落账）。 */
    fun recordUnique(unique: UniqueSlug2) {
        rounds++
        if (unique.sequence > 0) duplicateCount++
        when (unique.mark) {
            SlugMark2.ASSUMED -> assumedCount++
            SlugMark2.CLAMPED -> clampedCount++
            SlugMark2.INVALID -> invalidCount++
            SlugMark2.PLAIN -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): SlugStats2 = SlugStats2.snapshot(
        rounds = rounds,
        slugCount = slugCount,
        fallbackCount = fallbackCount,
        duplicateCount = duplicateCount,
        removedChars = removedChars,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
    )
}
