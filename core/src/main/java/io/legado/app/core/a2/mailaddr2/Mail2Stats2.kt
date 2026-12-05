package io.legado.app.core.a2.mailaddr2

/**
 * 邮件地址画像只读快照。
 *
 * 为什么按支路与三态分列：上层要看带显示名、带 `+` 子标签、含 Punycode 标签的条目占比，
 * 以及推定、钳制、非法各桶数量；混在一个「解析总数」里无法分桶对账。
 *
 * @property rounds 解析轮次
 * @property validCount 非非法态条数
 * @property displayNameCount 带显示名条数
 * @property plusTagCount 本地部含 `+` 子标签条数
 * @property punycodeCount 含 Punycode 标签条数
 * @property assumedCount 推定条数
 * @property clampedCount 钳制条数
 * @property invalidCount 非法条数
 */
data class Mail2Stats2(
    val rounds: Int,
    val validCount: Int,
    val displayNameCount: Int,
    val plusTagCount: Int,
    val punycodeCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: Mail2Stats2 = Mail2Stats2(0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            validCount: Int,
            displayNameCount: Int,
            plusTagCount: Int,
            punycodeCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): Mail2Stats2 = Mail2Stats2(
            rounds = rounds,
            validCount = validCount,
            displayNameCount = displayNameCount,
            plusTagCount = plusTagCount,
            punycodeCount = punycodeCount,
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
class Mail2Stats2Recorder {

    private var rounds = 0
    private var validCount = 0
    private var displayNameCount = 0
    private var plusTagCount = 0
    private var punycodeCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0

    /** 上报一个回执。 */
    fun record(out: MailOut2) {
        rounds++
        if (out.mark != Mail2Mark2.INVALID) validCount++
        if (out.displayName != null) displayNameCount++
        if (out.plusTag) plusTagCount++
        if (out.punycode) punycodeCount++
        when (out.mark) {
            Mail2Mark2.PLAIN -> Unit
            Mail2Mark2.ASSUMED -> assumedCount++
            Mail2Mark2.CLAMPED -> clampedCount++
            Mail2Mark2.INVALID -> invalidCount++
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Mail2Stats2 = Mail2Stats2.snapshot(
        rounds = rounds,
        validCount = validCount,
        displayNameCount = displayNameCount,
        plusTagCount = plusTagCount,
        punycodeCount = punycodeCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
    )
}
