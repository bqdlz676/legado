package io.legado.app.core.a2.cron2

/**
 * cron2 统计画像只读快照：解析 / 推算计数 + 三态分桶计数。
 *
 * 为什么用不可变快照：定时规则在调度链路反复推算，直接暴露可变字段会让下游读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 回执入账轮次
 * @param parseCount 表达式解析次数
 * @param nextCount 下次触发推算次数
 * @param matchCount 视野内命中触发次数
 * @param emptyCount 视野内无命中次数
 * @param assumedCount 推定态条数
 * @param clampedCount 钳制态条数
 * @param invalidCount 非法态条数
 */
data class Cron2Stats2(
    val rounds: Int,
    val parseCount: Int,
    val nextCount: Int,
    val matchCount: Int,
    val emptyCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Cron2Stats2 = Cron2Stats2(0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：解析 / 推算回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；字段解析与触发匹配归 [CronKernel2]。
 */
class Cron2Stats2Recorder {

    private var rounds = 0
    private var parse = 0
    private var next = 0
    private var match = 0
    private var empty = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    private fun bump(mark: CronMark2) {
        when (mark) {
            CronMark2.ASSUMED -> assumed++
            CronMark2.CLAMPED -> clamped++
            CronMark2.INVALID -> invalid++
            CronMark2.PLAIN -> Unit
        }
    }

    /** 上报一次表达式解析回执。 */
    fun recordParse(expr: CronExpr2) {
        rounds++; parse++; bump(expr.mark)
    }

    /** 上报一次触发推算回执；命中计入 match，未命中计入 empty。 */
    fun recordNext(fire: CronFire2) {
        rounds++; next++
        if (fire.matched) match++ else empty++
        bump(fire.mark)
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Cron2Stats2 =
        Cron2Stats2(
            rounds = rounds,
            parseCount = parse,
            nextCount = next,
            matchCount = match,
            emptyCount = empty,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
        )
}
