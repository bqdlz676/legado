package io.legado.app.core.a2.phone2

/**
 * 电话归一画像只读快照。
 *
 * 为什么按支路与三态分列：上层要看正文 / 目录里带国家码、带分机、出掩码的条目占比，
 * 以及推定、钳制、非法各桶数量；混在一个「解析总数」里无法分桶对账。
 *
 * @property rounds 解析轮次
 * @property validCount 非非法态条数
 * @property countryCodeCount 识别到国家码条数
 * @property extensionCount 带分机号条数
 * @property maskedCount 产出掩码串条数
 * @property assumedCount 推定条数
 * @property clampedCount 钳制条数
 * @property invalidCount 非法条数
 */
data class Phone2Stats2(
    val rounds: Int,
    val validCount: Int,
    val countryCodeCount: Int,
    val extensionCount: Int,
    val maskedCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: Phone2Stats2 = Phone2Stats2(0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            validCount: Int,
            countryCodeCount: Int,
            extensionCount: Int,
            maskedCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): Phone2Stats2 = Phone2Stats2(
            rounds = rounds,
            validCount = validCount,
            countryCodeCount = countryCodeCount,
            extensionCount = extensionCount,
            maskedCount = maskedCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
    }
}

/**
 * 可变累加器：各支路就地递增，取 [snapshot] 冻结一帧上报。
 * 纯内存计数，无 IO、无线程、无可变全局。
 */
class Phone2Stats2Recorder {

    private var rounds = 0
    private var validCount = 0
    private var countryCodeCount = 0
    private var extensionCount = 0
    private var maskedCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0

    /** 上报一个回执。 */
    fun record(out: PhoneOut2) {
        rounds++
        if (out.mark != Phone2Mark2.INVALID) validCount++
        if (out.countryCode != null) countryCodeCount++
        if (out.extension != null) extensionCount++
        if (out.masked != null) maskedCount++
        when (out.mark) {
            Phone2Mark2.PLAIN -> Unit
            Phone2Mark2.ASSUMED -> assumedCount++
            Phone2Mark2.CLAMPED -> clampedCount++
            Phone2Mark2.INVALID -> invalidCount++
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Phone2Stats2 = Phone2Stats2.snapshot(
        rounds = rounds,
        validCount = validCount,
        countryCodeCount = countryCodeCount,
        extensionCount = extensionCount,
        maskedCount = maskedCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
    )
}
