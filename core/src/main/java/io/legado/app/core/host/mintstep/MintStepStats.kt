package io.legado.app.core.host.mintstep

/**
 * 统计快照：累计判定/五阶分项/非法条数/最近错误码；纯 data class，不手写 equals。
 * 快照不可变，上层只读；分项与合计同源，避免两处口径漂移。
 */
data class MintStepStats(
    val totalCalls: Int,
    val validCalls: Int,
    val invalidCalls: Int,
    val pureCount: Int,
    val nineCount: Int,
    val eightCount: Int,
    val sevenCount: Int,
    val mixedCount: Int,
    val dominant: MintStepGrade,
    val validRatio: Double,
    val lastErrorCode: String,
) {
    /** 收成不可变快照：展示层读快照，不读累加器内部可变字段。 */
    fun snapshot(): MintStepStats = this

    companion object {
        val Empty = MintStepStats(0, 0, 0, 0, 0, 0, 0, 0, MintStepGrade.MIXED, 0.0, "S00")
    }
}

/** 统计累加器：Host 每次判定后喂一条结果；本层不承诺线程安全，调用方串行喂入。 */
class MintStepStatsAccumulator {
    private var total = 0
    private var valid = 0
    private var invalid = 0
    private var pure = 0
    private var nine = 0
    private var eight = 0
    private var seven = 0
    private var mixed = 0
    private var lastError = "S00"

    /** 落阶入账：合法结果按阶位累加分项；非法结果只计 invalid 与错误码。 */
    fun record(result: MintStepResult) {
        total += 1
        if (result.error == MintStepError.OK) {
            valid += 1
            when (result.grade) {
                MintStepGrade.PURE -> pure += 1
                MintStepGrade.NINE -> nine += 1
                MintStepGrade.EIGHT -> eight += 1
                MintStepGrade.SEVEN -> seven += 1
                MintStepGrade.MIXED -> mixed += 1
            }
        } else {
            invalid += 1
            lastError = result.error.code
        }
    }

    /** 失败入账：无结果对象时由 Host 直接喂错误码，不构造空结果凑字段。 */
    fun recordFail(error: MintStepError) {
        total += 1
        invalid += 1
        lastError = error.code
    }

    /** 汇总当前计数为不可变快照；五阶之和应等于 validCalls。 */
    fun snapshot(): MintStepStats {
        val dominant = dominantOf(pure, nine, eight, seven, mixed)
        val ratio = if (total == 0) 0.0 else valid.toDouble() / total
        return MintStepStats(
            totalCalls = total,
            validCalls = valid,
            invalidCalls = invalid,
            pureCount = pure,
            nineCount = nine,
            eightCount = eight,
            sevenCount = seven,
            mixedCount = mixed,
            dominant = dominant,
            validRatio = ratio,
            lastErrorCode = lastError,
        )
    }

    /** 主导阶：与 Host 同口径，并列时阶序从高到低取先者，保证两处结论一致；全零空批次回落 MIXED。 */
    private fun dominantOf(p: Int, n: Int, e: Int, s: Int, m: Int): MintStepGrade {
        if (p + n + e + s + m == 0) return MintStepGrade.MIXED
        var best = MintStepGrade.MIXED
        var bestCount = m
        if (s >= bestCount) {
            best = MintStepGrade.SEVEN
            bestCount = s
        }
        if (e >= bestCount) {
            best = MintStepGrade.EIGHT
            bestCount = e
        }
        if (n >= bestCount) {
            best = MintStepGrade.NINE
            bestCount = n
        }
        if (p >= bestCount) {
            best = MintStepGrade.PURE
        }
        return best
    }

    /** 清空全部计数，回落到与 Empty 等价的零态。 */
    fun reset() {
        total = 0
        valid = 0
        invalid = 0
        pure = 0
        nine = 0
        eight = 0
        seven = 0
        mixed = 0
        lastError = "S00"
    }
}
