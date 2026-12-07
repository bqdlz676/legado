package io.legado.app.core.syncquota.report

/**
 * 环比单行回执：类型 + 前值 / 现值 + 增减量 + 环比比值。
 * 比值口径：前值为 0 时不除零——现值也 0 记 0.0，现值大于 0 记 [INFINITY_RATIO] 哨兵。
 */
data class UsageReportRow(
    val kind: String,
    val previous: Int,
    val current: Int,
) {
    /** 增减量：现值 - 前值。 */
    val delta: Int get() = current - previous

    /** 是否增长。 */
    val grew: Boolean get() = delta > 0

    /** 是否持平。 */
    val flat: Boolean get() = delta == 0

    /** 是否下降。 */
    val declined: Boolean get() = delta < 0

    /**
     * 环比比值 = current / previous；前值 0 时不做除法。
     * 为什么哨兵而不是 NaN：NaN 序列化与断言口径都不稳定；上层按哨兵判「从无到有」。
     */
    val ratio: Double = when {
        previous > 0 -> current.toDouble() / previous.toDouble()
        current == 0 -> 0.0
        else -> INFINITY_RATIO
    }

    companion object {
        /** 从无到有的环比哨兵：前值 0、现值 > 0 时使用。 */
        const val INFINITY_RATIO: Double = Double.POSITIVE_INFINITY
    }
}
