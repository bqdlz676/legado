package io.legado.app.core.a2.normalize2

/**
 * 归一化转换画像只读快照。
 *
 * @param convertCount 转换上报总轮次（宽度 + 假名合计）
 * @param halfToFullCount 半角转全角轮次
 * @param fullToHalfCount 全角转半角轮次
 * @param kanaToRomajiCount 假名转罗马字轮次
 * @param romajiToKanaCount 罗马字转假名轮次
 * @param unmappedCount 表外字符命中数（按字符计）
 * @param invalidCount 方向参数非法被判作废的轮次
 */
data class NormStats(
    val convertCount: Long,
    val halfToFullCount: Long,
    val fullToHalfCount: Long,
    val kanaToRomajiCount: Long,
    val romajiToKanaCount: Long,
    val unmappedCount: Long,
    val invalidCount: Long,
) {
    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: NormStats = NormStats(0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：宽度支路与假名支路就地递增，取 [snapshot] 冻结一帧上报。
 *
 * 为什么各向次数分列：上层要看哪个方向用得多（排障时常怀疑单向映射写错），合并成
 * 一个方向总数会丢掉这条信号；分列成本只是两个计数位。
 */
class NormStatsRecorder {

    private var convertCount = 0L
    private var halfToFullCount = 0L
    private var fullToHalfCount = 0L
    private var kanaToRomajiCount = 0L
    private var romajiToKanaCount = 0L
    private var unmappedCount = 0L
    private var invalidCount = 0L

    /** 上报一轮宽度转换；方向为空且回执 invalid 时计入作废。 */
    fun recordWidth(outcome: WidthOutcome, direction: WidthDirection?) {
        convertCount++
        when (direction) {
            WidthDirection.HALF_TO_FULL -> halfToFullCount++
            WidthDirection.FULL_TO_HALF -> fullToHalfCount++
            null -> invalidCount++
        }
    }

    /** 上报一轮假名互转；unmapped 按字符累加。 */
    fun recordKana(outcome: KanaOutcome, toRomaji: Boolean) {
        convertCount++
        if (toRomaji) kanaToRomajiCount++ else romajiToKanaCount++
        unmappedCount += outcome.unmapped.size.toLong()
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): NormStats = NormStats(
        convertCount = convertCount,
        halfToFullCount = halfToFullCount,
        fullToHalfCount = fullToHalfCount,
        kanaToRomajiCount = kanaToRomajiCount,
        romajiToKanaCount = romajiToKanaCount,
        unmappedCount = unmappedCount,
        invalidCount = invalidCount,
    )
}
