package io.legado.app.core.host.kilncrackblank

/**
 * 兜底累计统计：六类异常各自计数、正常计数与最近类别标签。
 * 不可变 data class：每次兜底返回新实例。
 */
data class KilncrackblankStats(
    val validCount: Int,
    val emptyBodyCount: Int,
    val zeroRimCount: Int,
    val negativeFootCount: Int,
    val allNanCount: Int,
    val oversizeCount: Int,
    val undersizeCount: Int,
    val lastKindLabel: String
) {
    /** 快照即自身。 */
    fun snapshot(): KilncrackblankStats = this

    /** 兜底条次：六类异常计数之和。 */
    val fallbackCount: Int
        get() = emptyBodyCount + zeroRimCount + negativeFootCount +
            allNanCount + oversizeCount + undersizeCount

    /** 累计条次：正常与兜底之和。 */
    val totalGuarded: Int
        get() = validCount + fallbackCount

    /** 兜底占比：无样本返回零，避免除零。 */
    val fallbackRatio: Double
        get() = if (totalGuarded == 0) 0.0 else fallbackCount.toDouble() / totalGuarded

    /** 正常占比：无样本返回零。 */
    val validRatio: Double
        get() = if (totalGuarded == 0) 0.0 else validCount.toDouble() / totalGuarded

    /** 是否已有兜底记录：界面据此决定是否展示最近类别。 */
    val hasGuarded: Boolean
        get() = totalGuarded > 0

    /** 是否存在被纠偏的异常输入：供异常提示角标点亮。 */
    val hasFallback: Boolean
        get() = fallbackCount > 0

    /** 空碗身占兜底条次比例。 */
    val emptyBodyRatio: Double
        get() = fallbackRatioOf(emptyBodyCount)

    /** 零口径占兜底条次比例。 */
    val zeroRimRatio: Double
        get() = fallbackRatioOf(zeroRimCount)

    /** 负底径占兜底条次比例。 */
    val negativeFootRatio: Double
        get() = fallbackRatioOf(negativeFootCount)

    /** 全 NaN 占兜底条次比例。 */
    val allNanRatio: Double
        get() = fallbackRatioOf(allNanCount)

    /** 极巨占兜底条次比例。 */
    val oversizeRatio: Double
        get() = fallbackRatioOf(oversizeCount)

    /** 极微占兜底条次比例。 */
    val undersizeRatio: Double
        get() = fallbackRatioOf(undersizeCount)

    /** 单类兜底占比公共算法：无兜底样本返回零，避免除零。 */
    private fun fallbackRatioOf(count: Int): Double =
        if (fallbackCount == 0) 0.0 else count.toDouble() / fallbackCount

    /** 按结果类别累加对应计数，并刷新最近标签。 */
    fun record(outcome: BlankOutcome): KilncrackblankStats = when (outcome.kind) {
        FallbackKind.VALID -> copy(
            validCount = validCount + 1,
            lastKindLabel = outcome.kind.label
        )
        FallbackKind.EMPTY_BODY -> copy(
            emptyBodyCount = emptyBodyCount + 1,
            lastKindLabel = outcome.kind.label
        )
        FallbackKind.ZERO_RIM -> copy(
            zeroRimCount = zeroRimCount + 1,
            lastKindLabel = outcome.kind.label
        )
        FallbackKind.NEGATIVE_FOOT -> copy(
            negativeFootCount = negativeFootCount + 1,
            lastKindLabel = outcome.kind.label
        )
        FallbackKind.ALL_NAN -> copy(
            allNanCount = allNanCount + 1,
            lastKindLabel = outcome.kind.label
        )
        FallbackKind.OVERSIZE -> copy(
            oversizeCount = oversizeCount + 1,
            lastKindLabel = outcome.kind.label
        )
        FallbackKind.UNDERSIZE -> copy(
            undersizeCount = undersizeCount + 1,
            lastKindLabel = outcome.kind.label
        )
    }

    companion object {
        /** 空统计。 */
        val Empty = KilncrackblankStats(
            validCount = 0,
            emptyBodyCount = 0,
            zeroRimCount = 0,
            negativeFootCount = 0,
            allNanCount = 0,
            oversizeCount = 0,
            undersizeCount = 0,
            lastKindLabel = ""
        )
    }
}
