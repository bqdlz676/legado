package io.legado.app.core.a2.tz2

/**
 * 时区偏移画像只读快照：解析 / 查询 / 换算 / 跨区间计数 + 三态分桶计数。
 *
 * 为什么用不可变快照：偏移链路可能被上层反复调用，直接暴露可变字段会让下游读到半更新
 * 状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param parseCount 固定偏移解析次数
 * @param zoneCount ZoneId 偏移查询次数
 * @param convertCount 本地 ↔ UTC 换算次数
 * @param spanCount 区间跨越描述次数
 * @param assumedCount 推定态条数（空白兜底、跨转换点）
 * @param clampedCount 钳制态条数（偏移越界夹回端点）
 * @param invalidCount 非法态条数（不可解析、未知时区、端点反转）
 */
data class TzStats2(
    val rounds: Int,
    val parseCount: Int,
    val zoneCount: Int,
    val convertCount: Int,
    val spanCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: TzStats2 = TzStats2(0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：运算回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；偏移解析 / 查询 / 换算归 [TzKernel2]。
 */
class TzStats2Recorder {

    private var rounds = 0
    private var parse = 0
    private var zone = 0
    private var convert = 0
    private var span = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    private fun bump(mark: TzMark2) {
        when (mark) {
            TzMark2.ASSUMED -> assumed++
            TzMark2.CLAMPED -> clamped++
            TzMark2.INVALID -> invalid++
            TzMark2.PLAIN -> Unit
        }
    }

    /** 上报一次固定偏移解析。 */
    fun recordParse(offset: FixedOffset2) {
        rounds++
        parse++
        bump(offset.mark)
    }

    /** 上报一次 ZoneId 偏移查询。 */
    fun recordZone(stamp: ZoneStamp2) {
        rounds++
        zone++
        bump(stamp.mark)
    }

    /** 上报一次本地 ↔ UTC 换算。 */
    fun recordConvert(pair: ClockPair2) {
        rounds++
        convert++
        bump(pair.mark)
    }

    /** 上报一次区间跨越描述。 */
    fun recordSpan(span2: ZoneSpan2) {
        rounds++
        span++
        bump(span2.mark)
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): TzStats2 =
        TzStats2(
            rounds = rounds,
            parseCount = parse,
            zoneCount = zone,
            convertCount = convert,
            spanCount = span,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
        )
}
